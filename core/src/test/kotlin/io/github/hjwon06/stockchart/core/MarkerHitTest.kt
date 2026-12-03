package io.github.hjwon06.stockchart.core

import io.github.hjwon06.stockchart.core.ledger.Side
import io.github.hjwon06.stockchart.core.ledger.TradeMarker
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class MarkerHitTest {
    private fun m(index: Int, side: Side = Side.BUY, id: Long = index.toLong()) =
        TradeMarker("ai", side, "2026-10-01", index, 1, 100.0, listOf(id))

    // 보이는 봉 10..30, 봉 폭 10 → 봉 가운데 x = (index − 10 + 0.5) × 10. 15 → 55, 17 → 75, 20 → 105.
    private fun hit(markers: List<TradeMarker>, x: Float, shift: Float = 0f, origin: Float = 0f) =
        MarkerHit.nearest(markers, 10f, 20f, 10f, x, 24f, origin, shift)

    @Test
    fun insideRadiusHitsAndBoundaryIsInclusive() {
        val one = listOf(m(15))
        assertEquals(15, hit(one, 70f)!!.candleIndex) // 거리 15
        assertEquals(15, hit(one, 55f)!!.candleIndex) // 거리 0
        assertEquals(15, hit(one, 79f)!!.candleIndex) // 거리 24 = 반경
    }

    @Test
    fun outsideRadiusMisses() {
        val one = listOf(m(15))
        assertNull(hit(one, 80f)) // 거리 25
        assertNull(hit(one, 20f))
        assertNull(hit(emptyList(), 55f))
    }

    @Test
    fun betweenTwoMarkersPicksTheCloserOneAndTieGoesToTheEarlier() {
        val two = listOf(m(15), m(17)) // x 55 · 75
        assertEquals(15, hit(two, 62f)!!.candleIndex) // 7 vs 13
        assertEquals(17, hit(two, 66f)!!.candleIndex) // 11 vs 9
        assertEquals(15, hit(two, 65f)!!.candleIndex) // 10 vs 10 → 앞쪽
    }

    @Test
    fun offscreenMarkerIsNeverHitEvenWhenTouchIsNearItsX() {
        // 9번 봉 가운데는 x = −5(왼쪽 밖), 30번 봉은 x = 205(오른쪽 밖). 눌린 곳은 반경 안.
        assertNull(hit(listOf(m(9)), 5f))
        assertNull(hit(listOf(m(30)), 195f))
        // 화면 안 표식은 그대로 친다(29번 봉 x = 195).
        assertEquals(29, hit(listOf(m(29)), 190f)!!.candleIndex)
    }

    @Test
    fun originShiftsEverything() {
        val one = listOf(m(15)) // origin 40 → x 95
        assertEquals(15, hit(one, 100f, origin = 40f)!!.candleIndex)
        assertNull(hit(one, 55f, origin = 40f)) // origin 0 이면 맞던 자리
    }

    @Test
    fun buyAndSellOnSameBarSplitLeftAndRight() {
        val both = listOf(m(15, Side.BUY, 1), m(15, Side.SELL, 2)) // 55 − 8 = 47 · 55 + 8 = 63
        assertEquals(Side.BUY, hit(both, 50f, shift = 8f)!!.side)
        assertEquals(Side.SELL, hit(both, 62f, shift = 8f)!!.side)
        assertEquals(47f, MarkerHit.xOf(both, 0, 10f, 10f, 0f, 8f), 1e-6f)
        assertEquals(63f, MarkerHit.xOf(both, 1, 10f, 10f, 0f, 8f), 1e-6f)
        // 반대쪽이 없는 표식은 비켜 서지 않는다.
        assertEquals(55f, MarkerHit.xOf(listOf(m(15)), 0, 10f, 10f, 0f, 8f), 1e-6f)
    }
}
