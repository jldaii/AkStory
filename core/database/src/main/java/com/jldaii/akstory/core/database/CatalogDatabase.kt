package com.jldaii.akstory.core.database

import android.content.Context
import androidx.paging.PagingSource
import androidx.room3.Dao
import androidx.room3.migration.Migration
import androidx.sqlite.execSQL
import androidx.room3.DaoReturnTypeConverters
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.Transaction
import androidx.room3.paging.PagingSourceDaoReturnTypeConverter
import kotlinx.coroutines.flow.Flow

/**
 * 一条可搜索、可收藏的演示。
 * @property id 稳定的演示编号，刷新后仍可匹配原收藏。
 * @property position 安装包定义的展示顺序。
 * @property titleEn 用于展示及搜索的英文标题。
 * @property titleZh 用于展示及搜索的中文标题。
 * @property descriptionEn 英文交互说明。
 * @property descriptionZh 中文交互说明。
 * @property coverUrl 可选的 HTTPS 封面地址。
 * @property saved 用户本地收藏标记，不接受远端覆盖。
 */
@Entity(tableName = "demos")
data class DemoRow(
    @PrimaryKey val id: String,
    val position: Int,
    val titleEn: String,
    val titleZh: String,
    val descriptionEn: String,
    val descriptionZh: String,
    val coverUrl: String?,
    val saved: Boolean = false,
)

/**
 * 目录更新事件，保存结果码便于语言切换后重新翻译。
 * @property timeMillis 更新完成的 Unix 毫秒时间。
 * @property outcome 同步结果枚举的稳定名称。
 * @property id 自增主键，用于按写入顺序查询历史。
 */
@Entity(tableName = "updates")
data class UpdateRow(
    val timeMillis: Long,
    val outcome: String,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
)

/**
 * 聚合统计投影。
 * @property total 全部演示数量。
 * @property saved 其中已收藏的数量，空表返回零。
 */
data class Counts(val total: Int, val saved: Int)

@Dao
@DaoReturnTypeConverters(PagingSourceDaoReturnTypeConverter::class)
interface CatalogDao {
    /** 在标题和说明中搜索并按目录顺序分页，英文忽略大小写，百分号等特殊字符按字面量匹配。 */
    @Query("""
        SELECT * FROM demos
        WHERE (:savedOnly = 0 OR saved = 1)
          AND (instr(lower(titleEn), lower(:term)) > 0 OR instr(titleZh, :term) > 0
            OR instr(lower(descriptionEn), lower(:term)) > 0 OR instr(descriptionZh, :term) > 0)
        ORDER BY position, id
    """)
    fun pages(term: String, savedOnly: Boolean): PagingSource<Int, DemoRow>

    /** 持续观察指定演示，记录不存在时返回空值。 */
    @Query("SELECT * FROM demos WHERE id = :id")
    fun observe(id: String): Flow<DemoRow?>

    /** 使用单次聚合查询保证总数与收藏数来自同一快照。 */
    @Query("SELECT COUNT(*) AS total, COALESCE(SUM(saved), 0) AS saved FROM demos")
    fun counts(): Flow<Counts>

    /** 在数据库内反转收藏，避免先读后写造成竞争。 */
    @Query("UPDATE demos SET saved = NOT saved WHERE id = :id")
    suspend fun toggleSaved(id: String)

    /** 刷新前读取本地收藏编号。 */
    @Query("SELECT id FROM demos WHERE saved = 1")
    suspend fun savedIds(): List<String>

    /** 获取目录规模，供启动任务判断是否需要初始化。 */
    @Query("SELECT COUNT(*) FROM demos")
    suspend fun size(): Int

    /** 按最新优先观察最近三十条更新。 */
    @Query("SELECT * FROM updates ORDER BY id DESC LIMIT 30")
    fun events(): Flow<List<UpdateRow>>

    /** 写入一次更新，主键由数据库分配。 */
    @Insert
    suspend fun insertEvent(event: UpdateRow)

    /** 清除三十条以外的旧记录，限制历史占用空间。 */
    @Query("DELETE FROM updates WHERE id NOT IN (SELECT id FROM updates ORDER BY id DESC LIMIT 30)")
    suspend fun trimHistory()

    /** 仅在替换事务中移除旧目录。 */
    @Query("DELETE FROM demos")
    suspend fun clearCatalog()

    /** 批量插入已校验并合并收藏的演示行。 */
    @Insert
    suspend fun insertCatalog(rows: List<DemoRow>)

    /** 将新增事件与历史裁剪放入同一事务。 */
    @Transaction
    suspend fun record(event: UpdateRow) {
        insertEvent(event)
        trimHistory()
    }

    /** 在网络请求结束后开启事务，读取最新收藏并与新目录一次性提交。 */
    @Transaction
    suspend fun replaceCatalog(rows: List<DemoRow>, event: UpdateRow) {
        require(rows.isNotEmpty())
        val saved = savedIds().toSet()
        clearCatalog()
        insertCatalog(rows.map { it.copy(saved = it.id in saved) })
        record(event)
    }
}

@Database(entities = [DemoRow::class, UpdateRow::class, WeatherRow::class, ArticleRow::class], version = 2, exportSchema = true)
abstract class CatalogDatabase : RoomDatabase() {
    /** 提供天气快照与文章读写入口。 */
    abstract fun content(): ContentDao

    /** 提供实验室目录与更新记录的访问入口。 */
    abstract fun catalog(): CatalogDao

    companion object {
        /** 将单城市快照迁入城市列表，保留上次地点、历史天气与其他表的全部数据。 */
        internal val singleCityToList = Migration(1, 2) { connection ->
            connection.execSQL("""
                CREATE TABLE weather_new (
                    nameEn TEXT NOT NULL, nameZh TEXT NOT NULL, latitude REAL NOT NULL,
                    longitude REAL NOT NULL, payload TEXT NOT NULL, fetchedAt INTEGER NOT NULL,
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, region TEXT NOT NULL,
                    position INTEGER NOT NULL, selected INTEGER NOT NULL
                )
            """.trimIndent())
            connection.execSQL("""
                INSERT INTO weather_new (nameEn, nameZh, latitude, longitude, payload, fetchedAt, id, region, position, selected)
                SELECT nameEn, nameZh, latitude, longitude, payload, fetchedAt, id, '', 0, 1 FROM weather
            """.trimIndent())
            connection.execSQL("DROP TABLE weather")
            connection.execSQL("ALTER TABLE weather_new RENAME TO weather")
        }


        /** 使用应用上下文打开持久化数据库，实例由依赖注入层复用。 */
        fun open(context: Context): CatalogDatabase =
            Room.databaseBuilder<CatalogDatabase>(context.applicationContext, "akstory.db")
                .addMigrations(singleCityToList).build()
    }
}
