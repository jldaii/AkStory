package com.jldaii.akstory.domain

import androidx.paging.PagingData
import com.jldaii.akstory.core.model.*
import kotlinx.coroutines.flow.Flow

/** 图鉴与演示详情共用的读取和收藏能力。 */
interface CatalogRepository {
    /** 同时匹配中英文标题和说明，可限定为本地收藏。 */
    fun pages(query: String, savedOnly: Boolean): Flow<PagingData<Demo>>

    /** 观察指定编号，尚未入库时发出空值。 */
    fun observe(id: DemoId): Flow<Demo?>

    /** 目录总数与收藏数的实时快照。 */
    val stats: Flow<LibraryStats>

    /** 原子反转指定演示的收藏状态。 */
    suspend fun toggleSaved(id: DemoId)
}

/** 与 Android 资源和持久化实现无关的外观偏好。 */
interface SettingsRepository {
    /** 当前主题及后续变化，未设置时跟随系统。 */
    val theme: Flow<ThemeMode>

    /** 保存选中的主题，写入完成后通过主题流通知全部页面。 */
    suspend fun setTheme(mode: ThemeMode)
}

/** 后台工作使用的同步能力。 */
interface CatalogSync {
    /** 按最新优先排列的更新历史。 */
    val events: Flow<List<SyncEvent>>

    /** 是否配置了实验室的可选远端内容服务。 */
    val hasServer: Boolean

    /** 参数为真时只初始化缺失内容，否则执行完整刷新并返回结果。 */
    suspend fun update(onlyIfEmpty: Boolean): SyncOutcome
}

/** 隔离具体任务调度库，功能层只关心提交和状态。 */
interface SyncScheduler {
    /** 是否存在未完成的目录任务。 */
    val running: Flow<Boolean>

    /** 请求一次用户主动触发的后台刷新。 */
    fun refresh()
}
