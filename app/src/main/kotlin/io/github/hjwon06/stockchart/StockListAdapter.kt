package io.github.hjwon06.stockchart

import android.content.Context
import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import io.github.hjwon06.stockchart.chart.ChartActivity
import io.github.hjwon06.stockchart.core.PriceFormat
import io.github.hjwon06.stockchart.core.ledger.Holding
import io.github.hjwon06.stockchart.core.ledger.LastRow
import io.github.hjwon06.stockchart.core.ledger.Side
import io.github.hjwon06.stockchart.core.ledger.StockRow

/** 종목 탭 줄 넷: 보유 머리 · 보유 카드 · 끝난 종목 머리 · 종목 줄. */
sealed interface StockListItem {
    data class HoldingHead(val count: Int) : StockListItem
    data class Held(val holding: Holding, val openDate: String?) : StockListItem
    data class ClosedHead(val empty: Boolean) : StockListItem
    data class Stock(val row: StockRow) : StockListItem
}

/** 종목 탭 목록. 줄 모양은 item_stock_head · item_holding · item_stock, 누르면 그 종목 차트. */
class StockListAdapter(private val items: List<StockListItem>) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    override fun getItemCount(): Int = items.size

    override fun getItemViewType(position: Int): Int = when (items[position]) {
        is StockListItem.HoldingHead -> TYPE_HOLDING_HEAD
        is StockListItem.Held -> TYPE_HOLDING
        is StockListItem.ClosedHead -> TYPE_CLOSED_HEAD
        is StockListItem.Stock -> TYPE_STOCK
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_HOLDING -> Plain(inflater.inflate(R.layout.item_holding, parent, false))
            TYPE_STOCK -> StockHolder(inflater.inflate(R.layout.item_stock, parent, false))
            TYPE_HOLDING_HEAD, TYPE_CLOSED_HEAD -> HeadHolder(inflater.inflate(R.layout.item_stock_head, parent, false))
            else -> error("unknown viewType $viewType")
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is StockListItem.HoldingHead -> (holder as HeadHolder).bind(
                holder.itemView.context.getString(R.string.stocks_held_head, item.count),
                if (item.count == 0) R.string.holdings_empty else null,
                topGapDp = 0,
            )
            is StockListItem.ClosedHead -> (holder as HeadHolder).bind(
                holder.itemView.context.getString(R.string.stocks_closed_head),
                if (item.empty) R.string.stocks_empty else null,
                topGapDp = CLOSED_HEAD_GAP_DP,
            )
            is StockListItem.Held -> HoldingCard.bind(holder.itemView, item.holding, item.openDate)
            is StockListItem.Stock -> (holder as StockHolder).bind(item.row)
        }
    }

    private class Plain(view: View) : RecyclerView.ViewHolder(view)

    private class HeadHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val head: TextView = view.findViewById(R.id.stock_head_text)
        private val note: TextView = view.findViewById(R.id.stock_head_note)

        fun bind(text: String, noteRes: Int?, topGapDp: Int) {
            head.text = text
            if (noteRes == null) {
                note.visibility = View.GONE
            } else {
                note.setText(noteRes)
                note.visibility = View.VISIBLE
            }
            val gap = (topGapDp * itemView.resources.displayMetrics.density).toInt()
            itemView.setPadding(itemView.paddingLeft, gap, itemView.paddingRight, itemView.paddingBottom)
        }
    }

    private class StockHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val name: TextView = view.findViewById(R.id.stock_name)
        private val code: TextView = view.findViewById(R.id.stock_code)
        private val held: View = view.findViewById(R.id.stock_held)
        private val pnl: TextView = view.findViewById(R.id.stock_pnl)
        private val counts: TextView = view.findViewById(R.id.stock_counts)
        private val last: TextView = view.findViewById(R.id.stock_last)

        fun bind(s: StockRow) {
            val context = itemView.context
            val st = s.stats
            name.text = s.name
            code.text = s.code
            held.visibility = if (st.held) View.VISIBLE else View.GONE
            pnl.text = PriceFormat.signedWon(st.realizedPnl) + "원"
            pnl.setTextColor(
                ContextCompat.getColor(
                    context,
                    when {
                        st.realizedPnl > 0 -> R.color.price_up
                        st.realizedPnl < 0 -> R.color.price_down
                        else -> R.color.text_secondary
                    },
                ),
            )
            counts.text = context.getString(R.string.stock_counts, st.closed, st.wins, st.losses)
            last.text = lastLine(context, st.last)
            itemView.setOnClickListener {
                context.startActivity(
                    Intent(context, ChartActivity::class.java)
                        .putExtra(ChartActivity.EXTRA_CODE, s.code)
                        .putExtra(ChartActivity.EXTRA_DATE, st.last.date),
                )
            }
        }

        /** '12.03 매도 · 절반 익절' — 산 행은 사유 없이 '12.03 매수'. */
        private fun lastLine(context: Context, last: LastRow): String {
            val date = last.date.drop(5).replace('-', '.')
            val side = context.getString(if (last.side == Side.BUY) R.string.side_buy else R.string.side_sell)
            val why = if (last.side == Side.SELL) SourceLabels.of(last.source) else ""
            return if (why.isEmpty()) "$date $side" else "$date $side · $why"
        }
    }

    private companion object {
        const val TYPE_HOLDING_HEAD = 0
        const val TYPE_HOLDING = 1
        const val TYPE_CLOSED_HEAD = 2
        const val TYPE_STOCK = 3
        const val CLOSED_HEAD_GAP_DP = 24
    }
}
