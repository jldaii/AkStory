package com.jldaii.akstory.feature.reader

import androidx.lifecycle.viewModelScope
import com.jldaii.akstory.core.architecture.StateViewModel
import com.jldaii.akstory.core.common.attempt
import com.jldaii.akstory.core.model.*
import com.jldaii.akstory.domain.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

/** 目标既可以是已有位置（含书架根目录），也可当场新建。 */
sealed interface FolderTarget {
    /** @property id 已有文件夹编号，空值代表未归类。 */
    data class Existing(val id: Long?) : FolderTarget
    /** @property name 待创建的文件夹名称。 */
    data class New(val name: String) : FolderTarget
}

/** 书架多选和阅读页单本移动共用同一事务入口，返回移动后的分组编号。 */
private suspend fun BookRepository.relocate(ids: List<String>, target: FolderTarget): Long? = when (target) {
    is FolderTarget.Existing -> {
        moveBooks(ids, target.id)
        target.id
    }
    is FolderTarget.New -> createFolder(target.name, ids)
}

/**
 * @property books 最近阅读优先的书目。
 * @property folders 包含空分组在内的所有文件夹。
 * @property loaded 首次读取完成后再判断书架是否为空。
 * @property importing 正在复制或解析文档。
 * @property batch 目录导入的进度，结束后保留至结果提示关闭。
 * @property stopped 用户提前结束了目录导入。
 * @property moved 已成功移动，等待界面提示。
 * @property ready 需要导航到的新书编号，打开后立即清空。
 * @property error 等待提示的导入错误。
 */
data class ShelfState(
    val books: List<Book> = emptyList(), val folders: List<BookFolder> = emptyList(),
    val loaded: Boolean = false, val importing: Boolean = false,
    val batch: FolderImport? = null, val stopped: Boolean = false, val moved: Boolean = false,
    val ready: String? = null, val error: BookProblem? = null,
)

/** 书架上的导入、归类、移除和事件确认。 */
sealed interface ShelfAction {
    /** @property source 系统授权的内容 URI 或内置试读名称。 @property folderId 单本新书的目标分组。 */
    data class Import(val source: String, val folderId: Long? = null) : ShelfAction
    /** @property source 系统目录选择器返回的临时授权。 */
    data class ImportFolder(val source: String) : ShelfAction
    /** 停止扫描，已成功提交的图书仍可正常打开。 */
    data object Stop : ShelfAction
    /** @property id 要修改的分组编号，空值表示新建。 @property name 新的分组名称。 */
    data class Name(val id: Long?, val name: String) : ShelfAction
    /** @property id 要解散的文件夹编号。 */
    data class Dissolve(val id: Long) : ShelfAction
    /** @property ids 待移动的书籍编号。 @property target 目标位置。 */
    data class Move(val ids: List<String>, val target: FolderTarget) : ShelfAction
    /** @property id 确认移除的图书编号。 */
    data class Delete(val id: String) : ShelfAction
    /** 消费本次提示或导航。 */
    data object Handled : ShelfAction
}

/** @property repository 仅持有书架契约，导入过程不依赖 Activity。 */
@HiltViewModel
class ShelfViewModel @Inject constructor(private val repository: BookRepository) :
    StateViewModel<ShelfState, ShelfAction>() {
    /** 短暂的处理状态与持久化书目分离。 */
    private val status = MutableStateFlow(ShelfState())
    /** 仅目录扫描需要提供停止按钮。 */
    private var scan: Job? = null
    /** 导航离开再返回时自动取得更新后的进度和分组。 */
    override val uiState = combine(status, repository.library, repository.folders) { value, books, folders ->
        value.copy(books = books, folders = folders, loaded = true)
    }.asState(ShelfState())

    /** 单本导入自动打开，批量导入停留在书架展示结果。 */
    override fun onAction(action: ShelfAction) {
        if (status.value.importing && action != ShelfAction.Stop) return
        when (action) {
            ShelfAction.Handled -> status.value = ShelfState()
            ShelfAction.Stop -> scan?.cancel()
            is ShelfAction.Delete -> write { repository.remove(action.id) }
            is ShelfAction.Name -> write {
                if (action.id == null) repository.createFolder(action.name)
                else repository.renameFolder(action.id, action.name)
            }
            is ShelfAction.Dissolve -> write { repository.dissolveFolder(action.id) }
            is ShelfAction.Move -> write {
                repository.relocate(action.ids, action.target)
                status.update { it.copy(moved = true) }
            }
            is ShelfAction.ImportFolder -> importFolder(action.source)
            is ShelfAction.Import -> {
                status.value = ShelfState(importing = true)
                viewModelScope.launch {
                    val result = attempt { repository.importBook(action.source, action.folderId) }
                    status.value = result.fold({ ShelfState(ready = it) }, {
                        ShelfState(error = (it as? BookException)?.reason ?: BookProblem.DAMAGED)
                    })
                }
            }
        }
    }

    /** 每完成一份文件更新计数，取消时等待暂存文件清理完毕再开放下一次导入。 */
    private fun importFolder(source: String) {
        status.value = ShelfState(importing = true)
        scan = viewModelScope.launch {
            try {
                val result = attempt {
                    repository.importFolder(source) { report -> status.update { it.copy(batch = report) } }
                }
                status.value = result.fold({ ShelfState(batch = it) }, { ShelfState(error = BookProblem.UNAVAILABLE) })
            } finally {
                if (!isActive) status.update { it.copy(importing = false, stopped = true) }
            }
        }
    }
}

