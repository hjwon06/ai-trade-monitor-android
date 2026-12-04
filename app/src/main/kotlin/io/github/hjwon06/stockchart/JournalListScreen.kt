package io.github.hjwon06.stockchart

import android.content.Context
import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import io.github.hjwon06.stockchart.core.ledger.JournalTitles
import io.github.hjwon06.stockchart.core.ledger.RuleChange
import io.github.hjwon06.stockchart.core.ledger.RuleChanges
import io.github.hjwon06.stockchart.core.ledger.SessionFlow

/**
 * 일지 탭. 날짜(크게) · 제목(앞머리 뗀 것) · 요약 첫 줄. 누르면 [JournalActivity](하루치 화면 제목은 원문).
 * 규칙이 바뀐 날(rule_changes.json 의 change)은 줄 안에 '규칙 변경' 작은 표, today.json 날짜 줄은 맨 위에 '오늘' 과 회차 흐름.
 * 그날 일지가 아직 없으면 오늘 줄만 따로 맨 위에 둔다(눌러도 열 일지가 없다).
 */
class JournalListScreen(private val context: Context, root: View) {

    private val list: ViewGroup = root.findViewById(R.id.journal_list)
    private val inflater = LayoutInflater.from(context)

    fun bind(ledger: LedgerData) {
        list.removeAllViews()
        val today = ledger.today.date
        val flows = ledger.board.sessions
        val changes = ledger.ruleChanges.items.filter { it.kind == RuleChanges.KIND_CHANGE }.groupBy { it.date }

        val items = ledger.journals.items
        val todayRow = items.firstOrNull { it.date == today }
        if (todayRow == null) {
            val row = newRow(today, context.getString(R.string.journal_today_title), "")
            row.isClickable = false
            row.isFocusable = false
            bindToday(row, today, flows)
            bindChanges(row, changes[today].orEmpty())
            list.addView(row)
        }
        // 오늘 줄이 일지 안에 있으면 맨 위로 올린다. 나머지는 장부 순서 그대로.
        (listOfNotNull(todayRow) + items.filter { it !== todayRow }).forEach { j ->
            val row = newRow(j.date, JournalTitles.short(j.title), j.summary.firstOrNull().orEmpty())
            if (j.date == today) bindToday(row, today, flows)
            bindChanges(row, changes[j.date].orEmpty())
            row.setOnClickListener {
                context.startActivity(Intent(context, JournalActivity::class.java).putExtra(JournalActivity.EXTRA_DATE, j.date))
            }
            list.addView(row)
        }
    }

    private fun newRow(date: String, title: String, first: String): View {
        val row = inflater.inflate(R.layout.item_journal, list, false)
        row.findViewById<TextView>(R.id.journal_date).text = date.drop(5).replace('-', '.')
        row.findViewById<TextView>(R.id.journal_title).text = title
        row.findViewById<TextView>(R.id.journal_first).apply {
            text = first
            visibility = if (first.isEmpty()) View.GONE else View.VISIBLE
        }
        return row
    }

    /** '오늘 · 12.03' 꼬리표 + 회차마다 한 줄 '오전 후보 30 → AI 사자 4 → 규칙 통과 3 → 매수 3'. */
    private fun bindToday(row: View, date: String, flows: List<SessionFlow>) {
        row.findViewById<TextView>(R.id.journal_today_tag).apply {
            text = context.getString(R.string.journal_today_tag, date.drop(5).replace('-', '.'))
            visibility = View.VISIBLE
        }
        val box = row.findViewById<ViewGroup>(R.id.journal_flow)
        flows.forEach { f ->
            val line = inflater.inflate(R.layout.item_journal_flow, box, false) as TextView
            line.text = context.getString(
                R.string.journal_flow_line,
                sessionName(f.session),
                f.candidates.toString(),
                f.aiBuy.toString(),
                f.rulePassed?.toString() ?: NONE,
                f.bought.toString(),
            )
            box.addView(line)
        }
        box.visibility = if (flows.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun bindChanges(row: View, changes: List<RuleChange>) {
        if (changes.isEmpty()) return
        val rows = row.findViewById<ViewGroup>(R.id.journal_change_rows)
        changes.forEach { c ->
            val line = inflater.inflate(R.layout.item_journal_change, rows, false)
            line.findViewById<TextView>(R.id.change_session).text = sessionName(c.session)
            line.findViewById<TextView>(R.id.change_title).text = c.title
            rows.addView(line)
        }
        row.findViewById<View>(R.id.journal_change).visibility = View.VISIBLE
    }

    private fun sessionName(session: String): String = when (session) {
        "am" -> context.getString(R.string.session_am)
        "pm" -> context.getString(R.string.session_pm)
        else -> session
    }

    private companion object {
        const val NONE = "-"
    }
}
