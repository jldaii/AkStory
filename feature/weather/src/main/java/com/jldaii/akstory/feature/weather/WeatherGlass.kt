package com.jldaii.akstory.feature.weather

import android.graphics.Bitmap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.*

/** 玻璃底色和粒子在内容下方绘制，水滴随卡片移动，点击和水平滑动仍由原控件接收。 */
@Composable
internal fun WeatherGlass(
    modifier: Modifier, seed: Int, first: Boolean = false, open: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val motion = LocalWeatherMotion.current
    val scene = motion?.scene
    Box(modifier, propagateMinConstraints = true) {
        Spacer(Modifier.matchParentSize().drawWithCache {
            val radius = CornerRadius(20.dp.toPx())
            val mask = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), radius)) }
            val surface = if (scene?.wet == true && scene.day) Color(0xB03B526D) else Color(0x80102949)
            val sheen = Brush.verticalGradient(listOf(Color(0x18D5EEFF), Color(0x0008172C), Color(0x0E06142B)))
            val count = (size.width * size.height / (density * density * 690f)).toInt().coerceIn(8, 220)
            onDrawBehind {
                drawRoundRect(surface, cornerRadius = radius)
                drawRoundRect(sheen, cornerRadius = radius)
                if (motion == null || scene == null) return@onDrawBehind
                if (scene.wet) {
                    val t = motion.seconds.value
                    clipPath(mask) { droplets(seed, count, t, scene) }
                    impacts(seed, t, scene, first)
                } else if (scene.sky == Sky.SNOW) {
                    frost(seed, scene.density)
                }
            }
        })
        Box(Modifier.clip(RoundedCornerShape(20.dp)).then(if (open != null) Modifier.clickable(onClick = open)
            else Modifier), propagateMinConstraints = true) { content() }
    }
}

