package io.github.hjwon06.stockchart.chart

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import io.github.hjwon06.stockchart.core.Candle
import io.github.hjwon06.stockchart.core.ledger.Side
import io.github.hjwon06.stockchart.core.ledger.TradeMarker

/**
 * 차트 위에 겹쳐 그리는 AI 매매 표식. 매수 ▲ 는 저가 아래, 매도 ▼ 는 고가 위.
 * [ChartView] 가 onDraw 끝에서 [draw] 를 부른다 — 보이는 봉 범위의 표식만 그리고, 여기서도 객체를 만들지 않는다
 * (Paint · Path 는 미리 두고 숫자만 오간다).
 */
class MarkerLayer(density: Float) {

    /** candleIndex 순으로 정렬돼 있다고 본다(TradeMarkers.build 가 그렇게 낸다). */
    var markers: List<TradeMarker> = emptyList()
    var selected: TradeMarker? = null
    var visible = true

    /** 재생 중 커서 봉 번호. 이 번호보다 뒤 표식은 그리지 않는다. 재생이 아니면 끝까지(기본). */
    var cursorIndex = Int.MAX_VALUE

    private val size = SIZE_DP * density
    private val gap = GAP_DP * density

    /** 같은 봉 매수 · 매도가 좌우로 비키는 폭. 탭 판정([io.github.hjwon06.stockchart.core.MarkerHit])도 같은 값을 쓴다. */
    val shiftPx = size * 0.4f

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = RING
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()

    /** [from]..[to] 는 ChartView 가 이번 프레임에 그리는 봉 범위, [hi] · [yScale] 은 가격 → y 환산. */
    fun draw(canvas: Canvas, candles: List<Candle>, from: Int, to: Int, first: Float, barW: Float, hi: Float, yScale: Float) {
        if (!visible) return
        val list = markers
        for (j in list.indices) {
            val m = list[j]
            val i = m.candleIndex
            if (i < from) continue
            if (i > to || i > cursorIndex) break
            if (i >= candles.size) break
            val c = candles[i]
            val buy = m.side == Side.BUY
            // 같은 봉에 매수 · 매도가 함께 있으면 좌우로 비켜서 겹치지 않게 한다
            val cx = (i - first + 0.5f) * barW + sideShift(j, buy)
            val tip: Float
            val base: Float
            if (buy) {
                tip = (hi - c.low) * yScale + gap
                base = tip + size
            } else {
                tip = (hi - c.high) * yScale - gap
                base = tip - size
            }
            path.reset()
            path.moveTo(cx, tip)
            path.lineTo(cx - size * 0.6f, base)
            path.lineTo(cx + size * 0.6f, base)
            path.close()
            fill.color = if (buy) BUY else SELL
            canvas.drawPath(path, fill)
            if (m === selected) canvas.drawPath(path, ring)
        }
    }

    private fun sideShift(j: Int, buy: Boolean): Float {
        val m = markers[j]
        val twin = (j > 0 && markers[j - 1].candleIndex == m.candleIndex && markers[j - 1].side != m.side) ||
            (j < markers.size - 1 && markers[j + 1].candleIndex == m.candleIndex && markers[j + 1].side != m.side)
        if (!twin) return 0f
        return if (buy) -shiftPx else shiftPx
    }

    private companion object {
        const val SIZE_DP = 9f
        const val GAP_DP = 3f
        val BUY = Color.parseColor("#C0392B")
        val SELL = Color.parseColor("#2563EB")
        val RING = Color.parseColor("#111827")
    }
}
