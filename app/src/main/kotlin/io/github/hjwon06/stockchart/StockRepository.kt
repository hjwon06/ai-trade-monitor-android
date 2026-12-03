package io.github.hjwon06.stockchart

import android.content.Context
import io.github.hjwon06.stockchart.core.Period
import io.github.hjwon06.stockchart.core.PriceFormat
import io.github.hjwon06.stockchart.core.ReplayFrame
import io.github.hjwon06.stockchart.core.StockSeries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 일봉 마지막 두 봉으로 만든 목록 · 헤더용 요약. 전일 대비는 마지막 종가 - 그 앞 봉 종가.
 * [frame] 이 있으면(기록 재생) 그 순간의 종가가 마지막 종가, 그 봉 바로 앞 봉 종가가 전일 종가다.
 * 일봉이 0개면 죽지 않고 [hasData] 가 false, 숫자는 모두 0.
 */
class StockSummary(val series: StockSeries, frame: ReplayFrame? = null) {
    private val daily = series.candles.getValue(Period.D)
    val hasData: Boolean = daily.isNotEmpty()
    val lastClose: Long = frame?.partial?.close ?: daily.lastOrNull()?.close ?: 0L
    val prevClose: Long = when {
        frame != null -> if (frame.index > 0) daily[frame.index - 1].close else frame.partial.open
        daily.size >= 2 -> daily[daily.size - 2].close
        else -> lastClose
    }
    val change: Long = lastClose - prevClose

    val closeText: String get() = PriceFormat.won(lastClose)
    val changeText: String
        get() = when {
            change > 0 -> "+" + PriceFormat.won(change)
            change < 0 -> "-" + PriceFormat.won(-change)
            else -> "0"
        }
    val pctText: String get() = PriceFormat.pct(change, prevClose)
}

class StockRepository(context: Context) {
    private val assets = context.applicationContext.assets

    /**
     * 밖(인텐트)에서 온 code 가 assets/ledger/candles 에 있는 종목인지. 폴더 목록과 대조하므로
     * 경로 조각("../x")이나 없는 코드는 false. 목록은 처음 한 번 IO 에서 읽는다.
     */
    suspend fun has(code: String): Boolean = code in codes()

    /** 자산 읽기 + 파싱. 메인 스레드에서 불러도 IO 디스패처로 옮겨 실행한다. */
    suspend fun load(code: String): StockSeries = withContext(Dispatchers.IO) {
        require(code in codes()) { "모르는 종목코드: $code" }
        val json = assets.open("$DIR/$code.json").bufferedReader().use { it.readText() }
        StockSeries.parse(json)
    }

    private suspend fun codes(): Set<String> = withContext(Dispatchers.IO) {
        known ?: assets.list(DIR).orEmpty()
            .filter { it.endsWith(SUFFIX) }
            .mapTo(HashSet()) { it.removeSuffix(SUFFIX) }
            .also { known = it }
    }

    companion object {
        const val DEFAULT_CODE = "005930"
        private const val DIR = "ledger/candles"
        private const val SUFFIX = ".json"

        @Volatile
        private var known: Set<String>? = null
    }
}
