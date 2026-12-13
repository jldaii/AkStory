package com.custom.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import com.custom.dp

class MyTestView(context: Context?, attrs: AttributeSet?) : View(context, attrs) {
    /** 圆形主体的设计半径，单位为像素。 */
    val RADIUS = 100f.dp

    /** 复用的抗锯齿画笔，避免每帧分配对象。 */
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** 随视图尺寸重新计算的绘制路径。 */
    private val path = Path()

    /** 按新宽高构造圆和矩形组成的复合路径。 */
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        path.reset()
        path.fillType = Path.FillType.EVEN_ODD
        path.addCircle(width / 2f, height / 2f, RADIUS, Path.Direction.CCW)
        path.addRect(
            width / 2f - RADIUS,
            height / 2f,
            width / 2f + RADIUS,
            height / 2f + 2 * RADIUS,
            Path.Direction.CW
        )

        path.addCircle(width / 2f, height / 2f, RADIUS * 1.5f, Path.Direction.CCW)
    }

    /** 使用奇偶规则填充相交路径。 */
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawPath(path, paint)
    }
}
