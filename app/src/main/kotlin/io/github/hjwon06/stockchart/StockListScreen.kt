package io.github.hjwon06.stockchart

import android.content.Context
import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import io.github.hjwon06.stockchart.chart.ChartActivity
import io.github.hjwon06.stockchart.core.PriceFormat
import io.github.hjwon06.stockchart.core.ledger.AccountBoard
import io.github.hjwon06.stockchart.core.ledger.Episodes
import io.github.hjwon06.stockchart.core.ledger.LastRow
import io.github.hjwon06.stockchart.core.ledger.Side
import io.github.hjwon06.stockchart.core.ledger.StockRow
import io.github.hjwon06.stockchart.core.ledger.StockSummaries

/**
 * 종목 탭(AI 장부 하나만). 위 '보유 중 N종목'은 보유 카드([HoldingCard]), 아래 '끝난 종목'은 AI 가 거래한 종목마다 한 줄.
 * 종목 줄 · 순서 · 마지막 행은 [StockSummaries] 가, 끝난 매매 수 · 손익은 [Episodes] 가 낸 그대로 쓴다.
 * 줄 · 카드를 누르면 그 종목 AI 마지막 매매일의 차트.
 */
class StockListScreen(private val context: Context, root: View) {

    private val holdingHead: TextView = root.findViewById(R.id.holding_head)
    private val holdingList: ViewGroup = root.findViewById(R.id.holding_list)
    private val holdingEmpty: View = root.findViewById(R.id.holding_empty)
    private val list: ViewGroup = root.findViewById(R.id.stock_list)
    private val empty: View = root.findViewById(R.id.stock_empty)

    fun bind(ledger: LedgerData) {
        val episodes = Episodes.build(ledger.trades.entries)
        val rows = StockSummaries.forBook(StockSummaries.build(ledger.trades, episodes, ledger.holdings), BOOK)

        val held = ledger.holdings.items
        holdingHead.text = context.getString(R.string.stocks_held_head, held.size)
        holdingList.removeAllViews()
        holdingEmpty.visibility = if (held.isEmpty()) View.VISIBLE else View.GONE
        val lastDate = rows.associate { it.code to it.stats.last.date }
        held.forEach { h -> holdingList.addView(HoldingCard.create(context, holdingList, h, lastDate[h.code])) }

        list.removeAllViews()
        empty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
        rows.forEach { list.addView(card(it)) }
    }

    private fun card(s: StockRow): View {
        val card = LayoutInflater.from(context).inflate(R.layout.item_stock, list, false)
        val st = s.stats
        val pnl = st.realizedPnl
        card.findViewById<TextView>(R.id.stock_name).text = s.name
        card.findViewById<TextView>(R.id.stock_code).text = s.code
        card.findViewById<View>(R.id.stock_held).visibility = if (st.held) View.VISIBLE else View.GONE
        card.findViewById<TextView>(R.id.stock_pnl).apply {
            text = PriceFormat.signedWon(pnl) + "원"
            setTextColor(
                ContextCompat.getColor(
                    context,
                    when {
                        pnl > 0 -> R.color.price_up
                        pnl < 0 -> R.color.price_down
                        else -> R.color.text_secondary
                    },
                ),
            )
        }
        card.findViewById<TextView>(R.id.stock_counts).text =
            context.getString(R.string.stock_counts, st.closed, st.wins, st.losses)
        card.findViewById<TextView>(R.id.stock_last).text = lastLine(st.last)
        card.setOnClickListener {
            context.startActivity(
                Intent(context, ChartActivity::class.java)
                    .putExtra(ChartActivity.EXTRA_CODE, s.code)
                    .putExtra(ChartActivity.EXTRA_DATE, st.last.date),
            )
        }
        return card
    }

    /** '12.03 매도 · 절반 익절' — 산 행은 사유 없이 '12.03 매수'. */
    private fun lastLine(last: LastRow): String {
        val date = last.date.drop(5).replace('-', '.')
        val side = context.getString(if (last.side == Side.BUY) R.string.side_buy else R.string.side_sell)
        val why = if (last.side == Side.SELL) SourceLabels.of(last.source) else ""
        return if (why.isEmpty()) "$date $side" else "$date $side · $why"
    }

    private companion object {
        const val BOOK = AccountBoard.AI_BOOK
    }
}
