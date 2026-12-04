package io.github.hjwon06.stockchart

import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

/**
 * 아래 탭 3개(계좌 · 종목 · 일지)와 화면 자리. 장부는 [LedgerRepository] 가 한 번 읽어 둔 것을 쓴다.
 * 계좌 탭은 [AccountScreen], 종목 탭(보유 중 + 끝난 종목)은 [StockListScreen], 일지 탭은 [JournalListScreen] 이 그린다.
 */
class MainActivity : AppCompatActivity() {

    private enum class Tab(val extra: String) {
        ACCOUNT("account"), STOCKS("stocks"), JOURNAL("journal")
    }

    private lateinit var status: TextView
    private lateinit var accountScreen: View
    private lateinit var account: AccountScreen
    private lateinit var stocksScreen: View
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
        accountScreen = findViewById(R.id.screen_account)
        account = AccountScreen(this, accountScreen)
        stocksScreen = findViewById(R.id.screen_stocks)
        journalScreen = findViewById(R.id.screen_journal)
        stockList = StockListScreen(this, stocksScreen)
        journalList = JournalListScreen(this, journalScreen)
        tabViews = mapOf(
            Tab.ACCOUNT to findViewById(R.id.tab_account),
            Tab.STOCKS to findViewById(R.id.tab_stocks),
            Tab.JOURNAL to findViewById(R.id.tab_journal),
        )
        tabViews.forEach { (t, v) -> v.setOnClickListener { select(t) } }

        // CI 캡처가 extra tab 으로 바로 연다. 옛 값 holdings 는 종목 탭, 모르는 값은 계좌 탭.
        tab = savedInstanceState?.getString(STATE_TAB)?.let(::tabOf)
            ?: intent.getStringExtra(EXTRA_TAB)?.let(::tabOf)
            ?: Tab.ACCOUNT
        paint()

        lifecycleScope.launch {
            val ledger = LedgerRepository(this@MainActivity).load().getOrElse {
                status.setText(R.string.load_ledger_failed)
                return@launch
            }
            account.bind(ledger)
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

    private fun tabOf(value: String): Tab? =
        if (value == LEGACY_HOLDINGS) Tab.STOCKS else Tab.values().firstOrNull { it.extra == value }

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
        journalScreen.visibility = if (loaded && tab == Tab.JOURNAL) View.VISIBLE else View.GONE
    }

    companion object {
        const val EXTRA_TAB = "tab"
        private const val STATE_TAB = "tab"
        private const val LEGACY_HOLDINGS = "holdings"
    }
}
