package io.github.hjwon06.stockchart

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import io.github.hjwon06.stockchart.chart.ChartActivity
import io.github.hjwon06.stockchart.core.PriceFormat
import io.github.hjwon06.stockchart.core.ledger.Holding
import io.github.hjwon06.stockchart.core.ledger.Order
import io.github.hjwon06.stockchart.core.ledger.Session
import io.github.hjwon06.stockchart.core.ledger.Side
import io.github.hjwon06.stockchart.core.ledger.TodayBoard
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

/**
 * 아래 탭 2개(오늘 · 보유)와 화면 자리. 장부는 [LedgerRepository] 가 한 번 읽어 둔 것을 쓰고,
 * 숫자는 [TodayBoard] 가 낸 그대로 보여 준다(여기서 다시 계산하지 않는다).
 */
class MainActivity : AppCompatActivity() {

    private enum class Tab(val extra: String) {
        TODAY("today"), STOCKS("stocks"), HOLDINGS("holdings"), JOURNAL("journal")
    }

    private lateinit var status: TextView
    private lateinit var todayScreen: View
    private lateinit var stocksScreen: View
    private lateinit var holdingsScreen: View
    private lateinit var journalScreen: View
    private lateinit var stockList: StockListScreen
    private lateinit var journalList: JournalListScreen
    private lateinit var tabViews: Map<Tab, TextView>
    private var tab = Tab.TODAY
    private var loaded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        status = findViewById(R.id.status)
        todayScreen = findViewById(R.id.screen_today)
        stocksScreen = findViewById(R.id.screen_stocks)
        holdingsScreen = findViewById(R.id.screen_holdings)
        journalScreen = findViewById(R.id.screen_journal)
        stockList = StockListScreen(this, stocksScreen)
        journalList = JournalListScreen(this, journalScreen)
        tabViews = mapOf(
            Tab.TODAY to findViewById(R.id.tab_today),
            Tab.STOCKS to findViewById(R.id.tab_stocks),
            Tab.HOLDINGS to findViewById(R.id.tab_holdings),
            Tab.JOURNAL to findViewById(R.id.tab_journal),
        )
        tabViews.forEach { (t, v) -> v.setOnClickListener { select(t) } }

        // CI 캡처가 extra tab 으로 바로 연다. 모르는 값은 오늘 탭.
        tab = savedInstanceState?.getString(STATE_TAB)?.let(::tabOf)
            ?: intent.getStringExtra(EXTRA_TAB)?.let(::tabOf)
            ?: Tab.TODAY
        paint()

