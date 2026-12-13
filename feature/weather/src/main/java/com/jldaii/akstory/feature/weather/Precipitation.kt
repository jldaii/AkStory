package com.jldaii.akstory.feature.weather

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.*

/** 投影到屏幕的风向决定雨线倾角，背景和落到卡片上的雨滴使用同一斜率。 */
internal fun WeatherScene.rainSlope(time: Float): Float =
    (.018f + wind * if (sky == Sky.STORM) .34f else .19f) * drift + .011f * sin(.97f * time)

/** 雨丝越近越亮、越长，尾部逐渐淡出。重生后改变横坐标，避免形成固定雨柱。 */
internal fun DrawScope.rainfall(time: Float, scene: WeatherScene) {
    val strength = scene.precipitation(time)
    val fine = scene.sky == Sky.DRIZZLE
    val slope = scene.rainSlope(time)
    val count = (size.width / density * .43f * sqrt(scene.density)).roundToInt().coerceIn(50, 350)
    val h = size.height + 42 * density
    repeat(count) { i ->
        val depth = sample(i + 12)
        val cycle = time * (.56f + depth * .88f) * (if (fine) .83f else 1.12f) + sample(i + 135)
        val progress = cycle % 1f
        val x = sample(831 * i + cycle.toInt()) * size.width + slope * (progress - .5f) * h
        val point = Offset((x + size.width) % size.width, h * progress - 10 * density)
        val length = (4f + depth * depth * 14f) * density * (if (fine) .78f else 1f)
        val delta = Offset(length * slope, length)
        val width = density * (.35f + .77f * depth * depth)
        val alpha = (.10f + .29f * depth * depth) * (.66f + .36f * strength)
        val tint = Color(0xFFE0F2FF)
        drawLine(tint.copy(alpha * .44f), point - delta, point, width * 1.2f, StrokeCap.Round)
        drawLine(tint.copy(alpha), point - delta * .48f, point, width, StrokeCap.Round)
        if (depth > .82f) drawCircle(tint.copy(alpha * .65f), width * .65f, point)
    }
}

/** 雪花分远中近景，下落速度、翻转和横摆由粒径决定，阵风同时推动整片雪幕。 */
internal fun DrawScope.snow(time: Float, scene: WeatherScene) {
    val breeze = scene.wind * scene.drift
    val gust = sin(.73f * time) * .046f
    val count = (size.width / density * .54f * scene.density).toInt().coerceIn(50, 344)
    repeat(count) { i ->
        val depth = sample(i + 117)
        val phase = time * (.4f + depth) + i * 3.2f
        val travel = (time * (.046f + depth * .14f) + sample(i + 438)) % 1f
        val drift = sin(phase) * .031f + breeze * (time * .105f + gust)
        val x = sample(i + 4321) + drift * (.5f + depth)
        val p = Offset((x - floor(x)) * size.width, travel * (size.height + 24 * density) - 12 * density)
        val r = (.51f + depth * depth * 2.52f) * density
        val tint = Color.White.copy(.29f + .43f * depth)
        drawCircle(tint, r * (.66f + .21f * sin(phase * 2f)), p)
        if (depth > .80f) {
            drawCircle(Color.White.copy(.11f), r * 1.36f, p)
            drawCircle(Color.White.copy(.045f), r * 2f, p)
        }
        if (depth > .93f) repeat(3) { n ->
            val angle = phase + n * PI.toFloat() / 3f
            val d = Offset(cos(angle), sin(angle)) * r * 1.35f
            drawLine(tint, p - d, p + d, density * .61f, StrokeCap.Round)
        }
    }
}

/** 云内闪电限制在顶部区域，间隔数秒的一次短脉冲，不做全屏白色频闪。 */
internal class Lightning(size: Size) {
    /** 预生成不同方向、不同分叉的闪电路径，复用到下一轮。 */
    private val bolts = List(5) { seed ->
        val start = size.width * if (seed % 2 == 0) .24f else .81f
        Path().apply {
            var x = start
            moveTo(x, 0f)
            for (i in 1..23) {
                val y = size.height * i * .013f
                x += (sample(seed * 201 + i) - .5f) * size.width * .093f
                lineTo(x, y)
                if (i == 9 || i == 16) {
                    val d = size.width * (if (i == 9) .065f else -.071f)
                    lineTo(x + d, y + size.height * .016f)
                    lineTo(x + d * .83f, y + size.height * .027f)
                    lineTo(x + d * 1.5f, y + size.height * .052f)
                    moveTo(x, y)
                }
            }
        }
    }

    /** 辐光在云顶最亮，下方内容区域保持原来的对比度。 */
    private val glow = Brush.verticalGradient(listOf(Color(0xFFCEDEFF), Color.Transparent), endY = size.height * .44f)

    /** 先出现冷色云光，电弧短暂显现后缓慢衰减。 */
    fun draw(scope: DrawScope, time: Float) = with(scope) {
        val t = time + 4.9f
        val cycle = (t / 6.6f).toInt()
        val age = t % 6.6f - sample(cycle) * 1.6f
        if (age in 0f..1f) {
            val pulse = (age * 14f).coerceAtMost(1f) * exp(-age * 4.8f)
            drawRect(glow, alpha = .57f * pulse)
            val path = bolts[cycle % bolts.size]
            drawPath(path, Color(0xFFA8CBFF).copy(.29f * pulse), style = Stroke(density * 6f))
            drawPath(path, Color.White.copy(pulse), style = Stroke(density * 1.3f))
        }
    }
}
