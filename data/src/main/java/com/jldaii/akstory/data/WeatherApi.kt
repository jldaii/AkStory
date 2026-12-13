package com.jldaii.akstory.data

import com.jldaii.akstory.core.model.*
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Query

/** Open-Meteo 预报固定使用当地时区、摄氏度和千米每小时。 */
internal interface ForecastApi {
    /** 一次请求同时获取实时指标、逐小时数据和十日趋势。 */
    @GET("v1/forecast?current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,weather_code,wind_speed_10m,surface_pressure" +
        ",wind_direction_10m,wind_gusts_10m,visibility,precipitation,uv_index" +
        "&hourly=temperature_2m,weather_code,precipitation_probability,is_day,wind_speed_10m" +
        ",wind_gusts_10m,wind_direction_10m,apparent_temperature,relative_humidity_2m,surface_pressure,visibility,precipitation,uv_index" +
        "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_probability_max&timezone=auto&forecast_days=10")
    suspend fun forecast(@Query("latitude") latitude: Double, @Query("longitude") longitude: Double): WeatherResponse
}

/** Open-Meteo 地理编码接口。 */
internal interface PlacesApi {
    /** 返回最多八个候选地点，语言只影响显示名称。 */
    @GET("v1/search?count=8")
    suspend fun search(@Query("name") query: String, @Query("language") language: String): Places
}

/**
 * 搜索无结果时服务端省略数组。
 * @property results 服务按相关度排序的候选城市。
 */
@Serializable
internal data class Places(
    val results: List<Place> = emptyList(),
)

/**
 * 地理编码服务的单个匹配项。
 * @property name 请求语言下的地点名。
 * @property latitude 纬度。
 * @property longitude 经度。
 * @property country 国家或地区，海岛等地点可能缺失。
 * @property admin1 一级行政区，用于重名消歧。
 */
@Serializable
internal data class Place(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val country: String? = null,
    val admin1: String? = null,
)

/**
 * 当前天气观测值。
 * @property time 城市当地时间，ISO 8601 格式。
 * @property temperature_2m 距地两米气温，摄氏度。
 * @property relative_humidity_2m 相对湿度百分数。
 * @property apparent_temperature 体感温度，摄氏度。
 * @property is_day 白天为 1，夜间为 0。
 * @property weather_code WMO 天气编码。
 * @property wind_speed_10m 十米风速，千米每小时。
 * @property surface_pressure 地面气压，百帕。
 * @property wind_direction_10m 十米高度的来风角度。
 * @property wind_gusts_10m 阵风风速，千米每小时。
 * @property visibility 水平能见度，米。
 * @property precipitation 观测时段累计降水量，毫米。
 * @property interval 实况覆盖的秒数。
 * @property uv_index 当前紫外线指数。
 */
@Serializable
internal data class CurrentWeather(
    val time: String,
    val temperature_2m: Double,
    val relative_humidity_2m: Int,
    val apparent_temperature: Double,
    val is_day: Int,
    val weather_code: Int,
    val wind_speed_10m: Double,
    val surface_pressure: Double,
    val wind_direction_10m: Double? = null,
    val wind_gusts_10m: Double? = null,
    val visibility: Double? = null,
    val precipitation: Double? = null,
    val interval: Int? = null,
    val uv_index: Double? = null,
)

/**
 * 逐小时预报的数组共享时间索引。
 * @property time 当地逐小时时间戳。
 * @property temperature_2m 逐小时摄氏温度。
 * @property weather_code 逐小时 WMO 天气编码。
 * @property precipitation_probability 逐小时降水概率百分数。
 * @property is_day 各时刻是否为白昼。
 * @property wind_speed_10m 逐小时风速，旧缓存缺少该字段。
 * @property wind_gusts_10m 各小时的阵风速度。
 * @property wind_direction_10m 各小时的来风方向。
 * @property apparent_temperature 各小时体感温度，摄氏度。
 * @property relative_humidity_2m 各小时相对湿度百分数。
 * @property surface_pressure 各小时地面气压，百帕。
 * @property visibility 各小时能见度，米。
 * @property precipitation 各小时降水量，毫米。
 * @property uv_index 各小时紫外线指数。
 */