/** 模拟水滴的透明球冠，暗色折射边、底部亮弧和左上方高光一次栅格化，绘制时只缩放。 */
private val waterBead by lazy {
    val n = 56
    val pixels = IntArray(n * n)
    for (j in 0 until n) for (i in 0 until n) {
        val x = (i + .5f) / n * 2 - 1
        val y = (j + .5f) / n * 2 - 1
        val r2 = x * x + y * y
        if (r2 >= 1f) continue
        val z = sqrt(1f - r2)
        val reflection = exp(-((x + .34f).pow(2) + (y + .53f).pow(2)) * 35f)
        val caustic = exp(-((y - .68f + x * x * .66f).pow(2) * 28f + x * x * 2.8f))
        val value = -(.74f - z * .6f) + y * .52f + reflection * 1.76f + caustic * .88f
        val opacity = (abs(value) * min(z * 5, 1f)).coerceIn(0f, 1f)
        pixels[j * n + i] = ((opacity * 255).roundToInt() shl 24) or (if (value < 0) 0x031327 else 0xEAF6FF)
    }
    Bitmap.createBitmap(pixels, n, n, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** 水珠先附着，超过临界体积后滑动，短暂停顿后沿同一条水痕加速。 */
internal fun beadTravel(progress: Float): Float {
    val first = ((progress - .30f) / .23f).coerceIn(0f, 1f)
    val last = ((progress - .62f) / .38f).coerceIn(0f, 1f)
    return .26f * first * first * (3f - 2f * first) + .74f * last * last
}

/** 雨点落到玻璃正面时短暂扩散，小滴停驻，大滴下滑并留下渐隐水迹。 */
private fun DrawScope.droplets(seed: Int, count: Int, t: Float, scene: WeatherScene) {
    val speed = .72f + scene.density * .32f
    repeat(count) { i ->
        val key = i * 113 + seed * 107
        val moving = i % 12 == 0
        val phase = t * speed / (if (moving) 3.9f + 2.4f * sample(key) else 7f + 14f * sample(key)) + sample(key + 55)
        val p = phase % 1f
        val salt = key + phase.toInt() * 1601
        val sizeFactor = sample(salt + 4)
        val base = if (moving) 2.25f + sizeFactor * 1.9f else .68f + sizeFactor * sizeFactor * 1.86f
        val radius = max(.6f, base * density * (.69f + .31f * p))
        val distance = if (moving) min(116 * density, size.height * .72f) * beadTravel(p) else 0f
        val left = size.width * sample(salt + 15)
        val y = sample(salt + 83) * size.height * (if (moving) .82f else 1f) + distance
        val x = left + sin(distance / density * .21f) * radius * .22f
        val fade = ((1 - p) * 8f).coerceAtMost(1f)
        val opacity = (if (moving) .54f else .36f) * fade * (.71f + .29f * scene.precipitation(t))
        if (p < .024f) {
            val impact = p / .024f
            drawCircle(Color.White.copy((1 - impact) * .28f), radius * (1 + impact * 2),
                Offset(x, y), style = Stroke(.55f * density))
        }
        if (distance > radius) {
            val tail = min(48 * density, distance)
            drawLine(Color(0xFFBDDDF2).copy(.13f * fade), Offset(left, y - tail), Offset(x, y),
                radius * .72f, StrokeCap.Round)
            drawLine(Color(0xFF031A38).copy(.16f * fade), Offset(left - radius * .37f, y - tail * .6f),
                Offset(x - radius * .37f, y), radius * .27f, StrokeCap.Round)
        }
        val ry = radius * (if (moving) 1.25f + .35f * p else .87f + .39f * sample(salt + 24))
        drawImage(waterBead, dstOffset = IntOffset((x - radius).roundToInt(), (y - ry).roundToInt()),
            dstSize = IntSize((radius * 2).roundToInt(), (ry * 2).roundToInt()), alpha = opacity)
    }
}

/** 抛射水珠在起点和终点均接触台面，飞行中点达到最高。 */
internal fun splashHeight(progress: Float) = (4f * progress * (1 - progress)).coerceAtLeast(0f)

/** 入射雨线和飞溅共用一条时间轴，命中瞬间在同一坐标产生水冠和向两侧的抛物线水珠。 */
private fun DrawScope.impacts(seed: Int, time: Float, scene: WeatherScene, first: Boolean) {
    val margin = 21 * density
    val width = size.width - 2 * margin
    if (width <= 0) return
    val strength = scene.precipitation(time)
    val slope = scene.rainSlope(time)
    val count = (width / density / (if (first) 18f else 31f) * sqrt(scene.density)).roundToInt().coerceIn(2, 40)
    val duration = if (first) .36f else .26f
    repeat(count) { i ->
        val k = seed * 421 + i * 13
        val interval = .88f + sample(k) * .94f
        val elapsed = time + 3 * sample(k + 1003)
        val age = elapsed % interval - .23f
        if (age > duration) return@repeat
        val event = elapsed.div(interval).toInt() * 43 + k
        val x = margin + width * (i + sample(event + 39)) / count
        val power = (.62f + .38f * sample(event + 6)) * min(1.22f, .56f + .5f * strength)
        if (age < 0) {
            val extent = (if (first) 132f else 12f) * density
            val y = age * density * (730 + 260 * power)
            if (y <= -extent) return@repeat
            val alpha = .62f * power * (1 + y / extent)
            val tail = max(-extent, y - (7 + 9 * power) * density)
            drawLine(Color.White.copy(alpha * .63f), Offset(x + tail * slope, tail),
                Offset(x + y * slope, y), .89f * density, StrokeCap.Round)
            drawCircle(Color.White.copy(alpha), .76f * density, Offset(x + y * slope, y))
            return@repeat
        }
        val p = age / duration
        val fade = (1 - p) * power
        val span = (2 + 16 * sqrt(p)) * density * power
        drawOval(Color.White.copy(.39f * fade), Offset(x - span, -density * .64f),
            Size(span * 2f, density * 1.3f))
        repeat(6) fragment@{ j ->
            val rnd = sample(event * 37 + j)
            val u = p / (.61f + .39f * rnd)
            if (u >= 1f) return@fragment
            val dx = (if (j % 2 == 0) -1 else 1) * (5 + 16 * sample(event + j + 77)) * u
            val dy = splashHeight(u) * (if (first) 19 else 10) * (.27f + .73f * rnd)
            val r = density * (.52f + .65f * rnd) * (1 - .39f * u)
            val point = Offset(x + density * dx * power, -density * dy * power)
            drawCircle(Color(0xFFDEEDFF).copy(.15f * fade), r * 1.9f, point)
            drawCircle(Color.White.copy(.68f * fade), r, point)
        }
    }
}

/** 积雪沿可见卡片顶边形成不均匀的薄层，圆角处逐渐消失。 */
private fun DrawScope.frost(seed: Int, strength: Float) {
    val span = size.width - density * 38
    if (span <= 0) return
    repeat(86) { i ->
        val p = i / 85f
        val thickness = (.48f + sample(seed * 90 + i) * 1.2f) * strength * sin(PI * p).toFloat()
        if (thickness > .1f) drawOval(Color.White.copy(.53f),
            Offset(19 * density + span * p, -density * thickness), Size(span / 45, density * (1 + thickness)))
    }
}
