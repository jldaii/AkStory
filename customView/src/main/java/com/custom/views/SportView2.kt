package com.custom.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.toColorInt
import com.custom.dp

class SportView2(context: Context, attrs: AttributeSet?) :
    View(context, attrs) {

    /** 未完成部分的圆形底轨颜色。 */
    private val CIRCLE_COLOR = "#90A4AE".toColorInt()

    /** 已完成进度弧的高亮色。 */
    private val HIGHLIGHT_COLOR = "#FF4081".toColorInt()

    /** 圆环描边的像素宽度。 */
    private val RING_WIDTH = 20.dp

    /** 圆形主体的设计半径，单位为像素。 */
    private val RADIUS = 150.dp

    /** 复用的抗锯齿画笔，避免每帧分配对象。 */
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 100.dp
        typeface = ResourcesCompat.getFont(context, R.font.font)
        textAlign = Paint.Align.CENTER
    }

    /** 复用的区域边界，避免每次绘制分配矩形。 */
    val bounds = Rect()

    /** 复用的字体度量，用于基线和行高计算。 */
    val fontMetrics = Paint.FontMetrics()

    /** 对比字形边界和字体度量对不同字号文字对齐的影响。 */
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        paint.style = Paint.Style.STROKE
        paint.color = CIRCLE_COLOR
        paint.strokeWidth = RING_WIDTH
        canvas.drawCircle(width / 2f, height / 2f, RADIUS, paint)

        paint.color = HIGHLIGHT_COLOR
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawArc(
            width / 2f - RADIUS,
            height / 2f - RADIUS,
            width / 2f + RADIUS,
            height / 2f + RADIUS,
            -90f,
            225f,
            false,
            paint
        )

        paint.textSize = 100.dp
        paint.style = Paint.Style.FILL
        paint.getFontMetrics(fontMetrics)
        canvas.drawText(
            "aaaa",
            width / 2f,
            height / 2f - (fontMetrics.ascent + fontMetrics.descent) / 2f,
            paint
        )
        paint.textSize = 150.dp
        paint.textAlign = Paint.Align.LEFT
        paint.getFontMetrics(fontMetrics)
        paint.getTextBounds("abcd", 0, "abcd".length, bounds)
        canvas.drawText("abcd", -bounds.left.toFloat(), -bounds.top.toFloat(), paint)

        paint.textSize = 15.dp
        paint.getTextBounds("abcd", 0, "abcd".length, bounds)
        canvas.drawText("abcd", -bounds.left.toFloat(), -bounds.top.toFloat(), paint)
    }
}
