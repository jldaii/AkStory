package com.jldaii.akstory

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.jldaii.akstory.sync.CatalogScheduler
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/** 应用级依赖图与后台任务的入口。 */
@HiltAndroidApp
class AkStoryApplication : Application(), Configuration.Provider {
    /** 为系统重建的 Worker 注入业务依赖。 */
    @Inject lateinit var workerFactory: HiltWorkerFactory

    /** 负责提交幂等的首次目录初始化任务。 */
    @Inject lateinit var scheduler: CatalogScheduler

    /** 让 WorkManager 按需初始化并使用 Hilt 工厂。 */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    /** 在 Hilt 完成应用注入后启动离线目录初始化。 */
    override fun onCreate() {
        super.onCreate()
        // PDF 隔离进程没有应用目录访问权，只执行页面解码。
        if (android.os.Process.myUid() == applicationInfo.uid) scheduler.initialize()
    }
}
