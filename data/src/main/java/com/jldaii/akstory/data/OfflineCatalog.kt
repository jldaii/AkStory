package com.jldaii.akstory.data

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.map
import com.jldaii.akstory.core.common.attempt
import com.jldaii.akstory.core.database.CatalogDao
import com.jldaii.akstory.core.database.DemoRow
import com.jldaii.akstory.core.database.UpdateRow
import com.jldaii.akstory.core.model.*
import com.jldaii.akstory.domain.CatalogRepository
import com.jldaii.akstory.domain.CatalogSync
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException

/** 从持久化行构造领域对象，语言由显示层随配置选择。 */
private fun DemoRow.asDemo() = Demo(
    DemoId.valueOf(id), LocalizedText(titleEn, titleZh),
    LocalizedText(descriptionEn, descriptionZh), coverUrl, saved,
)

/**
 * 界面始终观察 Room，远程响应校验成功后才会进入数据库。
 * @property dao 目录、收藏和更新历史的事务入口。
 * @property bundled 按需解码随包目录，避免阻塞主线程。
 * @property api 配置服务地址后才创建的远端接口。
 */
internal class OfflineCatalog(
    private val dao: CatalogDao,
    private val bundled: () -> List<CatalogItem>,
    private val api: CatalogApi?,
) : CatalogRepository, CatalogSync {
    /** 查询条件改变时创建新分页器，数据表失效由 Room 自动刷新。 */
    override fun pages(query: String, savedOnly: Boolean) =
        Pager(PagingConfig(pageSize = 4, initialLoadSize = 6, enablePlaceholders = false)) {
            dao.pages(query.trim(), savedOnly)
        }.flow.map { page -> page.map { it.asDemo() } }

    /** 观察指定演示及其收藏状态，未初始化时发出空值。 */
    override fun observe(id: DemoId) = dao.observe(id.name).map { it?.asDemo() }

    /** 供个人页展示的目录总数与收藏数。 */
    override val stats = dao.counts().map { LibraryStats(it.total, it.saved) }

    /** 用一条更新语句原子切换收藏。 */
    override suspend fun toggleSaved(id: DemoId) = dao.toggleSaved(id.name)

    /** 按写入倒序返回最近的更新记录。 */
    override val events = dao.events().map { rows ->
        rows.map { SyncEvent(it.id, it.timeMillis, SyncOutcome.valueOf(it.outcome)) }
    }

    /** 未指定服务地址时完全离线工作。 */
    override val hasServer = api != null

    /** 启动任务只补齐本地数据，手动刷新才请求服务器。失败时保留上一次有效目录。 */
    override suspend fun update(onlyIfEmpty: Boolean): SyncOutcome = withContext(Dispatchers.IO) {
        val needsSeed = dao.size() != DemoId.entries.size
        if (onlyIfEmpty && !needsSeed) return@withContext SyncOutcome.LOCAL
        val local = bundled()
        if (needsSeed || api == null) {
            dao.replaceCatalog(local.withOverrides(null), SyncOutcome.LOCAL.event())
            if (onlyIfEmpty || api == null) return@withContext SyncOutcome.LOCAL
        }
        val rows = attempt { local.withOverrides(requireNotNull(api).load()) }.getOrElse { error ->
            val outcome = when (error) {
                is IOException, is HttpException -> SyncOutcome.OFFLINE
                else -> SyncOutcome.INVALID
            }
            dao.record(outcome.event())
            return@withContext outcome
        }
        dao.replaceCatalog(rows, SyncOutcome.UPDATED.event())
        SyncOutcome.UPDATED
    }

    /** 在操作完成时生成历史记录，使用 Unix 毫秒以便按当前时区格式化。 */
    private fun SyncOutcome.event() = UpdateRow(System.currentTimeMillis(), name)
}
