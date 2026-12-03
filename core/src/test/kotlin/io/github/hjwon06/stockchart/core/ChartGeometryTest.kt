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

    @Test
    fun priceRangeIntoMatchesPriceRange() {
        val candles = listOf(candle(100, 150), candle(90, 120), candle(110, 200), candle(1, 999))
        val out = MutablePriceRange()
        // 일반 · 범위 밖 잘림 · 한 가격 · 빈 구간 모두 기존 함수와 같아야 한다 (그릇은 계속 재사용)
        val cases = listOf(Triple(0, 2, candles), Triple(-5, 99, candles), Triple(0, 0, listOf(candle(100, 100))), Triple(3, 1, candles))
        for ((from, to, list) in cases) {
            val expected = ChartGeometry.priceRange(list, from, to)
            ChartGeometry.priceRangeInto(list, from, to, out)
            assertEquals(expected.min, out.min, 0.0, "min $from..$to")
            assertEquals(expected.max, out.max, 0.0, "max $from..$to")
        }
    }

    @Test
    fun niceTicksIntoMatchesNiceTicks() {
        val out = DoubleArray(16)
        val cases = listOf(0.0 to 10.0, 93.4 to 207.0, 51_300.0 to 68_900.0, 0.0012 to 0.0193, 1_000_000.0 to 7_300_000.0)
        for ((lo, hi) in cases) {
            val expected = ChartGeometry.niceTicks(lo, hi, 4)
            val n = ChartGeometry.niceTicksInto(lo, hi, 4, out)
            assertEquals(expected.toList(), out.take(n), "$lo..$hi")
        }
        // 잘못된 구간은 0개
        assertEquals(0, ChartGeometry.niceTicksInto(5.0, 5.0, 4, out))
        assertEquals(0, ChartGeometry.niceTicksInto(Double.NaN, 5.0, 4, out))
    }

    @Test
    fun intoVersionsRespectBufferAndClampHelpers() {
        // 그릇이 작으면 앞에서 그 길이만큼만
        val small = DoubleArray(2)
        assertEquals(2, ChartGeometry.niceTicksInto(0.0, 10.0, 4, small))
        assertEquals(listOf(0.0, 5.0), small.toList())
        // 숫자판 clamp 는 Viewport 판과 같다
        for ((f, c, size) in listOf(Triple(-7f, 60f, 500), Triple(999f, 5f, 500), Triple(3f, 60f, 12), Triple(3f, 60f, 0))) {
            val vp = ChartGeometry.clamp(Viewport(f, c), size)
            val count = ChartGeometry.clampCount(c, size)
            assertEquals(vp.count, count, 0f)
            assertEquals(vp.first, ChartGeometry.clampFirst(f, count, size), 0f)
        }
    }
}
