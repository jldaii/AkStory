package com.jldaii.akstory.feature.reader

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import com.jldaii.akstory.core.designsystem.*
import com.jldaii.akstory.core.model.*
import com.jldaii.akstory.domain.BookProblem
import kotlinx.coroutines.launch

/** 详情页一次只展开一个工具面板。 */
private enum class Panel { CONTENTS, MARKS, TURN, STYLE, SEARCH }

/** 应用仅传入可恢复的内容编号，不在导航栈内传递大文件。 */
@Composable
fun ReaderRoute(id: String, back: () -> Unit, bars: (Boolean) -> Unit, model: ReaderViewModel = hiltViewModel()) {
    val state by model.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(id) { model.open(id) }
    val book = state.book
    when {
        state.failed -> Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.statusBarsPadding())
            PageTitle(stringResource(R.string.shelf), back)
            Text(stringResource(R.string.open_failed), Modifier.padding(22.dp))
        }
        book == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else -> CompositionLocalProvider(LocalPageCache provides remember(id) { PageCache() }) {
            Reader(book, state, model, back, bars)
        }
    }
    if (state.badAsset) BookError(BookProblem.BAD_ASSET) { model.onAction(ReaderAction.Dismiss) }
    WriteError(model.writeFailed, model::dismissFailure)
}

/** 连续阅读按首段定位，最后一屏视为读完。 */
private fun LazyListState.location(total: Int): BookPosition {
    val index = firstVisibleItemIndex.coerceIn(0, total - 1)
    val percent = when {
        layoutInfo.totalItemsCount == 0 -> 0
        !canScrollForward -> 100
        index == 0 && firstVisibleItemScrollOffset == 0 -> 0
        else -> (100 * index / total).coerceIn(1, 99)
    }
    return BookPosition(index, firstVisibleItemScrollOffset, percent)
}

/** 连续模式和分页模式共用同一正文，命中高亮使用原始字符位置。 */
@Composable
private fun ScrollBook(
    list: LazyListState, state: ReaderState, model: ReaderViewModel, style: ReaderStyle,
    font: androidx.compose.ui.text.font.FontFamily, hit: Hit?, toggle: () -> Unit,
) {
    val book = checkNotNull(state.book)
    val menu by rememberUpdatedState(toggle)
    val scope = rememberCoroutineScope()
    LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(top = 48.dp, bottom = 34.dp).testTag("book_content")
        .pointerInput(Unit) { detectTapGestures { menu() } }, state = list,
        contentPadding = PaddingValues(horizontal = if (book.fixed) 4.dp else style.margin.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (book.fixed) 8.dp else 13.dp)) {
        items(state.parts.size, contentType = { state.parts[it].kind }) { index ->
            val part = state.parts[index]
            when (part.kind) {
                PartKind.PDF, PartKind.IMAGE -> PageImage(part, index, model, controls = toggle,
                    query = hit?.takeIf { it.index == index }?.term.orEmpty())
                else -> {
                    val heading = part.kind == PartKind.HEADING
                    val size = style.size + if (heading) 6 else 0
                    var located by remember(hit) { mutableStateOf(false) }
                    Text(markedText(state.parts, index, hit), Modifier.fillMaxWidth().padding(
                        top = if (heading) 14.dp else 0.dp, bottom = if (heading) 10.dp else 0.dp),
                        color = style.foreground, fontSize = size.sp, fontFamily = font,
                        fontWeight = if (heading) FontWeight.Bold else FontWeight.Normal,
                        lineHeight = (size * style.spacing / 100f).sp, onTextLayout = { layout ->
                            if (!located && hit?.index == index && index == list.firstVisibleItemIndex) {
                                located = true
                                val line = layout.getLineForOffset(hit.start)
                                scope.launch { list.scrollToItem(index, layout.getLineTop(line).toInt()) }
                            }
                        })
                }
            }
        }
    }
}

