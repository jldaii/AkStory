package com.jldaii.akstory.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.jldaii.akstory.core.designsystem.*
import com.jldaii.akstory.core.model.Demo
import com.jldaii.akstory.core.model.DemoId

/** 连接分页和页面状态，目录标题、筛选栏、卡片随列表一起滚动以适配横屏。 */
@Composable
fun HomeRoute(open: (DemoId) -> Unit, motion: () -> Unit, model: HomeViewModel = hiltViewModel()) {
    val state by model.uiState.collectAsStateWithLifecycle()
    val demos = model.pages.collectAsLazyPagingItems()
    val failed = demos.loadState.hasError
    LazyVerticalGrid(
        columns = GridCells.Adaptive(148.dp),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = LocalDockInset.current + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().testTag("gallery"),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Filters(state, model::onAction, motion)
        }
        items(demos.itemCount, key = demos.itemKey { it.id.name }) { index ->
            demos[index]?.let { demo ->
                DemoCard(demo, { open(demo.id) }, { model.onAction(HomeAction.Save(demo.id)) })
            }
        }
        if (failed || demos.itemCount == 0) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    when {
                        failed -> {
                            Text(stringResource(R.string.home_failed))
                            TextButton(onClick = demos::retry) { Text(stringResource(R.string.home_retry)) }
                        }
                        demos.loadState.refresh is LoadState.Loading -> CircularProgressIndicator()
                        state.savedOnly && state.query.isBlank() -> Text(stringResource(R.string.home_no_saved))
                        else -> Text(stringResource(R.string.home_empty))
                    }
                }
            }
        }
    }
    WriteError(model.writeFailed, model::dismissFailure)
}

/** 搜索不区分界面语言，提交软键盘搜索时只收起键盘。 */
@Composable
private fun Filters(state: HomeState, action: (HomeAction) -> Unit, motion: () -> Unit) {
    val focus = LocalFocusManager.current
    Column {
        Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.home_title), Modifier.weight(1f).testTag("lab_title"),
                style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            TextButton(onClick = motion, modifier = Modifier.testTag("motion")) {
                Glyph(Symbol.FLASK)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.home_motion))
            }
        }
        OutlinedTextField(
            value = state.query,
            onValueChange = { action(HomeAction.Search(it)) },
            modifier = Modifier.fillMaxWidth().testTag("search"),
            singleLine = true,
            placeholder = { Text(stringResource(R.string.home_search)) },
            leadingIcon = { Glyph(Symbol.SEARCH) },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(onClick = { action(HomeAction.Search("")) }) {
                        Glyph(Symbol.CLEAR, stringResource(R.string.home_clear))
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedContainerColor = MaterialTheme.colorScheme.surface,
            ),
        )
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(false, true).forEach { saved ->
                FilterChip(
                    selected = state.savedOnly == saved,
                    onClick = { focus.clearFocus(); action(HomeAction.Filter(saved)) },
                    modifier = Modifier.testTag(if (saved) "saved_only" else "all"),
                    label = { Text(stringResource(if (saved) R.string.home_saved else R.string.home_all)) },
                    shape = RoundedCornerShape(20.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                )
            }
        }
    }
}

/** 卡片与爱心分别处理进入详情和切换收藏，允许长标题在两行内换行。 */
@Composable
private fun DemoCard(demo: Demo, open: () -> Unit, toggle: () -> Unit) {
    Surface(onClick = open, modifier = Modifier.testTag("demo_${demo.id}"), shape = RoundedCornerShape(20.dp)) {
        Column {
            DemoCover(demo, Modifier.fillMaxWidth().aspectRatio(1.55f))
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(demo.title.localized(), Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                SaveButton(demo.saved, toggle)
            }
        }
    }
}
