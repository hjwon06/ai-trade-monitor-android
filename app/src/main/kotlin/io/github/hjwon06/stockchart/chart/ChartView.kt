package io.github.hjwon06.stockchart.chart

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import io.github.hjwon06.stockchart.core.Candle

/**
 * 차트 빈 틀. 그리기 · 좌표 계산 · 제스처는 제이가 직접 채운다.
 * 이 파일은 데이터를 받아 두는 자리와 바깥에 알리는 통로만 만든다.
 */
class ChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    var candles: List<Candle> = emptyList()
        private set
    var ma5: DoubleArray = DoubleArray(0)
        private set
    var ma20: DoubleArray = DoubleArray(0)
        private set

    /** 십자선이 가리키는 봉 인덱스. 손을 떼면 null. */
    var onCrosshairChanged: ((Int?) -> Unit)? = null

    fun setData(candles: List<Candle>, ma5: DoubleArray, ma20: DoubleArray) {
        this.candles = candles
        this.ma5 = ma5
        this.ma20 = ma20
        invalidate()
    }

    fun setViewport(firstIndex: Float, visibleCount: Float) {
        // TODO(제이): 보이는 구간 저장 후 invalidate
    }

    override fun onDraw(canvas: Canvas) {
        // TODO(제이): 차트 그리기
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        // TODO(제이): 터치 처리
        return super.onTouchEvent(event)
    }
}
