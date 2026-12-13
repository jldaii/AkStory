package com.custom.drawable

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import androidx.core.graphics.toColorInt
import com.custom.dp

class MeshDrawable : Drawable() {

    /** 复用的抗锯齿画笔，避免每帧分配对象。 */
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        .apply {
            color = "#F9A825".toColorInt()
            strokeWidth = 5.dp
        }

    /** 相邻网格线的像素间距。 */
    private val INTERVAL = 50.dp

    /** 沿当前边界按固定间隔绘制横纵网格线。 */
    override fun draw(canvas: Canvas) {
        var x = bounds.left.toFloat()
        while (x <= bounds.right) {
            canvas.drawLine(
                x,
                bounds.top.toFloat(),
                x,
                bounds.bottom.toFloat(),
                paint
            )
            x += INTERVAL
        }
        var y = bounds.top.toFloat()
        while (y <= bounds.bottom) {
            canvas.drawLine(
                bounds.left.toFloat(),
                y,
                bounds.right.toFloat(),
                y,
                paint
            )
            y += INTERVAL
        }
    }

    /** 设置网格透明度，取值为 0 至 255，并通知宿主重绘。 */
    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        invalidateSelf()
    }

    /** 替换画笔颜色过滤器并重绘，传入空值可移除过滤。 */
    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    /** 返回当前画笔使用的颜色过滤器。 */
    override fun getColorFilter(): ColorFilter? {
        return paint.colorFilter
    }

    /** 为旧版接口报告透明程度，线条间始终存在透明区域。 */
    @Deprecated("Android no longer uses drawable opacity for graphics optimizations.")
    override fun getOpacity(): Int {
        return when (paint.alpha) {
            0 -> PixelFormat.TRANSPARENT
            else -> PixelFormat.TRANSLUCENT
        }
    }
}
