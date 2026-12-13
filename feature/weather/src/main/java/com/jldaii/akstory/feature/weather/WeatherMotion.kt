package com.jldaii.akstory.feature.weather

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.*
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.jldaii.akstory.core.model.Forecast
import kotlin.math.sin

/**
 * 一页天气共享同一套模拟参数，无需在每帧查询定位、数据库或网络。
 * @property sky 天气现象，对应天气页的图标分类。
 * @property day 城市当地的昼夜状态。
 * @property wind 由十米风速折算的无量纲风力，控制云速、雨斜率和雪花漂移。
 * @property density 降水相对强度，决定粒子数量、雨滴长度和溅水频率。
 * @property phase 预报所在地或用户预览的光照阶段。
 * @property progress 日出至日落的白昼进度。
 * @property drift 风向投影，正值向右，负值向左。
 * @property twilight 晨昏光照权重，日出日落时最大，超过一小时淡出。
 */
internal data class WeatherScene(
    val sky: Sky,
    val day: Boolean,
    val wind: Float = .25f,
    val density: Float = 1f,
    val twilight: Float = 0f,
    val phase: LightPhase = if (day) LightPhase.DAY else LightPhase.NIGHT,
    val progress: Float = .5f,
    val drift: Float = -.6f,
) {
    /** 只有液态降水才会在玻璃上形成水珠。 */
    val wet = sky == Sky.DRIZZLE || sky == Sky.RAIN || sky == Sky.SHOWER || sky == Sky.STORM

    /** 阵雨随雨带移动时强时弱，其他降水在同一份预报下保持稳定。 */
    fun precipitation(time: Float): Float = when (sky) {
        Sky.SHOWER -> density * (.69f + .31f * sin(time * .98f))
        else -> density
    }

    /** 按晨、昼、暮、夜的顺序循环预览，各天气保留自己的风和降水参数。 */
    fun nextLight() = previewScene(sky, LightPhase.entries[(phase.ordinal + 1) % LightPhase.entries.size])
}

/** 预览取典型风力和雨雪强度，避免无风城市预览雷暴时依然风平浪静。 */
internal fun previewScene(condition: Sky, phase: LightPhase): WeatherScene {
    val day = phase != LightPhase.NIGHT
    val sky = if (condition == Sky.SUN || condition == Sky.NIGHT) sky(0, day) else condition
    val wind = when (sky) {
        Sky.STORM -> .91f
        Sky.SHOWER -> .64f
        Sky.DRIZZLE, Sky.FOG -> .12f
        else -> .32f
    }
    return WeatherScene(sky, day, wind, when (sky) {
        Sky.DRIZZLE -> .53f
        Sky.STORM -> 1.55f
        Sky.SHOWER -> 1.4f
        else -> 1f
    }, twilight = if (phase == LightPhase.DAWN || phase == LightPhase.DUSK) .94f else 0f,
        phase = phase, progress = when (phase) {
            LightPhase.DAWN -> .03f
            LightPhase.DUSK -> .97f
            else -> .45f
        })
}

/** 由同一座城市的实况驱动各层画面，保留 WMO 小雨、大雨和降雪强度的差别。 */
internal fun Forecast?.weatherScene(solar: SolarTime? = null): WeatherScene {
    if (this == null) return WeatherScene(Sky.UNKNOWN, true)
    val density = when (code) {
        51, 56 -> .38f
        53, 57, 71, 77 -> .55f
        55, 61, 66, 80, 85 -> .76f
        65, 67, 75, 82, 86, 95 -> 1.38f
        96, 99 -> 1.62f
        else -> 1f
    }
    val day = solar?.day ?: daylight
    return WeatherScene(sky(code, day), day, (wind / 42.0).toFloat().coerceIn(0f, 1f),
        density, solar?.twilight ?: 0f, solar?.phase ?: if (day) LightPhase.DAY else LightPhase.NIGHT,
        solar?.progress ?: .5f, direction?.let { -sin(Math.toRadians(it)).toFloat() } ?: -.6f)
}

/**
 * 共享绘制时钟。读取时间只发生在绘制阶段，不会让文字和列表每帧重组。
 * @property scene 当前实况或临时预览场景。
 * @property seconds 从本次可见周期开始的动画秒数。
 */
internal class WeatherMotion(val scene: WeatherScene, val seconds: State<Float>)

/** 预报卡片和天空使用同一帧的时间，只在当前天气页提供。 */
internal val LocalWeatherMotion = staticCompositionLocalOf<WeatherMotion?> { null }

/** 未选中城市、后台页面和关闭系统动画的设备保留静态画面。 */
@Composable
internal fun rememberWeatherMotion(scene: WeatherScene, selected: Boolean): WeatherMotion {
    var resumed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        resumed = true
        onPauseOrDispose { resumed = false }
    }
    val seconds = if (selected && resumed) {
        val transition = rememberInfiniteTransition(label = "weather")
        transition.animateFloat(0f, 3600f, infiniteRepeatable(tween(3_600_000, easing = LinearEasing)), label = "time")
    } else remember { mutableFloatStateOf(0f) }
    return remember(scene, seconds) { WeatherMotion(scene, seconds) }
}

/** 用整数散列生成稳定的 0 至 1 采样，同一粒子在连续帧间不会随机跳动。 */
internal fun sample(seed: Int): Float {
    var x = seed * 0x45d9f3b + 0x1d31e79f
    x = (x xor (x ushr 16)) * 0x45d9f3b
    x = (x xor (x ushr 16)) * 0x45d9f3b
    return ((x xor (x ushr 16)) ushr 8) / 16777216f
}
