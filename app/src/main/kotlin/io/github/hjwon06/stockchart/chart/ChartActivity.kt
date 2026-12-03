package io.github.hjwon06.stockchart.chart

import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Choreographer
import android.view.FrameMetrics
import android.view.View
import android.view.Window
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import io.github.hjwon06.stockchart.core.Candle
import io.github.hjwon06.stockchart.core.MovingAverage
import io.github.hjwon06.stockchart.core.Period
import io.github.hjwon06.stockchart.core.PriceFormat
import io.github.hjwon06.stockchart.core.ReplayFrame
import io.github.hjwon06.stockchart.core.ReplayTape
import io.github.hjwon06.stockchart.core.SyntheticCandles
import io.github.hjwon06.stockchart.R
import io.github.hjwon06.stockchart.StockRepository
import io.github.hjwon06.stockchart.StockSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class ChartActivity : AppCompatActivity() {

    private lateinit var chartView: ChartView
    private lateinit var chips: Map<Period, TextView>
    private lateinit var replayNotice: TextView
    private lateinit var perfInfo: TextView
    private var summary: StockSummary? = null
    private var period = Period.D

    private var clock: ReplayClock? = null
    private var perfRunning = false
    private var sweepCallback: Choreographer.FrameCallback? = null
    private var metricsListener: Window.OnFrameMetricsAvailableListener? = null
    private var metricsThread: HandlerThread? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chart)

        chartView = findViewById(R.id.chart_view)
        replayNotice = findViewById(R.id.replayNotice)
        perfInfo = findViewById(R.id.perfInfo)
        replayNotice.setText(R.string.replay_notice)
        replayNotice.visibility = View.GONE
        perfInfo.visibility = View.GONE
        findViewById<View>(R.id.replayButton).setOnClickListener { startReplay() }
        chips = mapOf(
            Period.D to findViewById(R.id.chip_day),
            Period.W to findViewById(R.id.chip_week),
            Period.M to findViewById(R.id.chip_month),
        )
        chips.forEach { (p, chip) -> chip.setOnClickListener { select(p) } }
        paintChips()

        // 밖(adb · 다른 앱)에서 온 값은 아는 종목코드일 때만 쓴다
        val code = intent.getStringExtra(EXTRA_CODE)?.takeIf { it in StockRepository.CODES } ?: StockRepository.DEFAULT_CODE
        lifecycleScope.launch {
            try {
                summary = StockSummary(StockRepository(this@ChartActivity).load(code))
            } catch (e: Exception) {
                finish()
                return@launch
            }
            bindHeader(summary!!)
            if (intent.getBooleanExtra(EXTRA_PERF, false)) {
                runPerf()
            } else {
                show()
                if (intent.getBooleanExtra(EXTRA_REPLAY, false)) startReplay()
            }
        }
    }

    override fun onDestroy() {
        stopReplay()
        stopPerf()
        super.onDestroy()
    }

    private fun select(p: Period) {
        stopReplay()
        period = p
        paintChips()
        if (summary != null) lifecycleScope.launch { show() }
    }

    private suspend fun show() {
        val requested = period
        val candles = summary?.series?.candles?.get(requested) ?: return
        val (ma5, ma20) = withContext(Dispatchers.Default) {
            val closes = LongArray(candles.size) { candles[it].close }
            MovingAverage.sma(closes, 5) to MovingAverage.sma(closes, 20)
        }
        // 계산 중에 다른 칩이 눌렸으면 늦게 끝난 쪽은 버린다
        if (requested == period) chartView.setData(candles, ma5, ma20)
    }

    /** 일봉 마지막 [ReplayClock.BARS] 개를 [ReplayTape] 로 한 프레임씩 다시 튼다. 화면은 맨 오른쪽 봉을 따라간다. */
    private fun startReplay() {
        val daily = summary?.series?.candles?.get(Period.D) ?: return
        if (daily.isEmpty() || perfRunning) return
        stopReplay()
        period = Period.D
        paintChips()
        val tape = ReplayTape(daily, (daily.size - ReplayClock.BARS).coerceAtLeast(0))
        replayNotice.visibility = View.VISIBLE
        // 마지막 프레임은 원래 봉과 같아서, 끝나면 안내만 숨기면 실제 일봉 화면이 된다
        clock = ReplayClock(tape.size, onFrame = { showFrame(daily, tape[it]) }, onFinished = { stopReplay() })
            .also { it.start() }
    }

    private fun stopReplay() {
        clock?.stop()
        clock = null
        replayNotice.visibility = View.GONE
    }

    /** [frame] 의 봉까지만 차트에 넣는다. 뒤의 봉은 아직 없다. */
    private fun showFrame(daily: List<Candle>, frame: ReplayFrame) {
        val n = frame.index + 1
        val shown = ArrayList<Candle>(n)
        for (i in 0 until frame.index) shown.add(daily[i])
        shown.add(frame.partial)
        val closes = LongArray(n) { shown[it].close }
        chartView.setData(shown, MovingAverage.sma(closes, 5), MovingAverage.sma(closes, 20))
    }

    /** 가짜 1분봉 [PERF_CANDLES] 개를 [PERF_SWEEP_MS] 동안 처음부터 끝까지 고르게 넘기며 프레임 시간을 잰다. */
    private suspend fun runPerf() {
        perfRunning = true
        val (candles, mas) = withContext(Dispatchers.Default) {
            val data = SyntheticCandles.generate(PERF_CANDLES, PERF_SEED)
            val closes = LongArray(data.size) { data[it].close }
            data to (MovingAverage.sma(closes, 5) to MovingAverage.sma(closes, 20))
        }
        chartView.setData(candles, mas.first, mas.second)

        val samples = FrameSamples(PERF_MAX_SAMPLES)
        val startNs = System.nanoTime()
        val thread = HandlerThread("perf-metrics").also { it.start() }
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
            // 시작 전에 그려진 프레임(데이터 올리는 프레임)은 뺀다. 둘 다 CLOCK_MONOTONIC.
            if (metrics.getMetric(FrameMetrics.VSYNC_TIMESTAMP) >= startNs) {
                samples.add(metrics.getMetric(FrameMetrics.TOTAL_DURATION))
            }
        }
        metricsThread = thread
        metricsListener = listener
        window.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper))

        // 애니메이터 배속 설정과 무관하게 벽시계로 진행도를 계산한다
        val maxFirst = (candles.size - PERF_VIEW_COUNT).coerceAtLeast(0f)
        val callback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                val fraction = ((System.nanoTime() - startNs) / (PERF_SWEEP_MS * 1_000_000.0)).coerceAtMost(1.0)
                chartView.setViewport(fraction.toFloat() * maxFirst, PERF_VIEW_COUNT)
                if (fraction < 1.0) {
                    Choreographer.getInstance().postFrameCallback(this)
                } else {
                    sweepCallback = null
                    finishPerf(candles.size, samples)
                }
            }
        }
        sweepCallback = callback
        Choreographer.getInstance().postFrameCallback(callback)
    }

    private fun finishPerf(candleCount: Int, samples: FrameSamples) {
        stopPerf()
        val sorted = samples.sorted()
        val head = "시험 데이터 ${PriceFormat.won(candleCount.toLong())}봉"
        if (sorted.isEmpty()) {
            Log.i(PERF_TAG, "candles=$candleCount frames=0")
            perfInfo.text = "$head · 측정값 없음"
        } else {
            val p50 = percentileMs(sorted, 0.50)
            val p95 = percentileMs(sorted, 0.95)
            val max = sorted[sorted.size - 1] / 1_000_000.0
            Log.i(
                PERF_TAG,
                String.format(
                    Locale.US, "candles=%d frames=%d p50=%.1fms p95=%.1fms max=%.1fms",
                    candleCount, sorted.size, p50, p95, max,
                ),
            )
            perfInfo.text = String.format(Locale.US, "%s · p50 %.1f ms · p95 %.1f ms", head, p50, p95)
        }
        perfInfo.visibility = View.VISIBLE
    }

    /** 올림 순위 방식: n 개 중 p 분위 = 정렬 후 ceil(p * n) 번째. */
    private fun percentileMs(sorted: LongArray, p: Double): Double {
        val rank = Math.ceil(p * sorted.size).toInt().coerceIn(1, sorted.size)
        return sorted[rank - 1] / 1_000_000.0
    }

    private fun stopPerf() {
        sweepCallback?.let { Choreographer.getInstance().removeFrameCallback(it) }
        sweepCallback = null
        metricsListener?.let { window.removeOnFrameMetricsAvailableListener(it) }
        metricsListener = null
        metricsThread?.quitSafely()
        metricsThread = null
        perfRunning = false
    }

    private fun bindHeader(s: StockSummary) {
        findViewById<TextView>(R.id.header_name).text = s.series.name
        findViewById<TextView>(R.id.header_code).text = s.series.code
        findViewById<TextView>(R.id.header_close).text = if (s.hasData) s.closeText else getString(R.string.no_data)
        findViewById<TextView>(R.id.header_change).apply {
            text = if (s.hasData) getString(R.string.change_format, s.changeText, s.pctText) else ""
            val color = when {
                s.change > 0 -> R.color.price_up
                s.change < 0 -> R.color.price_down
                else -> R.color.text_secondary
            }
            setTextColor(ContextCompat.getColor(this@ChartActivity, color))
        }
    }

    /** 선택된 칩은 진한 바탕에 흰 글자, 나머지는 흰 바탕에 보조색 글자. */
    private fun paintChips() {
        chips.forEach { (p, chip) ->
            val on = p == period
            chip.setBackgroundColor(
                if (on) ContextCompat.getColor(this, R.color.text_primary) else Color.TRANSPARENT,
            )
            chip.setTextColor(
                ContextCompat.getColor(this, if (on) R.color.surface else R.color.text_secondary),
            )
        }
    }

    companion object {
        const val EXTRA_CODE = "code"
        const val EXTRA_REPLAY = "replay"
        const val EXTRA_PERF = "perf"

        private const val PERF_TAG = "StockChartPerf"
        private const val PERF_CANDLES = 96_720
        private const val PERF_SEED = 42L
        private const val PERF_SWEEP_MS = 6_000L
        private const val PERF_VIEW_COUNT = 60f
        private const val PERF_MAX_SAMPLES = 4_096 // 6초 × 240Hz = 1,440 프레임이 넘는 여유
    }
}

/** 프레임 시간(ns) 모음. 쓰는 쪽(메트릭 스레드)과 읽는 쪽(메인)이 달라서 잠근다. */
internal class FrameSamples(capacity: Int) {
    private val values = LongArray(capacity)
    private var size = 0

    @Synchronized
    fun add(nanos: Long) {
        if (size < values.size) values[size++] = nanos
    }

    @Synchronized
    fun sorted(): LongArray = values.copyOf(size).also { it.sort() }
}
