package com.jldaii.akstory.core.books

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser
import java.net.URLDecoder
import java.util.zip.ZipFile
import kotlin.io.encoding.Base64

/** 按本地名称匹配，兼容带命名空间前缀的电子书。 */
private val Element.tag: String get() = normalName().substringAfterLast(':')

/** XML 只构建内存树，不加载外部实体、图片或样式。 */
private fun xml(text: String) = Jsoup.parse(text, "", Parser.xmlParser())

/** 获取首个指定名称的元素，忽略 OPF 和 Word 的命名空间前缀。 */
private fun Element.firstTag(name: String) = getAllElements().firstOrNull { it.tag == name }

/** 文字边界决定语义分段，行内强调与链接的文字继续属于原段落。 */
private val breaks = setOf("p", "div", "section", "article", "li", "tr", "blockquote", "br", "hr",
    "header", "footer", "pre", "figure", "figcaption", "pagebreak", "poem", "v", "subtitle")

/** 遍历可见标题、正文和插图；脚本、表单、样式与可执行内容均不进入阅读器。 */
private fun BookWriter.walk(root: Element, picture: (Element) -> Unit) {
    val line = StringBuilder()
    /** 在块级边界写出累积的行内文本。 */
    fun emit() {
        if (line.isNotEmpty()) {
            text(line.toString().replace(Regex("""[\s\u00a0]+"""), " "))
            line.setLength(0)
        }
    }
    /** 限制递归层数，防止畸形 HTML 耗尽调用栈。 */
    fun visit(node: Node, depth: Int) {
        limit(depth < 128)
        when (node) {
            is TextNode -> line.append(node.wholeText)
            is Element -> {
                val tag = node.tag
                if (tag in listOf("head", "style", "script", "noscript", "iframe", "object", "form", "binary") ||
                    node.hasAttr("hidden")) return
                if (tag in listOf("h1", "h2", "h3", "h4", "h5", "h6", "title")) {
                    emit()
                    text(node.text(), true)
                    return
                }
                if (tag == "img" || tag == "image") {
                    emit()
                    picture(node)
                    return
                }
                if (tag in breaks) emit()
                if (tag == "td") line.append(' ')
                node.childNodes().forEach { visit(it, depth + 1) }
                if (tag in breaks) emit()
            }
        }
    }
    visit(root, 0)
    emit()
}

/** 静态 HTML 与 Markdown 共用正文提取器，默认禁止加载任何外链。 */
internal fun BookWriter.html(source: String, standalone: Boolean = true, picture: (Element) -> Unit = {}) {
    val doc = Jsoup.parse(source)
    if (standalone && title.isBlank()) title = doc.title()
    walk(doc.body(), picture)
}

/** FB2 标题、正文和按编号引用的内嵌插图。 */
internal fun BookWriter.fiction(source: String) {
    val root = xml(source)
    val info = root.firstTag("title-info")
    title = info?.firstTag("book-title")?.text().orEmpty()
    author = info?.firstTag("author")?.children()?.joinToString(" ") { it.text() }.orEmpty()
    val blobs = root.getAllElements().filter { it.tag == "binary" }.associateBy { it.id() }
    root.getAllElements().filter { it.tag == "body" }.forEach { section ->
        walk(section) { element ->
            val id = element.attributes().firstOrNull { it.key.substringAfterLast(':') == "href" }
                ?.value?.removePrefix("#")
            val binary = blobs[id]
            if (binary != null && id != null) image(id) { Base64.Mime.decode(binary.text()).inputStream() }
        }
    }
}

/** 在 ZIP 内解析引用，保留字面加号，拒绝绝对路径、外部协议和越过根目录的相对路径。 */
private fun resolve(base: String, href: String): String? {
    val path = URLDecoder.decode(href.substringBefore('#').substringBefore('?').replace("+", "%2B"), "UTF-8")
    if (path.isBlank() || path.startsWith('/') || ':' in path || '\\' in path) return null
    val stack = mutableListOf<String>()
    for (part in (base.substringBeforeLast('/', "") + "/" + path).split('/')) {
        when (part) {
            "", "." -> Unit
            ".." -> if (stack.isEmpty()) return null else stack.removeAt(stack.lastIndex)
            else -> stack.add(part)
        }
    }
    return stack.joinToString("/")
}

/** 常见 Android 栅格图片，内嵌 SVG 不作为脚本或网页执行。 */
private fun String.isRaster() = substringAfterLast('.').lowercase() in
    setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")

/**
 * 压缩包在原地按需读取，禁止整体展开不受信任的目录结构。
 * @property zip 已打开的本地文件。
 * @property out 规范化的内容写入端。
 */
internal class Archive(private val zip: ZipFile, private val out: BookWriter) {
    /** 跨章节限制解压文本总量，重复引用也计入配额。 */
    private var total = 0L

