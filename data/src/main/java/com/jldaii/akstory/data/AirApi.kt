package com.jldaii.akstory.data

import com.jldaii.akstory.core.model.AirQuality
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Query
import kotlin.math.roundToInt

/** Open-Meteo 托管的 CAMS 模型，明确选用美国 AQI 定义。 */
internal interface AirApi {
    /** 空气预报的可用天数与天气接口不同，依靠当地时间对齐，缺测不补零。 */
    @GET("v1/air-quality?current=us_aqi,pm2_5,pm10,ozone,nitrogen_dioxide,sulphur_dioxide,carbon_monoxide" +
        "&hourly=us_aqi&timezone=auto&forecast_days=5")
    suspend fun forecast(@Query("latitude") latitude: Double, @Query("longitude") longitude: Double): AirResponse
}

/**
 * @property current 最近时段的指数与分项浓度。
 * @property hourly 按城市当地时间排列的未来空气质量。
 */
@Serializable
internal data class AirResponse(val current: AirObservation, val hourly: AirHours)

/**
 * @property time 模型逐小时预报的当地时间。
 * @property us_aqi 与时间逐项对应的美国 AQI。
 */
@Serializable
internal data class AirHours(val time: List<String>, val us_aqi: List<Double?>)

/**
 * @property time 估算时间。
 * @property us_aqi 美国空气质量指数。
 * @property pm2_5 细颗粒物浓度。
 * @property pm10 可吸入颗粒物浓度。
 * @property ozone 臭氧浓度。
 * @property nitrogen_dioxide 二氧化氮浓度。
 * @property sulphur_dioxide 二氧化硫浓度。
 * @property carbon_monoxide 一氧化碳浓度。
 */
@Serializable
internal data class AirObservation(
    val time: String, val us_aqi: Double?, val pm2_5: Double? = null, val pm10: Double? = null,
    val ozone: Double? = null, val nitrogen_dioxide: Double? = null, val sulphur_dioxide: Double? = null,
    val carbon_monoxide: Double? = null,
) {
    /** 缺失总指数时隐藏卡片，分项缺测不影响其余污染物。 */
    fun snapshot(): AirQuality? = us_aqi?.takeIf { it >= 0 }?.let {
        AirQuality(time, it.roundToInt(), pm2_5, pm10, ozone, nitrogen_dioxide, sulphur_dioxide, carbon_monoxide)
    }
}
