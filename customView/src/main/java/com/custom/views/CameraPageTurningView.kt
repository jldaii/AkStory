package com.custom.views

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.withTranslation
import com.custom.dp

class CameraPageTurningView(context: Context?, attrs: AttributeSet?) : View(context, attrs) {
    /** 按屏幕密度换算的头像边长。 */
    private val BITMAP_SIZE = 200f.dp

    /** 应用相机变换前位图坐标系的起点偏移。 */
    private val BITMAP_PADDING = 100f.dp

    /** 复用的抗锯齿画笔，避免每帧分配对象。 */
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** 根据显示尺寸预解码并复用的头像位图。 */
    val bitmap = com.custom.getAvatar(resources, BITMAP_SIZE.toInt())

    /** 将三维旋转投影到二维画布的相机。 */
    private val camera = Camera()

    init {
        camera.rotateX(30f)
        camera.setLocation(0f, 0f, -3 * resources.displayMetrics.density)
    }

    /** 以水平线为界绘制未折叠部分和折叠投影部分。 */
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        canvas.withTranslation(BITMAP_PADDING + BITMAP_SIZE / 2, BITMAP_PADDING + BITMAP_SIZE / 2) {

            canvas.clipRect(-BITMAP_SIZE / 2, -BITMAP_SIZE / 2, BITMAP_SIZE / 2, 0f)
            canvas.translate(-(BITMAP_PADDING + BITMAP_SIZE / 2), -(BITMAP_PADDING + BITMAP_SIZE / 2))
            canvas.drawBitmap(bitmap, BITMAP_PADDING, BITMAP_PADDING, paint)
        }

        canvas.withTranslation(BITMAP_PADDING + BITMAP_SIZE / 2, BITMAP_PADDING + BITMAP_SIZE / 2) {
            camera.applyToCanvas(canvas)
            canvas.clipRect(-BITMAP_SIZE / 2, 0f, BITMAP_SIZE / 2, BITMAP_SIZE / 2)
            canvas.translate(-(BITMAP_PADDING + BITMAP_SIZE / 2), -(BITMAP_PADDING + BITMAP_SIZE / 2))
            canvas.drawBitmap(bitmap, BITMAP_PADDING, BITMAP_PADDING, paint)
        }
    }
}
