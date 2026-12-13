package com.jldaii.akstory.core.books

import com.jldaii.akstory.core.model.*
import org.commonmark.parser.Parser
import org.commonmark.renderer.html.HtmlRenderer
import java.io.*
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.util.Locale
import java.util.zip.ZipFile

/** 格式不匹配、受保护及资源超限分开提示。 */
enum class Failure { FORMAT, PROTECTED, LIMIT, BROKEN }

/** @property failure 无法导入的类型。 */
class DecodeError(val failure: Failure) : IOException()

/** 对所有压缩和非压缩来源执行同一资源边界。 */
internal fun limit(valid: Boolean) {
    if (!valid) throw DecodeError(Failure.LIMIT)
}

/** 写入时实时计数，不信任文件提供方或压缩包声明的长度。 */
fun InputStream.copyBounded(target: OutputStream, maximum: Long): Long {
    val buffer = ByteArray(32 * 1024)
    var written = 0L
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        written += count
        limit(written <= maximum)
        target.write(buffer, 0, count)
    }
    return written
}

/** 字符集优先采用 BOM 和严格 UTF-8，兼容中文旧版 TXT 的 GBK / GB18030。 */
internal fun decode(bytes: ByteArray): String {
    val bom = bytes.take(3).map { it.toInt() and 255 }
    if (bom.take(2) in listOf(listOf(255, 254), listOf(254, 255))) return String(bytes, Charsets.UTF_16)
    if (bom == listOf(239, 187, 191)) return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
    val header = String(bytes, 0, minOf(512, bytes.size), Charsets.ISO_8859_1)
    val encoding = Regex("""(?i)(?:encoding|charset)\s*=\s*["']?([a-z0-9_-]+)""").find(header)?.groupValues?.get(1)
    if (encoding != null && header.trimStart().startsWith("<") && Charset.isSupported(encoding)) {
        return String(bytes, charset(encoding))
    }
    if (header.count { it == '\u0000' } > header.length / 5) {
        return String(bytes, if (bytes[0].toInt() == 0) Charsets.UTF_16BE else Charsets.UTF_16LE)
    }
    for (encodingName in listOf("UTF-8", "GB18030", "windows-1252")) {
        try {
            return charset(encodingName).newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            // 只在当前字符集无法完整解析时尝试下一种编码。
        }
    }
    throw DecodeError(Failure.BROKEN)
}

/**
 * 导入后的书目摘要，正文按块写入私有目录。
 * @property title 书名。
 * @property author 作者。
 * @property count 可定位的内容块数。
 * @property cover 本地首张插图的相对文件名。
 */
data class Publication(val title: String, val author: String, val count: Int, val cover: String?)

/** 将可重排内容一次转换成顺序记录，复读无需重复解压或解析 HTML。 */
object BookDecoder {
    /** 单本导入时将不支持的格式转换成用户可见错误。 */
    fun format(name: String): String = formatOrNull(name) ?: throw DecodeError(Failure.FORMAT)

    /** 目录扫描复用单本导入的后缀表，避免打开图片、音频等无关文件。 */
    fun formatOrNull(name: String): String? = when (val ext = name.substringAfterLast('.', "").uppercase(Locale.ROOT)) {
        "TXT", "EPUB", "FB2", "DOCX", "PDF", "CBZ", "MOBI", "AZW", "AZW3" -> ext
        "MD", "MARKDOWN" -> "MD"
        "HTM", "HTML", "XHTML" -> "HTML"
        else -> null
    }

