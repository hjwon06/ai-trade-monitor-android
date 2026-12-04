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
import io.github.hjwon06.stockchart.core.ledger.Holding
import java.util.Locale

/**
 * 종목 탭 위쪽의 보유 카드 한 장. 평단 → 현재가 · 손절 ~ 익절 눈금자([StopMeter]) · 보유 기한.
 * 숫자는 holdings.json 값 그대로이고 글자로만 바꾼다. 누르면 그 종목 차트 — [openDate] 가 있으면 그날 표식을 골라 연다.
 */
object HoldingCard {

    fun create(context: Context, parent: ViewGroup, h: Holding, openDate: String?): View {
        val card = LayoutInflater.from(context).inflate(R.layout.item_holding, parent, false)
        card.findViewById<TextView>(R.id.hold_name).text = h.name
        card.findViewById<TextView>(R.id.hold_code).text = h.code
        card.findViewById<TextView>(R.id.hold_pnl).apply {
            text = signedPct(h.pnlPct)
            setTextColor(signColor(context, h.pnlPct))
        }
        card.findViewById<TextView>(R.id.hold_price).text = context.getString(
            R.string.holding_price, PriceFormat.won(h.avg), PriceFormat.won(h.price), h.qty,
        )
        card.findViewById<StopMeter>(R.id.hold_meter).set(h.stopPrice, h.avg, h.takeProfitPrice, h.price)
        card.findViewById<View>(R.id.hold_tp_done).visibility = if (h.takeProfitDone) View.VISIBLE else View.GONE
        card.findViewById<TextView>(R.id.hold_sell_by).text =
            context.getString(R.string.holding_sell_by, h.sellBy.drop(5).replace('-', '.'), h.daysHeld)
        card.setOnClickListener {
            val open = Intent(context, ChartActivity::class.java).putExtra(ChartActivity.EXTRA_CODE, h.code)
            if (openDate != null) open.putExtra(ChartActivity.EXTRA_DATE, openDate)
            context.startActivity(open)
        }
        return card
    }

    /** 오르면 빨강 · 내리면 파랑 · 0 은 회색. */
    private fun signColor(context: Context, v: Double): Int = ContextCompat.getColor(
        context,
        when {
            v > 0 -> R.color.price_up
            v < 0 -> R.color.price_down
            else -> R.color.text_secondary
        },
    )

    private fun signedPct(v: Double): String = String.format(Locale.US, "%+.2f%%", v).let {
        if (it == "+0.00%" || it == "-0.00%") "0.00%" else it
    }
}
