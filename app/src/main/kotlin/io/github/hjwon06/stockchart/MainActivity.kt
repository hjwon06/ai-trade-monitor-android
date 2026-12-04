package io.github.hjwon06.stockchart

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import io.github.hjwon06.stockchart.chart.ChartActivity
import io.github.hjwon06.stockchart.core.PriceFormat
import io.github.hjwon06.stockchart.core.ledger.Holding
import io.github.hjwon06.stockchart.core.ledger.TodayBoard
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * 아래 탭 4개(계좌 · 종목 · 보유 · 일지)와 화면 자리. 장부는 [LedgerRepository] 가 한 번 읽어 둔 것을 쓴다.
 * 계좌 탭은 [AccountScreen] 이 그린다. 보유 탭은 다음 판에서 종목 탭으로 합친다.
 */
class MainActivity : AppCompatActivity() {

    private enum class Tab(val extra: String) {
        ACCOUNT("account"), STOCKS("stocks"), HOLDINGS("holdings"), JOURNAL("journal")
    }

    private lateinit var status: TextView
    private lateinit var accountScreen: View
    private lateinit var account: AccountScreen
    private lateinit var stocksScreen: View
    private lateinit var holdingsScreen: View
    private lateinit var journalScreen: View
    private lateinit var stockList: StockListScreen
    private lateinit var journalList: JournalListScreen
    private lateinit var tabViews: Map<Tab, TextView>
    private var tab = Tab.ACCOUNT
    private var loaded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        status = findViewById(R.id.status)
        // activity_main 은 이 판의 담당 밖이라 옛 오늘 자리(screen_today)를 계좌 화면으로 바꿔 끼운다.
        val oldToday = findViewById<View>(R.id.screen_today)
        val slot = oldToday.parent as ViewGroup
        val at = slot.indexOfChild(oldToday)
        slot.removeView(oldToday)
        accountScreen = LayoutInflater.from(this).inflate(R.layout.screen_account, slot, false)
        slot.addView(accountScreen, at)
        account = AccountScreen(this, accountScreen)
        findViewById<TextView>(R.id.tab_today).setText(R.string.tab_account)
        stocksScreen = findViewById(R.id.screen_stocks)
        holdingsScreen = findViewById(R.id.screen_holdings)
        journalScreen = findViewById(R.id.screen_journal)
        stockList = StockListScreen(this, stocksScreen)
        journalList = JournalListScreen(this, journalScreen)
        tabViews = mapOf(
            Tab.ACCOUNT to findViewById(R.id.tab_today),
            Tab.STOCKS to findViewById(R.id.tab_stocks),
            Tab.HOLDINGS to findViewById(R.id.tab_holdings),
            Tab.JOURNAL to findViewById(R.id.tab_journal),
        )
        tabViews.forEach { (t, v) -> v.setOnClickListener { select(t) } }

        // CI 캡처가 extra tab 으로 바로 연다. 모르는 값은 계좌 탭.
        tab = savedInstanceState?.getString(STATE_TAB)?.let(::tabOf)
            ?: intent.getStringExtra(EXTRA_TAB)?.let(::tabOf)
            ?: Tab.ACCOUNT
        paint()

        lifecycleScope.launch {
            val ledger = LedgerRepository(this@MainActivity).load().getOrElse {
                status.setText(R.string.load_ledger_failed)
                return@launch
            }
            val board = ledger.board
            account.bind(ledger)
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
        accountScreen.visibility = if (loaded && tab == Tab.ACCOUNT) View.VISIBLE else View.GONE
        stocksScreen.visibility = if (loaded && tab == Tab.STOCKS) View.VISIBLE else View.GONE
        holdingsScreen.visibility = if (loaded && tab == Tab.HOLDINGS) View.VISIBLE else View.GONE
        journalScreen.visibility = if (loaded && tab == Tab.JOURNAL) View.VISIBLE else View.GONE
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
    }
}
