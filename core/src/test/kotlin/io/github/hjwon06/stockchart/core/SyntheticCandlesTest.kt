package io.github.hjwon06.stockchart.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SyntheticCandlesTest {
    @Test
    fun sameSeedSameResult() {
        assertEquals(SyntheticCandles.generate(2_000, 42L), SyntheticCandles.generate(2_000, 42L))
    }

    @Test
    fun differentSeedDiffers() {
        assertNotEquals(SyntheticCandles.generate(200, 1L), SyntheticCandles.generate(200, 2L))
    }

    @Test
    fun countIsHonoured() {
        assertEquals(96_720, SyntheticCandles.generate(96_720, 7L).size)
        assertEquals(0, SyntheticCandles.generate(0, 7L).size)
    }

    @Test
    fun everyCandleIsConsistent() {
        for ((i, c) in SyntheticCandles.generate(96_720, 7L).withIndex()) {
            assertTrue(c.high >= maxOf(c.open, c.close), "[$i] 고가 < max(시,종): $c")
            assertTrue(minOf(c.open, c.close) >= c.low, "[$i] min(시,종) < 저가: $c")
            assertTrue(c.low > 0, "[$i] 저가 <= 0: $c")
        }
    }

    @Test
    fun datesAreStrictlyIncreasing() {
        val c = SyntheticCandles.generate(1_000, 3L)
        for (i in 1 until c.size) assertTrue(c[i].date > c[i - 1].date, "[$i] ${c[i - 1].date} -> ${c[i].date}")
    }
}
