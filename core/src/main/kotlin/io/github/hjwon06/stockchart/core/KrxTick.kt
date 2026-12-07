package io.github.hjwon06.stockchart.core

/**
 * 한국거래소 호가 단위(2023-01-25 부터 코스피 · 코스닥 같음). 호가 단위 표는 여기에만 둔다.
 * 2,000 미만 1 · 5,000 미만 5 · 20,000 미만 10 · 50,000 미만 50 · 200,000 미만 100 · 500,000 미만 500 · 그 이상 1,000.
 * ETF 는 2,000 이상 5원이라 여기서 만든 값은 ETF 에도 있을 수 있는 값이다.
 * 단위는 위 구간으로 갈수록 앞 단위의 배수라, 경계에서 한 단 올라가도 그 값은 다음 단위로 나누어떨어진다.
 */
object KrxTick {
    /** [price] 가 속한 구간의 호가 단위. 1 미만은 1. */
    fun tick(price: Long): Long = when {
        price < 2_000L -> 1L
        price < 5_000L -> 5L
        price < 20_000L -> 10L
        price < 50_000L -> 50L
        price < 200_000L -> 100L
        price < 500_000L -> 500L
        else -> 1_000L
    }

    /** [x] 이하에서 가장 큰 '있을 수 있는 값'. 늘 1 이상. */
    fun floor(x: Double): Long {
        val p = maxOf(1L, Math.floor(x).toLong())
        return p - p % tick(p)
    }

    /** [x] 이상에서 가장 작은 '있을 수 있는 값'. 늘 1 이상. */
    fun ceil(x: Double): Long {
        val c = maxOf(1L, Math.ceil(x).toLong())
        val rest = c % tick(c)
        return if (rest == 0L) c else c + (tick(c) - rest)
    }

    /** [x] 에 가장 가까운 '있을 수 있는 값'(한가운데면 위). 늘 1 이상. */
    fun nearest(x: Double): Long {
        val f = floor(x)
        val c = ceil(x)
        return if (x - f >= c - x) c else f
    }
}
