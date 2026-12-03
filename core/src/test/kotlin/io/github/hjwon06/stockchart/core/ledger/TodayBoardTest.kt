package io.github.hjwon06.stockchart.core.ledger

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class TodayBoardTest {
    private fun asset(name: String): String = File("../app/src/main/assets/ledger/$name").readText()

    private val books = LedgerParser.parseBooks(asset("books.json"))
    private val trades = LedgerParser.parseTrades(asset("trades.json"))
    private val today = LedgerParser.parseToday(asset("today.json"))
    private val holdings = LedgerParser.parseHoldings(asset("holdings.json"))
    private val expected = Json.parseToJsonElement(
        javaClass.getResource("/ledger/expected.json")!!.readText(),
    ).jsonObject

    private val board = TodayBoard.build(books, trades, today, holdings)

    @Test
    fun decemberAiMarginAndClosedCountMatchExpected() {
        val dec = expected.getValue("monthly").jsonObject.getValue("ai").jsonArray
            .map { it.jsonObject }.single { it.getValue("month").jsonPrimitive.content == "2026-12" }
        assertEquals("2026-12", board.month)
        assertEquals(dec.getValue("margin_won").jsonPrimitive.long, board.marginWon)
        assertEquals(dec.getValue("trades").jsonPrimitive.int, board.closedTrades)
        assertEquals(dec.getValue("avg_trade_pct").jsonPrimitive.content.toDouble(), board.avgTradePct!!, 0.01)
    }

    @Test
    fun rankingIsDescendingByReturnAndCoversEveryBook() {
        assertEquals(books.strategies.size, board.ranking.size)
        assertEquals((1..board.ranking.size).toList(), board.ranking.map { it.rank })
        assertEquals(board.ranking.map { it.returnPct }.sortedDescending(), board.ranking.map { it.returnPct })
        assertEquals(books.strategies.map { it.name }.toSet(), board.ranking.map { it.name }.toSet())
    }

    @Test
    fun holdingsTotalIsSumOfItems() {
        val h = board.holdings
        assertEquals(holdings.items.size, h.count)
        assertEquals(holdings.items.sumOf { it.qty * it.avg }, h.buyWon)
        assertEquals(holdings.items.sumOf { it.qty * it.price }, h.evalWon)
        assertEquals(h.evalWon - h.buyWon, h.pnlWon)
        assertEquals(holdings.cash, h.cash)
    }

    @Test
    fun otherBooksExcludeAiAndMatchTheirOwnMonthRow() {
        assertEquals(books.strategies.size - 1, board.otherBooks.size)
        assertTrue(board.otherBooks.none { it.name == "ai" })
        val team = board.otherBooks.single { it.name == "team" }
        val exp = expected.getValue("monthly").jsonObject.getValue("team").jsonArray
            .map { it.jsonObject }.single { it.getValue("month").jsonPrimitive.content == "2026-12" }
        assertEquals(exp.getValue("margin_won").jsonPrimitive.long, team.marginWon)
    }

    @Test
    fun sessionFlowCarriesFileValuesAndNullRulePassed() {
        assertEquals(today.date, board.sessionDate)
        assertEquals(today.sessions.map { it.session }, board.sessions.map { it.session })
        board.sessions.zip(today.sessions).forEach { (f, s) ->
            assertEquals(s.candidates, f.candidates)
            assertEquals(s.ai["BUY"] ?: 0L, f.aiBuy)
            assertEquals(s.rulePassed, f.rulePassed)
        }
    }

    // --- 손으로 짠 장부: 진행률 · 남은 돈 · 음수 ---

    private fun book(name: String, returnPct: Double = 0.0) =
        StrategyBook(name, name.uppercase(), "2026-12-01", 1000, 1000, returnPct, 0.0, 3)

    private fun t(id: Long, side: Side, qty: Long, amount: Long, date: String) =
        Trade(id, "ai", date, "${date}T09:00:00+09:00", "A", side, qty, amount / qty, amount, 0, 0, null)

    private fun small(entries: List<Trade>, target: Long = 1000): TodayBoard {
        val b = Books("2026-12-04T06:00:00+09:00", "x", target, 10_000, listOf(book("ai", 1.0), book("kodex200", 5.0)), emptyList())
        return TodayBoard.build(
            b,
            TradeLog(b.asOf, emptyMap(), entries),
            SessionDay(b.asOf, "2026-12-03", emptyList()),
            Holdings(b.asOf, "ai", b.asOf, 0, emptyList()),
        )
    }

    @Test
    fun progressIsCappedAtOneAndRemainingStopsAtZero() {
        val r = small(listOf(t(1, Side.BUY, 10, 1000, "2026-12-01"), t(2, Side.SELL, 10, 2500, "2026-12-02")))
        assertEquals(1500, r.marginWon)
        assertEquals(1.0, r.progress, 0.0)
        assertEquals(0, r.remainingWon)
    }

    @Test
    fun negativeMarginGivesZeroProgressAndFullRemainingPlusLoss() {
        val r = small(listOf(t(1, Side.BUY, 10, 1000, "2026-12-01"), t(2, Side.SELL, 10, 800, "2026-12-02")))
        assertEquals(-200, r.marginWon)
        assertEquals(0.0, r.progress, 0.0)
        assertEquals(1200, r.remainingWon)
    }

    // --- 회차 매수 수 · 보유 수익률 반올림 ---

    private fun order(strategy: String, side: Side, status: String, code: String = "A") =
        Order(strategy, code, "이름", side, 1, status, "decision")

    private fun boardWith(sessions: List<Session>, items: List<Holding> = emptyList()): TodayBoard {
        val b = Books("2026-12-04T06:00:00+09:00", "x", 1000, 10_000, listOf(book("ai")), emptyList())
        return TodayBoard.build(
            b,
            TradeLog(b.asOf, emptyMap(), emptyList()),
            SessionDay(b.asOf, "2026-12-03", sessions),
            Holdings(b.asOf, "ai", b.asOf, 0, items),
        )
    }

    @Test
    fun boughtCountsOnlyAiFilledBuyOrders() {
        val mixed = Session(
            "am", "done", 10, mapOf("BUY" to 5), 4,
            orders = listOf(
                order("ai", Side.BUY, "filled", "A"),
                order("ai", Side.BUY, "filled", "B"),
                order("ai", Side.BUY, "rejected", "C"), // 미체결
                order("ai", Side.SELL, "filled", "D"), // 매도
                order("team", Side.BUY, "filled", "E"), // 다른 장부
                order("rules", Side.BUY, "filled", "F"),
                order("take_profit", Side.SELL, "filled", "G"),
            ),
            rejections = emptyList(),
        )
        val none = Session("pm", "done", 3, emptyMap(), null, listOf(order("team", Side.BUY, "filled")), emptyList())
        val r = boardWith(listOf(mixed, none))
        assertEquals(listOf(2L, 0L), r.sessions.map { it.bought })
        assertEquals(7, r.sessions[0].orders.size) // 주문 목록은 그대로
        assertEquals(5L, r.sessions[0].aiBuy)
        assertNull(r.sessions[1].rulePassed)
    }

    @Test
    fun holdingsPnlPctIsRoundedToTwoDecimalsFromAmounts() {
        // 파일의 pnlPct(99.0)가 아니라 금액에서 다시 계산한다: (5-3)/3 = 66.666…
        val up = boardWith(emptyList(), listOf(Holding("A", "a", 1, 3, 5, 99.0, 1, 2, "2026-12-08", false, 4)))
        assertEquals(66.67, up.holdings.pnlPct, 0.0)
        val down = boardWith(emptyList(), listOf(Holding("A", "a", 1, 3, 2, 99.0, 1, 2, "2026-12-08", false, 4)))
        assertEquals(-33.33, down.holdings.pnlPct, 0.0)
        assertEquals(0.0, boardWith(emptyList()).holdings.pnlPct, 0.0)
    }

    @Test
    fun halfwayProgressAndEmptyBook() {
        val r = small(listOf(t(1, Side.BUY, 10, 1000, "2026-12-01"), t(2, Side.SELL, 10, 1500, "2026-12-02")))
        assertEquals(0.5, r.progress, 1e-9)
        assertEquals(500, r.remainingWon)
        val empty = small(emptyList())
        assertEquals(0, empty.marginWon)
        assertEquals(0, empty.closedTrades)
        assertNull(empty.avgTradePct)
        assertEquals(listOf("kodex200", "ai"), empty.ranking.map { it.name })
    }
}
