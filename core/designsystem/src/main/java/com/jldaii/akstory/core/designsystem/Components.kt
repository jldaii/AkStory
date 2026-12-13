package com.jldaii.akstory.core.designsystem

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.jldaii.akstory.core.model.Demo
import com.jldaii.akstory.core.model.DemoId
import kotlinx.coroutines.flow.StateFlow

/** 统一线性图标，资源由设计系统持有，避免业务模块穿透依赖其 R 类。
 * @property resource 当前图标的矢量资源编号。
 */
enum class Symbol(internal val resource: Int) {
    LIST(R.drawable.ak_list),
    ADD(R.drawable.ak_add),
    UP(R.drawable.ak_up),
    DOWN(R.drawable.ak_down),
    EXPAND(R.drawable.ak_expand),
    SHRINK(R.drawable.ak_shrink),
    CALENDAR(R.drawable.ak_calendar),
    CLOCK(R.drawable.ak_clock),
    DROP(R.drawable.ak_drop),
    WIND(R.drawable.ak_wind),
    THERMOMETER(R.drawable.ak_thermometer),
    BIN(R.drawable.ak_bin),
    SUN(R.drawable.ak_sun),
    BOOK(R.drawable.ak_book),
    GALLERY(R.drawable.ak_gallery),
    FLASK(R.drawable.ak_flask),
    BELL(R.drawable.ak_bell),
    PERSON(R.drawable.ak_person),
    SEARCH(R.drawable.ak_search),
    HEART(R.drawable.ak_heart),
    BACK(R.drawable.ak_back),
    NEXT(R.drawable.ak_next),
    CLEAR(R.drawable.ak_clear),
    REFRESH(R.drawable.ak_refresh),
    LANGUAGE(R.drawable.ak_language),
    MOON(R.drawable.ak_moon),
    SETTINGS(R.drawable.ak_settings),
    DONE(R.drawable.ak_done),
    WARNING(R.drawable.ak_warning),
    SAVED(R.drawable.ak_saved),
}

/** 可交互图标传入本地化说明，纯装饰图标交由所在行读出标题。 */
@Composable
fun Glyph(symbol: Symbol, description: String? = null, tint: Color = LocalContentColor.current) {
    Icon(painterResource(symbol.resource), description, Modifier.size(23.dp), tint)
}

/** 统一页面标题。二级页传入返回事件，右侧可附加收藏等操作。 */
@Composable
fun PageTitle(
    text: String,
    back: (() -> Unit)? = null,
    action: @Composable () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = if (back == null) 22.dp else 8.dp, vertical = 12.dp)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (back != null) {
            IconButton(onClick = back, modifier = Modifier.testTag("back")) {
                Glyph(Symbol.BACK, stringResource(R.string.ak_back))
            }
        }
        Text(
            text, Modifier.weight(1f).testTag("page_title").semantics { heading() },
            style = if (back == null) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        action()
    }
}

/** 收藏按钮使用可切换的语义，让读屏服务也能识别选中状态。 */
@Composable
fun SaveButton(saved: Boolean, toggle: () -> Unit) {
    IconToggleButton(checked = saved, onCheckedChange = { toggle() }) {
        if (saved) Glyph(Symbol.SAVED, stringResource(R.string.ak_unsave), Color(0xFFE34B72))
        else Glyph(Symbol.HEART, stringResource(R.string.ak_save), MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 演示与离线插画一一对应，新增类型时编译器会检查是否遗漏。 */
private fun DemoId.cover() = when (this) {
    DemoId.FLIP -> R.drawable.cover_flip
    DemoId.ZOOM -> R.drawable.cover_zoom
    DemoId.POINT -> R.drawable.cover_point
    DemoId.PROVINCE -> R.drawable.cover_province
    DemoId.GRID -> R.drawable.cover_grid
    DemoId.LABEL -> R.drawable.cover_label
    DemoId.GAUGE -> R.drawable.cover_gauge
    DemoId.PIE -> R.drawable.cover_pie
    DemoId.BLEND -> R.drawable.cover_blend
    DemoId.SLIDE -> R.drawable.cover_slide
}

/** Coil 加载远程封面，离线、无地址或加载失败时均显示本地插画。 */
@Composable
fun DemoCover(demo: Demo, modifier: Modifier = Modifier) {
    val local = demo.id.cover()
    val illustration = painterResource(local)
    AsyncImage(
        model = demo.coverUrl ?: local,
        placeholder = illustration, error = illustration,
        contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop,
    )
}

/** 圆形浅色底图标，适用于设置分组和动态列表。 */
@Composable
fun BadgeIcon(symbol: Symbol) {
    Surface(Modifier.size(44.dp).clip(CircleShape), color = MaterialTheme.colorScheme.primaryContainer) {
        Box(contentAlignment = Alignment.Center) { Glyph(symbol) }
    }
}

/** 写操作失败时保留提示，直到用户主动确认，避免短暂事件在旋转时丢失。 */
@Composable
fun WriteError(failed: StateFlow<Boolean>, dismiss: () -> Unit) {
    val visible by failed.collectAsStateWithLifecycle()
    if (visible) {
        AlertDialog(
            onDismissRequest = dismiss,
            text = { Text(stringResource(R.string.ak_write_error)) },
            confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.ak_ok)) } },
        )
    }
}
