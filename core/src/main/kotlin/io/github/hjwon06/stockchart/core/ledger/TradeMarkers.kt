package io.github.hjwon06.stockchart.core.ledger

/**
 * 차트 표식 하나 — 같은 날 · 같은 장부 · 같은 쪽의 행을 합친 것.
 * [date] 는 장부 날짜(yyyy-MM-dd), [candleIndex] 는 넘겨받은 캔들 날짜 목록의 위치.
 */
data class TradeMarker(
    val strategy: String,
    val side: Side,
    val date: String,
    val candleIndex: Int,
    val qty: Long,
    val avgPrice: Double,
    val rowIds: List<Long>,
)

/** [droppedMarkers] · [droppedRows] 는 캔들에 없는 날이라 뺀 표식 · 행 개수. */
data class MarkerSet(
    val markers: List<TradeMarker>,
    val droppedMarkers: Int,
    val droppedRows: Int,
)

object TradeMarkers {
    /**
     * @param candleDates 캔들 날짜 yyyyMMdd (차트의 봉 순서 그대로)
     * @param books 표식을 낼 장부 집합
     */
    fun build(code: String, entries: List<Trade>, books: Set<String>, candleDates: List<String>): MarkerSet {
        val indexOf = HashMap<String, Int>()
        candleDates.forEachIndexed { i, d -> indexOf.putIfAbsent(d, i) }

        val groups = entries
            .filter { it.code == code && it.strategy in books && it.qty > 0 }
            .sortedBy { it.id }
            .groupBy { Triple(it.date, it.strategy, it.side) }

        val markers = ArrayList<TradeMarker>()
        var droppedMarkers = 0
        var droppedRows = 0
        for ((key, rows) in groups) {
            val (date, strategy, side) = key
            val idx = indexOf[date.replace("-", "")]
            if (idx == null) {
                droppedMarkers++
                droppedRows += rows.size
                continue
            }
            val qty = rows.sumOf { it.qty }
            markers.add(
                TradeMarker(
                    strategy = strategy,
                    side = side,
                    date = date,
                    candleIndex = idx,
                    qty = qty,
                    avgPrice = rows.sumOf { it.price.toDouble() * it.qty } / qty,
                    rowIds = rows.map { it.id },
                ),
            )
        }
        markers.sortWith(compareBy({ it.candleIndex }, { it.strategy }, { it.side }))
        return MarkerSet(markers, droppedMarkers, droppedRows)
    }
}
