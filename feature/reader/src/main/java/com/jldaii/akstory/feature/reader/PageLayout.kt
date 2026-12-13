package com.jldaii.akstory.feature.reader

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import com.jldaii.akstory.core.model.*

/**
 * 页首锚点稳定于原文，不依赖当前屏幕的行数和宽度。
 * @property index 内容块编号。
 * @property char 首个可见字符在该块中的 UTF-16 偏移。
 */
internal data class Cursor(val index: Int, val char: Int = 0)

/**
 * 文本块在本页可见的一组完整行。
 * @property text 包含自动换行和字形的真实测量结果。
 * @property start 首行编号。
 * @property end 尾行编号，含该行。
 * @property y 对应本页的顶部坐标。
 */
internal data class Lines(val text: TextLayoutResult, val start: Int, val end: Int, val y: Float) {
    /** 为读屏服务提供本页内容而非整章内容。 */
    val visible: String get() = text.layoutInput.text.text.substring(text.getLineStart(start), text.getLineEnd(end))

    /** 复用测量结果绘制，段落跨页时仅裁出本页行。 */
    fun draw(scope: DrawScope) = with(scope) {
        val top = text.getLineTop(start)
        clipRect(top = y, bottom = y + text.getLineBottom(end) - top) {
            drawText(text, topLeft = Offset(0f, y - top))
        }
    }
}

/**
 * @property first 本页第一个可见字符。
 * @property next 下一页的第一个字符，末页为空。
 * @property lines 按阅读顺序排好的行，独立图片页为空。
 */
internal data class Leaf(val first: Cursor, val next: Cursor?, val lines: List<Lines>)

/**
 * 按视口即时计算邻页，打开长篇小说无需预排全书。
 * @property parts 已按阅读顺序排列的正文。
 * @property style 字号、行高、纸张和墨色。
 * @property font 当前有效字体。
 * @property measurer 缓存邻近段落的文字测量器。
 * @property width 去掉页边距后的可排版宽度，单位像素。
 * @property height 扣除页眉和页脚后的可用高度，单位像素。
 * @property gap 段间距，单位像素。
 * @property hit 当前选中的全文检索命中。
 */
internal class PageLayout(
    private val parts: List<BookPart>, private val style: ReaderStyle, private val font: FontFamily,
    private val measurer: TextMeasurer, private val width: Int, private val height: Int,
    private val gap: Float, private val hit: Hit?,
) {
    /** 前后翻动复用完全相同的页界，缓存有界且随字号、视口改变整体失效。 */
    private val previous = object : LinkedHashMap<Cursor, Cursor>() {
        /** 仅保留最近的阅读路径。 */
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Cursor, Cursor>?) = size > 256
    }

    /** 图片和固定版面的 PDF 独占一页。 */
    private fun image(i: Int) = parts[i].kind == PartKind.IMAGE || parts[i].kind == PartKind.PDF

    /** 使用与画布相同的字体和像素边界测量，每次只测量参与本页的段落。 */
    private fun measure(i: Int): TextLayoutResult {
        val heading = parts[i].kind == PartKind.HEADING
        val size = style.size + if (heading) 6 else 0
        return measurer.measure(markedText(parts, i, hit), TextStyle(
            color = style.foreground, fontSize = size.sp, fontFamily = font,
            fontWeight = if (heading) FontWeight.Bold else FontWeight.Normal,
            lineHeight = (size * style.spacing / 100f).sp,
        ), constraints = Constraints(maxWidth = width.coerceAtLeast(1)))
    }

    /** 根据段内字符找到上一条排版边界，字体变化后保留原来的阅读语境。 */
    private fun TextLayoutResult.lineAt(offset: Int) =
        getLineForOffset(offset.coerceIn(0, (layoutInput.text.length - 1).coerceAtLeast(0)))

    /** 从锚点向下排版，章节独立起页，不在行中间截断。 */
    fun page(cursor: Cursor): Leaf {
        var i = cursor.index
        if (image(i)) return Leaf(Cursor(i), if (i < parts.lastIndex) Cursor(i + 1) else null, emptyList())
        val lines = mutableListOf<Lines>()
        var y = 0f
        var first = cursor
        var next: Cursor? = null
        while (i < parts.size) {
            if (lines.isNotEmpty() && (image(i) || parts[i].kind == PartKind.HEADING)) {
                next = Cursor(i)
                break
            }
            val text = measure(i)
            val start = if (i == cursor.index) text.lineAt(cursor.char) else 0
            if (lines.isEmpty()) first = Cursor(i, text.getLineStart(start))
            val top = text.getLineTop(start)
            var end = start - 1
            while (end + 1 < text.lineCount && y + text.getLineBottom(end + 1) - top <= height) end++
            if (end < start && lines.isEmpty()) end = start
            if (end >= start) lines.add(Lines(text, start, end, y))
            if (end < text.lineCount - 1) {
                next = Cursor(i, text.getLineStart(end + 1))
                break
            }
            y += text.getLineBottom(end) - top + gap
            i++
        }
        if (next != null) previous[next] = first
        return Leaf(first, next, lines)
    }

    /** 跳转至任意书签后也能逆向排版上一页，避免通过整书计数推算。 */
    fun before(at: Cursor): Cursor? {
        previous[at]?.let { return it }
        var index = if (at.char > 0) at.index else at.index - 1
        var remaining = height.toFloat()
        var result: Cursor? = null
        while (index >= 0) {
            if (image(index)) return result ?: Cursor(index)
            val text = measure(index)
            val end = if (index == at.index) text.lineAt(at.char) - 1 else text.lineCount - 1
            if (end < 0) return result
            var start = end + 1
            while (start > 0 && text.getLineBottom(end) - text.getLineTop(start - 1) <= remaining) start--
            if (start > end) return result ?: Cursor(index, text.getLineStart(end))
            result = Cursor(index, text.getLineStart(start))
            if (start > 0 || parts[index].kind == PartKind.HEADING) break
            remaining -= text.getLineBottom(end) - text.getLineTop(start) + gap
            index--
        }
        return result
    }
}
