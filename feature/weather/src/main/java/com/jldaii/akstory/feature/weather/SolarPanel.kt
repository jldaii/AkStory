package com.jldaii.akstory.feature.weather

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jldaii.akstory.core.model.Day
import com.jldaii.akstory.domain.Astronomy
import java.util.Locale

/** 曲线横轴固定为当地午夜到次日午夜，越过地平线的两点使用预报时间。 */
@Composable
private fun SunArc(solar: SolarTime, modifier: Modifier, detailed: Boolean = false, showNow: Boolean = true) {
    Canvas(modifier) {
        if (!solar.valid) return@Canvas
        val y = size.height * .48f
        val amplitude = size.height * .38f
        if (detailed) {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF324455), Color(0xFF68758A)), endY = y),
                size = Size(size.width, y))
            repeat(5) { i ->
                val x = size.width * i / 4
                drawLine(Color(0x33FFFFFF), Offset(x, 0f), Offset(x, size.height), .5.dp.toPx())
                val level = size.height * i / 4
                drawLine(Color(0x22FFFFFF), Offset(0f, level), Offset(size.width, level), .5.dp.toPx())
            }
        }
        val curve = Path()
        for (i in 0..240) {
            val top = y - amplitude * solar.altitude(i * 6)
            if (i == 0) curve.moveTo(0f, top) else curve.lineTo(size.width * i / 240f, top)
        }
        val pen = Stroke(if (detailed) 3.dp.toPx() else 3.6.dp.toPx())
        drawPath(curve, if (detailed) Color(0x33FFFFFF) else Color(0x550B2039), style = pen)
        clipRect(bottom = y) { drawPath(curve, Color(0x99F4F9FF), style = pen) }
        drawLine(Color(0x77FFFFFF), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        if (showNow) {
            val p = Offset(size.width * solar.minute / 1440, y - amplitude * solar.altitude(solar.minute))
            val radius = (if (detailed) 25.dp else 16.dp).toPx()
            drawCircle(Brush.radialGradient(listOf(Color(0xD4FFFFFF), Color(0x00FFFFFF)), p, radius), radius, p)
            drawCircle(Color.White, radius * .29f, p)
        }
    }
}

/** 显示日出日落中即将发生的一项，并将另一项保留在图下。 */
@Composable
internal fun SolarCard(solar: SolarTime, modifier: Modifier, open: () -> Unit) {
    WeatherGlass(modifier.testTag("card_SOLAR"), 331, open = open) {
        Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            val name = when {
                solar.nextDay && solar.day -> R.string.weather_sunset_next
                solar.nextDay -> R.string.weather_sunrise_next
                solar.day -> R.string.weather_sunset
                else -> R.string.weather_sunrise
            }
            val opposite = if (solar.day) R.string.weather_sunrise else R.string.weather_sunset
            Column(Modifier.padding(horizontal = 14.dp)) {
                IndicatorTitle(Metric.SOLAR, stringResource(name))
                Text(solar.next ?: "—", fontSize = 30.sp, fontWeight = FontWeight.Medium)
            }
            if (solar.valid) SunArc(solar, Modifier.fillMaxWidth().height(78.dp))
            else Text(stringResource(R.string.weather_solar_missing), Modifier.padding(14.dp), fontSize = 13.sp)
            Text(stringResource(opposite) + "  " + ((if (solar.day) solar.today.sunrise else solar.today.sunset) ?: "—"),
                Modifier.padding(horizontal = 14.dp), fontSize = 13.sp)
        }
    }
}

/** 将日照长度和距下一次日出或日落的时间统一换成当地小时、分钟。 */
@Composable
private fun duration(minutes: Int) = stringResource(R.string.weather_duration, minutes / 60, minutes % 60)

/** 日照详情使用选择日期的交点；只有当天展示实时光点和倒计时。 */
@Composable
internal fun SolarDetails(solar: SolarTime, day: Day, days: List<Day>, astronomy: Astronomy?) {
    val active = solar.today.date == day.date
    val chart = if (active) solar else SolarTime(day, null, 720, true)
    if (!chart.valid) {
        Text(stringResource(R.string.weather_solar_missing))
        return
    }
    if (active) {
        val next = localMinutes(solar.next)
        val heading = stringResource(if (solar.day) R.string.weather_sunset else R.string.weather_sunrise)
        val label = if (solar.nextDay) stringResource(R.string.weather_next_day, heading) else heading
        Text(label + "  " + (solar.next ?: "—"), fontSize = 27.sp, fontWeight = FontWeight.Medium)
        if (next != null) Text(stringResource(R.string.weather_solar_next,
            duration(next + (if (solar.nextDay) 1440 else 0) - solar.minute)), color = Color.LightGray)
    }
    SunArc(chart, Modifier.fillMaxWidth().height(222.dp).testTag("sun_graph"), detailed = true, showNow = active)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        for (i in 0..4) Text(String.format(Locale.ROOT, "%02d:00", i * 6), color = Color.LightGray, fontSize = 11.sp)
    }
    Column(Modifier.fillMaxWidth().background(Color(0x0FFFFFFF), RoundedCornerShape(14.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (active) WeatherValue(stringResource(R.string.weather_local_clock),
            String.format(Locale.ROOT, "%02d:%02d", chart.minute / 60, chart.minute % 60))
        if (astronomy != null) WeatherValue(stringResource(R.string.weather_first_light), astronomy.dawn ?: "—")
        WeatherValue(stringResource(R.string.weather_sunrise), day.sunrise ?: "—")
        WeatherValue(stringResource(R.string.weather_sunset), day.sunset ?: "—")
        if (astronomy != null) WeatherValue(stringResource(R.string.weather_last_light), astronomy.dusk ?: "—")
        WeatherValue(stringResource(R.string.weather_daylength), duration(chart.length))
    }
    Text(stringResource(R.string.weather_sun_cycle), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    days.forEach { item ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(item.date.takeLast(5), Modifier.width(62.dp),
                color = if (day == item) Color(0xFF65DAFF) else Color.White)
            Text(item.sunrise ?: "—", fontSize = 13.sp)
            Canvas(Modifier.weight(1f).height(8.dp).padding(horizontal = 12.dp)) {
                val start = localMinutes(item.sunrise) ?: return@Canvas
                val end = localMinutes(item.sunset) ?: return@Canvas
                val dx = size.width / 1440f
                drawLine(Color(0x33FFFFFF), Offset(0f, center.y), Offset(size.width, center.y),
                    5.dp.toPx(), StrokeCap.Round)
                if (start < end) drawLine(Color(0xFFFFCC76), Offset(dx * start, center.y), Offset(dx * end, center.y),
                    5.dp.toPx(), StrokeCap.Round)
            }
            Text(item.sunset ?: "—", fontSize = 13.sp)
        }
    }
}
