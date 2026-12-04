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

/** [ChartGeometry.priceRangeInto] 가 값을 써 넣는 그릇. 그리기 경로에서 객체를 새로 만들지 않으려고 미리 둔다. */
class MutablePriceRange(var min: Double = 0.0, var max: Double = 1.0)

/** 차트 좌표 계산. 안드로이드 의존 없음. */
object ChartGeometry {
    const val MIN_COUNT = 20f
    const val MAX_COUNT = 300f
    const val PRICE_PAD = 0.06

    /** 눈금 간격의 가수 후보(1 · 2 · 5). */
    private val MANTISSAS = doubleArrayOf(1.0, 2.0, 5.0)

    /** count 는 20 ~ min(300, size), first 는 0 ~ size-count. size < 20 이면 전부 보인다. */
    fun clamp(vp: Viewport, size: Int): Viewport {
        val count = clampCount(vp.count, size)
        return Viewport(clampFirst(vp.first, count, size), count)
    }

    /** [clamp] 의 count 쪽. 객체 없이 숫자만 받고 돌려준다. */
    fun clampCount(count: Float, size: Int): Float {
        if (size <= 0) return MIN_COUNT
        if (size < MIN_COUNT) return size.toFloat()
        return count.coerceIn(MIN_COUNT, min(MAX_COUNT, size.toFloat()))
    }

    /** [clamp] 의 first 쪽. [count] 는 [clampCount] 를 거친 값이어야 한다. */
    fun clampFirst(first: Float, count: Float, size: Int): Float {
        if (size < MIN_COUNT) return 0f
        return first.coerceIn(0f, size - count)
    }

    /**
     * [factor] > 1 이면 확대(봉 수 감소). [focusRatio] 0~1 은 화면 가로 비율.
     * 확대 전후로 그 지점의 봉 번호가 같다(경계에서 clamp 가 밀어내는 경우는 제외).
     */
    fun zoom(vp: Viewport, factor: Float, focusRatio: Float, size: Int): Viewport {
        if (factor <= 0f || factor.isNaN()) return clamp(vp, size)
        val ratio = focusRatio.coerceIn(0f, 1f)
        val newCount = zoomCount(vp.count, factor)
        return clamp(Viewport(zoomFirst(vp.first, vp.count, newCount, ratio), newCount), size)
    }

    /** [zoom] 의 count 쪽. 확대 식은 이 두 함수가 유일하다 — 화면 쪽은 복사하지 말고 이걸 부른다(객체 없이 숫자만). */
    fun zoomCount(count: Float, factor: Float): Float = count / factor

    /** [zoom] 의 first 쪽. 포커스 지점([focusRatio] 0~1)의 봉 번호가 확대 전후로 같도록 맞춘다. clamp 전 값. */
    fun zoomFirst(first: Float, count: Float, newCount: Float, focusRatio: Float): Float =
        first + focusRatio * count - focusRatio * newCount

    /** [dxBars] 만큼 오른쪽(양수)으로 이동. 화면을 오른쪽으로 끌면 지난 봉이 보이므로 호출부가 부호를 정한다. */
    fun pan(vp: Viewport, dxBars: Float, size: Int): Viewport =
        clamp(Viewport(vp.first + dxBars, vp.count), size)

    /** [from]..[to] (양끝 포함, 범위 밖은 잘라냄) 봉의 최고·최저 + 위아래 6%. 봉이 없으면 0..1. */
    fun priceRange(candles: List<Candle>, from: Int, to: Int): PriceRange {
        val out = MutablePriceRange()
        priceRangeInto(candles, from, to, out)
        return PriceRange(out.min, out.max)
    }

    /** [priceRange] 와 같은 계산을 [out] 에 써 넣는다. 새 객체를 만들지 않는다. */
    fun priceRangeInto(candles: List<Candle>, from: Int, to: Int, out: MutablePriceRange) {
        val lo = max(from, 0)
        val hi = min(to, candles.size - 1)
        if (lo > hi) {
            out.min = 0.0
            out.max = 1.0
            return
        }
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
        out.min = mn - pad
        out.max = mx + pad
    }

    /** [min]..[max] 안의 눈금. 간격은 1 · 2 · 5 × 10^k, 개수는 대략 [n]. */
    fun niceTicks(min: Double, max: Double, n: Int = 4): DoubleArray {
        val step = niceStep(min, max, n)
        if (step.isNaN()) return DoubleArray(0)
        val start = ceil(min / step).toLong()
        val end = floor(max / step).toLong()
        if (end < start) return DoubleArray(0)
        return DoubleArray((end - start + 1).toInt()) { (start + it) * step }
    }

    /**
     * [niceTicks] 와 같은 눈금을 [out] 앞쪽에 써 넣고 개수를 돌려준다. 새 배열을 만들지 않는다.
     * [out] 이 모자라면 앞에서 [out] 길이만큼만 쓴다. 눈금이 없으면 0.
     */
    fun niceTicksInto(min: Double, max: Double, n: Int, out: DoubleArray): Int {
        val step = niceStep(min, max, n)
        if (step.isNaN()) return 0
        val start = ceil(min / step).toLong()
        val end = floor(max / step).toLong()
        if (end < start) return 0
        val count = minOf(end - start + 1, out.size.toLong()).toInt()
        for (i in 0 until count) out[i] = (start + i) * step
        return count
    }

    /**
     * 1 · 2 · 5 × 10^k 중 눈금 개수가 [n] 에 가장 가까운 간격. 같은 거리면 큰 간격(눈금이 적은 쪽).
     * 구간이 잘못됐으면 NaN. (올림으로 고르면 개수가 2개까지 줄 수 있어 개수를 직접 세어 고른다.)
     */
    private fun niceStep(min: Double, max: Double, n: Int): Double {
        if (!(max > min) || n <= 0 || min.isNaN() || max.isNaN()) return Double.NaN
        val decade = floor(log10((max - min) / n))
        var best = Double.NaN
        var bestGap = Long.MAX_VALUE
        // 목표 간격 주변 3자리 × 1 · 2 · 5. 작은 간격부터 보며 <= 로 비교해 같은 거리면 큰 쪽이 남는다.
        var k = decade - 1
        while (k <= decade + 1) {
            val base = 10.0.pow(k)
            for (m in MANTISSAS) {
                val step = base * m
                val count = floor(max / step) - ceil(min / step) + 1
                val gap = abs(count.toLong() - n)
                if (gap <= bestGap) {
                    bestGap = gap
                    best = step
                }
            }
            k += 1.0
        }
        return best
    }
}
