package io.github.hjwon06.stockchart.core

import io.github.hjwon06.stockchart.core.ledger.Side
import io.github.hjwon06.stockchart.core.ledger.TradeMarker

/**
 * 차트 표식 누르기 판정. 안드로이드 의존 없음.
 * 봉 가운데 x = [originX] + (candleIndex − first + 0.5) × barWidth. 같은 봉에 매수 · 매도가 둘 다 있으면
 * 매수는 왼쪽, 매도는 오른쪽으로 shiftPx 비켜 있다고 본다 — 그리는 쪽도 [xOf] 로 같은 x 를 쓴다.
 */
object MarkerHit {
    const val RADIUS_DP = 24f

    /**
     * 가장 가까운 표식. 거리 [radiusPx] 이하(경계 포함)만 치고, 없으면 null.
     * 보이는 구간 [originX] .. [originX] + [count] × [barWidth] 밖의 봉에 있는 표식은 뺀다.
     * 거리가 같으면 [markers] 앞쪽. 새 객체를 만들지 않는다.
     */
    fun nearest(
        markers: List<TradeMarker>,
        first: Float,
        count: Float,
        barWidth: Float,
        touchX: Float,
        radiusPx: Float,
        originX: Float = 0f,
        shiftPx: Float = 0f,
    ): TradeMarker? {
        var best = -1
        var bestDist = Float.MAX_VALUE
        for (i in markers.indices) {
            val center = centerX(markers[i], first, barWidth, originX)
            if (center < originX || center > originX + count * barWidth) continue
            val d = Math.abs(xOf(markers, i, first, barWidth, originX, shiftPx) - touchX)
            if (d <= radiusPx && d < bestDist) {
                best = i
                bestDist = d
            }
        }
        return if (best < 0) null else markers[best]
    }

    /** [markers] 의 [pos] 번째 표식을 그릴 x(같은 봉 반대쪽 표식과 비켜 선 값). */
    fun xOf(markers: List<TradeMarker>, pos: Int, first: Float, barWidth: Float, originX: Float, shiftPx: Float): Float {
        val m = markers[pos]
        return centerX(m, first, barWidth, originX) + shiftDir(markers, pos) * shiftPx
    }

    private fun centerX(m: TradeMarker, first: Float, barWidth: Float, originX: Float): Float =
        originX + (m.candleIndex - first + 0.5f) * barWidth

    /** 같은 봉에 반대쪽 표식이 있으면 매수 −1 · 매도 +1, 없으면 0. [markers] 는 candleIndex 순. */
    private fun shiftDir(markers: List<TradeMarker>, pos: Int): Int {
        val m = markers[pos]
        val prev = if (pos > 0) markers[pos - 1] else null
        val next = if (pos < markers.size - 1) markers[pos + 1] else null
        val other = (prev != null && prev.candleIndex == m.candleIndex && prev.side != m.side) ||
            (next != null && next.candleIndex == m.candleIndex && next.side != m.side)
        return if (!other) 0 else if (m.side == Side.BUY) -1 else 1
    }
}
