package io.github.hjwon06.stockchart.core

import java.util.Locale

object PriceFormat {
    /** 195500 -> "195,500" */
    fun won(price: Long): String = String.format(Locale.US, "%,d", price)

    /** 2300 -> "+2,300", -500 -> "-500", 0 -> "0" */
    fun signedWon(change: Long): String = if (change > 0) "+${won(change)}" else won(change)

    /** pct(2300, 193200) -> "+1.19%". [base] 가 0 이하면 "0.00%". */
    fun pct(change: Long, base: Long): String {
        if (base <= 0) return "0.00%"
        val body = String.format(Locale.US, "%.2f", Math.abs(change) * 100.0 / base)
        return when {
            body == "0.00" -> "0.00%"
            change > 0 -> "+$body%"
            else -> "-$body%"
        }
    }
}
