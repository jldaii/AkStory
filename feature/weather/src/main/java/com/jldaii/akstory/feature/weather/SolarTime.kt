package com.jldaii.akstory.feature.weather

import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.jldaii.akstory.core.model.Day
import com.jldaii.akstory.core.model.Forecast
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.*

/** 城市本地的四种光照阶段，预览可以依次切换。 */
internal enum class LightPhase { DAWN, DAY, DUSK, NIGHT }

/**
 * 当地时间和日出日落的共同基准，天空和太阳轨迹卡不能各自读取手机时区。
 * @property today 当地当前日期对应的预报日。
 * @property tomorrow 下一预报日，用于日落后的下次日出。
 * @property minute 当地午夜以来的分钟数。
 * @property fallback 没有日出日落记录时采用服务返回的昼夜标志。
 */
internal data class SolarTime(val today: Day, val tomorrow: Day?, val minute: Int, val fallback: Boolean) {
    /** 太阳越过地平线的起始分钟。 */
    val rise = localMinutes(today.sunrise)

    /** 太阳落到地平线下的分钟。 */
    val set = localMinutes(today.sunset)

    /** 同一天两个有效交点才允许绘制轨迹。 */
    val valid = rise != null && set != null && rise != set

    /** 在极高纬地区允许日落早于日出，昼长跨过当地午夜。 */
    val length = if (valid) (set!! - rise!! + 1440) % 1440 else 0

    /** 按真实交点区分日间和夜间，无交点时保留预报的极昼或极夜标记。 */
    val day = if (valid) (minute - rise!! + 1440) % 1440 < length else fallback

    /** 太阳在白昼中的归一位置，阴雨天也保留真实的昼夜进度。 */
    val progress = if (valid && day) ((minute - rise!! + 1440) % 1440).toFloat() / length else .5f

    /** 下次交点已跨到第二天时必须读取次日时间。 */
    val nextDay = valid && minute >= (if (day) set!! else rise!!)

    /** 当前为白天则展示下一次日落，夜间展示下一次日出。 */
    val next = (if (nextDay) tomorrow else today)?.let { if (day) it.sunset else it.sunrise }

    /** 离最近一次日出或日落的分钟数，包含跨午夜的极地情况。 */
    private fun distance(at: Int?): Int {
        if (at == null) return 1440
        val span = abs(minute - at)
        return min(span, 1440 - span)
    }

    /** 用一个小时的时间窗平滑过渡晨曦和晚霞。 */
    val twilight = if (valid) (1f - min(distance(rise), distance(set)) / 60f).coerceIn(0f, 1f) else 0f

    /** 晨昏调色独立于太阳是否已经越过地平线。 */
    val phase = when {
        twilight > 0 && distance(rise) < distance(set) -> LightPhase.DAWN
        twilight > 0 -> LightPhase.DUSK
        day -> LightPhase.DAY
        else -> LightPhase.NIGHT
    }

    /** 采样示意曲线，交点为零，白天为正、夜晚为负。不作为天文高度角。 */
    fun altitude(at: Int): Float {
        if (!valid) return 0f
        val elapsed = (at - rise!! + 1440) % 1440
        return if (elapsed < length) sin(PI * elapsed / length).toFloat()
        else -sin(PI * (elapsed - length) / (1440 - length)).toFloat()
    }
}

/** 校验城市时分；极昼、极夜和不完整的缓存允许缺失。 */
internal fun localMinutes(value: String?): Int? {
    val clock = value?.substringAfter('T') ?: return null
    val hour = clock.take(2).toIntOrNull()?.takeIf { it in 0..23 } ?: return null
    val minute = clock.drop(3).take(2).toIntOrNull()?.takeIf { it in 0..59 } ?: return null
    return if (clock.getOrNull(2) == ':') hour * 60 + minute else null
}

/** 使用 IANA 规则跨夏令时和午夜，旧缓存或超出预报范围的日期回退到最后一次观测。 */
internal fun Forecast.solarTime(now: Long): SolarTime {
    val zone = timezone?.let { TimeZone.getTimeZone(it) }?.takeIf { it.id != "GMT" || timezone == "GMT" }
    val local = if (zone == null) asOf else SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US)
        .apply { timeZone = zone }.format(Date(now))
    val index = days.indexOfFirst { it.date == local.take(10) }
    val i = index.coerceAtLeast(0)
    val minutes = localMinutes(if (index < 0) asOf else local) ?: 0
    return SolarTime(days[i], days.getOrNull(i + 1), minutes, daylight)
}

/** 页面在前台时才按分钟更新，切换城市或回到前台立即校正，计时不触发网络请求。 */
@Composable
internal fun rememberSolarTime(data: Forecast?, active: Boolean): SolarTime? {
    val owner = LocalLifecycleOwner.current
    val clock by produceState(data?.solarTime(System.currentTimeMillis()), data, active, owner) {
        if (data == null || !active) return@produceState
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val now = System.currentTimeMillis()
                value = data.solarTime(now)
                delay(60_000L - now % 60_000L)
            }
        }
    }
    return clock
}