        lifecycleScope.launch {
            val ledger = LedgerRepository(this@MainActivity).load().getOrElse {
                status.setText(R.string.load_ledger_failed)
                return@launch
            }
            val board = ledger.board
            bindToday(board, ledger)
            bindHoldings(board, ledger)
            stockList.bind(ledger)
            journalList.bind(ledger)
            loaded = true
            paint()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_TAB, tab.extra)
    }

    private fun tabOf(value: String): Tab? = Tab.values().firstOrNull { it.extra == value }

    private fun select(t: Tab) {
        tab = t
        paint()
    }

    /** 고른 탭은 ink 글자 + 밑줄, 나머지는 보조색. 장부가 오기 전에는 상태 줄만 보인다. */
    private fun paint() {
        tabViews.forEach { (t, v) ->
            val on = t == tab
            v.setBackgroundResource(if (on) R.drawable.bg_tab_on else R.drawable.bg_tab_off)
            v.setTextColor(ContextCompat.getColor(this, if (on) R.color.text_primary else R.color.text_secondary))
            v.setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
            v.isSelected = on
        }
        status.visibility = if (loaded) View.GONE else View.VISIBLE
        todayScreen.visibility = if (loaded && tab == Tab.TODAY) View.VISIBLE else View.GONE
        stocksScreen.visibility = if (loaded && tab == Tab.STOCKS) View.VISIBLE else View.GONE
        holdingsScreen.visibility = if (loaded && tab == Tab.HOLDINGS) View.VISIBLE else View.GONE
        journalScreen.visibility = if (loaded && tab == Tab.JOURNAL) View.VISIBLE else View.GONE
    }

    // ---- 오늘 -------------------------------------------------------------------------------

    private fun bindToday(board: TodayBoard, ledger: LedgerData) {
        findViewById<TextView>(R.id.today_sub).text =
            getString(R.string.today_sub, shortDate(ledger.today.date))

        findViewById<TextView>(R.id.margin_value).apply {
            text = signedWon(board.marginWon)
            setTextColor(signColor(board.marginWon.toDouble()))
        }
        // 진행률 0~1 을 막대 두 칸의 무게로
        val p = board.progress.coerceIn(0.0, 1.0).toFloat()
        weight(R.id.margin_bar_fill, p)
        weight(R.id.margin_bar_rest, 1f - p)
        findViewById<TextView>(R.id.margin_target).text = getString(
            R.string.margin_target, PriceFormat.won(board.targetWon), PriceFormat.won(board.remainingWon),
        )
        findViewById<TextView>(R.id.margin_trades).text = board.avgTradePct?.let {
            getString(R.string.margin_trades, board.closedTrades, signedPct(it))
        } ?: getString(R.string.margin_trades_none, board.closedTrades)
        findViewById<TextView>(R.id.margin_others).text = getString(
            R.string.margin_others,
            board.otherBooks.joinToString(" · ") { "${it.label} ${signedWon(it.marginWon)}" },
        )

        bindRanking(board)
        bindSessions(board, ledger)

        val h = board.holdings
        findViewById<TextView>(R.id.holdings_card_title).text = getString(
            R.string.holdings_card, ledger.holdings.items.size, PriceFormat.won(h.evalWon), signedPct(h.pnlPct),
        )
        findViewById<TextView>(R.id.holdings_card_cash).text =
            getString(R.string.holdings_cash, PriceFormat.won(ledger.holdings.cash))
        findViewById<View>(R.id.holdings_card).setOnClickListener { select(Tab.HOLDINGS) }
    }

    private fun weight(id: Int, w: Float) {
        val v = findViewById<View>(id)
        v.layoutParams = (v.layoutParams as LinearLayout.LayoutParams).also { it.weight = w }
    }

    private fun bindRanking(board: TodayBoard) {
        val list = findViewById<ViewGroup>(R.id.rank_list)
        list.removeAllViews()
        val maxAbs = board.ranking.maxOfOrNull { abs(it.returnPct) } ?: 0.0
        board.ranking.forEachIndexed { i, s ->
            val row = LayoutInflater.from(this).inflate(R.layout.item_rank, list, false)
            row.findViewById<TextView>(R.id.rank_no).text = "${i + 1}"
            row.findViewById<TextView>(R.id.rank_name).text = s.label
            row.findViewById<TextView>(R.id.rank_start).text =
                getString(R.string.rank_start, shortDate(s.startDate))
            row.findViewById<TextView>(R.id.rank_pct).apply {
                text = signedPct(s.returnPct)
                setTextColor(signColor(s.returnPct))
            }
            row.findViewById<ReturnBar>(R.id.rank_bar).set(s.returnPct, maxAbs)
            list.addView(row)
        }
    }

    private fun bindSessions(board: TodayBoard, ledger: LedgerData) {
        val list = findViewById<ViewGroup>(R.id.session_list)
        list.removeAllViews()
        // 오더 줄은 AI 장부(실제 모의계좌)만. 가상 장부 이름이 아닌 strategy 는 강제 매도 주문이라 AI 장부 것이다.
        val virtual = ledger.books.strategies.map { it.name }.filter { it != AI_BOOK }.toSet()
        ledger.today.sessions.forEachIndexed { i, s ->
            val view = LayoutInflater.from(this).inflate(R.layout.item_session, list, false)
            val orders = s.orders.filter { it.strategy !in virtual }
            view.findViewById<TextView>(R.id.session_name).text = sessionName(s)
            view.findViewById<TextView>(R.id.session_funnel).text = getString(
                R.string.session_funnel,
                PriceFormat.won(s.candidates),
                PriceFormat.won(s.ai["BUY"] ?: 0L),
                s.rulePassed?.let { PriceFormat.won(it) } ?: "-",
                board.sessions[i].bought,
            )
            val box = view.findViewById<ViewGroup>(R.id.session_orders)
            if (orders.isEmpty()) {
                box.addView(
                    TextView(this).apply {
                        setText(R.string.session_no_orders)
                        textSize = 14f
                        setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                    },
                )
            }
            orders.forEach { box.addView(orderRow(box, it)) }
            list.addView(view)
        }
    }

    private fun orderRow(parent: ViewGroup, o: Order): View {
        val row = LayoutInflater.from(this).inflate(R.layout.item_order, parent, false)
        val buy = o.side == Side.BUY
        row.findViewById<TextView>(R.id.order_name).text = o.name
        row.findViewById<TextView>(R.id.order_side).apply {
            text = getString(R.string.order_line, getString(if (buy) R.string.side_buy else R.string.side_sell), o.qty)
            setTextColor(ContextCompat.getColor(context, if (buy) R.color.price_up else R.color.price_down))
        }
        row.findViewById<TextView>(R.id.order_reason).text = if (buy) "" else SourceLabels.of(o.source)
        return row
    }

    private fun sessionName(s: Session): String = when (s.session) {
        "am" -> getString(R.string.session_am)
        "pm" -> getString(R.string.session_pm)
        else -> s.session
    }

    // ---- 보유 -------------------------------------------------------------------------------

    private fun bindHoldings(board: TodayBoard, ledger: LedgerData) {
        val t = board.holdings
        findViewById<TextView>(R.id.total_pct).apply {
            text = signedPct(t.pnlPct)
            setTextColor(signColor(t.pnlWon.toDouble()))
        }
        findViewById<TextView>(R.id.total_pnl).apply {
            text = getString(R.string.holdings_total_pnl, signedWon(t.pnlWon), signedPct(t.pnlPct))
            setTextColor(signColor(t.pnlWon.toDouble()))
        }
        findViewById<TextView>(R.id.total_buy).text = getString(R.string.holdings_total_buy, PriceFormat.won(t.buyWon))
        findViewById<TextView>(R.id.total_eval).text = getString(R.string.holdings_total_eval, PriceFormat.won(t.evalWon))
        findViewById<TextView>(R.id.total_cash).text =
            getString(R.string.holdings_cash, PriceFormat.won(ledger.holdings.cash))

        val list = findViewById<ViewGroup>(R.id.holding_list)
        list.removeAllViews()
        findViewById<View>(R.id.holding_empty).visibility =
            if (ledger.holdings.items.isEmpty()) View.VISIBLE else View.GONE
        ledger.holdings.items.forEach { h -> list.addView(holdingCard(list, h)) }
    }

    private fun holdingCard(parent: ViewGroup, h: Holding): View {
        val card = LayoutInflater.from(this).inflate(R.layout.item_holding, parent, false)
        card.findViewById<TextView>(R.id.hold_name).text = h.name
        card.findViewById<TextView>(R.id.hold_code).text = h.code
        card.findViewById<TextView>(R.id.hold_pnl).apply {
            text = signedPct(h.pnlPct)
            setTextColor(signColor(h.pnlPct))
        }
        card.findViewById<TextView>(R.id.hold_price).text = getString(
            R.string.holding_price, PriceFormat.won(h.avg), PriceFormat.won(h.price), h.qty,
        )
        card.findViewById<StopMeter>(R.id.hold_meter).set(h.stopPrice, h.avg, h.takeProfitPrice, h.price)
        card.findViewById<View>(R.id.hold_tp_done).visibility = if (h.takeProfitDone) View.VISIBLE else View.GONE
        card.findViewById<TextView>(R.id.hold_sell_by).text =
            getString(R.string.holding_sell_by, shortDate(h.sellBy), h.daysHeld)
        card.setOnClickListener {
            startActivity(Intent(this, ChartActivity::class.java).putExtra(ChartActivity.EXTRA_CODE, h.code))
        }
        return card
    }

    // ---- 표시 ------------------------------------------------------------------------------

    /** 오르면 빨강 · 내리면 파랑 · 0 은 회색. */
    private fun signColor(v: Double): Int = ContextCompat.getColor(
        this,
        when {
            v > 0 -> R.color.price_up
            v < 0 -> R.color.price_down
            else -> R.color.text_secondary
        },
    )

    private fun signedWon(v: Long): String = PriceFormat.signedWon(v) + "원"

    private fun signedPct(v: Double): String = String.format(Locale.US, "%+.2f%%", v).let {
        if (it == "+0.00%" || it == "-0.00%") "0.00%" else it
    }

    /** 2026-12-03 → 12.03 */
    private fun shortDate(date: String): String = date.drop(5).replace('-', '.')

    companion object {
        const val EXTRA_TAB = "tab"
        private const val STATE_TAB = "tab"
        private const val AI_BOOK = "ai"
    }
}
