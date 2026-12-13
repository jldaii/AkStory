package com.jldaii.akstory.feature.weather

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jldaii.akstory.core.model.Day
import kotlin.math.roundToInt

/** 比较所选日与本次预报的日均高低温。华氏温差只乘比例，不加 32。 */
@Composable
internal fun AverageDetails(days: List<Day>, day: Day, fahrenheit: Boolean, choose: (Int) -> Unit) {
    val meanHigh = days.map { it.high }.average()
    val meanLow = days.map { it.low }.average()
    val min = days.minOf { it.low }
    val span = (days.maxOf { it.high } - min).coerceAtLeast(.1)
    val delta = ((day.high - meanHigh) * (if (fahrenheit) 1.8 else 1.0)).roundToInt()
    Text(stringResource(R.string.weather_average_delta, (if (delta > 0) "+" else "") + "$delta°"), fontSize = 25.sp)
    Text(stringResource(R.string.weather_average_explain), color = Color.LightGray, fontSize = 13.sp)
    WeatherValue(stringResource(R.string.weather_average_days, days.size), meanHigh.degrees(fahrenheit))
    WeatherValue(stringResource(R.string.weather_average_days_low, days.size), meanLow.degrees(fahrenheit))
    days.forEachIndexed { i, item ->
        val active = item == day
        val tint = if (active) Color(0xFF70E7FF) else Color.White
        Row(Modifier.fillMaxWidth().clickable { choose(i) }.heightIn(min = 40.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(item.date.takeLast(5), color = tint, fontSize = 13.sp)
            Text(item.low.degrees(fahrenheit), color = tint, fontSize = 13.sp)
            Canvas(Modifier.weight(1f).height(14.dp)) {
                val left = ((item.low - min) / span).toFloat() * size.width
                val right = ((item.high - min) / span).toFloat() * size.width
                val mean = ((meanHigh - min) / span).toFloat() * size.width
                drawLine(Color(0x33FFFFFF), Offset(0f, center.y), Offset(size.width, center.y), 6.dp.toPx(), StrokeCap.Round)
                drawLine(if (active) tint else Color(0xFF65A0AB), Offset(left, center.y), Offset(right, center.y),
                    6.dp.toPx(), StrokeCap.Round)
                drawLine(Color.White, Offset(mean, 0f), Offset(mean, size.height), 1.dp.toPx())
            }
            Text(item.high.degrees(fahrenheit), color = tint, fontSize = 13.sp)
        }
    }
}
