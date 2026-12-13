package com.jldaii.akstory.domain

import com.jldaii.akstory.core.model.*
import kotlinx.coroutines.flow.Flow

/** 导入失败原因由界面翻译，不展示系统路径与底层异常。 */
enum class BookProblem { UNKNOWN_FORMAT, PROTECTED, LIMIT, DAMAGED, UNAVAILABLE, BAD_ASSET }

/** @property reason 导入失败的可本地化原因。 */
class BookException(val reason: BookProblem) : Exception()

/** 本地书架契约。URI 只在用户选择后短暂使用，页面按书籍指纹恢复。 */
interface BookRepository {
    /** 按最近阅读时间排序的图书。 */
    val library: Flow<List<Book>>
    /** 文件夹按名称排列，包含尚未放入书籍的空文件夹。 */
    val folders: Flow<List<BookFolder>>
    /** 跨书籍共享的排版偏好。 */
    val style: Flow<ReaderStyle>
    /** 将新书导入当前书架位置，遇到重复文件时返回原编号并保留已有归类。 */
    suspend fun importBook(source: String, folderId: Long? = null): String
    /** 遍历用户指定的目录树，子目录中的新书也归入所选目录对应的同一个文件夹。 */
    suspend fun importFolder(source: String, progress: (FolderImport) -> Unit): FolderImport
    /** 新建文件夹，可在同一事务内将选中的书移入。 */
    suspend fun createFolder(name: String, ids: List<String> = emptyList()): Long
    /** 只修改书架上的文件夹名称。 */
    suspend fun renameFolder(id: Long, name: String)
    /** 解散文件夹，所有图书回到书架根目录。 */
    suspend fun dissolveFolder(id: Long)
    /** 更新书籍归类，目标为空时移回根目录。 */
    suspend fun moveBooks(ids: List<String>, folderId: Long?)
    /** 读取指定图书的元数据和有序内容。 */
    suspend fun open(id: String): Pair<Book, List<BookPart>>
    /** 在隔离进程渲染 PDF，返回页面图片数据。 */
    suspend fun pdf(id: String, index: Int, width: Int, query: String): ByteArray
    /** 读取 PDF 中的单页文字层，图片页返回空字符串。 */
    suspend fun pdfText(id: String, index: Int): String
    /** 删除私有副本及对应书签，不修改用户的原始文件。 */
    suspend fun remove(id: String)
    /** 保存最后阅读的位置。 */
    suspend fun remember(id: String, position: BookPosition)
    /** 按文档顺序订阅本书书签。 */
    fun marks(id: String): Flow<List<Bookmark>>
    /** 同一位置重复添加时替换该书签。 */
    suspend fun save(id: String, mark: Bookmark)
    /** 移除指定页的书签，保留同一长段内的其他书签。 */
    suspend fun unmark(id: String, position: BookPosition)
    /** 设置阅读偏好。 */
    suspend fun customize(style: ReaderStyle)
    /** 校验自选字体或背景并返回可离线读取的本地路径。 */
    suspend fun asset(source: String, font: Boolean): String
}