/** 点击中央唤出操作。顶部与系统栏共用纸面，底部百分比始终只读。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Reader(book: Book, state: ReaderState, model: ReaderViewModel, back: () -> Unit, bars: (Boolean) -> Unit) {
    val list = rememberLazyListState(book.index, book.offset.coerceAtLeast(0))
    var anchor by rememberSaveable { mutableIntStateOf(book.index) }
    var character by rememberSaveable { mutableIntStateOf((-book.offset).coerceAtLeast(0)) }
    var ended by remember { mutableStateOf(book.progress == 100) }
    var panel by rememberSaveable { mutableStateOf<Panel?>(null) }
    var organizing by rememberSaveable { mutableStateOf(false) }
    var controls by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var hit by remember { mutableStateOf<Hit?>(null) }
    var preview by remember { mutableStateOf<ReaderStyle?>(null) }
    val style = preview ?: state.style
    val font = readingFont(style)
    val action = model::onAction
    val paged = style.mode != PageMode.SCROLL
    val dark = style.paper.base.luminance() < .4f
    val ink = if (dark) Color(0xFFE9ECF3) else Color(0xFF2E3942)
    val ribbon = if (dark) Color(0xFFFFA172) else Color(0xFFA94418)
    SideEffect { bars(dark) }

    /** 记录可恢复的首字符，分页时不会把文本位置误当作像素距离。 */
    fun position(): BookPosition {
        if (!paged) return list.location(book.count)
        val fraction = character.toFloat() / state.parts[anchor].value.length.coerceAtLeast(1)
        val percent = if (ended) 100 else ((anchor + fraction) * 100 / book.count).toInt().coerceIn(0, 99)
        return BookPosition(anchor, -character, percent)
    }
    /** 离开页面前同步提交最后的可见位置。 */
    fun save() {
        if (paged || list.layoutInfo.totalItemsCount > 0) action(ReaderAction.Progress(position()))
    }
    /** 目录、全文结果和书签统一定位，模式变化时保留内容编号。 */
    fun jump(index: Int, offset: Int, selected: Hit? = null) {
        panel = null
        controls = false
        hit = selected
        anchor = index.coerceIn(state.parts.indices)
        character = (-offset).coerceAtLeast(0)
        ended = false
        if (!paged) list.requestScrollToItem(anchor, offset.coerceAtLeast(0))
    }
    /** 关闭临时工具后再执行常规返回。 */
    fun leave() {
        save()
        back()
    }
    BackHandler(panel == null && !organizing) { if (controls) controls = false else leave() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { save() }
    LaunchedEffect(paged, anchor, character, ended) {
        if (paged) save() else snapshotFlow {
            if (list.isScrollInProgress || list.layoutInfo.totalItemsCount == 0) null else list.location(book.count)
        }.collect { if (it != null) action(ReaderAction.Progress(it)) }
    }
    val scrollIndex by remember { derivedStateOf { list.firstVisibleItemIndex } }
    val scrollPercent by remember { derivedStateOf { list.location(book.count).percent } }
    val index = if (paged) anchor else scrollIndex
    val progress = if (paged) position().percent else scrollPercent
    val bookmark = state.marks.firstOrNull { it.position.index == index &&
        (!paged || it.position.offset.coerceAtMost(0) == -character) }
    val chapter = if (state.parts[index].kind == PartKind.HEADING) null
        else state.chapters.lastOrNull { it <= index }?.let { state.parts[it].value }
    CompositionLocalProvider(LocalContentColor provides ink) {
        Box(Modifier.fillMaxSize().testTag("reader")) {
            if (paged) {
                PageBook(state, model, Cursor(anchor, character), style, font, hit,
                    change = { jump(it.index, -it.char) }, menu = { controls = !controls }, atEnd = { ended = it })
            } else {
                Paper(style.paper, style.photoFile, Modifier.matchParentSize())
                ScrollBook(list, state, model, style, font, hit) { controls = !controls }
            }
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                if (controls) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(::leave, Modifier.testTag("reader_back")) { Glyph(Symbol.BACK, stringResource(R.string.back)) }
                        Text(book.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        IconButton({ organizing = true }, Modifier.testTag("reader_move")) {
                            FolderIcon(stringResource(R.string.move_to))
                        }
                        IconButton({ panel = Panel.SEARCH }, Modifier.testTag("book_search")) {
                            Glyph(Symbol.SEARCH, stringResource(R.string.in_book))
                        }
                        IconToggleButton(bookmark != null, onCheckedChange = {
                            val at = position()
                            val part = state.parts[at.index]
                            val excerpt = if (part.kind == PartKind.PDF || part.kind == PartKind.IMAGE) ""
                                else part.value.drop(if (paged) character else 0).take(60)
                            if (bookmark == null) action(ReaderAction.Add(Bookmark(at, excerpt)))
                            else action(ReaderAction.Remove(bookmark.position))
                        }, modifier = Modifier.testTag("toggle_mark")) {
                            Icon(painterResource(if (bookmark == null) R.drawable.bookmark else R.drawable.marked),
                                stringResource(if (bookmark == null) R.string.add_mark else R.string.remove_mark),
                                tint = if (bookmark == null) ink else ribbon)
                        }
                    }
                } else Row(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 22.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(chapter ?: book.title, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, color = ink.copy(.85f))
                    if (bookmark != null) Icon(painterResource(R.drawable.marked), stringResource(R.string.bookmarks),
                        tint = ribbon, modifier = Modifier.size(19.dp))
                    if (hit != null) IconButton({ hit = null }, Modifier.testTag("clear_hit")) {
                        Glyph(Symbol.CLEAR, stringResource(R.string.exit_find))
                    }
                }
                Column(Modifier.align(Alignment.BottomCenter)) {
                    if (controls) ReaderTools(book, style.paper.base) { panel = it }
                    Row(Modifier.fillMaxWidth().height(32.dp).padding(horizontal = 22.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (paged && !controls && anchor == 0 && character == 0)
                            Text(stringResource(R.string.hint), style = MaterialTheme.typography.labelSmall, color = ink.copy(.82f))
                        Spacer(Modifier.weight(1f))
                        Text(stringResource(R.string.progress, progress), Modifier.testTag("read_percent"),
                            style = MaterialTheme.typography.labelMedium, color = ink.copy(.90f))
                    }
                }
            }
        }
    }
    if (organizing) {
        MoveBooksDialog(state.folders, setOf(book.folderId), { organizing = false }) { target ->
            organizing = false
            action(ReaderAction.Move(target))
        }
    }
    if (state.moved) MoveCompleted { action(ReaderAction.Dismiss) }
    val active = panel
    if (active != null) {
        ModalBottomSheet(onDismissRequest = { panel = null; preview = null },
            sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
            containerColor = MaterialTheme.colorScheme.surface) {
            when (active) {
                Panel.STYLE -> AppearancePanel(style, book.fixed, { preview = it },
                    { action(ReaderAction.Layout(it.copy(mode = style.mode))) },
                    { uri, fontFile -> action(ReaderAction.Asset(uri, fontFile)) })
                Panel.CONTENTS, Panel.MARKS -> IndexPanel(active, book, state, index,
                    { i, pixels -> jump(i, pixels) }) { action(ReaderAction.Remove(it)) }
                Panel.TURN -> TurnPanel(style.mode) { mode ->
                    val now = position()
                    action(ReaderAction.Layout(style.copy(mode = mode)))
                    if (mode == PageMode.SCROLL) list.requestScrollToItem(now.index, now.offset.coerceAtLeast(0))
                    anchor = now.index
                    character = (-now.offset).coerceAtLeast(0)
                    panel = null
                    controls = false
                }
                Panel.SEARCH -> SearchPanel(book, state.parts, query, { query = it }, model) {
                    jump(it.index, if (book.fixed) 0 else -it.start, it)
                }
            }
        }
    }
}

