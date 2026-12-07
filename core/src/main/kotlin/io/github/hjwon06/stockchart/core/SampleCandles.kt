package io.github.hjwon06.stockchart.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Random

/**
 * 시세 파일이 없는 종목용 '가짜 일봉'. **실제 시세가 아니다.**
 * 장부의 매매 날짜 · 가격만 진짜이고, 그 사이는 시드 고정 난수로 채운다. 화면은 늘 가짜라고 적어야 한다.
 */
object SampleCandles {
    private val DASH: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val COMPACT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")
    private const val LEAD_DAYS = 40
    private const val DAILY_SIGMA = 0.02
    private const val WICK_SIGMA = 0.006

    /**
     * 첫 매매 [LEAD_DAYS] 거래일(평일) 전부터 [endDate] 까지 일봉(오래된 것부터, 날짜 yyyyMMdd).
     * [fills] 는 (yyyy-MM-dd, 가격). 같은 (code, 입력) 은 항상 같은 결과.
     * - 매매가 있는 날: 모든 체결가가 저가 ~ 고가 안, 종가는 그날 마지막 체결가.
     * - 매매일 사이 종가: 앞뒤 매매가를 잇는 브라운 다리. 마지막 매매 뒤는 [endPrice] 가 있으면 마지막 종가가 그 값.
     * - 만든 종가 · 고가 · 저가는 한국거래소 호가 단위([KrxTick])에 맞춘다. 앵커(체결가 · endPrice)는 입력 그대로.
     * - 주말 날짜(매매 · endDate)는 직전 평일로 당긴다. endDate 가 마지막 매매보다 앞이면 마지막 매매일까지.
     * - 매매가 없으면 빈 목록.
     */
    fun build(code: String, fills: List<Pair<String, Long>>, endDate: String, endPrice: Long?): List<Candle> {
        if (fills.isEmpty()) return emptyList()
        val rnd = Random(code.hashCode().toLong() * 6364136223846793005L + 1442695040888963407L)

        val sorted = fills.map { (d, p) -> snap(LocalDate.parse(d, DASH)) to maxOf(1L, p) }.sortedBy { it.first }
        val first = sorted.first().first
        val lastFillDay = sorted.last().first
        val end = maxOf(snap(LocalDate.parse(endDate, DASH)), lastFillDay)

        var start = first
        repeat(LEAD_DAYS) { start = prevWeekday(start) }
        val days = ArrayList<LocalDate>()
        var d = start
        while (!d.isAfter(end)) {
            days.add(d)
            d = nextWeekday(d)
        }
        val index = HashMap<LocalDate, Int>(days.size * 2)
        days.forEachIndexed { i, day -> index[day] = i }

        // 날짜별 체결가(입력 순서 유지), 앵커 = 그날 마지막 체결가
        val fillsByDay = HashMap<Int, MutableList<Long>>()
        for ((day, price) in sorted) fillsByDay.getOrPut(index.getValue(day)) { ArrayList() }.add(price)
        val anchors = java.util.TreeMap<Int, Long>()
        for ((i, list) in fillsByDay) anchors[i] = list.last()
        val firstFillPrice = fillsByDay.getValue(anchors.firstKey()).first()
        // 첫 봉 앵커: 첫 체결가 근처에서 출발
        if (!anchors.containsKey(0)) {
            anchors[0] = KrxTick.nearest(firstFillPrice * Math.exp(rnd.nextGaussian() * 0.05))
        }
        val lastIdx = days.size - 1
        if (endPrice != null && endPrice > 0) anchors[lastIdx] = endPrice

        // 종가 길: 앵커 사이는 로그 가격 브라운 다리, 마지막 앵커 뒤는 자유 보행
        val closes = LongArray(days.size)
        val keys = anchors.keys.toList()
        closes[keys.first()] = anchors.getValue(keys.first())
        for (k in 0 until keys.size - 1) {
            val i0 = keys[k]
            val i1 = keys[k + 1]
            val a = Math.log(anchors.getValue(i0).toDouble())
            val b = Math.log(anchors.getValue(i1).toDouble())
            val n = i1 - i0
            val walk = DoubleArray(n + 1)
            for (s in 1..n) walk[s] = walk[s - 1] + rnd.nextGaussian() * DAILY_SIGMA
            for (s in 1 until n) {
                val t = s.toDouble() / n
                closes[i0 + s] = KrxTick.nearest(Math.exp(a + (b - a) * t + (walk[s] - t * walk[n])))
            }
            closes[i1] = anchors.getValue(i1)
        }
        for (i in keys.last() + 1..lastIdx) {
            closes[i] = KrxTick.nearest(closes[i - 1] * Math.exp(rnd.nextGaussian() * DAILY_SIGMA))
        }

        val out = ArrayList<Candle>(days.size)
        for (i in days.indices) {
            val close = closes[i]
            val open = if (i == 0) close else closes[i - 1]
            var hi = maxOf(open, close)
            var lo = minOf(open, close)
            fillsByDay[i]?.forEach { p ->
                hi = maxOf(hi, p)
                lo = minOf(lo, p)
            }
            val up = Math.abs(rnd.nextGaussian()) * close * WICK_SIGMA
            val down = Math.abs(rnd.nextGaussian()) * close * WICK_SIGMA
            val volume = 1_000L + rnd.nextInt(100_000)
            // 꼬리는 호가 단위 위로/아래로 맞춘다 — 올림/내림이라 체결가가 저가~고가 안에 드는 것은 그대로
            out.add(Candle(days[i].format(COMPACT), open, KrxTick.ceil(hi + up), maxOf(1L, KrxTick.floor(lo - down)), close, volume))
        }
        return out
    }

    private fun isWeekend(d: LocalDate) = d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY

    private fun snap(d: LocalDate): LocalDate = if (isWeekend(d)) prevWeekday(d) else d

    private fun prevWeekday(d: LocalDate): LocalDate {
        var x = d.minusDays(1)
        while (isWeekend(x)) x = x.minusDays(1)
        return x
    }

    private fun nextWeekday(d: LocalDate): LocalDate {
        var x = d.plusDays(1)
        while (isWeekend(x)) x = x.plusDays(1)
        return x
    }
}
