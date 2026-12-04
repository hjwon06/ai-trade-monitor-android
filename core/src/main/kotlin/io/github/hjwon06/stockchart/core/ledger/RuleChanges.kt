package io.github.hjwon06.stockchart.core.ledger

/** rule_changes.json 의 규칙 하나. [kind] 는 start | change, [session] 은 am | pm. */
data class RuleChange(
    val date: String,
    val session: String,
    val kind: String,
    val title: String,
    val detail: List<String>,
    val ref: String,
)

data class RuleChangeLog(val asOf: String, val book: String, val source: String, val items: List<RuleChange>)

/**
 * AI 장부 규칙이 바뀐 날(docs/LEDGER.md). 칸 읽기는 [LedgerParser.parseRuleChanges] 가 하고,
 * 여기서는 계약 — items 5개(start 1 + change 4) · 날짜 꼴 · 오래된 순 · kind · session — 을 검사한다.
 * 어기면 파일 이름(rule_changes.json)과 칸 이름이 든 IllegalArgumentException.
 */
object RuleChanges {
    const val FILE = "rule_changes.json"
    const val KIND_START = "start"
    const val KIND_CHANGE = "change"

    private val DATE = Regex("""\d{4}-\d{2}-\d{2}""")

    fun parse(json: String): RuleChangeLog = LedgerParser.parseRuleChanges(json)

    fun check(log: RuleChangeLog): RuleChangeLog {
        val items = log.items
        require(items.size == 5) { "$FILE.items: 5개여야 한다 (지금 ${items.size}개)" }
        items.forEachIndexed { i, it ->
            val w = "$FILE.items[$i]"
            require(DATE.matches(it.date) && runCatching { java.time.LocalDate.parse(it.date) }.isSuccess) {
                "$w.date: yyyy-MM-dd 여야 한다: ${it.date}"
            }
            require(it.kind == KIND_START || it.kind == KIND_CHANGE) { "$w.kind: start 또는 change 여야 한다: ${it.kind}" }
            require(it.session == "am" || it.session == "pm") { "$w.session: am 또는 pm 이어야 한다: ${it.session}" }
            if (i > 0) {
                require(items[i - 1].date <= it.date) {
                    "$w.date: 오래된 순이어야 한다: ${items[i - 1].date} 다음에 ${it.date}"
                }
            }
        }
        require(items.count { it.kind == KIND_START } == 1) { "$FILE.items.kind: start 는 1개여야 한다" }
        require(items.first().kind == KIND_START) { "$FILE.items[0].kind: 첫 항목은 start 여야 한다" }
        return log
    }
}
