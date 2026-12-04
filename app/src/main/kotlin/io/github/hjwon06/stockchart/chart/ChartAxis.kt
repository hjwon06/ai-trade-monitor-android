package io.github.hjwon06.stockchart.chart

import android.graphics.Canvas
import android.graphics.Paint
import io.github.hjwon06.stockchart.core.Candle
import io.github.hjwon06.stockchart.core.ChartGeometry
import io.github.hjwon06.stockchart.core.TextAppend.appendDate
import io.github.hjwon06.stockchart.core.TextAppend.appendWon

/** 축과 눈금: 가로 격자 · 오른쪽 가격 눈금 · 아래 날짜 셋. 눈금 간격은 [ChartGeometry.niceTicksInto] 가 정한다. */
internal class ChartAxis(private val density: Float, scaledDensity: Float) {

    private val gridPaint = Paint().apply {
        color = ChartColors.GRID
        strokeWidth = density
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ChartColors.TICK_TEXT
        textSize = 12f * scaledDensity
    }
    private val sb = StringBuilder(24)
    private val tickBuf = DoubleArray(TICK_CAPACITY)

    /** 오른쪽 가격 눈금 칸의 폭. */
    fun priceColumnWidth(): Float = tickPaint.measureText("000,000,0") + 6f * density

    /** 아래 날짜 줄의 높이. */
    fun dateBandHeight(): Float = tickPaint.textSize * 1.9f

    fun drawGrid(canvas: Canvas, f: ChartFrame) {
        val tickCount = ChartGeometry.niceTicksInto(f.lo.toDouble(), f.hi.toDouble(), TARGET_TICKS, tickBuf)
        for (i in 0 until tickCount) {
            val t = tickBuf[i]
            if (t < f.lo || t > f.hi) continue
            val y = f.y(t.toFloat())
            canvas.drawLine(0f, y, f.plotRight, y, gridPaint)
            sb.setLength(0)
            appendWon(sb, Math.round(t))
            tickPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(sb, 0, sb.length, f.plotRight + 4f * density, y + tickPaint.textSize * 0.35f, tickPaint)
        }
        canvas.drawLine(0f, f.priceBottom, f.plotRight, f.priceBottom, gridPaint)
    }

    /** 날짜 3개: 처음 · 가운데 · 끝. */
    fun drawDates(canvas: Canvas, candles: List<Candle>, f: ChartFrame) {
        val size = candles.size
        val dateY = f.volumeBottom + tickPaint.textSize * 1.3f
        val shownFirst = Math.max(0, Math.ceil(f.first.toDouble()).toInt()).coerceAtMost(size - 1)
        val shownLast = Math.min(size - 1, Math.floor((f.first + f.count).toDouble()).toInt() - 1).coerceAtLeast(shownFirst)
        val mid = (shownFirst + shownLast) / 2
        drawDate(canvas, candles[shownFirst].date, 0f, dateY, Paint.Align.LEFT)
        drawDate(canvas, candles[mid].date, f.x(mid), dateY, Paint.Align.CENTER)
        drawDate(canvas, candles[shownLast].date, f.plotRight, dateY, Paint.Align.RIGHT)
        tickPaint.textAlign = Paint.Align.LEFT
    }

    private fun drawDate(canvas: Canvas, date: String, x: Float, y: Float, align: Paint.Align) {
        sb.setLength(0)
        appendDate(sb, date)
        tickPaint.textAlign = align
        canvas.drawText(sb, 0, sb.length, x, y, tickPaint)
    }

    private companion object {
        const val TARGET_TICKS = 5
        const val TICK_CAPACITY = 16 // 목표 5개 · 많아야 6개
    }
}
