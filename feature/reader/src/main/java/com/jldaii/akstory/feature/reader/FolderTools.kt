package com.jldaii.akstory.feature.reader

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jldaii.akstory.core.designsystem.*
import com.jldaii.akstory.core.model.BookFolder
import com.jldaii.akstory.core.model.FolderImport

/** 统一书架、移动列表与阅读工具栏中的文件夹图标。 */
@Composable
internal fun FolderIcon(description: String? = null) {
    Icon(painterResource(R.drawable.folder), description)
}

/** 在书架和阅读页共用新建、重命名校验，支持仅修改原名称的大小写。 */
@Composable
internal fun FolderNameDialog(
    folders: List<BookFolder>, editing: BookFolder?, dismiss: () -> Unit, submit: (String) -> Unit,
) {
    var value by rememberSaveable(editing?.id) { mutableStateOf(editing?.name.orEmpty()) }
    val name = value.trim()
    val conflict = folders.any { it.id != editing?.id && it.name.equals(name, ignoreCase = true) }
    AlertDialog(onDismissRequest = dismiss,
        title = { Text(stringResource(if (editing == null) R.string.new_folder else R.string.rename_folder)) },
        text = {
            OutlinedTextField(value, { value = it.take(120) }, Modifier.fillMaxWidth().testTag("folder_name"),
                singleLine = true, label = { Text(stringResource(R.string.folder_name)) }, isError = conflict,
                supportingText = if (conflict) ({ Text(stringResource(R.string.folder_duplicate)) }) else null)
        },
        confirmButton = {
            TextButton({ submit(name) }, Modifier.testTag("confirm_folder"),
                enabled = name.isNotEmpty() && !conflict && name != editing?.name) {
                Text(stringResource(if (editing == null) R.string.create else R.string.save_folder))
            }
        },
        dismissButton = { TextButton(dismiss) { Text(stringResource(R.string.cancel)) } })
}

/** 同一组书均已在目标位置时显示对勾，避免无效移动。 */
@Composable
private fun FolderDestination(name: String, tag: String, current: Boolean, select: () -> Unit, icon: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().testTag(tag).clickable(enabled = !current, onClick = select)
        .heightIn(min = 52.dp).padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        icon()
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (current) Glyph(Symbol.DONE, tint = MaterialTheme.colorScheme.primary)
    }
}

/** 将单本或多本书移到现有分组、书架根目录，或一次新建分组并移入。 */
@Composable
internal fun MoveBooksDialog(
    folders: List<BookFolder>, origins: Set<Long?>, dismiss: () -> Unit, move: (FolderTarget) -> Unit,
) {
    var creating by rememberSaveable { mutableStateOf(false) }
    if (creating) {
        FolderNameDialog(folders, null, { creating = false }) { move(FolderTarget.New(it)) }
        return
    }
    AlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(R.string.move_to)) },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 400.dp).testTag("move_targets")) {
                item {
                    FolderDestination(stringResource(R.string.new_folder), "move_new", false, { creating = true }) {
                        Glyph(Symbol.ADD, tint = MaterialTheme.colorScheme.primary)
                    }
                }
                item {
                    FolderDestination(stringResource(R.string.main_shelf), "move_root", origins == setOf(null),
                        { move(FolderTarget.Existing(null)) }) { Glyph(Symbol.BOOK) }
                }
                items(folders, key = BookFolder::id) { folder ->
                    FolderDestination(folder.name, "move_" + folder.id, origins == setOf(folder.id),
                        { move(FolderTarget.Existing(folder.id)) }) { FolderIcon() }
                }
            }
        },
        confirmButton = { TextButton(dismiss) { Text(stringResource(R.string.cancel)) } })
}

/** 只有数据库提交成功后才提示，关闭提示时不跳离阅读位置。 */
@Composable
internal fun MoveCompleted(consume: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        Toast.makeText(context, R.string.move_done, Toast.LENGTH_SHORT).show()
        consume()
    }
}

