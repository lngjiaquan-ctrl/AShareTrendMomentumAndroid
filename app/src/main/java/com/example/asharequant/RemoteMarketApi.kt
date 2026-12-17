package com.example.asharequant

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Generic HTTPS market-data contract.
 * GET {baseUrl}/v1/universe
 *   {"stocks":[{"symbol":"600000","name":"浦发银行","industry":"银行"}]}
 * GET {baseUrl}/v1/bars?symbol=600000&start=20200101&end=20261231
 *   {"bars":[{"date":"2026-12-16","open":10.1,"high":10.4,"low":10.0,
 *      "close":10.3,"adjClose":10.3,"volume":123456,"amount":123456789,
 *      "industry":"银行","isSt":false}]}
 *
 * Provider-specific APIs should be adapted server-side to this stable schema.
 */
class RemoteMarketApi {
    private fun get(base: String, path: String, token: String): String {
        val clean = base.trim().trimEnd('/')
        require(clean.startsWith("https://")) { "行情接口必须使用 HTTPS" }
        val conn = URL(clean + path).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        if (token.isNotBlank()) conn.setRequestProperty("Authorization", "Bearer $token")
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream.bufferedReader().use { it.readText() }
            if (code !in 200..299) error("行情API错误 HTTP $code：${body.take(240)}")
            body
        } finally { conn.disconnect() }
    }

    suspend fun universe(base: String, token: String): List<StockInfo> = withContext(Dispatchers.IO) {
        val obj = org.json.JSONObject(get(base, "/v1/universe", token))
        val arr = obj.getJSONArray("stocks")
        (0 until arr.length()).map { i ->
            val x = arr.getJSONObject(i)
            StockInfo(x.getString("symbol"), x.optString("name", x.getString("symbol")),
                x.optString("industry", "未知"))
        }
    }

    suspend fun bars(base: String, token: String, symbol: String, start: String, end: String): List<Bar> =
        withContext(Dispatchers.IO) {
            val q = "?symbol=${enc(symbol)}&start=${enc(start)}&end=${enc(end)}"
            val obj = org.json.JSONObject(get(base, "/v1/bars$q", token))
            val arr: JSONArray = obj.getJSONArray("bars")
            (0 until arr.length()).map { i ->
                val x = arr.getJSONObject(i)
                Bar(symbol, x.optString("name", symbol), x.optString("industry", "未知"),
                    x.getString("date"), x.getDouble("open"), x.getDouble("high"),
                    x.getDouble("low"), x.getDouble("close"),
                    x.optDouble("adjClose", x.getDouble("close")),
                    x.optDouble("volume", 0.0), x.optDouble("amount", 0.0),
                    x.optBoolean("isSt", false))
            }
        }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}
