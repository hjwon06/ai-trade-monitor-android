package io.github.hjwon06.stockchart.chart

/**
 * 한 프레임을 그릴 때 모든 그리기 조각이 같이 보는 좌표 값. [ChartView] 가 onDraw 첫머리에서 채우고,
 * 조각들은 읽기만 한다. 객체가 아니라 숫자 칸이라 그리는 중에 새로 만들 것이 없다.
 */
internal class ChartFrame {
    var width = 0f
    var plotRight = 0f
    var priceBottom = 0f
    var volumeBottom = 0f

    /** 맨 왼쪽 봉 번호(소수 가능) · 화면에 들어오는 봉 수 · 봉 하나의 폭(px). */
    var first = 0f
    var count = 0f
    var barW = 0f

    /** 이번 프레임에 그리는 봉 범위(양끝 포함). */
    var from = 0
    var to = 0

    /** 가격 → y 환산: y = (hi - 가격) * yScale. */
    var lo = 0f
    var hi = 0f
    var yScale = 1f

    fun x(index: Int): Float = (index - first + 0.5f) * barW

    fun y(price: Long): Float = (hi - price) * yScale

    fun y(price: Float): Float = (hi - price) * yScale
}
