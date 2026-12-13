package com.jldaii.akstory.data

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.provider.OpenableColumns
import androidx.core.net.toUri
import com.jldaii.akstory.core.books.*
import com.jldaii.akstory.core.database.*
import com.jldaii.akstory.core.datastore.ReaderPreferences
import com.jldaii.akstory.core.model.*
import com.jldaii.akstory.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.InputStream
import java.security.DigestInputStream
import java.security.MessageDigest

/**
 * 只复制用户通过系统选择器指定的文件，取消授权或移动原件后仍能阅读。
 * @property app 应用级上下文。
 * @property dao 本地书架及书签入口。
 * @property preferences 与应用主题分开的阅读偏好。
 */
internal class LocalBooks(
    private val app: Context, private val dao: BookDao, private val preferences: ReaderPreferences,
) : BookRepository {
    /** 整个目录排除在系统自动备份之外。 */
    private val root = File(app.noBackupFilesDir, "library")
    /** 将导入、删除和素材替换串行化，避免相同副本并发覆盖。 */
    private val files = Mutex()
    /** 系统渲染器只接收只读文件。 */
    private val client = PdfClient(app)

    /** 将数据库相对路径还原为本次安装的私有路径。 */
    private fun BookRow.book() = Book(id, title, author, format, parts, anchor, pixels,
        cover?.let { File(File(root, id), it).absolutePath }, percent, folderId)

    /** 当前书架的最近阅读顺序。 */
    override val library = dao.shelf().map { rows -> rows.map { it.book() } }
    /** 书架和阅读页共用同一组逻辑文件夹。 */
    override val folders = dao.folders().map { rows -> rows.map { BookFolder(it.id, it.name) } }
    /** 用户的全局阅读样式。 */
    override val style = preferences.style

    /** 只处理正文示例和系统提供的内容 URI，任何读取失败都会关闭文档流。 */
    private fun <T> readSource(value: String, knownName: String? = null, read: (String, InputStream) -> T): T {
        if (value == "sample-zh" || value == "sample-en") {
            val name = if (value == "sample-zh") "借一盏潮声.txt" else "The Tide Keeper.txt"
            return app.assets.open("books/$value.txt").use { read(name, it) }
        }
        val uri = value.toUri()
        require(uri.scheme == "content")
        val provider = app.contentResolver
        val name = knownName ?: provider.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: uri.lastPathSegment.orEmpty()
        val stream = provider.openInputStream(uri) ?: throw BookException(BookProblem.UNAVAILABLE)
        return stream.use { read(name.substringAfterLast('/'), it) }
    }

    /** 有界复制和哈希在一次顺序读取内完成。 */
    private fun InputStream.copy(file: File, maxMb: Int): String {
        val hash = MessageDigest.getInstance("SHA-256")
        file.outputStream().use { DigestInputStream(this, hash).copyBounded(it, maxMb.toLong() shl 20) }
        return hash.digest().joinToString("") { "%02x".format(it) }
    }

    /** 书架分组仅保存名称，永远不会把用户输入的名称用作文件路径。 */
    private fun folderName(name: String) = name.trim().also { require(it.length in 1..120) }

    /** 新建分组并可选地一次归入多本书。 */
    override suspend fun createFolder(name: String, ids: List<String>) = dao.createFolder(folderName(name), ids)

    /** 文件夹改名时保留原编号。 */
    override suspend fun renameFolder(id: Long, name: String) = dao.renameFolder(id, folderName(name))

    /** 仅删除分组记录，数据库自动清除对应的归类。 */
    override suspend fun dissolveFolder(id: Long) = dao.dissolveFolder(id)

    /** 不移动物理文件，已打开的图片和 PDF 不受归类影响。 */
    override suspend fun moveBooks(ids: List<String>, folderId: Long?) = dao.moveBooks(ids, folderId)

    /** 用户选择单本时继续自动打开图书。 */
    override suspend fun importBook(source: String, folderId: Long?) = withContext(Dispatchers.IO) {
        importOne(source, folderId).first
    }

    /** 选择一个目录后递归导入，同名目录复用分组，无需持久化目录权限。 */
    override suspend fun importFolder(source: String, progress: (FolderImport) -> Unit) = withContext(Dispatchers.IO) {
        val tree = BookTree(app.contentResolver, source.toUri())
        val root = tree.root()
        importTree(root, tree::children, progress) { item ->
            importOne(tree.document(item.id).toString(), directory = root.name, knownName = item.name).second
        }
    }

    /**
     * 在暂存目录完成解析和验证，失败、取消或重复导入都会清除未提交的文件。
     * @return 原书或新书的指纹，以及本次新写入的文件夹编号，重复时不重新归类。
     */
    private suspend fun importOne(
        source: String, folderId: Long? = null, directory: String? = null, knownName: String? = null,
    ): Pair<String, Long?> =
        files.withLock {
            val stage = File(root, "pending")
            if (stage.exists()) stage.deleteRecursively()
            check(stage.mkdirs())
            try {
                val document = File(stage, "source")
                val (name, format, id) = readSource(source, knownName) { name, stream ->
                    Triple(name, BookDecoder.format(name), stream.copy(document, 256))
                }
                if (dao.find(id) != null) return@withLock id to null
                val fallback = name.substringBeforeLast('.').ifBlank { format }.take(200)
                val result = if (format == "PDF") {
                    val pages = client.count(document)
                    if (pages !in 1..20000) throw DecodeError(Failure.LIMIT)
                    Publication(fallback, "", pages, null)
                } else {
                    val publication = BookDecoder.prepare(document, format, fallback, stage)
                    if (format == "CBZ" && publication.cover?.let { validImage(File(stage, it)) } != true)
                        throw DecodeError(Failure.BROKEN)
                    check(document.delete())
                    publication
                }
                currentCoroutineContext().ensureActive()
                withContext(NonCancellable) {
                    val folder = File(root, id)
                    if (folder.exists()) folder.deleteRecursively()
                    check(stage.renameTo(folder))
                    try {
                        val row = BookRow(id, result.title, result.author, format, result.count,
                            result.cover, System.currentTimeMillis(), folderId = folderId)
                        if (directory != null) id to dao.insertInFolder(row, directory)
                        else {
                            dao.insert(row)
                            id to folderId
                        }
                    } catch (error: Exception) {
                        folder.deleteRecursively()
                        throw error
                    }
                }
            } catch (error: DecodeError) {
                throw BookException(when (error.failure) {
                    Failure.FORMAT -> BookProblem.UNKNOWN_FORMAT
                    Failure.PROTECTED -> BookProblem.PROTECTED
                    Failure.LIMIT -> BookProblem.LIMIT
                    Failure.BROKEN -> BookProblem.DAMAGED
                })
            } catch (_: SecurityException) {
                throw BookException(BookProblem.PROTECTED)
            } catch (_: java.io.FileNotFoundException) {
                throw BookException(BookProblem.UNAVAILABLE)
            } finally {
                stage.deleteRecursively()
            }
        }

    /** 图书路径只能来自经过验证的指纹。 */
    private fun folder(id: String): File {
        require(id.matches(Regex("[0-9a-f]{64}")))
        return File(root, id)
    }

    /** 固定版面只构造占位项，页面临近视口时再解码。 */
    override suspend fun open(id: String) = withContext(Dispatchers.IO) {
        val book = dao.find(id)?.book() ?: throw BookException(BookProblem.UNAVAILABLE)
        val dir = folder(id)
        val parts = if (book.format == "PDF") {
            check(File(dir, "source").isFile)
            List(book.count) { BookPart(PartKind.PDF, "") }
        } else BookDecoder.load(dir, book.count)
        book to parts
    }

    /** 每次渲染均按当前宽度取样，无需把整份 PDF 一次读入内存。 */
    override suspend fun pdf(id: String, index: Int, width: Int, query: String) =
        client.page(File(folder(id), "source"), index, width, query)

    /** PDF 文字只在本地读取，查询词不会离开设备。 */
    override suspend fun pdfText(id: String, index: Int) = client.text(File(folder(id), "source"), index)

    /** 私有副本与书签同时清除，用户选中的源文件保持原样。 */
    override suspend fun remove(id: String) = withContext(Dispatchers.IO) {
        files.withLock {
            val dir = folder(id)
            dao.remove(id)
            check(!dir.exists() || dir.deleteRecursively())
        }
    }

    /** 进度和最近阅读时间一次更新。 */
    override suspend fun remember(id: String, position: BookPosition) =
        dao.move(id, position.index, position.offset, position.percent, System.currentTimeMillis())

    /** 只观察当前书的书签。 */
    override fun marks(id: String) = dao.marks(id).map { list ->
        list.map { Bookmark(BookPosition(it.anchor, it.pixels, it.percent), it.excerpt) }
    }

    /** 保存短摘录，正文保留在单独文件中。 */
    override suspend fun save(id: String, mark: Bookmark) = with(mark.position) {
        dao.save(MarkRow(id, index, offset, percent, mark.excerpt.take(96)))
    }

    /** 按书籍和位置删除。 */
    override suspend fun unmark(id: String, position: BookPosition) =
        dao.unmark(id, position.index, position.offset)

    /** 偏好保存后再回收不再引用的旧版自选素材。 */
    override suspend fun customize(style: ReaderStyle) = withContext(Dispatchers.IO) {
        files.withLock {
            preferences.save(style)
            root.listFiles().orEmpty().filter { it.name.startsWith("custom-") &&
                it.absolutePath != style.fontFile && it.absolutePath != style.photoFile
            }.forEach { it.delete() }
        }
    }

    /** 仅读取尺寸，拒绝无效图片和超大像素画布。 */
    private fun validImage(file: File): Boolean {
        val info = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, info)
        return info.outWidth > 0 && info.outHeight > 0 && info.outWidth.toLong() * info.outHeight <= 100_000_000L
    }

    /** 检查图片或字体可解码后再切换素材，不接受任意应用文件路径。 */
    override suspend fun asset(source: String, font: Boolean): String = withContext(Dispatchers.IO) {
        files.withLock {
            root.mkdirs()
            val temp = File(root, "asset.tmp")
            try {
                val hash = readSource(source) { _, stream -> stream.copy(temp, 32) }
                if (font) {
                    val signature = temp.inputStream().use { java.io.DataInputStream(it).readInt() }
                    require(signature == 0x00010000 || signature == 0x4f54544f)
                    Typeface.createFromFile(temp)
                } else require(validImage(temp))
                val target = File(root, "custom-$hash")
                check(target.exists() || temp.renameTo(target))
                target.absolutePath
            } finally {
                temp.delete()
            }
        }
    }
}
