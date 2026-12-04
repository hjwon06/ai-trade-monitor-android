package io.github.hjwon06.stockchart.chart

import android.graphics.Color

/** 차트 그리기 조각이 함께 쓰는 색. 오름 · 내림은 한국식(빨강 오름 · 파랑 내림). */
internal object ChartColors {
    val UP = Color.parseColor("#C0392B")
    val DOWN = Color.parseColor("#2563EB")
    val FLAT = Color.parseColor("#6B7280")
    val UP_VOL = (0x73 shl 24) or (0xC0392B)
    val DOWN_VOL = (0x73 shl 24) or (0x2563EB)
    val MA5 = Color.parseColor("#333A45")
    val MA20 = Color.parseColor("#9CA3AF")
    val GRID = Color.parseColor("#E5E7EB")
    val TICK_TEXT = Color.parseColor("#6B7280")
    val CROSS = Color.parseColor("#6B7280")
    val BOX_BG = Color.parseColor("#F2FFFFFF")
    val INFO_TEXT = Color.parseColor("#111827")

    // 보유선: 평단 · 손절 · 절반 익절
    val HOLD_AVG = Color.parseColor("#1A1A2E")
    val HOLD_STOP = Color.parseColor("#2563EB")
    val HOLD_TP = Color.parseColor("#C0392B")
}
