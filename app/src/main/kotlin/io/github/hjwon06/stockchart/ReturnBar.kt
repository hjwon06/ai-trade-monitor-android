package io.github.hjwon06.stockchart

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import kotlin.math.abs

/** 수익률 막대. 0 을 가운데 두고 오르면 오른쪽(빨강), 내리면 왼쪽(파랑)으로 [maxAbs] 대비 길이만큼 그린다. */
class ReturnBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.line) }
    private val axis = Paint().apply { color = ContextCompat.getColor(context, R.color.text_secondary) }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    private var pct = 0.0
    private var maxAbs = 1.0

    /** [maxAbs] 는 같은 목록에서 가장 큰 |수익률|. 0 이하면 막대를 그리지 않는다. */
    fun set(pct: Double, maxAbs: Double) {
        this.pct = pct
        this.maxAbs = maxAbs
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val barH = minOf(h, 8f * density)
        val top = (h - barH) / 2f
        val mid = w / 2f
        rect.set(0f, top, w, top + barH)
        canvas.drawRoundRect(rect, 4f * density, 4f * density, track)

        if (maxAbs > 0 && pct != 0.0) {
            val len = (abs(pct) / maxAbs).coerceIn(0.0, 1.0).toFloat() * mid
            val up = pct > 0
            fill.color = ContextCompat.getColor(context, if (up) R.color.price_up else R.color.price_down)
            if (up) rect.set(mid, top, mid + len, top + barH) else rect.set(mid - len, top, mid, top + barH)
            canvas.drawRect(rect, fill)
        }
        // 0 기준선
        canvas.drawRect(mid - density / 2f, 0f, mid + density / 2f, h, axis)
    }
}
