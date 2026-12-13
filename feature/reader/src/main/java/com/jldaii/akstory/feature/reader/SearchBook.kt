package com.jldaii.akstory.feature.reader

import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jldaii.akstory.core.common.attempt
import com.jldaii.akstory.core.designsystem.*
import com.jldaii.akstory.core.model.*
import kotlinx.coroutines.*

/**
 * 精确定位到一段文字，跨越导入器切分点时一并高亮下一块。
 * @property index 命中起始块。
 * @property start 首字符在块内的 UTF-16 偏移。
 * @property term 用户查询词。
 * @property prefix 命中前的短摘录。
 * @property match 保留书内字母大小写的匹配内容。
 * @property suffix 命中后的短摘录。
 * @property chapter 最近的章节标题。
 */
internal data class Hit(val index: Int, val start: Int, val term: String,
    val prefix: String, val match: String, val suffix: String, val chapter: String)

/**
 * @property total 全文中非重叠命中的总数。
 * @property shown 当前请求的摘录，避免常用字搜索创建大量对象。
 * @property readable 是否有可提取的文字层。
 */
internal data class Matches(val total: Int, val shown: List<Hit>, val readable: Boolean)

/** 在工作线程逐块搜索，修改查询或离开时及时取消。固定排版只读取文字层。 */
internal suspend fun findMatches(
    parts: List<BookPart>, term: String, limit: Int, page: suspend (Int) -> String,
): Matches {
    require(term.isNotBlank() && term.length <= 128)
    val hits = mutableListOf<Hit>()
    var count = 0
    var chapter = ""
    var readable = false
    var skip = 0
    for ((i, part) in parts.withIndex()) {
        currentCoroutineContext().ensureActive()
        if (part.kind == PartKind.IMAGE) continue
        if (part.kind == PartKind.HEADING) chapter = part.value.take(54)
        val body = if (part.kind == PartKind.PDF) page(i) else part.value
        if (body.isBlank()) continue
        readable = true
        val next = parts.getOrNull(i + 1)
        val text = if (next?.kind == PartKind.CONTINUATION) body + next.value.take(term.length + 35) else body
        var offset = skip
        skip = 0
        while (offset < body.length) {
            val at = text.indexOf(term, offset, ignoreCase = true)
            if (at < 0 || at >= body.length) break
            val end = at + term.length
            if (++count <= limit) {
                hits.add(Hit(i, at, term, text.substring(maxOf(0, at - 30), at),
                    text.substring(at, end), text.substring(end, minOf(text.length, end + 35)), chapter))
            }
            offset = end
            if (end > body.length) skip = end - body.length
        }
    }
    return Matches(count, hits, readable)
}

/** 命中片段采用深色字和琥珀色底，避免自定义墨色与高亮相近。 */
private val emphasis = SpanStyle(color = Color(0xFF352611), background = Color(0xFFFFD571))

/** 显示选中的单次命中，段内检索不改变原文长度或分页。 */
internal fun markedText(parts: List<BookPart>, index: Int, hit: Hit?): AnnotatedString {
    val value = parts[index].value
    if (hit == null || index !in hit.index..hit.index + 1) return AnnotatedString(value)
    val start = if (index == hit.index) hit.start else hit.start - parts[hit.index].value.length
    val end = minOf(value.length, start + hit.term.length)
    if (end <= maxOf(0, start)) return AnnotatedString(value)
    return buildAnnotatedString {
        append(value)
        addStyle(emphasis, maxOf(0, start), end)
    }
}

/** 搜索面板保留本次阅读的关键词，重新搜索时清除旧结果，支持跨章跳转。 */
@Composable
internal fun SearchPanel(
    book: Book, parts: List<BookPart>, query: String, change: (String) -> Unit,
    model: ReaderViewModel, choose: (Hit) -> Unit,
) {
    val unsupported = when {
        book.format == "CBZ" -> R.string.no_text
        book.format == "PDF" && Build.VERSION.SDK_INT < 35 -> R.string.need_pdf
        else -> null
    }
    Column(Modifier.fillMaxWidth().fillMaxHeight(.86f).imePadding().padding(horizontal = 20.dp)) {
        Text(stringResource(R.string.in_book), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        if (unsupported != null) {
            Text(stringResource(unsupported))
            return@Column
        }
        val focus = remember { FocusRequester() }
        OutlinedTextField(query, { change(it.take(128)) }, Modifier.fillMaxWidth().focusRequester(focus).testTag("book_query"),
            placeholder = { Text(stringResource(R.string.query)) }, singleLine = true,
            leadingIcon = { Glyph(Symbol.SEARCH) }, trailingIcon = {
                if (query.isNotEmpty()) IconButton({ change("") }) { Glyph(Symbol.CLEAR, stringResource(R.string.close)) }
            })
        LaunchedEffect(Unit) { if (query.isBlank()) focus.requestFocus() }
        val term = query.trim()
        if (term.isEmpty()) return@Column
        var limit by remember(term) { mutableIntStateOf(80) }
        val results by produceState<Result<Matches>?>(null, term, limit) {
            value = null
            delay(220)
            value = attempt { withContext(Dispatchers.Default) { findMatches(parts, term, limit, model::pdfText) } }
        }
        val matches = results?.getOrNull()
        Spacer(Modifier.height(14.dp))
        when {
            results == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            matches == null -> Text(stringResource(R.string.search_error))
            !matches.readable -> Text(stringResource(R.string.no_text))
            matches.total == 0 -> Text(stringResource(R.string.no_matches), Modifier.testTag("empty_results"))
            else -> {
                Text(pluralStringResource(R.plurals.results, matches.total, matches.total),
                    color = MaterialTheme.colorScheme.primary)
                LazyColumn(Modifier.fillMaxWidth().weight(1f).testTag("search_results"),
                    state = key(term) { rememberLazyListState() }, contentPadding = PaddingValues(bottom = 26.dp)) {
                    itemsIndexed(matches.shown) { i, result ->
                        Column(Modifier.fillMaxWidth().testTag("result_" + i).clickable { choose(result) }
                            .padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            val percent = result.index * 100 / book.count
                            Text(when {
                                book.fixed -> stringResource(R.string.page, result.index + 1)
                                result.chapter.isBlank() -> stringResource(R.string.progress, percent)
                                else -> stringResource(R.string.hit_label, result.chapter, percent)
                            }, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(buildAnnotatedString {
                                append(result.prefix)
                                withStyle(emphasis) { append(result.match) }
                                append(result.suffix)
                            })
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    if (matches.total > limit) item {
                        TextButton({ limit += 80 }) { Text(stringResource(R.string.more_results)) }
                    }
                }
            }
        }
    }
}
