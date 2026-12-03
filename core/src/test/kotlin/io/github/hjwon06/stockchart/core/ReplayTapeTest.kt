package io.github.hjwon06.stockchart.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ReplayTapeTest {
    private val up = Candle("20260101", 100, 130, 90, 120, 400)
    private val down = Candle("20260102", 120, 125, 80, 90, 800)

    @Test
    fun upCandleGoesOpenLowHighClose() {
        val f = ReplayTape(listOf(up), 0).frames
        assertEquals(4, f.size)
        assertEquals(listOf(100L, 90L, 130L, 120L), f.map { it.partial.close })
        // 저가 단계에서 고가는 아직 시가, 고가 단계에서 비로소 130
        assertEquals(listOf(100L, 100L, 130L, 130L), f.map { it.partial.high })
        assertEquals(listOf(100L, 90L, 90L, 90L), f.map { it.partial.low })
    }

    @Test
    fun downCandleGoesOpenHighLowClose() {
        val f = ReplayTape(listOf(down), 0).frames
        assertEquals(listOf(120L, 125L, 80L, 90L), f.map { it.partial.close })
    }

    @Test
    fun flatCandleCountsAsUp() {
        val flat = Candle("20260103", 100, 110, 95, 100, 40)
        assertEquals(listOf(100L, 95L, 110L, 100L), ReplayTape(listOf(flat), 0).frames.map { it.partial.close })
    }

    @Test
    fun lastFrameIsOriginalCandle() {
        val tape = ReplayTape(listOf(up, down), 0)
        assertEquals(up, tape[3].partial)
        assertEquals(down, tape[7].partial)
    }

    @Test
    fun startsAtFromIndexAndKeepsIndex() {
        val tape = ReplayTape(listOf(up, down), 1)
        assertEquals(4, tape.size)
        assertEquals(listOf(1, 1, 1, 1), tape.frames.map { it.index })
        assertEquals(down.open, tape[0].partial.close)
    }

    @Test
    fun fromIndexAtEndIsEmpty() = assertEquals(0, ReplayTape(listOf(up), 1).size)

    @Test
    fun volumeGrowsToOriginal() {
        assertEquals(listOf(100L, 200L, 300L, 400L), ReplayTape(listOf(up), 0).frames.map { it.partial.volume })
    }
}
