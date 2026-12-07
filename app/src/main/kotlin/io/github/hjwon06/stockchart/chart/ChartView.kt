package io.github.hjwon06.stockchart.chart

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import io.github.hjwon06.stockchart.R
import io.github.hjwon06.stockchart.core.Candle
import io.github.hjwon06.stockchart.core.ChartGeometry
import io.github.hjwon06.stockchart.core.MutablePriceRange
import io.github.hjwon06.stockchart.core.ledger.Holding

/**
 * 차트 컨트롤. 보이는 구간 · 칸 크기를 들고 그리기 조각을 차례로 부르는 일만 한다.
 * 손가락은 [ChartGestures], 축과 눈금은 [ChartAxis], 봉은 [ChartBars], 이동평균(범례 포함)은 [ChartMovingAverages],
 * 십자선 정보 상자는 [ChartInfoBox], 보유선 · 가격 꼬리표는 [PriceTags], AI 표식은 [MarkerLayer] 가 맡는다.
 * 좌표 계산(보이는 구간 · 확대 · 가격 범위 · 눈금)은 [ChartGeometry] 하나만 쓴다.
 * onDraw 안에서는 객체를 만들지 않는다 — Paint · Path · 가격 범위 · 배열 · 글자 버퍼는 미리 두고 숫자만 오간다.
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

    /** 겹쳐 그릴 표식 층 · 짧게 누른 x 와 그때의 보이는 구간(first · count · 봉 폭)을 넘기는 콜백. */
    var markerLayer: MarkerLayer? = null
    var onTap: ((x: Float, first: Float, count: Float, barW: Float) -> Unit)? = null

    // 보이는 구간. 숫자 둘로만 들고 계산한다.
    private var first = 0f
    private var count = INITIAL_COUNT

    /** 지금 보이는 봉 수(핀치로 바뀐 값 포함). 밖에서는 읽기만 한다. */
    val viewCount: Float get() = count

    /** 지금 보이는 구간의 첫 봉 위치. 화면이 다시 만들어질 때 저장하려고 읽는다. */
    val viewFirst: Float get() = first

    private val frame = ChartFrame()
    private val priceBox = MutablePriceRange()

    private val density = resources.displayMetrics.density
    @Suppress("DEPRECATION")
    private val scaledDensity = resources.displayMetrics.scaledDensity

    private val axis = ChartAxis(density, scaledDensity)
    private val bars = ChartBars(density)
    private val averages = ChartMovingAverages(
        density, scaledDensity,
        context.getString(R.string.legend_ma5), context.getString(R.string.legend_ma20),
    )
    private val infoBox = ChartInfoBox(
        density, scaledDensity,
        context.getString(R.string.info_open), context.getString(R.string.info_high),
        context.getString(R.string.info_low), context.getString(R.string.info_close),
        context.getString(R.string.info_change), context.getString(R.string.info_volume),
    )
    private val tags = PriceTags(
        density, scaledDensity,
        context.getString(R.string.tag_avg), context.getString(R.string.tag_stop), context.getString(R.string.tag_tp),
    )

    private val host = object : GestureHost {
        override fun viewFirst(): Float = first
        override fun viewCount(): Float = count
        override fun barWidth(): Float = this@ChartView.barWidth()
        override fun plotRight(): Float = frame.plotRight
        override fun barCount(): Int = candles.size
        override fun moveViewport(first: Float, count: Float) = applyViewport(first, count)
        override fun redraw() = invalidate()
        override fun redrawNextFrame() = postInvalidateOnAnimation()
        override fun tapped(x: Float) {
            onTap?.invoke(x, first, count, barWidth())
        }
    }
    private val gestures = ChartGestures(context, this, host)

    fun setData(candles: List<Candle>, ma5: DoubleArray, ma20: DoubleArray) {
        this.candles = candles
        this.ma5 = ma5
        this.ma20 = ma20
        gestures.reset()
        // 처음엔 마지막 60봉
        val size = candles.size
        applyViewport((size - INITIAL_COUNT.toInt()).coerceAtLeast(0).toFloat(), INITIAL_COUNT, false)
        invalidate()
    }

    fun setViewport(firstIndex: Float, visibleCount: Float) {
        applyViewport(firstIndex, visibleCount, true)
    }

    /** 보유 종목이면 평단 · 손절 · 절반 익절 가로 점선과 꼬리표를 그린다. null 이면 없앤다. */
    fun setHolding(holding: Holding?) {
        tags.setHolding(holding)
        invalidate()
    }

    private fun applyViewport(newFirst: Float, newCount: Float, redraw: Boolean = true) {
        val size = candles.size
        count = ChartGeometry.clampCount(newCount, size)
        first = ChartGeometry.clampFirst(newFirst, count, size)
        if (redraw) invalidate()
    }

    private fun barWidth(): Float = if (count > 0f) frame.plotRight / count else 0f

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val axisW = Math.max(axis.priceColumnWidth(), tags.columnWidth())
        val chartH = h - axis.dateBandHeight()
        frame.width = w.toFloat()
        frame.plotRight = w - axisW
        frame.priceBottom = chartH * PRICE_RATIO
        frame.volumeBottom = chartH
        // 칸 폭이 바뀌었으니 구간도 다시 맞춘다
        applyViewport(first, count, false)
    }

    override fun computeScroll() {
        gestures.computeScroll()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean = gestures.onTouchEvent(event)

    override fun onDraw(canvas: Canvas) {
        val size = candles.size
        val f = frame
        if (size == 0 || f.plotRight <= 0f) return
        val from = Math.max(0, Math.floor(first.toDouble()).toInt() - 1)
        val to = Math.min(size - 1, Math.ceil((first + count).toDouble()).toInt())
        if (from > to) return

        ChartGeometry.priceRangeInto(candles, from, to, priceBox)
        tags.extend(priceBox)
        f.first = first
        f.count = count
        f.barW = f.plotRight / count
        f.from = from
        f.to = to
        f.lo = priceBox.min.toFloat()
        f.hi = priceBox.max.toFloat()
        f.yScale = f.priceBottom / (if (f.hi > f.lo) f.hi - f.lo else 1f)

        axis.drawGrid(canvas, f)
        bars.draw(canvas, candles, f)
        averages.draw(canvas, ma5, ma20, f)
        axis.drawDates(canvas, candles, f)
        tags.draw(canvas, candles, f)
        markerLayer?.draw(canvas, candles, from, to, first, f.barW, f.hi, f.yScale)
        averages.drawLegend(canvas)
        val cross = gestures.crosshairIndex
        if (cross in 0 until size) infoBox.draw(canvas, candles, cross, f)
    }

    private companion object {
        const val INITIAL_COUNT = 60f
        const val PRICE_RATIO = 0.76f
    }
}
