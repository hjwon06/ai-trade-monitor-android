package io.github.hjwon06.stockchart.core

import io.github.hjwon06.stockchart.core.ledger.Holding
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HoldingLinesTest {
    private fun holding(qty: Long, tpDone: Boolean, avg: Long = 20_500, stop: Long = 19_000, tp: Long = 23_000) =
        Holding("005930", "삼성전자", qty, avg, 21_000, 2.4, 3, stop, "2026-12-10", tpDone, tp)

    @Test
    fun heldStockGetsThreeLinesInLedgerValues() {
        assertEquals(
            listOf(
                HoldingLine(HoldingLineKind.AVG, 20_500),
                HoldingLine(HoldingLineKind.STOP, 19_000),
                HoldingLine(HoldingLineKind.TAKE_PROFIT, 23_000),
            ),
            HoldingLines.of(holding(3, false)),
        )
    }

    @Test
    fun noTakeProfitLineOnceTaken() {
        val kinds = HoldingLines.of(holding(3, true)).map { it.kind }
        assertEquals(listOf(HoldingLineKind.AVG, HoldingLineKind.STOP), kinds)
    }

    @Test
    fun notHeldMeansNoLines() {
        assertTrue(HoldingLines.of(null).isEmpty())
        assertTrue(HoldingLines.of(holding(0, false)).isEmpty())
        // 값이 없는(0) 선은 긋지 않는다
        assertEquals(listOf(HoldingLineKind.AVG), HoldingLines.of(holding(3, false, stop = 0, tp = 0)).map { it.kind })
    }

    @Test
    fun spreadSeparatesOverlappingTagsAndKeepsInput() {
        val y = floatArrayOf(100f, 102f, 101f)
        TagLayout.spread(y, 3, IntArray(3), 20f, 0f, 400f)
        val sorted = y.sorted()
        for (i in 1 until 3) assertTrue(sorted[i] - sorted[i - 1] >= 20f - 1e-3f, "겹침 ${y.toList()}")
        // 이미 떨어져 있으면 그대로
        val far = floatArrayOf(50f, 200f, 350f)
        TagLayout.spread(far, 3, IntArray(3), 20f, 0f, 400f)
        assertEquals(listOf(50f, 200f, 350f), far.toList())
    }

    @Test
    fun spreadStaysInsideBounds() {
        val y = floatArrayOf(396f, 398f, 400f)
        TagLayout.spread(y, 3, IntArray(3), 20f, 0f, 400f)
        assertTrue(y.all { it in 0f..400f }, "범위 밖 ${y.toList()}")
        val sorted = y.sorted()
        for (i in 1 until 3) assertTrue(sorted[i] - sorted[i - 1] >= 20f - 1e-3f)
    }
}
