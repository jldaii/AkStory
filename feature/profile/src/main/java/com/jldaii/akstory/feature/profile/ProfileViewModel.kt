package com.jldaii.akstory.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jldaii.akstory.core.architecture.StateViewModel
import com.jldaii.akstory.core.model.LibraryStats
import com.jldaii.akstory.core.model.ThemeMode
import com.jldaii.akstory.domain.CatalogRepository
import com.jldaii.akstory.domain.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** 个人页面只观察统计，不持有整个分页列表。 */
@HiltViewModel
class ProfileViewModel @Inject constructor(catalog: CatalogRepository) : ViewModel() {
    /** 订阅期间自动更新总数与收藏数。 */
    val stats = catalog.stats.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryStats(0, 0))
}

/**
 * 语言由系统及 AppCompat 管理，此处只负责用户主题偏好。
 * @property settings 主题偏好的唯一读写入口。
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
) : StateViewModel<ThemeMode, ThemeMode>() {
    /** 界面只展示实际写入成功的主题。 */
    override val uiState = settings.theme.asState(ThemeMode.SYSTEM)

    /** 将用户选择写入存储，失败时由基类提供错误状态。 */
    override fun onAction(action: ThemeMode) = write { settings.setTheme(action) }
}
