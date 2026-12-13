package com.jldaii.akstory.feature.weather

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jldaii.akstory.core.model.*
import com.jldaii.akstory.domain.Astronomy
import com.jldaii.akstory.domain.calculateAstronomy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.*

/** 天文计算在后台按时刻执行；非当天的选中日期以当地中午为相位参考。 */
@Composable
internal fun astronomy(data: Forecast, day: Day, solar: SolarTime): Astronomy? {
    val minute = if (day.date == solar.today.date) solar.minute else 720
    val moment by key(data.city, data.timezone, day.date) {
        produceState<Astronomy?>(null, minute) {
            value = withContext(Dispatchers.Default) {
                calculateAstronomy(data.city, data.timezone, day.date, minute)
            }
        }
    }
    return moment
}

/** 按受光面积推导明暗界线的椭圆弧，叠加低对比度月海纹理。 */
@Composable
private fun MoonDisc(info: Astronomy, modifier: Modifier) {
    Canvas(modifier) {
        val r = size.minDimension * .48f
        drawCircle(Brush.radialGradient(listOf(Color(0xFF566276), Color(0xFF26364B)), center, r), r)
        val sign = if (info.waxing) 1 else -1
        val lit = Path().apply {
            moveTo(center.x, center.y - r)
            for (i in 0..90) {
                val a = PI * i / 90
                lineTo(center.x + sign * r * sin(a).toFloat(), center.y - r * cos(a).toFloat())
            }
            for (i in 90 downTo 0) {
                val a = PI * i / 90
                lineTo(center.x + sign * r * sin(a).toFloat() * (1 - 2 * info.light.toFloat()),
                    center.y - r * cos(a).toFloat())
            }
            close()
        }
        clipPath(lit) {
            drawCircle(Brush.radialGradient(listOf(Color(0xFFF1F5FC), Color(0xFFA6B5CB)), center, r), r)
        }
        repeat(220) { i ->
            val a = 2f * PI.toFloat() * sample(i)
            val d = sqrt(sample(i + 1242)) * .97f
            val p = center + Offset(cos(a), sin(a)) * (r * d)
            val radius = min(1f - d, sample(i + 174) * .12f) * r
            drawCircle(Color(0x11091328), radius, p)
            drawCircle(Color(0x0CFFFFFF), radius * .76f, p - Offset(radius * .19f, radius * .22f))
        }
    }
}

/** 月相名称与天文库的八个相位相对应。 */
@Composable
private fun Astronomy.phaseName() = stringResource(R.string.weather_lunar_names).split(',')[phase]

/** 城市月相概览，点击进入所选日期的完整时间表。 */
@Composable
internal fun MoonCard(info: Astronomy, open: () -> Unit) {
    WeatherGlass(Modifier.layoutId("wide").testTag("card_MOON"), 730, open = open) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                IndicatorTitle(Metric.MOON, info.phaseName())
                WeatherValue(stringResource(R.string.weather_lit), "${(info.light * 100).roundToInt()}%")
                WeatherValue(stringResource(R.string.weather_moonset), info.moonset ?: "—")
                WeatherValue(stringResource(R.string.weather_next_full),
                    if (info.remaining > 0) pluralStringResource(R.plurals.weather_days_away, info.remaining.toInt(), info.remaining)
                    else stringResource(R.string.weather_today))
            }
            MoonDisc(info, Modifier.size(120.dp))
        }
    }
}

/** 详情随选中日期重新计算照明比例、月出月落和下一次满月日期。 */
@Composable
internal fun MoonDetails(info: Astronomy?) {
    if (info != null) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            MoonDisc(info, Modifier.size(178.dp))
            Text(info.phaseName(), fontSize = 21.sp)
        }
        WeatherValue(stringResource(R.string.weather_lit), "${(info.light * 100).roundToInt()}%")
        WeatherValue(stringResource(R.string.weather_moonrise), info.moonrise ?: "—")
        WeatherValue(stringResource(R.string.weather_moonset), info.moonset ?: "—")
        WeatherValue(stringResource(R.string.weather_next_full), info.fullMoon)
        Text(stringResource(R.string.weather_astro_note), color = Color.LightGray, fontSize = 13.sp)
    } else Text("—")
}
