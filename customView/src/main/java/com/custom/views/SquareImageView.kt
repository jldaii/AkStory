package com.custom.views

import android.content.Context
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatImageView
import com.custom.dp

/** 在父布局允许的范围内优先使用正方形，不覆盖父布局传入的固定尺寸。 */
class SquareImageView(context: Context, attrs: AttributeSet?) : AppCompatImageView(context, attrs) {
    /** 单边固定时优先采用该边，双边自适应时取图片和父布局允许的较小边。 */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val desired = when {
            MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY -> measuredWidth
            MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY -> measuredHeight
            else -> minOf(measuredWidth, measuredHeight).takeIf { it > 0 } ?: 100.dp.toInt()
        }
        val size = minOf(resolveSize(desired, widthMeasureSpec), resolveSize(desired, heightMeasureSpec))
        setMeasuredDimension(resolveSize(size, widthMeasureSpec), resolveSize(size, heightMeasureSpec))
    }
}