    /** 选择文档结构并限制文件数量。 */
    fun read(format: String) {
        limit(zip.size() <= 25_000)
        when (format) {
            "EPUB" -> epub()
            "DOCX" -> word()
            "CBZ" -> comics()
        }
    }

    /** 单个标记文档也限制体积，避免在构建 DOM 时占满堆。 */
    private fun readText(name: String): String {
        val entry = zip.getEntry(name) ?: throw DecodeError(Failure.BROKEN)
        val max = minOf(8L shl 20, (48L shl 20) - total)
        limit(entry.size <= max)
        val buffer = java.io.ByteArrayOutputStream()
        total += zip.getInputStream(entry).use { it.copyBounded(buffer, max) }
        return decode(buffer.toByteArray())
    }

    /** 不存在或不支持的可选插图不影响其余正文。 */
    private fun picture(path: String?) {
        if (path == null || !path.isRaster()) return
        val entry = zip.getEntry(path) ?: return
        out.image(path) { zip.getInputStream(entry) }
    }

    /** EPUB 2/3 按 OPF spine 读取，不依赖 ZIP 顺序或文件名。 */
    private fun epub() {
        if (zip.getEntry("META-INF/rights.xml") != null) throw DecodeError(Failure.PROTECTED)
        if (zip.getEntry("META-INF/encryption.xml") != null) {
            val encrypted = xml(readText("META-INF/encryption.xml"))
            if (encrypted.getAllElements().any { it.tag == "cipherreference" &&
                    !it.attr("URI").substringAfterLast('.').lowercase().let { ext ->
                        ext in setOf("ttf", "otf", "woff", "woff2")
                    } }) throw DecodeError(Failure.PROTECTED)
        }
        val path = xml(readText("META-INF/container.xml")).firstTag("rootfile")?.attr("full-path")
            ?: throw DecodeError(Failure.BROKEN)
        val opf = xml(readText(path))
        out.title = opf.firstTag("title")?.text().orEmpty()
        out.author = opf.firstTag("creator")?.text().orEmpty()
        val manifest = opf.getAllElements().filter { it.tag == "item" }.associateBy { it.id() }
        val spine = opf.firstTag("spine") ?: throw DecodeError(Failure.BROKEN)
        val refs = spine.children().filter { it.tag == "itemref" }
        for (ref in refs) {
            val item = manifest[ref.attr("idref")] ?: throw DecodeError(Failure.BROKEN)
            val chapter = resolve(path, item.attr("href")) ?: throw DecodeError(Failure.BROKEN)
            if (chapter.isRaster()) {
                picture(chapter)
                continue
            }
            out.html(readText(chapter), standalone = false) { element ->
                val link = element.attr("src").ifEmpty { element.attr("xlink:href") }.ifEmpty { element.attr("href") }
                picture(resolve(chapter, link))
            }
        }
    }

    /** Word 正文按段落和行内顺序提取，识别标题样式与文档关系中的内嵌图片。 */
    private fun word() {
        if (zip.getEntry("docProps/core.xml") != null) {
            val info = xml(readText("docProps/core.xml"))
            out.title = info.firstTag("title")?.text().orEmpty()
            out.author = info.firstTag("creator")?.text().orEmpty()
        }
        val doc = "word/document.xml"
        val rel = "word/_rels/document.xml.rels"
        val images = if (zip.getEntry(rel) == null) emptyMap() else
            xml(readText(rel)).getAllElements().filter { it.tag == "relationship" }
                .associate { it.attr("Id") to resolve(doc, it.attr("Target")) }
        for (p in xml(readText(doc)).getAllElements().filter { it.tag == "p" }) {
            val style = p.firstTag("pstyle")?.attr("w:val").orEmpty()
            val heading = style.startsWith("heading", true) || style.startsWith("标题") || style == "Title"
            val row = StringBuilder()
            p.getAllElements().forEach { child ->
                when (child.tag) {
                    "t" -> row.append(child.wholeText())
                    "tab", "br" -> row.append(' ')
                    "blip" -> {
                        out.text(row.toString(), heading)
                        row.setLength(0)
                        picture(images[child.attr("r:embed")])
                    }
                }
            }
            out.text(row.toString(), heading)
        }
    }

    /** 数字按自然顺序排列，避免第十页排在第二页之前。 */
    private fun comics() {
        val digits = Regex("""\d+""")
        zip.entries().asSequence().filter { !it.isDirectory && it.name.isRaster() &&
            !it.name.startsWith("__MACOSX/") && !it.name.substringAfterLast('/').startsWith('.') }
            .map { it.name }.sortedBy { name -> digits.replace(name.lowercase()) { it.value.padStart(18, '0') } }
            .forEach { picture(it) }
    }
}
