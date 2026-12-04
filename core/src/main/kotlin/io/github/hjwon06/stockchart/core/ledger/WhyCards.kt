package io.github.hjwon06.stockchart.core.ledger

/** 행의 AI 판단. [evidenceTitles] 는 같은 글자를 하나로 줄인 근거 제목(처음 나온 순서). */
data class WhyDecision(
    val id: Long,
    val confidence: Double?,
    val reasons: List<String>,
    val evidenceTitles: List<String>,
)

/**
 * 행이 든 묶음의 결과. 닫혔으면 [pnl] · [returnPct] · [exit] 가 장부 값 그대로 들어가고,
 * 열려 있으면 [closed] 가 false 이고 나머지는 null('보유 중').
 */
data class WhyOutcome(val closed: Boolean, val pnl: Long?, val returnPct: Double?, val exit: String?)

/**
 * 표식 안의 장부 행 하나. [source] 글자는 화면이 정한다. [decision] 은 규칙 청산 매도 · 판단 없는 행에서 null.
 * [outcome] 이 null 이면 그 행이 어느 묶음에도 들지 않은 것(앞쪽이 잘린 기록의 매도 등).
 */
data class WhyRow(
    val tradeId: Long,
    val qty: Long,
    val price: Long,
    val source: String?,
    val decision: WhyDecision?,
    val outcome: WhyOutcome?,
)

data class WhyCard(
    val strategy: String,
    val code: String,
    val date: String,
    val side: Side,
    val qty: Long,
    val avgPrice: Double,
    val rows: List<WhyRow>,
)

object WhyCards {
    /**
     * [marker] 의 행(rowIds 순서)마다 판단과 묶음 결과를 붙인다. 숫자는 장부 · [Episode] 값 그대로, 다시 계산하지 않는다.
     * [trades] 에 없는 행 id 는 건너뛴다. 탭할 때 한 번 부르는 용도라 id 맵을 매번 만든다.
     */
    fun build(marker: TradeMarker, trades: List<Trade>, lookup: DecisionLookup, episodes: List<Episode>): WhyCard {
        val byId = HashMap<Long, Trade>()
        for (t in trades) byId[t.id] = t
        val picked = marker.rowIds.mapNotNull { byId[it] }
        val code = picked.firstOrNull()?.code ?: ""
        val sameBook = episodes.filter { it.strategy == marker.strategy && it.code == code }
        val rows = picked.map { t ->
            WhyRow(
                tradeId = t.id,
                qty = t.qty,
                price = t.price,
                source = t.source,
                decision = lookup.find(t)?.let(::decisionOf),
                outcome = sameBook.firstOrNull { ep -> ep.rows.any { it.id == t.id } }?.let(::outcomeOf),
            )
        }
        return WhyCard(marker.strategy, code, marker.date, marker.side, marker.qty, marker.avgPrice, rows)
    }

    private fun decisionOf(d: Decision) =
        WhyDecision(d.id, d.confidence, d.reasons, d.evidence.map { it.title }.distinct())

    private fun outcomeOf(ep: Episode) =
        if (ep.closed) WhyOutcome(true, ep.pnl, ep.returnPct, ep.exit) else WhyOutcome(false, null, null, null)
}
