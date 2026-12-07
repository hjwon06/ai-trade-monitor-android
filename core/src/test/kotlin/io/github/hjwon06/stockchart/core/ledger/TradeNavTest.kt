package io.github.hjwon06.stockchart.core.ledger

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TradeNavTest {
    private fun m(idx: Int, side: Side = Side.BUY) =
        TradeMarker("ai", side, "2026-10-0$idx", idx, 10, 100.0, listOf(idx.toLong()))

    private val list = listOf(m(1), m(2, Side.SELL), m(3))

    @Test
    fun firstHasNextOnly() {
        val s = TradeNav.of(list, list[0])
        assertEquals(0, s.index)
        assertFalse(s.hasPrev)
        assertTrue(s.hasNext)
        assertEquals(list[1], s.next)
    }

    @Test
    fun middleHasBoth() {
        val s = TradeNav.of(list, list[1])
        assertEquals(1, s.index)
        assertEquals(list[0], s.prev)
        assertEquals(list[2], s.next)
    }

    @Test
    fun lastHasPrevOnly() {
        val s = TradeNav.of(list, list[2])
        assertEquals(2, s.index)
        assertEquals(list[1], s.prev)
        assertNull(s.next)
        assertFalse(s.hasNext)
    }

    @Test
    fun nothingSelectedHasNoNeighbours() {
        val s = TradeNav.of(list, null)
        assertEquals(-1, s.index)
        assertFalse(s.hasPrev)
        assertFalse(s.hasNext)
    }

    @Test
    fun selectedNotInListHasNoNeighbours() {
        val s = TradeNav.of(list, m(9))
        assertEquals(-1, s.index)
        assertFalse(s.hasPrev)
        assertFalse(s.hasNext)
    }

    @Test
    fun singleMarkerIsBothFirstAndLast() {
        val one = listOf(m(1))
        val s = TradeNav.of(one, one[0])
        assertEquals(0, s.index)
        assertFalse(s.hasPrev)
        assertFalse(s.hasNext)
    }

    @Test
    fun latestIsLastMarker() {
        assertEquals(list[2], TradeNav.latest(list))
    }

    @Test
    fun latestOfEmptyIsNull() {
        assertNull(TradeNav.latest(emptyList()))
    }

    @Test
    fun findReturnsMarkerWithSameDateAndSide() {
        assertEquals(list[1], TradeNav.find(list, "2026-10-02", Side.SELL))
    }

    @Test
    fun findReturnsNullWhenAbsent() {
        assertNull(TradeNav.find(list, "2026-10-09", Side.BUY))
        assertNull(TradeNav.find(list, "2026-10-02", Side.BUY))
        assertNull(TradeNav.find(emptyList(), "2026-10-01", Side.BUY))
    }

    @Test
    fun findSeparatesBuyAndSellOnSameDay() {
        val buy = TradeMarker("ai", Side.BUY, "2026-10-05", 1, 10, 100.0, listOf(1L))
        val sell = TradeMarker("ai", Side.SELL, "2026-10-05", 1, 5, 110.0, listOf(2L))
        val both = listOf(buy, sell)
        assertEquals(buy, TradeNav.find(both, "2026-10-05", Side.BUY))
        assertEquals(sell, TradeNav.find(both, "2026-10-05", Side.SELL))
    }

    @Test
    fun emptyListIsSafe() {
        assertEquals(-1, TradeNav.of(emptyList(), m(1)).index)
    }
}
