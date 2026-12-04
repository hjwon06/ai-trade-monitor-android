package io.github.hjwon06.stockchart.core.ledger

import kotlin.math.round

/** 그래프 한 점. [marketWon] 은 그날 KODEX200 장부가 없으면 null. */
data class AccountPoint(val date: String, val aiWon: Long, val marketWon: Long?)

/**
 * 한 규칙으로 지낸 기간. [startDate] ~ [endDate] 는 그 기간 첫 · 끝 점의 날짜, [days] 는 그 사이 점(거래일) 수.
 * 수익률은 기간 처음(바뀐 날 전 마지막 점, 첫 기간은 시작 자본) 대비 끝 점이고 소수 둘째 자리까지.
 * [marketPct] 는 그 기간 안에 시장 점이 하나도 없으면 null.
 */
data class RulePeriod(val startDate: String, val endDate: String, val days: Int, val aiPct: Double, val marketPct: Double?)

/**
 * 규칙 눈금. [pointIndex] 는 [AccountBoard.points] 안의 위치 — 그날 점, 없으면 다음 점(다음이 없으면 마지막 점).
 * [period] 는 이 눈금부터 다음 눈금 전까지, 점이 하나도 없으면 null.
 */
data class RuleTick(
    val pointIndex: Int,
    val date: String,
    val title: String,
    val detail: List<String>,
    val period: RulePeriod? = null,
)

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
    /** 시작 규칙으로 지낸 기간 — 첫 눈금 전까지. */
    val startPeriod: RulePeriod?,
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

            val changes = ruleChanges.items.filter { it.kind == RuleChanges.KIND_CHANGE }
            val starts = changes.map { r ->
                val next = points.indexOfFirst { it.date >= r.date }
                if (next >= 0) next else points.lastIndex
            }
            // 기간 k 는 [경계 k, 경계 k+1) — 경계 0 은 첫 점, 마지막 기간은 마지막 점까지.
            val bounds = listOf(0) + starts + (points.size)
            val periods = (0..changes.size).map { k ->
                period(points, bounds[k], bounds[k + 1] - 1, ai.startEquity, market.startEquity)
            }
            val ticks = changes.mapIndexed { i, r ->
                RuleTick(starts[i], r.date, r.title, r.detail, periods[i + 1])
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
                startPeriod = periods[0],
                cashWon = holdings.cash,
                holdingCount = holdings.items.size,
                closedTrades = summary.closed,
                wins = summary.wins,
                months = MonthlyMargin.compute(trades.entries, AI_BOOK, ai.startDate, books.asOf),
            )
        }

        /** 점 [from]..[to] 가 한 기간. 비면 null. 처음 값은 from 바로 앞 점, from 이 0 이면 시작 자본. */
        private fun period(points: List<AccountPoint>, from: Int, to: Int, aiStart: Long, marketStart: Long): RulePeriod? {
            if (from > to || from !in points.indices) return null
            val aiBase = if (from == 0) aiStart else points[from - 1].aiWon
            val marketBase = points.subList(0, from).lastOrNull { it.marketWon != null }?.marketWon ?: marketStart
            val marketEnd = points.subList(from, to + 1).lastOrNull { it.marketWon != null }?.marketWon
            return RulePeriod(
                startDate = points[from].date,
                endDate = points[to].date,
                days = to - from + 1,
                aiPct = pct(points[to].aiWon, aiBase),
                marketPct = marketEnd?.let { pct(it, marketBase) },
            )
        }

        private fun pct(end: Long, base: Long): Double = round((end - base).toDouble() / base * 100 * 100) / 100
    }
}
