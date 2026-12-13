package com.jldaii.akstory.feature.reader

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.jldaii.akstory.core.designsystem.*
import com.jldaii.akstory.core.model.Book
import com.jldaii.akstory.core.model.BookFolder
import com.jldaii.akstory.domain.BookProblem
import java.io.File

/** 阅读入口通过内容插槽保留技术文章功能，切换时分别保存两个列表的位置。 */
@Composable
fun ReadingRoute(open: (String) -> Unit, articles: @Composable () -> Unit) {
    var shelf by rememberSaveable { mutableStateOf(true) }
    val holder = rememberSaveableStateHolder()
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(top = 10.dp).align(Alignment.CenterHorizontally).clip(CircleShape)
            .background(colors.onSurface.copy(.07f)).padding(4.dp).selectableGroup()) {
            listOf(true, false).forEach { books ->
                val active = shelf == books
                Box(Modifier.clip(CircleShape).background(if (active) colors.primaryContainer else Color.Transparent)
                    .selectable(active, role = Role.Tab, onClick = { shelf = books })
                    .testTag(if (books) "reading_books" else "reading_articles")
                    .heightIn(min = 40.dp).padding(horizontal = 25.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(if (books) R.string.shelf else R.string.articles),
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                        color = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant)
                }
            }
        }
        holder.SaveableStateProvider(if (shelf) "shelf" else "articles") {
            if (shelf) Shelf(open) else articles()
        }
    }
}

/** 返回文档选择操作，选择器被取消时维持原来的书架和偏好。 */
@Composable
internal fun pickDocument(types: Array<String>, onResult: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onResult(uri.toString())
    }
    return {
        try {
            launcher.launch(types)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.unsupported_device, Toast.LENGTH_SHORT).show()
        }
    }
}

/** 通过系统目录选择器获取一次性访问权限，取消时不创建书架分组。 */
@Composable
private fun pickFolder(onResult: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) onResult(uri.toString())
    }
    return {
        try {
            launcher.launch(null)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.unsupported_device, Toast.LENGTH_SHORT).show()
        }
    }
}

/** 根目录可创建分组或整夹导入，进入分组后加号直接向该位置添加单本书。 */
@Composable
private fun AddBooks(
    atRoot: Boolean, enabled: Boolean, pick: () -> Unit, directory: () -> Unit, create: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Box {
        FilledTonalIconButton(onClick = { if (atRoot) menu = true else pick() }, enabled = enabled,
            modifier = Modifier.testTag("book_import")) {
            Glyph(Symbol.ADD, stringResource(if (atRoot) R.string.add_to_shelf else R.string.import_book))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.import_book)) }, leadingIcon = { Glyph(Symbol.BOOK) },
                onClick = { menu = false; pick() }, modifier = Modifier.testTag("import_one"))
            DropdownMenuItem(text = {
                Column {
                    Text(stringResource(R.string.import_folder))
                    Text(stringResource(R.string.folder_import_info), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }, leadingIcon = { FolderIcon() }, onClick = { menu = false; directory() },
                modifier = Modifier.testTag("import_folder"))
            HorizontalDivider()
            DropdownMenuItem(text = { Text(stringResource(R.string.new_folder)) }, leadingIcon = { Glyph(Symbol.ADD) },
                onClick = { menu = false; create() }, modifier = Modifier.testTag("create_folder"))
        }
    }
}

/** 长按或点选择后进入多选状态，全选始终只作用于可见的搜索结果或当前分组。 */
@Composable
private fun SelectionBar(count: Int, all: Boolean, cancel: () -> Unit, toggleAll: () -> Unit, move: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconButton(cancel) { Glyph(Symbol.CLEAR, stringResource(R.string.cancel)) }
        Text(stringResource(R.string.selected_books, count), Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        TextButton(toggleAll, Modifier.testTag("select_all")) {
            Text(stringResource(if (all) R.string.clear_all else R.string.select_all))
        }
        FilledTonalButton(move, Modifier.testTag("move_selected"), enabled = count > 0) {
            Text(stringResource(R.string.move))
        }
    }
}

