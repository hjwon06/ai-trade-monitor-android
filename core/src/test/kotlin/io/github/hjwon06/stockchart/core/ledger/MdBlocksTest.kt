package io.github.hjwon06.stockchart.core.ledger

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class MdBlocksTest {
    @Test
    fun everyKindParsesOnce() {
        val md = "## 오늘\n- 항목\n  - 하위\n| 종목 | 손익 |\n|---|---|\n| A | 1 |\n| B | -2 |\n\n문단 첫 줄\n이어진 줄"
        assertEquals(
            listOf(
                MdBlock.Heading("오늘"),
                MdBlock.Item("항목"),
                MdBlock.SubItem("하위"),
                MdBlock.Table(listOf("종목", "손익"), listOf(listOf("A", "1"), listOf("B", "-2"))),
                MdBlock.Paragraph("문단 첫 줄 이어진 줄"),
            ),
            MdBlocks.parse(md),
        )
    }

    @Test
    fun blankLineSplitsParagraphsAndTables() {
        assertEquals(
            listOf(MdBlock.Paragraph("가"), MdBlock.Paragraph("나")),
            MdBlocks.parse("가\n\n나"),
        )
        val two = MdBlocks.parse("|a|b|\n|---|---|\n|1|2|\n\n|c|\n|---|\n|3|")
        assertEquals(2, two.count { it is MdBlock.Table })
        assertEquals(MdBlock.Table(listOf("c"), listOf(listOf("3"))), two[1])
    }

    @Test
    fun tableCellsAreTrimmedAndDividerWithColonsIsSkipped() {
        val t = MdBlocks.parse("|  종목  |  손익 |\n| :--- | ---: |\n|  A  |  1 |").single() as MdBlock.Table
        assertEquals(listOf("종목", "손익"), t.header)
        assertEquals(listOf(listOf("A", "1")), t.rows)
    }

    @Test
    fun tableDirectlyAfterItemAndBeforeHeadingKeepsBothSides() {
        val blocks = MdBlocks.parse("- 가\n|a|\n|---|\n|1|\n## 끝")
        assertEquals(listOf("Item", "Table", "Heading"), blocks.map { it::class.simpleName })
    }

    @Test
    fun unknownLinesAreKeptAsParagraphs() {
        assertEquals(listOf(MdBlock.Paragraph("- 더 깊은 항목")), MdBlocks.parse("    - 더 깊은 항목"))
        assertEquals(listOf(MdBlock.Paragraph("###작은제목")), MdBlocks.parse("###작은제목"))
        assertEquals(listOf(MdBlock.Paragraph("-")), MdBlocks.parse("-"))
        // 표 바로 뒤 문단은 표에 안 붙는다
        val after = MdBlocks.parse("|a|\n|---|\n|1|\n설명")
        assertEquals(listOf(MdBlock.Table(listOf("a"), listOf(listOf("1"))), MdBlock.Paragraph("설명")), after)
    }

    @Test
    fun emptyAndBlankBodiesGiveNoBlocks() {
        assertTrue(MdBlocks.parse("").isEmpty())
        assertTrue(MdBlocks.parse("\n \n").isEmpty())
    }

    @Test
    fun allJournalsHaveBlocksAndTableCountMatchesTableStarts() {
        val journals = LedgerParser.parseJournals(
            File("../app/src/main/assets/ledger/journals.json").readText(),
        ).items
        assertEquals(44, journals.size)
        for (j in journals) {
            val blocks = MdBlocks.parse(j.bodyMd)
            assertTrue(blocks.isNotEmpty(), "${j.date} 블록 0개")
            // 표가 시작되는 곳 = '|' 줄인데 바로 앞 줄이 '|' 줄이 아닌 곳
            val lines = j.bodyMd.lines().map { it.trimEnd() }
            val starts = lines.indices.count { lines[it].startsWith("|") && (it == 0 || !lines[it - 1].startsWith("|")) }
            assertEquals(starts, blocks.count { it is MdBlock.Table }, j.date)
        }
        // 실제 파일은 계약상 제목과 항목을 쓴다
        val kinds = journals.flatMap { MdBlocks.parse(it.bodyMd) }.map { it::class }.toSet()
        assertTrue(MdBlock.Heading::class in kinds && MdBlock.Item::class in kinds, kinds.toString())
    }
}
