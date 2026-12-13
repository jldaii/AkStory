package com.jldaii.akstory.domain

import com.jldaii.akstory.core.model.*
import kotlinx.coroutines.flow.Flow

/** 天气请求按用户主动选择的城市执行，无需设备位置。 */
interface WeatherRepository {
    /** 按自定义顺序观察全部城市，首次打开时创建默认城市。 */
    val locations: Flow<List<WeatherLocation>>

    /** 只刷新指定城市，其他城市的缓存和选择不受影响。 */
    suspend fun refresh(location: WeatherLocation)

    /** 切换当前城市，持久化最后停留页。 */
    suspend fun select(id: Long)

    /** 添加地点，重复坐标直接切换到已有记录。 */
    suspend fun add(city: City)

    /** 删除指定城市及其缓存，至少保留一项。 */
    suspend fun remove(id: Long)

    /** 交换当前城市和相邻城市的位置。 */
    suspend fun move(id: Long, delta: Int)

    /** 按用户的查询文本和语言代码查找地点。 */
    suspend fun search(query: String, language: String): List<City>

    /** 温度单位偏好，为真时界面使用华氏度。 */
    val fahrenheit: Flow<Boolean>

    /** 保存显示单位，不触发天气重新请求。 */
    suspend fun setFahrenheit(enabled: Boolean)
}

/**
 * 下一页请求凭据，以刚落库的最后一篇文章区分真实触底和旧列表重组。
 * @property page 下一次请求的页码，从 1 开始追加。
 * @property lastId 本次请求写入的末篇文章编号。
 */
data class ArticleCursor(val page: Int, val lastId: Long)

/** 文章刷新和用户收藏在同一个本地数据源中合并。 */
interface ArticleRepository {
    /** 订阅最新列表或所有已收藏的文章。 */
    fun observe(savedOnly: Boolean): Flow<List<Article>>

    /** 页号从零开始，返回下一次触底对应的游标，到末页时返回空。 */
    suspend fun fetch(page: Int): ArticleCursor?

    /** 原子切换本地收藏，不要求玩 Android 登录。 */
    suspend fun toggleSaved(id: Long)
}
