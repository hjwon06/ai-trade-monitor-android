package io.github.hjwon06.stockchart.core.ledger

/** 한 장부가 한 종목에서 마지막으로 낸 행. [date] 는 yyyy-MM-dd, [source] 는 매수 옛 행에서 null. */
data class LastRow(val date: String, val side: Side, val source: String?)

/**
 * 한 장부 안에서의 한 종목. [rows] 는 장부 행 수, [closed] · [wins] · [realizedPnl] 은 닫힌 묶음만(열린 묶음은 안 센다),
 * [held] 는 지금 보유(holdings.json 은 AI 장부 하나라 그 장부에서만 true).
 */
data class BookStock(
    val rows: Int,
    val last: LastRow,
    val closed: Int,
    val wins: Int,
    val realizedPnl: Long,
    val held: Boolean,
) {
    val losses: Int get() = closed - wins
}

/** 종목 하나. [books] 는 그 종목을 거래한 장부만 키로 갖는다. [last] 는 모든 장부를 통틀어 마지막 행. */
data class StockSummary(
    val code: String,
    val name: String,
    val books: Map<String, BookStock>,
    val last: LastRow,
)

/** 종목 탭의 한 줄 — 고른 장부 기준. */
data class StockRow(val code: String, val name: String, val stats: BookStock)

object StockSummaries {
    /** 정렬: 마지막 행 날짜 내림차순, 같으면 코드 오름차순. */
    fun build(trades: TradeLog, episodes: List<Episode>, holdings: Holdings): List<StockSummary> {
        val heldCodes = holdings.items.map { it.code }.toSet()
        val holdingNames = holdings.items.associate { it.code to it.name }
        val closedBy = episodes.filter { it.closed }.groupBy { it.strategy to it.code }

        return trades.entries.groupBy { it.code }.map { (code, rows) ->
            val books = rows.groupBy { it.strategy }.mapValues { (book, bookRows) ->
                val closed = closedBy[book to code].orEmpty()
                BookStock(
                    rows = bookRows.size,
                    last = lastOf(bookRows),
                    closed = closed.size,
                    wins = closed.count { it.won },
                    realizedPnl = closed.sumOf { it.pnl },
                    held = book == holdings.book && code in heldCodes,
                )
            }
            StockSummary(
                code = code,
                name = trades.names[code] ?: holdingNames[code] ?: code,
                books = books,
                last = lastOf(rows),
            )
        }.sortedWith(compareByDescending<StockSummary> { it.last.date }.thenBy { it.code })
    }

    /** 그 장부가 거래한 종목만. 정렬은 그 장부의 마지막 행 날짜 내림차순, 같으면 코드. */
    fun forBook(all: List<StockSummary>, book: String): List<StockRow> =
        all.mapNotNull { s -> s.books[book]?.let { StockRow(s.code, s.name, it) } }
            .sortedWith(compareByDescending<StockRow> { it.stats.last.date }.thenBy { it.code })

    /** id 가 가장 큰 행 = 가장 나중에 일어난 행. */
    private fun lastOf(rows: List<Trade>): LastRow {
        val r = rows.maxBy { it.id }
        return LastRow(r.date, r.side, r.source)
    }
}
