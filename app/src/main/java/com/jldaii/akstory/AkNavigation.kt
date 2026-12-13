package com.jldaii.akstory

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.*
import androidx.navigation3.ui.NavDisplay
import com.jldaii.akstory.core.designsystem.*
import com.jldaii.akstory.core.model.DemoId
import com.jldaii.akstory.feature.articles.ArticlesRoute
import com.jldaii.akstory.feature.reader.ReadingRoute
import com.jldaii.akstory.feature.reader.ReaderRoute
import com.jldaii.akstory.feature.dashboard.DemoRoute
import com.jldaii.akstory.feature.dashboard.MotionRoute
import com.jldaii.akstory.feature.home.HomeRoute
import com.jldaii.akstory.feature.notifications.UpdatesRoute
import com.jldaii.akstory.feature.profile.ProfileRoute
import com.jldaii.akstory.feature.profile.InfoTopic
import com.jldaii.akstory.feature.profile.InfoRoute
import com.jldaii.akstory.feature.profile.SettingsRoute
import com.jldaii.akstory.feature.weather.WeatherRoute
import kotlinx.serialization.Serializable

/** 顶层标签使用稳定枚举值，翻译和图标都不写进恢复状态。 */
@Serializable
private enum class Tab : NavKey { WEATHER, READ, LAB, ME }

/** 二级目的地隐藏底部导航，仅保留当前页的返回操作。 */
@Serializable
private enum class Detail : NavKey { SETTINGS, UPDATES, MOTION }

/** @property topic 设置说明页的稳定枚举名称，避免跨模块传递资源编号。 */
@Serializable
private data class Info(val topic: String) : NavKey

/** @property id 可恢复的演示编号，具体内容由仓库提供。 */
@Serializable
private data class Preview(val id: String) : NavKey

/** @property id 本地图书的内容指纹，返回栈不保存路径或正文。 */
@Serializable
private data class ReadBook(val id: String) : NavKey

/**
 * 为底部栏提供显示资源，避免业务模块相互引用。
 * @property tab 对应的顶层路由。
 * @property label 当前语言的资源编号。
 * @property icon 设计系统提供的线性图标。
 */
private data class Destination(val tab: Tab, @StringRes val label: Int, val icon: Symbol)

/** 底部导航的固定顺序，天气作为根目的地。 */
private val destinations = listOf(
    Destination(Tab.WEATHER, R.string.tab_home, Symbol.SUN),
    Destination(Tab.READ, R.string.tab_read, Symbol.BOOK),
    Destination(Tab.LAB, R.string.tab_lab, Symbol.FLASK),
    Destination(Tab.ME, R.string.tab_me, Symbol.PERSON),
)

/** 单个标签在返回栈中至多出现一次，选中已访问的标签时移到栈顶。 */
@Composable
internal fun AkNavigation(onSystemBars: (Boolean?) -> Unit) {
    val stack = rememberNavBackStack(Tab.WEATHER)
    val current = stack.last()
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    val weather = current == Tab.WEATHER
    var readerDark by remember(current) { mutableStateOf<Boolean?>(null) }
    // 在组合阶段读取纸张明暗，切换纸张时即使没有导航操作也会更新系统栏。
    val darkBarsBackground = when {
        weather -> true
        current is ReadBook -> readerDark
        else -> null
    }
    SideEffect { onSystemBars(darkBarsBackground) }
    val back: () -> Unit = { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    val push: (NavKey) -> Unit = { route -> if (stack.last() != route) stack.add(route) }
    val showBar = current is Tab && !(weather && fullscreen)
    val background = rememberGlassBackdrop(showBar)
    val contentInsets = if (weather || current is ReadBook) WindowInsets(0) else ScaffoldDefaults.contentWindowInsets
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        CompositionLocalProvider(LocalDockInset provides if (showBar) 88.dp else 0.dp) {
            NavDisplay(
                modifier = Modifier.fillMaxSize().glassSource(background).windowInsetsPadding(contentInsets),
                backStack = stack,
                onBack = back,
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                ),
                entryProvider = entryProvider {
                    entry<Tab> { tab ->
                        when (tab) {
                            Tab.WEATHER -> WeatherRoute(fullscreen, { fullscreen = !fullscreen })
                            Tab.READ -> ReadingRoute(open = { push(ReadBook(it)) }) { ArticlesRoute() }
                            Tab.LAB -> HomeRoute(open = { push(Preview(it.name)) }, motion = { push(Detail.MOTION) })
                            Tab.ME -> ProfileRoute(
                                openSettings = { push(Detail.SETTINGS) }, openUpdates = { push(Detail.UPDATES) },
                            )
                        }
                    }
                    entry<Detail> { route ->
                        when (route) {
                            Detail.SETTINGS -> SettingsRoute(back, { push(Info(it.name)) })
                            Detail.UPDATES -> UpdatesRoute(back)
                            Detail.MOTION -> MotionRoute(back)
                        }
                    }
                    entry<Info> { route -> InfoRoute(InfoTopic.valueOf(route.topic), back) }
                    entry<Preview> { route -> DemoRoute(DemoId.valueOf(route.id), back) }
                    entry<ReadBook> { route -> ReaderRoute(route.id, back, { readerDark = it }) }
                },
            )
        }
        if (showBar) {
            GlassNavigation(current, background, Modifier.align(Alignment.BottomCenter)) { tab ->
                if (tab != current) {
                    if (tab == Tab.WEATHER) {
                        while (stack.size > 1) stack.removeAt(stack.lastIndex)
                    } else {
                        stack.remove(tab)
                        stack.add(tab)
                    }
                }
            }
        }
    }
}

