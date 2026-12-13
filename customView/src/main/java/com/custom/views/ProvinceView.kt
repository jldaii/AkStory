package com.custom.views

import android.animation.TypeEvaluator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.custom.dp

/** 显示资源列表中的地名，长名称按实际可用宽度缩小。 */
class ProvinceView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    /** 每次创建时读取当前语言的行政区名称，顺序由资源数组决定。 */
    private val names = resources.getStringArray(R.array.province_names).toList()

    /** 当前语言对应的离散估值器。 */
    private val evaluator = ProvinceEvaluator(names)

    /** 居中对齐的复用画笔，字号在绘制前按文本宽度调整。 */
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    /** 显示中的名称，只在名称变化后请求重绘。 */
    var province = names.first()
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    /** 在首尾地名之间定位动画进度，允许拖动和回放。 */
    fun seek(fraction: Float) {
        province = evaluator.evaluate(fraction, names.first(), names.last())
    }

    /** 使用字体的上下边界修正基线，使中英文都在画布中间。 */
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        paint.textSize = 48.dp
        val available = (width - 32.dp).coerceAtLeast(1f)
        val actual = paint.measureText(province)
        if (actual > available) paint.textSize *= available / actual
        canvas.drawText(province, width / 2f, height / 2f - (paint.ascent() + paint.descent()) / 2f, paint)
    }
}

/** @property provinces 当前语言下按轮播顺序排列的地名。 */
class ProvinceEvaluator(private val provinces: List<String>) : TypeEvaluator<String> {
    /** 按进度取离散索引，超出范围时限制到端点，未找到地名时保留起点。 */
    override fun evaluate(fraction: Float, startValue: String, endValue: String): String {
        val start = provinces.indexOf(startValue)
        val end = provinces.indexOf(endValue)
        if (start < 0 || end < 0) return startValue
        return provinces[start + ((end - start) * fraction.coerceIn(0f, 1f)).toInt()]
    }
}
