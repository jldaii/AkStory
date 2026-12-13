package com.jldaii.akstory.feature.profile

import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jldaii.akstory.core.designsystem.*
import com.jldaii.akstory.core.model.ThemeMode

/** 展示数据库中的统计摘要，设置导航由上层应用提供。 */
@Composable
fun ProfileRoute(openSettings: () -> Unit, openUpdates: () -> Unit, model: ProfileViewModel = hiltViewModel()) {
    val stats by model.stats.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = LocalDockInset.current)) {
        PageTitle(stringResource(R.string.profile_title))
        Surface(
            Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Column(Modifier.padding(24.dp)) {
                Text(stringResource(R.string.profile_gallery), style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(28.dp))
                Row {
                    Metric(stats.total, R.string.profile_count)
                    Metric(stats.saved, R.string.profile_saved)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        PreferenceRow(Symbol.SETTINGS, R.string.profile_settings, "open_settings", click = openSettings)
        Spacer(Modifier.height(12.dp))
        PreferenceRow(Symbol.BELL, R.string.profile_updates, "open_updates", click = openUpdates)
    }
}

/** 等宽排版的统计项，数字和标签分开以适应不同语言长度。 */
@Composable
private fun RowScope.Metric(count: Int, @StringRes label: Int) {
    Column(Modifier.weight(1f)) {
        Text(count.toString(), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * 支持的语言。空标签表示移除应用覆盖，恢复系统语言。
 * @property tag 写入系统的 BCP 47 标签。
 * @property label 以语言自身名称呈现的选项文本。
 */
private enum class Language(val tag: String, @StringRes val label: Int) {
    SYSTEM("", R.string.profile_system),
    ZH("zh-Hans", R.string.profile_chinese),
    EN("en", R.string.profile_english),
}

/** 读取应用覆盖值，避免把系统当前语言误当成用户的明确选项。 */
private fun selectedLanguage() = when (AppCompatDelegate.getApplicationLocales()[0]?.language) {
    "zh" -> Language.ZH
    "en" -> Language.EN
    else -> Language.SYSTEM
}

/** 应用语言切换由主线程调用，Android 13 起同时反映到系统应用语言页面。 */
private fun applyLanguage(language: Language) {
    val locales = if (language == Language.SYSTEM) LocaleListCompat.getEmptyLocaleList()
        else LocaleListCompat.forLanguageTags(language.tag)
    AppCompatDelegate.setApplicationLocales(locales)
}

/** 设置路由。显式记录同语言切换，返回前台再同步系统设置中的外部修改。 */
@Composable
fun SettingsRoute(back: () -> Unit, open: (InfoTopic) -> Unit, model: SettingsViewModel = hiltViewModel()) {
    val theme by model.uiState.collectAsStateWithLifecycle()
    var language by remember { mutableStateOf(selectedLanguage()) }
    var choosingLanguage by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        language = selectedLanguage()
        onPauseOrDispose { }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageTitle(stringResource(R.string.profile_settings), back)
        Text(stringResource(R.string.profile_prefs), Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        PreferenceRow(Symbol.LANGUAGE, R.string.profile_language, "language", language.label) {
            choosingLanguage = true
        }
        Spacer(Modifier.height(12.dp))
        Appearance(theme, model::onAction)
        InfoLinks(open)
    }
    if (choosingLanguage) {
        LanguageDialog(language, { choosingLanguage = false }) { selected ->
            if (language != selected) {
                language = selected
                applyLanguage(selected)
            }
        }
    }
    WriteError(model.writeFailed, model::dismissFailure)
}

/** 设置入口的统一布局，副标题可留空，整行共享点击区域。 */
@Composable
private fun PreferenceRow(
    icon: Symbol, @StringRes title: Int, tag: String, @StringRes subtitle: Int? = null, click: () -> Unit,
) {
    Surface(Modifier.padding(horizontal = 20.dp), shape = RoundedCornerShape(20.dp)) {
        Row(Modifier.fillMaxWidth().testTag(tag).clickable(onClick = click).padding(18.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            BadgeIcon(icon)
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                if (subtitle != null) Text(stringResource(subtitle), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium)
            }
            Glyph(Symbol.NEXT, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** 先关闭语言弹窗再提交，避免 Activity 重建时弹窗重新出现。 */
@Composable
private fun LanguageDialog(selected: Language, close: () -> Unit, select: (Language) -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.profile_language)) },
        text = {
            Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                Language.entries.forEach { option ->
                    Row(Modifier.fillMaxWidth().testTag("option_${option.name}").selectable(
                        selected = selected == option, role = Role.RadioButton,
                        onClick = { close(); select(option) },
                    ).heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected == option, onClick = null)
                        Spacer(Modifier.width(14.dp))
                        Text(stringResource(option.label))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text(stringResource(R.string.profile_cancel)) } },
    )
}
