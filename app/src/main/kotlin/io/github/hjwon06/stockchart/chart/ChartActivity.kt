package io.github.hjwon06.stockchart.chart

import android.content.pm.ApplicationInfo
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
import io.github.hjwon06.stockchart.core.ReplayMarkers
import io.github.hjwon06.stockchart.core.Period
import io.github.hjwon06.stockchart.core.PriceFormat
import io.github.hjwon06.stockchart.core.ReplayFrame
import io.github.hjwon06.stockchart.core.ReplayTape
import io.github.hjwon06.stockchart.core.SampleCandles
import io.github.hjwon06.stockchart.core.StockSeries
import io.github.hjwon06.stockchart.core.SyntheticCandles
import io.github.hjwon06.stockchart.core.MarkerHit
import io.github.hjwon06.stockchart.core.ledger.DecisionLookup
import io.github.hjwon06.stockchart.core.ledger.Episode
import io.github.hjwon06.stockchart.core.ledger.Episodes
import io.github.hjwon06.stockchart.core.ledger.Holding
import io.github.hjwon06.stockchart.core.ledger.TradeNav
import io.github.hjwon06.stockchart.core.ledger.Side
import io.github.hjwon06.stockchart.core.ledger.TradeMarker
import io.github.hjwon06.stockchart.core.ledger.TradeMarkers
import io.github.hjwon06.stockchart.core.ledger.WhyCards
import io.github.hjwon06.stockchart.BuildConfig
import io.github.hjwon06.stockchart.LedgerData
import io.github.hjwon06.stockchart.LedgerRepository
import io.github.hjwon06.stockchart.R
import io.github.hjwon06.stockchart.StockRepository
import io.github.hjwon06.stockchart.StockSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class ChartActivity : AppCompatActivity() {

    private lateinit var chartView: ChartView
    private lateinit var replayNotice: TextView
    private lateinit var perfInfo: TextView
    private var summary: StockSummary? = null

    // AI 장부 표식 · 왜 샀나 판. 장부에 없는 종목이면 layer 의 markers 가 비어 지금처럼 보인다.
    private lateinit var markerLayer: MarkerLayer
    private lateinit var whyPanel: WhyPanel
    private lateinit var handle: TradeHandle
    private var holding: Holding? = null
    private var ledger: LedgerData? = null
    private var lookup: DecisionLookup? = null
    private var episodes: List<Episode> = emptyList()
    private var allMarkers: List<TradeMarker> = emptyList() // 재생 중에는 이 중 커서까지만 layer 에 올린다

    private var clock: ReplayClock? = null
    private var perfRunning = false
    private var sweepCallback: Choreographer.FrameCallback? = null
    private var metricsListener: Window.OnFrameMetricsAvailableListener? = null
    private var metricsThread: HandlerThread? = null

    // 화면이 다시 만들어질 때 되살릴 값(데이터 · 표식을 다 읽은 뒤 한 번 쓰고 비운다)
    private var restore: SavedView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        restore = savedInstanceState?.let(::readSavedView)
        val recreated = savedInstanceState != null
        setContentView(R.layout.activity_chart)

        chartView = findViewById(R.id.chart_view)
        replayNotice = findViewById(R.id.replayNotice)
        perfInfo = findViewById(R.id.perfInfo)
        replayNotice.setText(R.string.replay_notice)
        replayNotice.visibility = View.GONE
        perfInfo.visibility = View.GONE
        findViewById<View>(R.id.replayButton).setOnClickListener { startReplay() }
        // 성능 시험 버튼은 debug · perf 빌드에서만 (BuildConfig.PERF_TOOLS)
        findViewById<View>(R.id.perfButton).apply {
            visibility = if (BuildConfig.PERF_TOOLS) View.VISIBLE else View.GONE
            setOnClickListener {
                if (perfRunning) return@setOnClickListener
                hideMissing()
                stopReplay()
                lifecycleScope.launch { runPerf() }
            }
        }
        markerLayer = MarkerLayer(resources.displayMetrics.density)
        whyPanel = WhyPanel(findViewById(android.R.id.content), { closeWhy() }, { centerAndSelect(it) }, { closeWhy(animated = true) })
        handle = TradeHandle(findViewById(android.R.id.content)) { centerAndSelect(it) }
        chartView.markerLayer = markerLayer
        chartView.onTap = { x, first, count, barW ->
            if (markerLayer.visible) {
                MarkerHit.nearest(markerLayer.markers, first, count, barW, x, MARKER_RADIUS_DP * resources.displayMetrics.density, shiftPx = markerLayer.shiftPx)
                    ?.let { selectMarker(it) }
            }
        }

        // 밖(adb · 다른 앱)에서 온 값은 StockRepository 가 assets/ledger/candles 에 있는 코드인지 걸러 준다
        val code = intent.getStringExtra(EXTRA_CODE) ?: DEFAULT_CODE
        findViewById<View>(R.id.missing_close).setOnClickListener { finish() }
        lifecycleScope.launch {
            // 성능 시험은 가짜 봉이라 시세 파일이 없어도 한다
            // 다시 만들어진 화면은 시험을 또 돌리지 않고 보통 차트로 간다
            if (BuildConfig.PERF_TOOLS && !recreated && intent.getBooleanExtra(EXTRA_PERF, false)) {
                runPerf()
                return@launch
            }
            val repo = StockRepository(this@ChartActivity)
            val hasFile = repo.has(code)
            // 시세 파일이 있으면 진짜 일봉. 없을 때(또는 debug 의 sample extra)만 장부 매매로 가짜 일봉을 만든다.
            val forceSample = isDebuggable() && intent.getBooleanExtra(EXTRA_SAMPLE, false)
            val sample = if (!hasFile || forceSample) buildSampleSeries(code) else null
            if (sample != null) {
                summary = StockSummary(sample)
                findViewById<View>(R.id.fakeNotice).visibility = View.VISIBLE
            } else if (!hasFile) {
                showMissing(code)
                return@launch
            } else {
                try {
                    summary = StockSummary(repo.load(code))
                } catch (e: Exception) {
                    finish()
                    return@launch
                }
            }
            bindHeader(summary!!)
            show()
            loadMarkers(summary!!.series.code)
            applyRestore()
            if (!recreated && intent.getBooleanExtra(EXTRA_REPLAY, false)) startReplay()
        }
    }

    /** 보는 구간 · 고른 매매 · 판 열림을 담는다. 재생 · 성능 시험 중이면 담지 않아 보통 차트로 돌아온다. */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (perfRunning || clock != null) return
        val pending = restore // 데이터를 읽기 전에 또 만들어지면 받은 값을 그대로 넘긴다
        if (pending != null) {
            writeSavedView(outState, pending)
            return
        }
        if (chartView.candles.isEmpty()) return
        val sel = markerLayer.selected
        writeSavedView(outState, SavedView(chartView.viewFirst, chartView.viewCount, sel?.date, sel?.side))
    }

    /** 저장값이 있으면 구간을 되살리고, 판이 열려 있었으면 같은 매매로 다시 연다(봉은 옮기지 않음). */
    private fun applyRestore() {
        val saved = restore ?: return
        restore = null
        if (chartView.candles.isEmpty()) return
        chartView.setViewport(saved.first, saved.count)
        if (saved.date != null && saved.side != null) {
            TradeNav.find(allMarkers, saved.date, saved.side)?.let { selectMarker(it) }
        }
    }

    /**
     * 가짜 일봉: 장부에 이 종목 매매가 있을 때만 만든다(없으면 null). 계산은 Default 디스패처.
     * 끝 날짜는 trades as_of 의 날짜, 끝 값은 holdings 에 있으면 그 현재가. 머리 이름은 장부 names, 없으면 코드.
     */
    private suspend fun buildSampleSeries(code: String): StockSeries? {
        val data = LedgerRepository(this).load().getOrNull() ?: return null
        val fills = data.trades.entries.filter { it.code == code }.map { it.date to it.price }
        if (fills.isEmpty()) return null
        val endPrice = data.holdings.items.firstOrNull { it.code == code }?.price
        val endDate = data.trades.asOf.take(DATE_LEN)
        val candles = withContext(Dispatchers.Default) { SampleCandles.build(code, fills, endDate, endPrice) }
        if (candles.isEmpty()) return null
        val name = data.trades.names[code] ?: code
        return StockSeries(code, name, SAMPLE_SOURCE, mapOf(Period.D to candles, Period.W to emptyList(), Period.M to emptyList()))
    }

    /** 시세 파일이 없는 종목: 차트 자리에 이유 한 칸. 머리의 이름은 장부(trades names)에서, 없으면 코드. */
    private suspend fun showMissing(code: String) {
        val name = LedgerRepository(this).load().getOrNull()?.trades?.names?.get(code) ?: code
        findViewById<TextView>(R.id.header_name).text = name
        findViewById<TextView>(R.id.header_code).text = code
        findViewById<View>(R.id.replayButton).visibility = View.GONE
        chartView.visibility = View.GONE
        findViewById<View>(R.id.missing_panel).visibility = View.VISIBLE
    }

    /** 성능 시험 단추가 이유 칸을 걷고 차트 자리를 되돌린다. */
    private fun hideMissing() {
        findViewById<View>(R.id.missing_panel).visibility = View.GONE
        chartView.visibility = View.VISIBLE
    }

    override fun onDestroy() {
        stopReplay()
        stopPerf()
        super.onDestroy()
    }

    private fun isDebuggable(): Boolean = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    /** 일봉만 보인다. */
    private suspend fun show() {
        val candles = summary?.series?.candles?.get(Period.D) ?: return
        val (ma5, ma20) = withContext(Dispatchers.Default) {
            val closes = LongArray(candles.size) { candles[it].close }
            MovingAverage.sma(closes, 5) to MovingAverage.sma(closes, 20)
        }
        chartView.setData(candles, ma5, ma20)
    }

    /** 장부(AI)가 이 종목을 사고판 날을 표식으로 올린다. 장부를 못 읽거나 이 종목 거래가 없으면 아무것도 안 한다. */
    private suspend fun loadMarkers(code: String) {
        val candles = summary?.series?.candles?.get(Period.D) ?: return
        val data = LedgerRepository(this).load().getOrNull() ?: return
        // 보유선: holdings 에 이 종목이 있으면 평단 · 손절 · (익절 전이면) 절반 익절. 거래가 없어도 그린다.
        holding = data.holdings.items.firstOrNull { it.code == code && it.qty > 0L }
        chartView.setHolding(holding)
        val built = withContext(Dispatchers.Default) {
            val set = TradeMarkers.build(code, data.trades.entries, setOf(AI_BOOK), candles.map { it.date })
            Triple(set.markers, DecisionLookup(data.decisions.items), Episodes.build(data.trades.entries))
        }
        if (built.first.isEmpty()) return
        ledger = data
        lookup = built.second
        episodes = built.third
        allMarkers = built.first
        markerLayer.markers = built.first
        handle.bind(TradeNav.latest(built.first))
        chartView.invalidate()
        if (restore != null) return // 저장값이 일지에서 온 date 보다 먼저
        val date = intent.getStringExtra(EXTRA_DATE)?.takeIf { DATE_FORMAT.matches(it) } ?: return
        val onDay = built.first.filter { it.date == date }
        val pick = onDay.firstOrNull { it.side == Side.BUY } ?: onDay.firstOrNull() ?: return
        // 처음 화면(마지막 60봉) 밖의 날이면 그 봉이 가운데 오게 옮긴다
        centerAndSelect(pick)
    }

    /** 손잡이 · 이전 · 다음: 그 봉을 가운데로(보는 봉 수 그대로) 옮기고 고른다. */
    private fun centerAndSelect(m: TradeMarker) {
        val count = chartView.viewCount
        chartView.setViewport((m.candleIndex - count / 2).coerceAtLeast(0f), count)
        selectMarker(m)
    }

    /** 표식 누르기는 이쪽 — 봉은 옮기지 않는다. 손잡이 숨김과 판 이전 · 다음도 여기서 같이 맞춘다. */
    private fun selectMarker(m: TradeMarker) {
        val data = ledger ?: return
        val look = lookup ?: return
        val nav = TradeNav.of(markerLayer.markers, m)
        markerLayer.selected = m
        whyPanel.show(WhyCards.build(m, data.trades.entries, look, episodes), nav.prev, nav.next)
        handle.setPanelOpen(true)
        chartView.invalidate()
    }

    /** [animated] 면 판이 내려가며 닫히고 손잡이 줄은 다 내려간 뒤 다시 보인다. */
    private fun closeWhy(animated: Boolean = false) {
        markerLayer.selected = null
        whyPanel.hide(animated) { handle.setPanelOpen(false) }
        chartView.invalidate()
    }

    /** 일봉 마지막 [ReplayClock.BARS] 개를 [ReplayTape] 로 한 프레임씩 다시 튼다. 화면은 맨 오른쪽 봉을 따라간다. */
    private fun startReplay() {
        val daily = summary?.series?.candles?.get(Period.D) ?: return
        if (daily.isEmpty() || perfRunning) return
        stopReplay()
        // 판은 닫고 시작한다. 표식은 켜 둔 채 재생 커서까지의 것만 올린다(showFrame)
        closeWhy()
        handle.setSuppressed(true)
        val tape = ReplayTape(daily, (daily.size - ReplayClock.BARS).coerceAtLeast(0))
        replayNotice.visibility = View.VISIBLE
        // 마지막 프레임은 원래 봉과 같아서, 끝나면 안내만 숨기면 실제 일봉 화면이 된다
        clock = ReplayClock(tape.size, onFrame = { showFrame(daily, tape[it]) }, onFinished = { stopReplay() })
            .also { it.start() }
    }

    private fun stopReplay() {
        clock?.stop()
        clock = null
        // 재생이 끝나거나 멈추면 표식 전부 · 머리는 일봉 마지막 값으로 되돌린다
        markerLayer.markers = allMarkers
        summary?.let { if (!perfRunning) bindHeader(it) }
        chartView.invalidate()
        replayNotice.visibility = View.GONE
        handle.setSuppressed(perfRunning)
    }

    /** [frame] 의 봉까지만 차트에 넣는다. 뒤의 봉은 아직 없다. 표식도 이 봉까지 · 머리 종가 · 전일비도 이 봉 값. */
    private fun showFrame(daily: List<Candle>, frame: ReplayFrame) {
        markerLayer.markers = ReplayMarkers.upTo(allMarkers, frame.index)
        summary?.let { bindHeader(StockSummary(it.series, frame)) }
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
        // 가짜 봉에는 이 종목의 표식 · 보유선이 맞지 않는다. 머리도 종목 대신 시험 이름으로.
        closeWhy()
        handle.setSuppressed(true)
        markerLayer.markers = emptyList()
        chartView.setHolding(null)
        perfInfo.visibility = View.GONE
        bindPerfHeader()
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
        // 화면 줄을 그대로 logcat 에도 낸다. scripts/ci_screens.sh 가 logcat 의 "candles=" 를 기다려서 앞에 붙인다.
        val line = if (sorted.isEmpty()) {
            getString(R.string.perf_none)
        } else {
            getString(
                R.string.perf_result,
                ms(percentileMs(sorted, 0.50)), ms(percentileMs(sorted, 0.95)), ms(sorted[sorted.size - 1] / 1_000_000.0),
            )
        }
        Log.i(PERF_TAG, "candles=$candleCount frames=${sorted.size} $line")
        perfInfo.text = line
        perfInfo.visibility = View.VISIBLE
        // 종목 데이터가 있는 실행만 원래 차트로 돌아온다. 성능 시험 전용 실행 · 시세 파일 없는 종목은 가짜 차트에 남는다.
        if (summary != null) lifecycleScope.launch { restoreStock() }
    }

    /** 성능 시험 뒤: 이 종목 일봉 · 이동평균 · 표식 · 보유선 · 머리 글자를 되돌린다. 결과 줄(perfInfo)은 그대로 둔다. */
    private suspend fun restoreStock() {
        val s = summary ?: return
        val candles = s.series.candles[Period.D] ?: return
        val (ma5, ma20) = withContext(Dispatchers.Default) {
            val closes = LongArray(candles.size) { candles[it].close }
            MovingAverage.sma(closes, 5) to MovingAverage.sma(closes, 20)
        }
        // 이동평균을 계산하는 사이에 시험이 다시 시작됐으면 시험 차트를 덮지 않는다
        if (perfRunning) return
        chartView.setData(candles, ma5, ma20)
        bindHeader(s)
        markerLayer.markers = allMarkers
        chartView.setHolding(holding)
        handle.setSuppressed(false)
        chartView.invalidate()
    }

    private fun ms(value: Double): String = String.format(Locale.US, "%.1f", value)

    private fun bindPerfHeader() {
        findViewById<TextView>(R.id.header_name).text = getString(R.string.perf_head, PriceFormat.won(PERF_CANDLES.toLong()))
        findViewById<TextView>(R.id.header_code).text = ""
        findViewById<TextView>(R.id.header_close).text = ""
        findViewById<TextView>(R.id.header_change).text = ""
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

    companion object {
        const val EXTRA_CODE = "code"
        private const val DEFAULT_CODE = "005930"
        const val EXTRA_REPLAY = "replay"
        const val EXTRA_PERF = "perf"
        const val EXTRA_SAMPLE = "sample" // debug 빌드만: 시세 파일이 있어도 가짜 일봉으로 연다
        private const val SAMPLE_SOURCE = "sample"
        private const val DATE_LEN = 10
        const val EXTRA_DATE ="date" // yyyy-MM-dd · 그날 표식을 골라 판을 연다

        private const val AI_BOOK = "ai"
        private const val MARKER_RADIUS_DP = 24f
        private val DATE_FORMAT = Regex("\\d{4}-\\d{2}-\\d{2}")

        private const val PERF_TAG = "StockChartPerf"
        private const val PERF_CANDLES = 96_720
        private const val PERF_SEED = 42L
        private const val PERF_SWEEP_MS = 6_000L
        private const val PERF_VIEW_COUNT = 60f
        private const val PERF_MAX_SAMPLES = 4_096 // 6초 × 240Hz = 1,440 프레임이 넘는 여유
    }
}

/** 다시 만들어질 때 넘기는 차트 상태. [date] · [side] 는 판이 열려 있던 매매(없으면 둘 다 null). */
private class SavedView(val first: Float, val count: Float, val date: String?, val side: Side?)

private const val KEY_FIRST = "chart.first"
private const val KEY_COUNT = "chart.count"
private const val KEY_DATE = "chart.date"
private const val KEY_SIDE = "chart.side"

private fun writeSavedView(out: Bundle, v: SavedView) {
    out.putFloat(KEY_FIRST, v.first)
    out.putFloat(KEY_COUNT, v.count)
    v.date?.let { out.putString(KEY_DATE, it) }
    v.side?.let { out.putString(KEY_SIDE, it.name) }
}

private fun readSavedView(b: Bundle): SavedView? {
    if (!b.containsKey(KEY_FIRST) || !b.containsKey(KEY_COUNT)) return null
    val side = b.getString(KEY_SIDE)?.let { name -> Side.values().firstOrNull { it.name == name } }
    return SavedView(b.getFloat(KEY_FIRST), b.getFloat(KEY_COUNT), b.getString(KEY_DATE), side)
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
