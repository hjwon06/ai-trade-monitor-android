package io.github.hjwon06.stockchart.core.ledger

/**
 * 표식 목록 안에서 지금 고른 것의 자리와 앞뒤 이웃.
 * [index] 는 고른 것의 위치, 고른 것이 없거나 목록에 없으면 -1 (그땐 [prev] · [next] 모두 null).
 * [prev] · [next] 가 null 이면 처음 · 끝이라 그 방향 단추를 끈다.
 */
data class TradeNavState(
    val index: Int,
    val prev: TradeMarker?,
    val next: TradeMarker?,
) {
    val hasPrev: Boolean get() = prev != null
    val hasNext: Boolean get() = next != null
}

object TradeNav {
    /** 가장 최근 매매 = 표식 순서 마지막. 비면 null. */
    fun latest(markers: List<TradeMarker>): TradeMarker? = markers.lastOrNull()

    /** 화면이 다시 만들어질 때 저장한 (날짜 · 쪽)으로 표식을 되찾는다. 같은 것이 여럿이면 첫 번째, 없으면 null. */
    fun find(markers: List<TradeMarker>, date: String, side: Side): TradeMarker? =
        markers.firstOrNull { it.date == date && it.side == side }

    /** [markers] 는 표식 순서 그대로. [selected] 는 값 동등(data class)으로 찾는다. */
    fun of(markers: List<TradeMarker>, selected: TradeMarker?): TradeNavState {
        val i = if (selected == null) -1 else markers.indexOf(selected)
        if (i < 0) return TradeNavState(-1, null, null)
        return TradeNavState(i, markers.getOrNull(i - 1), markers.getOrNull(i + 1))
    }
}
