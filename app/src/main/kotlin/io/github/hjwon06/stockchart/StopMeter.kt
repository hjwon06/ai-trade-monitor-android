package io.github.hjwon06.stockchart

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import androidx.core.content.ContextCompat
import io.github.hjwon06.stockchart.core.PriceFormat

/**
 * 손절가 ~ 절반 익절가 사이의 눈금자. 평단은 세로 눈금, 현재가는 점.
 * 현재가가 두 끝 밖이면 눈금자를 그만큼 넓히고 막대도 현재가까지 늘린다(바깥 구간은 연한 색) — 점은 늘 막대 위. 양 끝 가격은 각자 막대 끝 아래 12sp 글자,
 * 겹치면 두 줄이라 높이는 글자 줄 수에 따라 달라진다(wrap_content).
 */
class StopMeter @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.line) }
    private val trackFaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_secondary)
        alpha = 70
    }
    private val tick = Paint().apply { color = ContextCompat.getColor(context, R.color.text_primary) }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_secondary)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, resources.displayMetrics)
    }
    private val rect = RectF()

    private var stop = 0L
    private var avg = 0L
    private var take = 0L
    private var now = 0L

    fun set(stop: Long, avg: Long, takeProfit: Long, current: Long) {
        this.stop = stop
        this.avg = avg
        this.take = takeProfit
        this.now = current
        leftText = context.getString(R.string.meter_stop, PriceFormat.won(stop))
        rightText = context.getString(R.string.meter_tp, PriceFormat.won(take))
        contentDescription = context.getString(
            R.string.meter_desc,
            PriceFormat.won(stop), PriceFormat.won(avg), PriceFormat.won(current), PriceFormat.won(takeProfit),
        )
        requestLayout()
        invalidate()
    }

    private val pad = 8f * density
    private val cy = 14f * density
    private val labelGap = 8f * density
    private val labelTop get() = cy + 14f * density
    private val lineH get() = label.descent() - label.ascent()

    private var leftText = ""
    private var rightText = ""

    /** 막대 끝 x 두 개와 양끝 글자가 놓일 자리. 글자가 겹치면 익절 글자는 둘째 줄로 내린다. */
    private class Plan(val leftX: Float, val rightX: Float, val twoRows: Boolean)

    private fun xOf(price: Long, w: Float): Float {
        val lo = minOf(stop, now, avg, take).toDouble()
        val hi = maxOf(stop, now, avg, take).toDouble()
        val span = if (hi > lo) hi - lo else 1.0
        return pad + ((price - lo) / span).toFloat() * (w - 2 * pad)
    }

    /**
     * 글자는 각자 막대 끝 아래: 손절은 왼쪽 끝을 손절 위치에, 익절은 오른쪽 끝을 익절 위치에 맞춘다.
     * 화면 밖으로 나가면 안쪽으로 붙이고, 두 글자가 겹치면(사이 8dp 미만) 익절 글자만 둘째 줄.
     */
    private fun plan(w: Float): Plan {
        val sx = xOf(stop, w)
        val tx = xOf(take, w)
        val lw = label.measureText(leftText)
        val rw = label.measureText(rightText)
        val leftX = sx.coerceIn(0f, maxOf(w - lw, 0f))
        val rightX = (tx - rw).coerceIn(0f, maxOf(w - rw, 0f))
        return Plan(leftX, rightX, leftX + lw + labelGap > rightX)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val rows = if (plan(w.toFloat()).twoRows) 2 else 1
        val want = (labelTop + lineH * rows + 2f * density).toInt()
        setMeasuredDimension(w, resolveSize(want, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val p = plan(w)
        fun x(price: Long): Float = xOf(price, w)

        val barH = 8f * density
        // 현재가가 익절가 위 · 손절가 아래면 막대를 현재가까지 늘리고, 바깥 구간은 같은 색을 연하게
        if (now > take || now < stop) {
            rect.set(x(minOf(stop, now)), cy - barH / 2, x(maxOf(take, now)), cy + barH / 2)
            canvas.drawRoundRect(rect, 4f * density, 4f * density, trackFaint)
        }
        rect.set(x(stop), cy - barH / 2, x(take), cy + barH / 2)
        canvas.drawRoundRect(rect, 4f * density, 4f * density, track)

        // 평단 눈금
        val ax = x(avg)
        canvas.drawRect(ax - density, cy - 10f * density, ax + density, cy + 10f * density, tick)

        // 현재가 점 — 평단 위면 빨강, 아래면 파랑
        dot.color = ContextCompat.getColor(
            context, if (now >= avg) R.color.price_up else R.color.price_down,
        )
        canvas.drawCircle(x(now), cy, 7f * density, dot)

        // 양 끝 가격은 각자 막대 끝 아래
        val base = labelTop - label.ascent()
        canvas.drawText(leftText, p.leftX, base, label)
        canvas.drawText(rightText, p.rightX, if (p.twoRows) base + lineH else base, label)
    }
}
