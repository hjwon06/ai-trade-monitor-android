package io.github.hjwon06.stockchart.chart

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path

/**
 * 이동평균선(5일 실선 · 20일 점선)과 그 범례. 범례는 차트 왼쪽 위 안쪽에,
 * 선 색 · 모양을 그대로 따라 그린다.
 */
internal class ChartMovingAverages(
    private val density: Float,
    scaledDensity: Float,
    private val label5: String,
    private val label20: String,
) {
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val dash = DashPathEffect(floatArrayOf(6f * density, 4f * density), 0f)
    private val legendDash = DashPathEffect(floatArrayOf(4f * density, 3f * density), 0f)
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ChartColors.TICK_TEXT
        textSize = 12f * scaledDensity
    }
    private val path = Path()

    fun draw(canvas: Canvas, ma5: DoubleArray, ma20: DoubleArray, f: ChartFrame) {
        drawLine(canvas, ma5, f, ChartColors.MA5, false)
        drawLine(canvas, ma20, f, ChartColors.MA20, true)
    }

    private fun drawLine(canvas: Canvas, ma: DoubleArray, f: ChartFrame, color: Int, dashed: Boolean) {
        linePaint.color = color
        linePaint.pathEffect = if (dashed) dash else null
        path.reset()
        var pen = false
        val end = Math.min(f.to, ma.size - 1)
        for (i in f.from..end) {
            val v = ma[i]
            if (v.isNaN()) {
                pen = false
                continue
            }
            val x = f.x(i)
            val y = f.y(v.toFloat())
            if (pen) path.lineTo(x, y) else path.moveTo(x, y)
            pen = true
        }
        canvas.drawPath(path, linePaint)
    }

    /** 왼쪽 위 안쪽. 십자선 정보 상자가 뜨면 상자가 위에 얹힌다. */
    fun drawLegend(canvas: Canvas) {
        val pad = 6f * density
        val sample = 16f * density
        val gap = 4f * density
        val y = pad + labelPaint.textSize
        val lineY = y - labelPaint.textSize * 0.35f
        var x = pad
        x = legendEntry(canvas, x, y, lineY, sample, gap, label5, ChartColors.MA5, false)
        legendEntry(canvas, x + 10f * density, y, lineY, sample, gap, label20, ChartColors.MA20, true)
    }

    private fun legendEntry(
        canvas: Canvas, x: Float, y: Float, lineY: Float, sample: Float, gap: Float,
        label: String, color: Int, dashed: Boolean,
    ): Float {
        linePaint.color = color
        linePaint.pathEffect = if (dashed) legendDash else null
        canvas.drawLine(x, lineY, x + sample, lineY, linePaint)
        canvas.drawText(label, x + sample + gap, y, labelPaint)
        return x + sample + gap + labelPaint.measureText(label)
    }
}
