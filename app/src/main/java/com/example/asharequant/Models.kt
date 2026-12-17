package com.example.asharequant

data class Bar(
    val symbol: String, val name: String = "", val industry: String = "未知",
    val date: String, val open: Double, val high: Double, val low: Double,
    val close: Double, val adjClose: Double, val volume: Double,
    val amount: Double, val isSt: Boolean = false
)
data class StockInfo(val symbol: String, val name: String, val industry: String = "未知")
data class Signal(
    val symbol: String, val name: String, val industry: String,
    val score: Double, val trend: Double, val momentum: Double,
    val maStructure: Double, val volume: Double, val lowVol: Double,
    val close: Double
)
data class Trade(
    val date: String, val symbol: String, val side: String,
    val shares: Int, val price: Double, val fee: Double
)
data class Holding(val symbol: String, val shares: Int, val avgCost: Double, val buyDate: String)
data class BacktestResult(
    val nav: List<Pair<String, Double>>, val trades: List<Trade>,
    val totalReturn: Double, val annualReturn: Double,
    val maxDrawdown: Double, val annualVolatility: Double, val sharpe: Double
)
