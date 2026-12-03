package io.github.hjwon06.stockchart.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TextAppendTest {
    private fun won(v: Long) = StringBuilder().also { TextAppend.appendWon(it, v) }.toString()

    @Test
    fun wonGroupsThousands() {
        assertEquals("195,500", won(195_500))
        assertEquals("0", won(0))
        assertEquals("999", won(999))
        assertEquals("1,000", won(1_000))
        assertEquals("1,005", won(1_005))
        assertEquals("1,000,000", won(1_000_000))
    }

    @Test
    fun wonKeepsSign() {
        assertEquals("-500", won(-500))
        assertEquals("-1,234", won(-1_234))
    }

    @Test
    fun wonTerminatesOnLongExtremes() {
        assertEquals("9,223,372,036,854,775,807", won(Long.MAX_VALUE))
        // 이전 구현은 -Long.MIN_VALUE 가 그대로 음수라 재귀가 끝나지 않았다
        assertEquals("-9,223,372,036,854,775,808", won(Long.MIN_VALUE))
    }

    @Test
    fun dateAndPct() {
        fun date(s: String) = StringBuilder().also { TextAppend.appendDate(it, s) }.toString()
        fun pct(c: Long, b: Long) = StringBuilder().also { TextAppend.appendPct(it, c, b) }.toString()
        assertEquals("2024.12.03", date("20241203"))
        assertEquals("2024.12.03 09:05", date("202412030905"))
        assertEquals("2024", date("2024"))
        assertEquals("+1.19%", pct(2_300, 193_200))
        assertEquals("-0.50%", pct(-500, 100_000))
        assertEquals("0.00%", pct(100, 0))
        assertEquals("0.00%", pct(0, 100))
    }
}
