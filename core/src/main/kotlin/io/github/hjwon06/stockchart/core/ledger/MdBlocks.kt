package io.github.hjwon06.stockchart.core.ledger

/** 일지 본문(body_md)의 한 덩어리. 화면은 종류마다 모양만 정한다. */
sealed interface MdBlock {
    /** `## 제목` */
    data class Heading(val text: String) : MdBlock

    /** `- 항목` */
    data class Item(val text: String) : MdBlock

    /** `  - 하위 항목` */
    data class SubItem(val text: String) : MdBlock

    /** 그 밖의 줄. 이어진 줄은 공백 하나로 이어 한 문단. */
    data class Paragraph(val text: String) : MdBlock

    /** 이어진 `|` 줄. 첫 줄이 [header], `|---|` 줄은 건너뛴다. 칸은 앞뒤 공백을 뺐다. */
    data class Table(val header: List<String>, val rows: List<List<String>>) : MdBlock
}

object MdBlocks {
    fun parse(bodyMd: String): List<MdBlock> {
        val out = ArrayList<MdBlock>()
        val para = ArrayList<String>()
        var table: ArrayList<List<String>>? = null

        fun flush() {
            if (para.isNotEmpty()) {
                out.add(MdBlock.Paragraph(para.joinToString(" ")))
                para.clear()
            }
            table?.let { out.add(MdBlock.Table(it.first(), it.drop(1))) }
            table = null
        }

        for (raw in bodyMd.lines()) {
            val line = raw.trimEnd()
            when {
                line.isBlank() -> flush()
                line.startsWith("|") -> {
                    if (table == null) {
                        flush()
                        table = ArrayList()
                    }
                    val t = table!!
                    // 머리 줄은 구분선처럼 보여도 머리다. 건너뛰는 건 그 아래 구분선뿐
                    if (t.isEmpty() || !isDivider(line)) t.add(cells(line))
                }
                line.startsWith("## ") -> { flush(); out.add(MdBlock.Heading(line.substring(3).trim())) }
                line.startsWith("- ") -> { flush(); out.add(MdBlock.Item(line.substring(2).trim())) }
                line.startsWith("  - ") -> { flush(); out.add(MdBlock.SubItem(line.substring(4).trim())) }
                else -> {
                    if (table != null) flush()
                    para.add(line.trim())
                }
            }
        }
        flush()
        return out
    }

    private fun isDivider(line: String): Boolean =
        '-' in line && line.all { it == '|' || it == '-' || it == ':' || it == ' ' }

    private fun cells(line: String): List<String> =
        line.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }
}
