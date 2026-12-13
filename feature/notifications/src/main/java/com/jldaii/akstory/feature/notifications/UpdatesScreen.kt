package com.jldaii.akstory.feature.notifications

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jldaii.akstory.core.architecture.StateViewModel
import com.jldaii.akstory.core.designsystem.*
import com.jldaii.akstory.core.model.SyncOutcome
import com.jldaii.akstory.domain.ObserveUpdates
import com.jldaii.akstory.domain.SyncScheduler
import com.jldaii.akstory.domain.Updates
import dagger.hilt.android.lifecycle.HiltViewModel
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject

/**
 * 展示同步工作与更新历史的合并结果。
 * @property scheduler 只负责提交工作，界面退出后任务仍可继续。
 */
@HiltViewModel
class UpdatesViewModel @Inject constructor(
    observe: ObserveUpdates,
    private val scheduler: SyncScheduler,
) : StateViewModel<Updates, Unit>() {
    /** 按需订阅最近记录和正在执行的状态。 */
    override val uiState = observe().asState(Updates())

    /** 当前页面唯一的主动操作为手动刷新。 */
    override fun onAction(action: Unit) = write { scheduler.refresh() }
}

/** 更新记录只持久化结果码，在展示时按当前语言生成文案。 */
@StringRes
private fun SyncOutcome.message() = when (this) {
    SyncOutcome.LOCAL -> R.string.updates_bundled
    SyncOutcome.UPDATED -> R.string.updates_synced
    SyncOutcome.OFFLINE -> R.string.updates_unavailable
    SyncOutcome.INVALID -> R.string.updates_invalid
}

/** 历史记录按写入倒序展示，日期与时间遵循应用当前语言。 */
@Composable
fun UpdatesRoute(back: () -> Unit, model: UpdatesViewModel = hiltViewModel()) {
    val state by model.uiState.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { PageTitle(stringResource(R.string.updates_title), back) }
        item { RefreshPanel(state) { model.onAction(Unit) } }
        item {
            Text(stringResource(R.string.updates_history), Modifier.padding(22.dp),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        if (state.events.isEmpty()) {
            item { Text(stringResource(R.string.updates_empty), Modifier.padding(horizontal = 22.dp)) }
        }
        items(state.events, key = { it.id }) { event ->
            val ok = event.outcome == SyncOutcome.UPDATED || event.outcome == SyncOutcome.LOCAL
            Row(Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                BadgeIcon(if (ok) Symbol.DONE else Symbol.WARNING)
                Column {
                    Text(stringResource(event.outcome.message()), style = MaterialTheme.typography.titleSmall)
                    Text(formatter.format(Date(event.timeMillis)), color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
    WriteError(model.writeFailed, model::dismissFailure)
}

/** 明确标注本地或远程来源，在任务结束前禁用重复刷新。 */
@Composable
private fun RefreshPanel(state: Updates, refresh: () -> Unit) {
    Surface(Modifier.padding(horizontal = 20.dp).fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(if (state.hasServer) R.string.updates_cloud else R.string.updates_local),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(stringResource(if (state.hasServer) R.string.updates_cloud_note else R.string.updates_local_note),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = refresh, enabled = !state.running, modifier = Modifier.testTag("refresh")) {
                Glyph(Symbol.REFRESH)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(if (state.running) R.string.updates_running else R.string.updates_refresh))
            }
        }
    }
}
