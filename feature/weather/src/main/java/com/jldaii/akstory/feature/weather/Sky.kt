package com.jldaii.akstory.feature.weather

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** 天气图形与本地化名称共享一个分类。
 * @property label 对应的天气描述资源。
 */
internal enum class Sky(@StringRes val label: Int) {
    SUN(R.string.weather_sun), NIGHT(R.string.weather_night), PARTLY(R.string.weather_partly),
    CLOUD(R.string.weather_cloud), FOG(R.string.weather_fog), DRIZZLE(R.string.weather_drizzle),
    RAIN(R.string.weather_rain), SHOWER(R.string.weather_shower), SNOW(R.string.weather_snow),
    STORM(R.string.weather_storm), UNKNOWN(R.string.weather_unknown),
}

/** 将 Open-Meteo 返回的 WMO 代码归并为易读天气现象，未知值不伪装成晴天。 */
internal fun sky(code: Int, day: Boolean = true) = when (code) {
    0, 1 -> if (day) Sky.SUN else Sky.NIGHT
    2 -> Sky.PARTLY
    3 -> Sky.CLOUD
    45, 48 -> Sky.FOG
    51, 53, 55, 56, 57 -> Sky.DRIZZLE
    61, 63, 65, 66, 67 -> Sky.RAIN
    80, 81, 82 -> Sky.SHOWER
    71, 73, 75, 77, 85, 86 -> Sky.SNOW
    95, 96, 99 -> Sky.STORM
    else -> Sky.UNKNOWN
}

/** 用相对坐标绘制云层，适配天气主图和小尺寸预报图标。 */
private fun DrawScope.cloud(tint: Color) {
    drawCircle(tint, 18f, Offset(29f, 55f))
    drawCircle(tint, 26f, Offset(52f, 46f))
    drawCircle(tint, 16f, Offset(76f, 57f))
    drawRect(tint, Offset(29f, 50f), Size(47f, 23f))
}

/** 渐变太阳或月牙，夜间使用匹配天空的遮罩色。 */
private fun DrawScope.orb(day: Boolean, center: Offset, radius: Float, mask: Color) {
    val colors = if (day) listOf(Color(0xFFFFF3A6), Color(0xFFFFAD32))
        else listOf(Color.White, Color(0xFFBDDFFF))
    drawCircle(Brush.verticalGradient(colors, center.y - radius, center.y + radius), radius, center)
    if (!day) drawCircle(mask, radius * .88f, center + Offset(radius * .43f, -radius * .34f))
}

/** 在 100 × 100 的逻辑画布上绘制天气符号，降水类型另用不同形状区分。 */
private fun DrawScope.symbol(sky: Sky, day: Boolean, mask: Color) {
    if (sky == Sky.SUN || sky == Sky.NIGHT) {
        drawCircle(Color(0x22FFF4AA), 46f, Offset(50f, 50f))
        orb(day, Offset(50f, 50f), 36f, mask)
        return
    }
    if (sky == Sky.PARTLY) orb(day, Offset(65f, 30f), 26f, mask)
    translate(top = 4f) { cloud(Color(0xFF99C2E7)) }
    cloud(Color(0xFFF2F8FF))
    when (sky) {
        Sky.RAIN, Sky.SHOWER, Sky.DRIZZLE -> repeat(if (sky == Sky.DRIZZLE) 2 else 3) {
            val x = 37f + 18 * it
            drawLine(Color(0xFF67CDFF), Offset(x, 80f), Offset(x - 5f, 92f), 6f, StrokeCap.Round)
        }
        Sky.SNOW -> repeat(3) { drawCircle(Color.White, 4f, Offset(30f + it * 20, 86f)) }
        Sky.STORM -> drawPath(Path().apply {
            moveTo(47f, 56f); lineTo(64f, 56f); lineTo(53f, 73f); lineTo(65f, 73f)
            lineTo(40f, 99f); lineTo(46f, 80f); lineTo(34f, 80f); close()
        }, Color(0xFFFFBF32))
        Sky.FOG -> repeat(2) { drawLine(Color(0xFFBCD9E9), Offset(20f, 83f + 9 * it),
            Offset(80f, 83f + 9 * it), 4f, StrokeCap.Round) }
        else -> Unit
    }
}

/** 逐小时与逐日列表共用的无位图图标，提供天气语义供读屏。 */
@Composable
internal fun WeatherIcon(code: Int, day: Boolean = true) {
    val sky = sky(code, day)
    val label = stringResource(sky.label)
    Canvas(Modifier.size(33.dp).semantics { contentDescription = label }) {
        scale(size.width / 100f, pivot = Offset.Zero) { symbol(sky, day, Color(0xFF354D79)) }
    }
}
