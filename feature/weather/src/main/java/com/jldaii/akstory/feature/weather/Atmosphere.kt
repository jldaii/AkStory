package com.jldaii.akstory.feature.weather

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp
import kotlin.math.*

/** 清晨偏金色，傍晚偏珊瑚红；雨雾天气降低霞光透过率。 */
private fun WeatherScene.background(): Brush {
    val palette = when {
        sky == Sky.STORM && day -> listOf(Color(0xFF253554), Color(0xFF596A85), Color(0xFF293B58))
        !day && (wet || sky == Sky.CLOUD || sky == Sky.FOG) ->
            listOf(Color(0xFF10172D), Color(0xFF34435E), Color(0xFF121F34))
        !day -> listOf(Color(0xFF071330), Color(0xFF263D70), Color(0xFF151F40))
        wet -> listOf(Color(0xFF435671), Color(0xFF697D91), Color(0xFF405265))
        sky == Sky.FOG -> listOf(Color(0xFF647789), Color(0xFF93A6B4), Color(0xFF536D81))
        sky == Sky.SNOW -> listOf(Color(0xFF465C79), Color(0xFF859DB3), Color(0xFF53647C))
        sky == Sky.CLOUD || sky == Sky.UNKNOWN ->
            listOf(Color(0xFF456483), Color(0xFF7594B1), Color(0xFF375578))
        else -> listOf(Color(0xFF0D529E), Color(0xFF549CD9), Color(0xFF2874B2))
    }
    val dawn = phase == LightPhase.DAWN
    val warmth = twilight * when {
        wet || sky == Sky.FOG -> .38f
        sky == Sky.CLOUD || sky == Sky.SNOW -> .65f
        else -> 1f
    }
    return Brush.verticalGradient(
        0f to lerp(palette[0], if (dawn) Color(0xFF3C6590) else Color(0xFF302E62), warmth),
        .24f to lerp(palette[1], if (dawn) Color(0xFFD68B7D) else Color(0xFFC16977), warmth),
        .45f to lerp(palette[1], if (dawn) Color(0xFFEFBD89) else Color(0xFFF99B68), warmth),
        1f to lerp(palette[2], Color(0xFF4E5477), warmth),
    )
}

