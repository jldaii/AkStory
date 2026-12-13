package com.jldaii.akstory.feature.articles

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jldaii.akstory.core.designsystem.*
import com.jldaii.akstory.core.model.Article
import java.text.DateFormat
import java.util.Date

/** 阅读列表，展示原文标题与来源，操作提示使用应用语言。 */
@Composable
fun ArticlesRoute(model: ArticlesViewModel = hiltViewModel()) {
    val state by model.uiState.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        PageTitle(stringResource(R.string.read_title)) {
            IconButton(onClick = { model.onAction(ReadingAction.Refresh) }, enabled = !state.loading) {
                Glyph(Symbol.REFRESH, stringResource(R.string.read_refresh))
            }
        }
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(false, true).forEach { saved ->
                FilterChip(selected = state.savedOnly == saved,
                    onClick = { model.onAction(ReadingAction.Filter(saved)) },
                    label = { Text(stringResource(if (saved) R.string.read_saved else R.string.read_latest)) },
                    modifier = Modifier.testTag(if (saved) "reading_saved" else "reading_latest"))
            }
        }
        if (state.loading && state.cursor == null && !state.savedOnly) LinearProgressIndicator(Modifier.fillMaxWidth())
        key(state.savedOnly) {
            val list = rememberLazyListState()
            val cursor = state.cursor
            val append = !state.savedOnly && !state.loading && state.failedPage == null && cursor != null &&
                state.items.lastOrNull()?.id == cursor.lastId
            LaunchedEffect(cursor, append) {
                if (!append) return@LaunchedEffect
                // 只监听本页末篇真正进入视口的第一帧，避免连续布局或旧页回调重复请求。
                snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.key }.first { it == cursor.lastId }
                model.onAction(ReadingAction.ReachedEnd(cursor))
            }
            LazyColumn(Modifier.fillMaxSize().testTag("articles"), state = list, contentPadding = PaddingValues(18.dp, 18.dp, 18.dp, 18.dp + LocalDockInset.current),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.failedPage == 0 && !state.savedOnly) item {
                    Text(stringResource(if (state.items.isEmpty()) R.string.read_failed else R.string.read_error))
                    TextButton(onClick = { model.onAction(ReadingAction.Retry) }) { Text(stringResource(R.string.read_retry)) }
                }
                if (state.savedOnly && state.items.isEmpty()) item { Text(stringResource(R.string.read_empty)) }
                items(state.items, key = Article::id) { item ->
                    Story(item) { model.onAction(ReadingAction.Save(item.id)) }
                }
                if (!state.savedOnly && state.items.isNotEmpty()) {
                    when {
                        state.loading && cursor != null -> item {
                            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(stringResource(R.string.read_loading))
                            }
                        }
                        (state.failedPage ?: 0) > 0 -> item {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.read_append_failed), Modifier.weight(1f))
                                TextButton(onClick = { model.onAction(ReadingAction.Retry) }) {
                                    Text(stringResource(R.string.read_retry))
                                }
                            }
                        }
                        !state.loading && state.failedPage == null && cursor == null -> item {
                            Text(stringResource(R.string.read_end), Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
    WriteError(model.writeFailed, model::dismissFailure)
}

/** 在系统浏览器打开已校验的文章链接，不向网页暴露应用内部接口。 */
@Composable
private fun Story(item: Article, toggle: () -> Unit) {
    val uri = LocalUriHandler.current
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val date = remember(locale) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale) }
    Surface(onClick = {
        runCatching { uri.openUri(item.url) }.onFailure {
            Toast.makeText(context, R.string.read_no_browser, Toast.LENGTH_SHORT).show()
        }
    }, modifier = Modifier.fillMaxWidth().testTag("article_${item.id}"), shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.padding(start = 20.dp, top = 12.dp, end = 10.dp, bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(listOf(stringResource(R.string.read_source), item.section).filter { it.isNotBlank() }.joinToString("  ·  "),
                    Modifier.weight(1f), color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge)
                SaveButton(item.saved, toggle)
            }
            Text(item.title, Modifier.padding(end = 10.dp), style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text(listOf(item.author, date.format(Date(item.publishedAt))).filter { it.isNotBlank() }.joinToString("  ·  "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
