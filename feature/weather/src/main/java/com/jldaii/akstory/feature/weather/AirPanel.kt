package com.jldaii.akstory.feature.weather

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jldaii.akstory.core.model.AirQuality
import com.jldaii.akstory.core.model.Forecast

/** 美国 AQI 六档上界，超过最高显示范围的读数仍展示原值。 */
internal fun airBand(index: Int) = when {
    index <= 50 -> 0
    index <= 100 -> 1
    index <= 150 -> 2
    index <= 200 -> 3
    index <= 300 -> 4
    else -> 5
}

/** 首张玻璃卡显示区域模型估算和使用的评价体系，不与本地监测站读数混用。 */
@Composable
internal fun AirPanel(data: Forecast, fahrenheit: Boolean) {
    val air = data.air ?: return
    var open by rememberSaveable { mutableStateOf(false) }
    if (open) DayDetails(data, 0, fahrenheit, Metric.AIR) { open = false }
    WeatherGlass(Modifier.fillMaxWidth().testTag("card_AIR"), 421, first = true, open = { open = true }) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val label = stringResource(R.string.weather_air_bands).split(',')[airBand(air.index)]
            Text("${air.index} · $label", fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                val bar = Brush.horizontalGradient(0f to Color(0xFF1ADCA3), .1f to Color(0xFFEFDD45),
                    .2f to Color(0xFFFF8C32), .3f to Color(0xFFFF4F60), .4f to Color(0xFFAA40A0),
                    .6f to Color(0xFF7F2243), 1f to Color(0xFF701D2D))
                val r = 5.dp.toPx()
                drawLine(bar, Offset(r, center.y), Offset(size.width - r, center.y), 5.dp.toPx(), StrokeCap.Round)
                val p = Offset(r + (size.width - 2 * r) * (air.index / 500f).coerceIn(0f, 1f), center.y)
                drawCircle(Color(0xFF344F6A), r, p)
                drawCircle(Color.White, r * .68f, p)
            }
            Text(stringResource(R.string.weather_air_caption), fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}

/** 污染物按原单位展示，同一个时次的分项数据只在相应日期显示。 */
@Composable
internal fun Pollutants(air: AirQuality) {
    Text(stringResource(R.string.weather_pollutants, air.time.takeLast(5)),
        fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    listOf("PM₂.₅" to air.pm25, "PM₁₀" to air.pm10, "O₃" to air.ozone,
        "NO₂" to air.dioxide, "SO₂" to air.sulphur, "CO" to air.monoxide).forEach { (key, value) ->
        WeatherValue(key, value?.let { stringResource(R.string.weather_ug, it) } ?: "—")
    }
    Text(stringResource(R.string.weather_air_caption), color = Color.LightGray)
}
