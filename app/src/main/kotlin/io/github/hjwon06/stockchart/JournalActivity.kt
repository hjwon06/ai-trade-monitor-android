package io.github.hjwon06.stockchart

import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import io.github.hjwon06.stockchart.core.ledger.MdBlock
import io.github.hjwon06.stockchart.core.ledger.MdBlocks
import kotlinx.coroutines.launch

/** 일지 하루치. 제목 · 날짜 · 요약 · 본문 블록 · 배운 것(비면 숨김). */
class JournalActivity : AppCompatActivity() {

    private lateinit var body: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_journal)
        body = findViewById(R.id.journal_body)
        val date = intent.getStringExtra(EXTRA_DATE)

        lifecycleScope.launch {
            val ledger = LedgerRepository(this@JournalActivity).load().getOrElse {
                findViewById<TextView>(R.id.journal_status).setText(R.string.load_ledger_failed)
                return@launch
            }
            val j = ledger.journals.items.firstOrNull { it.date == date }
            if (j == null) {
                findViewById<TextView>(R.id.journal_status).setText(R.string.journal_missing)
                return@launch
            }
            findViewById<View>(R.id.journal_status).visibility = View.GONE
            findViewById<TextView>(R.id.journal_title).text = j.title
            findViewById<TextView>(R.id.journal_date).text = j.date
            j.summary.forEach { body.addView(item(it, 0)) }
            MdBlocks.parse(j.bodyMd).forEach { body.addView(block(it)) }
            if (j.lessons.isNotEmpty()) {
                body.addView(heading(getString(R.string.journal_lessons)))
                j.lessons.forEach { body.addView(item(it, 0)) }
            }
        }
    }

    private fun block(b: MdBlock): View = when (b) {
        is MdBlock.Heading -> heading(b.text)
        is MdBlock.Item -> item(b.text, 0)
        is MdBlock.SubItem -> item(b.text, 20)
        is MdBlock.Table -> table(b.header, b.rows)
        is MdBlock.Paragraph -> text(b.text, 15f, top = 8)
    }

    private fun heading(s: String): View =
        text(s, 17f, top = 20).apply { setTypeface(null, Typeface.BOLD) }

    private fun item(s: String, indentDp: Int): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = lp(top = 4, start = indentDp)
        addView(TextView(context).apply {
            text = "•"
            textSize = 15f
            setTextColor(color(R.color.text_secondary))
            layoutParams = LinearLayout.LayoutParams(dp(16), ViewGroup.LayoutParams.WRAP_CONTENT)
        })
        addView(text(s, 15f, top = 0).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
    }

    /** 가로 스크롤 표. 칸은 최대 220dp 에서 줄바꿈, 머리는 굵게, 첫 칸 왼쪽 · 나머지 오른쪽. */
    private fun table(header: List<String>, rows: List<List<String>>): View {
        val cols = maxOf(header.size, rows.maxOfOrNull { it.size } ?: 0)
        val grid = TableLayout(this)
        grid.addView(rule())
        (listOf(header) + rows).forEachIndexed { r, cells ->
            grid.addView(TableRow(this).apply {
                for (c in 0 until cols) {
                    addView(TextView(context).apply {
                        text = cells.getOrElse(c) { "" }
                        textSize = 14f
                        maxWidth = dp(220)
                        gravity = if (c == 0) Gravity.START else Gravity.END
                        setPadding(dp(8), dp(8), dp(8), dp(8))
                        setTextColor(color(R.color.text_primary))
                        if (r == 0) setTypeface(null, Typeface.BOLD)
                    })
                }
            })
            grid.addView(rule())
        }
        return HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = lp(top = 8)
            addView(grid)
        }
    }

    private fun rule(): View = View(this).apply {
        setBackgroundColor(color(R.color.line))
        layoutParams = TableLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
    }

    private fun text(s: String, size: Float, top: Int): TextView = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color(R.color.text_primary))
        layoutParams = lp(top = top)
    }

    private fun lp(top: Int, start: Int = 0) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
    ).apply {
        topMargin = dp(top)
        marginStart = dp(start)
    }

    private fun color(id: Int) = ContextCompat.getColor(this, id)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_DATE = "date"
    }
}
