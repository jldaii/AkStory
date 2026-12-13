package com.jldaii.akstory.feature.weather

import com.jldaii.akstory.core.model.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

/** 使用固定城市时区和采样时间验证昼夜、降水和详情图。 */
class WeatherMotionTest {
    /** 日落后需要保留次日不同的日出时刻。 */
    private val today = Day("2026-12-13", 51, 3.0, 5.0, sunrise = "07:10", sunset = "17:22")

    /** 同一份十日预报中相邻日的时刻不能互相覆盖。 */
    private val tomorrow = today.copy(date = "2026-12-14", sunrise = "07:11")

    /** 城市设置为武汉，模拟固定时区和小雨，设备时区不参与。 */
    private val forecast = Forecast(featuredCities[2], "2026-12-13T12:00", 0, 4.0, -.4, 51, true,
        92, 17.4, 1021.8, .3, emptyList(), listOf(today, tomorrow), timezone = "Asia/Shanghai")

    /** 日出瞬间进入白昼，日落瞬间切入夜间，处于夜间时显示正确的下次日出。 */
    @Test
    fun crossesHorizonAndMidnight() {
        val rise = SolarTime(today, tomorrow, 430, false)
        val set = SolarTime(today, tomorrow, 1042, true)
        assertTrue(rise.day)
        assertFalse(set.day)
        assertEquals(LightPhase.DAWN, rise.phase)
        assertEquals(LightPhase.DUSK, set.phase)
        assertEquals("17:22", rise.next)
        assertEquals("07:11", set.next)
        assertEquals(612, rise.length)
        assertEquals(0f, rise.altitude(430), .001f)
        assertEquals(0f, rise.altitude(1042), .001f)
        assertEquals(1f, rise.altitude(736), .001f)
        assertEquals(tomorrow, forecast.solarTime(Instant.parse("2026-12-13T16:01:00Z").toEpochMilli()).today)
    }

    /** 夏令时和普通时区的当地时差各自独立，极夜缺少交点时退回实况标志。 */
    @Test
    fun respectsCityZoneAndMissingSunrise() {
        val now = Instant.parse("2026-12-13T04:00:00Z").toEpochMilli()
        assertEquals(LightPhase.DAY, forecast.solarTime(now).phase)
        assertEquals(LightPhase.NIGHT, forecast.copy(timezone = "Europe/London").solarTime(now).phase)
        assertEquals(15 * 60, forecast.copy(timezone = "Australia/Sydney").solarTime(now).minute)
        assertEquals(720, forecast.copy(timezone = null).solarTime(now).minute)
        val polar = SolarTime(today.copy(sunrise = null, sunset = null), null, 720, false)
        assertFalse(polar.day)
        assertFalse(polar.valid)
        assertNull(polar.next)
        assertEquals(0f, polar.twilight, 0f)
    }

    /** 同一场雨的预览可以走完四个光照阶段，不改变原始城市状态。 */
    @Test
    fun previewAndDropMotionAreDeterministic() {
        val rain = previewScene(Sky.RAIN, LightPhase.DAY)
        assertEquals(rain, rain.nextLight().nextLight().nextLight().nextLight())
        assertTrue(rain.nextLight().nextLight().wet)
        assertFalse(previewScene(Sky.SNOW, LightPhase.NIGHT).wet)
        assertEquals(Sky.NIGHT, previewScene(Sky.SUN, LightPhase.NIGHT).sky)
        assertTrue(forecast.weatherScene().density < forecast.copy(code = 65).weatherScene().density)
        assertEquals(0f, splashHeight(0f), 0f)
        assertEquals(1f, splashHeight(.5f), 0f)
        assertEquals(0f, splashHeight(1f), 0f)
        assertEquals(beadTravel(.54f), beadTravel(.6f), .0001f)
        assertEquals(1f, beadTravel(1f), .0001f)
    }

    /** 跨越缺测小时后仍按真实时间命中；AQI 六档边界使用美国标准。 */
    @Test
    fun hourlyCursorAndAirBands() {
        assertEquals(1, nearestHour(listOf(0f, 1f, 20f, 23f), 2f / 23))
        assertEquals(2, nearestHour(listOf(0f, 1f, 20f, 23f), 19f / 23))
        assertEquals(listOf(0, 1, 1, 2, 3, 4, 5), listOf(50, 51, 100, 101, 151, 201, 301).map(::airBand))
    }
}
