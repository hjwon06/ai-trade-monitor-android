package io.github.hjwon06.stockchart.chart

import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import io.github.hjwon06.stockchart.R
import io.github.hjwon06.stockchart.core.ledger.Side
import io.github.hjwon06.stockchart.core.ledger.TradeMarker

/**
 * 차트 위 매매 날짜 칩 줄. 맨 앞 'AI 매매 n', 뒤로 표식마다 칩 하나('12-01 매수', 표식 순서 그대로).
 * RecyclerView 없이 가로 스크롤 한 줄 — 표식은 많아야 17개. 칩 48dp · 14sp.
 * 표식이 없거나 [setSuppressed] 면 줄 전체를 숨긴다.
 */
class TradeChips(root: View, private val onPick: (TradeMarker) -> Unit) {

    private val scroll: HorizontalScrollView = root.findViewById(R.id.chips_scroll)
    private val row: LinearLayout = root.findViewById(R.id.chips_row)
    private val context = root.context
    private val density = context.resources.displayMetrics.density

    private var markers: List<TradeMarker> = emptyList()
    private var selected = -1
    private var suppressed = false

    fun bind(list: List<TradeMarker>) {
        markers = list
        selected = -1
        row.removeAllViews()
        if (list.isNotEmpty()) {
            row.addView(
                TextView(context).apply {
                    text = context.getString(R.string.chip_head, list.size)
                    textSize = TEXT_SP
                    gravity = Gravity.CENTER_VERTICAL
                    setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(HEIGHT_DP)).apply { marginEnd = dp(GAP_DP) },
            )
            for ((i, m) in list.withIndex()) row.addView(chip(i, m), chipParams())
        }
        refreshVisibility()
    }

    /** 재생 · 성능 시험 중에는 숨기고, 끝나면 다시 보인다. */
    fun setSuppressed(value: Boolean) {
        suppressed = value
        refreshVisibility()
    }

    /** [marker] 칩을 강조하고 칩 줄에서 보이게 민다. null 이면 강조만 푼다(줄은 남는다). */
    fun select(marker: TradeMarker?) {
        val old = selected
        selected = if (marker == null) -1 else markers.indexOf(marker)
        if (old >= 0) paint(old)
        if (selected < 0) return
        paint(selected)
        val chip = row.getChildAt(selected + HEAD_COUNT) ?: return
        scroll.post {
            val target = chip.left - (scroll.width - chip.width) / 2
            scroll.smoothScrollTo(target.coerceAtLeast(0), 0)
        }
    }

    private fun refreshVisibility() {
        scroll.visibility = if (markers.isEmpty() || suppressed) View.GONE else View.VISIBLE
    }

    private fun chip(i: Int, m: TradeMarker): TextView {
        val sideText = context.getString(if (m.side == Side.BUY) R.string.why_side_buy else R.string.why_side_sell)
        val day = m.date.substring(5) // yyyy-MM-dd → MM-dd
        return TextView(context).apply {
            text = context.getString(R.string.chip_label, day, sideText)
            contentDescription = context.getString(R.string.chip_desc, m.date, sideText)
            textSize = TEXT_SP
            gravity = Gravity.CENTER
            setPadding(dp(PAD_DP), 0, dp(PAD_DP), 0)
            minWidth = dp(HEIGHT_DP)
            setTextColor(ContextCompat.getColor(context, sideColor(m)))
            setOnClickListener { onPick(markers[i]) }
            background = border(m, false)
        }
    }

    private fun paint(i: Int) {
        val v = row.getChildAt(i + HEAD_COUNT) ?: return
        v.background = border(markers[i], i == selected)
    }

    private fun border(m: TradeMarker, on: Boolean) = GradientDrawable().apply {
        setColor(ContextCompat.getColor(context, R.color.surface))
        cornerRadius = dp(RADIUS_DP).toFloat()
        setStroke(
            dp(if (on) 2 else 1),
            ContextCompat.getColor(context, if (on) sideColor(m) else R.color.line),
        )
    }

    private fun sideColor(m: TradeMarker): Int = if (m.side == Side.BUY) R.color.price_up else R.color.price_down

    private fun chipParams() =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(HEIGHT_DP)).apply { marginEnd = dp(GAP_DP) }

    private fun dp(v: Int): Int = (v * density).toInt()

    private companion object {
        const val HEIGHT_DP = 48
        const val TEXT_SP = 14f
        const val PAD_DP = 14
        const val GAP_DP = 8
        const val RADIUS_DP = 8
        const val HEAD_COUNT = 1 // 칩 앞의 'AI 매매 n' 글자
    }
}
