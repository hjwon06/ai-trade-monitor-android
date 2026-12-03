package io.github.hjwon06.stockchart.core.ledger

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class MonthlyMarginTest {
    private fun resource(name: String): String =
        javaClass.getResource("/ledger/$name")!!.readText()

    private val expected: JsonObject = Json.parseToJsonElement(resource("expected.json")).jsonObject
    private val trades = LedgerParser.parseTrades(resource("trades.json")).entries
    private val books = LedgerParser.parseBooks(File("../app/src/main/assets/ledger/books.json").readText())
    private val asOfMonth = expected.getValue("as_of").jsonPrimitive.content.substring(0, 7)

    private fun t(
        id: Long,
        side: Side,
        qty: Long,
        amount: Long,
        date: String,
        code: String = "A",
        strategy: String = "ai",
        fee: Long = 0,
        tax: Long = 0,
    ) = Trade(id, strategy, date, "${date}T09:00:00+09:00", code, side, qty, amount / maxOf(qty, 1), amount, fee, tax, null)

    @Test
    fun everyBookEveryMonthMatchesExpected() {
        val monthly = expected.getValue("monthly").jsonObject
        assertTrue(monthly.keys.containsAll(listOf("ai", "team", "rules", "ma_rule", "trend")))
        for ((book, rowsEl) in monthly) {
            val exp = rowsEl.jsonArray
            val start = books.strategies.single { it.name == book }.startDate
            val got = MonthlyMargin.compute(trades, book, fromMonth = start, throughMonth = asOfMonth)
            assertEquals(exp.map { it.jsonObject.getValue("month").jsonPrimitive.content }, got.map { it.month }, "$book months")
            exp.forEachIndexed { i, el ->
                val o = el.jsonObject
                val g = got[i]
                val w = "$book ${g.month}"
                assertEquals(o.getValue("trades").jsonPrimitive.int, g.trades, "$w trades")
                assertEquals(o.getValue("margin_won").jsonPrimitive.long, g.marginWon, "$w margin_won")
                assertEquals(o.getValue("traded_won").jsonPrimitive.long, g.tradedWon, "$w traded_won")
                val avg = o.getValue("avg_trade_pct")
                if (avg is JsonNull) {
                    assertNull(g.avgTradePct, "$w avg_trade_pct")
                } else {
                    assertEquals(avg.jsonPrimitive.content.toDouble(), g.avgTradePct!!, 0.01, "$w avg_trade_pct")
                }
            }
        }
    }

    @Test
    fun fifoClosesOldestLotFirstAndCountsPartialInNoMonth() {
        // 10월: 10주 매수(원가 1000+10), 같은 달 5주 매도 → 덜 팔린 묶음이라 어디에도 안 들어감
        // 11월: 두 번째 매수 10주(원가 2000), 10월 묶음 나머지 5주 매도 → 11월에 닫힘
        val rows = listOf(
            t(1, Side.BUY, 10, 1000, "2026-10-05", fee = 10),
            t(2, Side.SELL, 5, 600, "2026-10-06", fee = 2, tax = 3), // 주당 595/5 = 119
            t(3, Side.BUY, 10, 2000, "2026-11-02"),
            t(4, Side.SELL, 5, 500, "2026-11-03", tax = 5), // 주당 99 → 첫 묶음 닫힘
        )
        val m = MonthlyMargin.compute(rows, "ai")
        assertEquals(listOf("2026-10", "2026-11"), m.map { it.month })
        assertEquals(MonthMargin("2026-10", 0, 0, 0, null), m[0])
        // 받은 몫 595 + 495 = 1090, 원가 1010 → +80, 수익률 80/1010*100 = 7.92
        assertEquals(1, m[1].trades)
        assertEquals(80, m[1].marginWon)
        assertEquals(1010, m[1].tradedWon)
        assertEquals(7.92, m[1].avgTradePct!!, 1e-9)
    }

    @Test
    fun monthRangeFollowsFromAndThroughMonthWithZeroMonths() {
        val rows = listOf(t(1, Side.BUY, 1, 100, "2026-10-05"), t(2, Side.SELL, 1, 110, "2026-10-06"))
        val m = MonthlyMargin.compute(rows, "ai", fromMonth = "2026-09-01", throughMonth = "2026-12-04T06:44:56+09:00")
        assertEquals(listOf("2026-09", "2026-10", "2026-11", "2026-12"), m.map { it.month })
        assertEquals(listOf(0, 1, 0, 0), m.map { it.trades })
    }

    @Test
    fun oneSellCanCloseSeveralLots() {
        val rows = listOf(
            t(1, Side.BUY, 2, 200, "2026-10-01"),
            t(2, Side.BUY, 3, 330, "2026-10-02"),
            t(3, Side.SELL, 5, 600, "2026-10-09"), // 주당 120 → 묶음 둘 다 닫힘: +40, +30
        )
        val m = MonthlyMargin.compute(rows, "ai").single()
        assertEquals(2, m.trades)
        assertEquals(70, m.marginWon)
        assertEquals(530, m.tradedWon)
        assertEquals(14.55, m.avgTradePct!!, 1e-9) // (20% + 9.0909%) / 2 = 14.5454 → 14.55
    }

    @Test
    fun zeroQtyRowsOtherBooksAndCodesAreIgnored() {
        val rows = listOf(
            t(1, Side.BUY, 0, 0, "2026-10-01"),
            t(2, Side.BUY, 1, 100, "2026-10-01"),
            t(3, Side.BUY, 1, 100, "2026-10-01", strategy = "team"),
            t(4, Side.BUY, 1, 100, "2026-10-01", code = "B"),
            t(5, Side.SELL, 1, 110, "2026-10-02"),
        )
        val m = MonthlyMargin.compute(rows, "ai").single()
        assertEquals(1, m.trades) // A 묶음만 닫힘. B 는 열림, team 은 다른 장부
        assertEquals(10, m.marginWon)
        assertEquals(emptyList<MonthMargin>(), MonthlyMargin.compute(rows, "nobody"))
    }
}
