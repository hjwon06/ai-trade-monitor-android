package io.github.hjwon06.stockchart

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SimpleItemAnimator
import io.github.hjwon06.stockchart.chart.ChartActivity
import io.github.hjwon06.stockchart.chart.ReplayClock
import io.github.hjwon06.stockchart.core.Period
import io.github.hjwon06.stockchart.core.ReplayTape
import io.github.hjwon06.stockchart.core.StockSeries
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private var clock: ReplayClock? = null

    private val adapter = StockAdapter { item ->
        startActivity(
            Intent(this, ChartActivity::class.java)
                .putExtra(ChartActivity.EXTRA_CODE, item.series.code),
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        findViewById<RecyclerView>(R.id.stock_list).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = this@MainActivity.adapter
            // 바뀐 행은 payload 로 글자만 갈고 배경 깜빡임은 어댑터가 맡는다. 기본 교차 페이드는 끈다.
            (itemAnimator as? SimpleItemAnimator)?.supportsChangeAnimations = false
        }

        val status = findViewById<View>(R.id.status)
        lifecycleScope.launch {
            val all = try {
                StockRepository(this@MainActivity).loadAll()
            } catch (e: Exception) {
                status.visibility = View.VISIBLE
                return@launch
            }
            adapter.submit(all.map { StockSummary(it) })
            if (intent.getBooleanExtra(EXTRA_REPLAY, false)) startReplay(all)
        }
    }

    override fun onDestroy() {
        clock?.stop()
        super.onDestroy()
    }

    /**
     * 10종목을 같은 프레임 번호로 동시에 튼다 — 종목마다 마지막 [ReplayClock.BARS] 봉이고
     * 모두 같은 거래일에 끝나므로 프레임 번호가 같으면 같은 날짜 순서다. 봉이 모자란 종목은 자기 마지막 프레임에서 멈춘다.
     */
    private fun startReplay(all: List<StockSeries>) {
        val tapes = all.map { s ->
            val daily = s.candles.getValue(Period.D)
            ReplayTape(daily, (daily.size - ReplayClock.BARS).coerceAtLeast(0))
        }
        val frames = tapes.maxOf { it.size }
        clock = ReplayClock(
            frames,
            onFrame = { p ->
                adapter.submit(
                    all.mapIndexed { i, s ->
                        val tape = tapes[i]
                        // 봉이 0개인 종목은 테이프도 비어 있다 → 요약만 ('자료 없음')
                        if (tape.size == 0) StockSummary(s) else StockSummary(s, tape[minOf(p, tape.size - 1)])
                    },
                )
            },
        ).also { it.start() }
    }

    companion object {
        const val EXTRA_REPLAY = "replay"
    }
}
