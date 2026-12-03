package io.github.hjwon06.stockchart.core.ledger

/**
 * 장부 행 하나의 판단 = 같은 장부 · 종목 · 날짜 · (매수 → BUY, 매도 → SELL) 중 id 가 가장 큰 것.
 * 강제 청산 매도(take_profit · stop_loss · max_hold · watch_stop · breakeven · forced)에는 AI 판단이 없어 null.
 */
class DecisionLookup(decisions: List<Decision>) {
    private data class Key(val strategy: String, val code: String, val date: String, val action: Side)

    private val index: Map<Key, Decision> = HashMap<Key, Decision>().also { map ->
        for (d in decisions) {
            val key = Key(d.strategy, d.code, d.date, d.action)
            val prev = map[key]
            if (prev == null || d.id > prev.id) map[key] = d
        }
    }

    fun find(trade: Trade): Decision? {
        if (trade.side == Side.SELL && trade.source in FORCED_SOURCES) return null
        return index[Key(trade.strategy, trade.code, trade.date, trade.side)]
    }

    private companion object {
        /** 규칙이 판 매도(docs/LEDGER.md 강제 청산). AI 판단이 없다. */
        val FORCED_SOURCES = setOf("take_profit", "stop_loss", "max_hold", "watch_stop", "breakeven", "forced")
    }
}
