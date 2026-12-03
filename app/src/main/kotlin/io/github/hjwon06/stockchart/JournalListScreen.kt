package io.github.hjwon06.stockchart

import android.content.Context
import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView

/** 일지 탭. 날짜(크게) · 제목 · 요약 첫 줄. 누르면 [JournalActivity]. */
class JournalListScreen(private val context: Context, root: View) {

    private val list: ViewGroup = root.findViewById(R.id.journal_list)

    fun bind(ledger: LedgerData) {
        list.removeAllViews()
        ledger.journals.items.forEach { j ->
            val row = LayoutInflater.from(context).inflate(R.layout.item_journal, list, false)
            row.findViewById<TextView>(R.id.journal_date).text = j.date.drop(5).replace('-', '.')
            row.findViewById<TextView>(R.id.journal_title).text = j.title
            row.findViewById<TextView>(R.id.journal_first).apply {
                text = j.summary.firstOrNull().orEmpty()
                visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
            }
            row.setOnClickListener {
                context.startActivity(Intent(context, JournalActivity::class.java).putExtra(JournalActivity.EXTRA_DATE, j.date))
            }
            list.addView(row)
        }
    }
}
