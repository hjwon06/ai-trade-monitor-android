package io.github.hjwon06.stockchart.core.ledger

import kotlin.math.round

/** 이번 달(as_of 달) 한 장부의 마진. */
data class BookMargin(val name: String, val label: String, val marginWon: Long)

/** 순위 한 줄. 수익률은 각자 시작일부터(books.json). [rank] 는 1부터. */
data class RankRow(val rank: Int, val name: String, val label: String, val startDate: String, val returnPct: Double)

/**
 * 회차 흐름 후보 → AI 사자 → 규칙 통과 → 매수. [rulePassed] 는 서버가 안 준 회차에서 null.
 * [bought] = AI 장부의 체결(filled) 매수 주문 수.
 */
data class SessionFlow(
    val session: String,
    val status: String,
    val candidates: Long,
    val aiBuy: Long,
    val rulePassed: Long?,
    val bought: Long,
    val orders: List<Order>,
)

/** 보유 합계. 매수금액 = Σ 주수 × 평단, 평가금액 = Σ 주수 × 현재가. */
data class HoldingsTotal(
    val count: Int,
    val buyWon: Long,
    val evalWon: Long,
    val pnlWon: Long,
    val pnlPct: Double,
    val cash: Long,
)

/**
 * 오늘 판 한 장에 필요한 숫자를 장부에서 그대로 모은다. 새로 계산하는 건 달 마진(MonthlyMargin) ·
 * 진행률 · 보유 합계뿐이고 나머지는 파일 값 그대로다.
 */
data class TodayBoard(
    val asOf: String,
    val month: String,
    val marginWon: Long,
    val targetWon: Long,
    /** 0~1. 마진이 음수면 0. */
    val progress: Double,
    val remainingWon: Long,
    val closedTrades: Int,
    val avgTradePct: Double?,
    val otherBooks: List<BookMargin>,
    val ranking: List<RankRow>,
    val sessionDate: String,
    val sessions: List<SessionFlow>,
    val holdings: HoldingsTotal,
) {
    companion object {
        const val MAIN_BOOK = "ai"

        fun build(books: Books, trades: TradeLog, day: SessionDay, holdings: Holdings): TodayBoard {
            val month = books.asOf.substring(0, 7)

            fun monthRow(book: StrategyBook): MonthMargin? =
                MonthlyMargin.compute(trades.entries, book.name, book.startDate, books.asOf)
                    .firstOrNull { it.month == month }

            val main = books.strategies.firstOrNull { it.name == MAIN_BOOK }
            val mainRow = main?.let(::monthRow)
            val margin = mainRow?.marginWon ?: 0L
            val target = books.targetWon

            return TodayBoard(
                asOf = books.asOf,
                month = month,
                marginWon = margin,
                targetWon = target,
                progress = if (target > 0) (margin.toDouble() / target).coerceIn(0.0, 1.0) else 0.0,
                remainingWon = maxOf(target - margin, 0L),
                closedTrades = mainRow?.trades ?: 0,
                avgTradePct = mainRow?.avgTradePct,
                otherBooks = books.strategies.filter { it.name != MAIN_BOOK }
                    .map { BookMargin(it.name, it.label, monthRow(it)?.marginWon ?: 0L) },
                ranking = books.strategies.sortedByDescending { it.returnPct }
                    .mapIndexed { i, s -> RankRow(i + 1, s.name, s.label, s.startDate, s.returnPct) },
                sessionDate = day.date,
                sessions = day.sessions.map(::flow),
                holdings = total(holdings),
            )
        }

        private fun flow(s: Session) = SessionFlow(
            session = s.session,
            status = s.status,
            candidates = s.candidates,
            aiBuy = s.ai["BUY"] ?: 0L,
            rulePassed = s.rulePassed,
            bought = s.orders.count { it.strategy == MAIN_BOOK && it.side == Side.BUY && it.status == "filled" }.toLong(),
            orders = s.orders,
        )

        private fun total(h: Holdings): HoldingsTotal {
            val buy = h.items.sumOf { it.qty * it.avg }
            val eval = h.items.sumOf { it.qty * it.price }
            val pnl = eval - buy
            return HoldingsTotal(
                count = h.items.size,
                buyWon = buy,
                evalWon = eval,
                pnlWon = pnl,
                pnlPct = if (buy > 0) round(pnl.toDouble() / buy * 100 * 100) / 100 else 0.0,
                cash = h.cash,
            )
        }
    }
}
