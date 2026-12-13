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

/**
 * @property books 最近阅读优先的书目。
 * @property importing 正在复制或解析文档。
 * @property ready 需要导航到的新书编号，打开后立即清空。
 * @property error 等待提示的导入错误。
 */
data class ShelfState(
    val books: List<Book> = emptyList(), val importing: Boolean = false,
    val ready: String? = null, val error: BookProblem? = null,
)

/** 书架上的文件选择、移除和事件确认。 */
sealed interface ShelfAction {
    /** @property source 系统授权的内容 URI 或内置试读名称。 */
    data class Import(val source: String) : ShelfAction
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
    /** 导航离开再返回时自动取得更新后的进度。 */
    override val uiState = combine(status, repository.library) { value, books ->
        value.copy(books = books)
    }.asState(ShelfState())

    /** 避免连点发起重复导入，并保留失败前的原书架。 */
    override fun onAction(action: ShelfAction) {
        when (action) {
            ShelfAction.Handled -> status.update { it.copy(error = null, ready = null) }
            is ShelfAction.Delete -> write { repository.remove(action.id) }
            is ShelfAction.Import -> {
                if (status.value.importing) return
                status.value = ShelfState(importing = true)
                viewModelScope.launch {
                    val result = attempt { repository.importBook(action.source) }
                    status.value = result.fold({ ShelfState(ready = it) }, {
                        ShelfState(error = (it as? BookException)?.reason ?: BookProblem.DAMAGED)
                    })
                }
            }
        }
    }
}

/**
 * @property book 本次阅读打开的书籍。
 * @property parts 经过规范化的可重排内容或固定页面。
 * @property chapters 目录对应的块索引。
 * @property marks 当前图书的书签。
 * @property style 当前生效的排版。
 * @property failed 文件无法打开。
 * @property badAsset 自定义背景或字体无法使用。
 */
data class ReaderState(
    val book: Book? = null, val parts: List<BookPart> = emptyList(), val chapters: List<Int> = emptyList(),
    val marks: List<Bookmark> = emptyList(), val style: ReaderStyle = ReaderStyle(),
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
    /** 隐藏素材校验提示。 */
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

    /** 首次进入加载书和偏好，在后台建立章节索引，之后只观察书签变化。 */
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
            if (loaded.isSuccess) repository.marks(id).collect { marks -> state.update { it.copy(marks = marks) } }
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
            ReaderAction.Dismiss -> state.update { it.copy(badAsset = false) }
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
