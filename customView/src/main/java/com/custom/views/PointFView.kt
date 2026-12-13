package com.custom.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.util.AttributeSet
import android.view.View
import com.custom.dp

class PointFView(context: Context?, attrs: AttributeSet?) : View(context, attrs) {

    /** 复用的抗锯齿画笔，避免每帧分配对象。 */
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** 圆点在画布中的坐标，替换时触发重绘。 */
    var point = PointF(0f, 0f)
        set(value) {
            field = value
            invalidate()
        }

    init {
        paint.strokeWidth = 20.dp
        paint.strokeCap = Paint.Cap.ROUND
    }

    /** 按最新像素坐标绘制圆头点。 */
    override fun onDraw(canvas: Canvas) {
        canvas.drawPoint(point.x, point.y, paint)
    }
}
