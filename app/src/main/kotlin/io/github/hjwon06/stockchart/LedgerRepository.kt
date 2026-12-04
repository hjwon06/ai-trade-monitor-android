package io.github.hjwon06.stockchart

import android.content.Context
import io.github.hjwon06.stockchart.core.ledger.AccountBoard
import io.github.hjwon06.stockchart.core.ledger.Books
import io.github.hjwon06.stockchart.core.ledger.DecisionLog
import io.github.hjwon06.stockchart.core.ledger.Holdings
import io.github.hjwon06.stockchart.core.ledger.JournalLog
import io.github.hjwon06.stockchart.core.ledger.LedgerParser
import io.github.hjwon06.stockchart.core.ledger.RuleChangeLog
import io.github.hjwon06.stockchart.core.ledger.SessionDay
import io.github.hjwon06.stockchart.core.ledger.TodayBoard
import io.github.hjwon06.stockchart.core.ledger.TradeLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** assets/ledger 6파일을 파싱해 둔 묶음. 모든 파일의 as_of 는 같은 순간이다(docs/LEDGER.md). */
class LedgerData(
    val books: Books,
    val trades: TradeLog,
    val decisions: DecisionLog,
    val holdings: Holdings,
    val today: SessionDay,
    val journals: JournalLog,
    val ruleChanges: RuleChangeLog,
) {
    /** 계좌 판 숫자. 한 번만 만든다. */
    val account: AccountBoard by lazy { AccountBoard.build(books, trades, holdings, ruleChanges) }

    /** 오늘 판 숫자. 호출마다 새로 계산하지 않도록 한 번만 만든다. */
    val board: TodayBoard by lazy { TodayBoard.build(books, trades, today, holdings) }
}

/**
 * 장부 6파일을 IO 디스패처에서 한 번 읽어 프로세스 메모리에 둔다.
 * 실패(파일 없음 · JSON 깨짐 · 계약 위반)는 [Result.failure] 로 돌려주고 캐시하지 않는다 —
 * 화면이 '장부를 읽지 못했습니다'([ERROR_TEXT])를 보이고, 다시 부르면 다시 읽는다.
 */
class LedgerRepository(context: Context) {
    private val assets = context.applicationContext.assets

    suspend fun load(): Result<LedgerData> = mutex.withLock {
        cached?.let { return@withLock Result.success(it) }
        runCatching { withContext(Dispatchers.IO) { read() } }
            .onSuccess { cached = it }
    }

    private fun read(): LedgerData = LedgerData(
        books = LedgerParser.parseBooks(text("books.json")),
        trades = LedgerParser.parseTrades(text("trades.json")),
        decisions = LedgerParser.parseDecisions(text("decisions.json")),
        holdings = LedgerParser.parseHoldings(text("holdings.json")),
        today = LedgerParser.parseToday(text("today.json")),
        journals = LedgerParser.parseJournals(text("journals.json")),
        ruleChanges = LedgerParser.parseRuleChanges(text("rule_changes.json")),
    )

    private fun text(name: String): String =
        assets.open("$DIR/$name").bufferedReader().use { it.readText() }

    companion object {
        const val DIR = "ledger"
        const val ERROR_TEXT = "장부를 읽지 못했습니다"

        private val mutex = Mutex()

        @Volatile
        private var cached: LedgerData? = null
    }
}
