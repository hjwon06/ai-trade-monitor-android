package io.github.hjwon06.stockchart.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PriceFormatTest {
    @Test
    fun won() {
        assertEquals("195,500", PriceFormat.won(195500))
        assertEquals("999", PriceFormat.won(999))
        assertEquals("1,000,000", PriceFormat.won(1_000_000))
    }

    @Test
    fun signedWon() {
        assertEquals("+2,300", PriceFormat.signedWon(2300))
        assertEquals("-1,500", PriceFormat.signedWon(-1500))
        assertEquals("0", PriceFormat.signedWon(0))
    }

    @Test
    fun pct() {
        assertEquals("+1.19%", PriceFormat.pct(2300, 193200))
        assertEquals("-2.50%", PriceFormat.pct(-500, 20000))
        assertEquals("0.00%", PriceFormat.pct(0, 193200))
        assertEquals("0.00%", PriceFormat.pct(1, 193200))
        assertEquals("0.00%", PriceFormat.pct(5, 0))
    }
}
