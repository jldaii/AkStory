package com.jldaii.akstory.feature.weather

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jldaii.akstory.core.designsystem.Glyph
import com.jldaii.akstory.core.model.Forecast
import kotlin.math.roundToInt

/** 所有指标卡都从同一个快照进入对应详情，预览只改变玻璃材质和天空。 */
@Composable
internal fun Conditions(data: Forecast, fahrenheit: Boolean, solar: SolarTime?) {
    var selected by rememberSaveable { mutableStateOf<Metric?>(null) }
    selected?.let { metric ->
        DayDetails(data, data.days.indexOfFirst { it.date == solar?.today?.date }.coerceAtLeast(0),
            fahrenheit, metric) { selected = null }
    }
    val hours = data.days.first().hours
    val minimum = hours.mapNotNull { it.visibility }.minOrNull()
    val humidity = hours.mapNotNull { it.humidity }.average()
    val meanHigh = data.days.map { it.high }.average()
    val gust = hours.mapNotNull { it.gust }.maxOrNull()
    val localSun = solar ?: remember(data) { data.solarTime(data.fetchedAt) }
    val moon = astronomy(data, localSun.today, localSun)
    WeatherGrid {
        WindCard(data) { selected = Metric.WIND }
        if (moon != null) MoonCard(moon) { selected = Metric.MOON }
        SolarCard(localSun, Modifier) { selected = Metric.SOLAR }
        Indicator(Metric.UV, Metric.UV.format(data.currentUv, fahrenheit),
            stringResource(R.string.weather_todaymax, Metric.UV.format(data.uv, fahrenheit)), data.currentUv,
            open = { selected = Metric.UV })
        Indicator(Metric.FEELS, data.feelsLike.degrees(fahrenheit),
            stringResource(R.string.weather_actual, data.temperature.degrees(fahrenheit)), data.feelsLike - data.temperature,
            open = { selected = Metric.FEELS })
        Indicator(Metric.AVERAGE, meanHigh.degrees(fahrenheit),
            stringResource(R.string.weather_average_days, data.days.size), null,
            samples = data.days.map { it.high }, open = { selected = Metric.AVERAGE })
        Indicator(Metric.AMOUNT, Metric.AMOUNT.format(data.precipitation, fahrenheit),
            data.interval?.let { stringResource(R.string.weather_minutes, it / 60) } ?: "—", data.precipitation,
            samples = hours.map { it.precipitation }, open = { selected = Metric.AMOUNT })
        Indicator(Metric.VISIBILITY, Metric.VISIBILITY.format(data.visibility, fahrenheit),
            stringResource(R.string.weather_visibility_note, Metric.VISIBILITY.format(minimum, fahrenheit)),
            data.visibility, samples = hours.map { it.visibility }, open = { selected = Metric.VISIBILITY })
        Indicator(Metric.HUMIDITY, "${data.humidity}%",
            stringResource(R.string.weather_humidity_note, Metric.HUMIDITY.format(humidity, fahrenheit)),
            data.humidity.toDouble(), open = { selected = Metric.HUMIDITY })
        Indicator(Metric.PRESSURE, Metric.PRESSURE.format(data.pressure, fahrenheit),
            stringResource(R.string.weather_surface), data.pressure, samples = hours.map { it.pressure },
            open = { selected = Metric.PRESSURE })
        Indicator(Metric.RAIN, Metric.RAIN.format(data.days.first().chance?.toDouble(), fahrenheit),
            stringResource(R.string.weather_today), data.days.first().chance?.toDouble(), open = { selected = Metric.RAIN })
        Indicator(Metric.GUST, Metric.GUST.format(data.gust, fahrenheit),
            stringResource(R.string.weather_todaymax, Metric.GUST.format(gust, fahrenheit)), data.gust,
            samples = hours.map { it.gust }, open = { selected = Metric.GUST })
    }
}

