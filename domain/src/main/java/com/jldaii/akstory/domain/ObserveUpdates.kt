package com.jldaii.akstory.domain

import com.jldaii.akstory.core.model.SyncEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * 更新动态页面的领域快照。
 * @property running 是否应禁用重复刷新操作。
 * @property hasServer 当前目录能否从远端更新。
 * @property events 最近的持久化更新记录。
 */
data class Updates(
    val running: Boolean = false,
    val hasServer: Boolean = false,
    val events: List<SyncEvent> = emptyList(),
)

/**
 * 合并生命周期不同的数据库历史与后台任务状态。
 * @property sync 读取目录来源及历史。
 * @property scheduler 监听任务的排队和运行状态。
 */
class ObserveUpdates(private val sync: CatalogSync, private val scheduler: SyncScheduler) {
    /** 任一来源更新后，用两者的最新值构造一致的页面快照。 */
    operator fun invoke(): Flow<Updates> = combine(sync.events, scheduler.running) { events, running ->
        Updates(running, sync.hasServer, events)
    }
}
