package io.github.hjwon06.stockchart.core

import io.github.hjwon06.stockchart.core.ledger.Holding

enum class HoldingLineKind { AVG, STOP, TAKE_PROFIT }

/** 차트에 긋는 가로 점선 하나. [price] 는 장부 값 그대로(원). */
data class HoldingLine(val kind: HoldingLineKind, val price: Long)

/** holdings 의 한 종목에서 차트에 그을 선을 뽑는다. 그리는 일은 화면 쪽이 한다. */
object HoldingLines {
    /**
     * 평단 · 손절 · 절반 익절 순. 보유 중이 아니면(null · 0주) 빈 목록.
     * 익절했으면([Holding.takeProfitDone]) 익절선은 없다. 값이 0 이하인 선도 없다.
     */
    fun of(holding: Holding?): List<HoldingLine> {
        if (holding == null || holding.qty <= 0L) return emptyList()
        return buildList {
            if (holding.avg > 0L) add(HoldingLine(HoldingLineKind.AVG, holding.avg))
            if (holding.stopPrice > 0L) add(HoldingLine(HoldingLineKind.STOP, holding.stopPrice))
            if (!holding.takeProfitDone && holding.takeProfitPrice > 0L) {
                add(HoldingLine(HoldingLineKind.TAKE_PROFIT, holding.takeProfitPrice))
            }
        }
    }
}

/** 가격 꼬리표를 세로로 늘어놓을 때 겹치지 않게 비키는 계산. 객체를 만들지 않는다(그리기 경로에서 부른다). */
object TagLayout {
    /**
     * [y] 앞 [n] 개(꼬리표 가운데 y)를 위아래로 밀어 서로 [gap] 이상 떨어뜨리고 [minY]..[maxY] 안에 둔다.
     * [order] 는 [n] 이상 길이의 작업 칸(내용은 버려진다). 입력 순서는 상관없고, 결과는 제자리([y])에 쓴다.
     * 공간이 모자라(n 개 × gap > maxY - minY) 다 못 넣으면 [minY] 부터 gap 간격으로 채운다.
     */
    fun spread(y: FloatArray, n: Int, order: IntArray, gap: Float, minY: Float, maxY: Float) {
        if (n <= 0) return
        for (i in 0 until n) order[i] = i
        // y 오름차순 삽입 정렬 (n 은 많아야 대여섯)
        for (i in 1 until n) {
            val o = order[i]
            var j = i - 1
            while (j >= 0 && y[order[j]] > y[o]) {
                order[j + 1] = order[j]
                j--
            }
            order[j + 1] = o
        }
        // 위에서 아래로 밀어 내리고, 아래 끝을 넘으면 아래에서 위로 밀어 올리고, 위 끝을 넘으면 다시 내린다
        var prev = minY - gap
        for (i in 0 until n) {
            val o = order[i]
            y[o] = maxOf(y[o], prev + gap, minY)
            prev = y[o]
        }
        var next = maxY + gap
        for (i in n - 1 downTo 0) {
            val o = order[i]
            y[o] = minOf(y[o], next - gap, maxY)
            next = y[o]
        }
        prev = minY - gap
        for (i in 0 until n) {
            val o = order[i]
            y[o] = maxOf(y[o], prev + gap)
            prev = y[o]
        }
    }
}
