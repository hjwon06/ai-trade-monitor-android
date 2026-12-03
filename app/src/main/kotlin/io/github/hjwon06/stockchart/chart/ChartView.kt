package io.github.hjwon06.stockchart.chart

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.OverScroller
import io.github.hjwon06.stockchart.core.Candle
import io.github.hjwon06.stockchart.core.ChartGeometry
import io.github.hjwon06.stockchart.core.Viewport

/**
 * 차트 컨트롤. 캔들 · 거래량 · 5/20일선 · 눈금 · 마지막 종가 꼬리표를 그리고
 * 끌기 · 튕기기 · 두 손가락 확대 · 길게 눌러 십자선을 처리한다.
 * 좌표 계산(보이는 구간 · 확대 · 가격 범위 · 눈금)은 [ChartGeometry] 가 맡는다.
 * onDraw 안에서는 객체를 만들지 않는다 — Paint · Path · RectF · 글자 버퍼는 미리 둔다.
 */
class ChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    var candles: List<Candle> = emptyList()
        private set
    var ma5: DoubleArray = DoubleArray(0)
        private set
    var ma20: DoubleArray = DoubleArray(0)
        private set

    /** 십자선이 가리키는 봉 인덱스. 손을 떼면 null. */
    var onCrosshairChanged: ((Int?) -> Unit)? = null

    // 보이는 구간. 객체 대신 숫자 둘로 들고 있다가 계산할 때만 Viewport 를 만든다.
    private var first = 0f
    private var count = INITIAL_COUNT

    private var crosshairIndex = -1
    private var crosshairX = 0f

    // 칸 (onSizeChanged 에서 계산)
    private var plotRight = 0f
    private var priceBottom = 0f
    private var volumeBottom = 0f
    private var infoW = 0f
    private var infoLineH = 0f

    private val density = resources.displayMetrics.density
    private val scaledDensity = resources.displayMetrics.scaledDensity

    private val candlePaint = Paint().apply {
        strokeWidth = density
        isAntiAlias = false
    }
    private val maPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val ma20Dash = DashPathEffect(floatArrayOf(6f * density, 4f * density), 0f)
    private val gridPaint = Paint().apply {
        color = GRID
        strokeWidth = density
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = TICK_TEXT
        textSize = 11f * scaledDensity
    }
    private val crossPaint = Paint().apply {
        color = CROSS
        strokeWidth = density
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(5f * density, 4f * density), 0f)
    }
    private val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tagTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 11f * scaledDensity
    }
    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BOX_BG }
    private val boxLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = GRID
        style = Paint.Style.STROKE
        strokeWidth = density
    }
    private val infoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = INFO_TEXT
        textSize = 11f * scaledDensity
    }

    private val path = Path()
    private val rect = RectF()
    private val sb = StringBuilder(48)

    private val scroller = OverScroller(context)

    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean {
            scroller.forceFinished(true)
            return true
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            if (crosshairIndex >= 0 || scaling.isInProgress) return true
            val barW = barWidth()
            if (barW <= 0f) return true
            applyViewport(ChartGeometry.pan(Viewport(first, count), distanceX / barW, candles.size))
            return true
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
            if (crosshairIndex >= 0 || scaling.isInProgress) return true
            val barW = barWidth()
            val size = candles.size
            if (barW <= 0f || size == 0) return true
            val max = ((size - count) * FLING_SCALE).toInt().coerceAtLeast(0)
            scroller.fling(
                (first * FLING_SCALE).toInt(), 0,
                (-velocityX / barW * FLING_SCALE).toInt(), 0,
                0, max, 0, 0,
            )
            postInvalidateOnAnimation()
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            if (candles.isEmpty()) return
            parent?.requestDisallowInterceptTouchEvent(true)
            moveCrosshair(e.x)
        }
    })

    private val scaling = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            if (plotRight <= 0f || candles.isEmpty()) return true
            val ratio = (detector.focusX / plotRight).coerceIn(0f, 1f)
            applyViewport(
                ChartGeometry.zoom(Viewport(first, count), detector.scaleFactor, ratio, candles.size),
            )
            return true
        }
    })

    fun setData(candles: List<Candle>, ma5: DoubleArray, ma20: DoubleArray) {
        this.candles = candles
        this.ma5 = ma5
        this.ma20 = ma20
        scroller.forceFinished(true)
        clearCrosshair()
        // 처음엔 마지막 60봉
        val size = candles.size
        applyViewport(Viewport((size - INITIAL_COUNT.toInt()).coerceAtLeast(0).toFloat(), INITIAL_COUNT), false)
        invalidate()
    }

    fun setViewport(firstIndex: Float, visibleCount: Float) {
        applyViewport(Viewport(firstIndex, visibleCount))
    }

    private fun applyViewport(vp: Viewport, redraw: Boolean = true) {
        val c = ChartGeometry.clamp(vp, candles.size)
        first = c.first
        count = c.count
        if (redraw) invalidate()
    }

    private fun barWidth(): Float = if (count > 0f) plotRight / count else 0f

    private fun clearCrosshair() {
        if (crosshairIndex >= 0) {
            crosshairIndex = -1
            onCrosshairChanged?.invoke(null)
        }
    }

    private fun moveCrosshair(x: Float) {
        val size = candles.size
        val barW = barWidth()
        if (size == 0 || barW <= 0f) return
        val idx = Math.round(x / barW + first - 0.5f).coerceIn(0, size - 1)
        crosshairX = x
        if (idx != crosshairIndex) {
            crosshairIndex = idx
            onCrosshairChanged?.invoke(idx)
        }
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val axisW = tickPaint.measureText("000,000,0") + 6f * density
        val dateH = tickPaint.textSize * 1.9f
        val chartH = h - dateH
        plotRight = w - axisW
        priceBottom = chartH * PRICE_RATIO
        volumeBottom = chartH
        infoLineH = infoPaint.textSize * 1.35f
        infoW = infoPaint.measureText("거래량 000,000,000,000") + 16f * density
        // 칸 폭이 바뀌었으니 구간도 다시 맞춘다
        applyViewport(Viewport(first, count), false)
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            applyViewport(Viewport(scroller.currX / FLING_SCALE, count))
            postInvalidateOnAnimation()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaling.onTouchEvent(event)
        gestures.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (crosshairIndex >= 0 && !scaling.isInProgress) moveCrosshair(event.x)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                clearCrosshair()
                invalidate()
            }
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        val size = candles.size
        if (size == 0 || plotRight <= 0f) return
        val barW = plotRight / count
        val from = Math.max(0, Math.floor(first.toDouble()).toInt() - 1)
        val to = Math.min(size - 1, Math.ceil((first + count).toDouble()).toInt())
        if (from > to) return

        val range = ChartGeometry.priceRange(candles, from, to)
        val lo = range.min.toFloat()
        val hi = range.max.toFloat()
        val span = if (hi > lo) hi - lo else 1f
        val yScale = priceBottom / span

        // 격자 · 가격 눈금
        val ticks = ChartGeometry.niceTicks(lo.toDouble(), hi.toDouble(), 4)
        for (i in 0 until ticks.size) {
            val t = ticks[i].toDouble()
            if (t < lo || t > hi) continue
            val y = (hi - t.toFloat()) * yScale
            canvas.drawLine(0f, y, plotRight, y, gridPaint)
            sb.setLength(0)
            appendWon(sb, Math.round(t))
            canvas.drawText(sb, 0, sb.length, plotRight + 4f * density, y + tickPaint.textSize * 0.35f, tickPaint)
        }
        canvas.drawLine(0f, priceBottom, plotRight, priceBottom, gridPaint)

        // 거래량 최대
        var maxVol = 1L
        for (i in from..to) if (candles[i].volume > maxVol) maxVol = candles[i].volume
        val volH = (volumeBottom - priceBottom) * 0.92f
        val volScale = volH / maxVol

        // 캔들 · 거래량
        val half = Math.max(barW * 0.35f, 0.5f)
        for (i in from..to) {
            val c = candles[i]
            val up = c.close >= c.open
            val cx = (i - first + 0.5f) * barW
            candlePaint.color = if (up) UP else DOWN
            val yHigh = (hi - c.high) * yScale
            val yLow = (hi - c.low) * yScale
            canvas.drawLine(cx, yHigh, cx, yLow, candlePaint)
            val yO = (hi - c.open) * yScale
            val yC = (hi - c.close) * yScale
            var top = Math.min(yO, yC)
            var bottom = Math.max(yO, yC)
            if (bottom - top < 1f) {
                top = (top + bottom) / 2f - 0.5f
                bottom = top + 1f
            }
            canvas.drawRect(cx - half, top, cx + half, bottom, candlePaint)

            candlePaint.color = if (up) UP_VOL else DOWN_VOL
            val vTop = volumeBottom - c.volume * volScale
            canvas.drawRect(cx - half, Math.min(vTop, volumeBottom - 1f), cx + half, volumeBottom, candlePaint)
        }

        // 이동평균선
        drawMa(canvas, ma5, from, to, barW, hi, yScale, MA5, false)
        drawMa(canvas, ma20, from, to, barW, hi, yScale, MA20, true)

        // 날짜 3개: 처음 · 가운데 · 끝
        val dateY = volumeBottom + tickPaint.textSize * 1.3f
        val shownFirst = Math.max(0, Math.ceil(first.toDouble()).toInt()).coerceAtMost(size - 1)
        val shownLast = Math.min(size - 1, Math.floor((first + count).toDouble()).toInt() - 1).coerceAtLeast(shownFirst)
        val mid = (shownFirst + shownLast) / 2
        drawDate(canvas, shownFirst, 0f, dateY, Paint.Align.LEFT)
        drawDate(canvas, mid, (mid - first + 0.5f) * barW, dateY, Paint.Align.CENTER)
        drawDate(canvas, shownLast, plotRight, dateY, Paint.Align.RIGHT)
        tickPaint.textAlign = Paint.Align.LEFT

        // 마지막 종가 꼬리표
        val last = candles[size - 1]
        if (last.close >= lo && last.close <= hi) {
            val y = (hi - last.close) * yScale
            val h = tagTextPaint.textSize * 1.5f
            tagPaint.color = if (last.close >= last.open) UP else DOWN
            rect.set(plotRight, y - h / 2f, plotRight + (width - plotRight), y + h / 2f)
            canvas.drawRect(rect, tagPaint)
            sb.setLength(0)
            appendWon(sb, last.close)
            canvas.drawText(sb, 0, sb.length, plotRight + 4f * density, y + tagTextPaint.textSize * 0.35f, tagTextPaint)
        }

        if (crosshairIndex in 0 until size) drawCrosshair(canvas, barW, hi, yScale)
    }

    private fun drawMa(
        canvas: Canvas, ma: DoubleArray, from: Int, to: Int, barW: Float,
        hi: Float, yScale: Float, color: Int, dashed: Boolean,
    ) {
        maPaint.color = color
        maPaint.pathEffect = if (dashed) ma20Dash else null
        path.reset()
        var pen = false
        val end = Math.min(to, ma.size - 1)
        for (i in from..end) {
            val v = ma[i]
            if (v.isNaN()) {
                pen = false
                continue
            }
            val x = (i - first + 0.5f) * barW
            val y = (hi - v.toFloat()) * yScale
            if (pen) path.lineTo(x, y) else path.moveTo(x, y)
            pen = true
        }
        canvas.drawPath(path, maPaint)
    }

    private fun drawDate(canvas: Canvas, index: Int, x: Float, y: Float, align: Paint.Align) {
        sb.setLength(0)
        appendDate(sb, candles[index].date)
        tickPaint.textAlign = align
        canvas.drawText(sb, 0, sb.length, x, y, tickPaint)
    }

    private fun drawCrosshair(canvas: Canvas, barW: Float, hi: Float, yScale: Float) {
        val c = candles[crosshairIndex]
        val cx = (crosshairIndex - first + 0.5f) * barW
        val cy = (hi - c.close) * yScale
        canvas.drawLine(cx, 0f, cx, volumeBottom, crossPaint)
        canvas.drawLine(0f, cy, plotRight, cy, crossPaint)

        val pad = 6f * density
        val lines = 7
        val boxH = lines * infoLineH + pad * 2f
        val left = if (cx > plotRight / 2f) pad else plotRight - infoW - pad
        rect.set(left, pad, left + infoW, pad + boxH)
        canvas.drawRoundRect(rect, 4f * density, 4f * density, boxPaint)
        canvas.drawRoundRect(rect, 4f * density, 4f * density, boxLinePaint)

        val x = left + pad * 1.3f
        var y = pad + pad * 0.5f + infoPaint.textSize
        sb.setLength(0)
        appendDate(sb, c.date)
        canvas.drawText(sb, 0, sb.length, x, y, infoPaint)

        y += infoLineH
        drawInfoLine(canvas, "시 ", c.open, x, y)
        y += infoLineH
        drawInfoLine(canvas, "고 ", c.high, x, y)
        y += infoLineH
        drawInfoLine(canvas, "저 ", c.low, x, y)
        y += infoLineH
        drawInfoLine(canvas, "종 ", c.close, x, y)

        // 전일 대비 등락률 (첫 봉은 전일이 없어 0.00%)
        y += infoLineH
        val prev = if (crosshairIndex > 0) candles[crosshairIndex - 1].close else c.close
        val diff = c.close - prev
        infoPaint.color = if (diff > 0) UP else if (diff < 0) DOWN else INFO_TEXT
        sb.setLength(0)
        sb.append("전일비 ")
        appendPct(sb, diff, prev)
        canvas.drawText(sb, 0, sb.length, x, y, infoPaint)
        infoPaint.color = INFO_TEXT

        y += infoLineH
        drawInfoLine(canvas, "거래량 ", c.volume, x, y)
    }

    private fun drawInfoLine(canvas: Canvas, label: String, value: Long, x: Float, y: Float) {
        sb.setLength(0)
        sb.append(label)
        appendWon(sb, value)
        canvas.drawText(sb, 0, sb.length, x, y, infoPaint)
    }

    /** 12345 -> "12,345". String.format 없이 글자 버퍼에 바로 쓴다. */
    private fun appendWon(out: StringBuilder, v: Long) {
        if (v < 0) {
            out.append('-')
            appendWon(out, -v)
            return
        }
        if (v < 1000) {
            out.append(v)
            return
        }
        appendWon(out, v / 1000)
        out.append(',')
        val r = (v % 1000).toInt()
        if (r < 100) out.append('0')
        if (r < 10) out.append('0')
        out.append(r)
    }

    /** "20241203" -> "2024.12.03", 1분봉 "202412030905" -> "2024.12.03 09:05". */
    private fun appendDate(out: StringBuilder, date: String) {
        if (date.length < 8) {
            out.append(date)
            return
        }
        out.append(date, 0, 4).append('.').append(date, 4, 6).append('.').append(date, 6, 8)
        if (date.length >= 12) out.append(' ').append(date, 8, 10).append(':').append(date, 10, 12)
    }

    /** 부호 붙은 소수 둘째 자리 퍼센트. 1.19% -> "+1.19%". */
    private fun appendPct(out: StringBuilder, change: Long, base: Long) {
        if (base <= 0 || change == 0L) {
            out.append("0.00%")
            return
        }
        val hundredths = Math.round(Math.abs(change) * 10000.0 / base)
        out.append(if (change > 0) '+' else '-')
        out.append(hundredths / 100).append('.')
        val f = (hundredths % 100).toInt()
        if (f < 10) out.append('0')
        out.append(f).append('%')
    }

    private companion object {
        const val INITIAL_COUNT = 60f
        const val PRICE_RATIO = 0.76f
        const val FLING_SCALE = 1000f

        val UP = Color.parseColor("#C0392B")
        val DOWN = Color.parseColor("#2563EB")
        val UP_VOL = (0x73 shl 24) or (0xC0392B)
        val DOWN_VOL = (0x73 shl 24) or (0x2563EB)
        val MA5 = Color.parseColor("#333A45")
        val MA20 = Color.parseColor("#9CA3AF")
        val GRID = Color.parseColor("#E5E7EB")
        val TICK_TEXT = Color.parseColor("#6B7280")
        val CROSS = Color.parseColor("#6B7280")
        val BOX_BG = Color.parseColor("#F2FFFFFF")
        val INFO_TEXT = Color.parseColor("#111827")
    }
}
