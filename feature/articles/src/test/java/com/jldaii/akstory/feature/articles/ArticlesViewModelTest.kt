package com.jldaii.akstory.feature.articles

import com.jldaii.akstory.core.model.Article
import com.jldaii.akstory.domain.ArticleCursor
import com.jldaii.akstory.domain.ArticleRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.*
import org.junit.Assert.assertEquals
import org.junit.Test

/** 使用可控的页尾和异常测试滚动事件，避免依赖玩 Android 的实时数据。 */
@OptIn(ExperimentalCoroutinesApi::class)
class ArticlesViewModelTest {
    /** 记录请求页码，第二页首次失败，重试成功后返回最后一页。 */
    private class Pages : ArticleRepository {
        /** 所有已执行的请求，用于检查重复触底是否造成多次访问。 */
        val calls = mutableListOf<Int>()

        /** 列表由 Room 驱动，本测试只验证请求顺序。 */
        override fun observe(savedOnly: Boolean) = flowOf(emptyList<Article>())

        /** 固定首页末项编号，第一次追加抛出可恢复异常。 */
        override suspend fun fetch(page: Int): ArticleCursor? {
            calls.add(page)
            if (page == 0) return ArticleCursor(1, 20)
            if (calls.count { it == 1 } == 1) error("offline")
            return null
        }

        /** 本测试不应触发写收藏操作。 */
        override suspend fun toggleSaved(id: Long) = error("Unexpected save")
    }

    /** 连续滑动、旧列表通知、收藏筛选和已到末页均不能触发错误的网络请求。 */
    @Test
    fun appendsOnceAndRetriesOnlyTheFailedPage() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val pages = Pages()
            val model = ArticlesViewModel(pages)
            val end = ReadingAction.ReachedEnd(ArticleCursor(1, 20))
            advanceUntilIdle()
            model.onAction(ReadingAction.ReachedEnd(ArticleCursor(1, 19)))
            model.onAction(ReadingAction.Filter(true))
            model.onAction(end)
            advanceUntilIdle()
            assertEquals(listOf(0), pages.calls)

            model.onAction(ReadingAction.Filter(false))
            repeat(5) { model.onAction(end) }
            advanceUntilIdle()
            model.onAction(end)
            advanceUntilIdle()
            assertEquals(listOf(0, 1), pages.calls)

            model.onAction(ReadingAction.Retry)
            advanceUntilIdle()
            model.onAction(end)
            model.onAction(ReadingAction.ReachedEnd(ArticleCursor(2, 40)))
            advanceUntilIdle()
            assertEquals(listOf(0, 1, 1), pages.calls)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