/** 先按内容宽度求整组最大固有高度，再用相同像素高度测量所有卡片，兼容换行和放大字体。 */
@Composable
internal fun WeatherGrid(content: @Composable () -> Unit) {
    Layout(content = content, modifier = Modifier.fillMaxWidth()) { children, bounds ->
        val gap = 12.dp.roundToPx()
        val columns = if (bounds.maxWidth < 288.dp.roundToPx()) 1 else 2
        val cellWidth = (bounds.maxWidth - (columns - 1) * gap) / columns
        val widths = children.map { if (it.layoutId == "wide") bounds.maxWidth else cellWidth }
        val cellHeight = children.indices.fold(cellWidth.coerceIn(184.dp.roundToPx(), 210.dp.roundToPx())) { h, i ->
            maxOf(h, children[i].maxIntrinsicHeight(widths[i]))
        }
        val cards = children.mapIndexed { i, child -> child.measure(Constraints.fixed(widths[i], cellHeight)) }
        val slots = cards.sumOf { if (it.width == bounds.maxWidth) columns else 1 }
        val rows = (slots + columns - 1) / columns
        layout(bounds.maxWidth, (rows * (cellHeight + gap) - gap).coerceAtLeast(0)) {
            var slot = 0
            cards.forEach { card ->
                card.placeRelative((slot % columns) * (cellWidth + gap), (slot / columns) * (cellHeight + gap))
                slot += if (card.width == bounds.maxWidth) columns else 1
            }
        }
    }
}

/** 半透明小标题与实况数值分层，长标签允许换行。 */
@Composable
internal fun IndicatorTitle(metric: Metric, label: String = stringResource(metric.label)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Glyph(metric.icon, tint = Color(0xCCFFFFFF))
        Text(label, color = Color(0xD8FFFFFF), fontSize = 13.sp, lineHeight = 16.sp)
    }
}

/** 一行标签与右对齐的读数，英文和较大系统字号可自动换行。 */
@Composable
internal fun WeatherValue(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 14.sp, lineHeight = 18.sp)
        Text(value, Modifier.weight(1.4f), fontSize = 14.sp, lineHeight = 18.sp, textAlign = TextAlign.End,
            color = Color(0xDAFFFFFF))
    }
}

/** 风卡把来风端画成圆点，箭头指向风吹去的方向。 */
@Composable
private fun WindCard(data: Forecast, open: () -> Unit) {
    WeatherGlass(Modifier.layoutId("wide").testTag("card_WIND"), 101, open = open) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                IndicatorTitle(Metric.WIND, stringResource(R.string.weather_wind_title))
                WeatherValue(stringResource(R.string.weather_wind_speed), Metric.WIND.format(data.wind, false))
                HorizontalDivider(color = Color(0x33FFFFFF))
                WeatherValue(stringResource(R.string.weather_gust), Metric.GUST.format(data.gust, false))
                HorizontalDivider(color = Color(0x33FFFFFF))
                WeatherValue(stringResource(R.string.weather_direction), directionText(data.direction))
            }
            Compass(data.direction, data.wind)
        }
    }
}

