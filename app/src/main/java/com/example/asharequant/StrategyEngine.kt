package com.example.asharequant

import kotlin.math.sqrt
import kotlin.math.pow
import kotlin.math.ln

object StrategyEngine {
    const val W_TREND = .30
    const val W_MOMENTUM = .25
    const val W_MA = .20
    const val W_VOLUME = .10
    const val W_LOW_VOL = .15

    private fun mean(x: List<Double>) = if (x.isEmpty()) Double.NaN else x.average()
    private fun std(x: List<Double>): Double {
        if (x.size < 2) return Double.NaN
        val m = mean(x); return sqrt(x.sumOf { (it-m)*(it-m) }/(x.size-1))
    }
    private fun pct(a: Double, b: Double) = if (b == 0.0) Double.NaN else a/b-1
    private fun rank(values: List<Double>): List<Double> {
        val valid = values.filter { it.isFinite() }.sorted()
        if (valid.size <= 1) return values.map { if(it.isFinite()) 1.0 else Double.NaN }
        return values.map { v ->
            if (!v.isFinite()) Double.NaN
            else (valid.indexOfLast { it <= v }.toDouble())/(valid.size-1)
        }
    }

    private data class Raw(
        val symbol:String,val name:String,val industry:String,val close:Double,
        val trend:Double,val momentum:Double,val ma:Double,val volume:Double,val lowVol:Double,
        val ret20:Double,val ma120:Double,val avgAmount:Double,val isSt:Boolean
    )

    fun latestSignals(allBars: List<Bar>): List<Signal> {
        val grouped = allBars.groupBy { it.symbol }
        val raw = grouped.mapNotNull { (symbol, rows) ->
            val s=rows.sortedBy { it.date }
            if(s.size<125) return@mapNotNull null
            val c=s.map { it.adjClose }
            val ma20=mean(c.takeLast(20)); val ma60=mean(c.takeLast(60)); val ma120=mean(c.takeLast(120))
            val ret20=pct(c.last(),c[c.size-21]); val ret60=pct(c.last(),c[c.size-61]); val ret120=pct(c.last(),c[c.size-121])
            val rets=c.zipWithNext().map { (a,b)->pct(b,a) }.takeLast(20)
            val vol=std(rets)*sqrt(252.0)
            val avgAmt=mean(s.takeLast(20).map{it.amount})
            val avgVol=mean(s.takeLast(20).map{it.volume})
            val volRatio=if(avgVol>0) s.last().volume/avgVol else Double.NaN
            val trend=((if(c.last()>ma20)1 else 0)+(if(ma20>ma60)1 else 0)+(if(ma60>ma120)1 else 0))/3.0
            val maScore=.4*pct(c.last(),ma20)+.3*pct(ma20,ma60)+.3*pct(ma60,ma120)
            val m=.4*ret20+.35*ret60+.25*ret120
            val last=s.last()
            Raw(symbol,last.name,last.industry,last.close,trend,m,maScore,
                if(volRatio>0) ln(volRatio.coerceAtLeast(.05)) else Double.NaN,
                -vol,ret20,ma120,avgAmt,last.isSt)
        }
        if(raw.isEmpty()) return emptyList()
        val tr=rank(raw.map{it.trend}); val mo=rank(raw.map{it.momentum})
        val ma=rank(raw.map{it.ma}); val vo=rank(raw.map{it.volume}); val lv=rank(raw.map{it.lowVol})
        return raw.indices.mapNotNull { i ->
            val r=raw[i]
            val score=(tr[i]*W_TREND+mo[i]*W_MOMENTUM+ma[i]*W_MA+vo[i]*W_VOLUME+lv[i]*W_LOW_VOL)*100
            if(!score.isFinite() || r.isSt || r.avgAmount<20_000_000 || r.ret20<=0 || r.close<=r.ma120) null
            else Signal(r.symbol,r.name,r.industry,score,tr[i],mo[i],ma[i],vo[i],lv[i],r.close)
        }.sortedByDescending { it.score }
    }

