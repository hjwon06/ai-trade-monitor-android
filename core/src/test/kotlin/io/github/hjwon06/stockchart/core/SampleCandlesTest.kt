package io.github.hjwon06.stockchart.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class SampleCandlesTest {
    private val compact = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val fills = listOf(
        "2026-03-10" to 70_000L,
        "2026-03-10" to 71_500L,
        "2026-05-04" to 64_000L,
        "2026-09-15" to 82_000L,
        "2026-12-01" to 90_000L,
    )

    private fun build(code: String = "005930", f: List<Pair<String, Long>> = fills, end: String = "2026-12-04", price: Long? = 91_000L) =
        SampleCandles.build(code, f, end, price)

    @Test
    fun sameInputSameResult() {
        assertEquals(build(), build())
    }

    @Test
    fun differentCodeDifferentPath() {
        assertNotEquals(build("005930").map { it.close }, build("000660").map { it.close })
    }

    @Test
    fun fillsStayInsideLowHigh() {
        val byDate = build().associateBy { it.date }
        for ((d, p) in fills) {
            val c = byDate.getValue(d.replace("-", ""))
            assertTrue(c.low <= p && p <= c.high, "$d $p 가 ${c.low}~${c.high} 밖")
        }
    }

    @Test
    fun candleShapeRules() {
        for (code in listOf("005930", "000660", "035420")) {
            for ((i, c) in build(code).withIndex()) {
                assertTrue(c.high >= maxOf(c.open, c.close), "[$i] 고가 < max(시,종): $c")
                assertTrue(minOf(c.open, c.close) >= c.low, "[$i] min(시,종) < 저가: $c")
                assertTrue(c.low > 0, "[$i] 저가 <= 0: $c")
                assertTrue(c.volume > 0, "[$i] 거래량 <= 0: $c")
            }
        }
    }

    @Test
    fun weekdaysOnlyAscendingNoDuplicates() {
        val dates = build().map { LocalDate.parse(it.date, compact) }
        for (d in dates) assertTrue(d.dayOfWeek != DayOfWeek.SATURDAY && d.dayOfWeek != DayOfWeek.SUNDAY, "주말: $d")
        for (i in 1 until dates.size) assertTrue(dates[i].isAfter(dates[i - 1]), "순서/중복: ${dates[i - 1]} ${dates[i]}")
    }

    @Test
    fun startsFortyTradingDaysBeforeFirstFillAndIncludesEndDate() {
        val c = build()
        val firstIdx = c.indexOfFirst { it.date == "20260310" }
        assertEquals(40, firstIdx)
        assertEquals("20261204", c.last().date)
    }

    @Test
    fun endDateOnWeekendSnapsToFriday() {
        assertEquals("20261204", build(end = "2026-12-06").last().date)
    }

    @Test
    fun singleFill() {
        val c = build(f = listOf("2026-06-17" to 50_000L), end = "2026-06-30", price = null)
        assertEquals("20260630", c.last().date)
        val day = c.first { it.date == "20260617" }
        assertTrue(day.low <= 50_000 && 50_000 <= day.high)
        assertEquals(50_000L, day.close)
        assertTrue(c.size > 40)
    }

    @Test
    fun multipleFillsSameDayAllInside() {
        val f = listOf("2026-06-17" to 50_000L, "2026-06-17" to 53_000L, "2026-06-17" to 48_000L)
        val day = build(f = f, end = "2026-06-18", price = null).first { it.date == "20260617" }
        for ((_, p) in f) assertTrue(day.low <= p && p <= day.high, "$p 가 ${day.low}~${day.high} 밖")
    }

    @Test
    fun endPriceBecomesLastClose() {
        assertEquals(91_000L, build(price = 91_000L).last().close)
        // 마지막 매매일이 endDate 와 같아도 endPrice 가 이긴다
        val same = build(end = "2026-12-01", price = 88_888L)
        assertEquals(88_888L, same.last().close)
        assertTrue(same.last().low <= 90_000L && 90_000L <= same.last().high)
    }

    @Test
    fun stockFillsGiveOnlyValidTickPrices() {
        for (code in listOf("005930", "000660", "035420")) {
            for ((i, c) in build(code).withIndex()) {
                for (v in listOf(c.open, c.high, c.low, c.close)) {
                    assertTrue(v >= 1 && v % KrxTick.tick(v) == 0L, "[$code $i] 호가 단위에 안 맞는 값 $v: $c")
                }
            }
        }
    }

    @Test
    fun etfTickFillStaysInsideAndRestIsValid() {
        val etf = 52_345L
        val candles = build(f = listOf("2026-06-17" to etf), end = "2026-06-30", price = null)
        val day = candles.first { it.date == "20260617" }
        assertTrue(day.low <= etf && etf <= day.high, "$etf 가 ${day.low}~${day.high} 밖")
        for ((i, c) in candles.withIndex()) {
            // 앵커(52,345)와 그 값을 그대로 이어받는 다음 날 시가만 예외, 나머지 만든 값은 있을 수 있는 값
            for (v in listOf(c.open, c.high, c.low, c.close)) {
                assertTrue(v == etf || (v >= 1 && v % KrxTick.tick(v) == 0L), "[$i] 호가 단위에 안 맞는 값 $v: $c")
            }
        }
    }

    @Test
    fun noFillsGivesEmpty() {
        assertTrue(SampleCandles.build("005930", emptyList(), "2026-12-04", 1_000L).isEmpty())
    }
}
