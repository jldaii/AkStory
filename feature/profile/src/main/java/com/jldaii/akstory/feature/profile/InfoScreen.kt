package com.jldaii.akstory.feature.profile

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jldaii.akstory.core.designsystem.*

/**
 * 设置说明页的三个入口。路由只保存稳定名称，标题根据当前语言重新解析。
 * @property title 分组和详情页共用的标题资源。
 * @property icon 设置列表使用的图标。
 */
enum class InfoTopic(@StringRes val title: Int, val icon: Symbol) {
    SOURCES(R.string.info_sources, Symbol.LANGUAGE),
    TECHNOLOGY(R.string.info_libraries, Symbol.GALLERY),
    PRIVACY(R.string.info_privacy, Symbol.SETTINGS),
}

/** 设置页集中提供说明入口，避免长篇文案挤占常用的语言和主题控件。 */
@Composable
internal fun InfoLinks(open: (InfoTopic) -> Unit) {
    Text(stringResource(R.string.profile_about), Modifier.padding(start = 24.dp, top = 18.dp, bottom = 12.dp),
        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
    Surface(Modifier.padding(horizontal = 20.dp).padding(bottom = 22.dp), shape = RoundedCornerShape(20.dp)) {
        Column {
            InfoTopic.entries.forEachIndexed { i, topic ->
                if (i != 0) HorizontalDivider(Modifier.padding(start = 58.dp))
                Row(Modifier.fillMaxWidth().testTag("info_${topic.name}").clickable { open(topic) }
                    .heightIn(min = 58.dp).padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Glyph(topic.icon, tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(topic.title), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Glyph(Symbol.NEXT, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** 说明页使用本地双语资源，断网时也能查看；只有点击链接才会调用浏览器。 */
@Composable
fun InfoRoute(topic: InfoTopic, back: () -> Unit) {
    Column(Modifier.fillMaxSize().testTag("topic_${topic.name}")) {
        PageTitle(stringResource(topic.title), back)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when (topic) {
                InfoTopic.SOURCES -> Sources()
                InfoTopic.TECHNOLOGY -> Technology()
                InfoTopic.PRIVACY -> Permissions()
            }
        }
    }
}

/** 按请求目的区分天气与地名、公开文章和实验室目录，并附服务和授权链接。 */
@Composable
private fun Sources() {
    Section(stringResource(R.string.info_weather_title), R.string.info_weather) {
        Text(stringResource(R.string.info_attribution), color = MaterialTheme.colorScheme.onSurfaceVariant)
        WebLink("Open-Meteo", "https://open-meteo.com/en/docs")
        WebLink("Open-Meteo · CAMS ENSEMBLE", "https://open-meteo.com/en/docs/air-quality-api")
        WebLink(stringResource(R.string.info_geo), "https://www.geonames.org/")
        WebLink(stringResource(R.string.info_cc), "https://creativecommons.org/licenses/by/4.0/")
    }
    Section(stringResource(R.string.info_books), R.string.info_book_source)
    Section(stringResource(R.string.info_reader), R.string.info_articles) {
        WebLink(stringResource(R.string.info_wan), "https://www.wanandroid.com/blog/show/2")
    }
    Section(stringResource(R.string.info_lab), R.string.info_catalog)
}

/** 展示实际采用的主要技术，其版本由构建时的版本目录生成。 */
@Composable
private fun Technology() {
    Section(stringResource(R.string.info_tech_ui), R.string.info_tech_ui_note,
        "Compose BOM ${BuildConfig.LIB_COMPOSE_BOM} · Navigation 3 ${BuildConfig.LIB_NAVIGATION}") {
        WebLink(stringResource(R.string.info_android), "https://developer.android.com/jetpack/androidx")
    }
    Section(stringResource(R.string.info_tech_state), R.string.info_tech_state_note,
        "Lifecycle ${BuildConfig.LIB_LIFECYCLE} · Coroutines ${BuildConfig.LIB_COROUTINES} · Hilt ${BuildConfig.LIB_HILT}") {
        WebLink("Hilt", "https://dagger.dev/hilt/")
        WebLink("Kotlin Coroutines", "https://github.com/Kotlin/kotlinx.coroutines")
    }
    Section(stringResource(R.string.info_tech_data), R.string.info_tech_data_note,
        "Room ${BuildConfig.LIB_ROOM} · DataStore ${BuildConfig.LIB_DATASTORE} · Paging ${BuildConfig.LIB_PAGING}")
    Section(stringResource(R.string.info_books), R.string.info_book_tech,
        "jsoup ${BuildConfig.LIB_JSOUP} · commonmark-java ${BuildConfig.LIB_COMMONMARK} · PdfRenderer") {
        WebLink("jsoup", "https://jsoup.org/")
        WebLink("commonmark-java", "https://github.com/commonmark/commonmark-java")
    }
    Section(stringResource(R.string.info_tech_net), R.string.info_tech_net_note,
        "Retrofit ${BuildConfig.LIB_RETROFIT} · OkHttp ${BuildConfig.LIB_OKHTTP} · " +
            "Kotlin Serialization ${BuildConfig.LIB_JSON} · Coil ${BuildConfig.LIB_COIL}") {
        WebLink("Retrofit", "https://square.github.io/retrofit/")
        WebLink("OkHttp", "https://square.github.io/okhttp/")
        WebLink("Kotlin Serialization", "https://github.com/Kotlin/kotlinx.serialization")
        WebLink("Coil", "https://coil-kt.github.io/coil/")
    }
    Section(stringResource(R.string.info_jobs), R.string.info_tech_work, "WorkManager ${BuildConfig.LIB_WORK}")
    Section(stringResource(R.string.info_astro), R.string.info_astro_note, "commons-suncalc ${BuildConfig.LIB_SUNCALC}") {
        WebLink("commons-suncalc", "https://shredzone.org/maven/commons-suncalc/")
    }
    Section(stringResource(R.string.info_tech_build), R.string.info_tech_build_note,
        "Kotlin ${BuildConfig.LIB_KOTLIN} · Gradle ${BuildConfig.LIB_GRADLE} · " +
            "AGP ${BuildConfig.LIB_AGP} · KSP ${BuildConfig.LIB_KSP}")
}

/** 同时解释显式网络权限、依赖合并的系统权限以及可由用户管理的本地数据。 */
@Composable
private fun Permissions() {
    Section(stringResource(R.string.info_network), R.string.info_access)
    Section(stringResource(R.string.info_jobs), R.string.info_job_permissions)
    Section(stringResource(R.string.info_internal), R.string.info_receiver)
    Section(stringResource(R.string.info_local), R.string.info_storage)
    Section(stringResource(R.string.info_books), R.string.info_book_data)
    Section(stringResource(R.string.info_controls), R.string.info_choices)
}

/** 复用标题、说明、版本和可选链接布局，为大字体保留自然换行空间。 */
@Composable
private fun Section(
    title: String, @StringRes detail: Int, versions: String? = null, links: @Composable () -> Unit = {},
) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (versions != null) Text(versions, color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge)
            Text(stringResource(detail), color = MaterialTheme.colorScheme.onSurfaceVariant)
            links()
        }
    }
}

/** 仅由用户主动打开预设的 HTTPS 链接，设备缺少浏览器时提示并保留当前页面。 */
@Composable
private fun WebLink(title: String, address: String) {
    val uri = LocalUriHandler.current
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.info_more)) {
        try {
            uri.openUri(address)
        } catch (_: IllegalArgumentException) {
            Toast.makeText(context, R.string.info_link_failed, Toast.LENGTH_SHORT).show()
        }
    }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
        Glyph(Symbol.NEXT, tint = MaterialTheme.colorScheme.primary)
    }
}
