package com.jldaii.akstory.domain

import com.jldaii.akstory.core.model.City
import org.shredzone.commons.suncalc.MoonIllumination
import org.shredzone.commons.suncalc.MoonPhase
import org.shredzone.commons.suncalc.MoonTimes
import org.shredzone.commons.suncalc.SunTimes
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * 各时刻均为城市当地时间，来自给定坐标的本地天文计算。
 * @property phase 月相在朔、眉月、上弦等八个阶段中的序号，从新月起算。
 * @property light 月面被照亮的面积比例。
 * @property waxing 右侧为亮面的盈月符号，左侧为亏月。
 * @property moonrise 本地日历日内的月出时分。
 * @property moonset 本地日历日内的月落时分。
 * @property fullMoon 下一次满月的城市当地日期。
 * @property remaining 到满月的日历天数。
 * @property dawn 民用曙光开始时分。
 * @property dusk 民用暮光结束时分。
 */
data class Astronomy(
    val phase: Int, val light: Double, val waxing: Boolean,
    val moonrise: String?, val moonset: String?, val fullMoon: String, val remaining: Long,
    val dawn: String?, val dusk: String?,
)

/** 天象按本地午夜到下一次午夜计算，覆盖夏令时切换日。旧缓存没有合法时区时不推测。 */
fun calculateAstronomy(city: City, zone: String?, date: String, minute: Int): Astronomy? {
    if (zone == null) return null
    return try {
        val tz = ZoneId.of(zone)
        val local = LocalDate.parse(date)
        val start = local.atStartOfDay(tz)
        val span = Duration.between(start, local.plusDays(1).atStartOfDay(tz))
        val at = local.atTime(minute / 60, minute % 60).atZone(tz)
        val position = MoonIllumination.compute().on(at).at(city.latitude, city.longitude).execute()
        val times = MoonTimes.compute().on(start).at(city.latitude, city.longitude).limit(span).execute()
        val twilight = SunTimes.compute().on(start).at(city.latitude, city.longitude)
            .twilight(SunTimes.Twilight.CIVIL).limit(span).execute()
        val full = MoonPhase.compute().on(at).phase(MoonPhase.Phase.FULL_MOON).execute().time.toLocalDate()
        Astronomy(position.closestPhase.ordinal, position.fraction.coerceIn(0.0, 1.0), position.phase <= 0,
            times.rise.clock(), times.set.clock(), full.toString(), ChronoUnit.DAYS.between(local, full),
            twilight.rise.clock(), twilight.set.clock())
    } catch (_: RuntimeException) {
        // 未知时区、超出支持范围的日期等情况只会影响天文卡，天气快照仍可阅读。
        null
    }
}

/** 统一将本地天文时刻展示为 24 小时制，极地无交点时返回空。 */
private fun ZonedDateTime?.clock() = this?.format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT))
