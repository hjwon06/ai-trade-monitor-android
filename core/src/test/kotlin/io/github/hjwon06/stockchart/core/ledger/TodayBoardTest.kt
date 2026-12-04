package io.github.hjwon06.stockchart.core.ledger

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.io.File

class TodayBoardTest {
    private fun asset(name: String): String = File("../app/src/main/assets/ledger/$name").readText()

    private val today = LedgerParser.parseToday(asset("today.json"))

    private val board = TodayBoard.build(today)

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

    // --- 회차 매수 수 ---

    private fun order(strategy: String, side: Side, status: String, code: String = "A") =
        Order(strategy, code, "이름", side, 1, status, "decision")

    private fun boardWith(sessions: List<Session>): TodayBoard =
        TodayBoard.build(SessionDay("2026-12-04T06:00:00+09:00", "2026-12-03", sessions))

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
}
