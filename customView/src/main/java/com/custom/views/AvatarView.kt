package com.custom.views

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import com.custom.dp

/** 头像目标宽度与圆形遮罩直径，单位为像素。 */
private val IMAGE_WIDTH = 200f.dp

/** 位图起始位置的像素边距。 */
private val IMAGE_PADDING = 20f.dp

/** 当前位图的源与目标图层混合规则，绘制完后需从画笔清除。 */
private val XFERMODE = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)

class AvatarView(context: Context?, attrs: AttributeSet?) : View(context, attrs) {
    /** 复用的抗锯齿画笔，避免每帧分配对象。 */
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** 根据显示尺寸预解码并复用的头像位图。 */
    private val bitmap = com.custom.getAvatar(resources, IMAGE_WIDTH.toInt())

    /** 复用的区域边界，避免每次绘制分配矩形。 */
    val bounds = RectF(
        IMAGE_PADDING,
        IMAGE_PADDING,
        IMAGE_PADDING + IMAGE_WIDTH,
        IMAGE_PADDING + IMAGE_WIDTH
    )

    /** 在独立图层中使用圆形遮罩裁出头像。 */
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val count = canvas.saveLayer(bounds, null)
        canvas.drawOval(
            IMAGE_PADDING,
            IMAGE_PADDING,
            IMAGE_PADDING + IMAGE_WIDTH,
            IMAGE_PADDING + IMAGE_WIDTH,
            paint
        )
        paint.xfermode = XFERMODE
        canvas.drawBitmap(bitmap, IMAGE_PADDING, IMAGE_PADDING, paint)
        paint.xfermode = null
        canvas.restoreToCount(count)
    }
}
