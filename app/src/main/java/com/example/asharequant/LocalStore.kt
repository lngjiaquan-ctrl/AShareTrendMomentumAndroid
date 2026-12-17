package com.example.asharequant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class LocalStore(context: Context) {
    private val p=context.getSharedPreferences("quant_local",Context.MODE_PRIVATE)
    fun base()=p.getString("api_base","") ?: ""
    fun token()=p.getString("api_token","") ?: ""
    fun saveConnection(base:String,token:String){p.edit().putString("api_base",base).putString("api_token",token).apply()}
    fun saveBars(bars:List<Bar>) {
        val a=JSONArray()
        bars.forEach { b->a.put(JSONObject().put("symbol",b.symbol).put("name",b.name).put("industry",b.industry)
            .put("date",b.date).put("open",b.open).put("high",b.high).put("low",b.low).put("close",b.close)
            .put("adjClose",b.adjClose).put("volume",b.volume).put("amount",b.amount).put("isSt",b.isSt)) }
        p.edit().putString("bars",a.toString()).apply()
    }
    fun bars():List<Bar> {
        val a=JSONArray(p.getString("bars","[]"))
        return (0 until a.length()).map { i->val x=a.getJSONObject(i);Bar(
            x.getString("symbol"),x.optString("name"),x.optString("industry"),x.getString("date"),
            x.getDouble("open"),x.getDouble("high"),x.getDouble("low"),x.getDouble("close"),
            x.getDouble("adjClose"),x.getDouble("volume"),x.getDouble("amount"),x.optBoolean("isSt"))}
    }
    fun savePaper(cash:Double, holdings:Map<String,Int>, trades:List<Trade>) {
        val h=JSONObject();holdings.forEach{(k,v)->h.put(k,v)}
        val t=JSONArray();trades.forEach{x->t.put(JSONObject().put("date",x.date).put("symbol",x.symbol)
            .put("side",x.side).put("shares",x.shares).put("price",x.price).put("fee",x.fee))}
        p.edit().putFloat("paper_cash",cash.toFloat()).putString("paper_holdings",h.toString()).putString("paper_trades",t.toString()).apply()
    }
    fun paperCash()=p.getFloat("paper_cash",50000f).toDouble()
    fun paperHoldings():Map<String,Int>{val o=JSONObject(p.getString("paper_holdings","{}"));return o.keys().asSequence().associateWith{o.getInt(it)}}
}
