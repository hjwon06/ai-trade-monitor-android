package io.github.hjwon06.stockchart

import android.content.Context
import android.view.View
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import io.github.hjwon06.stockchart.core.ledger.JournalTitles
import io.github.hjwon06.stockchart.core.ledger.RuleChanges

/**
 * 일지 탭. 날짜(크게) · 제목(앞머리 뗀 것) · 요약 첫 줄. 누르면 [JournalActivity](하루치 화면 제목은 원문).
 * 규칙이 바뀐 날(rule_changes.json 의 change)은 줄 안에 '규칙 변경' 작은 표, today.json 날짜 줄은 맨 위에 '오늘' 과 회차 흐름.
 * 그날 일지가 아직 없으면 오늘 줄만 따로 맨 위에 둔다(눌러도 열 일지가 없다). 그리기는 [JournalListAdapter] 가 한다.
 */
class JournalListScreen(context: Context, root: View) {

    private val list: RecyclerView = root.findViewById<RecyclerView>(R.id.journal_list).apply {
        layoutManager = LinearLayoutManager(context)
    }
    private val todayTitle = context.getString(R.string.journal_today_title)

    fun bind(ledger: LedgerData) {
        val today = ledger.today.date
        val flows = ledger.board.sessions
        val changes = ledger.ruleChanges.items.filter { it.kind == RuleChanges.KIND_CHANGE }.groupBy { it.date }

        val journals = ledger.journals.items
        val todayRow = journals.firstOrNull { it.date == today }
        val items = buildList {
            if (todayRow == null) {
                add(JournalListItem(today, todayTitle, "", true, flows, changes[today].orEmpty(), openDate = null))
            }
            // 오늘 줄이 일지 안에 있으면 맨 위로 올린다. 나머지는 장부 순서 그대로.
            (listOfNotNull(todayRow) + journals.filter { it !== todayRow }).forEach { j ->
                val isToday = j.date == today
                add(
                    JournalListItem(
                        date = j.date,
                        title = JournalTitles.short(j.title),
                        first = j.summary.firstOrNull().orEmpty(),
                        isToday = isToday,
                        flows = if (isToday) flows else emptyList(),
                        changes = changes[j.date].orEmpty(),
                        openDate = j.date,
                    ),
                )
            }
        }
        list.adapter = JournalListAdapter(items)
    }
}
