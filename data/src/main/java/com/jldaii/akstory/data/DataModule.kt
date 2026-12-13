package com.jldaii.akstory.data

import android.content.Context
import com.jldaii.akstory.core.database.CatalogDatabase
import com.jldaii.akstory.core.database.BookDatabase
import com.jldaii.akstory.core.datastore.ReaderPreferences
import com.jldaii.akstory.core.datastore.UserPreferences
import com.jldaii.akstory.core.model.ThemeMode
import com.jldaii.akstory.core.network.NetworkClient
import com.jldaii.akstory.domain.*
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import javax.inject.Singleton

/** 数据源装配集中在此模块，功能模块仅持有领域接口。 */
@Module
@InstallIn(SingletonComponent::class)
internal object DataModule {
    /** 全部仓库共用一个数据库实例。 */
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context) = CatalogDatabase.open(context)

    /** 本地书架不依赖网络，数据库与应用级文件目录共用同一生命周期。 */
    @Provides
    @Singleton
    fun books(@ApplicationContext context: Context): BookRepository =
        LocalBooks(context, BookDatabase.open(context).books(), ReaderPreferences(context))

    /** 各服务都允许服务端增加未知字段。 */
    @Provides
    @Singleton
    fun json() = Json { ignoreUnknownKeys = true }

    /** 应用级主题和温度单位偏好。 */
    @Provides
    @Singleton
    fun preferences(@ApplicationContext context: Context) = UserPreferences(context)

    /** 气象、地理编码和空气质量各自使用对应的 HTTPS 服务。 */
    @Provides
    @Singleton
    fun weather(database: CatalogDatabase, json: Json, prefs: UserPreferences): WeatherRepository =
        WeatherStore(
            database.content(), prefs, json,
            NetworkClient("https://api.open-meteo.com/", json).create(ForecastApi::class.java),
            NetworkClient("https://geocoding-api.open-meteo.com/", json).create(PlacesApi::class.java),
            NetworkClient("https://air-quality-api.open-meteo.com/", json).create(AirApi::class.java),
        )

    /** 文章接口不传递登录凭证，收藏由本地管理。 */
    @Provides
    @Singleton
    fun articles(database: CatalogDatabase, json: Json): ArticleRepository = ArticleStore(
        database.content(), NetworkClient("https://www.wanandroid.com/", json).create(ArticlesApi::class.java),
    )

    /** 每个进程只创建一个目录仓库，资源文件在工作线程内按需读取。 */
    @Provides
    @Singleton
    fun catalog(@ApplicationContext context: Context, database: CatalogDatabase, json: Json): OfflineCatalog {
        val endpoint = BuildConfig.CATALOG_BASE_URL
        val service = endpoint.takeIf { it.isNotBlank() }?.let {
            NetworkClient(it, json).create(CatalogApi::class.java)
        }
        return OfflineCatalog(
            dao = database.catalog(),
            bundled = {
                context.assets.open("catalog.json").bufferedReader().use {
                    json.decodeFromString<List<CatalogItem>>(it.readText())
                }
            },
            api = service,
        )
    }

    /** 界面与后台任务共用同一份目录和数据库连接。 */
    @Provides
    fun repository(catalog: OfflineCatalog): CatalogRepository = catalog

    /** 只向更新任务开放同步能力。 */
    @Provides
    fun sync(catalog: OfflineCatalog): CatalogSync = catalog

    /** 将任务状态与数据库历史交给领域用例组合。 */
    @Provides
    fun updates(sync: CatalogSync, scheduler: SyncScheduler) = ObserveUpdates(sync, scheduler)

    /** 用应用上下文提供偏好仓库，避免持有 Activity。 */
    @Provides
    @Singleton
    fun settings(preferences: UserPreferences): SettingsRepository {
        return object : SettingsRepository {
            /** 订阅主题偏好变化。 */
            override val theme = preferences.theme

            /** 将选中的主题写入 DataStore。 */
            override suspend fun setTheme(mode: ThemeMode) = preferences.setTheme(mode)
        }
    }
}
