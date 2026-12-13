package com.custom.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.custom.dp

class CircleView(context: Context?, attrs: AttributeSet?) : View(context, attrs) {

    /** 圆形主体的设计半径，单位为像素。 */
    val RADIUS = 100.dp

    /** 测量时为圆周两侧预留的空白。 */
    val PADDING = 100.dp

    /** 复用的抗锯齿画笔，避免每帧分配对象。 */
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** 按直径与两侧间距计算期望尺寸，并服从父布局约束。 */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = ((PADDING + RADIUS) * 2).toInt()
        val width = resolveSize(size, widthMeasureSpec)
        val height = resolveSize(size, heightMeasureSpec)
        setMeasuredDimension(width, height)
    }

    /** 根据边距和半径确定圆心并绘制实心圆。 */
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawCircle(PADDING + RADIUS, PADDING + RADIUS, RADIUS, paint)
    }
}
