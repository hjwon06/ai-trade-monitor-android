package io.github.hjwon06.stockchart.core.ledger

/** 그래프 한 점. [marketWon] 은 그날 KODEX200 장부가 없으면 null. */
data class AccountPoint(val date: String, val aiWon: Long, val marketWon: Long?)

/** 규칙 눈금. [pointIndex] 는 [AccountBoard.points] 안의 위치 — 그날 점, 없으면 다음 점(다음이 없으면 마지막 점). */
data class RuleTick(val pointIndex: Int, val date: String, val title: String, val detail: List<String>)

/**
 * 계좌 탭 한 장의 숫자를 장부에서 한 곳에 모은다. 평가금액 · 수익률 · 그래프 점은 books.json 값 그대로이고
 * 새로 계산하는 건 끝난 매매(Episodes) · 월별 판 것 손익(MonthlyMargin)뿐이다.
 */
data class AccountBoard(
    val asOf: String,
    val equityWon: Long,
    val startEquityWon: Long,
    val startDate: String,
    val returnPct: Double,
    val marketReturnPct: Double,
    val points: List<AccountPoint>,
    /** change 만, 오래된 순. */
    val ticks: List<RuleTick>,
    /** 시작 규칙 설명용. */
    val startRule: RuleChange?,
    val cashWon: Long,
    val holdingCount: Int,
    val closedTrades: Int,
    val wins: Int,
    val months: List<MonthMargin>,
) {
    companion object {
        const val AI_BOOK = "ai"
        const val MARKET_BOOK = "kodex200"

        fun build(books: Books, trades: TradeLog, holdings: Holdings, ruleChanges: RuleChangeLog): AccountBoard {
            val ai = books.strategies.firstOrNull { it.name == AI_BOOK }
                ?: throw IllegalArgumentException("books.json.strategies: $AI_BOOK 장부가 없다")
            val market = books.strategies.firstOrNull { it.name == MARKET_BOOK }
                ?: throw IllegalArgumentException("books.json.strategies: $MARKET_BOOK 장부가 없다")

            val points = books.equity.mapNotNull { p ->
                p.values[AI_BOOK]?.let { AccountPoint(p.date, it, p.values[MARKET_BOOK]) }
            }

            val ticks = ruleChanges.items.filter { it.kind == RuleChanges.KIND_CHANGE }.map { r ->
                val next = points.indexOfFirst { it.date >= r.date }
                RuleTick(if (next >= 0) next else points.lastIndex, r.date, r.title, r.detail)
            }

            val summary = Episodes.summarize(Episodes.forBook(Episodes.build(trades.entries), AI_BOOK))

            return AccountBoard(
                asOf = books.asOf,
                equityWon = ai.equity,
                startEquityWon = ai.startEquity,
                startDate = ai.startDate,
                returnPct = ai.returnPct,
                marketReturnPct = market.returnPct,
                points = points,
                ticks = ticks,
                startRule = ruleChanges.items.firstOrNull { it.kind == RuleChanges.KIND_START },
                cashWon = holdings.cash,
                holdingCount = holdings.items.size,
                closedTrades = summary.closed,
                wins = summary.wins,
                months = MonthlyMargin.compute(trades.entries, AI_BOOK, ai.startDate, books.asOf),
            )
        }
    }
}
