package com.jldaii.akstory.feature.weather

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.jldaii.akstory.core.designsystem.*
import com.jldaii.akstory.core.model.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.drop
import kotlin.math.roundToInt

/** 温度仅在展示时转换与取整，数据库始终保留摄氏度。 */
internal fun Double.degrees(fahrenheit: Boolean): String =
    (if (fahrenheit) this * 1.8 + 32 else this).roundToInt().toString() + "°"

/** 天气入口。系统返回键优先关闭城市管理，其次退出全屏模式。 */
@Composable
fun WeatherRoute(
    fullscreen: Boolean,
    toggleFullscreen: () -> Unit,
    model: WeatherViewModel = hiltViewModel(),
) {
    val state by model.uiState.collectAsStateWithLifecycle()
    var manage by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    BackHandler(manage || fullscreen) {
        if (manage) manage = false else toggleFullscreen()
    }
    LifecycleResumeEffect(Unit) {
        model.onAction(WeatherAction.Resume)
        onPauseOrDispose { }
    }
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Box(Modifier.fillMaxSize().background(Color(0xFF122446)).testTag("weather")) {
            if (manage) {
                val search by model.search.collectAsStateWithLifecycle()
                CityManager(state, search, adding, model::onAction) { manage = false }
            } else if (state.locations.isEmpty()) {
                CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
            } else {
                val order = state.locations.map { it.id }
                key(order) {
                    CityPages(state, fullscreen, toggleFullscreen, model::onAction) { add ->
                        adding = add
                        manage = true
                        model.onAction(WeatherAction.Overview)
                    }
                }
            }
        }
    }
    WriteError(model.writeFailed, model::dismissFailure)
}

/** 滑动停止后才记录选中城市，列表增删、排序时依据稳定编号重新定位。 */
@Composable
private fun CityPages(
    state: WeatherState, fullscreen: Boolean, expand: () -> Unit,
    action: (WeatherAction) -> Unit, manage: (Boolean) -> Unit,
) {
    val locations = state.locations
    val index = locations.indexOfFirst { it.selected }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = index) { locations.size }
    val scope = rememberCoroutineScope()
    val active = locations[pager.currentPage]
    var preview by remember(active.id) { mutableStateOf<WeatherScene?>(null) }
    BackHandler(preview != null) { preview = null }
    LaunchedEffect(index) {
        if (pager.settledPage != index && !pager.isScrollInProgress) pager.scrollToPage(index)
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.drop(1).collect { page ->
            action(WeatherAction.Select(locations[page].id))
        }
    }
    val cityBackdrop = rememberGlassBackdrop()
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(pager, Modifier.fillMaxSize().glassSource(cityBackdrop).testTag("cities"), key = { locations[it].id }) { i ->
            val location = locations[i]
            ForecastPage(location, state, fullscreen, expand, { manage(false) },
                i == pager.currentPage, preview.takeIf { i == pager.currentPage }, { preview = it }) {
                action(WeatherAction.Refresh(location.id))
            }
        }
        val floating = preview == null
        val tray = if (floating) Modifier.glassCapsule(cityBackdrop, dark = true, weather = true) else Modifier
        Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(LocalDockInset.current + 118.dp)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x6311243D)))))
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(bottom = LocalDockInset.current).padding(horizontal = 22.dp, vertical = 6.dp)
            .then(if (floating) Modifier else Modifier.glassCapsule(cityBackdrop, dark = true, weather = true)),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            val example = preview
            if (example != null) {
                WeatherPreview(example) { preview = it }
                return@Row
            }
            IconButton(onClick = { manage(true) }, modifier = tray.testTag("add_city")) {
                Glyph(Symbol.ADD, stringResource(R.string.weather_add), Color.White)
            }
            val first = (pager.currentPage - 3).coerceIn(0, (locations.size - 7).coerceAtLeast(0))
            Row(Modifier.weight(1f).padding(horizontal = if (floating) 16.dp else 0.dp)
                .wrapContentWidth().then(tray).widthIn(min = 100.dp), horizontalArrangement = Arrangement.Center) {
                for (i in first until minOf(first + 7, locations.size)) {
                    val selected = locations[i].id == active.id
                    val name = locations[i].city.name.localized()
                    IconButton(onClick = { scope.launch { pager.animateScrollToPage(i) } },
                        modifier = Modifier.width(28.dp).testTag("page_$i")) {
                        Box(Modifier.size(if (selected) 9.dp else 6.dp)
                            .background(Color.White.copy(alpha = if (selected) 1f else .42f), CircleShape)
                            .semantics { contentDescription = name })
                    }
                }
            }
            IconButton(onClick = { manage(false) }, modifier = tray.testTag("city_list")) {
                Glyph(Symbol.LIST, stringResource(R.string.weather_list), Color.White)
            }
        }
    }
}

