package io.github.hjwon06.stockchart.core

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** 보이는 구간. [first] 는 맨 왼쪽 봉 번호(소수 가능), [count] 는 화면에 들어오는 봉 수. */
data class Viewport(val first: Float, val count: Float)

/** 가격 구간(위아래 여백 포함). */
data class PriceRange(val min: Double, val max: Double)

/** 차트 좌표 계산. 안드로이드 의존 없음. */
object ChartGeometry {
    const val MIN_COUNT = 20f
    const val MAX_COUNT = 300f
    const val PRICE_PAD = 0.06

    /** count 는 20 ~ min(300, size), first 는 0 ~ size-count. size < 20 이면 전부 보인다. */
    fun clamp(vp: Viewport, size: Int): Viewport {
        if (size <= 0) return Viewport(0f, MIN_COUNT)
        if (size < MIN_COUNT) return Viewport(0f, size.toFloat())
        val count = vp.count.coerceIn(MIN_COUNT, min(MAX_COUNT, size.toFloat()))
        val first = vp.first.coerceIn(0f, size - count)
        return Viewport(first, count)
    }

    /**
     * [factor] > 1 이면 확대(봉 수 감소). [focusRatio] 0~1 은 화면 가로 비율.
     * 확대 전후로 그 지점의 봉 번호가 같다(경계에서 clamp 가 밀어내는 경우는 제외).
     */
    fun zoom(vp: Viewport, factor: Float, focusRatio: Float, size: Int): Viewport {
        if (factor <= 0f || factor.isNaN()) return clamp(vp, size)
        val ratio = focusRatio.coerceIn(0f, 1f)
        val focusBar = vp.first + ratio * vp.count
        val newCount = vp.count / factor
        return clamp(Viewport(focusBar - ratio * newCount, newCount), size)
    }

    /** [dxBars] 만큼 오른쪽(양수)으로 이동. 화면을 오른쪽으로 끌면 지난 봉이 보이므로 호출부가 부호를 정한다. */
    fun pan(vp: Viewport, dxBars: Float, size: Int): Viewport =
        clamp(Viewport(vp.first + dxBars, vp.count), size)

    /** [from]..[to] (양끝 포함, 범위 밖은 잘라냄) 봉의 최고·최저 + 위아래 6%. 봉이 없으면 0..1. */
    fun priceRange(candles: List<Candle>, from: Int, to: Int): PriceRange {
        val lo = max(from, 0)
        val hi = min(to, candles.size - 1)
        if (lo > hi) return PriceRange(0.0, 1.0)
        var mn = Long.MAX_VALUE
        var mx = Long.MIN_VALUE
        for (i in lo..hi) {
            val c = candles[i]
            if (c.low < mn) mn = c.low
            if (c.high > mx) mx = c.high
        }
        val span = (mx - mn).toDouble()
        // 모든 봉이 한 가격이면 span 이 0 이라 여백도 0 이 된다 — 가격의 6% 를 대신 쓴다.
        val pad = if (span > 0.0) span * PRICE_PAD else max(abs(mx.toDouble()) * PRICE_PAD, 1.0)
        return PriceRange(mn - pad, mx + pad)
    }

    /** [min]..[max] 안의 눈금. 간격은 1 · 2 · 5 × 10^k, 개수는 대략 [n]. */
    fun niceTicks(min: Double, max: Double, n: Int = 4): DoubleArray {
        if (!(max > min) || n <= 0 || min.isNaN() || max.isNaN()) return DoubleArray(0)
        val raw = (max - min) / n
        val pow10 = 10.0.pow(floor(log10(raw)))
        val f = raw / pow10
        val step = pow10 * when {
            f <= 1.0 -> 1.0
            f <= 2.0 -> 2.0
            f <= 5.0 -> 5.0
            else -> 10.0
        }
        val start = ceil(min / step).toLong()
        val end = floor(max / step).toLong()
        if (end < start) return DoubleArray(0)
        return DoubleArray((end - start + 1).toInt()) { (start + it) * step }
    }
}
