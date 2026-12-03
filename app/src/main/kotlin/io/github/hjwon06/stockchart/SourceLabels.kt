package io.github.hjwon06.stockchart

/** 매도 행 · 주문의 source 를 화면 글자로. 오늘 판 · 종목 탭이 같이 쓴다. */
object SourceLabels {
    fun of(source: String?): String = when (source) {
        null -> ""
        "decision" -> "판단"
        "take_profit" -> "절반 익절"
        "stop_loss" -> "손절"
        "max_hold" -> "보유 기한"
        "watch_stop" -> "감시 손절"
        "breakeven" -> "본전 손절"
        "forced" -> "강제 매도"
        else -> source
    }
}
