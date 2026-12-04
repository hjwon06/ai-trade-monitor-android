package io.github.hjwon06.stockchart.chart

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import io.github.hjwon06.stockchart.core.Candle
import io.github.hjwon06.stockchart.core.TextAppend.appendDate
import io.github.hjwon06.stockchart.core.TextAppend.appendPct
import io.github.hjwon06.stockchart.core.TextAppend.appendWon

/** 길게 누르면 나오는 십자선과 정보 상자(날짜 · 시고저종 · 전일비 · 거래량). */
internal class ChartInfoBox(
    private val density: Float,
    scaledDensity: Float,
    private val labelOpen: String,
    private val labelHigh: String,
    private val labelLow: String,
    private val labelClose: String,
    private val labelChange: String,
    private val labelVolume: String,
) {
    private val crossPaint = Paint().apply {
        color = ChartColors.CROSS
        strokeWidth = density
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(5f * density, 4f * density), 0f)
    }
    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ChartColors.BOX_BG }
    private val boxLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ChartColors.GRID
        style = Paint.Style.STROKE
        strokeWidth = density
    }
    private val infoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ChartColors.INFO_TEXT
        textSize = 12f * scaledDensity
    }
    private val lineH = infoPaint.textSize * 1.35f
    private val boxW = infoPaint.measureText("$labelVolume 000,000,000,000") + 16f * density
    private val rect = RectF()
    private val sb = StringBuilder(48)

    fun draw(canvas: Canvas, candles: List<Candle>, index: Int, f: ChartFrame) {
        val c = candles[index]
        val cx = f.x(index)
        val cy = f.y(c.close)
        canvas.drawLine(cx, 0f, cx, f.volumeBottom, crossPaint)
        canvas.drawLine(0f, cy, f.plotRight, cy, crossPaint)

        val pad = 6f * density
        val boxH = LINES * lineH + pad * 2f
        val left = if (cx > f.plotRight / 2f) pad else f.plotRight - boxW - pad
        rect.set(left, pad, left + boxW, pad + boxH)
        canvas.drawRoundRect(rect, 4f * density, 4f * density, boxPaint)
        canvas.drawRoundRect(rect, 4f * density, 4f * density, boxLinePaint)

        val x = left + pad * 1.3f
        var y = pad + pad * 0.5f + infoPaint.textSize
        sb.setLength(0)
        appendDate(sb, c.date)
        canvas.drawText(sb, 0, sb.length, x, y, infoPaint)

        y += lineH
        line(canvas, labelOpen, c.open, x, y)
        y += lineH
        line(canvas, labelHigh, c.high, x, y)
        y += lineH
        line(canvas, labelLow, c.low, x, y)
        y += lineH
        line(canvas, labelClose, c.close, x, y)

        // 전일 대비 등락률 (첫 봉은 전일이 없어 0.00%)
        y += lineH
        val prev = if (index > 0) candles[index - 1].close else c.close
        val diff = c.close - prev
        infoPaint.color = if (diff > 0) ChartColors.UP else if (diff < 0) ChartColors.DOWN else ChartColors.INFO_TEXT
        sb.setLength(0)
        sb.append(labelChange).append(' ')
        appendPct(sb, diff, prev)
        canvas.drawText(sb, 0, sb.length, x, y, infoPaint)
        infoPaint.color = ChartColors.INFO_TEXT

        y += lineH
        line(canvas, labelVolume, c.volume, x, y)
    }

    private fun line(canvas: Canvas, label: String, value: Long, x: Float, y: Float) {
        sb.setLength(0)
        sb.append(label).append(' ')
        appendWon(sb, value)
        canvas.drawText(sb, 0, sb.length, x, y, infoPaint)
    }

    private companion object {
        const val LINES = 7
    }
}
