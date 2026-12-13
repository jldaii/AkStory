package com.custom.views

import android.content.Context
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.annotation.ColorInt

/** 单色演示从宿主获取画笔颜色，应用内切换外观时不依赖系统夜间模式。 */
abstract class SingleColorView(context: Context?, attrs: AttributeSet?) : View(context, attrs) {
    /** 子类复用同一支画笔，切换颜色时保留笔触、位置和动画进度。 */
    protected val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** 当前画笔的 ARGB 颜色，仅在实际变化时请求下一帧。 */
    @get:ColorInt
    var drawingColor: Int
        get() = paint.color
        set(value) {
            if (paint.color != value) {
                paint.color = value
                invalidate()
            }
        }
}
