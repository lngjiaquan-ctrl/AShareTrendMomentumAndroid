package com.example.asharequant

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.time.LocalDate

private val Navy=Color(0xFF102A43)
private val Blue=Color(0xFF1769AA)
private val Muted=Color(0xFF627D98)

class MainActivity:ComponentActivity(){
    private lateinit var store:LocalStore
    private val api=RemoteMarketApi()
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState);store=LocalStore(this)
        setContent { MaterialTheme(colorScheme=lightColorScheme(primary=Blue,secondary=Navy)) {
            QuantApp(store,api, { msg->android.widget.Toast.makeText(this,msg,android.widget.Toast.LENGTH_LONG).show() })
        } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuantApp(store:LocalStore,api:RemoteMarketApi,toast:(String)->Unit){
    var tab by remember{mutableStateOf(0)}
    var base by remember{mutableStateOf(store.base())}
    var token by remember{mutableStateOf(store.token())}
    var start by remember{mutableStateOf("20200101")}
    var end by remember{mutableStateOf(LocalDate.now().toString().replace("-",""))}
    var maxStocks by remember{mutableStateOf("100")}
    var busy by remember{mutableStateOf(false)}
    var bars by remember{mutableStateOf(store.bars())}
    var signals by remember{mutableStateOf(if(bars.isNotEmpty()) StrategyEngine.latestSignals(bars) else emptyList())}
    var bt by remember{mutableStateOf<BacktestResult?>(null)}
    var status by remember{mutableStateOf(if(bars.isNotEmpty()) "本地缓存 ${bars.size} 条" else "尚未下载行情")}
    var paperCash by remember{mutableStateOf(store.paperCash())}
    var paperHold by remember{mutableStateOf(store.paperHoldings())}
    val scope=rememberCoroutineScope()
    val names=listOf("总览","行情/选股","历史回测","模拟账户","风险监控")
    Scaffold(topBar={
        TopAppBar(title={Column{Text("TREND QUANT",fontWeight=FontWeight.Bold);Text("A股趋势动量 · 本地研究版",style=MaterialTheme.typography.labelSmall,color=Muted)}},
            actions={Text("V1.0",modifier=Modifier.padding(end=16.dp),color=Blue,fontWeight=FontWeight.Bold)})
    },bottomBar={
        NavigationBar { names.forEachIndexed{i,n->NavigationBarItem(selected=tab==i,onClick={tab=i},
            icon={Icon(when(i){0->Icons.Default.Dashboard;1->Icons.Default.ShowChart;2->Icons.Default.Assessment;3->Icons.Default.AccountBalanceWallet;else->Icons.Default.Security},null)},
            label={Text(n)})} }
    }){pad->
        Column(Modifier.fillMaxSize().padding(pad).background(Color(0xFFF2F5F9))) {
            when(tab){
                0->OverviewScreen(status,bars.size,signals.size,base,token,{base=it},{token=it},{
                    store.saveConnection(base.trim().trimEnd('/'),token.trim());toast("连接设置已保存")
                })
                1->MarketScreen(start,end,maxStocks,busy,status,signals,
                    {start=it},{end=it},{maxStocks=it},{
                    scope.launch { busy=true; try {
                        val allStocks=api.universe(base,token)
                        val universe=if(maxStocks=="0") allStocks else allStocks.take(maxStocks.toIntOrNull()?.coerceAtLeast(0) ?: 100)
                        val all=mutableListOf<Bar>()
                        universe.forEachIndexed{idx,stock->
                            status="下载 ${idx+1}/${universe.size}：${stock.symbol}"
                            all+=api.bars(base,token,stock.symbol,start,end)
                        }
                        bars=all;store.saveBars(all);signals=StrategyEngine.latestSignals(all)
                        status="下载完成：${all.size}条 / ${universe.size}只股票";toast(status)
                    }catch(e:Exception){toast(e.message ?: "下载失败");status="下载失败"}finally{busy=false} }
                },{signals=StrategyEngine.latestSignals(bars);toast("已根据本地行情生成信号")})
                2->BacktestScreen(busy,bt,{scope.launch{busy=true;try{bt=StrategyEngine.backtest(bars);toast("回测完成")}catch(e:Exception){toast(e.message?: "回测失败")}finally{busy=false}}})
                3->PaperScreen(paperCash,paperHold,bars,signals,{sig->
                    // Research-only paper rebalance uses latest local close as a notional reference.
                    val px=bars.filter{it.symbol==sig.symbol}.maxByOrNull{it.date}?.close ?: sig.close
                    val current=paperHold.toMutableMap()
                    val target=sig.take(10).associate{it.symbol to it}
                    val trades=mutableListOf<Trade>()
                    var cash=paperCash
                    current.keys.toList().filter{it !in target}.forEach{code->
                        val sh=current.remove(code)?:0
                        val p=bars.filter{it.symbol==code}.maxByOrNull{it.date}?.close?:0.0
                        if(sh>0&&p>0){val gross=sh*p;val fee=maxOf(5.0,gross*.0003)+gross*.00051;cash+=gross-fee
                            trades+=Trade(LocalDate.now().toString(),code,"SELL",sh,p,fee)}
                    }
                    val equity=cash+current.entries.sumOf{(c,sh)->sh*(bars.filter{it.symbol==c}.maxByOrNull{it.date}?.close?:0.0)}
                    target.forEach{(code,s)->
                        if(code !in current){val price=s.close;val sh=minOf((equity*.10/(price*100)).toInt()*100,(cash/(price*100)).toInt()*100)
                            if(sh>0){val gross=sh*price;val fee=maxOf(5.0,gross*.0003)+gross*.00001
                                if(gross+fee<=cash){cash-=gross+fee;current[code]=sh;trades+=Trade(LocalDate.now().toString(),code,"BUY",sh,price,fee)}}}
                    }
                    paperCash=cash;paperHold=current;store.savePaper(cash,current,trades);toast("模拟目标已更新。此操作按最新收盘价估算，不代表真实成交。")
                })
                4->RiskScreen(bt,paperCash,paperHold,bars)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverviewScreen(status:String,count:Int,signalCount:Int,base:String,token:String,onBase:(String)->Unit,onToken:(String)->Unit,onSave:()->Unit){
    LazyColumn(Modifier.fillMaxSize().padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        item{Card(colors=CardDefaults.cardColors(containerColor=Navy),shape=RoundedCornerShape(20.dp)){
            Column(Modifier.padding(20.dp)){Text("A股趋势动量量化终端",color=Color.White,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                Text("五因子策略 · 历史回测 · 模拟交易",color=Color(0xFFB9D8F2),modifier=Modifier.padding(top=6.dp))
                Spacer(Modifier.height(16.dp));Text("数据状态：$status",color=Color.White,fontWeight=FontWeight.SemiBold)}
        }}
        item{Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){MetricCard("缓存行情",count.toString(),Modifier.weight(1f));MetricCard("候选信号",signalCount.toString(),Modifier.weight(1f))}}
        item{Card{Column(Modifier.padding(16.dp)){Text("五因子权重",fontWeight=FontWeight.Bold)
            listOf("趋势" to 30,"动量" to 25,"均线结构" to 20,"成交量" to 10,"低波动" to 15).forEach{(n,v)->
                Row(Modifier.fillMaxWidth().padding(top=10.dp),horizontalArrangement=Arrangement.SpaceBetween){Text(n);Text("$v%")}
                LinearProgressIndicator(progress={v/100f},modifier=Modifier.fillMaxWidth().height(7.dp))
            }} }}
        item{Card{Column(Modifier.padding(16.dp)){Text("远程行情 API",fontWeight=FontWeight.Bold)
            OutlinedTextField(base,onBase,label={Text("HTTPS API地址")},modifier=Modifier.fillMaxWidth(),singleLine=true)
            OutlinedTextField(token,onToken,label={Text("API Token（可选）")},modifier=Modifier.fillMaxWidth(),singleLine=true)
            Button(onClick=onSave,modifier=Modifier.fillMaxWidth().padding(top=8.dp)){Text("保存连接设置")}
            Text("API需实现 /v1/universe 和 /v1/bars，接口格式见项目说明。",style=MaterialTheme.typography.bodySmall,color=Muted)
        }}}
        item{Text("仅供学习研究和模拟交易，不构成投资建议。",color=Muted,style=MaterialTheme.typography.bodySmall)}
    }
}

@Composable fun MetricCard(label:String,value:String,modifier:Modifier=Modifier){
    Card(modifier){Column(Modifier.padding(14.dp)){Text(label,color=Muted,style=MaterialTheme.typography.labelSmall);Text(value,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)}}
}

@Composable
fun MarketScreen(start:String,end:String,maxStocks:String,busy:Boolean,status:String,signals:List<Signal>,
                 onStart:(String)->Unit,onEnd:(String)->Unit,onMax:(String)->Unit,onDownload:()->Unit,onRefresh:()->Unit){
    LazyColumn(Modifier.fillMaxSize().padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        item{Card{Column(Modifier.padding(14.dp)){Text("行情数据下载",fontWeight=FontWeight.Bold)
            OutlinedTextField(start,onStart,label={Text("开始日期 YYYYMMDD")},modifier=Modifier.fillMaxWidth())
            OutlinedTextField(end,onEnd,label={Text("结束日期 YYYYMMDD")},modifier=Modifier.fillMaxWidth())
            OutlinedTextField(maxStocks,onMax,label={Text("股票数量（0=全市场）")},modifier=Modifier.fillMaxWidth(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
            Button(onClick=onDownload,enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(if(busy)"下载中…" else "从远程API下载行情")}
            Text(status,color=Muted,style=MaterialTheme.typography.bodySmall)
        }}}
        item{Button(onClick=onRefresh,modifier=Modifier.fillMaxWidth(),enabled=!busy){Text("重新计算最新五因子信号")}}
        item{Text("候选股票（按综合评分排序）",fontWeight=FontWeight.Bold)}
        items(signals.take(50)){s->Card{Row(Modifier.fillMaxWidth().padding(12.dp),horizontalArrangement=Arrangement.SpaceBetween){
            Column(Modifier.weight(1f)){Text("${s.name}  ${s.symbol}",fontWeight=FontWeight.SemiBold);Text(s.industry,color=Muted,style=MaterialTheme.typography.labelSmall)}
            Column(horizontalAlignment=Alignment.End){Text("%.1f".format(s.score),color=Blue,fontWeight=FontWeight.Bold);Text("收盘 %.2f".format(s.close),style=MaterialTheme.typography.labelSmall)}
        }}}
        if(signals.isEmpty()) item{Text("暂无信号。请先配置远程API并下载至少约125个交易日数据。",color=Muted)}
    }
}

@Composable
fun BacktestScreen(busy:Boolean,result:BacktestResult?,run:()->Unit){
    LazyColumn(Modifier.fillMaxSize().padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        item{Card{Column(Modifier.padding(16.dp)){Text("历史回测",fontWeight=FontWeight.Bold);Text("收盘信号，次日开盘近似执行；初始资金 ¥50,000；目标最多10只。",color=Muted,style=MaterialTheme.typography.bodySmall)
            Button(onClick=run,enabled=!busy,modifier=Modifier.fillMaxWidth().padding(top=10.dp)){Text(if(busy)"计算中…" else "运行本地历史回测")}}}}
        if(result!=null){
            item{Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){MetricCard("累计收益","%.2f%%".format(result.totalReturn*100),Modifier.weight(1f));MetricCard("年化收益","%.2f%%".format(result.annualReturn*100),Modifier.weight(1f))}}
            item{Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){MetricCard("最大回撤","%.2f%%".format(result.maxDrawdown*100),Modifier.weight(1f));MetricCard("夏普","%.2f".format(result.sharpe),Modifier.weight(1f))}}
            item{Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){MetricCard("年化波动","%.2f%%".format(result.annualVolatility*100),Modifier.weight(1f));MetricCard("成交次数",result.trades.size.toString(),Modifier.weight(1f))}}
            item{Card{Column(Modifier.padding(14.dp)){Text("净值走势（示意）",fontWeight=FontWeight.Bold);NavLine(result.nav.map{it.second})}}}
            item{Text("最近模拟成交",fontWeight=FontWeight.Bold)}
            items(result.trades.takeLast(60).reversed()){t->TradeRow(t)}
        }else item{Text("尚无回测结果。先在「行情/选股」页下载数据。",color=Muted)}
    }
}
@Composable fun NavLine(values:List<Double>){
    Canvas(Modifier.fillMaxWidth().height(150.dp).padding(6.dp)){if(values.size>1){
        val min=values.minOrNull()?:0.0;val max=values.maxOrNull()?:1.0;val span=(max-min).takeIf{it>0}?:1.0
        val path=androidx.compose.ui.graphics.Path()
        values.forEachIndexed{i,v->val x=size.width*i/(values.size-1);val y=size.height-(v-min)/span*size.height
            if(i==0)path.moveTo(x,y.toFloat()) else path.lineTo(x,y.toFloat())}
        drawPath(path,Blue,style=androidx.compose.ui.graphics.drawscope.Stroke(width=3.dp.toPx()))
    }}
}
@Composable fun TradeRow(t:Trade){Card{Row(Modifier.fillMaxWidth().padding(10.dp),horizontalArrangement=Arrangement.SpaceBetween){
    Column{Text("${t.side} ${t.symbol}",fontWeight=FontWeight.SemiBold);Text("${t.date} · ${t.shares}股",color=Muted,style=MaterialTheme.typography.labelSmall)}
    Text("¥%.2f".format(t.price*t.shares),fontWeight=FontWeight.Bold)
}}}

@Composable
fun PaperScreen(cash:Double,holdings:Map<String,Int>,bars:List<Bar>,signals:List<Signal>,rebalance:(List<Signal>)->Unit){
    val mv=holdings.entries.sumOf{(code,sh)->sh*(bars.filter{it.symbol==code}.maxByOrNull{it.date}?.close?:0.0)}
    LazyColumn(Modifier.fillMaxSize().padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        item{Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){MetricCard("模拟现金","¥%,.0f".format(cash),Modifier.weight(1f));MetricCard("持仓市值","¥%,.0f".format(mv),Modifier.weight(1f))}}
        item{Card{Column(Modifier.padding(14.dp)){Text("模拟账户",fontWeight=FontWeight.Bold);Text("账户估值 ¥%,.0f".format(cash+mv),style=MaterialTheme.typography.headlineSmall)
            Button(onClick={rebalance(signals)},modifier=Modifier.fillMaxWidth()){Text("按最新信号更新模拟持仓")}
            Text("此操作按本地最新收盘价估算，不是历史逐笔撮合。完整回测请使用历史回测页面。",color=Muted,style=MaterialTheme.typography.bodySmall)
        }}}
        item{Text("当前持仓",fontWeight=FontWeight.Bold)}
        items(holdings.entries.toList()){(code,sh)->val p=bars.filter{it.symbol==code}.maxByOrNull{it.date}?.close?:0.0
            Card{Row(Modifier.fillMaxWidth().padding(12.dp),horizontalArrangement=Arrangement.SpaceBetween){Text("$code · $sh 股");Text("¥%,.2f".format(p*sh),fontWeight=FontWeight.Bold)}}}
        if(holdings.isEmpty()) item{Text("暂无持仓",color=Muted)}
    }
}
@Composable
fun RiskScreen(bt:BacktestResult?,cash:Double,holdings:Map<String,Int>,bars:List<Bar>){
    val mv=holdings.entries.sumOf{(c,sh)->sh*(bars.filter{it.symbol==c}.maxByOrNull{it.date}?.close?:0.0)}
    val total=cash+mv
    LazyColumn(Modifier.fillMaxSize().padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        item{Text("风险监控",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)}
        item{Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){MetricCard("模拟总仓位",if(total>0)"%.1f%%".format(mv/total*100) else "0%",Modifier.weight(1f));MetricCard("持仓数量",holdings.size.toString(),Modifier.weight(1f))}}
        item{Card{Column(Modifier.padding(14.dp)){Text("策略风控阈值",fontWeight=FontWeight.Bold)
            RiskLine("单只股票上限","10%");RiskLine("行业权重上限","25%");RiskLine("总仓位上限","80%");RiskLine("市场过滤","指数 MA20 > MA60")
        }}}
        item{Card{Column(Modifier.padding(14.dp)){Text("历史回测风险",fontWeight=FontWeight.Bold)
            Text("最大回撤："+(bt?.let{"%.2f%%".format(it.maxDrawdown*100)}?: "尚无回测"))
            Text("年化波动："+(bt?.let{"%.2f%%".format(it.annualVolatility*100)}?: "尚无回测"))
            Text("夏普比率："+(bt?.let{"%.2f".format(it.sharpe)}?: "尚无回测"))
        }}}
        item{Text("风险指标基于下载数据和简化撮合假设，不能保证规避损失。",color=Muted,style=MaterialTheme.typography.bodySmall)}
    }
}
@Composable fun RiskLine(a:String,b:String){Row(Modifier.fillMaxWidth().padding(vertical=9.dp),horizontalArrangement=Arrangement.SpaceBetween){Text(a);Text(b,color=Blue,fontWeight=FontWeight.Bold)}}
