package com.jldaii.akstory.feature.weather

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jldaii.akstory.core.designsystem.Glyph
import com.jldaii.akstory.core.designsystem.Symbol
import com.jldaii.akstory.core.model.*
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToInt

/** 详情从卡片对应的日期、时刻和指标打开。切换指标保留日期，下滑或返回关闭。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DayDetails(
    data: Forecast, initialDay: Int, fahrenheit: Boolean, initialMetric: Metric = Metric.CONDITIONS,
    initialTime: String? = null, close: () -> Unit,
) {
    var metric by rememberSaveable { mutableStateOf(initialMetric) }
    var index by rememberSaveable { mutableIntStateOf(initialDay) }
    val day = data.days[index.coerceIn(data.days.indices)]
    val solar = rememberSolarTime(data, true) ?: return
    val choices = remember(data) {
        Metric.entries.filter { (it != Metric.AIR || data.air != null) && (it != Metric.MOON || data.timezone != null) }
    }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val switcher = rememberLazyListState((choices.indexOf(metric) - 1).coerceAtLeast(0))
    val dark = MaterialTheme.colorScheme.surface
    val foreground = MaterialTheme.colorScheme.onSurface
    val accent = if (dark.luminance() < .5f) Color(0xFF58D6FF) else Color(0xFF006B91)
    ModalBottomSheet(
        onDismissRequest = close, containerColor = dark, contentColor = foreground, dragHandle = null,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.93f).testTag("day_details")) {
            Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                IconButton(onClick = close, modifier = Modifier.align(Alignment.CenterStart)
                    .background(foreground.copy(.08f), CircleShape).testTag("close_details")) {
                    Glyph(Symbol.CLEAR, stringResource(R.string.weather_close))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Glyph(metric.icon)
                    Text(stringResource(metric.label), fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("detail_${metric.name}"), fontSize = 18.sp)
                }
            }
            Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(horizontal = 16.dp).padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DayStrip(data.days, day, accent) { index = it }
                LazyRow(Modifier.fillMaxWidth().testTag("detail_metrics"), state = switcher,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(choices) { _, option ->
                        val picked = option == metric
                        Box(Modifier.clip(CircleShape).testTag("metric_${option.name}")
                            .background(if (picked) accent else foreground.copy(.06f))
                            .semantics { selected = picked }.clickable { metric = option }
                            .padding(horizontal = 14.dp, vertical = 9.dp)) {
                            Text(stringResource(option.label), fontSize = 13.sp,
                                color = if (picked) dark else foreground)
                        }
                    }
                }
                // 图表采用深色底，亮色主题下也保留连续的高对比度刻度和轨迹。
                Surface(color = Color(0xFF191F2A), contentColor = Color.White, shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        when (metric) {
                            Metric.SOLAR -> SolarDetails(solar, day, data.days, astronomy(data, day, solar))
                            Metric.MOON -> MoonDetails(astronomy(data, day, solar))
                            Metric.AVERAGE -> AverageDetails(data.days, day, fahrenheit) { index = it }
                            else -> {
                                val now = if (day.date == solar.today.date) solar.minute / 60 else -1
                                val hour = if (index == initialDay) initialTime else null
                                key(day.date) { HourGraph(day.hours, metric, fahrenheit, now, hour) }
                                if (metric == Metric.AIR) {
                                    data.air?.takeIf { it.time.take(10) == day.date }?.let { Pollutants(it) }
                                }
                                DayComparison(data.days, day, metric, fahrenheit) { i ->
                                    index = i
                                    scope.launch { scroll.animateScrollTo(0) }
                                }
                            }
                        }
                        Attribution()
                    }
                }
            }
        }
    }
}

/** 十天日期条直接切换日期，使用设备当前语言格式化星期和完整日期。 */
@Composable
private fun DayStrip(days: List<Day>, day: Day, accent: Color, choose: (Int) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val dates = remember(days) {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        days.map { parser.parse(it.date) }
    }
    val weekday = remember(locale) { SimpleDateFormat("EEE", locale) }
    val index = days.indexOf(day)
    val list = rememberLazyListState((index - 2).coerceAtLeast(0))
    LaunchedEffect(index) {
        if (list.layoutInfo.visibleItemsInfo.none { it.index == index }) {
            list.animateScrollToItem((index - 2).coerceAtLeast(0))
        }
    }
    LazyRow(Modifier.fillMaxWidth().testTag("detail_dates"), state = list,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(days) { i, item ->
            val active = item == day
            Column(Modifier.width(46.dp).testTag("date_$i").clip(RoundedCornerShape(10.dp))
                .semantics { selected = active }.clickable { choose(i) },
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(dates[i]?.let { weekday.format(it) }.orEmpty(), fontSize = 12.sp)
                Box(Modifier.size(36.dp).background(if (active) accent else Color.Transparent, CircleShape),
                    contentAlignment = Alignment.Center) {
                    Text(item.date.takeLast(2), fontWeight = FontWeight.SemiBold,
                        color = if (active) MaterialTheme.colorScheme.surface else LocalContentColor.current)
                }
            }
        }
    }
    Text(dates[index]?.let { DateFormat.getDateInstance(DateFormat.FULL, locale).format(it) } ?: day.date,
        Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontSize = 14.sp)
}

