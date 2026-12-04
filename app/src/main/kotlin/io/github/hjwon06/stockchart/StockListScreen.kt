package io.github.hjwon06.stockchart

import android.content.Context
import android.view.View
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import io.github.hjwon06.stockchart.core.ledger.AccountBoard
import io.github.hjwon06.stockchart.core.ledger.Episodes
import io.github.hjwon06.stockchart.core.ledger.StockSummaries

/**
 * 종목 탭(AI 장부 하나만). 위 '보유 중 N종목'은 보유 카드([HoldingCard]), 아래 '끝난 종목'은 끝난 매매가 1건 이상인 종목마다 한 줄.
 * 종목 줄 · 순서 · 마지막 행은 [StockSummaries] 가, 끝난 매매 수 · 손익은 [Episodes] 가 낸 그대로 쓴다.
 * 줄 · 카드를 누르면 그 종목 AI 마지막 매매일의 차트. 그리기는 [StockListAdapter] 가 한다.
 */
class StockListScreen(context: Context, root: View) {

    private val list: RecyclerView = root.findViewById<RecyclerView>(R.id.stock_list).apply {
        layoutManager = LinearLayoutManager(context)
    }

    fun bind(ledger: LedgerData) {
        val episodes = Episodes.build(ledger.trades.entries)
        val rows = StockSummaries.forBook(StockSummaries.build(ledger.trades, episodes, ledger.holdings), BOOK)

        val held = ledger.holdings.items
        val lastDate = rows.associate { it.code to it.stats.last.date }
        // 판 적 없는 보유 종목은 '끝난 매매 0' 줄이 되므로 아래 목록에서 뺀다. 보유 카드가 눌렀을 때 열 날짜는 전체 행에서 찾는다.
        val closed = rows.filter { it.stats.closed >= 1 }

        val items = buildList {
            add(StockListItem.HoldingHead(held.size))
            held.forEach { add(StockListItem.Held(it, lastDate[it.code])) }
            add(StockListItem.ClosedHead(empty = closed.isEmpty()))
            closed.forEach { add(StockListItem.Stock(it)) }
        }
        list.adapter = StockListAdapter(items)
    }

    private companion object {
        const val BOOK = AccountBoard.AI_BOOK
    }
}
