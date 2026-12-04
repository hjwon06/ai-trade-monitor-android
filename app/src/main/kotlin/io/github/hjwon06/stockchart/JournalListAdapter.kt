package io.github.hjwon06.stockchart

import android.content.Context
import android.content.Intent
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.LeadingMarginSpan
import android.text.style.TabStopSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import io.github.hjwon06.stockchart.core.ledger.RuleChange
import io.github.hjwon06.stockchart.core.ledger.SessionFlow

/**
 * 일지 탭 줄 하나. [flows] 는 오늘 줄에서만 채워진다. [openDate] 가 null 이면 눌러도 열 일지가 없다.
 * 오늘 줄과 날짜 줄은 같은 item_journal 이지만 보기 종류를 나눈다.
 */
data class JournalListItem(
    val date: String,
    val title: String,
    val first: String,
    val isToday: Boolean,
    val flows: List<SessionFlow>,
    val changes: List<RuleChange>,
    val openDate: String?,
)

/** 일지 탭 목록. 날짜(크게) · 제목 · 요약 첫 줄, 오늘 줄은 회차 흐름, 규칙 바뀐 날은 '규칙 변경' 작은 표. */
class JournalListAdapter(private val items: List<JournalListItem>) : RecyclerView.Adapter<JournalListAdapter.Holder>() {

    override fun getItemCount(): Int = items.size

    override fun getItemViewType(position: Int): Int = if (items[position].isToday) TYPE_TODAY else TYPE_DAY

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_journal, parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(items[position])

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        private val date: TextView = view.findViewById(R.id.journal_date)
        private val todayTag: TextView = view.findViewById(R.id.journal_today_tag)
        private val title: TextView = view.findViewById(R.id.journal_title)
        private val first: TextView = view.findViewById(R.id.journal_first)
        private val flow: TextView = view.findViewById(R.id.journal_flow)
        private val change: View = view.findViewById(R.id.journal_change)
        private val changeRows: TextView = view.findViewById(R.id.journal_change_rows)

        fun bind(item: JournalListItem) {
            val context = itemView.context
            date.text = item.date.drop(5).replace('-', '.')
            title.text = item.title
            first.text = item.first
            first.visibility = if (item.first.isEmpty()) View.GONE else View.VISIBLE
            todayTag.visibility = if (item.isToday) View.VISIBLE else View.GONE
            if (item.isToday) todayTag.setText(R.string.journal_today_tag)

            flow.text = item.flows.joinToString("\n") { f ->
                context.getString(
                    R.string.journal_flow_line,
                    sessionName(context, f.session),
                    f.candidates.toString(),
                    f.aiBuy.toString(),
                    f.rulePassed?.toString() ?: NONE,
                    f.bought.toString(),
                )
            }
            flow.visibility = if (item.flows.isEmpty()) View.GONE else View.VISIBLE

            change.visibility = if (item.changes.isEmpty()) View.GONE else View.VISIBLE
            changeRows.text = changeText(context, item.changes)

            val open = item.openDate
            // setOnClickListener 는 누를 수 있음을 다시 켜므로 리스너를 먼저 걸고 그 뒤에 끈다.
            itemView.setOnClickListener(
                if (open == null) null else View.OnClickListener {
                    context.startActivity(Intent(context, JournalActivity::class.java).putExtra(JournalActivity.EXTRA_DATE, open))
                },
            )
            itemView.isClickable = open != null
            itemView.isFocusable = open != null
        }

        /** 줄마다 '오전 [탭] 제목' — 제목이 길어 줄을 넘어가도 세션 칸만큼 들여 써서 두 칸이 어긋나지 않는다. */
        private fun changeText(context: Context, changes: List<RuleChange>): CharSequence {
            val out = SpannableStringBuilder()
            val indent = (INDENT_DP * context.resources.displayMetrics.density).toInt()
            val secondary = ContextCompat.getColor(context, R.color.text_secondary)
            changes.forEachIndexed { i, c ->
                if (i > 0) out.append('\n')
                val start = out.length
                val label = sessionName(context, c.session)
                out.append(label)
                out.setSpan(AbsoluteSizeSpan(SESSION_SP, true), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                out.setSpan(ForegroundColorSpan(secondary), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                out.append('\t').append(c.title)
                out.setSpan(LeadingMarginSpan.Standard(0, indent), start, out.length, Spanned.SPAN_PARAGRAPH or Spanned.SPAN_INCLUSIVE_EXCLUSIVE)
                out.setSpan(TabStopSpan.Standard(indent), start, out.length, Spanned.SPAN_PARAGRAPH or Spanned.SPAN_INCLUSIVE_EXCLUSIVE)
            }
            return out
        }

        private fun sessionName(context: Context, session: String): String = when (session) {
            "am" -> context.getString(R.string.session_am)
            "pm" -> context.getString(R.string.session_pm)
            else -> session
        }
    }

    private companion object {
        const val TYPE_TODAY = 0
        const val TYPE_DAY = 1
        const val NONE = "-"
        const val INDENT_DP = 40
        const val SESSION_SP = 12
    }
}
