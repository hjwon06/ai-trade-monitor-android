package io.github.hjwon06.stockchart.chart

import android.annotation.SuppressLint
import android.graphics.drawable.GradientDrawable
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import io.github.hjwon06.stockchart.R
import io.github.hjwon06.stockchart.core.ledger.Side
import io.github.hjwon06.stockchart.core.ledger.TradeMarker

/**
 * 차트 아래 맨 밑 '최근 매매' 손잡이 줄. 위로 24dp 넘게 끌거나 튕기거나 누르면 [onOpen] 에 가장 최근 매매를 준다.
 * 표식이 없거나 판이 열려 있거나 [setSuppressed] 면 줄 전체를 숨긴다.
 */
class TradeHandle(root: View, private val onOpen: (TradeMarker) -> Unit) {

    private val row: View = root.findViewById(R.id.trade_handle)
    private val label: TextView = root.findViewById(R.id.trade_handle_text)
    private val context = root.context

    private var latest: TradeMarker? = null
    private var suppressed = false
    private var panelOpen = false

    init {
        root.findViewById<View>(R.id.trade_handle_bar).background = GradientDrawable().apply {
            setColor(ContextCompat.getColor(context, R.color.line))
            cornerRadius = BAR_RADIUS_DP * context.resources.displayMetrics.density
        }
        // 누르기는 접근성 · 화면 읽기 사용자도 같은 길(performClick)로 온다
        row.setOnClickListener { latest?.let(onOpen) }
        attachVerticalSwipe(row, up = true, onSwipe = { latest?.let(onOpen) }, onTap = { row.performClick() })
    }

    /** [marker] 는 가장 최근 매매. null 이면 표식 없는 종목이라 줄을 숨긴다. */
    fun bind(marker: TradeMarker?) {
        latest = marker
        if (marker != null) {
            val side = context.getString(if (marker.side == Side.BUY) R.string.why_side_buy else R.string.why_side_sell)
            label.text = context.getString(R.string.handle_label, marker.date.substring(5), side, marker.qty.toInt()) // yyyy-MM-dd → MM-dd
        }
        refreshVisibility()
    }

    /** 재생 · 성능 시험 중에는 숨기고, 끝나면 다시 보인다. */
    fun setSuppressed(value: Boolean) {
        suppressed = value
        refreshVisibility()
    }

    /** 판이 열려 있는 동안은 숨기고, 닫히면 다시 보인다. */
    fun setPanelOpen(value: Boolean) {
        panelOpen = value
        refreshVisibility()
    }

    private fun refreshVisibility() {
        row.visibility = if (latest == null || suppressed || panelOpen) View.GONE else View.VISIBLE
    }

    private companion object {
        const val BAR_RADIUS_DP = 2f
    }
}

private const val SWIPE_DP = 24
private const val FLING_DP_PER_SEC = 600

/**
 * [view] 위에서 24dp 넘게 [up] 방향(위 또는 아래)으로 끌거나 그 방향으로 튕기면 [onSwipe] 를 한 번 부른다.
 * 가만히 눌렀다 떼면 [onTap]. 한 손짓에 한 번만.
 */
@SuppressLint("ClickableViewAccessibility")
internal fun attachVerticalSwipe(view: View, up: Boolean, onSwipe: () -> Unit, onTap: (() -> Unit)? = null) {
    val density = view.resources.displayMetrics.density
    val distance = SWIPE_DP * density
    val flingSpeed = FLING_DP_PER_SEC * density
    val sign = if (up) -1f else 1f // 화면 y 는 아래로 갈수록 커진다
    var fired = false
    val detector = GestureDetector(view.context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean {
            fired = false
            return true
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            if (e1 == null || fired) return true
            if ((e2.y - e1.y) * sign > distance) {
                fired = true
                onSwipe()
            }
            return true
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
            if (fired || e1 == null) return true
            if (vy * sign > flingSpeed && (e2.y - e1.y) * sign > 0f) {
                fired = true
                onSwipe()
            }
            return true
        }

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            onTap?.invoke()
            return true
        }
    })
    view.setOnTouchListener { _, event -> detector.onTouchEvent(event) }
}
