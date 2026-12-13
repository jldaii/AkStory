package com.custom.views

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.toColorInt
import androidx.core.graphics.createBitmap
import com.custom.dp

class XfermodeView(context: Context?, attrs: AttributeSet?) :
    View(context, attrs) {
    /** 当前位图的源与目标图层混合规则，绘制完后需从画笔清除。 */
    private val XFERMODE = PorterDuffXfermode(PorterDuff.Mode.DST_OVER)

    /** 复用的抗锯齿画笔，避免每帧分配对象。 */
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** 复用的区域边界，避免每次绘制分配矩形。 */
    private val bounds = RectF(150f.dp, 50f.dp, 300f.dp, 200f.dp)

    /** 预绘制的圆形目标图层。 */
    private val circleBitmap =
        createBitmap(150f.dp.toInt(), 150f.dp.toInt(), Bitmap.Config.ARGB_8888)

    /** 预绘制的方形源图层。 */
    private val squareBitmap =
        createBitmap(150f.dp.toInt(), 150f.dp.toInt(), Bitmap.Config.ARGB_8888)

    init {
        val canvas = Canvas(circleBitmap)
        paint.color = "#D81B60".toColorInt()
        canvas.drawOval(50f.dp, 0f.dp, 150f.dp, 100f.dp, paint)
        paint.color = "#2196F3".toColorInt()
        canvas.setBitmap(squareBitmap)
        canvas.drawRect(0f.dp, 50f.dp, 100f.dp, 150f.dp, paint)
    }

    /** 在独立图层上使用 DST_OVER 让后绘制的方形置于圆形下方。 */
    override fun onDraw(canvas: Canvas) {
        canvas.translate(width / 2f - bounds.centerX(), height / 2f - bounds.centerY())
        val count = canvas.saveLayer(bounds, null)
        canvas.drawBitmap(circleBitmap, 150f.dp, 50f.dp, paint)
        paint.xfermode = XFERMODE
        canvas.drawBitmap(squareBitmap, 150f.dp, 50f.dp, paint)
        paint.xfermode = null
        canvas.restoreToCount(count)
    }
}
