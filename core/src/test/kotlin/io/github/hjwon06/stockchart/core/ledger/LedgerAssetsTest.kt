package io.github.hjwon06.stockchart.core.ledger

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/** 앱에 실려 나가는 6파일을 그대로 읽는다. 파일이 없으면 readText 가 던져 실패한다(건너뛰지 않는다). */
class LedgerAssetsTest {
    private fun asset(name: String): String = File("../app/src/main/assets/ledger/$name").readText()

    @Test
    fun allSixFilesParseAndShareOneAsOf() {
        val books = LedgerParser.parseBooks(asset("books.json"))
        val trades = LedgerParser.parseTrades(asset("trades.json"))
        val decisions = LedgerParser.parseDecisions(asset("decisions.json"))
        val holdings = LedgerParser.parseHoldings(asset("holdings.json"))
        val today = LedgerParser.parseToday(asset("today.json"))
        val journals = LedgerParser.parseJournals(asset("journals.json"))

        val asOfs = listOf(books.asOf, trades.asOf, decisions.asOf, holdings.asOf, today.asOf, journals.asOf)
        assertEquals(1, asOfs.toSet().size, "as_of 가 서로 다르다: $asOfs")

        assertEquals(6, books.strategies.size)
        assertTrue(trades.entries.isNotEmpty())
        assertTrue(decisions.items.isNotEmpty())
        assertTrue(holdings.items.isNotEmpty())
        assertTrue(today.sessions.isNotEmpty())
        assertTrue(journals.items.isNotEmpty())
    }

    @Test
    fun tradeIdsAreAscending() {
        val ids = LedgerParser.parseTrades(asset("trades.json")).entries.map { it.id }
        assertEquals(ids.sorted(), ids, "entries 는 id 순이어야 한다")
    }
}
