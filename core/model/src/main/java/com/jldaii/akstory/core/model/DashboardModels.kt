package com.jldaii.akstory.core.model

/**
 * 城市名称在切换语言时重新解析，坐标用于请求当地天气。
 * @property name 双语城市名称，搜索结果缺少译名时保留原名。
 * @property latitude 纬度，南纬为负数。
 * @property longitude 经度，西经为负数。
 * @property region 用于区分重名地点的行政区与国家。
 */
data class City(
    val name: LocalizedText,
    val latitude: Double,
    val longitude: Double,
    val region: String = "",
)

/** 可直接选择的城市，不需要定位或地理编码请求。 */
val featuredCities = listOf(
    City(LocalizedText("Beijing", "北京"), 39.9042, 116.4074),
    City(LocalizedText("Shanghai", "上海"), 31.2304, 121.4737),
    City(LocalizedText("Wuhan", "武汉"), 30.58333, 114.26667),
    City(LocalizedText("Guangzhou", "广州"), 23.1291, 113.2644),
    City(LocalizedText("Shenzhen", "深圳"), 22.5431, 114.0579),
    City(LocalizedText("Chengdu", "成都"), 30.5728, 104.0668),
    City(LocalizedText("Singapore", "新加坡"), 1.3521, 103.8198),
    City(LocalizedText("Tokyo", "东京"), 35.6762, 139.6503),
    City(LocalizedText("London", "伦敦"), 51.5072, -0.1276),
)

/**
 * 按所选城市时区排列的逐小时预报。
 * @property time 城市当地时间，格式 HH:mm。
 * @property temperature 该时刻的摄氏温度。
 * @property code 世界气象组织天气现象编码。
 * @property daylight 该时刻是否位于白昼。
 * @property rainChance 降水概率百分数，空值表示数据缺失。
 * @property wind 逐小时风速，单位为千米每小时，旧缓存为空。
 * @property gust 该小时阵风风速，千米每小时。
 * @property direction 风的来向角度，正北为零度。
 * @property feelsLike 逐小时体感温度，摄氏度。
 * @property humidity 逐小时相对湿度百分数。
 * @property pressure 地面气压，百帕。
 * @property visibility 水平能见度，米。
 * @property precipitation 该小时累计降水量，毫米。
 * @property uv 逐小时紫外线指数。
 * @property airIndex 该小时按美国口径估算的空气质量指数。
 */
data class Hour(
    val time: String,
    val temperature: Double,
    val code: Int,
    val daylight: Boolean,
    val rainChance: Int?,
    val wind: Double? = null,
    val gust: Double? = null,
    val direction: Double? = null,
    val feelsLike: Double? = null,
    val humidity: Int? = null,
    val pressure: Double? = null,
    val visibility: Double? = null,
    val precipitation: Double? = null,
    val uv: Double? = null,
    val airIndex: Double? = null,
)

/**
 * CAMS 空气质量模型的时段快照，污染物浓度单位均为微克每立方米。
 * @property time 所选城市当地的模型时刻。
 * @property index 美国口径的空气质量指数。
 * @property pm25 细颗粒物浓度。
 * @property pm10 可吸入颗粒物浓度。
 * @property ozone 臭氧浓度。
 * @property dioxide 二氧化氮浓度。
 * @property sulphur 二氧化硫浓度。
 * @property monoxide 一氧化碳浓度。
 */
data class AirQuality(
    val time: String, val index: Int, val pm25: Double?, val pm10: Double?, val ozone: Double?,
    val dioxide: Double?, val sulphur: Double?, val monoxide: Double?,
)

/**
 * 按城市本地日历统计的天气范围。
 * @property date 当地日期，格式 yyyy-MM-dd。
 * @property code 当天主要天气现象编码。
 * @property low 最低气温，摄氏度。
 * @property high 最高气温，摄氏度。
 * @property chance 当日最大降水概率，旧缓存为空。
 * @property hours 当地日历日内有观测值的小时，按服务时间顺序排列。
 * @property sunrise 这一天当地日出时分，可能缺失。
 * @property sunset 这一天当地日落时分，可能缺失。
 */
data class Day(
    val date: String,
    val code: Int,
    val low: Double,
    val high: Double,
    val chance: Int? = null,
    val hours: List<Hour> = emptyList(),
    val sunrise: String? = null,
    val sunset: String? = null,
)

/**
 * 同一城市、同一次请求的天气快照，温度统一保存为摄氏度。
 * @property city 所选城市与地理坐标。
 * @property asOf 服务返回的当地观测时间，含日期。
 * @property fetchedAt 本地成功获取数据的毫秒时间戳，用于缓存过期判断。
 * @property temperature 当前气温。
 * @property feelsLike 体感温度。
 * @property code 当前 WMO 天气编码。
 * @property daylight 当前是否为白昼。
 * @property humidity 相对湿度百分数。
 * @property wind 十米高度风速，单位为千米每小时。
 * @property pressure 地面气压，单位为百帕。
 * @property uv 今日最大紫外线指数，缺测时为空。
 * @property hours 从当前小时起的连续预报。
 * @property days 从当天起的每日预报。
 * @property timezone 服务返回的城市时区标识，旧缓存可能缺失。
 * @property direction 来风方位，正北为零度，顺时针递增。
 * @property gust 十米高度的阵风速度，千米每小时。
 * @property visibility 当前能见距离，米。
 * @property precipitation 实况时段的降水量，毫米。
 * @property interval 实况时段的秒数，用于说明降水量覆盖多久。
 * @property currentUv 当前时刻的紫外线指数。
 * @property air 城市空气质量估算，服务不可用时为空。
 */
data class Forecast(
    val city: City,
    val asOf: String,
    val fetchedAt: Long,
    val temperature: Double,
    val feelsLike: Double,
    val code: Int,
    val daylight: Boolean,
    val humidity: Int,
    val wind: Double,
    val pressure: Double,
    val uv: Double?,
    val hours: List<Hour>,
    val days: List<Day>,
    val timezone: String? = null,
    val direction: Double? = null,
    val gust: Double? = null,
    val visibility: Double? = null,
    val precipitation: Double? = null,
    val interval: Int? = null,
    val currentUv: Double? = null,
    val air: AirQuality? = null,
) {
    /** 第一个预报日的日出时分，保持旧调用方的读取方式。 */
    val sunrise: String? get() = days.firstOrNull()?.sunrise

    /** 第一个预报日的日落时分，保持旧调用方的读取方式。 */
    val sunset: String? get() = days.firstOrNull()?.sunset
}

/**
 * 由玩 Android 提供的文章摘要，收藏状态仅由用户控制。
 * @property id 文章的服务端唯一编号。
 * @property title 去除 HTML 标记后的原文标题。
 * @property author 作者或分享者的显示名。
 * @property section 原文所属栏目。
 * @property url 已校验协议的原文地址。
 * @property publishedAt 发布时间，Unix 毫秒。
 * @property saved 是否已加入本地阅读收藏。
 */
data class Article(
    val id: Long,
    val title: String,
    val author: String,
    val section: String,
    val url: String,
    val publishedAt: Long,
    val saved: Boolean,
)

/**
 * 可翻页的城市及其专属缓存。
 * @property id 城市的本地稳定编号。
 * @property city 城市名称、行政区与坐标。
 * @property forecast 最近一次成功获取的预报，刚添加或缓存失效时为空。
 * @property selected 是否是下次打开时默认显示的城市。
 */
data class WeatherLocation(val id: Long, val city: City, val forecast: Forecast?, val selected: Boolean)
