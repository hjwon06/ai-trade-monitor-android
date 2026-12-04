package io.github.hjwon06.stockchart.core.ledger

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.File

class AccountBoardTest {
    private fun asset(name: String): String = File("../app/src/main/assets/ledger/$name").readText()

    private val books = LedgerParser.parseBooks(asset("books.json"))
    private val trades = LedgerParser.parseTrades(asset("trades.json"))
    private val holdings = LedgerParser.parseHoldings(asset("holdings.json"))
    private val rules = RuleChanges.parse(asset("rule_changes.json"))
    private val expected = Json.parseToJsonElement(
        javaClass.getResource("/ledger/expected.json")!!.readText(),
    ).jsonObject

    private val board = AccountBoard.build(books, trades, holdings, rules)

    @Test
    fun headlineNumbersMatchLedger() {
        assertEquals(7_748_943L, board.equityWon)
        assertEquals(-22.51, board.returnPct, 1e-9)
        assertEquals(-15.97, board.marketReturnPct, 1e-9)
        assertEquals("2026-10-01", board.startDate)
        assertEquals(books.strategies.single { it.name == "ai" }.startEquity, board.startEquityWon)
        assertEquals(3_226_033L, board.cashWon)
        assertEquals(8, board.holdingCount)
        assertEquals(152, board.closedTrades)
        assertEquals(58, board.wins)
    }

    @Test
    fun graphPointsAreBooksEquityAsIs() {
        assertEquals(44, board.points.size)
        assertEquals("2026-10-01", board.points.first().date)
        assertEquals("2026-12-03", board.points.last().date)
        board.points.forEachIndexed { i, p ->
            val src = books.equity.single { it.date == p.date }
            assertEquals(src.values["ai"], p.aiWon, "ai ${p.date}")
            assertEquals(src.values["kodex200"], p.marketWon, "kodex200 ${p.date}")
            if (i > 0) assertEquals(true, board.points[i - 1].date < p.date)
        }
    }

    @Test
    fun monthsMatchExpectedAi() {
        val exp = expected.getValue("monthly").jsonObject.getValue("ai").jsonArray.map { it.jsonObject }
        assertEquals(exp.map { it.getValue("month").jsonPrimitive.content }, board.months.map { it.month })
        assertEquals(exp.map { it.getValue("margin_won").jsonPrimitive.long }, board.months.map { it.marginWon })
        assertEquals(exp.map { it.getValue("trades").jsonPrimitive.int }, board.months.map { it.trades })
        assertEquals(listOf(-1_390_102L, -1_369_433L, 150_853L), board.months.map { it.marginWon })
        assertEquals(listOf(62, 80, 10), board.months.map { it.trades })
    }

    @Test
    fun ticksLandOnTheirDayPointAndStartIsSeparate() {
        assertEquals(listOf("2026-10-06", "2026-10-08", "2026-10-29", "2026-11-27"), board.ticks.map { it.date })
        assertEquals(board.ticks.map { it.date }, board.ticks.map { board.points[it.pointIndex].date })
        assertEquals("시작 규칙", board.startRule!!.title)
        assertEquals(listOf("매수 금액 10% 고정", "확신도 순으로 매수", "절반 익절 · 본전 손절", "규칙 다섯 가지 바꿈"), board.ticks.map { it.title })
        assertEquals(rules.items[4].detail, board.ticks[3].detail)
    }

    @Test
    fun rulePeriodsMatchLedger() {
        val periods = listOf(board.startPeriod) + board.ticks.map { it.period }
        assertEquals(
            listOf(
                RulePeriod("2026-10-01", "2026-10-02", 2, 0.51, 2.40),
                RulePeriod("2026-10-06", "2026-10-07", 2, -0.43, -2.50),
                RulePeriod("2026-10-08", "2026-10-28", 14, -12.36, -9.43),
                RulePeriod("2026-10-29", "2026-11-26", 21, -16.27, -17.97),
                RulePeriod("2026-11-27", "2026-12-03", 5, 5.52, 13.29),
            ),
            periods,
        )
        assertEquals(44, periods.sumOf { it!!.days })
    }

    @Test
    fun periodsWithoutPointsAreNull() {
        val b = Books("2026-10-12", "s", 1, 100, books.strategies, listOf(
            EquityPoint("2026-10-01", mapOf("ai" to 1, "kodex200" to 2)),
            EquityPoint("2026-10-05", mapOf("ai" to 3)),
            EquityPoint("2026-10-12", mapOf("ai" to 4, "kodex200" to 5)),
        ))
        fun change(date: String) = RuleChange(date, "am", "change", "t", listOf("d"), "r")
        val log = rules.copy(items = listOf(rules.items[0], change("2026-10-05"), change("2026-10-05")))
        val t = AccountBoard.build(b, trades, holdings, log)
        assertEquals(1, t.startPeriod!!.days)
        assertEquals(null, t.ticks[0].period) // 같은 점에 눈금 둘 → 앞 눈금 기간은 비어 있다
        assertEquals(2, t.ticks[1].period!!.days)
        assertEquals(true, t.ticks[1].period!!.marketPct != null) // 10-05 점은 시장 없음, 10-12 점이 끝
    }

    @Test
    fun periodWithoutMarketPointHasNullMarketPct() {
        val b = Books("2026-10-12", "s", 1, 100, books.strategies, listOf(
            EquityPoint("2026-10-01", mapOf("ai" to 1, "kodex200" to 2)),
            EquityPoint("2026-10-05", mapOf("ai" to 3)),
            EquityPoint("2026-10-12", mapOf("ai" to 4, "kodex200" to 5)),
        ))
        fun change(date: String) = RuleChange(date, "am", "change", "t", listOf("d"), "r")
        val log = rules.copy(items = listOf(rules.items[0], change("2026-10-05"), change("2026-10-12")))
        val t = AccountBoard.build(b, trades, holdings, log)
        val period = t.ticks[0].period!! // 첫 눈금 = 10-05 기간 = 10-05 점 하나, 그 점에 시장 장부가 없다
        assertEquals(null, period.marketPct)
        assertEquals(200.0, period.aiPct, 0.001) // 기준은 바뀐 날 전 마지막 점(ai 1) → 3
    }

    @Test
    fun dateMissingFromGraphAttachesToNextPoint() {
        val b = Books("2026-10-12", "s", 1, 100, books.strategies, listOf(
            EquityPoint("2026-10-01", mapOf("ai" to 1, "kodex200" to 2)),
            EquityPoint("2026-10-05", mapOf("ai" to 3)),
            EquityPoint("2026-10-12", mapOf("ai" to 4, "kodex200" to 5)),
        ))
        fun change(date: String) = RuleChange(date, "am", "change", "t", listOf("d"), "r")
        val log = rules.copy(items = listOf(
            rules.items[0],
            change("2026-10-03"), // 점 없는 날 → 10-05
            change("2026-10-05"), // 그날 점
            change("2026-10-06"), // → 10-12
            change("2026-12-30"), // 다음 점 없음 → 마지막 점
        ))
        val t = AccountBoard.build(b, trades, holdings, log)
        assertEquals(listOf(1, 1, 2, 2), t.ticks.map { it.pointIndex })
        assertEquals(null, t.points[1].marketWon)
    }
}
