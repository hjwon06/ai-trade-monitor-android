package io.github.hjwon06.stockchart.chart

import android.os.Handler
import android.os.Looper

/**
 * [frameCount] 프레임을 [intervalMs] 간격으로 한 번 훑는 시계. 프레임 번호는 0 부터.
 * [start] 부르면 0번 프레임을 바로 내보내고, 마지막 프레임 뒤에 [onFinished] 를 부른다.
 * 메인 스레드 전용. 화면이 사라질 때 [stop] 을 불러야 콜백이 남지 않는다.
 */
class ReplayClock(
    private val frameCount: Int,
    private val onFrame: (Int) -> Unit,
    private val onFinished: () -> Unit = {},
    private val intervalMs: Long = INTERVAL_MS,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var position = 0
    private var running = false

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            onFrame(position)
            position++
            if (position < frameCount) {
                handler.postDelayed(this, intervalMs)
            } else {
                running = false
                onFinished()
            }
        }
    }

    val isRunning: Boolean get() = running

    /** 처음부터 다시 튼다. 돌고 있던 것은 멈춘다. */
    fun start() {
        stop()
        if (frameCount <= 0) {
            onFinished()
            return
        }
        position = 0
        running = true
        tick.run()
    }

    /** [onFinished] 는 부르지 않는다. */
    fun stop() {
        running = false
        handler.removeCallbacks(tick)
    }

    companion object {
        /** 재생할 마지막 일봉 수. */
        const val BARS = 30

        /** 프레임 하나를 보여 주는 시간. */
        const val INTERVAL_MS = 250L
    }
}
