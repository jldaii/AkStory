package com.custom.views

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import com.custom.dp

class DashboardView(context: Context?, attrs: AttributeSet?) : View(context, attrs) {
    /** 圆形主体的设计半径，单位为像素。 */
    val RADIUS = 150f.dp

    /** 指针从圆心到末端的像素长度。 */
    val LENGTH = 120f.dp

    /** 表盘底部留空的圆心角，单位为度。 */
    val OPEN_ANGLE = 120

    /** 刻度在圆弧切线方向的宽度。 */
    val DASH_WIDTH = 2f.dp

    /** 刻度指向圆心的长度。 */
    val DASH_LENGTH = 10f.dp

    /** 复用的抗锯齿画笔，避免每帧分配对象。 */
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** 沿表盘圆弧重复绘制的矩形刻度模板。 */
    private val dash = Path()

    /** 随视图尺寸重新计算的绘制路径。 */
    private val path = Path()

    /** 使刻度沿圆弧等距排列并旋转的路径效果。 */
    private lateinit var pathEffect: PathEffect

    init {
        paint.strokeWidth = 3f.dp
        paint.style = Paint.Style.STROKE
        dash.addRect(0f, 0f, DASH_WIDTH, DASH_LENGTH, Path.Direction.CCW)
    }

    /** 根据表盘尺寸计算弧长，并把刻度间距平均分为二十段。 */
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val radius = minOf(RADIUS, minOf(w, h) / 2f - paint.strokeWidth).coerceAtLeast(DASH_WIDTH)
        path.reset()
        path.addArc(
            width / 2f - radius,
            height / 2f - radius,
            width / 2f + radius,
            height / 2f + radius,
            90 + OPEN_ANGLE / 2f,
            360f - OPEN_ANGLE
        )
        val pathMeasure = PathMeasure(path, false)
        pathEffect = PathDashPathEffect(
            dash, (pathMeasure.length - DASH_WIDTH) / 20f, 0f,
            PathDashPathEffect.Style.ROTATE
        )
    }

    /** 依次画出表盘轮廓、刻度和指针，每步间重置路径效果。 */
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawPath(path, paint)
        paint.pathEffect = pathEffect

        canvas.drawPath(path, paint)
        paint.pathEffect = null
        canvas.drawLine(
            width / 2f,
            height / 2f,
            width / 2f + LENGTH * Math.cos(markToRadians(10)).toFloat(),
            height / 2f + LENGTH * Math.sin(markToRadians(10)).toFloat(),
            paint
        )
    }

    /** 把零到二十的刻度值转换为相对水平轴的弧度。 */
    private fun markToRadians(mark: Int): Double {
        return Math.toRadians((90 + OPEN_ANGLE / 2f + (360 - OPEN_ANGLE) / 20f * mark).toDouble())
    }
}
