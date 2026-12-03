package io.github.hjwon06.stockchart.core

/**
 * 숫자 · 날짜를 [StringBuilder] 에 바로 쓴다. String.format 도 문자열 더하기도 없어서
 * 그리기 경로(onDraw)에서 불러도 객체를 만들지 않는다. 안드로이드 의존 없음.
 */
object TextAppend {
    /** 12345 -> "12,345", -500 -> "-500". Long.MIN_VALUE 도 끝난다. */
    fun appendWon(out: StringBuilder, v: Long) {
        if (v >= 0) {
            appendGrouped(out, v)
            return
        }
        out.append('-')
        if (v == Long.MIN_VALUE) {
            // -v 가 넘치므로 마지막 세 자리를 따로 떼어 부호를 바꾼다
            appendGrouped(out, -(v / 1000))
            out.append(',')
            append3(out, (-(v % 1000)).toInt())
        } else {
            appendGrouped(out, -v)
        }
    }

    /** 0 이상만. 세 자리마다 쉼표. */
    private fun appendGrouped(out: StringBuilder, v: Long) {
        if (v < 1000) {
            out.append(v)
            return
        }
        appendGrouped(out, v / 1000)
        out.append(',')
        append3(out, (v % 1000).toInt())
    }

    private fun append3(out: StringBuilder, r: Int) {
        if (r < 100) out.append('0')
        if (r < 10) out.append('0')
        out.append(r)
    }

    /** "20241203" -> "2024.12.03", 1분봉 "202412030905" -> "2024.12.03 09:05". */
    fun appendDate(out: StringBuilder, date: String) {
        if (date.length < 8) {
            out.append(date)
            return
        }
        out.append(date, 0, 4).append('.').append(date, 4, 6).append('.').append(date, 6, 8)
        if (date.length >= 12) out.append(' ').append(date, 8, 10).append(':').append(date, 10, 12)
    }

    /** 부호 붙은 소수 둘째 자리 퍼센트. 1.19% -> "+1.19%". */
    fun appendPct(out: StringBuilder, change: Long, base: Long) {
        if (base <= 0 || change == 0L) {
            out.append("0.00%")
            return
        }
        val hundredths = Math.round(Math.abs(change) * 10000.0 / base)
        out.append(if (change > 0) '+' else '-')
        out.append(hundredths / 100).append('.')
        val f = (hundredths % 100).toInt()
        if (f < 10) out.append('0')
        out.append(f).append('%')
    }
}
