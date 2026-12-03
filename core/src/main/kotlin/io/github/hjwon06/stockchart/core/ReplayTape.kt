package io.github.hjwon06.stockchart.core

/** [index] 번째 봉이 [partial] 모양까지 만들어진 순간. */
data class ReplayFrame(val index: Int, val partial: Candle)

/**
 * 일봉 기록을 시간순으로 다시 트는 테이프. [fromIndex] 봉부터 끝까지, 봉마다 4프레임.
 *
 * 봉 하나 안의 순서는 시가 → (종가 >= 시가면 저가, 아니면 고가) → 다른 극값 → 종가.
 * **실제 체결 순서가 아니라 흉내다.** 일봉에는 장중 순서가 없어서 정해 둔 규칙으로 꾸민 것이다.
 *
 * 프레임 k(1..4)의 partial: 시가는 항상 원래 시가, 고가·저가는 그 시점까지 지나간 값의 범위,
 * 종가는 그 시점의 가격, 거래량은 원래의 k/4. 4번째 프레임은 원래 봉과 같다.
 */
class ReplayTape(private val candles: List<Candle>, val fromIndex: Int) {
    init {
        require(fromIndex in 0..candles.size) { "fromIndex 범위 밖: $fromIndex / ${candles.size}" }
    }

    val frames: List<ReplayFrame> = buildList(maxOf(0, candles.size - fromIndex) * FRAMES_PER_CANDLE) {
        for (i in fromIndex until candles.size) addAll(framesOf(i, candles[i]))
    }

    val size: Int get() = frames.size

    operator fun get(position: Int): ReplayFrame = frames[position]

    private fun framesOf(index: Int, c: Candle): List<ReplayFrame> {
        val firstExtreme = if (c.close >= c.open) c.low else c.high
        val secondExtreme = if (c.close >= c.open) c.high else c.low
        return listOf(
            ReplayFrame(index, partial(c, c.open, 1)),
            ReplayFrame(index, partial(c, firstExtreme, 2, firstExtreme)),
            ReplayFrame(index, partial(c, secondExtreme, 3, firstExtreme, secondExtreme)),
            ReplayFrame(index, c),
        )
    }

    private fun partial(c: Candle, price: Long, step: Int, vararg visited: Long): Candle {
        var high = c.open
        var low = c.open
        for (v in visited) {
            if (v > high) high = v
            if (v < low) low = v
        }
        return Candle(c.date, c.open, high, low, price, c.volume * step / FRAMES_PER_CANDLE)
    }

    companion object {
        const val FRAMES_PER_CANDLE = 4
    }
}
