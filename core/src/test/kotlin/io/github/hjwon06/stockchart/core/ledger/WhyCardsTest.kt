package io.github.hjwon06.stockchart.core.ledger

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class WhyCardsTest {
    // 실제 앱 assets(LedgerAssetsTest 와 같은 경로) 그대로. 정답지만 시험 리소스.
    private fun asset(name: String): String = File("../app/src/main/assets/ledger/$name").readText()

    private val trades = LedgerParser.parseTrades(asset("trades.json")).entries
    private val lookup = DecisionLookup(LedgerParser.parseDecisions(asset("decisions.json")).items)
    private val episodes = Episodes.build(trades)
    private val expected: JsonObject =
        Json.parseToJsonElement(javaClass.getResource("/ledger/expected.json")!!.readText()).jsonObject

    /** 장부에 나온 모든 날짜를 봉 날짜로 쓴다(주말 · 휴장은 장부에 행이 없다). */
    private val candleDates = trades.map { it.date.replace("-", "") }.distinct().sorted()

    private fun cards(code: String, side: Side, date: String): List<WhyCard> =
        TradeMarkers.build(code, trades, setOf("ai"), candleDates).markers
            .filter { it.side == side && it.date == date }
            .map { WhyCards.build(it, trades, lookup, episodes) }

    @Test
    fun buyOn1203CarriesDecision4351AndIsStillHeld() {
        val card = cards("217590", Side.BUY, "2026-12-03").single()
        assertEquals("ai", card.strategy)
        assertEquals("217590", card.code)
        assertTrue(card.rows.isNotEmpty())
        for (row in card.rows) {
            assertNotNull(row.decision, "buy row ${row.tradeId} decision")
            val d = row.decision!!
            assertEquals(4351L, d.id)
            assertEquals(0.6, d.confidence!!, 1e-9)
            assertEquals(1, d.evidenceTitles.size) // 같은 제목 2개 → 1개
            assertEquals(d.evidenceTitles.distinct(), d.evidenceTitles)
            assertFalse(row.outcome!!.closed) // 보유 중
            assertNull(row.outcome!!.pnl)
        }
        assertEquals(card.rows.sumOf { it.qty }, card.qty)
    }

    @Test
    fun sameDaySellIsTakeProfitWithoutDecision() {
        val card = cards("217590", Side.SELL, "2026-12-03").single()
        assertTrue(card.rows.isNotEmpty())
        for (row in card.rows) {
            assertEquals("take_profit", row.source)
            assertNull(row.decision, "규칙 청산 행은 판단 null")
            // 묶음 결과는 Episodes 가 직접 말하는 값과 같다.
            val ep = episodes.single { e -> e.strategy == "ai" && e.code == "217590" && e.rows.any { it.id == row.tradeId } }
            assertEquals(ep.closed, row.outcome!!.closed)
        }
    }

    @Test
    fun everyAiClosedEpisodeSellCardMatchesExpected() {
        val exp = expected.getValue("ai_closed").jsonArray
        assertEquals(152, exp.size)
        exp.forEachIndexed { i, el ->
            val o = el.jsonObject
            val code = o.getValue("code").jsonPrimitive.content
            val sold = o.getValue("sold").jsonPrimitive.content
            val w = "ai_closed[$i] $code $sold"
            val pnl = o.getValue("pnl").jsonPrimitive.long
            val pct = o.getValue("return_pct").jsonPrimitive.content.toDouble()
            val exit = o.getValue("exit").jsonPrimitive.content

            val sellCards = cards(code, Side.SELL, sold)
            assertEquals(1, sellCards.size, "$w 매도 표식")
            val hit = sellCards.single().rows.mapNotNull { it.outcome }.filter { it.closed }
            assertTrue(
                hit.any { it.pnl == pnl && Math.abs(it.returnPct!! - pct) < 1e-9 && it.exit == exit },
                "$w 카드 결과 $hit ≠ pnl=$pnl pct=$pct exit=$exit",
            )
        }
    }

    // ---- 합성 입력: 규칙의 모서리 ----

    private fun t(id: Long, side: Side, qty: Long, price: Long, source: String? = null, date: String = "2026-10-01") =
        Trade(id, "ai", date, "${date}T09:00:00+09:00", "A", side, qty, price, qty * price, 0, 0, source)

    private fun d(id: Long, action: Side, evidence: List<String>, conf: Double? = 0.7) =
        Decision(id, "2026-10-01", "am", "ai", "A", action, conf, listOf("이유1", "이유2"), evidence.mapIndexed { i, s -> Evidence("A:news:$i", s) })

    @Test
    fun evidenceTitlesDedupeByTextKeepingOrderAndReasonsStay() {
        val rows = listOf(t(1, Side.BUY, 2, 100))
        val card = card(rows, listOf(d(5, Side.BUY, listOf("가", "나", "가", "다", "나"))))
        val dec = card.rows.single().decision!!
        assertEquals(listOf("가", "나", "다"), dec.evidenceTitles)
        assertEquals(listOf("이유1", "이유2"), dec.reasons)
        assertEquals(0.7, dec.confidence!!, 1e-9)
    }

    @Test
    fun closedEpisodeShowsLedgerPnlReturnAndExit() {
        val rows = listOf(
            t(1, Side.BUY, 10, 100),
            t(2, Side.SELL, 10, 90, source = "stop_loss", date = "2026-10-02"),
        )
        val card = card(rows, listOf(d(5, Side.BUY, emptyList())), pick = 0)
        val ep = Episodes.build(rows).single()
        val out = card.rows.single().outcome!!
        assertTrue(out.closed)
        assertEquals(ep.pnl, out.pnl)
        assertEquals(-100L, out.pnl)
        assertEquals(-10.0, out.returnPct!!, 1e-9)
        assertEquals("stop_loss", out.exit)
        assertEquals(emptyList<String>(), card.rows.single().decision!!.evidenceTitles)
    }

    @Test
    fun rowOutsideAnyEpisodeHasNoOutcomeAndMissingRowIdIsSkipped() {
        val sell = t(1, Side.SELL, 1, 100, source = "decision") // 열린 적 없는 묶음의 매도
        val marker = TradeMarker("ai", Side.SELL, sell.date, 0, 1, 100.0, listOf(1L, 99L))
        val card = WhyCards.build(marker, listOf(sell), DecisionLookup(emptyList()), Episodes.build(listOf(sell)))
        assertEquals(1, card.rows.size)
        assertNull(card.rows.single().outcome)
        assertNull(card.rows.single().decision)
    }

    private fun card(rows: List<Trade>, decisions: List<Decision>, pick: Int = 0): WhyCard {
        val marker = TradeMarkers.build("A", rows, setOf("ai"), listOf("20261001", "20261002")).markers
            .first { it.rowIds.contains(rows[pick].id) }
        return WhyCards.build(marker, rows, DecisionLookup(decisions), Episodes.build(rows))
    }
}
