package io.github.hjwon06.stockchart.chart

import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import io.github.hjwon06.stockchart.R
import io.github.hjwon06.stockchart.SourceLabels
import io.github.hjwon06.stockchart.core.PriceFormat
import io.github.hjwon06.stockchart.core.ledger.Side
import io.github.hjwon06.stockchart.core.ledger.TradeMarker
import io.github.hjwon06.stockchart.core.ledger.WhyCard
import io.github.hjwon06.stockchart.core.ledger.WhyRow
import java.util.Locale

/**
 * 차트 아래 '왜 샀나' 판(대화상자 아님). 카드([WhyCard])를 글자로 풀어 보인다.
 * 숫자는 카드에 든 그대로 — 여기서 다시 계산하지 않는다. 길면 판 안에서만 스크롤한다.
 * 본문 14sp, 보조 12sp, 이전 · 다음 · 닫기 48dp.
 */
class WhyPanel(root: View, onClose: () -> Unit, private val onStep: (TradeMarker) -> Unit) {

    private val panel: View = root.findViewById(R.id.why_panel)
    private val scroll: ScrollView = root.findViewById(R.id.why_scroll)
    private val content: LinearLayout = root.findViewById(R.id.why_content)
    private val title: TextView = root.findViewById(R.id.why_title)
    private val summary: TextView = root.findViewById(R.id.why_summary)
    private val context = root.context
    private val density = context.resources.displayMetrics.density

    private val prevButton: View = root.findViewById(R.id.why_prev)
    private val nextButton: View = root.findViewById(R.id.why_next)
    private var prevTarget: TradeMarker? = null
    private var nextTarget: TradeMarker? = null

    init {
        root.findViewById<View>(R.id.why_close).setOnClickListener { onClose() }
        prevButton.setOnClickListener { prevTarget?.let(onStep) }
        nextButton.setOnClickListener { nextTarget?.let(onStep) }
    }

    val isShowing: Boolean get() = panel.visibility == View.VISIBLE

    /** [prev] · [next] 가 null 이면 처음 · 끝이라 그 단추를 흐리게 하고 누를 수 없게 한다. */
    fun show(card: WhyCard, prev: TradeMarker?, next: TradeMarker?) {
        prevTarget = prev
        nextTarget = next
        enable(prevButton, prev != null)
        enable(nextButton, next != null)
        val sideText = context.getString(if (card.side == Side.BUY) R.string.why_side_buy else R.string.why_side_sell)
        title.text = context.getString(R.string.why_title, card.date, sideText)
        summary.text = context.getString(R.string.why_summary, card.qty, PriceFormat.won(Math.round(card.avgPrice)))
        content.removeAllViews()
        for ((i, row) in card.rows.withIndex()) addRow(row, card.side, i > 0)
        scroll.scrollTo(0, 0)
        panel.visibility = View.VISIBLE
        capHeight()
    }

    fun hide() {
        panel.visibility = View.GONE
    }

    private fun enable(button: View, on: Boolean) {
        button.isEnabled = on
        button.alpha = if (on) 1f else DISABLED_ALPHA
    }

    private fun addRow(row: WhyRow, side: Side, divider: Boolean) {
        if (divider) {
            content.addView(
                View(context).apply { setBackgroundColor(ContextCompat.getColor(context, R.color.line)) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply { topMargin = dp(8) },
            )
        }
        val price = PriceFormat.won(row.price)
        val label = SourceLabels.of(row.source)
        val head = if (label.isEmpty()) context.getString(R.string.why_row_nosource, row.qty, price)
        else context.getString(R.string.why_row, row.qty, price, label)
        line(head, BODY_SP, R.color.text_primary, bold = true, top = 8)

        val d = row.decision
        if (d == null) {
            // 규칙이 판 매도는 AI 가 정한 게 아니다. 판단이 없는 다른 행은 기록이 없다고만 적는다.
            val rule = side == Side.SELL && row.source != null && row.source != "decision"
            line(context.getString(if (rule) R.string.why_rule_sell else R.string.why_no_decision), BODY_SP, R.color.text_secondary, top = 4)
        } else {
            d.confidence?.let { line(context.getString(R.string.why_confidence, it.toString()), BODY_SP, R.color.text_primary, top = 4) }
            for (r in d.reasons) line(context.getString(R.string.why_reason_item, r), BODY_SP, R.color.text_primary, top = 2)
            if (d.evidenceTitles.isNotEmpty()) {
                line(context.getString(R.string.why_evidence_head), SUB_SP, R.color.text_secondary, top = 6)
                for (t in d.evidenceTitles) line(context.getString(R.string.why_reason_item, t), BODY_SP, R.color.text_primary, top = 2)
            }
        }

        // 어느 묶음에도 안 든 행(outcome null)은 결과 줄을 그리지 않는다
        val e = row.outcome ?: return
        val pnl = e.pnl
        val pct = e.returnPct
        val closed = e.closed && pnl != null && pct != null
        val outcome = if (closed) {
            context.getString(
                R.string.why_outcome_closed,
                PriceFormat.signedWon(pnl!!),
                String.format(Locale.US, "%+.2f", pct!!),
                SourceLabels.of(e.exit),
            )
        } else {
            context.getString(R.string.why_outcome_open)
        }
        val color = if (closed && pnl!! > 0) R.color.price_up else if (closed && pnl!! < 0) R.color.price_down else R.color.text_primary
        line(outcome, BODY_SP, color, top = 6)
    }

    private fun line(text: String, sp: Float, color: Int, bold: Boolean = false, top: Int = 0) {
        val tv = TextView(context).apply {
            this.text = text
            textSize = sp
            setTextColor(ContextCompat.getColor(context, color))
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        content.addView(tv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) })
    }

    /** 내용이 길면 화면 높이의 40% 에서 자르고 판 안에서 스크롤한다. 차트는 그만큼 줄어든다. */
    private fun capHeight() {
        val metrics = context.resources.displayMetrics
        content.measure(
            View.MeasureSpec.makeMeasureSpec(metrics.widthPixels, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        val max = (metrics.heightPixels * MAX_SHARE).toInt()
        scroll.layoutParams = scroll.layoutParams.apply { height = Math.min(content.measuredHeight, max) }
    }

    private fun dp(v: Int): Int = (v * density).toInt()

    private companion object {
        const val BODY_SP = 14f
        const val SUB_SP = 12f
        const val MAX_SHARE = 0.4f
        const val DISABLED_ALPHA = 0.3f
    }
}