/** 导入按钮兼容缺少准确 MIME 声明的 Kindle、TXT 与漫画文件。 */
@Composable
private fun Shelf(open: (String) -> Unit, model: ShelfViewModel = hiltViewModel()) {
    val state by model.uiState.collectAsStateWithLifecycle()
    val action = model::onAction
    var folderId by rememberSaveable { mutableStateOf<Long?>(null) }
    val folders = remember(state.folders) { state.folders.associateBy { it.id } }
    val current = folders[folderId]
    val pick = pickDocument(arrayOf("*/*")) { action(ShelfAction.Import(it, folderId)) }
    val directory = pickFolder { action(ShelfAction.ImportFolder(it)) }
    var deletion by remember { mutableStateOf<Book?>(null) }
    var naming by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var dissolve by remember { mutableStateOf<BookFolder?>(null) }
    var moving by remember { mutableStateOf<List<Book>>(emptyList()) }
    var selected by remember { mutableStateOf<Set<String>?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val zh = LocalConfiguration.current.locales[0].language == "zh"
    val counts = remember(state.books) { state.books.groupingBy { it.folderId }.eachCount() }
    val term = query.trim()
    val groups = remember(state.folders, folderId, term) {
        if (folderId == null) state.folders.filter { it.name.contains(term, true) } else emptyList()
    }
    val visible = remember(state.books, folderId, term) {
        state.books.filter { book ->
            (book.folderId == folderId || (folderId == null && term.isNotEmpty())) &&
                (book.title.contains(term, true) || book.author.contains(term, true))
        }
    }
    val selection = selected
    val enabled = !state.importing
    val empty = state.books.isEmpty() && state.folders.isEmpty()
    /** 切换书架位置后清空旧搜索条件，避免新分组被旧条件过滤。 */
    fun enter(id: Long?) {
        selected = null
        query = ""
        folderId = id
    }
    BackHandler(selection != null || query.isNotEmpty() || folderId != null) {
        when {
            selection != null -> selected = null
            query.isNotEmpty() -> query = ""
            else -> enter(null)
        }
    }
    LaunchedEffect(state.ready) {
        state.ready?.let { id ->
            action(ShelfAction.Handled)
            open(id)
        }
    }
    if (!state.loaded) return
    Column(Modifier.fillMaxSize().testTag("shelf")) {
        if (selection != null) {
            val all = selection.size == visible.size
            SelectionBar(selection.size, all, { selected = null }, {
                selected = if (all) emptySet() else visible.mapTo(mutableSetOf()) { it.id }
            }) { moving = visible.filter { it.id in selection } }
        } else {
            Row(Modifier.fillMaxWidth().padding(start = if (current == null) 22.dp else 6.dp,
                end = 18.dp, top = 12.dp, bottom = 12.dp).heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (current != null) IconButton({ enter(null) }, Modifier.testTag("folder_back")) {
                    Glyph(Symbol.BACK, stringResource(R.string.back))
                }
                Text(current?.name ?: stringResource(R.string.my_books), Modifier.weight(1f).testTag("shelf_title"),
                    style = if (current == null) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (visible.isNotEmpty() && enabled) TextButton({ selected = emptySet() }, Modifier.testTag("select_books")) {
                    Text(stringResource(R.string.select_books))
                }
                AddBooks(current == null, enabled, pick, directory) { editing = null; naming = true }
            }
        }
        if (state.importing) {
            val report = state.batch
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(if (report == null) stringResource(R.string.importing)
                    else pluralStringResource(R.plurals.folder_importing, report.added, report.name, report.added),
                    Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (report != null) TextButton({ action(ShelfAction.Stop) }, Modifier.testTag("stop_import")) {
                    Text(stringResource(R.string.stop_import))
                }
            }
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        key(folderId) {
            LazyColumn(Modifier.fillMaxSize().testTag("book_list"),
                contentPadding = PaddingValues(20.dp, 4.dp, 20.dp, LocalDockInset.current + 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (empty) {
                    item {
                        EmptyShelf(pick, directory, enabled) {
                            action(ShelfAction.Import(if (zh) "sample-zh" else "sample-en"))
                        }
                    }
                } else {
                    if (selection == null && (state.books.size > 2 || state.folders.isNotEmpty() || query.isNotEmpty())) {
                        item {
                            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().testTag("shelf_search"),
                                singleLine = true, placeholder = {
                                    Text(stringResource(if (current == null) R.string.shelf_search else R.string.search))
                                }, shape = CircleShape, leadingIcon = { Glyph(Symbol.SEARCH) }, trailingIcon = {
                                    if (query.isNotEmpty()) IconButton({ query = "" }) {
                                        Glyph(Symbol.CLEAR, stringResource(R.string.close))
                                    }
                                })
                        }
                    }
                    if (groups.isNotEmpty() && selection == null) {
                        item { ShelfLabel(R.string.folders) }
                        items(groups, key = { "folder_" + it.id }) { folder ->
                            FolderCard(folder, counts[folder.id] ?: 0, enabled, { enter(folder.id) },
                                { editing = folder.id; naming = true }, { dissolve = folder })
                        }
                        if (visible.isNotEmpty() && term.isEmpty()) item { ShelfLabel(R.string.unfiled) }
                    }
                    if (visible.isEmpty() && groups.isEmpty()) item {
                        if (current != null && term.isEmpty()) EmptyFolder(pick, enabled)
                        else Text(stringResource(R.string.no_results))
                    }
                    items(visible, key = Book::id) { book ->
                        BookCard(book, if (current == null) folders[book.folderId]?.name else null,
                            selection?.contains(book.id), enabled,
                            open = {
                                if (selection == null) open(book.id)
                                else selected = if (book.id in selection) selection - book.id else selection + book.id
                            },
                            select = { selected = setOf(book.id) },
                            move = { moving = listOf(book) }, remove = { deletion = book })
                    }
                    if (selection == null && (current == null || visible.isNotEmpty())) item { ImportInfo() }
                }
            }
        }
    }
    if (naming) FolderNameDialog(state.folders, folders[editing], { naming = false }) { name ->
        naming = false
        action(ShelfAction.Name(editing, name))
        query = ""
    }
    dissolve?.let { folder ->
        DissolveDialog(folder, { dissolve = null }) {
            dissolve = null
            action(ShelfAction.Dissolve(folder.id))
        }
    }
    if (moving.isNotEmpty()) {
        MoveBooksDialog(state.folders, moving.map { it.folderId }.toSet(), { moving = emptyList() }) { target ->
            action(ShelfAction.Move(moving.map { it.id }, target))
            moving = emptyList()
            selected = null
        }
    }
    if (state.moved) MoveCompleted { action(ShelfAction.Handled) }
    state.batch?.takeIf { !state.importing }?.let { report ->
        FolderImportResult(report, state.stopped, { action(ShelfAction.Handled) }) { id ->
            action(ShelfAction.Handled)
            enter(id)
        }
    }
    deletion?.let { book ->
        AlertDialog(onDismissRequest = { deletion = null },
            title = { Text(stringResource(R.string.remove)) },
            text = { Text(stringResource(R.string.remove_confirm, book.title)) },
            confirmButton = { TextButton(onClick = {
                deletion = null
                action(ShelfAction.Delete(book.id))
            }, modifier = Modifier.testTag("confirm_remove")) {
                Text(stringResource(R.string.remove), color = MaterialTheme.colorScheme.error)
            } },
            dismissButton = { TextButton({ deletion = null }) { Text(stringResource(R.string.cancel)) } })
    }
    state.error?.let { reason -> BookError(reason) { action(ShelfAction.Handled) } }
    WriteError(model.writeFailed, model::dismissFailure)
}

/** 书架首页区分文件夹和未分组书籍。 */
@Composable
private fun ShelfLabel(label: Int) {
    Text(stringResource(label), Modifier.padding(start = 4.dp, top = 4.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
}

/** 空分组提供直接导入入口，与整个书架的试读入口区分开。 */
@Composable
private fun EmptyFolder(pick: () -> Unit, enabled: Boolean) {
    Column(Modifier.fillMaxWidth().padding(top = 36.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Image(painterResource(R.drawable.folder_books), null, Modifier.size(72.dp, 60.dp))
        Text(stringResource(R.string.folder_empty), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.folder_hint), style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FilledTonalButton(pick, enabled = enabled) { Text(stringResource(R.string.import_book)) }
    }
}

/** 显示可恢复错误，不泄露本地路径或文件提供者信息。 */
@Composable
internal fun BookError(reason: BookProblem, dismiss: () -> Unit) {
    val message = when (reason) {
        BookProblem.DAMAGED -> R.string.invalid
        BookProblem.UNKNOWN_FORMAT -> R.string.bad_format
        BookProblem.PROTECTED -> R.string.protected_book
        BookProblem.LIMIT -> R.string.too_large
        BookProblem.UNAVAILABLE -> R.string.unavailable
        BookProblem.BAD_ASSET -> R.string.failed_asset
    }
    AlertDialog(onDismissRequest = dismiss, text = { Text(stringResource(message)) },
        confirmButton = { TextButton(dismiss) { Text(stringResource(R.string.ok)) } })
}

/** 内置试读只在用户点选后加入书架。 */
@Composable
private fun EmptyShelf(pick: () -> Unit, directory: () -> Unit, enabled: Boolean, sample: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < .5f
    val accent = if (dark) colors.primary else Color(0xFF254C47)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))) {
            Image(painterResource(if (dark) R.drawable.paper_stars else R.drawable.paper_hills),
                null, Modifier.matchParentSize(), alignment = Alignment.BottomCenter,
                contentScale = if (dark) ContentScale.Crop else ContentScale.FillBounds)
            Column(Modifier.padding(horizontal = 22.dp, vertical = 24.dp).padding(bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Glyph(Symbol.BOOK, tint = if (dark) colors.onSurface else Color(0xFF355451))
                Text(stringResource(R.string.add_title), style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold, color = if (dark) colors.onSurface else Color(0xFF203B39))
                Text(stringResource(R.string.add_note), style = MaterialTheme.typography.bodyMedium,
                    color = if (dark) colors.onSurfaceVariant else Color(0xFF385855), lineHeight = 22.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(pick, enabled = enabled, colors = ButtonDefaults.buttonColors(
                        containerColor = accent, contentColor = colors.onPrimary)) {
                        Text(stringResource(R.string.import_book))
                    }
                    TextButton(directory, Modifier.testTag("empty_import_folder"), enabled = enabled,
                        colors = ButtonDefaults.textButtonColors(contentColor = accent)) {
                        FolderIcon()
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.import_folder))
                    }
                }
            }
        }
        Surface(onClick = sample, enabled = enabled, modifier = Modifier.fillMaxWidth().testTag("book_sample"),
            shape = RoundedCornerShape(22.dp)) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Cover(null)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.sample), style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.sample_title), style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.sample_note), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Glyph(Symbol.NEXT)
            }
        }
        ImportInfo()
    }
}

