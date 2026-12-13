package com.jldaii.akstory.feature.weather

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jldaii.akstory.core.designsystem.*
import com.jldaii.akstory.core.model.*
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToInt

/** 预报面板内的次要说明和分隔线基色。 */
private val secondary = Color(0xD0FFFFFF)

/** 预报卡片的统一标题和分隔布局，右侧可插入指标切换入口。 */
@Composable
private fun Panel(
    title: String, icon: Symbol, open: () -> Unit, first: Boolean = false, trailing: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    WeatherGlass(Modifier.fillMaxWidth(), icon.ordinal, first = first, open = open) {
        Column(Modifier.padding(vertical = 10.dp)) {
            Row(Modifier.padding(horizontal = 16.dp).heightIn(min = 30.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Glyph(icon, tint = secondary)
                Spacer(Modifier.width(8.dp))
                Text(title, Modifier.weight(1f), color = secondary, fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.labelMedium)
                trailing()
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), color = Color(0x36FFFFFF))
            content()
        }
    }
}

/** 天气、降水概率、风速的分段条与逐小时详情使用同一套指标。 */
@Composable
internal fun Hourly(data: Forecast, fahrenheit: Boolean) {
    var metric by rememberSaveable { mutableStateOf(Metric.CONDITIONS) }
    var picked by rememberSaveable(data.asOf) { mutableIntStateOf(-1) }
    val hour = data.hours.getOrNull(picked)
    if (hour != null) {
        val index = data.days.indexOfFirst { day -> day.hours.any { it === hour } }.coerceAtLeast(0)
        DayDetails(data, index, fahrenheit, metric, hour.time) { picked = -1 }
    }
    Panel(stringResource(R.string.weather_hourly), Symbol.CLOCK, open = { picked = 0 }, first = data.air == null, trailing = {
        Row(Modifier.clip(CircleShape).background(Color(0x280F1E35)).padding(3.dp).testTag("metric")) {
            listOf(Metric.CONDITIONS, Metric.RAIN, Metric.WIND).forEach { choice ->
                Box(Modifier.size(42.dp, 32.dp).clip(CircleShape).testTag("hour_${choice.name}")
                    .background(if (choice == metric) Color(0x36FFFFFF) else Color.Transparent)
                    .clickable { metric = choice }, contentAlignment = Alignment.Center) {
                    Glyph(choice.icon, stringResource(choice.label), Color.White)
                }
            }
        }
    }) {
        key(data.hours.first().time) {
            LazyRow(Modifier.testTag("hours"), contentPadding = PaddingValues(horizontal = 10.dp)) {
                itemsIndexed(data.hours) { i, item ->
                    val now = i == 0 && item.time.take(2) == data.asOf.substring(11, 13)
                    Column(Modifier.width(if (metric == Metric.WIND) 92.dp else 63.dp)
                        .testTag("hourly_$i").clickable { picked = i }.padding(vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (now) stringResource(R.string.weather_now) else item.time,
                            fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        WeatherIcon(item.code, item.daylight)
                        if (metric == Metric.CONDITIONS) {
                            Text(if ((item.rainChance ?: 0) >= 20) "${item.rainChance}%" else "",
                                color = Color(0xFF80E1FF), fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 14.sp)
                        }
                        Text(metric.format(item.reading(metric), fahrenheit),
                            fontSize = if (metric == Metric.WIND) 13.sp else 17.sp,
                            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

/** 同一周标尺上显示每日最低和最高温，白点表示今天实况所处位置。 */
@Composable
internal fun Week(data: Forecast, fahrenheit: Boolean) {
    val days = data.days
    var detail by rememberSaveable(days.first().date) { mutableIntStateOf(-1) }
    if (detail in days.indices) {
        DayDetails(data, detail, fahrenheit) { detail = -1 }
    }
    val locale = LocalConfiguration.current.locales[0]
    val parser = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val weekday = remember(locale) { SimpleDateFormat("EEE", locale) }
    val min = days.minOf { it.low }
    val spread = (days.maxOf { it.high } - min).coerceAtLeast(1.0)
    Panel(stringResource(R.string.weather_week, days.size), Symbol.CALENDAR, open = { detail = 0 }) {
        days.forEachIndexed { index, day ->
            if (index != 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Color(0x26FFFFFF))
            val name = if (index == 0) stringResource(R.string.weather_today)
                else parser.parse(day.date)?.let { weekday.format(it) } ?: day.date
            Row(Modifier.fillMaxWidth().heightIn(min = 51.dp).testTag("day_$index")
                .clickable { detail = index }.padding(horizontal = 16.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name, Modifier.width(54.dp), fontWeight = FontWeight.Medium)
                Column(Modifier.width(38.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    WeatherIcon(day.code)
                    if ((day.chance ?: 0) >= 20) Text("${day.chance}%", color = Color(0xFFA2DEFF),
                        fontSize = 11.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold)
                }
                Text(day.low.degrees(fahrenheit), Modifier.widthIn(min = 34.dp), textAlign = TextAlign.End, color = secondary)
                TemperatureBar(
                    ((day.low - min) / spread).toFloat(), ((day.high - min) / spread).toFloat(),
                    if (index == 0) ((data.temperature - min) / spread).toFloat() else null,
                    Modifier.weight(1f).height(14.dp),
                )
                Text(day.high.degrees(fahrenheit), Modifier.widthIn(min = 34.dp), fontWeight = FontWeight.Medium)
            }
        }
    }
}

/** 渐变沿整条十日温标绘制，不同天相同温度对应相同颜色。 */
@Composable
private fun TemperatureBar(low: Float, high: Float, now: Float?, modifier: Modifier) {
    Canvas(modifier) {
        val left = 4.dp.toPx()
        val width = (size.width - 2 * left).coerceAtLeast(1f)
        val y = size.height / 2
        drawLine(Color(0x45091A32), Offset(left, y), Offset(width + left, y), 5.dp.toPx(), StrokeCap.Round)
        val paint = Brush.horizontalGradient(listOf(Color(0xFF62D6FF), Color(0xFF8BE6BD),
            Color(0xFFFFD85A), Color(0xFFFF955A)))
        drawLine(paint, Offset(left + width * low, y), Offset(left + width * high, y), 5.dp.toPx(), StrokeCap.Round)
        if (now != null) {
            val point = Offset(left + width * now.coerceIn(0f, 1f), y)
            drawCircle(Color(0xFF284966), 5.dp.toPx(), point)
            drawCircle(Color.White, 3.dp.toPx(), point)
        }
    }
}

/** 服务要求在数据附近保留链接，完整的数据处理说明集中在设置页。 */
@Composable
internal fun Attribution() {
    val uri = LocalUriHandler.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        TextButton(onClick = {
            try {
                uri.openUri("https://open-meteo.com/")
            } catch (_: IllegalArgumentException) {
                // 没有浏览器时保留天气内容。
            }
        }) {
            Text("Open-Meteo", color = secondary, style = MaterialTheme.typography.labelSmall)
        }
    }
}
