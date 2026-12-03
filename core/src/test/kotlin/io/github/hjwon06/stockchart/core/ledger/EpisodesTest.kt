package io.github.hjwon06.stockchart.core.ledger

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EpisodesTest {
    private fun resource(name: String): String =
        javaClass.getResource("/ledger/$name")!!.readText()

    private val expected: JsonObject = Json.parseToJsonElement(resource("expected.json")).jsonObject
    private val trades = LedgerParser.parseTrades(resource("trades.json")).entries

    private fun t(
        id: Long,
        side: Side,
        qty: Long,
        amount: Long,
        code: String = "A",
        strategy: String = "ai",
        date: String = "2026-10-01",
        fee: Long = 0,
        tax: Long = 0,
        source: String? = null,
    ) = Trade(id, strategy, date, "${date}T09:00:00+09:00", code, side, qty, amount / maxOf(qty, 1), amount, fee, tax, source)

    @Test
    fun serverEpisodeCountsMatchExpected() {
        val all = Episodes.build(trades)
        val exp = expected.getValue("episodes").jsonObject
        assertTrue(exp.isNotEmpty())
        for ((book, e) in exp) {
            val o = e.jsonObject
            val s = Episodes.summarize(Episodes.forBook(all, book))
            assertEquals(o.getValue("closed").jsonPrimitive.int, s.closed, "$book closed")
            assertEquals(o.getValue("wins").jsonPrimitive.int, s.wins, "$book wins")
            o["open"]?.let { assertEquals(it.jsonPrimitive.int, s.open, "$book open") }
            o["realized_pnl"]?.let { assertEquals(it.jsonPrimitive.long, s.realizedPnl, "$book realized_pnl") }
        }
    }

    @Test
    fun aiClosedRowByRow() {
        val closed = Episodes.closed(Episodes.forBook(Episodes.build(trades), "ai"))
        val exp = expected.getValue("ai_closed").jsonArray
        assertEquals(exp.size, closed.size)
        exp.forEachIndexed { i, el ->
            val o = el.jsonObject
            val e = closed[i]
            val w = "ai_closed[$i] ${o.getValue("code").jsonPrimitive.content}"
            assertEquals(o.getValue("code").jsonPrimitive.content, e.code, w)
            assertEquals(o.getValue("bought").jsonPrimitive.content, e.firstBuyDate, "$w bought")
            assertEquals(o.getValue("sold").jsonPrimitive.content, e.lastSellDate, "$w sold")
            assertEquals(o.getValue("qty").jsonPrimitive.long, e.boughtQty, "$w qty")
            assertEquals(o.getValue("buy_amount").jsonPrimitive.long, e.buyAmount, "$w buy_amount")
            assertEquals(o.getValue("sell_amount").jsonPrimitive.long, e.sellAmount, "$w sell_amount")
            assertEquals(o.getValue("cost").jsonPrimitive.long, e.cost, "$w cost")
            assertEquals(o.getValue("pnl").jsonPrimitive.long, e.pnl, "$w pnl")
            assertEquals(o.getValue("return_pct").jsonPrimitive.content.toDouble(), e.returnPct, 1e-9, "$w return_pct")
            assertEquals(o.getValue("exit").jsonPrimitive.content, e.exit, "$w exit")
        }
    }

    @Test
    fun halfTakeProfitThenRestSold() {
        val eps = Episodes.build(
            listOf(
                t(1, Side.BUY, 10, 1000, fee = 1),
                t(2, Side.SELL, 5, 550, fee = 1, tax = 2, source = "take_profit"),
                t(3, Side.SELL, 5, 450, fee = 1, tax = 1, source = "decision"),
            ),
        )
        assertEquals(1, eps.size)
        val e = eps[0]
        assertTrue(e.closed)
        assertEquals(3, e.rows.size)
        assertEquals(1000, e.buyAmount)
        assertEquals(1000, e.sellAmount)
        assertEquals(6, e.cost)
        assertEquals(-6, e.pnl)
        assertEquals(-0.6, e.returnPct, 1e-9)
        assertEquals("decision", e.exit) // 마지막 매도 행이 기준
        assertFalse(e.won)
    }

    @Test
    fun zeroPnlIsNotAWin() {
        val e = Episodes.build(listOf(t(1, Side.BUY, 1, 100), t(2, Side.SELL, 1, 100))).single()
        assertTrue(e.closed)
        assertEquals(0, e.pnl)
        assertFalse(e.won)
        assertEquals(0, Episodes.summarize(listOf(e)).wins)
    }

    @Test
    fun halfTakeProfitLeavesEpisodeOpen() {
        val e = Episodes.build(
            listOf(
                t(1, Side.BUY, 10, 1000),
                t(2, Side.SELL, 5, 550, source = "take_profit"),
            ),
        ).single()
        assertFalse(e.closed)
        assertEquals(5, e.remainingQty)
        assertEquals("take_profit", e.exit)
    }

    @Test
    fun twoBuysThenOneSell() {
        val e = Episodes.build(
            listOf(
                t(1, Side.BUY, 3, 300, date = "2026-10-01", fee = 1),
                t(2, Side.BUY, 7, 1400, date = "2026-10-02", fee = 2),
                t(3, Side.SELL, 10, 2000, date = "2026-10-05", fee = 3, tax = 4, source = "stop_loss"),
            ),
        ).single()
        assertTrue(e.closed)
        assertEquals("2026-10-01", e.firstBuyDate)
        assertEquals("2026-10-05", e.lastSellDate)
        assertEquals(10, e.boughtQty)
        assertEquals(1700, e.buyAmount)
        assertEquals(10, e.cost)
        assertEquals(290, e.pnl)
        assertEquals(17.06, e.returnPct, 1e-9) // 290 / 1700 = 17.0588...
        assertEquals("stop_loss", e.exit)
        assertTrue(e.won)
    }

    @Test
    fun sameDayBuyAndSell() {
        val e = Episodes.build(
            listOf(
                t(1, Side.BUY, 4, 400, date = "2026-10-08"),
                t(2, Side.SELL, 4, 360, date = "2026-10-08", source = "watch_stop"),
            ),
        ).single()
        assertTrue(e.closed)
        assertEquals("2026-10-08", e.firstBuyDate)
        assertEquals("2026-10-08", e.lastSellDate)
        assertEquals(-40, e.pnl)
    }

    @Test
    fun zeroAndNegativeQtyRowsAreIgnored() {
        val eps = Episodes.build(
            listOf(
                t(1, Side.BUY, 0, 0),
                t(2, Side.SELL, -1, 0),
                t(3, Side.BUY, 5, 500),
                t(4, Side.SELL, 0, 0),
                t(5, Side.SELL, 5, 550),
            ),
        )
        assertEquals(1, eps.size)
        assertEquals(listOf(3L, 5L), eps[0].rows.map { it.id })
        assertTrue(eps[0].closed)
    }

    @Test
    fun episodeStillOpenAtEnd() {
        val eps = Episodes.build(listOf(t(1, Side.BUY, 4, 400), t(2, Side.BUY, 6, 660)))
        val e = eps.single()
        assertFalse(e.closed)
        assertEquals(10, e.remainingQty)
        assertNull(e.lastSellDate)
        assertNull(e.exit)
        val s = Episodes.summarize(eps)
        assertEquals(EpisodeSummary(closed = 0, wins = 0, open = 1, realizedPnl = 0), s)
    }

    @Test
    fun booksAndCodesStaySeparate() {
        val eps = Episodes.build(
            listOf(
                t(1, Side.BUY, 5, 500, strategy = "ai"),
                t(2, Side.BUY, 5, 500, strategy = "team"),
                t(3, Side.BUY, 5, 500, strategy = "ai", code = "B"),
                t(4, Side.SELL, 5, 600, strategy = "team"), // team 의 A 만 닫힌다
                t(5, Side.BUY, 2, 220, strategy = "team"), // 닫힌 뒤 다시 열린다
            ),
        )
        assertEquals(listOf(1L, 2L, 3L, 5L), eps.map { it.rows.first().id })
        assertEquals(EpisodeSummary(0, 0, 2, 0), Episodes.summarize(Episodes.forBook(eps, "ai")))
        assertEquals(EpisodeSummary(1, 1, 1, 100), Episodes.summarize(Episodes.forBook(eps, "team")))
    }

    @Test
    fun forcedSellIsForcedExit() {
        val e = Episodes.build(
            listOf(t(1, Side.BUY, 1, 100, strategy = "ma_rule"), t(2, Side.SELL, 1, 90, strategy = "ma_rule", source = "forced")),
        ).single()
        assertEquals("forced", e.exit)
    }
}
