package com.custom.views

import android.content.Context
import android.util.AttributeSet
import android.view.ViewGroup
import androidx.core.view.children
import androidx.core.view.isGone

/** 自动换行的标签容器，以子控件测量宽度和外边距确定换行位置。 */
class TagLayout(context: Context, attrs: AttributeSet?) : ViewGroup(context, attrs) {
    /** 无显式布局参数时使用标签内容大小。 */
    override fun generateDefaultLayoutParams() =
        MarginLayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)

    /** 从 XML 读取宽高与外边距。 */
    override fun generateLayoutParams(attrs: AttributeSet) = MarginLayoutParams(context, attrs)

    /** 将调用方提供的普通布局参数转换为可读取外边距的参数。 */
    override fun generateLayoutParams(p: LayoutParams) = MarginLayoutParams(p)

    /** 确保排版过程能安全访问每个标签的外边距。 */
    override fun checkLayoutParams(p: LayoutParams) = p is MarginLayoutParams

    /** 首先测量可见子项，再使用与布局相同的算法计算所需总尺寸。 */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        children.filter { !it.isGone }.forEach {
            measureChildWithMargins(it, widthMeasureSpec, 0, heightMeasureSpec, 0)
        }
        val limit = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) Int.MAX_VALUE
            else MeasureSpec.getSize(widthMeasureSpec)
        val (width, height) = arrange(limit, false)
        setMeasuredDimension(resolveSize(width, widthMeasureSpec), resolveSize(height, heightMeasureSpec))
    }

    /** 根据最终宽度按行放置所有未隐藏的标签。 */
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        arrange(r - l, true)
    }

    /** 返回包含内边距的内容宽高，仅在布局阶段写入子项位置。 */
    private fun arrange(limit: Int, place: Boolean): Pair<Int, Int> {
        var x = paddingLeft
        var y = paddingTop
        var rowHeight = 0
        var maxX = x
        for (child in children) {
            if (child.isGone) continue
            val lp = child.layoutParams as MarginLayoutParams
            val required = child.measuredWidth + lp.leftMargin + lp.rightMargin
            if (x > paddingLeft && x + required > limit - paddingRight) {
                x = paddingLeft
                y += rowHeight
                rowHeight = 0
            }
            val left = x + lp.leftMargin
            val top = y + lp.topMargin
            if (place) child.layout(left, top, left + child.measuredWidth, top + child.measuredHeight)
            x += required
            maxX = maxOf(maxX, x)
            rowHeight = maxOf(rowHeight, child.measuredHeight + lp.topMargin + lp.bottomMargin)
        }
        return (maxX + paddingRight) to (y + rowHeight + paddingBottom)
    }
}