@Serializable
internal data class HourlyWeather(
    val time: List<String>,
    val temperature_2m: List<Double?>,
    val weather_code: List<Int?>,
    val precipitation_probability: List<Int?>,
    val is_day: List<Int?>,
    val wind_speed_10m: List<Double?> = emptyList(),
    val wind_gusts_10m: List<Double?> = emptyList(),
    val wind_direction_10m: List<Double?> = emptyList(),
    val apparent_temperature: List<Double?> = emptyList(),
    val relative_humidity_2m: List<Int?> = emptyList(),
    val surface_pressure: List<Double?> = emptyList(),
    val visibility: List<Double?> = emptyList(),
    val precipitation: List<Double?> = emptyList(),
    val uv_index: List<Double?> = emptyList(),
)

/**
 * 逐日预报的数组共享日期索引。
 * @property time 城市本地日历日期。
 * @property weather_code 每日主要天气现象。
 * @property temperature_2m_max 每日最高温度，摄氏度。
 * @property temperature_2m_min 每日最低温度，摄氏度。
 * @property sunrise 各日当地日出时间。
 * @property sunset 各日当地日落时间。
 * @property uv_index_max 各日最大 UV 指数。
 * @property precipitation_probability_max 各日最大降水概率，旧缓存没有时留空。
 */
@Serializable
internal data class DailyWeather(
    val time: List<String>,
    val weather_code: List<Int>,
    val temperature_2m_max: List<Double>,
    val temperature_2m_min: List<Double>,
    val sunrise: List<String?>,
    val sunset: List<String?>,
    val uv_index_max: List<Double?>,
    val precipitation_probability_max: List<Int?> = emptyList(),
)

/**
 * 同一次天气查询的三组数据。
 * @property current 最新实况。
 * @property hourly 覆盖未来十天的小时数组。
 * @property daily 十天统计数组。
 * @property timezone 城市的 IANA 时区名，旧版离线快照没有该字段。
 * @property air 可选的空气质量响应，与本次预报一起缓存。
 */
@Serializable
internal data class WeatherResponse(
    val current: CurrentWeather,
    val hourly: HourlyWeather,
    val daily: DailyWeather,
    val timezone: String? = null,
    val air: AirResponse? = null,
)

/** 校验日期与数组边界，截取当地当前小时开始的 24 项，跳过缺测的小时。 */
internal fun WeatherResponse.toForecast(city: City, fetchedAt: Long): Forecast {
    require(current.time.length >= 16 && daily.time.size in setOf(7, 10))
    require(daily.time.first() == current.time.take(10))
    val start = hourly.time.indexOfFirst { it.take(13) == current.time.take(13) }
    require(start >= 0)
    val airHours = air?.hourly?.let { it.time.zip(it.us_aqi).toMap() }.orEmpty()
    val allHours = hourly.time.indices.map { i ->
        val temperature = hourly.temperature_2m[i] ?: return@map null
        val code = hourly.weather_code[i] ?: return@map null
        Hour(hourly.time[i].takeLast(5), temperature, code, hourly.is_day[i] == 1,
            hourly.precipitation_probability[i], hourly.wind_speed_10m.getOrNull(i),
            hourly.wind_gusts_10m.getOrNull(i), hourly.wind_direction_10m.getOrNull(i),
            hourly.apparent_temperature.getOrNull(i), hourly.relative_humidity_2m.getOrNull(i),
            hourly.surface_pressure.getOrNull(i), hourly.visibility.getOrNull(i),
            hourly.precipitation.getOrNull(i), hourly.uv_index.getOrNull(i), airHours[hourly.time[i]])
    }
    val hours = allHours.drop(start).take(24).filterNotNull()
    require(hours.isNotEmpty())
    val byDate = hourly.time.indices.groupBy { hourly.time[it].take(10) }
    val days = daily.time.mapIndexed { i, date ->
        val low = daily.temperature_2m_min[i]
        val high = daily.temperature_2m_max[i]
        require(low <= high)
        Day(date, daily.weather_code[i], low, high, daily.precipitation_probability_max.getOrNull(i),
            byDate[date].orEmpty().mapNotNull { index -> allHours[index] },
            daily.sunrise.getOrNull(i)?.takeLast(5), daily.sunset.getOrNull(i)?.takeLast(5))
    }
    return Forecast(
        city, current.time, fetchedAt, current.temperature_2m, current.apparent_temperature,
        current.weather_code, current.is_day == 1, current.relative_humidity_2m, current.wind_speed_10m,
        current.surface_pressure, daily.uv_index_max.first(), hours, days, timezone,
        current.wind_direction_10m, current.wind_gusts_10m, current.visibility, current.precipitation,
        current.interval, current.uv_index,
        air?.current?.snapshot(),
    )
}