/** 工具栏只提供明确的入口，进度文字不接收任何拖动事件。 */
@Composable
private fun ReaderTools(book: Book, paper: Color, show: (Panel) -> Unit) {
    Row(Modifier.fillMaxWidth().background(paper.copy(.97f)).padding(vertical = 9.dp, horizontal = 8.dp)) {
        listOf(Panel.CONTENTS, Panel.MARKS, Panel.TURN, Panel.STYLE).forEach { panel ->
            val label = when (panel) {
                Panel.CONTENTS -> if (book.fixed) R.string.pages else R.string.contents
                Panel.MARKS -> R.string.bookmarks
                Panel.TURN -> R.string.turn
                else -> if (book.fixed) R.string.paper else R.string.style
            }
            Column(Modifier.weight(1f).clickable { show(panel) }.testTag("panel_" + panel.name)
                .heightIn(min = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                when (panel) {
                    Panel.CONTENTS -> Glyph(Symbol.LIST)
                    Panel.MARKS -> Icon(painterResource(R.drawable.bookmark), null)
                    Panel.TURN -> Glyph(Symbol.BOOK)
                    else -> Text("Aa", fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
                }
                Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

/** 使用内容锚点切换翻页方式。 */
@Composable
private fun TurnPanel(mode: PageMode, choose: (PageMode) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 28.dp)) {
        Text(stringResource(R.string.turn), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        PageMode.entries.forEach { value ->
            val text = when (value) {
                PageMode.CURL -> R.string.curl
                PageMode.SLIDE -> R.string.slide
                PageMode.SCROLL -> R.string.scroll
            }
            Row(Modifier.fillMaxWidth().testTag("mode_" + value.name).clickable { choose(value) }.heightIn(min = 54.dp),
                verticalAlignment = Alignment.CenterVertically) {
                RadioButton(value == mode, onClick = null)
                Text(stringResource(text), Modifier.padding(start = 14.dp))
            }
        }
        Text(stringResource(if (mode == PageMode.SCROLL) R.string.scroll_note else R.string.turn_note),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

/** 标题缺失时按内容块生成分段导航，固定版面书籍按页导航。 */
@Composable
private fun IndexPanel(
    panel: Panel, book: Book, state: ReaderState, anchor: Int,
    jump: (Int, Int) -> Unit, remove: (BookPosition) -> Unit,
) {
    val marks = panel == Panel.MARKS
    val title = if (marks) R.string.bookmarks else if (book.fixed) R.string.pages else R.string.contents
    val indices = remember(state.chapters, book.count) {
        when {
            book.fixed -> state.parts.indices.toList()
            state.chapters.isEmpty() -> (state.parts.indices step 15).toList()
            state.chapters.first() == 0 -> state.chapters
            else -> listOf(0) + state.chapters
        }
    }
    val selected = indices.binarySearch(anchor).let { if (it >= 0) it else (-it - 2).coerceAtLeast(0) }
    Text(stringResource(title), Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    LazyColumn(Modifier.fillMaxWidth().fillMaxHeight(.6f).testTag("reader_index"),
        state = rememberLazyListState(if (marks) 0 else selected), contentPadding = PaddingValues(bottom = 30.dp)) {
        if (marks) {
            if (state.marks.isEmpty()) item {
                Text(stringResource(R.string.empty_marks), Modifier.padding(22.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(state.marks, key = { it.position.index.toString() + ":" + it.position.offset }) { mark ->
                val pos = mark.position
                Row(Modifier.fillMaxWidth().clickable { jump(pos.index, pos.offset) }.testTag("mark_" + pos.index)
                    .padding(start = 22.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(mark.excerpt.ifBlank { stringResource(R.string.page, pos.index + 1) },
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(stringResource(R.string.progress, pos.percent),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    IconButton({ remove(pos) }, Modifier.testTag("unmark_" + pos.index)) {
                        Glyph(Symbol.BIN, stringResource(R.string.remove_mark))
                    }
                }
            }
        } else itemsIndexed(indices) { i, index ->
            val part = state.parts[index]
            val label = when {
                book.fixed -> stringResource(R.string.page, index + 1)
                part.kind == PartKind.HEADING -> part.value
                index == 0 -> stringResource(R.string.beginning)
                part.kind == PartKind.TEXT || part.kind == PartKind.CONTINUATION -> part.value
                else -> stringResource(R.string.progress, index * 100 / book.count)
            }
            Text(label, Modifier.fillMaxWidth().clickable { jump(index, 0) }.testTag("chapter_" + index)
                .padding(horizontal = 22.dp, vertical = 16.dp), maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (i == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (i == selected) FontWeight.Bold else FontWeight.Normal)
        }
    }
}
