package com.jldaii.akstory.feature.weather

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.jldaii.akstory.core.designsystem.Symbol
import com.jldaii.akstory.core.model.Hour
import kotlin.math.roundToInt

/**
 * 摘要、逐小时详情和每日对比共用同一套指标定义与单位。
 * @property label 中英文指标名称。
 * @property icon 指标对应的本地矢量图。
 * @property tint 曲线和选中态的强调色。
 */
internal enum class Metric(@StringRes val label: Int, val icon: Symbol, val tint: Color) {
    CONDITIONS(R.string.weather_temp, Symbol.THERMOMETER, Color(0xFF6CD7FF)),
    FEELS(R.string.weather_feels, Symbol.THERMOMETER, Color(0xFF68DBFA)),
    RAIN(R.string.weather_rainfall, Symbol.DROP, Color(0xFF51C8FF)),
    AMOUNT(R.string.weather_amount, Symbol.DROP, Color(0xFF51C8FF)),
    WIND(R.string.weather_wind, Symbol.WIND, Color(0xFF62EAD8)),
    GUST(R.string.weather_gust, Symbol.WIND, Color(0xFF81E1B9)),
    UV(R.string.weather_uv, Symbol.SUN, Color(0xFFF1D568)),
    VISIBILITY(R.string.weather_visibility, Symbol.SEARCH, Color(0xFFE7EAF3)),
    HUMIDITY(R.string.weather_humidity, Symbol.DROP, Color(0xFF9D8EFF)),
    PRESSURE(R.string.weather_pressure, Symbol.GALLERY, Color(0xFFD577FF)),
    AIR(R.string.weather_air, Symbol.WIND, Color(0xFF65DAA1)),
    MOON(R.string.weather_moon, Symbol.MOON, Color(0xFFD2E4FC)),
    AVERAGE(R.string.weather_average, Symbol.GALLERY, Color(0xFF88F7BD)),
    SOLAR(R.string.weather_sun_cycle, Symbol.SUN, Color(0xFFFFD482)),
}

/** 取出原生单位下的预报读数，缺测值在图中留空。 */
internal fun Hour.reading(metric: Metric): Double? = when (metric) {
    Metric.CONDITIONS -> temperature
    Metric.FEELS -> feelsLike
    Metric.WIND -> wind
    Metric.GUST -> gust
    Metric.RAIN -> rainChance?.toDouble()
    Metric.AMOUNT -> precipitation
    Metric.HUMIDITY -> humidity?.toDouble()
    Metric.VISIBILITY -> visibility
    Metric.PRESSURE -> pressure
    Metric.UV -> uv
    Metric.AIR -> airIndex
    Metric.MOON, Metric.AVERAGE, Metric.SOLAR -> null
}

/** 仅在最终显示时进行温标、距离和小数位的转换。 */
@Composable
internal fun Metric.format(value: Double?, fahrenheit: Boolean): String {
    if (value == null || !value.isFinite()) return "—"
    return when (this) {
        Metric.CONDITIONS, Metric.FEELS -> value.degrees(fahrenheit)
        Metric.WIND, Metric.GUST -> stringResource(R.string.weather_kmh, value.roundToInt())
        Metric.RAIN, Metric.HUMIDITY -> "${value.roundToInt()}%"
        Metric.PRESSURE -> stringResource(R.string.weather_hpa, value.roundToInt())
        Metric.VISIBILITY -> stringResource(R.string.weather_km, value / 1000)
        Metric.AMOUNT -> stringResource(R.string.weather_mm, value)
        Metric.UV, Metric.AIR -> value.roundToInt().toString()
        Metric.MOON, Metric.AVERAGE, Metric.SOLAR -> "—"
    }
}

/** 气象风向以风的来向为准，转成最接近的十六方位。 */
@Composable
internal fun directionText(degrees: Double?): String {
    if (degrees == null) return "—"
    val names = stringResource(R.string.weather_directions).split(", ")
    val angle = (degrees.roundToInt() % 360 + 360) % 360
    return names[(angle / 22.5).roundToInt() % 16] + " " + angle + "°"
}