    fun backtest(allBars: List<Bar>, initialCash: Double=50000.0): BacktestResult {
        val byDate=allBars.groupBy{it.date}.toSortedMap()
        val dates=byDate.keys.toList()
        if(dates.size<130) error("历史数据不足：至少需要约130个交易日")
        var cash=initialCash
        val holdings=linkedMapOf<String,Int>()
        val lastBuy=mutableMapOf<String,String>()
        val nav=mutableListOf<Pair<String,Double>>()
        val trades=mutableListOf<Trade>()
        val commission=.0003; val stamp=.0005; val slippage=.0005
        for(i in 121 until dates.lastIndex) {
            val signalDate=dates[i-1]; val execDate=dates[i]
            val signalBars=allBars.filter{it.date==signalDate}
            val signals=latestSignals(allBars.filter{it.date<=signalDate})
            val targets=signals.take(10).associate{it.symbol to .10}
            val today=byDate[execDate].orEmpty().associateBy{it.symbol}
            val equity=cash+holdings.entries.sumOf{(code,sh)->sh*(today[code]?.open ?: 0.0)}
            // Sell old lots first; same-day purchases cannot be sold (T+1).
            holdings.keys.toList().filter{it !in targets && it in today && lastBuy[it]!=execDate}.forEach{code->
                val b=today[code]!!
                if(!lockedLimit(b,false)) {
                    val sh=holdings.remove(code)!!
                    val px=b.open*(1-slippage); val gross=sh*px
                    val fee=maxOf(5.0,gross*commission)+gross*(stamp+.00001)
                    cash+=gross-fee; trades+=Trade(execDate,code,"SELL",sh,px,fee)
                }
            }
            for((code,w) in targets) {
                if(code in holdings) continue
                val b=today[code] ?: continue
                if(lockedLimit(b,true)) continue
                val px=b.open*(1+slippage); val budget=equity*w
                val shares=minOf((budget/(px*100)).toInt()*100,(cash/(px*100)).toInt()*100)
                if(shares<=0) continue
                val gross=shares*px; val fee=maxOf(5.0,gross*commission)+gross*.00001
                if(gross+fee>cash) continue
                cash-=gross+fee; holdings[code]=shares; lastBuy[code]=execDate
                trades+=Trade(execDate,code,"BUY",shares,px,fee)
            }
            val next=byDate[dates[i+1]].orEmpty().associateBy{it.symbol}
            val value=cash+holdings.entries.sumOf{(code,sh)->sh*(next[code]?.open ?: today[code]?.close ?: 0.0)}
            nav+=execDate to value
        }
        if(nav.isEmpty()) error("没有生成回测结果")
        val returns=nav.zipWithNext().map{(a,b)->b.second/a.second-1}
        var peak=initialCash; var maxDd=0.0
        nav.forEach{peak=maxOf(peak,it.second);maxDd=minOf(maxDd,it.second/peak-1)}
        val vol=if(returns.size>1) std(returns)*sqrt(252.0) else 0.0
        val years=(returns.size/252.0).coerceAtLeast(1.0/252)
        val total=nav.last().second/initialCash-1
        val annual=(nav.last().second/initialCash).coerceAtLeast(.000001).pow(1/years)-1
        val sharpe=if(vol>0) ((mean(returns)*252-.02)/vol) else 0.0
        return BacktestResult(nav,trades,total,annual,maxDd,vol,sharpe)
    }

    private fun lockedLimit(b:Bar,buy:Boolean):Boolean {
        // 日线近似：无法替代真实盘口排队/成交判断。
        val rate=when {
            b.isSt -> .05
            b.symbol.startsWith("300") || b.symbol.startsWith("301") || b.symbol.startsWith("688") -> .20
            else -> .10
        }
        val limit= if(buy) b.close/(1+rate) else b.close/(1-rate)
        return if(buy) b.open>=limit*(1+rate)-.011 && b.low>=limit*(1+rate)-.011
        else b.open<=limit*(1-rate)+.011 && b.high<=limit*(1-rate)+.011
    }
}