/** 按北、东、南、西排列固定刻度，中心显示风速，来向缺失时不绘制指针。 */
@Composable
internal fun Compass(direction: Double?, wind: Double?) {
    val labels = stringResource(R.string.weather_compass).split(',')
    Box(Modifier.size(120.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val r = size.minDimension / 2
            repeat(72) { i ->
                rotate(i * 5f) {
                    drawLine(Color.White.copy(if (i % 3 == 0) .42f else .23f),
                        Offset(center.x, 0f), Offset(center.x, if (i % 3 == 0) r * .13f else r * .07f),
                        density)
                }
            }
            if (direction != null) rotate(direction.toFloat()) {
                val head = Offset(center.x, r * 1.94f)
                val tail = Offset(center.x, r * .06f)
                drawCircle(Color.White, 5.dp.toPx(), tail)
                drawLine(Color.White, tail, Offset(center.x, r * .55f), 2.dp.toPx())
                drawLine(Color.White, Offset(center.x, r * 1.45f), head, 2.dp.toPx())
                for (sign in listOf(-1, 1)) drawLine(Color.White, head,
                    head + Offset(sign * r * .108f, -r * .21f), 2.dp.toPx(), StrokeCap.Round)
            }
        }
        val alignment = listOf(Alignment.TopCenter, Alignment.CenterEnd, Alignment.BottomCenter, Alignment.CenterStart)
        labels.forEachIndexed { i, title ->
            Text(title, Modifier.align(alignment[i]).padding(10.dp), fontSize = 11.sp, lineHeight = 13.sp)
        }
        Text(wind?.roundToInt()?.toString() ?: "—", fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

/** 数字下方的迷你图示，紫外线沿分级色带表示，百分数沿完整量程表示。 */
@Composable
private fun Indicator(metric: Metric, value: String, note: String, number: Double?,
    samples: List<Double?> = emptyList(), open: () -> Unit,
) {
    WeatherGlass(Modifier.testTag("card_${metric.name}"), 800 + metric.ordinal, open = open) {
        Column(Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween) {
            IndicatorTitle(metric)
            Text(value, fontSize = if (value.length < 7) 29.sp else 21.sp, lineHeight = 34.sp,
                fontWeight = FontWeight.Medium)
            if (samples.isNotEmpty()) MiniTrend(metric, samples)
            else if (number != null) IndicatorBar(metric, number)
            Text(note, color = Color(0xE0FFFFFF), fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}

/** 风格化刻度辅以可读数值；体感差使用双向温差条。 */
@Composable
private fun IndicatorBar(metric: Metric, value: Double) {
    Canvas(Modifier.fillMaxWidth().height(26.dp)) {
        val start = 4.dp.toPx()
        val width = (size.width - 2 * start).coerceAtLeast(1f)
        val ratio = when (metric) {
            Metric.UV -> value / 11
            Metric.HUMIDITY, Metric.RAIN -> value / 100
            else -> .5 + value / 30
        }.toFloat().coerceIn(0f, 1f)
        val y = center.y
        val x = start + width * ratio
        val line = 4.dp.toPx()
        if (metric == Metric.UV) {
            drawLine(Brush.horizontalGradient(listOf(Color(0xFF5BED86), Color(0xFFFFDE4C),
                Color(0xFFFF8C44), Color(0xFFFF4769), Color(0xFFD75BFA))),
                Offset(start, y), Offset(start + width, y), line, StrokeCap.Round)
        } else {
            drawLine(Color(0x4007172A), Offset(start, y), Offset(start + width, y), line, StrokeCap.Round)
            drawLine(metric.tint, Offset(if (metric == Metric.FEELS) center.x else start, y), Offset(x, y),
                line, StrokeCap.Round)
        }
        drawCircle(Color(0xFF3D5369), 4.dp.toPx(), Offset(x, y))
        drawCircle(Color.White, 2.6.dp.toPx(), Offset(x, y))
    }
}

/** 用当天逐小时读数或逐日最高温绘制小趋势图，空缺的时段不连线。 */
@Composable
private fun MiniTrend(metric: Metric, values: List<Double?>) {
    val valid = values.filterNotNull()
    if (valid.isEmpty()) return
    val low = valid.min()
    val span = (valid.max() - low).coerceAtLeast(.01)
    Canvas(Modifier.fillMaxWidth().height(26.dp)) {
        val dx = size.width / values.lastIndex.coerceAtLeast(1)
        var previous: Offset? = null
        values.forEachIndexed { index, value ->
            val point = value?.let { Offset(dx * index, size.height * (.87f - .72f * ((it - low) / span).toFloat())) }
            if (point != null) previous?.let { drawLine(metric.tint, it, point, 1.8.dp.toPx(), StrokeCap.Round) }
            previous = point
        }
    }
}
