package com.jldaii.akstory.feature.articles

import androidx.lifecycle.viewModelScope
import com.jldaii.akstory.core.architecture.StateViewModel
import com.jldaii.akstory.core.common.attempt
import com.jldaii.akstory.core.model.Article
import com.jldaii.akstory.domain.ArticleRepository
import com.jldaii.akstory.domain.ArticleCursor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 阅读页状态，内容始终由本地数据库提供。
 * @property items 当前筛选下的文章列表。
 * @property savedOnly 是否只显示已收藏文章。
 * @property loading 网络刷新或加载下一页时为真。
 * @property failedPage 最近一次失败的页码，供重试原页；成功时为空。
 * @property cursor 允许自动追加的下一页游标，首页未就绪或已到末页时为空。
 */
data class ReadingState(
    val items: List<Article> = emptyList(),
    val savedOnly: Boolean = false,
    val loading: Boolean = false,
    val failedPage: Int? = null,
    val cursor: ArticleCursor? = null,
)

/** 阅读页面接收的用户意图。 */
sealed interface ReadingAction {
    /** 重新加载最新文章。 */
    data object Refresh : ReadingAction
    /** @property cursor 列表滑到底部时观察到的页码和文章编号。 */
    data class ReachedEnd(val cursor: ArticleCursor) : ReadingAction

    /** 仅在用户主动重试时重新请求失败页。 */
    data object Retry : ReadingAction
    /** @property enabled 是否仅展示已收藏内容。 */
    data class Filter(val enabled: Boolean) : ReadingAction
    /** @property id 要切换收藏的文章编号。 */
    data class Save(val id: Long) : ReadingAction
}

/** @property repository 负责加载文章和维护本地收藏的领域仓库。 */
@HiltViewModel
class ArticlesViewModel @Inject constructor(
    private val repository: ArticleRepository,
) : StateViewModel<ReadingState, ReadingAction>() {
    /** 请求状态与筛选条件，文章实体仅来自仓库流。 */
    private val status = MutableStateFlow(ReadingState())

    /** 切换筛选时同步替换列表，避免短暂闪现另一组内容。 */
    override val uiState = combine(status, repository.observe(false), repository.observe(true)) {
        value, feed, saved -> value.copy(items = if (value.savedOnly) saved else feed)
    }.asState(ReadingState(loading = true))

    init { load(0) }

    /** 刷新与翻页共享请求锁，切换收藏不依赖网络。 */
    override fun onAction(action: ReadingAction) {
        when (action) {
            ReadingAction.Refresh -> load(0)
            ReadingAction.Retry -> status.value.failedPage?.let(::load)
            is ReadingAction.ReachedEnd -> {
                val current = status.value
                if (!current.savedOnly && current.failedPage == null && current.cursor == action.cursor) {
                    load(action.cursor.page)
                }
            }
            is ReadingAction.Filter -> status.update { it.copy(savedOnly = action.enabled) }
            is ReadingAction.Save -> write { repository.toggleSaved(action.id) }
        }
    }

    /** 网络失败时保留本地内容和页码，成功后按服务端标志控制加载更多。 */
    private fun load(page: Int) {
        if (status.value.loading) return
        status.update { it.copy(loading = true, failedPage = null) }
        viewModelScope.launch {
            attempt { repository.fetch(page) }
                .onSuccess { cursor -> status.update { it.copy(loading = false, cursor = cursor) } }
                .onFailure { status.update { it.copy(loading = false, failedPage = page) } }
        }
    }
}
