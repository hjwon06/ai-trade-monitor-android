package io.github.hjwon06.stockchart.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

class ChartGeometryTest {
    private fun candle(low: Long, high: Long) = Candle("20240101", low, high, low, high, 1)

    @Test
    fun zoomKeepsFocusBar() {
        val vp = Viewport(100f, 60f)
        val ratio = 0.5f
        val before = vp.first + ratio * vp.count
        for (factor in listOf(2f, 0.5f, 1.3f)) {
            val z = ChartGeometry.zoom(vp, factor, ratio, 500)
            val after = z.first + ratio * z.count
            assertTrue(abs(before - after) < 0.01, "factor=$factor before=$before after=$after")
        }
        // 포커스가 가장자리가 아닌 다른 비율에서도 유지
        val z = ChartGeometry.zoom(vp, 2f, 0.25f, 500)
        assertEquals(100f + 0.25f * 60f, z.first + 0.25f * z.count, 0.01f)
        assertEquals(30f, z.count, 0.001f)
    }

    @Test
    fun clampBounds() {
        // 1) 봉 수 하한 20
        assertEquals(20f, ChartGeometry.clamp(Viewport(0f, 5f), 500).count, 0f)
        // 2) 봉 수 상한 min(300, size)
        assertEquals(300f, ChartGeometry.clamp(Viewport(0f, 999f), 500).count, 0f)
        assertEquals(250f, ChartGeometry.clamp(Viewport(0f, 999f), 250).count, 0f)
        // 3) first 0 ~ size-count
        assertEquals(0f, ChartGeometry.clamp(Viewport(-7f, 60f), 500).first, 0f)
        assertEquals(440f, ChartGeometry.clamp(Viewport(999f, 60f), 500).first, 0f)
        // 4) size < 20 이면 전부
        val small = ChartGeometry.clamp(Viewport(3f, 60f), 12)
        assertEquals(0f, small.first, 0f)
        assertEquals(12f, small.count, 0f)
    }

    @Test
    fun panMovesAndClamps() {
        assertEquals(15f, ChartGeometry.pan(Viewport(10f, 60f), 5f, 500).first, 0f)
        assertEquals(0f, ChartGeometry.pan(Viewport(10f, 60f), -50f, 500).first, 0f)
        assertEquals(440f, ChartGeometry.pan(Viewport(10f, 60f), 900f, 500).first, 0f)
    }

    @Test
    fun priceRangeAddsSixPercent() {
        val candles = listOf(candle(100, 150), candle(90, 120), candle(110, 200), candle(1, 999))
        // 0..2 만 본다 → 최저 90, 최고 200, 폭 110, 여백 6.6
        val r = ChartGeometry.priceRange(candles, 0, 2)
        assertEquals(90.0 - 6.6, r.min, 1e-9)
        assertEquals(200.0 + 6.6, r.max, 1e-9)
        // 범위 밖 인덱스는 잘라낸다
        val all = ChartGeometry.priceRange(candles, -5, 99)
        assertEquals(1.0 - 998 * 0.06, all.min, 1e-9)
        // 한 가격뿐이어도 높이가 생긴다
        val flat = ChartGeometry.priceRange(listOf(candle(100, 100)), 0, 0)
        assertTrue(flat.max > flat.min)
    }

    @Test
    fun niceTicksStepIsOneTwoFiveTimesPowerOfTen() {
        val cases = listOf(
            0.0 to 10.0, 93.4 to 207.0, 51_300.0 to 68_900.0, 0.0012 to 0.0193, 1_000_000.0 to 7_300_000.0,
        )
        for ((lo, hi) in cases) {
            val t = ChartGeometry.niceTicks(lo, hi, 4)
            assertTrue(t.size >= 2, "눈금이 2개 미만: $lo..$hi -> ${t.toList()}")
            val step = t[1] - t[0]
            val k = 10.0.pow(floor(log10(step) + 1e-9))
            val mant = step / k
            assertTrue(listOf(1.0, 2.0, 5.0).any { abs(mant - it) < 1e-6 }, "간격 $step 가수 $mant ($lo..$hi)")
            for (i in 1 until t.size) assertEquals(step, t[i] - t[i - 1], step * 1e-6)
            assertTrue(t.first() >= lo - 1e-9 && t.last() <= hi + 1e-9, "범위 밖 눈금 ${t.toList()}")
        }
        // 손계산: 0..10, n=4 → raw 2.5 → 5 → 0, 5, 10
        assertEquals(listOf(0.0, 5.0, 10.0), ChartGeometry.niceTicks(0.0, 10.0, 4).toList())
        assertEquals(0, ChartGeometry.niceTicks(5.0, 5.0).size)
    }
}
