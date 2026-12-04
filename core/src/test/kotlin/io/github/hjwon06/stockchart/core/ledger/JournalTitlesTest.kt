package io.github.hjwon06.stockchart.core.ledger

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class JournalTitlesTest {
    private val journals = LedgerParser.parseJournals(File("../app/src/main/assets/ledger/journals.json").readText())

    @Test
    fun everyRealTitleKeepsANonBlankRestAfterThePrefixIsCut() {
        assertTrue(journals.items.isNotEmpty())
        for (j in journals.items) {
            val short = JournalTitles.short(j.title)
            assertTrue(short.isNotBlank(), j.title)
        }
    }

    @Test
    fun realTitlesActuallyLoseTheirPrefix() {
        // 앞머리를 못 떼는 채로 통과하지 않게: 날짜로 시작하는 제목은 전부 짧아져야 한다
        assertTrue(journals.items.any { it.title.contains("매매일지: ") })
        for (j in journals.items.filter { it.title.contains("매매일지: ") }) {
            assertTrue(JournalTitles.short(j.title).length < j.title.length, j.title)
        }
    }

    @Test
    fun cutsBothDateForms() {
        assertEquals("전선주…", JournalTitles.short("2026-12-03 매매일지: 전선주…"))
        assertEquals("오늘…", JournalTitles.short("11/30 매매일지: 오늘…"))
        assertEquals("오늘…", JournalTitles.short("1/5 매매일지: 오늘…"))
    }

    @Test
    fun titleWithoutPrefixStaysAsIs() {
        assertEquals("전선주 이야기", JournalTitles.short("전선주 이야기"))
        assertEquals("매매일지: 전선주", JournalTitles.short("매매일지: 전선주"))
        assertEquals("", JournalTitles.short(""))
    }
}
