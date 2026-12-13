package com.jldaii.akstory.feature.reader

import com.jldaii.akstory.core.model.BookPart
import com.jldaii.akstory.core.model.PartKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** 纯逻辑测试覆盖手势阈值和检索边界，不依赖真实屏幕。 */
class ReadingTest {
    /** 短距离、回拉和误触回弹，明确的快速滑动只翻一页。 */
    @Test fun turnThreshold() {
        assertFalse(completeTurn(.04f, 1.5f))
        assertFalse(completeTurn(.19f, .12f))
        assertFalse(completeTurn(.4f, -1.2f))
        assertTrue(completeTurn(.1f, 1.05f))
        assertTrue(completeTurn(.45f, 0f))
    }

    /** 关键词跨越同段落的两个内部块时仍能命中和高亮。 */
    @Test fun acrossSplit() = runBlocking {
        val parts = listOf(BookPart(PartKind.HEADING, "序幕"), BookPart(PartKind.TEXT, "远处传来一阵潮"),
            BookPart(PartKind.CONTINUATION, "声，然后是风声。"))
        val matches = findMatches(parts, "潮声", 10) { error("Unexpected PDF") }
        val found = matches.shown.single()
        assertEquals("序幕", found.chapter)
        assertEquals(1, found.index)
        assertEquals(6, found.start)
        assertEquals(6, markedText(parts, 1, found).spanStyles.single().start)
        assertEquals(1, markedText(parts, 2, found).spanStyles.single().end)
    }

    /** 只限制摘录数量，全文仍搜索到最后一页，英文忽略大小写，路径不参与匹配。 */
    @Test fun fullCountAndTextLayer() = runBlocking {
        val parts = listOf(BookPart(PartKind.IMAGE, "WIND"), BookPart(PartKind.TEXT, "Wind WIND"),
            BookPart(PartKind.PDF, ""))
        val matches = findMatches(parts, "wind", 1) { "the wind" }
        assertEquals(3, matches.total)
        assertEquals("Wind", matches.shown.single().match)
        assertFalse(findMatches(parts.take(1), "wind", 1) { "" }.readable)
    }
}
