package io.github.hjwon06.stockchart.core

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Random

/** 성능 시험용 가짜 1분봉. **실제 시세가 아니다.** */
object SyntheticCandles {
    private val STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMddHHmm")
    private val START: LocalDateTime = LocalDateTime.of(2026, 1, 2, 9, 0)
    private const val START_PRICE = 100_000L

    /**
     * 시드 고정 랜덤워크 1분봉 [count]개. 같은 (count, seed) 는 항상 같은 결과.
     * 봉마다 고가 >= max(시, 종) >= min(시, 종) >= 저가 >= 1 을 지킨다.
     * 날짜는 장 시간을 따지지 않고 1분씩 이어 붙인다.
     */
    fun generate(count: Int, seed: Long): List<Candle> {
        require(count >= 0) { "count 는 0 이상: $count" }
        val rnd = Random(seed)
        val out = ArrayList<Candle>(count)
        var prevClose = START_PRICE
        for (i in 0 until count) {
            val open = prevClose
            val close = maxOf(1L, open + Math.round(rnd.nextGaussian() * open * 0.001))
            val high = maxOf(open, close) + Math.round(Math.abs(rnd.nextGaussian()) * open * 0.0005)
            val low = maxOf(1L, minOf(open, close) - Math.round(Math.abs(rnd.nextGaussian()) * open * 0.0005))
            val volume = 100L + rnd.nextInt(10_000)
            out.add(Candle(START.plusMinutes(i.toLong()).format(STAMP), open, high, low, close, volume))
            prevClose = close
        }
        return out
    }
}
