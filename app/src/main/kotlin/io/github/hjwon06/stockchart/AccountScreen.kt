package io.github.hjwon06.stockchart

import android.content.Context
import android.content.Intent
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.graphics.Typeface
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import io.github.hjwon06.stockchart.chart.ChartActivity
import io.github.hjwon06.stockchart.core.PriceFormat
import io.github.hjwon06.stockchart.core.ledger.AccountBoard
import io.github.hjwon06.stockchart.core.ledger.RulePeriod
import io.github.hjwon06.stockchart.core.ledger.Side
import io.github.hjwon06.stockchart.core.ledger.Trade
import java.util.Locale
import kotlin.math.abs

/**
 * 계좌 탭(첫 탭). 위에서 아래로 한 줄 소개 → 평가금액 → 수익률 → 그래프 → (눈금 설명) → 세 칸 → 최근 AI 매매 → 월별 판 것 손익.
 * 숫자는 [AccountBoard] 가 낸 그대로 글자로만 바꾼다(여기서 다시 계산하지 않는다).
 */
class AccountScreen(private val context: Context, root: View) {

    private val equity: TextView = root.findViewById(R.id.account_equity)
    private val since: TextView = root.findViewById(R.id.account_since)
    private val graph: AccountGraphView = root.findViewById(R.id.account_graph)
    private val changeBox: View = root.findViewById(R.id.account_change_box)
    private val changeTitle: TextView = root.findViewById(R.id.account_change_title)
    private val changeDetail: TextView = root.findViewById(R.id.account_change_detail)
    private val cash: TextView = root.findViewById(R.id.account_cash)
    private val holdingCount: TextView = root.findViewById(R.id.account_holding_count)
    private val closed: TextView = root.findViewById(R.id.account_closed)
    private val wins: TextView = root.findViewById(R.id.account_wins)
    private val recent: View = root.findViewById(R.id.account_recent)
    private val recentLine: TextView = root.findViewById(R.id.account_recent_line)
    private val monthly: TextView = root.findViewById(R.id.account_monthly)

    private var board: AccountBoard? = null
    private var open = AccountGraphView.NONE

    init {
        graph.onPick = ::toggle
    }