/** 分层绘制背景、天体、云带和天气粒子。只在尺寸或场景变化时创建画笔。 */
@Composable
internal fun Atmosphere(scene: WeatherScene, modifier: Modifier, seconds: State<Float>? = null) {
    val clouds = rememberClouds()
    Spacer(modifier.clipToBounds().drawWithCache {
        val sky = scene.sky
        val warm = scene.twilight
        val light = if (scene.day) 1f - warm * .5f else warm * .5f
        val backdrop = scene.background()
        val clear = sky == Sky.SUN || sky == Sky.NIGHT
        val open = clear || sky == Sky.PARTLY
        val dark = lerp(Color(0xFF15233C), if (open) Color(0xFF90AFD6) else Color(0xFF44536A), light)
        val bright = lerp(lerp(Color(0xFF667897), if (open) Color.White else Color(0xFFDEEFFF), light),
            if (scene.phase == LightPhase.DAWN) Color(0xFFFFE3AE) else Color(0xFFFFB496), warm * .83f)
        val cloudColor = cloudTint(dark, bright)
        val w = size.width
        val h = size.height
        val radius = min(w * .051f, h * .095f).coerceAtLeast(1f)
        val focus = if (!scene.day) Offset(w * .81f, h * .16f) else
            Offset(w * (.12f + .76f * scene.progress), h * (.36f - .35f * sin(PI * scene.progress).toFloat()))
        val sun = lerp(Color(0xFFFFFCDB), Color(0xFFFFDE96), warm)
        val glow = if (scene.day) sun else Color(0xFFBDD7FF)
        val halo = Brush.radialGradient(0f to glow, .12f to glow.copy(.72f), .32f to glow.copy(.19f),
            1f to glow.copy(0f), center = focus, radius = radius * 9)
        // 日间亮云和太阳会经过白色的状态栏、城市标题和左上角按钮，在文字区域加深遮罩。
        val veil = Brush.verticalGradient(
            0f to lerp(Color(0x330A1933), Color(0x820A1933), light),
            .12f to lerp(Color(0x140A1933), Color(0x6B0A1933), light),
            .31f to lerp(Color(0x1B11223D), Color(0x4511223D), light),
            .50f to Color(0x2211223D), 1f to Color(0x35091D37),
        )
        val cloudSpeed = (.005f + scene.wind * .024f) * (if (scene.drift < 0) -1 else 1)
        val shafts = Brush.horizontalGradient(0f to Color.Transparent, .35f to Color(0x12E0F2FF),
            .68f to Color(0x09F4F8FF), 1f to Color.Transparent, endX = w * .18f)
        val rainOrSnow = scene.wet || sky == Sky.SNOW
        val lightning = if (sky == Sky.STORM) Lightning(size) else null
        onDrawBehind {
            val t = seconds?.value ?: 0f
            drawRect(backdrop)
            if (scene.wet && scene.day) {
                repeat(6) { i ->
                    val x = (sample(113 + i) + .035f * sin(t * .36f + i)) * w
                    translate(x, 0f) {
                        rotate((.5f - x / w) * 18f, Offset.Zero) {
                            drawRect(shafts, size = androidx.compose.ui.geometry.Size(w * .18f, h))
                        }
                    }
                }
            }
            if (open && !scene.day) starlight(t, seconds != null)
            if (open) {
                val pulse = sin(t * .8f)
                drawCircle(halo, radius * 9, focus, alpha = .82f + .08f * pulse)
                if (scene.day) {
                    solarRays(focus, radius, t)
                    drawCircle(sun, radius, focus)
                } else {
                    drawCircle(Color(0xFFE4EDFF), radius, focus)
                    drawCircle(Color(0xFF182E59), radius * .93f, focus + Offset(radius * .39f, -radius * .22f))
                }
            }
            if (clouds != null) {
                val drift = t * cloudSpeed
                val top = when {
                    clear -> .33f
                    sky == Sky.PARTLY -> .24f
                    else -> .066f
                }
                val band = min(h * .32f, w * .75f)
                cloudBand(clouds, cloudColor, h * top, band, w * 1.52f,
                    .19f + drift * .52f, if (clear) .11f else .77f)
                if (!clear) {
                    cloudBand(clouds, cloudColor, h * (top + .054f + .012f * sin(.32f * t)), band * .84f,
                        w * 1.22f, .70f + drift, if (sky == Sky.FOG) .42f else .68f)
                    if (!open) cloudBand(clouds, cloudColor, h * .002f, band * 1.14f, w * 1.72f,
                        .36f + drift * .8f, .67f)
                }
                if (sky == Sky.FOG || sky == Sky.CLOUD) {
                    val fog = sky == Sky.FOG
                    repeat(if (fog) 5 else 2) { i ->
                        cloudBand(clouds, cloudColor, h * (.29f + .14f * i + .03f * sin(t * .24f + i)),
                            h * (if (fog) .36f else .26f), w * (1.65f + .21f * i),
                            i * .54f + drift * (i + 2), if (fog) .37f else .19f)
                    }
                }
            }
            lightning?.draw(this, t)
            drawRect(veil)
            if (seconds != null && rainOrSnow) {
                if (sky == Sky.SNOW) snow(t, scene) else rainfall(t, scene)
            }
        }
    })
}

/** 稀疏的近星带十字形衍射光，远星以不同频率闪烁，晴夜偶尔有流星划过。 */
private fun DrawScope.starlight(time: Float, moving: Boolean) {
    repeat(if (moving) 142 else 20) { i ->
        val depth = sample(i)
        val pulse = .52f + .31f * sin(time * (1.4f + depth) + i)
        val center = Offset(size.width * sample(i + 625), size.height * sample(i + 922) * .72f)
        val r = (.29f + depth * depth * .96f) * density
        drawCircle(Color.White.copy(alpha = pulse), r, center)
        if (i % 17 == 0) {
            val d = r * 3f
            drawLine(Color.White.copy(pulse * .5f), center - Offset(0f, d), center + Offset(0f, d), r * .42f)
            drawLine(Color.White.copy(pulse * .5f), center - Offset(d, 0f), center + Offset(d, 0f), r * .42f)
        }
    }
    val flight = (time + 6f) % 10f
    if (flight < 1f) {
        val point = Offset(size.width * (.97f - .68f * flight), size.height * (.01f + .21f * flight))
        repeat(14) { i ->
            val tail = Offset(size.width * .013f, -size.height * .004f)
            drawLine(Color.White.copy(sin(PI * flight).toFloat() * (14 - i) * .05f),
                point + tail * i.toFloat(), point + tail * (i + 1f), density * .75f)
        }
    }
}

/** 柔和的背光射线随薄云缓慢变化，限制在太阳附近，避免影响正文。 */
private fun DrawScope.solarRays(focus: Offset, radius: Float, time: Float) {
    repeat(40) { i ->
        val angle = i * 2.39996f + time * .024f
        val length = radius * (1.9f + 4.7f * sample(i))
        val strength = .028f + .014f * sin(i + time)
        drawLine(Color.White.copy(strength), focus, focus + Offset(cos(angle), sin(angle)) * length,
            radius * (.03f + .14f * sample(i + 88)), StrokeCap.Round)
    }
}
