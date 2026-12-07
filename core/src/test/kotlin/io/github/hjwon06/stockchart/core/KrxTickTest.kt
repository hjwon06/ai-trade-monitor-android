package io.github.hjwon06.stockchart.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class KrxTickTest {
    private fun valid(v: Long) = v >= 1 && v % KrxTick.tick(v) == 0L

    @Test
    fun tickTableBoundaries() {
        val expected = listOf(
            1L to 1L, 1_999L to 1L, 2_000L to 5L, 4_995L to 5L, 5_000L to 10L, 19_990L to 10L,
            20_000L to 50L, 49_950L to 50L, 50_000L to 100L, 199_900L to 100L,
            200_000L to 500L, 499_500L to 500L, 500_000L to 1_000L, 1_000_000L to 1_000L,
        )
        for ((price, tick) in expected) assertEquals(tick, KrxTick.tick(price), "tick($price)")
    }

    @Test
    fun roundingUpCrossesBandBoundary() {
        assertEquals(200_000L, KrxTick.ceil(199_960.0))
        assertEquals(2_000L, KrxTick.ceil(1_999.2))
        assertEquals(199_900L, KrxTick.floor(199_960.0))
        assertEquals(1L, KrxTick.floor(0.4))
        assertEquals(1L, KrxTick.nearest(-5.0))
    }

    @Test
    fun sweepAllResultsAreValidAndOrdered() {
        var prevNearest = 0L
        var prevX = 0.0
        for (i in 1..1_100_000) {
            for (frac in doubleArrayOf(0.0, 0.3, 0.5, 0.8)) {
                val x = i + frac
                val f = KrxTick.floor(x)
                val c = KrxTick.ceil(x)
                val n = KrxTick.nearest(x)
                assertTrue(valid(f) && valid(c) && valid(n), "있을 수 없는 값 x=$x floor=$f ceil=$c nearest=$n")
                assertTrue(c >= x && x >= f, "ceil/floor 어긋남 x=$x floor=$f ceil=$c")
                assertTrue(n == f || n == c, "nearest 가 floor/ceil 밖 x=$x")
                assertTrue(n >= prevNearest, "nearest 가 줄었다: x=$prevX -> $prevNearest, x=$x -> $n")
                prevNearest = n
                prevX = x
            }
        }
    }
}
