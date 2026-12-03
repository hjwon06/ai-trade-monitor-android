package io.github.hjwon06.stockchart.core

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MovingAverageTest {
    private val nan = Double.NaN

    private fun assertSame(expected: DoubleArray, actual: DoubleArray) {
        assertEquals(expected.size, actual.size)
        for (i in expected.indices) {
            if (expected[i].isNaN()) assertTrue(actual[i].isNaN(), "[$i] 는 NaN 이어야 한다: ${actual[i]}")
            else assertEquals(expected[i], actual[i], 1e-9, "[$i]")
        }
    }

    // 손계산: (1+2+3)/3=2, (2+3+4)/3=3, (3+4+5)/3=4
    @Test
    fun window3() = assertSame(doubleArrayOf(nan, nan, 2.0, 3.0, 4.0), MovingAverage.sma(longArrayOf(1, 2, 3, 4, 5), 3))

    // 손계산: (10+20)/2=15, (20+40)/2=30
    @Test
    fun window2() = assertSame(doubleArrayOf(nan, 15.0, 30.0), MovingAverage.sma(longArrayOf(10, 20, 40), 2))

    // 손계산: 창 1 이면 종가 그대로, NaN 없음
    @Test
    fun window1() = assertArrayEquals(doubleArrayOf(7.0, 9.0), MovingAverage.sma(longArrayOf(7, 9), 1), 0.0)

    @Test
    fun windowLongerThanInputIsAllNaN() =
        assertSame(doubleArrayOf(nan, nan), MovingAverage.sma(longArrayOf(1, 2), 5))
}
