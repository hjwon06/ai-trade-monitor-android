package io.github.hjwon06.stockchart.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StockSeriesTest {
    // 손으로 만든 가짜 일봉 자원(core/src/test/resources/candles/fake_series.json)을 읽는다.
    // 앱 자산의 실제 시세 파일은 공개판에 없으므로 읽지 않는다. 형식은 앱 일봉 파일과 같다.
    private val raw = checkNotNull(javaClass.getResource("/candles/fake_series.json")) {
        "시험 자원 candles/fake_series.json 이 없다"
    }.readText()
    private val series = StockSeries.parse(raw)

    @Test
    fun header() {
        assertEquals("TEST01", series.code)
        assertEquals("시험 종목", series.name)
        assertTrue(series.source.startsWith("가짜"))
    }

    @Test
    fun dailyCountAndLastCandle() {
        val d = series.candles.getValue(Period.D)
        assertEquals(7, d.size)
        assertEquals(Candle("20260709", 10450, 10800, 10300, 10700, 83000), d.last())
    }

    @Test
    fun weeklyAndMonthlyAreEmpty() {
        assertTrue(series.candles.getValue(Period.W).isEmpty())
        assertTrue(series.candles.getValue(Period.M).isEmpty())
    }

    @Test
    fun missingPeriodIsEmpty() {
        val s = StockSeries.parse("""{"code":"1","name":"n","source":"s","D":[["20250102",1,2,1,2,3]]}""")
        assertEquals(1, s.candles.getValue(Period.D).size)
        assertTrue(s.candles.getValue(Period.W).isEmpty())
    }
}