/** 在空书架和列表末尾说明可导入的格式。 */
@Composable
private fun ImportInfo() {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.formats), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Text(stringResource(R.string.limit_note), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

/** 封面使用嵌入插图，缺图时根据书籍指纹稳定选择一张风景插画。 */
@Composable
private fun Cover(book: Book?) {
    val covers = listOf(R.drawable.paper_coast, R.drawable.paper_hills, R.drawable.paper_stars)
    val art = covers[if (book == null || book.title == stringResource(R.string.sample_title)) 0
        else (book.id.hashCode() and Int.MAX_VALUE) % covers.size]
    Box(Modifier.size(70.dp, 98.dp).clip(RoundedCornerShape(3.dp, 9.dp, 9.dp, 3.dp))) {
        Image(painterResource(art), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        if (book?.cover != null) {
            AsyncImage(File(checkNotNull(book.cover)), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Text(book?.format ?: "TXT", Modifier.align(Alignment.Center).padding(bottom = 10.dp),
                color = if (art == R.drawable.paper_stars) Color.White else Color(0xFF304A51),
                style = MaterialTheme.typography.labelMedium, letterSpacing = 1.sp)
        }
        Spacer(Modifier.fillMaxHeight().width(6.dp).background(Brush.horizontalGradient(
            listOf(Color.Black.copy(.15f), Color.White.copy(.14f), Color.Black.copy(.09f)))))
    }
}

/** 列表卡展示当前位置与文件类型，删除操作有独立的确认对话框。 */
@Composable
private fun BookCard(
    book: Book, folder: String?, selected: Boolean?, enabled: Boolean, open: () -> Unit,
    select: () -> Unit, move: () -> Unit, remove: () -> Unit,
) {
    Surface(shape = RoundedCornerShape(22.dp), color = if (selected == true)
        MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface) {
        Row(Modifier.fillMaxWidth().testTag("book_" + book.id)
            .combinedClickable(onClick = open, onLongClick = if (enabled && selected == null) select else null)
            .padding(start = 14.dp, end = 4.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Cover(book)
            Column(Modifier.weight(1f).padding(start = 15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(book.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                val progress = when (book.progress) {
                    0 -> stringResource(R.string.unread)
                    100 -> stringResource(R.string.completed)
                    else -> stringResource(R.string.progress, book.progress)
                }
                Text(listOf(book.format, progress, book.author).filter { it.isNotBlank() }.joinToString("  ·  "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (folder != null) Text(folder, style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (selected == null) ItemActions(book.title, book.id, enabled, R.string.move_to, R.string.remove, move, remove)
            else Checkbox(selected, onCheckedChange = null, modifier = Modifier.padding(14.dp))
        }
    }
}
