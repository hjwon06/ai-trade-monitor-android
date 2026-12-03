package io.github.hjwon06.stockchart.core.ledger

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TradeMarkersTest {
    private fun t(
        id: Long,
        side: Side,
        qty: Long,
        price: Long,
        date: String,
        strategy: String = "ai",
        code: String = "A",
    ) = Trade(id, strategy, date, "${date}T09:00:00+09:00", code, side, qty, price, qty * price, 0, 0, null)

    private val candles = listOf("20261001", "20261002", "20261005")

    @Test
    fun twoBuysSameDayBecomeOneMarkerWithWeightedAverage() {
        val set = TradeMarkers.build(
            "A",
            listOf(t(1, Side.BUY, 10, 100, "2026-10-02"), t(2, Side.BUY, 30, 200, "2026-10-02")),
            setOf("ai"),
            candles,
        )
        val m = set.markers.single()
        assertEquals(1, m.candleIndex)
        assertEquals(40L, m.qty)
        assertEquals(175.0, m.avgPrice, 1e-9) // (10*100 + 30*200) / 40
        assertEquals(listOf(1L, 2L), m.rowIds)
        assertEquals(0, set.droppedMarkers)
    }

    @Test
    fun dateNotInCandlesIsDroppedAndCounted() {
        val set = TradeMarkers.build(
            "A",
            listOf(
                t(1, Side.BUY, 1, 100, "2026-10-01"),
                t(2, Side.BUY, 1, 100, "2026-09-30"),
                t(3, Side.SELL, 1, 100, "2026-09-30"),
                t(4, Side.BUY, 1, 100, "2026-10-03"), // 주말 · 캔들 없음
            ),
            setOf("ai"),
            candles,
        )
        assertEquals(listOf(1L), set.markers.flatMap { it.rowIds })
        assertEquals(3, set.droppedMarkers) // 09-30 매수 · 09-30 매도 · 10-03 매수
        assertEquals(3, set.droppedRows)
    }

    @Test
    fun separatesBooksAndSidesAndFiltersCodeBooksAndZeroQty() {
        val set = TradeMarkers.build(
            "A",
            listOf(
                t(1, Side.BUY, 1, 100, "2026-10-01"),
                t(2, Side.BUY, 1, 100, "2026-10-01", strategy = "team"),
                t(3, Side.SELL, 1, 120, "2026-10-01"),
                t(4, Side.BUY, 1, 100, "2026-10-01", strategy = "rules"), // 장부 집합 밖
                t(5, Side.BUY, 1, 100, "2026-10-01", code = "B"), // 다른 종목
                t(6, Side.BUY, 0, 100, "2026-10-01"), // 0주
            ),
            setOf("ai", "team"),
            candles,
        )
        assertEquals(3, set.markers.size)
        assertEquals(
            setOf(Triple("ai", Side.BUY, listOf(1L)), Triple("team", Side.BUY, listOf(2L)), Triple("ai", Side.SELL, listOf(3L))),
            set.markers.map { Triple(it.strategy, it.side, it.rowIds) }.toSet(),
        )
        assertTrue(set.markers.all { it.candleIndex == 0 && it.date == "2026-10-01" })
    }
}
