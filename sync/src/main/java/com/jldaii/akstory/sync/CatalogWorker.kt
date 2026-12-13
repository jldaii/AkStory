package com.jldaii.akstory.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.jldaii.akstory.core.common.attempt
import com.jldaii.akstory.core.model.SyncOutcome
import com.jldaii.akstory.domain.CatalogSync
import com.jldaii.akstory.domain.SyncScheduler
import dagger.Binds
import dagger.Module
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** 工作请求中的标志，区分冷启动补齐目录与用户主动刷新。 */
private const val SEED_ONLY = "seed_only"

/**
 * 通过 Hilt 注入仓库，进程重启后 WorkManager 仍可恢复任务。
 * @property sync 执行目录校验、入库与历史记录的领域接口。
 */
@HiltWorker
class CatalogWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val sync: CatalogSync,
) : CoroutineWorker(context, params) {
    /** 只有完整落库才报告成功，存储异常最多重试两次，取消信号继续传递。 */
    override suspend fun doWork(): Result {
        val outcome = attempt { sync.update(inputData.getBoolean(SEED_ONLY, false)) }
            .getOrElse { return if (runAttemptCount < 2) Result.retry() else Result.failure() }
        return when (outcome) {
            SyncOutcome.UPDATED, SyncOutcome.LOCAL -> Result.success()
            SyncOutcome.INVALID, SyncOutcome.OFFLINE -> Result.failure()
        }
    }
}

/** 应用范围内的唯一任务队列，避免多个页面并发覆盖目录。 */
@Singleton
class CatalogScheduler @Inject constructor(@ApplicationContext context: Context) : SyncScheduler {
    /** 稳定的工作链名称，在进程重建后仍可查询。 */
    private val name = "catalog-refresh"

    /** 在 Application 完成注入后再读取自定义 WorkerFactory。 */
    private val manager by lazy { WorkManager.getInstance(context) }

    /** 排队、运行、等待重试期间均禁止重复提交。 */
    override val running by lazy {
        manager.getWorkInfosForUniqueWorkFlow(name)
            .map { jobs -> jobs.any { !it.state.isFinished } }.distinctUntilChanged()
    }

    /** 启动时仅初始化缺失的数据，已有目录直接复用。 */
    fun initialize() = schedule(seedOnly = true)

    /** 用户手动刷新时允许拉取远程覆盖项。 */
    override fun refresh() = schedule(seedOnly = false)

    /** 若已有任务未结束则保留该任务，避免重复写库。 */
    private fun schedule(seedOnly: Boolean) {
        val request = OneTimeWorkRequestBuilder<CatalogWorker>()
            .setInputData(workDataOf(SEED_ONLY to seedOnly)).build()
        manager.enqueueUniqueWork(name, ExistingWorkPolicy.KEEP, request)
    }
}

/** 隔离 WorkManager 实现，功能层只需要 SyncScheduler。 */
@Module
@InstallIn(SingletonComponent::class)
abstract class SchedulerModule {
    /** 将领域调度接口绑定到同一个应用级实例。 */
    @Binds
    abstract fun scheduler(impl: CatalogScheduler): SyncScheduler
}
