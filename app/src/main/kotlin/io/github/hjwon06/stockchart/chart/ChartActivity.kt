package io.github.hjwon06.stockchart.chart

import android.graphics.Color
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import io.github.hjwon06.stockchart.core.MovingAverage
import io.github.hjwon06.stockchart.core.Period
import io.github.hjwon06.stockchart.R
import io.github.hjwon06.stockchart.StockRepository
import io.github.hjwon06.stockchart.StockSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ChartActivity : AppCompatActivity() {

    private lateinit var chartView: ChartView
    private lateinit var chips: Map<Period, TextView>
    private var summary: StockSummary? = null
    private var period = Period.D

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chart)

        chartView = findViewById(R.id.chart_view)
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
            show()
        }
    }

    private fun select(p: Period) {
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

    private fun bindHeader(s: StockSummary) {
        findViewById<TextView>(R.id.header_name).text = s.series.name
        findViewById<TextView>(R.id.header_code).text = s.series.code
        findViewById<TextView>(R.id.header_close).text = s.closeText
        findViewById<TextView>(R.id.header_change).apply {
            text = getString(R.string.change_format, s.changeText, s.pctText)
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
    }
}
