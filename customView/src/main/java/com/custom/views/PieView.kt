package com.custom.views

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.toColorInt
import com.custom.dp

class PieView(context: Context?, attrs: AttributeSet?) : View(context, attrs) {
    /** 圆形主体的设计半径，单位为像素。 */
    val RADIUS = 150f.dp

    /** 复用的抗锯齿画笔，避免每帧分配对象。 */
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** 按顺序排列的扇区角度，合计三百六十度。 */
    val ANGLES = floatArrayOf(60f, 90f, 150f, 60f)

    /** 与扇区顺序一一对应的填充颜色。 */
    val colors = listOf(
        "#C2185B".toColorInt(),
        "#00ACC1".toColorInt(),
        "#558B2F".toColorInt(),
        "#5D4097".toColorInt(),
    )

    /** 第三个扇区沿角平分线向外移动的像素距离。 */
    val OFFSET_LENGTH = 20f

    init {
        paint.strokeWidth = 3f.dp
        paint.style = Paint.Style.FILL
    }

    /** 累加扇区角度并沿角平分线平移第三个扇区。 */
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val radius = minOf(RADIUS, minOf(width, height) / 2f - OFFSET_LENGTH)
        var startAngle = 0f
        for ((index, angle) in ANGLES.withIndex()) {
            paint.color = colors[index]
            if (index == 2) {
                canvas.save()
                canvas.translate(
                    (OFFSET_LENGTH * Math.cos(Math.toRadians(startAngle + angle / 2f.toDouble()))).toFloat(),
                    (OFFSET_LENGTH * Math.sin(Math.toRadians(startAngle + angle / 2f.toDouble()))).toFloat(),
                )
            }

            canvas.drawArc(
                width / 2f - radius,
                height / 2f - radius,
                width / 2f + radius,
                height / 2f + radius,
                startAngle,
                angle,
                true,
                paint
            )
            startAngle += angle
            if (index == 2) {
                canvas.restore()
            }
        }
    }
}