/** 玻璃导航支持轻点和拖动，松手后才提交一次路由，避免经过的页面重复发起网络请求。 */
@Composable
private fun GlassNavigation(current: Tab, backdrop: GlassBackdrop, modifier: Modifier, navigate: (Tab) -> Unit) {
    val weather = current == Tab.WEATHER
    val dark = weather || MaterialTheme.colorScheme.surface.luminance() < .5f
    val selected = destinations.indexOfFirst { it.tab == current }
    val latest by rememberUpdatedState(navigate)
    val count = destinations.size
    var drag by remember { mutableStateOf<Float?>(null) }
    val position by animateFloatAsState(drag ?: selected.toFloat(),
        animationSpec = spring(dampingRatio = .78f, stiffness = if (drag == null) 480f else 1350f), label = "tab")
    val stretch by animateFloatAsState(if (drag != null) 1.09f else 1f, label = "lens")
    val tint = when {
        weather -> Color.White
        dark -> Color(0xFFE5E1FF)
        else -> MaterialTheme.colorScheme.primary
    }
    val shade = if (dark) Color.White.copy(.85f) else Color(0xFF383A50)
    val fill = if (dark) Color.White else Color(0xFF77779D)
    val lens = Brush.verticalGradient(listOf(fill.copy(.20f), fill.copy(.10f)))
    Box(modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
        .padding(horizontal = 18.dp, vertical = 10.dp).widthIn(max = 480.dp).fillMaxWidth()
        .height(68.dp).glassCapsule(backdrop, dark, weather).padding(5.dp)
        .selectableGroup().testTag("glass_tabs")
        .pointerInput(count) {
            detectHorizontalDragGestures(
                onDragStart = { drag = (it.x * count / size.width - .5f).coerceIn(0f, count - 1f) },
                onDragCancel = { drag = null },
                onDragEnd = {
                    val to = drag?.roundToInt()
                    drag = null
                    if (to != null) latest(destinations[to].tab)
                },
            ) { change, _ ->
                change.consume()
                drag = (change.position.x * count / size.width - .5f).coerceIn(0f, count - 1f)
            }
        }) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(1f / count).graphicsLayer {
            translationX = size.width * position
            scaleX = stretch
            scaleY = stretch
        }.background(lens, CircleShape).border(.8.dp, Color.White.copy(.42f), CircleShape))
        Row(Modifier.fillMaxSize()) {
            destinations.forEachIndexed { i, item ->
                val focused = i == (drag?.roundToInt() ?: selected)
                val color = if (focused) tint else shade
                Column(Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                    .testTag("tab_${item.tab}").selectable(selected = i == selected, role = Role.Tab,
                        onClick = { navigate(item.tab) }),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Glyph(item.icon, tint = color)
                    Text(stringResource(item.label), color = color, fontSize = 12.sp, lineHeight = 16.sp,
                        fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
