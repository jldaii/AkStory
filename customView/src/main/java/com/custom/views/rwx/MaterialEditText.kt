package com.custom.views.rwx

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatEditText
import androidx.core.content.withStyledAttributes
import com.custom.dp
import com.custom.views.R

class MaterialEditText(context: Context, attrs: AttributeSet? = null) : AppCompatEditText(context, attrs) {

    /** 浮动标签的文字大小，单位为像素。 */
    val TEXT_SIZE = 12.dp

    /** 标签与输入内容之间的间距。 */
    val TEXT_MARGIN = 8.dp

    /** 标签基线相对输入框左边界的偏移。 */
    val HORIZONTAL_OFFSET = 5.dp

    /** 标签完全展开时的基线纵坐标。 */
    val VERTICAL_OFFSET = 18.dp

    /** 浮动标签从隐藏到显示的移动距离。 */
    val EXTRA_VERTICAL_OFFSET = 16.dp

    /** 独立绘制标签的画笔，颜色由宿主主题提供。 */
    val paintLabel = Paint(Paint.ANTI_ALIAS_FLAG)

    /** 输入状态是否已触发标签显示，避免重复启动动画。 */
    private var floatingLabelShown = false

    /** 同时控制标签透明度和位置的动画进度。 */
    var floatingLabelFraction = 0f
        set(value) {
            field = value
            invalidate()
        }

    /** 演示标签显隐，输入清空时反向播放。 */
    val animator by lazy {
        ValueAnimator.ofFloat(0f, 1f).apply {
            addUpdateListener { floatingLabelFraction = it.animatedValue as Float }
        }
    }

    /** 是否开启浮动提示，状态改变时调整输入框顶部留白。 */
    var useFloatingLabel = false
        set(value) {
            if (field != value) {
                field = value
                if (field) {
                    setPadding(
                        paddingLeft,
                        (paddingTop + TEXT_SIZE + TEXT_MARGIN).toInt(),
                        paddingRight,
                        paddingBottom
                    )
                } else {
                    setPadding(
                        paddingLeft,
                        (paddingTop - TEXT_SIZE - TEXT_MARGIN).toInt(),
                        paddingRight,
                        paddingBottom
                    )
                }
            }
        }

    init {
        paintLabel.textSize = TEXT_SIZE

        context.withStyledAttributes(attrs, R.styleable.MaterialEditText) {
            useFloatingLabel = getBoolean(R.styleable.MaterialEditText_useFloatingLabel, true)
        }
    }

    /** 在输入由空到非空或清空时切换标签动画。 */
    override fun onTextChanged(
        text: CharSequence?,
        start: Int,
        lengthBefore: Int,
        lengthAfter: Int
    ) {
        super.onTextChanged(text, start, lengthBefore, lengthAfter)

        if (!useFloatingLabel) return
        if (floatingLabelShown && text.isNullOrEmpty()) {
            floatingLabelShown = false

            animator.reverse()
        } else if (!floatingLabelShown && !text.isNullOrEmpty()) {
            floatingLabelShown = true
            animator.start()
        }
    }

    /** 在原生输入内容上方按进度绘制渐显上移的标签。 */
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!useFloatingLabel || hint == null) return
        paintLabel.alpha = (floatingLabelFraction * 0xff).toInt()
        val currentVerticalValue =
            VERTICAL_OFFSET + EXTRA_VERTICAL_OFFSET * (1 - floatingLabelFraction)
        canvas.drawText(hint.toString(), HORIZONTAL_OFFSET, currentVerticalValue, paintLabel)
    }
}