/** 点击、拖动或使用读屏调节小时游标；不同指标共享选中时刻，保留缺失读数。 */
@Composable
private fun HourGraph(hours: List<Hour>, metric: Metric, fahrenheit: Boolean, now: Int, initialTime: String?) {
    val values = remember(hours, metric) { hours.map { it.reading(metric) } }
    val valid = values.filterNotNull()
    if (valid.isEmpty()) {
        Text(stringResource(R.string.weather_no_hours))
        return
    }
    val start = hours.indexOfFirst { it.time == initialTime }.takeIf { it >= 0 }
        ?: hours.indexOfFirst { localMinutes(it.time)?.div(60) == now }.takeIf { it >= 0 } ?: hours.size / 2
    var selection by rememberSaveable { mutableIntStateOf(start) }
    val at = selection.coerceIn(hours.indices)
    val hour = hours[at]
    val value = metric.format(values[at], fahrenheit)
    val label = stringResource(R.string.weather_chart_hour, hour.time)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        WeatherIcon(hour.code, hour.daylight)
        Text(hour.time)
        Text(value, fontSize = 25.sp, fontWeight = FontWeight.Medium)
    }
    if (metric == Metric.WIND || metric == Metric.GUST) {
        WeatherValue(stringResource(R.string.weather_direction), directionText(hour.direction))
        val other = if (metric == Metric.WIND) Metric.GUST else Metric.WIND
        WeatherValue(stringResource(other.label), other.format(hour.reading(other), fahrenheit))
    }
    val last = hours.lastIndex.coerceAtLeast(1)
    val low = when (metric) {
        Metric.UV, Metric.RAIN, Metric.AMOUNT, Metric.HUMIDITY, Metric.WIND, Metric.GUST, Metric.VISIBILITY -> 0.0
        else -> valid.min() - 1
    }
    val high = when (metric) {
        Metric.RAIN, Metric.HUMIDITY -> 100.0
        Metric.UV -> valid.max().coerceAtLeast(11.0)
        else -> valid.max() + 1
    }
    val points = hours.map { (localMinutes(it.time) ?: 0) / 60f }
    val marks = (0..4).map { low + (high - low) * it / 4 }
    Box(Modifier.fillMaxWidth().height(184.dp)) {
        Canvas(Modifier.fillMaxSize().padding(vertical = 8.dp).testTag("hour_graph")
            .pointerInput(hours) {
                detectTapGestures { point -> selection = nearestHour(points, point.x / size.width) }
            }
            .pointerInput(hours) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    selection = nearestHour(points, change.position.x / size.width)
                }
            }
            .semantics {
                contentDescription = label
                stateDescription = value
                progressBarRangeInfo = ProgressBarRangeInfo(at.toFloat(), 0f..last.toFloat(), last - 1)
                setProgress { selection = it.roundToInt().coerceIn(hours.indices); true }
            }) {
            val dx = size.width / 23f
            val h = size.height
            repeat(5) { i ->
                val y = h * i / 4
                drawLine(Color(0x30FFFFFF), Offset(0f, y), Offset(size.width, y), .6.dp.toPx())
                val x = size.width * i / 4
                drawLine(Color(0x18FFFFFF), Offset(x, 0f), Offset(x, h), .6.dp.toPx())
            }
            val paint = if (metric == Metric.UV) Brush.verticalGradient(listOf(Color(0xFFDE67FF),
                Color(0xFFFF544B), Color(0xFFFFD752), Color(0xFF39EA86))) else
                Brush.verticalGradient(listOf(metric.tint, metric.tint.copy(.86f)))
            val fill = Brush.verticalGradient(listOf(metric.tint.copy(.46f), metric.tint.copy(.03f)))
            val path = Path()
            val area = Path()
            var point: Offset? = null
            var selected: Offset? = null
            values.forEachIndexed { i, v ->
                if (v != null) {
                    val p = Offset(points[i] * dx, h * (1 - (v - low) / (high - low)).toFloat())
                    val prev = point
                    if (prev == null || points[i] - points[i - 1] > 1.1f) {
                        if (prev != null) { area.lineTo(prev.x, h); area.close() }
                        path.moveTo(p.x, p.y)
                        area.moveTo(p.x, h)
                        area.lineTo(p.x, p.y)
                        drawCircle(metric.tint, 1.6.dp.toPx(), p)
                    } else {
                        val middle = (prev.x + p.x) / 2
                        path.cubicTo(middle, prev.y, middle, p.y, p.x, p.y)
                        area.cubicTo(middle, prev.y, middle, p.y, p.x, p.y)
                    }
                    if (i == at) selected = p
                    point = p
                } else {
                    point?.let { area.lineTo(it.x, h); area.close() }
                    point = null
                }
            }
            point?.let { area.lineTo(it.x, h); area.close() }
            val split = now.coerceAtLeast(0) * dx
            clipRect(left = split) {
                drawPath(area, fill)
                drawPath(path, paint, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round))
            }
            if (split > 0) clipRect(right = split) {
                drawPath(area, fill, alpha = .26f)
                drawPath(path, paint, alpha = .6f, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx()))))
            }
            val x = points[at] * dx
            drawLine(Color(0x88FFFFFF), Offset(x, 0f), Offset(x, h), 1.dp.toPx())
            selected?.let {
                drawCircle(Color(0xFF191F2A), 5.6.dp.toPx(), it)
                drawCircle(Color.White, 3.5.dp.toPx(), it)
            }
        }
        Column(Modifier.align(Alignment.CenterEnd).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
            marks.asReversed().forEach { mark ->
                val text = if (metric == Metric.VISIBILITY) (mark / 1000).roundToInt().toString()
                else if (metric == Metric.CONDITIONS || metric == Metric.FEELS) mark.degrees(fahrenheit)
                else mark.roundToInt().toString()
                Text(text, color = Color(0xBFFFFFFF), fontSize = 10.sp, lineHeight = 12.sp)
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf("00", "06", "12", "18", "23").forEach { Text("$it:00", color = Color.LightGray, fontSize = 11.sp) }
    }
    Text(stringResource(R.string.weather_chart), color = Color.LightGray, fontSize = 12.sp)
    Text(stringResource(R.string.weather_daily_summary), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    WeatherValue(stringResource(R.string.weather_minimum, metric.format(valid.min(), fahrenheit)),
        stringResource(R.string.weather_maximum, metric.format(valid.max(), fahrenheit)))
    if (metric == Metric.AMOUNT && valid.size == 24) {
        Text(stringResource(R.string.weather_total, metric.format(valid.sum(), fahrenheit)))
    } else if (metric != Metric.AMOUNT) {
        Text(stringResource(R.string.weather_mean, metric.format(valid.average(), fahrenheit)))
    }
}

/** 根据真实小时选取最近读数，跳过缺测小时也不压缩横坐标。 */
internal fun nearestHour(hours: List<Float>, fraction: Float) =
    hours.indices.minBy { kotlin.math.abs(hours[it] - fraction.coerceIn(0f, 1f) * 23) }

/** 同一色带比较每日最低与最高值。点击任意一天即可切换到其逐小时曲线。 */
@Composable
private fun DayComparison(days: List<Day>, active: Day, metric: Metric, fahrenheit: Boolean, choose: (Int) -> Unit) {
    val ranges = remember(days, metric) {
        days.map { day -> day.hours.mapNotNull { it.reading(metric) }.let { if (it.isEmpty()) null else it.min()..it.max() } }
    }
    val low = ranges.filterNotNull().minOfOrNull { it.start } ?: return
    val span = (ranges.filterNotNull().maxOf { it.endInclusive } - low).coerceAtLeast(.01)
    HorizontalDivider(color = Color(0x2EFFFFFF))
    Text(stringResource(R.string.weather_day_comparison), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    days.forEachIndexed { i, day ->
        val range = ranges[i]
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { choose(i) }.heightIn(min = 37.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(day.date.takeLast(5), color = if (active == day) metric.tint else Color.White, fontSize = 13.sp)
            Canvas(Modifier.weight(1f).height(10.dp)) {
                val pad = 4.dp.toPx()
                val dx = (size.width - pad * 2).coerceAtLeast(0f)
                drawLine(Color(0x23FFFFFF), Offset(pad, center.y), Offset(pad + dx, center.y), pad * 1.55f, StrokeCap.Round)
                if (range != null) {
                    val a = pad + dx * ((range.start - low) / span).toFloat()
                    val b = pad + dx * ((range.endInclusive - low) / span).toFloat()
                    drawLine(metric.tint, Offset(a, center.y), Offset(b, center.y), pad * 1.55f, StrokeCap.Round)
                    drawCircle(metric.tint, pad * .78f, Offset(b, center.y))
                }
            }
            Text(metric.format(range?.endInclusive, fahrenheit), fontSize = 13.sp)
        }
    }
}
