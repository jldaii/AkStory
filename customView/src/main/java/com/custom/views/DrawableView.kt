package com.custom.views

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.View
import com.custom.dp
import com.custom.drawable.MeshDrawable

class DrawableView(context: Context?, attrs: AttributeSet?) : View(context, attrs) {

    /** 在当前绘制边界内平铺网格的图形。 */
    val drawable = MeshDrawable()

    /** 按可用尺寸设置网格边界再委托给 Drawable。 */
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        drawable.setBounds(20.dp.toInt(), 20.dp.toInt(), width - 20.dp.toInt(), height - 20.dp.toInt())
        drawable.draw(canvas)
    }
}