/** 城市天气独立滚动，标题固定，温度滚出视口后显示简洁的当前状态。 */
@Composable
private fun ForecastPage(
    location: WeatherLocation, state: WeatherState, fullscreen: Boolean,
    expand: () -> Unit, openList: () -> Unit, selected: Boolean, preview: WeatherScene?,
    changePreview: (WeatherScene?) -> Unit, refresh: () -> Unit,
) {
    val data = location.forecast
    val loading = location.id in state.loading
    val failed = location.id in state.failed
    val solar = rememberSolarTime(data, selected)
    val actual = remember(data, solar) { data.weatherScene(solar) }
    val motion = rememberWeatherMotion(preview ?: actual, selected)
    val list = rememberLazyListState()
    val compact by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    val fahrenheit = state.fahrenheit
    Box(Modifier.fillMaxSize()) {
        Crossfade(motion.scene, Modifier.matchParentSize(), animationSpec = tween(580), label = "atmosphere") {
            Atmosphere(it, Modifier.fillMaxSize(), motion.seconds)
        }
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(
            WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).navigationBarsPadding()) {
            Row(Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = expand, modifier = Modifier.testTag("fullscreen")) {
                    Glyph(if (fullscreen) Symbol.SHRINK else Symbol.EXPAND,
                        stringResource(if (fullscreen) R.string.weather_exit else R.string.weather_full), Color.White)
                }
                TextButton(onClick = openList, modifier = Modifier.weight(1f).testTag("city")) {
                    Text(location.city.name.localized(), fontSize = if (compact) 24.sp else 32.sp,
                        fontWeight = FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White)
                }
                // 用对称留白保持城市标题居中。
                Spacer(Modifier.size(48.dp))
            }
            if (compact && data != null) Text(
                if (preview != null) preview.previewTitle()
                else data.temperature.degrees(fahrenheit) + "  |  " + stringResource(R.string.weather_current_feels, data.feelsLike.degrees(fahrenheit)),
                Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp),
            )
            val bottom = LocalDockInset.current + 76.dp
            ForecastRefresh(loading, selected, refresh) { listModifier ->
                LazyColumn(listModifier.fillMaxSize().testTag("forecast_${location.id}"),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = bottom),
                    verticalArrangement = Arrangement.spacedBy(12.dp), state = list) {
                    item {
                        Column(Modifier.fillMaxWidth().padding(bottom = 34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (data != null) {
                                Text(data.temperature.degrees(fahrenheit), Modifier.testTag("temperature"),
                                    fontWeight = FontWeight.Thin, fontSize = 100.sp, lineHeight = 108.sp,
                                    letterSpacing = (-3).sp)
                            }
                            Row(Modifier.clip(CircleShape).testTag("weather_preview")
                                .clickable(onClickLabel = stringResource(if (preview == null) R.string.weather_preview
                                    else R.string.weather_close)) {
                                    changePreview(if (preview != null) null else if (actual.sky == Sky.UNKNOWN)
                                        previewScene(Sky.RAIN, LightPhase.DAY) else previewScene(actual.sky, actual.phase))
                                }.padding(horizontal = 12.dp).heightIn(min = 44.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(when {
                                    preview != null -> preview.previewTitle()
                                    data != null -> stringResource(actual.sky.label)
                                    else -> stringResource(R.string.weather_preview)
                                }, fontSize = 19.sp, fontWeight = FontWeight.Medium)
                                Glyph(if (preview == null) Symbol.DOWN else Symbol.UP)
                            }
                            if (data != null) {
                                Text(stringResource(R.string.weather_high_low,
                                    data.days.first().high.degrees(fahrenheit), data.days.first().low.degrees(fahrenheit)),
                                    fontSize = 18.sp, fontWeight = FontWeight.Medium)
                                Text(stringResource(R.string.weather_current_feels, data.feelsLike.degrees(fahrenheit)),
                                    fontSize = 16.sp, modifier = Modifier.padding(top = 4.dp))
                            } else Text(if (loading) stringResource(R.string.weather_progress)
                                else stringResource(R.string.weather_empty), Modifier.padding(vertical = 50.dp))
                        }
                    }
                    if (failed) item {
                        Text(stringResource(if (data == null) R.string.weather_failed else R.string.weather_cached)
                            + "  " + stringResource(R.string.weather_try), Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                    if (data != null) {
                        if (data.air != null) item {
                            CompositionLocalProvider(LocalWeatherMotion provides motion) { AirPanel(data, fahrenheit) }
                        }
                        item { CompositionLocalProvider(LocalWeatherMotion provides motion) { Hourly(data, fahrenheit) } }
                        item { CompositionLocalProvider(LocalWeatherMotion provides motion) { Week(data, fahrenheit) } }
                        item { CompositionLocalProvider(LocalWeatherMotion provides motion) { Conditions(data, fahrenheit, solar) } }
                        item {
                            Text(stringResource(R.string.weather_as_of, data.asOf.replace('T', ' ')),
                                Modifier.fillMaxWidth().alpha(.85f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    item { Attribution() }
                }
            }
        }
    }
}

/** 下拉手势只接收列表在顶部剩余的纵向滚动，刷新时列表为指示器让出空间。 */
@Composable
internal fun ForecastRefresh(
    loading: Boolean, selected: Boolean, refresh: () -> Unit, content: @Composable (Modifier) -> Unit,
) {
    val pull = rememberPullToRefreshState()
    val label = stringResource(R.string.weather_refresh)
    PullToRefreshBox(
        isRefreshing = loading, state = pull, enabled = selected, onRefresh = { if (!loading) refresh() },
        modifier = Modifier.fillMaxSize().clipToBounds().testTag("weather_pull").semantics {
            if (selected && !loading) customActions = listOf(CustomAccessibilityAction(label) { refresh(); true })
        },
        indicator = {
            PullToRefreshDefaults.Indicator(state = pull, isRefreshing = loading,
                modifier = Modifier.align(Alignment.TopCenter).testTag("weather_indicator"),
                containerColor = Color(0xDD354E69), color = Color.White)
        },
    ) {
        content(Modifier.graphicsLayer { translationY = 82.dp.toPx() * pull.distanceFraction })
    }
}
