package io.github.hjwon06.stockchart.chart

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import io.github.hjwon06.stockchart.core.Candle
import io.github.hjwon06.stockchart.core.MutablePriceRange
import io.github.hjwon06.stockchart.core.TextAppend.appendWon
import io.github.hjwon06.stockchart.core.ledger.Holding

/**
 * 오른쪽 가격 칸의 꼬리표와 보유선. 꼬리표는 마지막 종가(전일 종가 대비 색) 하나와,
 * 보유 중인 종목이면 평단 · 손절 · 절반 익절(익절했으면 없음) 셋이다. 보유선은 가로 점선.
 * 꼬리표끼리 겹치면 위아래로 비켜 앉고, 선은 제 가격 자리에 그대로 둔다.
 * 그리는 중에는 객체를 만들지 않는다 — 칸 · 정렬 배열은 미리 두고 숫자만 오간다.
 */
internal class PriceTags(
    private val density: Float,
    scaledDensity: Float,
    labelAvg: String,
    labelStop: String,
    labelTp: String,
) {
    // 보유선 가격: 0 이하면 없음. 0 평단 · 1 손절 · 2 익절
    private val held = LongArray(HOLD_SLOTS)
    private val labels = arrayOf(labelAvg, labelStop, labelTp, "")
    private val colors = intArrayOf(ChartColors.HOLD_AVG, ChartColors.HOLD_STOP, ChartColors.HOLD_TP, 0)

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 12f * scaledDensity
    }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        pathEffect = DashPathEffect(floatArrayOf(8f * density, 5f * density), 0f)
    }
    private val sb = StringBuilder(32)
    private val lineY = FloatArray(SLOTS)
    private val tagY = FloatArray(SLOTS)
    private val order = IntArray(SLOTS)

    /** 보유 종목이면 그 장부 값 그대로. 아니면(null) 보유선 없음. 익절했으면 익절선만 뺀다. */
    fun setHolding(h: Holding?) {
        held[0] = h?.avg ?: 0L
        held[1] = h?.stopPrice ?: 0L
        held[2] = if (h == null || h.takeProfitDone) 0L else h.takeProfitPrice
    }

    /** 오른쪽 칸이 '평단 000,000' 꼬리표를 담을 폭. */
    fun columnWidth(): Float {
        var w = 0f
        for (k in 0 until HOLD_SLOTS) w = Math.max(w, textPaint.measureText(labels[k]))
        return w + textPaint.measureText(" 000,000") + 10f * density
    }

    /** 보유선이 화면 밖으로 밀리지 않게 가격 범위를 넓힌다. 보유선이 없으면 그대로. */
    fun extend(range: MutablePriceRange) {
        val margin = (range.max - range.min) * 0.04
        for (k in 0 until HOLD_SLOTS) {
            val p = held[k]
            if (p <= 0L) continue
            if (p - margin < range.min) range.min = p - margin
            if (p + margin > range.max) range.max = p + margin
        }
    }

    fun draw(canvas: Canvas, candles: List<Candle>, f: ChartFrame) {
        val size = candles.size
        if (size == 0) return
        val last = candles[size - 1]
        val prevClose = if (size >= 2) candles[size - 2].close else last.close
        colors[LAST] = if (last.close > prevClose) ChartColors.UP else if (last.close < prevClose) ChartColors.DOWN else ChartColors.FLAT

        // 있는 꼬리표만 y 순서(위가 먼저)로 모은다
        var n = 0
        for (e in 0 until SLOTS) {
            val p = if (e == LAST) last.close else held[e]
            if (p <= 0L) continue
            if (p < f.lo || p > f.hi) continue
            val y = f.y(p)
            lineY[e] = y
            var j = n
            while (j > 0 && lineY[order[j - 1]] > y) {
                order[j] = order[j - 1]
                j--
            }
            order[j] = e
            n++
        }
        if (n == 0) return

        val h = textPaint.textSize * 1.5f
        dodge(n, h, f.priceBottom)

        for (k in 0 until n) {
            val e = order[k]
            if (e == LAST) continue
            linePaint.color = colors[e]
            canvas.drawLine(0f, lineY[e], f.plotRight, lineY[e], linePaint)
        }
        for (k in 0 until n) {
            val e = order[k]
            val ty = tagY[e]
            bgPaint.color = colors[e]
            canvas.drawRect(f.plotRight, ty - h / 2f, f.width, ty + h / 2f, bgPaint)
            sb.setLength(0)
            if (e != LAST) sb.append(labels[e]).append(' ')
            appendWon(sb, if (e == LAST) last.close else held[e])
            canvas.drawText(sb, 0, sb.length, f.plotRight + 4f * density, ty + textPaint.textSize * 0.35f, textPaint)
        }
    }

    /** [order] 의 앞 [n] 개를 위에서 아래로 훑어 높이 [h] 만큼 떨어뜨리고, 아래로 넘치면 다시 위로 민다. */
    private fun dodge(n: Int, h: Float, bottom: Float) {
        var prev = Float.NEGATIVE_INFINITY
        for (k in 0 until n) {
            val e = order[k]
            val y = Math.max(Math.max(lineY[e], h / 2f), prev + h)
            tagY[e] = y
            prev = y
        }
        var next = bottom - h / 2f
        for (k in n - 1 downTo 0) {
            val e = order[k]
            if (tagY[e] > next) tagY[e] = next
            next = tagY[e] - h
        }
    }

    private companion object {
        const val HOLD_SLOTS = 3
        const val LAST = 3
        const val SLOTS = 4
    }
}
