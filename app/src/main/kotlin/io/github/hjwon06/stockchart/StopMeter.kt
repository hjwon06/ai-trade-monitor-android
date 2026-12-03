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
 * 현재가가 두 끝 밖이면 눈금자를 그만큼 넓혀 점이 잘리지 않게 한다. 양 끝 가격은 막대 아래 12sp 글자.
 */
class StopMeter @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.line) }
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
        contentDescription = context.getString(
            R.string.meter_desc,
            PriceFormat.won(stop), PriceFormat.won(avg), PriceFormat.won(current), PriceFormat.won(takeProfit),
        )
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val pad = 8f * density
        val lo = minOf(stop, now, avg, take).toDouble()
        val hi = maxOf(stop, now, avg, take).toDouble()
        val span = if (hi > lo) hi - lo else 1.0
        fun x(price: Long): Float = pad + ((price - lo) / span).toFloat() * (w - 2 * pad)

        val cy = 14f * density
        val barH = 8f * density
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

        // 양 끝 가격은 가장자리 밖으로 나가지 않게 정렬
        val base = cy + 10f * density + 4f * density - label.ascent()
        val left = context.getString(R.string.meter_stop, PriceFormat.won(stop))
        val right = context.getString(R.string.meter_tp, PriceFormat.won(take))
        canvas.drawText(left, 0f, base, label)
        canvas.drawText(right, w - label.measureText(right), base, label)
    }
}
