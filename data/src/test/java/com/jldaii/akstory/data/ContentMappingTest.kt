package com.jldaii.akstory.data

import com.jldaii.akstory.core.model.DemoId
import com.jldaii.akstory.core.model.featuredCities
import org.junit.Assert.*
import org.junit.Test

class ContentMappingTest {
    /** 与发布目录编号一致的测试条目，不读取真实网络。 */
    private val bundled = DemoId.entries.map { CatalogItem(it.name, "Demo", "演示", "Text", "说明") }

    /** 单个服务器覆盖项只修改匹配编号，不丢弃其余本地演示。 */
    @Test
    fun overlaysOneItemWithoutChangingOrder() {
        val rows = bundled.withOverrides(listOf(bundled.last().copy(titleZh = "新标题")))
        assertEquals(bundled.map { it.id }, rows.map { it.id })
        assertEquals("新标题", rows.last().titleZh)
        assertEquals("演示", rows.first().titleZh)
    }

    /** 未知编号、重复编号、空标题与不安全链接均不能覆盖现有目录。 */
    @Test
    fun rejectsInvalidBatchBeforeWriting() {
        val item = bundled.first()
        listOf(emptyList(), listOf(item, item), listOf(item.copy(id = "UNKNOWN")),
            listOf(item.copy(titleEn = " ")), listOf(item.copy(coverUrl = "http://example.org"))).forEach { batch ->
            assertThrows(IllegalArgumentException::class.java) { bundled.withOverrides(batch) }
        }
    }

    /** 构造当地时间接近午夜的十天预报，用于验证跨天截取。 */
    private fun response(): WeatherResponse {
        val dates = (1..10).map { "2026-10-${it.toString().padStart(2, '0')}" }
        val times = dates.flatMap { date -> (0..23).map { "${date}T${it.toString().padStart(2, '0')}:00" } }
        return WeatherResponse(
            CurrentWeather("2026-10-01T23:45", 22.0, 70, 23.0, 0, 1, 3.0, 1010.0),
            HourlyWeather(times, List(240) { 22.0 }, List(240) { 1 }, List(240) { null }, List(240) { 0 }),
            DailyWeather(dates, List(10) { 1 }, List(10) { 30.0 }, List(10) { 17.0 },
                List(10) { null }, List(10) { null }, List(10) { null }),
        )
    }

    /** 以目标城市的当前小时作为起点，即使设备处于另一个时区。 */
    @Test
    fun slicesNextDayAndKeepsMissingMeasurements() {
        val forecast = response().toForecast(featuredCities.first(), 123)
        assertEquals(24, forecast.hours.size)
        assertEquals("23:00", forecast.hours.first().time)
        assertEquals("00:00", forecast.hours[1].time)
        assertNull(forecast.hours.first().rainChance)
        assertNull(forecast.sunrise)
        assertEquals(10, forecast.days.size)
        assertEquals("00:00", forecast.days.last().hours.first().time)
        assertEquals("23:00", forecast.days.last().hours.last().time)
        assertEquals(24, forecast.days.last().hours.size)
    }

    /** 不完整周预报或时刻不一致的数据不能替换已缓存的快照。 */
    @Test
    fun rejectsMismatchedDates() {
        val response = response()
        val invalid = response.copy(daily = response.daily.copy(time = response.daily.time.drop(1)))
        assertThrows(IllegalArgumentException::class.java) { invalid.toForecast(featuredCities.first(), 1) }
    }

    /** 空气预报与天气时段数量不同，按日期和小时关联，不让缺测值串到其他时段。 */
    @Test
    fun matchesAirAndForecastByLocalTimestamp() {
        val payload = response()
        val air = AirResponse(AirObservation("2026-10-01T23:00", 71.0),
            AirHours(listOf("2026-10-02T01:00", "2026-10-01T23:00"), listOf(66.0, 71.0)))
        val data = payload.copy(air = air,
            hourly = payload.hourly.copy(visibility = List(24) { 1600.0 }, uv_index = List(24) { .5 }),
            timezone = "Asia/Shanghai").toForecast(featuredCities.first(), 123)
        assertEquals(71, data.air?.index)
        assertEquals(71.0, data.hours.first().airIndex)
        assertEquals(1600.0, data.hours.first().visibility)
        assertNull(data.hours[1].airIndex)
        assertNull(data.hours[1].uv)
        assertEquals(66.0, data.hours[2].airIndex)
        assertNull(payload.toForecast(featuredCities.first(), 123).air)
    }
}
