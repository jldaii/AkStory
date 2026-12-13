package com.custom.views

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.withSave
import com.custom.dp

class CameraPageTurningAnmView(context: Context?, attrs: AttributeSet?) : View(context, attrs) {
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

    /** 折线上半部分绕 X 轴的角度，修改时重绘。 */
    var topFlip = 0f
        set(value) {
            field = value
            invalidate()
        }

    /** 折线下半部分绕 X 轴的角度，修改时重绘。 */
    var bottomFlip = 30f
        set(value) {
            field = value
            invalidate()
        }

    /** 折线在画面中的旋转角度，单位为度。 */
    var flipRotation = 0f
        set(value) {
            field = value
            invalidate()
        }

    init {
        camera.setLocation(0f, 0f, -6 * resources.displayMetrics.density)
    }

    /** 沿旋转折线裁切上下两半，独立投影并以视图中心对齐。 */
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.translate((width - BITMAP_SIZE) / 2 - BITMAP_PADDING, (height - BITMAP_SIZE) / 2 - BITMAP_PADDING)
        canvas.withSave {
            canvas.translate((BITMAP_PADDING + BITMAP_SIZE / 2), (BITMAP_PADDING + BITMAP_SIZE / 2))
            canvas.rotate(-flipRotation)
            camera.save()
            camera.rotateX(topFlip)
            camera.applyToCanvas(canvas)
            camera.restore()
            canvas.clipRect(-BITMAP_SIZE, -BITMAP_SIZE, BITMAP_SIZE, 0f)
            canvas.rotate(flipRotation)
            canvas.translate(
                -(BITMAP_PADDING + BITMAP_SIZE / 2),
                -(BITMAP_PADDING + BITMAP_SIZE / 2)
            )
            canvas.drawBitmap(bitmap, BITMAP_PADDING, BITMAP_PADDING, paint)
        }

        canvas.withSave {
            canvas.translate((BITMAP_PADDING + BITMAP_SIZE / 2), (BITMAP_PADDING + BITMAP_SIZE / 2))
            canvas.rotate(-flipRotation)
            camera.save()
            camera.rotateX(bottomFlip)
            camera.applyToCanvas(canvas)
            camera.restore()
            canvas.clipRect(-BITMAP_SIZE, 0f, BITMAP_SIZE, BITMAP_SIZE)
            canvas.rotate(flipRotation)
            canvas.translate(
                -(BITMAP_PADDING + BITMAP_SIZE / 2),
                -(BITMAP_PADDING + BITMAP_SIZE / 2)
            )
            canvas.drawBitmap(bitmap, BITMAP_PADDING, BITMAP_PADDING, paint)
        }
    }
}
