package io.github.hjwon06.stockchart.core.ledger

import java.time.YearMonth
import kotlin.math.round

/** 한 달 마진 한 줄. [avgTradePct] 는 닫힌 묶음이 없으면 null. */
data class MonthMargin(
    val month: String,
    val trades: Int,
    val marginWon: Long,
    val tradedWon: Long,
    val avgTradePct: Double?,
)

/**
 * 판 것만 세는 한 달 마진. 장부별 · 종목별 FIFO — 매수 1건이 묶음 1개(원가 = 금액 + 수수료),
 * 매도는 주당 (금액 − 수수료 − 세금) ÷ 주수 를 오래된 묶음부터 채운다.
 * 다 팔린 매도일의 달이 그 묶음의 달이고, 덜 팔린 묶음은 어디에도 안 넣는다.
 * 달 목록은 [fromMonth](없으면 첫 행의 달)부터 [throughMonth](없으면 마지막 행의 달)까지 빠짐없이(거래 없는 달은 0).
 * 앞 7자(yyyy-MM)만 읽으므로 날짜(yyyy-MM-dd)나 시각을 그대로 넘겨도 된다.
 */
object MonthlyMargin {
    private class Lot(val cost: Double, var left: Long) {
        var received = 0.0
    }

    fun compute(
        entries: List<Trade>,
        strategy: String,
        fromMonth: String? = null,
        throughMonth: String? = null,
    ): List<MonthMargin> {
        val rows = entries.filter { it.strategy == strategy && it.qty > 0 }.sortedBy { it.id }
        if (rows.isEmpty()) return emptyList()

        // 달 -> (원가, 받은 몫) 목록
        val closed = HashMap<String, MutableList<Pair<Double, Double>>>()
        for ((_, list) in rows.groupBy { it.code }) {
            val queue = ArrayDeque<Lot>()
            for (row in list) {
                if (row.side == Side.BUY) {
                    queue.addLast(Lot(cost = (row.amount + row.fee).toDouble(), left = row.qty))
                    continue
                }
                val perShare = (row.amount - row.fee - row.tax).toDouble() / row.qty
                var sell = row.qty
                while (sell > 0 && queue.isNotEmpty()) {
                    val lot = queue.first()
                    val take = minOf(sell, lot.left)
                    lot.received += perShare * take
                    lot.left -= take
                    sell -= take
                    if (lot.left == 0L) {
                        queue.removeFirst()
                        if (lot.cost > 0) {
                            closed.getOrPut(row.date.substring(0, 7)) { ArrayList() }
                                .add(lot.cost to lot.received)
                        }
                    }
                }
            }
        }

        val first = YearMonth.parse((fromMonth ?: rows.first().date).substring(0, 7))
        val last = YearMonth.parse((throughMonth ?: rows.maxOf { it.date }).substring(0, 7))
        val out = ArrayList<MonthMargin>()
        var m = first
        while (m <= last) {
            val key = m.toString()
            val lots = closed[key].orEmpty()
            out.add(
                MonthMargin(
                    month = key,
                    trades = lots.size,
                    marginWon = round(lots.sumOf { it.second - it.first }).toLong(),
                    tradedWon = round(lots.sumOf { it.first }).toLong(),
                    avgTradePct = if (lots.isEmpty()) {
                        null
                    } else {
                        round(lots.sumOf { (it.second - it.first) / it.first * 100 } / lots.size * 100) / 100
                    },
                ),
            )
            m = m.plusMonths(1)
        }
        return out
    }
}
