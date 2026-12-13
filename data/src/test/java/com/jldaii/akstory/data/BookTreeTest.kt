package com.jldaii.akstory.data

import com.jldaii.akstory.core.model.FolderImport
import com.jldaii.akstory.domain.BookException
import com.jldaii.akstory.domain.BookProblem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

/** 用模拟文档提供者验证递归、异常隔离和取消语义。 */
class BookTreeTest {
    /** 所有子目录共用所选根目录的名称。 */
    private val root = TreeItem("root", "Novels", true)

    /** 深层图书归入一个分组，循环引用不重复扫描，未知格式不打开输入流。 */
    @Test fun nestedBooksShareOneFolderAndFailuresAreIsolated() = runTest {
        val rows = mapOf(
            "root" to listOf(TreeItem("a", "Hello.TXT", false), TreeItem("b", "Not a book.png", false),
                TreeItem("sub", "Sub", true), TreeItem("lost", "Offline", true)),
            "sub" to listOf(root, TreeItem("bad", "Invalid.epub", false), TreeItem("copy", "Copy.txt", false),
                TreeItem("deeper", "Deep", true)),
            "deeper" to listOf(TreeItem("c", "World.Markdown", false), TreeItem("d", "._World.Markdown", false)),
        )
        val opened = mutableListOf<String>()
        val progress = mutableListOf<FolderImport>()
        val result = importTree(root, { rows.getValue(it) }, progress::add) { item ->
            opened.add(item.id)
            when (item.id) {
                "bad" -> error("bad book")
                "copy" -> null
                else -> 17L
            }
        }
        assertEquals(listOf("a", "bad", "copy", "c"), opened)
        assertEquals(FolderImport("Novels", 17L, 2, 1, 2, 2, listOf("Invalid.epub", "Offline")), result)
        assertEquals(0, progress.first().added)
        assertEquals(2, progress.last().added)
    }

    /** 空目录、全部重复和无权读取是三种不同结果，均不创建多余分组。 */
    @Test fun noNewBookDoesNotInventADestination() = runTest {
        val empty = importTree(root, { emptyList() }, {}) { error("no files") }
        assertEquals(FolderImport("Novels"), empty)
        val repeated = importTree(root, { listOf(TreeItem("x", "Same.pdf", false)) }, {}) { null }
        assertEquals(FolderImport("Novels", duplicates = 1), repeated)
        try {
            importTree(root, { throw SecurityException() }, {}) { error("no files") }
            fail("Expected access error")
        } catch (error: BookException) {
            assertEquals(BookProblem.UNAVAILABLE, error.reason)
        }
    }

    /** 取消信号直接传播，不记为损坏文件，也不继续读取剩余图书。 */
    @Test fun cancellationStopsBeforeTheNextBook() = runTest {
        var attempts = 0
        val items = List(4) { TreeItem(it.toString(), "Book.txt", false) }
        try {
            importTree(root, { items }, {}) {
                attempts++
                if (attempts == 2) throw CancellationException()
                5L
            }
            fail("Expected cancellation")
        } catch (_: CancellationException) {
            assertEquals(2, attempts)
        }
    }
}
