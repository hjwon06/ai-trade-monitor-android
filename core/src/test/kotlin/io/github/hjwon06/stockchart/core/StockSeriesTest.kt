package io.github.hjwon06.stockchart.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class StockSeriesTest {
    // 실제 자산 파일 그대로 읽는다. gradle 시험의 작업 폴더는 core/ 이다.
    private val raw = File("../app/src/main/assets/candles/005930.json").readText()
    private val series = StockSeries.parse(raw)

    @Test
    fun header() {
        assertEquals("005930", series.code)
        assertEquals("삼성전자", series.name)
        assertTrue(series.source.startsWith("KIS"))
    }

    @Test
    fun dailyCountAndLastCandle() {
        val d = series.candles.getValue(Period.D)
        assertEquals(365, d.size)
        assertEquals(Candle("20261202", 197300, 202500, 193100, 195500, 16838236), d.last())
    }

    @Test
    fun weeklyAndMonthlyArePresent() {
        assertEquals(180, series.candles.getValue(Period.W).size)
        assertTrue(series.candles.getValue(Period.M).isNotEmpty())
    }

    @Test
    fun missingPeriodIsEmpty() {
        val s = StockSeries.parse("""{"code":"1","name":"n","source":"s","D":[["20250102",1,2,1,2,3]]}""")
        assertEquals(1, s.candles.getValue(Period.D).size)
        assertTrue(s.candles.getValue(Period.W).isEmpty())
    }
}
