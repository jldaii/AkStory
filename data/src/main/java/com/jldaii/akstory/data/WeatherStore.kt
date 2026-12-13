package com.jldaii.akstory.data

import com.jldaii.akstory.core.common.attempt
import com.jldaii.akstory.core.database.ContentDao
import com.jldaii.akstory.core.database.WeatherRow
import com.jldaii.akstory.core.datastore.UserPreferences
import com.jldaii.akstory.core.model.*
import com.jldaii.akstory.domain.WeatherRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.Json

/**
 * 城市独立存储，刷新任务只写回发起请求的城市编号。
 * @property dao 天气缓存读写入口。
 * @property preferences 温度单位存储。
 * @property json 缓存使用与接口一致的序列化配置。
 * @property api 天气服务。
 * @property places 全球城市检索服务。
 * @property air 空气质量模型服务，失败时仍可使用天气预报。
 */
internal class WeatherStore(
    private val dao: ContentDao,
    private val preferences: UserPreferences,
    private val json: Json,
    private val api: ForecastApi,
    private val places: PlacesApi,
    private val air: AirApi,
) : WeatherRepository {
    /** 构造未获取预报的新地点，首次加载失败时仍可以在列表里重试。 */
    private fun City.toRow() = WeatherRow(name.en, name.zh, latitude, longitude, "", 0, region = region)

    /** 解析已保存地点，单个城市旧缓存损坏不妨碍其余城市展示。 */
    override val locations = dao.observeCities()
        .onStart { dao.seedCity(featuredCities.first().toRow()) }
        .map { rows ->
            rows.map { row ->
                val city = City(LocalizedText(row.nameEn, row.nameZh), row.latitude, row.longitude, row.region)
                val forecast = if (row.payload.isEmpty()) null else attempt {
                    json.decodeFromString<WeatherResponse>(row.payload).toForecast(city, row.fetchedAt)
                }.getOrNull()
                WeatherLocation(row.id, city, forecast, row.selected)
            }
        }.flowOn(Dispatchers.IO)

    /** 响应完整后只写入请求对应的城市，异步返回时不更改用户刚选中的位置。 */
    override suspend fun refresh(location: WeatherLocation) = withContext(Dispatchers.IO) {
        val city = location.city
        val airRequest = async {
            withTimeoutOrNull(3500) { attempt { air.forecast(city.latitude, city.longitude) }.getOrNull() }
        }
        val payload = api.forecast(city.latitude, city.longitude).copy(air = airRequest.await())
        val forecast = payload.toForecast(city, System.currentTimeMillis())
        dao.updateWeather(location.id, json.encodeToString(payload), forecast.fetchedAt)
    }

    /** 记录最后浏览的城市。 */
    override suspend fun select(id: Long) = dao.selectCity(id)

    /** 添加唯一地点并将其设为选中。 */
    override suspend fun add(city: City) = dao.addCity(city.toRow())

    /** 同时清理城市记录和预报缓存。 */
    override suspend fun remove(id: Long) = dao.removeCity(id)

    /** 将排序事务交给数据库完成。 */
    override suspend fun move(id: Long, delta: Int) = dao.moveCity(id, delta)

    /** 使用地名原文作为缺省翻译，预置城市可在切换语言后自动换名。 */
    override suspend fun search(query: String, language: String): List<City> =
        places.search(query.trim(), if (language == "zh") "zh" else "en").results.map { place ->
            val known = featuredCities.firstOrNull {
                (it.name.zh == place.name || it.name.en.equals(place.name, ignoreCase = true)) &&
                    kotlin.math.abs(it.latitude - place.latitude) < 0.1 &&
                    kotlin.math.abs(it.longitude - place.longitude) < 0.1
            }
            (known ?: City(LocalizedText(place.name, place.name), place.latitude, place.longitude)).copy(
                region = listOfNotNull(place.admin1, place.country).distinct().joinToString(" · "),
            )
        }

    /** 订阅独立于城市的显示单位。 */
    override val fahrenheit = preferences.fahrenheit

    /** 仅写入偏好，避免因换算产生精度累积损失。 */
    override suspend fun setFahrenheit(enabled: Boolean) = preferences.setFahrenheit(enabled)
}
