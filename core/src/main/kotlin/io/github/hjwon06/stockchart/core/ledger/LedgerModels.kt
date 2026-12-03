package io.github.hjwon06.stockchart.core.ledger

/** docs/LEDGER.md 의 6파일을 담는 모델. 금액 · 수량은 Long, 확신도만 Double?. */

enum class Side { BUY, SELL }

/** trades.json 의 장부 행 하나. 날짜는 yyyy-MM-dd. [source] 는 매수 옛 행에서 null. */
data class Trade(
    val id: Long,
    val strategy: String,
    val date: String,
    val at: String,
    val code: String,
    val side: Side,
    val qty: Long,
    val price: Long,
    val amount: Long,
    val fee: Long,
    val tax: Long,
    val source: String?,
    val sourceFilled: Boolean = false,
)

data class TradeLog(
    val asOf: String,
    val names: Map<String, String>,
    val entries: List<Trade>,
)

data class Evidence(val id: String, val title: String)

/** decisions.json 의 판단 하나. [confidence] 0~1 또는 null(기준 장부). */
data class Decision(
    val id: Long,
    val date: String,
    val session: String,
    val strategy: String,
    val code: String,
    val action: Side,
    val confidence: Double?,
    val reasons: List<String>,
    val evidence: List<Evidence>,
)

data class DecisionLog(val asOf: String, val items: List<Decision>)

data class Holding(
    val code: String,
    val name: String,
    val qty: Long,
    val avg: Long,
    val price: Long,
    val pnlPct: Double,
    val daysHeld: Int,
    val stopPrice: Long,
    val sellBy: String,
    val takeProfitDone: Boolean,
    val takeProfitPrice: Long,
)

data class Holdings(
    val asOf: String,
    val book: String,
    val syncedAt: String,
    val cash: Long,
    val items: List<Holding>,
)

data class Order(
    val strategy: String,
    val code: String,
    val name: String,
    val side: Side,
    val qty: Long,
    val status: String,
    val source: String,
)

data class Rejection(val strategy: String, val code: String, val reason: String)

/** [ai] 는 BUY · HOLD · SELL 개수. 서버가 0인 칸을 빼므로 없는 키는 0으로 읽는다. */
data class Session(
    val session: String,
    val status: String,
    val candidates: Long,
    val ai: Map<String, Long>,
    val rulePassed: Long?,
    val orders: List<Order>,
    val rejections: List<Rejection>,
)

data class SessionDay(val asOf: String, val date: String, val sessions: List<Session>)

data class Journal(
    val date: String,
    val title: String,
    val summary: List<String>,
    val lessons: List<String>,
    val bodyMd: String,
)

data class JournalLog(val asOf: String, val items: List<Journal>)

data class StrategyBook(
    val name: String,
    val label: String,
    val startDate: String,
    val startEquity: Long,
    val equity: Long,
    val returnPct: Double,
    val mddPct: Double,
    val days: Int,
)

/** [values] 는 그날 장부가 없으면 그 키가 없다. */
data class EquityPoint(val date: String, val values: Map<String, Long>)

data class Books(
    val asOf: String,
    val source: String,
    val targetWon: Long,
    val initialCapital: Long,
    val strategies: List<StrategyBook>,
    val equity: List<EquityPoint>,
)
