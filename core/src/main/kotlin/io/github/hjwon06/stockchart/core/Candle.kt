package io.github.hjwon06.stockchart.core

/** 봉 하나. [date] 는 일·주·월봉이면 yyyyMMdd, 1분봉이면 yyyyMMddHHmm. */
data class Candle(
    val date: String,
    val open: Long,
    val high: Long,
    val low: Long,
    val close: Long,
    val volume: Long,
)