    fun bind(ledger: LedgerData) {
        val b = ledger.account
        board = b
        open = AccountGraphView.NONE

        equity.text = context.getString(R.string.account_won, PriceFormat.won(b.equityWon))
        since.text = SpannableStringBuilder(
            context.getString(R.string.account_since, b.startDate.drop(5), startWon(b.startEquityWon)),
        ).apply {
            append(' ')
            val from = length
            append(signedPct(b.returnPct))
            setSpan(ForegroundColorSpan(signColor(b.returnPct)), from, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(StyleSpan(Typeface.BOLD), from, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

        graph.set(
            b.points,
            b.ticks,
            context.getString(R.string.account_ai_tail, signedPct(b.returnPct)),
            context.getString(R.string.account_market_tail, signedPct(b.marketReturnPct)),
        )
        graph.visibility = if (b.points.isEmpty()) View.GONE else View.VISIBLE
        changeBox.visibility = View.GONE

        cash.text = context.getString(R.string.account_won, PriceFormat.won(b.cashWon))
        holdingCount.text = b.holdingCount.toString()
        closed.text = b.closedTrades.toString()
        wins.text = context.getString(R.string.account_wins, b.wins)

        bindRecent(ledger)
        monthly.text = monthlyLine(b)
    }

    /** 눈금 · 시작점을 누르면 그날 설명을 열고, 같은 것을 또 누르면 닫는다. */
    private fun toggle(which: Int) {
        val b = board ?: return
        if (which == open) {
            open = AccountGraphView.NONE
            changeBox.visibility = View.GONE
        } else {
            val date: String
            val title: String
            val detail: List<String>
            val period: RulePeriod?
            if (which == AccountGraphView.START) {
                val s = b.startRule ?: return
                date = s.date; title = s.title; detail = s.detail; period = b.startPeriod
            } else {
                val t = b.ticks.getOrNull(which) ?: return
                date = t.date; title = t.title; detail = t.detail; period = t.period
            }
            open = which
            changeTitle.text = context.getString(R.string.account_change_title, date.drop(5), title)
            changeDetail.text = detailWithPeriod(detail, period)
            changeBox.visibility = View.VISIBLE
        }
        graph.select(open)
    }

    /** 설명 줄들 맨 아래에 '10-29 ~ 11-26 · 21거래일 · AI -16.27% · 시장 -17.97%' 한 줄. 숫자 색은 오름 빨강 · 내림 파랑. */
    private fun detailWithPeriod(detail: List<String>, p: RulePeriod?): CharSequence {
        val sb = SpannableStringBuilder(detail.joinToString("\n"))
        if (p == null) return sb
        if (sb.isNotEmpty()) sb.append('\n')
        sb.append(context.getString(R.string.account_period_head, p.startDate.drop(5), p.endDate.drop(5), p.days))
        sb.append(" · ")
        appendPct(sb, R.string.account_ai_tail, p.aiPct)
        // 그 기간 안에 시장 점이 없으면 시장 칸은 지어내지 않고 뺀다
        p.marketPct?.let {
            sb.append(" · ")
            appendPct(sb, R.string.account_market_tail, it)
        }
        return sb
    }

    private fun appendPct(sb: SpannableStringBuilder, tail: Int, pct: Double) {
        val num = signedPct(pct)
        val text = context.getString(tail, num)
        val from = sb.length + text.length - num.length
        sb.append(text)
        sb.setSpan(ForegroundColorSpan(signColor(pct)), from, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    private fun bindRecent(ledger: LedgerData) {
        val last: Trade? = ledger.trades.entries
            .filter { it.strategy == AccountBoard.AI_BOOK }
            .maxByOrNull { it.id }
        if (last == null) {
            recent.visibility = View.GONE
            return
        }
        recent.visibility = View.VISIBLE
        val side = context.getString(if (last.side == Side.BUY) R.string.side_buy else R.string.side_sell)
        val name = ledger.trades.names[last.code] ?: last.code
        recentLine.text = context.getString(R.string.account_recent_line, name, last.date.drop(5), side)
        recent.setOnClickListener {
            context.startActivity(
                Intent(context, ChartActivity::class.java)
                    .putExtra(ChartActivity.EXTRA_CODE, last.code)
                    .putExtra(ChartActivity.EXTRA_DATE, last.date),
            )
        }
    }

    /** '월별 판 것 손익 — 10월 −1,390,102원 · … (먼저 산 것부터 …)' — 달마다 금액 색. */
    private fun monthlyLine(b: AccountBoard): CharSequence {
        val sb = SpannableStringBuilder(context.getString(R.string.account_monthly_head)).append(" — ")
        b.months.forEachIndexed { i, m ->
            if (i > 0) sb.append(" · ")
            val month = m.month.drop(5).trimStart('0')
            val won = signedWon(m.marginWon)
            val text = context.getString(R.string.account_month_item, month, won)
            val from = sb.length + text.length - won.length
            sb.append(text)
            sb.setSpan(ForegroundColorSpan(signColor(m.marginWon.toDouble())), from, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return sb.append(" (").append(context.getString(R.string.account_monthly_foot)).append(')')
    }

    // ---- 글자 꼴 ----------------------------------------------------------------------------

    /** 10,000,000 → 1,000만원. 만원 단위로 딱 떨어지지 않으면 원 그대로. */
    private fun startWon(v: Long): String =
        if (v % 10_000L == 0L) {
            context.getString(R.string.account_won_man, PriceFormat.won(v / 10_000L))
        } else {
            context.getString(R.string.account_won, PriceFormat.won(v))
        }

    /** 오르면 빨강 · 내리면 파랑 · 0 은 회색. */
    private fun signColor(v: Double): Int = ContextCompat.getColor(
        context,
        when {
            v > 0 -> R.color.price_up
            v < 0 -> R.color.price_down
            else -> R.color.text_secondary
        },
    )

    private fun signedWon(v: Long): String = when {
        v > 0 -> "+" + PriceFormat.won(v)
        v < 0 -> MINUS + PriceFormat.won(abs(v))
        else -> "0"
    }.let { context.getString(R.string.account_won, it) }

    private fun signedPct(v: Double): String {
        val s = String.format(Locale.US, "%+.2f%%", v)
        return if (s == "+0.00%" || s == "-0.00%") "0.00%" else s.replace("-", MINUS)
    }

    private companion object {
        const val MINUS = "−"
    }
}
