package com.jldaii.akstory

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.jldaii.akstory.core.designsystem.AkTheme
import com.jldaii.akstory.core.designsystem.isDark
import com.jldaii.akstory.core.model.ThemeMode
import com.jldaii.akstory.domain.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** 应用外壳只订阅全局外观，语言配置由 AppCompat 与系统共同管理。 */
@HiltViewModel
class AppViewModel @Inject constructor(settings: SettingsRepository) : ViewModel() {
    /** 跨 Activity 重建共享已加载的主题，避免语言切换时短暂重置。 */
    val theme = settings.theme.stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)
}

/** 单 Activity 容器，AppCompat 同时为旧版 Android 提供应用级语言覆盖。 */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    /** 主题观察与导航目的地解耦，切换标签页不重新订阅存储。 */
    private val model by viewModels<AppViewModel>()

    /** 在主题变化时更新系统栏图标对比度，导航栈交给 Compose 保存和恢复。 */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val mode by model.theme.collectAsStateWithLifecycle()
            val dark = mode.isDark()
            AkTheme(dark) {
                AkNavigation { darkBackground ->
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !(darkBackground ?: dark)
                        isAppearanceLightNavigationBars = !(darkBackground ?: dark)
                    }
                }
            }
        }
    }
}
