package io.github.hjwon06.stockchart.core.ledger

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LedgerParserTest {
    private fun message(block: () -> Unit): String =
        assertThrows(IllegalArgumentException::class.java, block).message!!

    private val tradeRow =
        """{"id":4,"strategy":"ai","date":"2026-10-01","at":"2026-10-01T09:00:38+09:00","code":"093370","side":"buy","qty":20,"price":14644,"amount":292880,"fee":44,"tax":0,"source":null}"""

    private fun tradesJson(vararg rows: String) =
        """{"as_of":"X","source":"s","names":{"093370":"이름"},"entries":[${rows.joinToString(",")}]}"""

    @Test
    fun tradeRowFieldsIncludingNullSourceAndMissingSourceFilled() {
        val log = LedgerParser.parseTrades(tradesJson(tradeRow))
        assertEquals("X", log.asOf)
        assertEquals(mapOf("093370" to "이름"), log.names)
        val t = log.entries.single()
        assertEquals(Trade(4, "ai", "2026-10-01", "2026-10-01T09:00:38+09:00", "093370", Side.BUY, 20, 14644, 292880, 44, 0, null, false), t)
    }

    @Test
    fun sourceFilledTrueIsKept() {
        val row = tradeRow.replace(""""source":null""", """"source":"take_profit","source_filled":true""").replace("buy", "sell")
        val t = LedgerParser.parseTrades(tradesJson(row)).entries.single()
        assertEquals(Side.SELL, t.side)
        assertEquals("take_profit", t.source)
        assertTrue(t.sourceFilled)
    }

    @Test
    fun missingKeyNamesFileKeyAndIndex() {
        val broken = tradeRow.replace(""""qty":20,""", "")
        val msg = message { LedgerParser.parseTrades(tradesJson(tradeRow, broken)) }
        assertTrue("trades.json" in msg, msg)
        assertTrue("entries[1]" in msg, msg)
        assertTrue("qty" in msg, msg)
    }

    @Test
    fun wrongTypeNamesFileKeyAndIndex() {
        val broken = tradeRow.replace(""""price":14644""", """"price":"14644"""")
        val msg = message { LedgerParser.parseTrades(tradesJson(broken)) }
        assertTrue("entries[0]" in msg && "price" in msg, msg)
        // 소수는 금액 칸에 못 들어간다
        val frac = tradeRow.replace(""""amount":292880""", """"amount":292880.5""")
        assertTrue("amount" in message { LedgerParser.parseTrades(tradesJson(frac)) })
    }

    @Test
    fun badSideAndNonObjectRootAreRejected() {
        val msg = message { LedgerParser.parseTrades(tradesJson(tradeRow.replace("buy", "hold"))) }
        assertTrue("side" in msg, msg)
        assertTrue("trades.json" in message { LedgerParser.parseTrades("[]") })
        assertTrue("trades.json" in message { LedgerParser.parseTrades("{not json") })
    }

    @Test
    fun decisionConfidenceNullAndEvidence() {
        val json = """{"as_of":"X","items":[
            {"id":42,"date":"2026-10-01","session":"am","strategy":"ai","code":"A","action":"BUY","confidence":0.55,"reasons":["r"],"evidence":[{"id":"A:flow:20260930","title":"수급"}]},
            {"id":46,"date":"2026-10-01","session":"am","strategy":"kodex200","code":"069500","action":"SELL","confidence":null,"reasons":[],"evidence":[]}
        ]}"""
        val log = LedgerParser.parseDecisions(json)
        assertEquals(0.55, log.items[0].confidence!!, 1e-9)
        assertEquals(listOf(Evidence("A:flow:20260930", "수급")), log.items[0].evidence)
        assertNull(log.items[1].confidence)
        assertEquals(Side.SELL, log.items[1].action)

        val noKey = json.replace(""","confidence":null""", "")
        val msg = message { LedgerParser.parseDecisions(noKey) }
        assertTrue("decisions.json" in msg && "items[1]" in msg && "confidence" in msg, msg)
    }

    @Test
    fun todayMissingAiCountsAreAbsentKeys() {
        val json = """{"as_of":"X","date":"2026-12-03","sessions":[{"session":"am","status":"done","candidates":30,"ai":{"BUY":4,"HOLD":33},"rule_passed":3,
            "orders":[{"strategy":"take_profit","code":"001440","name":"대한전선","side":"sell","qty":18,"status":"filled","source":"take_profit"}],
            "rejections":[{"strategy":"ma_rule","code":"006340","reason":"10 held, limit 10"}]}]}"""
        val day = LedgerParser.parseToday(json)
        val s = day.sessions.single()
        assertEquals(mapOf("BUY" to 4L, "HOLD" to 33L), s.ai)
        assertEquals(Side.SELL, s.orders.single().side)
        assertEquals("10 held, limit 10", s.rejections.single().reason)
        assertFalse(s.ai.containsKey("SELL"))
    }

    @Test
    fun todayRulePassedNullOrMissingIsNull() {
        fun session(rule: String) =
            """{"session":"am","status":"done","candidates":1,"ai":{}$rule,"orders":[],"rejections":[]}"""
        val json = """{"as_of":"X","date":"2026-12-03","sessions":[${session(""","rule_passed":null""")},${session("")},${session(""","rule_passed":0""")},${session(""","rule_passed":3""")}]}"""
        val rules = LedgerParser.parseToday(json).sessions.map { it.rulePassed }
        assertEquals(listOf(null, null, 0L, 3L), rules)
        // 문자열은 정수가 아니니 null 로 뭉개지 않고 거절한다
        val msg = message { LedgerParser.parseToday(json.replace(""""rule_passed":3""", """"rule_passed":"3"""")) }
        assertTrue("rule_passed" in msg, msg)
    }

    @Test
    fun ruleChangesParseRunsContractCheck() {
        fun item(date: String, kind: String) =
            """{"date":"$date","session":"am","kind":"$kind","title":"t","detail":["a","b"],"ref":"r"}"""
        val items = listOf(item("2026-10-01", "start"), item("2026-10-06", "change"), item("2026-10-08", "change"),
            item("2026-10-29", "change"), item("2026-11-27", "change"))
        val json = """{"as_of":"X","book":"ai","source":"s","items":[${items.joinToString(",")}]}"""
        val log = LedgerParser.parseRuleChanges(json)
        assertEquals(RuleChange("2026-10-01", "am", "start", "t", listOf("a", "b"), "r"), log.items[0])
        val msg = message { LedgerParser.parseRuleChanges(json.replace(""""detail":["a","b"]""", """"detail":"a"""")) }
        assertTrue("rule_changes.json" in msg && "detail" in msg, msg)
    }

    @Test
    fun holdingsBooksAndJournalsParse() {
        val holdings = LedgerParser.parseHoldings(
            """{"as_of":"X","book":"ai","synced_at":"S","cash":100,"items":[{"code":"1","name":"n","qty":3,"avg":10,"price":11,"pnl_pct":10.0,"days_held":2,"stop_price":9,"sell_by":"2026-12-08","take_profit_done":true,"take_profit_price":12}]}""",
        )
        assertEquals(Holding("1", "n", 3, 10, 11, 10.0, 2, 9, "2026-12-08", true, 12), holdings.items.single())

        val books = LedgerParser.parseBooks(
            """{"as_of":"X","source":"s","target_won":1000000,"initial_capital":10000000,
            "strategies":[{"name":"ai","label":"AI","start_date":"2026-10-01","start_equity":10000000,"equity":7748943,"return_pct":-22.51,"mdd_pct":-27.17,"days":44}],
            "equity":[{"date":"2026-10-01","values":{"ai":10024803}},{"date":"2026-10-29","values":{"ai":1,"team":2}}]}""",
        )
        assertEquals(1_000_000L, books.targetWon)
        assertEquals(-22.51, books.strategies.single().returnPct, 1e-9)
        assertEquals(mapOf("ai" to 10024803L), books.equity[0].values)
        assertEquals(mapOf("ai" to 1L, "team" to 2L), books.equity[1].values)

        val journals = LedgerParser.parseJournals(
            """{"as_of":"X","items":[{"date":"2026-12-03","title":"t","summary":["a"],"lessons":["b","c"],"body_md":"## 제목\n- 항목"}]}""",
        )
        assertEquals(listOf("b", "c"), journals.items.single().lessons)
        assertEquals("## 제목\n- 항목", journals.items.single().bodyMd)
    }
}
