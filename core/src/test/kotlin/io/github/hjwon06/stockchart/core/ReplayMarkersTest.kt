package io.github.hjwon06.stockchart.core

import io.github.hjwon06.stockchart.core.ledger.Side
import io.github.hjwon06.stockchart.core.ledger.TradeMarker
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class ReplayMarkersTest {
    private fun marker(index: Int) = TradeMarker("ai", Side.BUY, "2026-01-%02d".format(index + 1), index, 1, 100.0, listOf(index.toLong()))

    private val markers = listOf(marker(3), marker(3), marker(10), marker(20))

    @Test
    fun onlyMarkersUpToCursor() {
        assertEquals(0, ReplayMarkers.countUpTo(markers, 2))
        assertEquals(2, ReplayMarkers.countUpTo(markers, 3)) // 같은 봉은 그 봉이 재생되는 순간부터
        assertEquals(3, ReplayMarkers.countUpTo(markers, 19))
        assertEquals(4, ReplayMarkers.countUpTo(markers, 20))
        assertEquals(listOf(3, 3, 10), ReplayMarkers.upTo(markers, 15).map { it.candleIndex })
    }

    @Test
    fun allShownReturnsSameListAndEmptyIsSafe() {
        assertSame(markers, ReplayMarkers.upTo(markers, 99))
        assertEquals(0, ReplayMarkers.countUpTo(emptyList(), 5))
    }
}