/** 操作入口独立于整卡点击，弹出菜单时保留内容区宽度。 */
@Composable
internal fun ItemActions(
    name: String, tag: String, enabled: Boolean, primary: Int, secondary: Int,
    first: () -> Unit, second: () -> Unit,
) {
    var show by remember { mutableStateOf(false) }
    Box {
        IconButton({ show = true }, Modifier.testTag("more_" + tag), enabled = enabled) {
            Icon(painterResource(R.drawable.reader_more), stringResource(R.string.more_actions, name),
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = show, onDismissRequest = { show = false }) {
            DropdownMenuItem(text = { Text(stringResource(primary)) }, onClick = { show = false; first() },
                modifier = Modifier.testTag("edit_" + tag))
            DropdownMenuItem(text = { Text(stringResource(secondary), color = MaterialTheme.colorScheme.error) },
                onClick = { show = false; second() }, modifier = Modifier.testTag("delete_" + tag))
        }
    }
}

/** 根目录按分组展示数量，重命名和解散都不触及设备上的源目录。 */
@Composable
internal fun FolderCard(
    folder: BookFolder, count: Int, enabled: Boolean, open: () -> Unit, rename: () -> Unit, dissolve: () -> Unit,
) {
    val tag = "folder_" + folder.id
    Surface(onClick = open, modifier = Modifier.fillMaxWidth().testTag(tag), shape = RoundedCornerShape(22.dp)) {
        Row(Modifier.padding(start = 18.dp, end = 4.dp, top = 15.dp, bottom = 15.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.folder_books), null, Modifier.size(60.dp, 50.dp))
            Column(Modifier.weight(1f).padding(start = 18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(folder.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(pluralStringResource(R.plurals.folder_count, count, count),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            ItemActions(folder.name, tag, enabled, R.string.rename_folder, R.string.dissolve_folder, rename, dissolve)
        }
    }
}

/** 只在用户确认后解散分组，明确表明书籍保留。 */
@Composable
internal fun DissolveDialog(folder: BookFolder, dismiss: () -> Unit, confirm: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(R.string.dissolve_folder)) },
        text = { Text(stringResource(R.string.dissolve_confirm, folder.name)) },
        confirmButton = {
            TextButton(confirm, Modifier.testTag("confirm_dissolve")) {
                Text(stringResource(R.string.dissolve_folder), color = MaterialTheme.colorScheme.error)
            }
        }, dismissButton = { TextButton(dismiss) { Text(stringResource(R.string.cancel)) } })
}

/** 导入结束只显示非零的异常项，可以直接进入本次新增书籍的文件夹。 */
@Composable
internal fun FolderImportResult(report: FolderImport, stopped: Boolean, dismiss: () -> Unit, open: (Long) -> Unit) {
    val id = report.folderId
    AlertDialog(onDismissRequest = dismiss,
        title = { Text(stringResource(if (stopped) R.string.import_stopped else R.string.import_complete)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.import_summary, report.name, report.added),
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("folder_summary"))
                if (!stopped && report.added + report.duplicates + report.failed == 0)
                    Text(stringResource(R.string.import_empty))
                if (report.duplicates > 0) Text(stringResource(R.string.import_duplicates, report.duplicates))
                if (report.skipped > 0) Text(stringResource(R.string.import_skipped, report.skipped))
                if (report.failed > 0) {
                    Text(pluralStringResource(R.plurals.import_failed, report.failed, report.failed))
                    report.failures.forEach { Text(it, style = MaterialTheme.typography.bodySmall,
                        maxLines = 2, overflow = TextOverflow.Ellipsis) }
                }
            }
        },
        confirmButton = {
            if (id == null) TextButton(dismiss) { Text(stringResource(R.string.ok)) }
            else TextButton({ open(id) }, Modifier.testTag("open_imported_folder")) {
                Text(stringResource(R.string.open_folder))
            }
        },
        dismissButton = { if (id != null) TextButton(dismiss) { Text(stringResource(R.string.close)) } })
}
