package com.jldaii.akstory.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.jldaii.akstory.core.books.BookDecoder
import com.jldaii.akstory.core.common.attempt
import com.jldaii.akstory.core.model.FolderImport
import com.jldaii.akstory.domain.BookException
import com.jldaii.akstory.domain.BookProblem
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * 系统目录中的一项，不把文档编号当成本地文件路径。
 * @property id 文件提供者分配的文档编号。
 * @property name 供书架和结果提示使用的名称。
 * @property directory 是否需要继续查询子项。
 */
internal data class TreeItem(val id: String, val name: String, val directory: Boolean)

/**
 * 仅使用系统本次返回的目录授权，查询结束后先关闭游标再复制图书。
 * @property resolver 应用的系统文档访问入口。
 * @property tree 用户在目录选择器中确认的范围。
 */
internal class BookTree(private val resolver: ContentResolver, private val tree: Uri) {
    /** 子文档 URI 始终携带本次选择的目录范围。 */
    fun document(id: String): Uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)

    /** 文件提供者未返回有效名称时使用文档编号末段作为回退。 */
    fun root(): TreeItem {
        require(tree.scheme == ContentResolver.SCHEME_CONTENT && DocumentsContract.isTreeUri(tree))
        val id = DocumentsContract.getTreeDocumentId(tree)
        val label = resolver.query(document(id), arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
        val name = label.orEmpty().trim().ifBlank { id.substringAfterLast('/').substringAfterLast(':').trim() }
        if (name.isEmpty()) throw BookException(BookProblem.UNAVAILABLE)
        return TreeItem(id, name.take(120), true)
    }

    /** 一次查询整层的名称、类型和编号，避免为每个文件单独请求元数据。 */
    suspend fun children(parent: String): List<TreeItem> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
        val cursor = resolver.query(uri, columns, null, null, null) ?: throw BookException(BookProblem.UNAVAILABLE)
        return cursor.use {
            val items = mutableListOf<TreeItem>()
            while (it.moveToNext()) {
                currentCoroutineContext().ensureActive()
                val id = it.getString(0) ?: continue
                val name = it.getString(1) ?: id.substringAfterLast('/')
                items.add(TreeItem(id, name, it.getString(2) == Document.MIME_TYPE_DIR))
            }
            // 云端目录仅返回部分条目时不把本次查询误报为完整导入。
            if (it.extras.getBoolean(DocumentsContract.EXTRA_LOADING)) throw BookException(BookProblem.UNAVAILABLE)
            items
        }
    }
}

/** 只记录少量失败文件名，目录很大时仍能用固定大小的提示说明异常。 */
private fun FolderImport.failure(name: String) = copy(
    failed = failed + 1, failures = if (failures.size < 3) failures + name.take(80) else failures,
)

/**
 * 分层扫描，防止深层嵌套或循环引用。每本书独立提交，个别文件失败不会回滚同批的有效图书。
 * @param add 导入一份匹配文件，成功返回所在分组编号，重复返回空值。
 */
internal suspend fun importTree(
    root: TreeItem, children: suspend (String) -> List<TreeItem>, progress: (FolderImport) -> Unit,
    add: suspend (TreeItem) -> Long?,
): FolderImport {
    var report = FolderImport(root.name)
    progress(report)
    val pending = ArrayDeque<TreeItem>()
    val visited = mutableSetOf(root.id)
    pending.add(root)
    while (pending.isNotEmpty()) {
        currentCoroutineContext().ensureActive()
        val parent = pending.removeFirst()
        val entries = attempt { children(parent.id) }.getOrElse {
            if (parent == root) throw BookException(BookProblem.UNAVAILABLE)
            report = report.failure(parent.name)
            emptyList()
        }
        for (item in entries) {
            currentCoroutineContext().ensureActive()
            when {
                item.directory -> if (visited.add(item.id)) pending.add(item)
                BookDecoder.formatOrNull(item.name) == null || item.name.startsWith("._") ->
                    report = report.copy(skipped = report.skipped + 1)
                else -> {
                    report = attempt { add(item) }.fold({ id ->
                        if (id == null) report.copy(duplicates = report.duplicates + 1)
                        else report.copy(folderId = id, added = report.added + 1)
                    }, { report.failure(item.name) })
                    progress(report)
                }
            }
        }
    }
    return report
}
