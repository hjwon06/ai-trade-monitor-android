package io.github.hjwon06.stockchart.core

import io.github.hjwon06.stockchart.core.ledger.TradeMarker

/** 재생 커서까지의 표식만 거른다. 표식의 숫자는 장부 그대로 두고 개수만 자른다. */
object ReplayMarkers {
    /**
     * [markers] 는 candleIndex 오름차순(TradeMarkers.build 가 그렇게 낸다).
     * candleIndex <= [cursorIndex] 인 앞쪽 개수. 같은 봉의 표식은 그 봉이 재생되는 순간부터 보인다.
     */
    fun countUpTo(markers: List<TradeMarker>, cursorIndex: Int): Int {
        var lo = 0
        var hi = markers.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (markers[mid].candleIndex <= cursorIndex) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /** 앞쪽 [countUpTo] 개의 보기(복사 없음). 전부 들어가면 [markers] 그대로. */
    fun upTo(markers: List<TradeMarker>, cursorIndex: Int): List<TradeMarker> {
        val n = countUpTo(markers, cursorIndex)
        return if (n == markers.size) markers else markers.subList(0, n)
    }
}
