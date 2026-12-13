package com.jldaii.akstory.core.architecture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jldaii.akstory.core.common.attempt
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/** 约束状态和用户事件的方向，导航、语言资源与界面细节保留在上层。 */
abstract class StateViewModel<State, Action> : ViewModel() {
    /** 页面订阅的不可变状态视图，初始值由具体功能提供。 */
    abstract val uiState: StateFlow<State>

    /** 接收一次用户事件，由子类将事件转换为状态变更或仓库调用。 */
    abstract fun onAction(action: Action)

    /** 存储尚未被用户确认的写入失败状态。 */
    private val _writeFailed = MutableStateFlow(false)

    /** 暴露只读失败状态，避免页面意外清除错误。 */
    val writeFailed = _writeFailed.asStateFlow()

    /** 用户关闭错误提示后重置状态，允许下次失败再次显示。 */
    fun dismissFailure() { _writeFailed.value = false }

    /** 最后一个订阅结束五秒后停止上游，短暂的配置变化可复用订阅。 */
    protected fun Flow<State>.asState(initial: State): StateFlow<State> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    /** 在 ViewModel 作用域内执行写操作，失败进入统一状态，协程取消继续向外传递。 */
    protected fun write(block: suspend () -> Unit) {
        viewModelScope.launch {
            attempt(block).onFailure { _writeFailed.value = true }
        }
    }
}
