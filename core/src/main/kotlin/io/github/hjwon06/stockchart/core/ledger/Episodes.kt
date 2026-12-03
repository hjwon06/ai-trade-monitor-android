package io.github.hjwon06.stockchart.core.ledger

import kotlin.math.round

/**
 * 거래 묶음 — 0주에서 매수로 열리고, 매도로 0주가 되면 닫힌다. 장부별 · 종목별.
 * [rows] 는 묶음 안의 매수 · 매도 행을 id 순으로. 열린 묶음의 손익은 지금까지의 값(미실현 아님, 판 만큼만 반영)이다.
 */
data class Episode(
    val strategy: String,
    val code: String,
    val rows: List<Trade>,
    val closed: Boolean,
    val remainingQty: Long,
) {
    val buys: List<Trade> get() = rows.filter { it.side == Side.BUY }
    val sells: List<Trade> get() = rows.filter { it.side == Side.SELL }
    val firstBuyDate: String get() = buys.first().date
    val lastSellDate: String? get() = sells.lastOrNull()?.date
    val boughtQty: Long get() = buys.sumOf { it.qty }
    val buyAmount: Long get() = buys.sumOf { it.amount }
    val sellAmount: Long get() = sells.sumOf { it.amount }
    val cost: Long get() = rows.sumOf { it.fee + it.tax }
    val pnl: Long get() = sellAmount - buyAmount - cost
    val won: Boolean get() = pnl > 0

    /** 손익 ÷ 매수액 × 100, 소수 둘째 자리. */
    val returnPct: Double
        get() = if (buyAmount > 0) round(pnl.toDouble() / buyAmount * 100 * 100) / 100 else 0.0

    /** 마지막 매도 행의 청산 사유. 판 적이 없으면 null. */
    val exit: String?
        get() = sells.lastOrNull()?.let { exitOf(it.source) }

    private fun exitOf(source: String?): String = when (source) {
        "take_profit", "stop_loss", "max_hold", "watch_stop", "breakeven" -> source
        "forced" -> "forced"
        else -> "decision"
    }
}

data class EpisodeSummary(val closed: Int, val wins: Int, val open: Int, val realizedPnl: Long)

object Episodes {
    /** 모든 장부의 묶음을 첫 매수 행 id 순으로. 0주 · 음수 주수 행은 무시한다. */
    fun build(entries: List<Trade>): List<Episode> {
        val result = ArrayList<Episode>()
        val groups = entries.filter { it.qty > 0 }
            .sortedBy { it.id }
            .groupBy { it.strategy to it.code }
        for ((key, rows) in groups) {
            var held = 0L
            var current = ArrayList<Trade>()
            for (row in rows) {
                if (current.isEmpty()) {
                    if (row.side == Side.SELL) continue // 열린 적 없는 묶음의 매도(기록 앞쪽이 잘린 경우)
                    current.add(row)
                    held = row.qty
                    continue
                }
                current.add(row)
                if (row.side == Side.BUY) {
                    held += row.qty
                } else {
                    held -= row.qty
                    if (held <= 0) {
                        result.add(Episode(key.first, key.second, current, closed = true, remainingQty = 0))
                        current = ArrayList()
                        held = 0
                    }
                }
            }
            if (current.isNotEmpty()) {
                result.add(Episode(key.first, key.second, current, closed = false, remainingQty = held))
            }
        }
        return result.sortedBy { it.rows.first().id }
    }

    fun forBook(episodes: List<Episode>, strategy: String): List<Episode> =
        episodes.filter { it.strategy == strategy }

    fun closed(episodes: List<Episode>): List<Episode> = episodes.filter { it.closed }

    fun open(episodes: List<Episode>): List<Episode> = episodes.filter { !it.closed }

    fun summarize(episodes: List<Episode>): EpisodeSummary {
        val closed = episodes.filter { it.closed }
        return EpisodeSummary(
            closed = closed.size,
            wins = closed.count { it.won },
            open = episodes.size - closed.size,
            realizedPnl = closed.sumOf { it.pnl },
        )
    }
}
