package io.github.hjwon06.stockchart.core

object MovingAverage {
    /**
     * 단순이동평균. 결과 길이 = [closes] 길이, 앞 `window - 1` 칸은 NaN.
     * 합계를 굴려서(들어오는 값 더하고 나가는 값 빼기) O(n).
     */
    fun sma(closes: LongArray, window: Int): DoubleArray {
        require(window >= 1) { "window 는 1 이상: $window" }
        val out = DoubleArray(closes.size) { Double.NaN }
        var sum = 0L
        for (i in closes.indices) {
            sum += closes[i]
            if (i >= window) sum -= closes[i - window]
            if (i >= window - 1) out[i] = sum.toDouble() / window
        }
        return out
    }
}
