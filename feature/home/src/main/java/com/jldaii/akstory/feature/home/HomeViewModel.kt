package com.jldaii.akstory.feature.home

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.paging.cachedIn
import com.jldaii.akstory.core.architecture.StateViewModel
import com.jldaii.akstory.core.model.DemoId
import com.jldaii.akstory.domain.CatalogRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * 轻量搜索条件，可随导航目的地恢复。
 * @property query 输入框原始内容，仓库在查询时再去除首尾空格。
 * @property savedOnly 是否只显示已收藏的演示。
 */
data class HomeState(val query: String = "", val savedOnly: Boolean = false)

/** 来自图鉴的用户操作，导航事件直接由页面传给应用。 */
sealed interface HomeAction {
    /** @property text 本次编辑后的完整搜索内容。 */
    data class Search(val text: String) : HomeAction

    /** @property savedOnly 选中收藏筛选时为真。 */
    data class Filter(val savedOnly: Boolean) : HomeAction

    /** @property id 需要切换收藏的稳定编号。 */
    data class Save(val id: DemoId) : HomeAction
}

/**
 * 过滤条件与分页生命周期绑定到当前导航目的地。
 * @property catalog 提供分页与原子收藏操作的仓库。
 * @property handle 重建页面时恢复搜索条件，不保存分页实体。
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val catalog: CatalogRepository,
    private val handle: SavedStateHandle,
) : StateViewModel<HomeState, HomeAction>() {
    /** 仅本类可以修改当前输入，保证文本框在同一帧收到最新值。 */
    private val state = MutableStateFlow(HomeState(handle["query"] ?: "", handle["saved"] ?: false))

    /** 界面可观察的只读筛选条件。 */
    override val uiState = state.asStateFlow()

    /** 条件改变时取消旧查询，在 ViewModel 作用域内复用已加载页。 */
    @OptIn(ExperimentalCoroutinesApi::class)
    val pages = uiState.flatMapLatest { catalog.pages(it.query, it.savedOnly) }.cachedIn(viewModelScope)

    /** 处理筛选并保存小型状态，收藏结果由数据库反向驱动。 */
    override fun onAction(action: HomeAction) {
        when (action) {
            is HomeAction.Search -> {
                handle["query"] = action.text
                state.value = state.value.copy(query = action.text)
            }
            is HomeAction.Filter -> {
                handle["saved"] = action.savedOnly
                state.value = state.value.copy(savedOnly = action.savedOnly)
            }
            is HomeAction.Save -> write { catalog.toggleSaved(action.id) }
        }
    }
}
