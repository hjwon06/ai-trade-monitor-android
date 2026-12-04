package io.github.hjwon06.stockchart.chart

import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.OverScroller
import io.github.hjwon06.stockchart.core.ChartGeometry
import io.github.hjwon06.stockchart.core.Viewport

/** [ChartGestures] 가 보이는 구간을 읽고 옮기는 창구. [ChartView] 가 구현한다. */
internal interface GestureHost {
    fun viewFirst(): Float
    fun viewCount(): Float
    fun barWidth(): Float
    fun plotRight(): Float
    fun barCount(): Int
    fun moveViewport(first: Float, count: Float)
    fun redraw()
    fun redrawNextFrame()
    fun tapped(x: Float)
}

/**
 * 손가락: 끌기 · 튕기기 · 두 손가락 확대 · 길게 눌러 십자선 · 짧게 누르기.
 * 확대 식은 [ChartGeometry.zoom] 하나만 쓴다 — 여기에 같은 식을 두지 않는다.
 */
internal class ChartGestures(context: Context, private val view: View, private val host: GestureHost) {

    /** 십자선이 가리키는 봉 번호. 손을 떼면 -1. */
    var crosshairIndex = -1
        private set
    var crosshairX = 0f
        private set

    private val scroller = OverScroller(context)

    private val scaling = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val plotRight = host.plotRight()
            val size = host.barCount()
            if (plotRight <= 0f || size == 0) return true
            val vp = ChartGeometry.zoom(
                Viewport(host.viewFirst(), host.viewCount()),
                detector.scaleFactor, detector.focusX / plotRight, size,
            )
            host.moveViewport(vp.first, vp.count)
            return true
        }
    })

    private val detector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean {
            scroller.forceFinished(true)
            return true
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            if (crosshairIndex >= 0 || scaling.isInProgress) return true
            val barW = host.barWidth()
            if (barW <= 0f) return true
            host.moveViewport(host.viewFirst() + distanceX / barW, host.viewCount())
            return true
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
            if (crosshairIndex >= 0 || scaling.isInProgress) return true
            val barW = host.barWidth()
            val size = host.barCount()
            if (barW <= 0f || size == 0) return true
            val max = ((size - host.viewCount()) * FLING_SCALE).toInt().coerceAtLeast(0)
            scroller.fling(
                (host.viewFirst() * FLING_SCALE).toInt(), 0,
                (-velocityX / barW * FLING_SCALE).toInt(), 0,
                0, max, 0, 0,
            )
            host.redrawNextFrame()
            return true
        }

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            host.tapped(e.x)
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            if (host.barCount() == 0) return
            view.parent?.requestDisallowInterceptTouchEvent(true)
            moveCrosshair(e.x)
        }
    })

    fun onTouchEvent(event: MotionEvent): Boolean {
        scaling.onTouchEvent(event)
        detector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (crosshairIndex >= 0 && !scaling.isInProgress) moveCrosshair(event.x)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                crosshairIndex = -1
                host.redraw()
            }
        }
        return true
    }

    /** 튕기기가 남아 있으면 한 걸음 옮긴다. [View.computeScroll] 에서 부른다. */
    fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            host.moveViewport(scroller.currX / FLING_SCALE, host.viewCount())
            host.redrawNextFrame()
        }
    }

    /** 새 자료가 들어오면 튕기기 · 십자선을 끝낸다. */
    fun reset() {
        scroller.forceFinished(true)
        crosshairIndex = -1
    }

    private fun moveCrosshair(x: Float) {
        val size = host.barCount()
        val barW = host.barWidth()
        if (size == 0 || barW <= 0f) return
        crosshairIndex = Math.round(x / barW + host.viewFirst() - 0.5f).coerceIn(0, size - 1)
        crosshairX = x
        host.redraw()
    }

    private companion object {
        const val FLING_SCALE = 1000f
    }
}
