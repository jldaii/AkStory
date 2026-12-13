package com.custom.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextPaint
import android.util.AttributeSet
import android.view.View
import com.custom.dp

class MultilineTextView(context: Context?, attrs: AttributeSet?) : View(context, attrs) {

    /** 按资源语言选择的图文混排示例段落。 */
    val text = resources.getString(R.string.wrap_sample)

    /** 解码图片时的目标像素宽度。 */
    val IMAGE_SIZE = 150.dp

    /** 位图起始位置的像素边距。 */
    val IMAGE_PADDING = 50.dp

    /** 复用的抗锯齿画笔，避免每帧分配对象。 */
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 16.dp
    }

    /** 根据显示尺寸预解码并复用的头像位图。 */
    private val bitmap = com.custom.getAvatar(resources, IMAGE_SIZE.toInt())

    /** 复用的字体度量，用于基线和行高计算。 */
    private val fontMetrics = Paint.FontMetrics()

    /** 根据基线与图片位置计算每行宽度，遇到图片遮挡时让文字绕行。 */
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        canvas.drawBitmap(bitmap, width - IMAGE_SIZE, IMAGE_PADDING, paint)
        paint.getFontMetrics(fontMetrics)
        val measuredWidthBuffer = floatArrayOf(0f)

        var start = 0
        var count: Int
        var verticalOffset = -fontMetrics.top
        var maxWidth: Float

        while (start < text.length && verticalOffset < height) {
            if (verticalOffset + fontMetrics.bottom < IMAGE_PADDING
                || verticalOffset + fontMetrics.top > IMAGE_PADDING + IMAGE_SIZE
            ) {
                maxWidth = width.toFloat()
            } else {
                maxWidth = width.toFloat() - IMAGE_SIZE
            }
            if (maxWidth <= 0f) {
                verticalOffset += paint.fontSpacing
                continue
            }
            count = paint.breakText(text, start, text.length, true, maxWidth, measuredWidthBuffer)
            if (count == 0) break
            canvas.drawText(text, start, start + count, 0f, verticalOffset, paint)
            start += count
            verticalOffset += paint.fontSpacing
        }
    }
}
