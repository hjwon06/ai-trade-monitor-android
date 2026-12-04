package io.github.hjwon06.stockchart.chart

import android.graphics.Canvas
import android.graphics.Paint
import io.github.hjwon06.stockchart.core.Candle

/** 봉: 캔들(심지 · 몸통)과 아래 거래량 막대. */
internal class ChartBars(density: Float) {

    private val paint = Paint().apply {
        strokeWidth = density
        isAntiAlias = false
    }

    fun draw(canvas: Canvas, candles: List<Candle>, f: ChartFrame) {
        val from = f.from
        val to = f.to
        var maxVol = 1L
        for (i in from..to) if (candles[i].volume > maxVol) maxVol = candles[i].volume
        val volH = (f.volumeBottom - f.priceBottom) * 0.92f
        val volScale = volH / maxVol

        val half = Math.max(f.barW * 0.35f, 0.5f)
        for (i in from..to) {
            val c = candles[i]
            val up = c.close >= c.open
            val cx = f.x(i)
            paint.color = if (up) ChartColors.UP else ChartColors.DOWN
            canvas.drawLine(cx, f.y(c.high), cx, f.y(c.low), paint)
            val yO = f.y(c.open)
            val yC = f.y(c.close)
            var top = Math.min(yO, yC)
            var bottom = Math.max(yO, yC)
            if (bottom - top < 1f) {
                top = (top + bottom) / 2f - 0.5f
                bottom = top + 1f
            }
            canvas.drawRect(cx - half, top, cx + half, bottom, paint)

            paint.color = if (up) ChartColors.UP_VOL else ChartColors.DOWN_VOL
            val vTop = f.volumeBottom - c.volume * volScale
            canvas.drawRect(cx - half, Math.min(vTop, f.volumeBottom - 1f), cx + half, f.volumeBottom, paint)
        }
    }
}