/**
 * @property book 本次阅读打开的书籍。
 * @property parts 经过规范化的可重排内容或固定页面。
 * @property chapters 目录对应的块索引。
 * @property marks 当前图书的书签。
 * @property folders 当前可用的书架分组。
 * @property moved 本次归类已经写入数据库。
 * @property style 当前生效的排版。
 * @property failed 文件无法打开。
 * @property badAsset 自定义背景或字体无法使用。
 */
data class ReaderState(
    val book: Book? = null, val parts: List<BookPart> = emptyList(), val chapters: List<Int> = emptyList(),
    val marks: List<Bookmark> = emptyList(), val style: ReaderStyle = ReaderStyle(),
    val folders: List<BookFolder> = emptyList(), val moved: Boolean = false,
    val failed: Boolean = false, val badAsset: Boolean = false,
)

/** 阅读者主动修改的位置、书签与外观。 */
sealed interface ReaderAction {
    /** @property position 最近一次停止滚动的位置。 */
    data class Progress(val position: BookPosition) : ReaderAction
    /** @property bookmark 添加到当前书籍的书签。 */
    data class Add(val bookmark: Bookmark) : ReaderAction
    /** @property position 删除书签所对应的段落与段内位置。 */
    data class Remove(val position: BookPosition) : ReaderAction
    /** @property style 版式预览完成后提交的设置。 */
    data class Layout(val style: ReaderStyle) : ReaderAction
    /** @property uri 文件选择结果。 @property font 是否为字体文件。 */
    data class Asset(val uri: String, val font: Boolean) : ReaderAction
    /** @property target 当前正在阅读的书要移入的书架位置。 */
    data class Move(val target: FolderTarget) : ReaderAction
    /** 清除已显示的提示。 */
    data object Dismiss : ReaderAction
}

/** @property repository 通过领域层加载一本书、记录阅读位置和设置。 */
@HiltViewModel
class ReaderViewModel @Inject constructor(private val repository: BookRepository) :
    StateViewModel<ReaderState, ReaderAction>() {
    /** 单个导航目标对应单本书籍。 */
    private val state = MutableStateFlow(ReaderState())
    /** 页面仅消费只读状态。 */
    override val uiState = state.asStateFlow()
    /** 发起打开操作后避免横竖屏切换重复解码。 */
    private var opened = false
    /** 快速切换时保持偏好提交顺序。 */
    private val appearance = Mutex()
    /** 同一阅读会话中的最后一次位置覆盖先前位置。 */
    private val saves = Mutex()

    /** 首次进入加载书和偏好，在后台建立章节索引，之后观察书签和分组变化。 */
    fun open(id: String) {
        if (opened) return
        opened = true
        viewModelScope.launch {
            val loaded = attempt {
                val (book, parts) = repository.open(id)
                val chapters = withContext(Dispatchers.Default) {
                    parts.indices.filter { parts[it].kind == PartKind.HEADING }
                }
                ReaderState(book, parts, chapters, style = repository.style.first())
            }
            state.value = loaded.getOrElse { ReaderState(failed = true) }
            if (loaded.isSuccess) {
                launch { repository.folders.collect { folders -> state.update { it.copy(folders = folders) } } }
                repository.marks(id).collect { marks -> state.update { it.copy(marks = marks) } }
            }
        }
    }

    /** 仅为当前书籍申请可见 PDF 页面。 */
    suspend fun pdf(index: Int, width: Int, query: String): ByteArray =
        repository.pdf(checkNotNull(state.value.book).id, index, width, query)

    /** 按页读取文字，避免一次加载整本 PDF。 */
    suspend fun pdfText(index: Int): String = repository.pdfText(checkNotNull(state.value.book).id, index)

    /** 立即同步预览色和字号，持久化工作顺序提交。 */
    override fun onAction(action: ReaderAction) {
        val id = state.value.book?.id ?: return
        when (action) {
            is ReaderAction.Progress -> persist { saves.withLock { repository.remember(id, action.position) } }
            is ReaderAction.Add -> persist { repository.save(id, action.bookmark) }
            is ReaderAction.Remove -> persist { repository.unmark(id, action.position) }
            is ReaderAction.Move -> persist {
                val folderId = repository.relocate(listOf(id), action.target)
                state.update { it.copy(book = it.book?.copy(folderId = folderId), moved = true) }
            }
            ReaderAction.Dismiss -> state.update { it.copy(badAsset = false, moved = false) }
            is ReaderAction.Layout -> {
                state.update { it.copy(style = action.style) }
                persist { appearance.withLock { repository.customize(action.style) } }
            }
            is ReaderAction.Asset -> viewModelScope.launch {
                appearance.withLock {
                    val result = attempt { repository.asset(action.uri, action.font) }
                    if (result.isFailure) {
                        state.update { it.copy(badAsset = true) }
                        return@withLock
                    }
                    val path = result.getOrThrow()
                    val previous = state.value.style
                    val next = if (action.font) previous.copy(font = BookFont.CUSTOM, fontFile = path)
                        else previous.copy(paper = BookPaper.PHOTO, photoFile = path, ink = null)
                    state.update { it.copy(style = next) }
                    write { repository.customize(next) }
                }
            }
        }
    }

    /** 返回书架可能立即释放当前 ViewModel，已提交的小型本地写操作仍需完成。 */
    private fun persist(block: suspend () -> Unit) {
        write { withContext(NonCancellable) { block() } }
    }
}