    /** 处理文字、压缩包和漫画；PDF 由系统隔离进程单独处理。 */
    fun prepare(file: File, format: String, fallback: String, directory: File): Publication =
        DataOutputStream(File(directory, "body").outputStream().buffered()).use { stream ->
            val output = BookWriter(directory, stream)
            when (format) {
                "EPUB", "DOCX", "CBZ" -> ZipFile(file).use { Archive(it, output).read(format) }
                "MOBI", "AZW", "AZW3" -> output.kindle(file)
                else -> {
                    limit(file.length() <= if (format == "TXT") 24L * 1024 * 1024 else 8L * 1024 * 1024)
                    val text = decode(file.readBytes())
                    if (text.take(2048).any { it == '\u0000' }) throw DecodeError(Failure.BROKEN)
                    when (format) {
                        "TXT" -> text.lineSequence().forEach { output.text(it) }
                        "HTML" -> output.html(text)
                        "FB2" -> output.fiction(text)
                        "MD" -> {
                            val root = Parser.builder().build().parse(text)
                            output.html(HtmlRenderer.builder().build().render(root))
                        }
                    }
                }
            }
            if (output.count == 0) throw DecodeError(Failure.BROKEN)
            Publication(output.title.ifBlank { fallback }.take(200), output.author.take(160), output.count, output.cover)
        }

    /** 读取内部记录时只接受本地生成的图片名称。 */
    fun load(directory: File, count: Int): List<BookPart> =
        DataInputStream(File(directory, "body").inputStream().buffered()).use { input ->
            List(count) {
                val kind = PartKind.entries[input.readUnsignedByte()]
                val text = input.readUTF()
                if (kind != PartKind.IMAGE) BookPart(kind, text) else {
                    require(text.matches(Regex("""img\d+""")))
                    BookPart(kind, File(directory, text).absolutePath)
                }
            }
        }
}

/** @property directory 临时输出目录。 @property stream 内容序列，随一次完整导入提交。 */
internal class BookWriter(private val directory: File, private val stream: DataOutputStream) {
    /** 书内元数据优先于文件名。 */
    var title = ""
    /** 作者缺失时交给界面省略。 */
    var author = ""
    /** 包含插图在内的块数。 */
    var count = 0
        private set
    /** 用作书架封面的首张本地图片。 */
    var cover: String? = null
        private set
    /** 限制整书正文，避免导入成功后无法在小内存设备上打开。 */
    private var length = 0
    /** 所有落盘图片累计字节数。 */
    private var bytes = 0L
    /** 重复引用同一张图片时复用本地文件。 */
    private val images = mutableMapOf<String, String>()
    /** 常见中文章节、英文卷章及序言。 */
    private val chapter = Regex("""(?i)^(?:第[〇零一二三四五六七八九十百千万两0-9０-９]+[卷章节篇回部集]|(?:chapter|part|book)\s+[0-9ivxlcdm]+(?:\b|[.:])|序章|序言|前言|后记|尾声|楔子|番外|prologue|epilogue)""")

    /** 在完整字符或标点后切分长段，保持锚点稳定且避免一次排版整本书。 */
    fun text(raw: String, heading: Boolean = false) {
        val line = raw.trim()
        if (line.isEmpty()) return
        length += line.length
        limit(length <= 12_000_000)
        val isTitle = heading || (line.length <= 90 && chapter.containsMatchIn(line))
        var start = 0
        while (start < line.length) {
            var end = minOf(start + 420, line.length)
            if (end < line.length) {
                val stop = line.lastIndexOfAny("。！？；.?! \n".toCharArray(), end - 1)
                if (stop > start + 220) end = stop + 1
                if (line[end - 1].isHighSurrogate()) end--
            }
            write(when {
                start > 0 -> PartKind.CONTINUATION
                isTitle -> PartKind.HEADING
                else -> PartKind.TEXT
            }, line.substring(start, end))
            start = end
        }
    }

    /** 仅使用编号生成落盘文件名，书内的相对路径从不直接参与磁盘写入。 */
    fun image(key: String, source: () -> InputStream) {
        val name = images.getOrPut(key) {
            limit(images.size < 5000)
            val filename = "img" + images.size
            val file = File(directory, filename)
            source().use { input ->
                file.outputStream().use { bytes += input.copyBounded(it, minOf(32L shl 20, (512L shl 20) - bytes)) }
            }
            if (file.length() == 0L) return
            if (cover == null) cover = filename
            filename
        }
        write(PartKind.IMAGE, name)
    }

    /** 二进制类型标记和带长度的 UTF 记录便于快速重读。 */
    private fun write(kind: PartKind, value: String) {
        limit(++count <= 220_000)
        stream.writeByte(kind.ordinal)
        stream.writeUTF(value)
    }
}
