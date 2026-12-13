package com.jldaii.akstory.feature.reader

import android.content.ActivityNotFoundException
import android.widget.Toast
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
import com.jldaii.akstory.domain.BookProblem
import java.io.File

/** 阅读入口通过内容插槽保留技术文章功能，切换时分别保存两个列表的位置。 */
@Composable
fun ReadingRoute(open: (String) -> Unit, articles: @Composable () -> Unit) {
    var shelf by rememberSaveable { mutableStateOf(true) }
    val holder = rememberSaveableStateHolder()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(top = 10.dp).align(Alignment.CenterHorizontally).clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(.07f)).padding(4.dp).selectableGroup()) {
            listOf(true, false).forEach { books ->
                val active = shelf == books
                Box(Modifier.clip(CircleShape).background(if (active) MaterialTheme.colorScheme.surface else Color.Transparent)
                    .selectable(active, role = Role.Tab, onClick = { shelf = books })
                    .testTag(if (books) "reading_books" else "reading_articles")
                    .heightIn(min = 40.dp).padding(horizontal = 25.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(if (books) R.string.shelf else R.string.articles),
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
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

/** 导入按钮兼容缺少准确 MIME 声明的 Kindle、TXT 与漫画文件。 */
@Composable
private fun Shelf(open: (String) -> Unit, model: ShelfViewModel = hiltViewModel()) {
    val state by model.uiState.collectAsStateWithLifecycle()
    val pick = pickDocument(arrayOf("*/*")) { model.onAction(ShelfAction.Import(it)) }
    var deletion by remember { mutableStateOf<Book?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val zh = LocalConfiguration.current.locales[0].language == "zh"
    val visible = remember(state.books, query) {
        state.books.filter { it.title.contains(query.trim(), true) || it.author.contains(query.trim(), true) }
    }
    LaunchedEffect(state.ready) {
        state.ready?.let { id ->
            model.onAction(ShelfAction.Handled)
            open(id)
        }
    }
    Column(Modifier.fillMaxSize().testTag("shelf")) {
        PageTitle(stringResource(R.string.my_books)) {
            FilledTonalIconButton(onClick = pick, enabled = !state.importing,
                modifier = Modifier.testTag("book_import")) { Glyph(Symbol.ADD, stringResource(R.string.import_book)) }
        }
        if (state.importing) {
            Text(stringResource(R.string.importing), Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        LazyColumn(Modifier.fillMaxSize().testTag("book_list"),
            contentPadding = PaddingValues(20.dp, 4.dp, 20.dp, LocalDockInset.current + 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (state.books.isEmpty()) {
                item {
                    EmptyShelf(pick, !state.importing) {
                        model.onAction(ShelfAction.Import(if (zh) "sample-zh" else "sample-en"))
                    }
                }
            } else {
                if (state.books.size > 2 || query.isNotEmpty()) item {
                    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                        placeholder = { Text(stringResource(R.string.search)) }, shape = CircleShape,
                        leadingIcon = { Glyph(Symbol.SEARCH) }, trailingIcon = {
                            if (query.isNotEmpty()) IconButton({ query = "" }) {
                                Glyph(Symbol.CLEAR, stringResource(R.string.close))
                            }
                        })
                }
                if (visible.isEmpty()) item { Text(stringResource(R.string.no_results)) }
                items(visible, key = Book::id) { book ->
                    BookCard(book, { open(book.id) }, { deletion = book })
                }
                item { ImportInfo() }
            }
        }
    }
    deletion?.let { book ->
        AlertDialog(onDismissRequest = { deletion = null },
            title = { Text(stringResource(R.string.remove)) },
            text = { Text(stringResource(R.string.remove_confirm, book.title)) },
            confirmButton = { TextButton(onClick = {
                deletion = null
                model.onAction(ShelfAction.Delete(book.id))
            }, modifier = Modifier.testTag("confirm_remove")) {
                Text(stringResource(R.string.remove), color = MaterialTheme.colorScheme.error)
            } },
            dismissButton = { TextButton({ deletion = null }) { Text(stringResource(R.string.cancel)) } })
    }
    state.error?.let { reason ->
        BookError(reason) { model.onAction(ShelfAction.Handled) }
    }
    WriteError(model.writeFailed, model::dismissFailure)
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
private fun EmptyShelf(pick: () -> Unit, enabled: Boolean, sample: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))) {
            Image(painterResource(R.drawable.paper_hills), null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
            Column(Modifier.padding(horizontal = 22.dp, vertical = 24.dp).padding(bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Glyph(Symbol.BOOK, tint = Color(0xFF355451))
                Text(stringResource(R.string.add_title), style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold, color = Color(0xFF203B39))
                Text(stringResource(R.string.add_note), style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF385855), lineHeight = 22.sp)
                Button(pick, enabled = enabled, colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF254C47), contentColor = Color.White)) {
                    Glyph(Symbol.ADD)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.import_book))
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
private fun BookCard(book: Book, open: () -> Unit, remove: () -> Unit) {
    Surface(onClick = open, modifier = Modifier.fillMaxWidth().testTag("book_" + book.id),
        shape = RoundedCornerShape(22.dp)) {
        Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 14.dp, bottom = 14.dp),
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
            }
            IconButton(onClick = remove, modifier = Modifier.testTag("delete_" + book.id)) {
                Glyph(Symbol.BIN, stringResource(R.string.remove), MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
