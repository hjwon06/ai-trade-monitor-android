package io.github.hjwon06.stockchart

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import io.github.hjwon06.stockchart.chart.ChartActivity
import io.github.hjwon06.stockchart.core.PriceFormat
import io.github.hjwon06.stockchart.core.ledger.Episode
import io.github.hjwon06.stockchart.core.ledger.Episodes
import io.github.hjwon06.stockchart.core.ledger.LastRow
import io.github.hjwon06.stockchart.core.ledger.Side
import io.github.hjwon06.stockchart.core.ledger.StockRow
import io.github.hjwon06.stockchart.core.ledger.StockSummaries
import io.github.hjwon06.stockchart.core.ledger.StockSummary as LedgerStock

/**
 * 종목 탭. 위 칩으로 장부 하나를 고르면 그 장부가 거래한 종목만 보인다(기본 AI).
 * 종목 줄 · 순서 · 마지막 행은 [StockSummaries] 가, 장부별 매매 수 · 손익은 [Episodes] 가 낸 그대로 쓴다.
 */
class StockListScreen(private val context: Context, root: View) {

    private val chips: Map<String, TextView> = mapOf(
        "ai" to root.findViewById(R.id.chip_ai),
        "team" to root.findViewById(R.id.chip_team),
        "rules" to root.findViewById(R.id.chip_rules),
        "ma_rule" to root.findViewById(R.id.chip_ma_rule),
    )
    private val list: ViewGroup = root.findViewById(R.id.stock_list)
    private val empty: View = root.findViewById(R.id.stock_empty)

    private var book = "ai"
    private var stocks: List<LedgerStock> = emptyList()
    private var episodes: List<Episode> = emptyList()

    init {
        chips.forEach { (name, v) ->
            v.setOnClickListener {
                book = name
                render()
            }
        }
    }

    fun bind(ledger: LedgerData) {
        episodes = Episodes.build(ledger.trades.entries)
        stocks = StockSummaries.build(ledger.trades, episodes, ledger.holdings)
        render()
    }

    private fun render() {
        chips.forEach { (name, v) ->
            val on = name == book
            v.setBackgroundResource(if (on) R.drawable.bg_chip_on else R.drawable.bg_chip_off)
            v.setTextColor(ContextCompat.getColor(context, if (on) R.color.surface else R.color.text_primary))
            v.setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
            v.isSelected = on
        }
        val rows = StockSummaries.forBook(stocks, book)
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
            context.startActivity(Intent(context, ChartActivity::class.java).putExtra(ChartActivity.EXTRA_CODE, s.code))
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
}
