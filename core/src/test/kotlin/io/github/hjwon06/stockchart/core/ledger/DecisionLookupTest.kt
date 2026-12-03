package io.github.hjwon06.stockchart.core.ledger

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class DecisionLookupTest {
    private fun d(id: Long, action: Side, strategy: String = "ai", code: String = "A", date: String = "2026-10-01") =
        Decision(id, date, "am", strategy, code, action, 0.5, emptyList(), emptyList())

    private fun t(side: Side, source: String? = null, strategy: String = "ai", code: String = "A", date: String = "2026-10-01") =
        Trade(1, strategy, date, "${date}T09:00:00+09:00", code, side, 1, 100, 100, 0, 0, source)

    private val lookup = DecisionLookup(
        listOf(
            d(10, Side.BUY),
            d(12, Side.BUY), // 같은 키에서 id 가 가장 큰 것
            d(11, Side.BUY),
            d(20, Side.SELL),
            d(30, Side.BUY, strategy = "team"),
        ),
    )

    @Test
    fun picksHighestIdForSameBookCodeDateAndSide() {
        assertEquals(12L, lookup.find(t(Side.BUY))!!.id)
        assertEquals(20L, lookup.find(t(Side.SELL, source = "decision"))!!.id)
    }

    @Test
    fun otherBookCodeDateOrSideDoNotMatch() {
        assertEquals(30L, lookup.find(t(Side.BUY, strategy = "team"))!!.id)
        assertNull(lookup.find(t(Side.SELL, strategy = "team")))
        assertNull(lookup.find(t(Side.BUY, code = "B")))
        assertNull(lookup.find(t(Side.BUY, date = "2026-10-02")))
    }

    @Test
    fun forcedSellHasNoDecisionEvenWhenASellDecisionExists() {
        assertNull(lookup.find(t(Side.SELL, source = "forced")))
    }

    @Test
    fun otherExitSourcesStillLookUpTheSellDecision() {
        for (s in listOf("take_profit", "stop_loss", "max_hold", "watch_stop", "breakeven")) {
            assertNull(lookup.find(t(Side.SELL, source = s)), s)
        }
        assertEquals(20L, lookup.find(t(Side.SELL, source = "decision"))!!.id)
    }
}
