package io.github.hjwon06.stockchart.core.ledger

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class StockSummariesTest {
    private fun asset(name: String): String = File("../app/src/main/assets/ledger/$name").readText()

    private val trades = LedgerParser.parseTrades(asset("trades.json"))
    private val holdings = LedgerParser.parseHoldings(asset("holdings.json"))
    private val episodes = Episodes.build(trades.entries)
    private val all = StockSummaries.build(trades, episodes, holdings)
    private val ai = StockSummaries.forBook(all, "ai")
    private val expectedAi = Json.parseToJsonElement(
        javaClass.getResource("/ledger/expected.json")!!.readText(),
    ).jsonObject.getValue("episodes").jsonObject.getValue("ai").jsonObject

    @Test
    fun aiTotalsMatchExpectedEpisodes() {
        assertEquals(expectedAi.getValue("realized_pnl").jsonPrimitive.long, ai.sumOf { it.stats.realizedPnl })
        assertEquals(expectedAi.getValue("closed").jsonPrimitive.int, ai.sumOf { it.stats.closed })
        assertEquals(expectedAi.getValue("wins").jsonPrimitive.int, ai.sumOf { it.stats.wins })
    }

    @Test
    fun stockCountEqualsDistinctAiCodesInTrades() {
        val codes = trades.entries.filter { it.strategy == "ai" }.map { it.code }.toSet()
        assertTrue(codes.size > 1)
        assertEquals(codes, ai.map { it.code }.toSet())
        assertEquals(codes.size, ai.size)
        assertEquals(trades.entries.map { it.code }.toSet().size, all.size)
    }

    @Test
    fun rowCountsPerBookAddUpToTradeRows() {
        for (book in trades.entries.map { it.strategy }.toSet()) {
            assertEquals(trades.entries.count { it.strategy == book }, StockSummaries.forBook(all, book).sumOf { it.stats.rows }, book)
        }
    }

    @Test
    fun sortedByLastDateDescendingThenCode() {
        assertTrue(all.size > 2)
        for ((a, b) in all.zipWithNext()) {
            assertTrue(
                a.last.date > b.last.date || (a.last.date == b.last.date && a.code < b.code),
                "${a.code} ${a.last.date} → ${b.code} ${b.last.date}",
            )
        }
        for ((a, b) in ai.zipWithNext()) {
            assertTrue(
                a.stats.last.date > b.stats.last.date || (a.stats.last.date == b.stats.last.date && a.code < b.code),
                "${a.code} → ${b.code}",
            )
        }
    }

    @Test
    fun heldFlagFollowsHoldingsOnlyOnAiBook() {
        val heldCodes = holdings.items.map { it.code }.toSet()
        assertTrue(heldCodes.isNotEmpty())
        assertEquals(heldCodes, ai.filter { it.stats.held }.map { it.code }.toSet())
        for (book in all.flatMap { it.books.keys }.toSet() - "ai") {
            assertTrue(StockSummaries.forBook(all, book).none { it.stats.held }, book)
        }
    }

    // --- 손으로 짠 장부 ---

    private fun t(id: Long, book: String, code: String, side: Side, date: String, amount: Long, source: String? = null, fee: Long = 0) =
        Trade(id, book, date, "${date}T09:00:00+09:00", code, side, 10, amount / 10, amount, fee, 0, source)

    @Test
    fun breakEvenClosedBundleCountsClosedButNotWin() {
        // 1000 사서 1000 에 팔고 수수료 0 → 손익 0원. 닫혔지만 이긴 것은 아니다(losses = closed - wins)
        val rows = listOf(
            t(1, "ai", "Z", Side.BUY, "2026-12-01", 1000),
            t(2, "ai", "Z", Side.SELL, "2026-12-02", 1000),
        )
        val s = StockSummaries.build(TradeLog("x", mapOf("Z" to "제트"), rows), Episodes.build(rows), Holdings("x", "ai", "x", 0, emptyList()))
        val z = s.single().books.getValue("ai")
        assertEquals(0, z.realizedPnl)
        assertEquals(1, z.closed)
        assertEquals(0, z.wins)
        assertEquals(1, z.losses)
        assertFalse(z.held)
    }

    @Test
    fun handBuiltBooksSplitPerBookAndPickLastRowById() {
        val rows = listOf(
            t(1, "ai", "A", Side.BUY, "2026-12-01", 1000),
            t(2, "team", "A", Side.BUY, "2026-12-01", 1000),
            t(3, "ai", "A", Side.SELL, "2026-12-02", 1500, "take_profit"),
            t(4, "ai", "A", Side.BUY, "2026-12-03", 1000), // 열린 묶음은 안 센다
            t(5, "ai", "B", Side.BUY, "2026-12-03", 500),
            t(6, "ai", "B", Side.SELL, "2026-12-03", 400, null, fee = 5),
        )
        val log = TradeLog("x", mapOf("A" to "에이"), rows)
        val h = Holdings("x", "ai", "x", 0, listOf(Holding("A", "에이", 10, 100, 100, 0.0, 1, 97, "2026-12-08", false, 105)))
        val s = StockSummaries.build(log, Episodes.build(rows), h)

        // 마지막 날짜가 같으면(12-03) 코드 순
        assertEquals(listOf("A", "B"), s.map { it.code })
        val a = s[0]
        assertEquals("에이", a.name)
        assertEquals(LastRow("2026-12-03", Side.BUY, null), a.last)
        assertEquals(setOf("ai", "team"), a.books.keys)
        val aAi = a.books.getValue("ai")
        assertEquals(3, aAi.rows)
        assertEquals(LastRow("2026-12-03", Side.BUY, null), aAi.last)
        assertEquals(1, aAi.closed)
        assertEquals(1, aAi.wins)
        assertEquals(0, aAi.losses)
        assertEquals(500, aAi.realizedPnl)
        assertTrue(aAi.held)
        val aTeam = a.books.getValue("team")
        assertEquals(LastRow("2026-12-01", Side.BUY, null), aTeam.last)
        assertEquals(0, aTeam.closed)
        assertFalse(aTeam.held)

        val b = s[1]
        assertEquals("B", b.name) // 이름을 모르면 코드
        val bAi = b.books.getValue("ai")
        assertEquals(LastRow("2026-12-03", Side.SELL, null), bAi.last)
        assertEquals(-105, bAi.realizedPnl)
        assertEquals(1, bAi.losses)
        assertFalse(bAi.held)
        assertNull(b.books["team"])

        assertEquals(listOf("A"), StockSummaries.forBook(s, "team").map { it.code })
    }
}
