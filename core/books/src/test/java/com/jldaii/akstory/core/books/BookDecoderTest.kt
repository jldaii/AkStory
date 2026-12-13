package com.jldaii.akstory.core.books

import com.jldaii.akstory.core.model.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 每项测试通过真实写入和再打开验证导入结果，不依赖外部书源。 */
class BookDecoderTest {
    /** 各用例使用独立的暂存目录。 */
    @get:Rule val temp = TemporaryFolder()

    /** 模拟系统选择器复制后的源文件与回读流程。 */
    private fun parse(ext: String, bytes: ByteArray): Pair<Publication, List<BookPart>> {
        val root = temp.newFolder()
        val source = File(root, "source").apply { writeBytes(bytes) }
        val result = BookDecoder.prepare(source, BookDecoder.format("sample.$ext"), "sample", root)
        return result to BookDecoder.load(root, result.count)
    }

    /** 生成带目录的最小 ZIP 测试文档。 */
    private fun archive(vararg entries: Pair<String, String>): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            entries.forEach { (path, value) ->
                zip.putNextEntry(ZipEntry(path))
                zip.write(value.toByteArray())
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    /** 新旧中文编码、跨块代理对和章节识别。 */
    @Test fun textEncodingsAndChapters() {
        for (encoding in listOf("UTF-8", "UTF-16", "GB18030", "GBK")) {
            val result = parse("txt", "第十二章 过江\n春江潮水连海平".toByteArray(charset(encoding))).second
            assertEquals(PartKind.HEADING, result.first().kind)
            assertEquals("春江潮水连海平", result.last().value)
        }
        val original = "字".repeat(419) + "🌙".repeat(300)
        assertEquals(original, parse("TXT", original.toByteArray()).second.joinToString("") { it.value })
    }

    /** 按 spine 排序、保留插图并拒绝外部图片与活动内容。 */
    @Test fun epubFollowsReadingOrder() {
        val file = archive(
            "META-INF/container.xml" to """<container><rootfile full-path="OPS/book.opf"/></container>""",
            "OPS/book.opf" to """<package><metadata><dc:title>潮声</dc:title><dc:creator>船长</dc:creator></metadata>
                <manifest><item id="a" href="a.xhtml"/><item id="b" href="text/b%20c.xhtml"/></manifest>
                <spine><itemref idref="b"/><itemref idref="a"/></spine></package>""",
            "OPS/a.xhtml" to "<p>结尾</p>",
            "OPS/text/b c.xhtml" to """<h1>开场</h1><p>风<em>起</em></p><script>bad()</script>
                <img src="../cover.png"/><img src="https://invalid.example/track.png"/><img src="../../../../out.jpg"/>""",
            "OPS/cover.png" to "local",
        )
        val (info, parts) = parse("EPUB", file)
        assertEquals("潮声", info.title)
        assertEquals("船长", info.author)
        assertEquals(listOf("开场", "风起", "结尾"), parts.filter { it.kind != PartKind.IMAGE }.map { it.value })
        assertEquals("local", File(parts.single { it.kind == PartKind.IMAGE }.value).readText())
    }

    /** 文字结构保留，网页脚本不会混入阅读内容。 */
    @Test fun lightweightFormats() {
        val md = parse("md", "# 拾光\n\n星**河**".toByteArray()).second
        assertEquals(PartKind.HEADING, md.first().kind)
        assertEquals("星河", md.last().value)
        val html = parse("html", "<title>T</title><p>a &amp; b</p><script>alert(1)</script>".toByteArray())
        assertEquals("T", html.first.title)
        assertEquals("a & b", html.second.single().value)
        val fb2 = parse("fb2", "<FictionBook><body><section><title><p>一</p></title><p>风</p></section></body></FictionBook>".toByteArray())
        assertEquals(listOf("一", "风"), fb2.second.map { it.value })
    }

    /** Word 分散在多个 run 中的文字仍归属于同一段。 */
    @Test fun wordParagraphs() {
        val file = archive("word/document.xml" to """<w:document><w:body><w:p><w:pPr><w:pStyle w:val="Heading1"/>
            </w:pPr><w:r><w:t>风</w:t></w:r><w:r><w:t>声</w:t></w:r></w:p></w:body></w:document>""")
        assertEquals(BookPart(PartKind.HEADING, "风声"), parse("docx", file).second.single())
    }

    /** 漫画按文件名中的自然数排序，图片路径由导入器重新编号。 */
    @Test fun naturalComicOrder() {
        val entries = archive("10.jpg" to "ten", "2.jpg" to "two", "1.jpg" to "one")
        assertEquals(listOf("one", "two", "ten"), parse("cbz", entries).second.map { File(it.value).readText() })
    }

    /** 生成最小 Palm 数据库，包含一条正文记录。 */
    private fun palm(method: Int, drm: Int, body: ByteArray): ByteArray {
        val data = ByteBuffer.allocate(400 + body.size)
        data.position(60)
        data.put("BOOKMOBI".toByteArray())
        data.position(76)
        data.putShort(2).putInt(100).putInt(0).putInt(400)
        data.position(100)
        data.putShort(method.toShort()).putShort(0).putInt(body.size).putShort(1).putShort(4096).putShort(drm.toShort())
        data.position(116)
        data.put("MOBI".toByteArray()).putInt(232).putInt(2).putInt(65001)
        data.position(400)
        data.put(body)
        return data.array()
    }

    /** 校验 PalmDOC 的回溯复制与常见压缩格式，跳过受保护文件。 */
    @Test fun kindleAndProtection() {
        assertEquals("abcabc", String(palmDoc(byteArrayOf(97, 98, 99, -128, 24))))
        val content = "<p>Chapter 1</p><p>Wind</p>".toByteArray()
        for (ext in listOf("mobi", "azw", "azw3")) {
            for (method in listOf(1, 2)) assertEquals("Wind", parse(ext, palm(method, 0, content)).second.last().value)
        }
        assertEquals(Failure.PROTECTED,
            assertThrows(DecodeError::class.java) { parse("mobi", palm(2, 1, content)) }.failure)
    }

    /** 超限、空文档与不支持的格式均明确失败。 */
    @Test fun rejectsBadInput() {
        assertThrows(DecodeError::class.java) { parse("txt", byteArrayOf()) }
        assertThrows(DecodeError::class.java) { parse("exe", byteArrayOf()) }
        assertThrows(DecodeError::class.java) { parse("epub", archive("META-INF/rights.xml" to "drm")) }
        assertThrows(DecodeError::class.java) { ByteArray(21).inputStream().copyBounded(java.io.ByteArrayOutputStream(), 20) }
    }
}
