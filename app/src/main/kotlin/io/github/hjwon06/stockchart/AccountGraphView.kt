package io.github.hjwon06.stockchart

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import io.github.hjwon06.stockchart.core.PriceFormat
import io.github.hjwon06.stockchart.core.ledger.AccountPoint
import io.github.hjwon06.stockchart.core.ledger.RuleTick

/**
 * 계좌 선 그래프. AI 선(진한 실선) 하나와 시장 선(회색) 하나, 범례 없이 선 끝 꼬리표.
 * x 는 점 번호 순(거래일마다 같은 간격), 세로 눈금은 3~5개(만원), 가로 날짜는 처음 · 끝만.
 * x축 아래에 눈금 단추(48dp)가 있고, 왼쪽 시작점도 누를 수 있다.
 * 점 · 선 · 글자 · 눌림 자리는 [set] 과 크기가 바뀔 때만 만들고, [onDraw] 는 만든 것을 그리기만 한다.
 */
class AccountGraphView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    /** 눈금 단추 번호. 시작점은 [START], 아무것도 안 열렸으면 [NONE]. */
    var onPick: ((Int) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density
    private fun sp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    private val ink = ContextCompat.getColor(context, R.color.text_primary)
    private val gray = ContextCompat.getColor(context, R.color.text_secondary)
    private val lineColor = ContextCompat.getColor(context, R.color.line)
    private val white = ContextCompat.getColor(context, R.color.surface)

    private val aiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink; style = Paint.Style.STROKE; strokeWidth = dp(2.5f)
        strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
    }
    private val marketPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = gray; style = Paint.Style.STROKE; strokeWidth = dp(2f)
        strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
    }
    private val gridPaint = Paint().apply { color = lineColor; strokeWidth = dp(1f) }
    private val guidePaint = Paint().apply { color = lineColor; strokeWidth = dp(1f) }
    private val guideOnPaint = Paint().apply { color = ink; strokeWidth = dp(1.5f) }
    private val axisPaint = Paint().apply { color = gray; strokeWidth = dp(1f) }
    private val dotFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; style = Paint.Style.FILL }
    private val dotHole = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = white; style = Paint.Style.FILL }
    private val buttonLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink; style = Paint.Style.STROKE; strokeWidth = dp(1.5f)
    }
    private val buttonFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; style = Paint.Style.FILL }
    private val buttonBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = white; style = Paint.Style.FILL }
    private val axisText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = gray; textSize = sp(12f) }
    private val aiTailText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink; textSize = sp(14f); isFakeBoldText = true
    }
    private val marketTailText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = gray; textSize = sp(14f); isFakeBoldText = true
    }
    private val buttonText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink; textSize = sp(14f); textAlign = Paint.Align.CENTER
    }
    private val buttonTextOn = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = white; textSize = sp(14f); textAlign = Paint.Align.CENTER
    }
    private val startText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = gray; textSize = sp(12f); textAlign = Paint.Align.LEFT
    }
    private val connectPaint = Paint().apply { color = gray; strokeWidth = dp(1f) }
    private val connectOnPaint = Paint().apply { color = ink; strokeWidth = dp(1f) }

    private val rect = RectF()
    private val aiPath = Path()
    private val marketPath = Path()

    // ---- 넣은 값 ----
    private var points: List<AccountPoint> = emptyList()
    private var ticks: List<RuleTick> = emptyList()
    private var aiTail = ""
    private var marketTail = ""
    private var selected = NONE

    // ---- 크기가 정해지면 만들어 두는 것 ----
    private var plotLeft = 0f
    private var plotRight = 0f
    private var plotTop = 0f
    private var plotBottom = 0f
    private var railTop = 0f
    private var gridY = FloatArray(0)
    private var gridLabel = emptyArray<String>()
    private var gridLabelW = 0f
    private var tickX = FloatArray(0) // 선 위 진짜 자리
    private var buttonX = FloatArray(0) // 단추 가운데(48dp 간격으로 비킨 자리)
    private var tickLabel = emptyArray<String>()
    private var startX = 0f
    private var startY = 0f
    private var startLabelY = 0f
    private var buttonW = FloatArray(0) // 단추 보이는 폭(글자 + 좌우 8dp)
    private var dateFirst = ""
    private var dateLast = ""
    private var aiTailX = 0f
    private var aiTailY = 0f
    private var marketTailX = 0f
    private var marketTailY = 0f
    private var hasMarketTail = false

    /** [aiTail] · [marketTail] 는 화면 글자 그대로('AI −22.51%' · '시장 −15.97%'). */
    fun set(points: List<AccountPoint>, ticks: List<RuleTick>, aiTail: String, marketTail: String) {
        this.points = points
        this.ticks = ticks
        this.aiTail = aiTail
        this.marketTail = marketTail
        tickLabel = Array(ticks.size) { ticks[it].date.drop(5) }
        dateFirst = points.firstOrNull()?.date?.drop(5).orEmpty()
        dateLast = points.lastOrNull()?.date?.drop(5).orEmpty()
        selected = NONE
        rebuild()
        invalidate()
    }

    /** 열린 눈금 하나만 진하게. [NONE] 이면 모두 닫힌 모양. */
    fun select(which: Int) {
        if (selected == which) return
        selected = which
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuild()
    }

    private fun rebuild() {
        val w = width.toFloat()
        val h = height.toFloat()
        val n = points.size
        if (w <= 0f || h <= 0f || n == 0) {
            aiPath.rewind(); marketPath.rewind()
            gridY = FloatArray(0); gridLabel = emptyArray(); tickX = FloatArray(0); buttonX = FloatArray(0); buttonW = FloatArray(0)
            return
        }

        // 세로 값 범위: 두 선의 최소 · 최대에 5% 여백
        var lo = Long.MAX_VALUE
        var hi = Long.MIN_VALUE
        for (p in points) {
            if (p.aiWon < lo) lo = p.aiWon
            if (p.aiWon > hi) hi = p.aiWon
            val m = p.marketWon
            if (m != null) {
                if (m < lo) lo = m
                if (m > hi) hi = m
            }
        }
        if (hi == lo) { lo -= FLAT_RANGE_WON; hi += FLAT_RANGE_WON } // 값 범위 0 → 나눗셈 0 방지
        val pad = ((hi - lo) * 0.05).toLong().coerceAtLeast(1L)
        lo -= pad
        hi += pad

        // 세로 눈금 3~5개
        val step = niceStep(lo, hi)
        val first = (lo + step - 1) / step * step
        val count = if (first > hi) 0 else ((hi - first) / step + 1).toInt()
        gridLabel = Array(count) { PriceFormat.won((first + it * step) / 10_000) + "만" }
        gridLabelW = gridLabel.maxOfOrNull { axisText.measureText(it) } ?: 0f

        // 가로 자리: 왼쪽은 눈금 글자, 오른쪽은 꼬리표가 들어갈 만큼
        val tailW = maxOf(aiTailText.measureText(aiTail), marketTailText.measureText(marketTail))
        plotLeft = dp(16f) + gridLabelW + dp(6f)
        plotRight = (w - dp(8f) - tailW - dp(6f)).coerceAtLeast(plotLeft + dp(40f))
        plotTop = dp(12f)
        railTop = h - dp(BUTTON_DP) - dp(2f)
        plotBottom = railTop - dp(DATE_ROW_DP)

        val plotW = plotRight - plotLeft
        val plotH = plotBottom - plotTop
        fun xAt(i: Int) = if (n == 1) plotLeft else plotLeft + plotW * i / (n - 1)
        fun yAt(v: Long) = plotBottom - plotH * (v - lo).toFloat() / (hi - lo).toFloat()

        gridY = FloatArray(count) { yAt(first + it * step) }

        aiPath.rewind()
        marketPath.rewind()
        var marketOpen = false
        var lastMarketX = 0f
        var lastMarketY = 0f
        hasMarketTail = false
        for (i in 0 until n) {
            val p = points[i]
            val x = xAt(i)
            val ay = yAt(p.aiWon)
            if (i == 0) aiPath.moveTo(x, ay) else aiPath.lineTo(x, ay)
            val m = p.marketWon
            if (m == null) {
                marketOpen = false
            } else {
                val my = yAt(m)
                if (marketOpen) marketPath.lineTo(x, my) else marketPath.moveTo(x, my)
                marketOpen = true
                lastMarketX = x; lastMarketY = my
                hasMarketTail = true
            }
        }
        startX = xAt(0)
        startY = yAt(points[0].aiWon)
        // '시작' 글자: 선이 올라가면 점 아래, 아니면 점 위(선 · 날짜 글자와 안 겹치게 그래프 안으로 가둔다)
        val nextY = if (n > 1) yAt(points[1].aiWon) else startY
        val labelH = startText.textSize
        startLabelY = if (nextY < startY) startY + dp(7f) + labelH else startY - dp(7f)
        startLabelY = startLabelY.coerceIn(plotTop + labelH, plotBottom - dp(2f))

        // 꼬리표: 선 끝 오른쪽, 두 줄이 가까우면 위아래로 비킨다
        val aiEndY = yAt(points.last().aiWon)
        aiTailX = xAt(n - 1) + dp(6f)
        marketTailX = lastMarketX + dp(6f)
        val textH = aiTailText.textSize
        val minGap = textH + dp(2f)
        var aY = aiEndY
        var mY = lastMarketY
        if (hasMarketTail && Math.abs(aY - mY) < minGap) {
            val mid = (aY + mY) / 2f
            val half = minGap / 2f
            if (aY <= mY) { aY = mid - half; mY = mid + half } else { aY = mid + half; mY = mid - half }
        }
        // 글자 한 줄이 그래프 위아래 밖으로 안 나가게 (기준선 = baseline, 글자 중심이 y)
        val minY = plotTop + textH / 2f
        val maxY = plotBottom - textH / 2f
        aY = aY.coerceIn(minY, maxY)
        mY = mY.coerceIn(minY, maxY)
        if (hasMarketTail && Math.abs(aY - mY) < minGap) {
            // 경계에 눌려 다시 겹치면 아래쪽 글자를 먼저 내리고, 바닥이면 위쪽을 올린다
            if (aY <= mY) {
                mY = (aY + minGap).coerceAtMost(maxY)
                aY = mY - minGap
            } else {
                aY = (mY + minGap).coerceAtMost(maxY)
                mY = aY - minGap
            }
        }
        aiTailY = aY + textH * 0.35f
        marketTailY = mY + textH * 0.35f

        // 규칙 눈금: 진짜 자리와, 48dp 씩 떨어진 단추 자리
        val k = ticks.size
        tickX = FloatArray(k) { xAt(ticks[it].pointIndex.coerceIn(0, n - 1)) }
        buttonX = FloatArray(k)
        buttonW = FloatArray(k) { maxOf(dp(BUTTON_VISUAL_W_DP), buttonText.measureText(tickLabel[it]) + dp(16f)) }
        // 가운데끼리 간격: 누르는 칸 48dp 이상, 보이는 단추가 안 겹칠 만큼(+2dp)
        fun gapBetween(a: Int, b: Int) = maxOf(dp(BUTTON_DP), (buttonW[a] + buttonW[b]) / 2f + dp(2f))
        for (i in 0 until k) {
            val want = maxOf(tickX[i], buttonW[i] / 2f)
            buttonX[i] = if (i == 0) want else maxOf(want, buttonX[i - 1] + gapBetween(i - 1, i))
        }
        if (k > 0) {
            buttonX[k - 1] = minOf(buttonX[k - 1], w - buttonW[k - 1] / 2f)
            for (i in k - 2 downTo 0) buttonX[i] = minOf(buttonX[i], buttonX[i + 1] - gapBetween(i, i + 1))
        }
    }

    /** 가장 작은 '깔끔한' 간격 중 눈금이 5개 이하가 되는 것. */
    private fun niceStep(lo: Long, hi: Long): Long {
        var unit = 100_000L
        while (true) {
            for (m in STEP_MULTIPLES) {
                val s = unit * m
                val c = if ((lo + s - 1) / s * s > hi) 0 else (hi - (lo + s - 1) / s * s) / s + 1
                if (c <= 5) return s
            }
            unit *= 10
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (points.isEmpty() || width == 0) return

        // 세로 눈금선 · 글자
        for (i in gridY.indices) {
            canvas.drawLine(plotLeft, gridY[i], plotRight, gridY[i], gridPaint)
            canvas.drawText(gridLabel[i], dp(16f) + gridLabelW - axisText.measureText(gridLabel[i]), gridY[i] + axisText.textSize * 0.35f, axisText)
        }
        // 눈금 위치 안내선
        for (i in tickX.indices) {
            val on = selected == i
            canvas.drawLine(tickX[i], plotTop, tickX[i], plotBottom, if (on) guideOnPaint else guidePaint)
        }
        canvas.drawLine(plotLeft, plotBottom, plotRight, plotBottom, axisPaint)

        canvas.drawPath(marketPath, marketPaint)
        canvas.drawPath(aiPath, aiPaint)

        // 시작점: 속이 빈 점(열리면 채움)
        canvas.drawCircle(startX, startY, dp(5f), dotFill)
        if (selected != START) canvas.drawCircle(startX, startY, dp(2.5f), dotHole)
        canvas.drawText(START_LABEL, startX - dp(4f), startLabelY, startText)

        // 꼬리표
        canvas.drawText(aiTail, aiTailX, aiTailY, aiTailText)
        if (hasMarketTail) canvas.drawText(marketTail, marketTailX, marketTailY, marketTailText)

        // 가로 날짜: 처음 · 끝
        val dateY = plotBottom + dp(16f)
        axisText.textAlign = Paint.Align.LEFT
        canvas.drawText(dateFirst, plotLeft, dateY, axisText)
        axisText.textAlign = Paint.Align.RIGHT
        canvas.drawText(dateLast, plotRight, dateY, axisText)
        axisText.textAlign = Paint.Align.LEFT

        // 규칙 눈금 단추
        val bh = dp(BUTTON_VISUAL_H_DP)
        val cy = railTop + dp(BUTTON_DP) / 2f
        for (i in buttonX.indices) {
            val on = selected == i
            val bw = buttonW[i]
            // 48dp 간격 때문에 안내선에서 비키면 단추 위 가운데와 안내선 아래 끝을 잇는다
            if (Math.abs(buttonX[i] - tickX[i]) > dp(1f)) {
                canvas.drawLine(tickX[i], plotBottom, buttonX[i], cy - bh / 2f, if (on) connectOnPaint else connectPaint)
            }
            rect.set(buttonX[i] - bw / 2f, cy - bh / 2f, buttonX[i] + bw / 2f, cy + bh / 2f)
            canvas.drawRoundRect(rect, dp(8f), dp(8f), if (on) buttonFill else buttonBg)
            if (!on) canvas.drawRoundRect(rect, dp(8f), dp(8f), buttonLine)
            canvas.drawText(tickLabel[i], buttonX[i], cy + buttonText.textSize * 0.35f, if (on) buttonTextOn else buttonText)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> return hit(event.x, event.y) != NONE
            MotionEvent.ACTION_UP -> {
                val which = hit(event.x, event.y)
                if (which != NONE) {
                    performClick()
                    onPick?.invoke(which)
                    return true
                }
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()

    /** 단추(48dp 칸)를 먼저, 그다음 시작점(48dp 칸). */
    private fun hit(x: Float, y: Float): Int {
        val half = dp(BUTTON_DP) / 2f
        if (y >= railTop && y <= railTop + dp(BUTTON_DP)) {
            var best = NONE
            var bestD = Float.MAX_VALUE
            for (i in buttonX.indices) {
                val d = Math.abs(x - buttonX[i])
                if (d <= maxOf(half, buttonW[i] / 2f) && d < bestD) { best = i; bestD = d }
            }
            if (best != NONE) return best
        }
        if (points.isNotEmpty() && Math.abs(x - startX) <= half && Math.abs(y - startY) <= half) return START
        return NONE
    }

    companion object {
        const val NONE = -2
        const val START = -1

        private const val START_LABEL = "시작"
        private const val FLAT_RANGE_WON = 10_000L

        private const val BUTTON_DP = 48f
        private const val BUTTON_VISUAL_W_DP = 44f
        private const val BUTTON_VISUAL_H_DP = 32f
        private const val DATE_ROW_DP = 24f
        private val STEP_MULTIPLES = longArrayOf(1, 2, 5)
    }
}
