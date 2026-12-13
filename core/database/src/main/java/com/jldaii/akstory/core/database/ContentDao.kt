package com.jldaii.akstory.core.database

import androidx.room3.*
import kotlinx.coroutines.flow.Flow

/**
 * 每个城市保存一份独立快照，选择和排序不修改天气时间。
 * @property nameEn 英文城市名。
 * @property nameZh 中文城市名。
 * @property latitude 请求纬度。
 * @property longitude 请求经度。
 * @property payload 校验后的预报 JSON。
 * @property fetchedAt 成功获取的本地时间戳。
 * @property id 自增主键，删除城市后旧请求不会覆盖新城市。
 * @property region 城市所在行政区与国家，辅助区分同名城市。
 * @property position 在城市管理和横向翻页时的顺序。
 * @property selected 是否为上次停留的城市。
 */
@Entity(tableName = "weather")
data class WeatherRow(
    val nameEn: String,
    val nameZh: String,
    val latitude: Double,
    val longitude: Double,
    val payload: String,
    val fetchedAt: Long,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val region: String = "",
    val position: Int = 0,
    val selected: Boolean = false,
)

/**
 * 将内容字段和本地收藏标志一起持久化。
 * @property id 服务端文章编号。
 * @property title 清理后的文章标题。
 * @property author 作者或分享者。
 * @property section 来源栏目。
 * @property url 原文地址。
 * @property publishedAt 文章发布的毫秒时间。
 * @property position 在当前列表中的位置，历史收藏为 null。
 * @property saved 用户在设备上设置的收藏标记。
 */
@Entity(tableName = "articles")
data class ArticleRow(
    @PrimaryKey val id: Long,
    val title: String,
    val author: String,
    val section: String,
    val url: String,
    val publishedAt: Long,
    val position: Int?,
    val saved: Boolean = false,
)

/** 天气快照与阅读列表使用独立表，互不触发对方的查询。 */
@Dao
interface ContentDao {
    /** 按用户设定顺序监听城市列表及每个城市的最后快照。 */
    @Query("SELECT * FROM weather ORDER BY position, id")
    fun observeCities(): Flow<List<WeatherRow>>

    /** 在切换、移除和排序事务中获取同一版本的列表。 */
    @Query("SELECT * FROM weather ORDER BY position, id")
    suspend fun cities(): List<WeatherRow>

    /** 插入新地点并返回稳定编号，天气数据稍后按编号更新。 */
    @Insert
    suspend fun insertCity(row: WeatherRow): Long

    /** 仅更新目标城市的预报字段，已被删除的城市不会重新出现。 */
    @Query("UPDATE weather SET payload = :payload, fetchedAt = :time WHERE id = :id")
    suspend fun updateWeather(id: Long, payload: String, time: Long)

    /** 切换选中项时先确认目标仍存在，避免并发删除导致丢失当前城市。 */
    @Query("UPDATE weather SET selected = (id = :id) WHERE EXISTS (SELECT 1 FROM weather WHERE id = :id)")
    suspend fun selectCity(id: Long)

    /** 删除单条城市记录及其缓存，仅在保留至少一个城市的事务中调用。 */
    @Query("DELETE FROM weather WHERE id = :id")
    suspend fun removeRow(id: Long)

    /** 设置列表中的排序位置，不影响选中状态和天气内容。 */
    @Query("UPDATE weather SET position = :position WHERE id = :id")
    suspend fun place(id: Long, position: Int)

    /** 首次启动才创建默认城市，已有列表不会被覆盖。 */
    @Transaction
    suspend fun seedCity(row: WeatherRow) {
        if (cities().isEmpty()) insertCity(row.copy(selected = true))
    }

    /** 重复添加坐标时切回已有城市，新增时追加到末尾并选中。 */
    @Transaction
    suspend fun addCity(row: WeatherRow) {
        val current = cities()
        val existing = current.firstOrNull {
            kotlin.math.abs(it.latitude - row.latitude) < .0001 &&
                kotlin.math.abs(it.longitude - row.longitude) < .0001
        }
        val id = existing?.id ?: insertCity(row.copy(position = (current.lastOrNull()?.position ?: -1) + 1))
        selectCity(id)
    }

    /** 删除当前城市后选中邻近城市，拒绝删除最后一项。 */
    @Transaction
    suspend fun removeCity(id: Long) {
        val current = cities()
        val index = current.indexOfFirst { it.id == id }
        if (current.size <= 1 || index < 0) return
        removeRow(id)
        if (current[index].selected) selectCity((current.getOrNull(index + 1) ?: current[index - 1]).id)
    }

    /** 在一次事务中交换相邻城市的排序位置，越界时保留原顺序。 */
    @Transaction
    suspend fun moveCity(id: Long, delta: Int) {
        val current = cities()
        val row = current.firstOrNull { it.id == id } ?: return
        val other = current.getOrNull(current.indexOf(row) + delta) ?: return
        place(row.id, other.position)
        place(other.id, row.position)
    }

    /** 按原始顺序观察最新文章，收藏列表按发布时间倒序。 */
    @Query("""
        SELECT * FROM articles
        WHERE (:savedOnly AND saved) OR (NOT :savedOnly AND position IS NOT NULL)
        ORDER BY CASE WHEN :savedOnly THEN NULL ELSE position END, publishedAt DESC
    """)
    fun articles(savedOnly: Boolean): Flow<List<ArticleRow>>

    /** 单语句反转标记，避免快速点按导致更新丢失。 */
    @Query("UPDATE articles SET saved = NOT saved WHERE id = :id")
    suspend fun toggleArticle(id: Long)

    /** 获取当前收藏编号，合并网络数据时使用。 */
    @Query("SELECT id FROM articles WHERE saved")
    suspend fun savedArticles(): List<Long>

    /** 首页刷新时移除已过期的非收藏内容。 */
    @Query("DELETE FROM articles WHERE NOT saved")
    suspend fun clearFeed()

    /** 保留历史收藏，但不混入新的首页。 */
    @Query("UPDATE articles SET position = NULL WHERE saved")
    suspend fun detachSaved()

    /** 同一篇文章跨页出现时按编号覆盖。 */
    @Upsert
    suspend fun putArticles(rows: List<ArticleRow>)

    /** 刷新和追加都在数据库事务中保留最新收藏，旧内容只在新首页有效时清理。 */
    @Transaction
    suspend fun merge(rows: List<ArticleRow>, firstPage: Boolean) {
        require(rows.isNotEmpty())
        if (firstPage) {
            clearFeed()
            detachSaved()
        }
        val saved = savedArticles().toSet()
        putArticles(rows.map { it.copy(saved = it.id in saved) })
    }
}
