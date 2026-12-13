package com.jldaii.akstory.feature.weather

import androidx.lifecycle.viewModelScope
import com.jldaii.akstory.core.architecture.StateViewModel
import com.jldaii.akstory.core.common.attempt
import com.jldaii.akstory.core.model.*
import com.jldaii.akstory.domain.WeatherRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import javax.inject.Inject

/**
 * 天气列表与分页共享一个状态，每个城市拥有独立的加载和失败标志。
 * @property locations 按用户设置排序的城市和缓存。
 * @property loading 已排队或正在刷新的城市编号。
 * @property failed 最近刷新失败的城市编号。
 * @property fahrenheit 全局温度显示单位。
 */
data class WeatherState(
    val locations: List<WeatherLocation> = emptyList(),
    val loading: Set<Long> = emptySet(),
    val failed: Set<Long> = emptySet(),
    val fahrenheit: Boolean = false,
)

/**
 * 城市检索状态与天气加载互不阻塞。
 * @property query 用户输入的原始关键字。
 * @property cities 匹配地点，空查询显示预置城市。
 * @property loading 等待输入防抖或服务返回。
 * @property failed 最近一次有效查询是否因网络出错。
 */
data class SearchState(
    val query: String = "",
    val cities: List<City> = featuredCities,
    val loading: Boolean = false,
    val failed: Boolean = false,
)

/** 页面只提交意图，读取和更新数据库都由仓库完成。 */
sealed interface WeatherAction {
    /** 页面回到前台，更新已过期的当前城市。 */
    data object Resume : WeatherAction
    /** 打开城市管理时补齐其他城市的过期预报。 */
    data object Overview : WeatherAction
    /** 切换摄氏与华氏显示。 */
    data object Units : WeatherAction
    /** @property id 要立即重新加载的城市编号。 */
    data class Refresh(val id: Long) : WeatherAction
    /** @property id 列表选中或滑动停留的城市编号。 */
    data class Select(val id: Long) : WeatherAction
    /** @property city 从检索结果中选择的新位置。 */
    data class Add(val city: City) : WeatherAction
    /** @property id 用户确认移除的位置编号。 */
    data class Remove(val id: Long) : WeatherAction
    /**
     * @property id 需要移动的位置。
     * @property delta 向前移动为 -1，向后移动为 1。
     */
    data class Move(val id: Long, val delta: Int) : WeatherAction
    /**
     * @property query 待检索的城市名称。
     * @property language 搜索结果使用的语言代码。
     */
    data class Search(val query: String, val language: String) : WeatherAction
}

/** @property repository 负责每个城市的位置、缓存、排序及温度单位。 */
@HiltViewModel
class WeatherViewModel @Inject constructor(
    private val repository: WeatherRepository,
) : StateViewModel<WeatherState, WeatherAction>() {
    /** 同步搜集城市快照和网络进度，防止慢请求替换当前选中项。 */
    private val state = MutableStateFlow(WeatherState())

    /** 天气页与城市管理共享的只读快照。 */
    override val uiState = state.asStateFlow()

    /** 输入框和候选项一起更新，避免展示上次搜索的匹配项。 */
    private val results = MutableStateFlow(SearchState())

    /** 管理页可订阅的检索状态。 */
    val search = results.asStateFlow()

    /** 快速重新输入时取消上一个防抖任务和网络请求。 */
    private var searchJob: Job? = null

    /** 城市较多时限制并发，防止一次打开列表产生大量同时请求。 */
    private val permits = Semaphore(2)

    init {
        viewModelScope.launch {
            repository.fahrenheit.collect { value -> state.update { it.copy(fahrenheit = value) } }
        }
        viewModelScope.launch {
            repository.locations.collect { cities ->
                val old = state.value.locations.firstOrNull { it.selected }?.id
                val selected = cities.firstOrNull { it.selected }
                val ids = cities.map { it.id }.toSet()
                state.update { it.copy(locations = cities, failed = it.failed.intersect(ids)) }
                if (selected != null && selected.id != old) refreshIfNeeded(selected)
            }
        }
    }

    /** 滑动只写入当前城市，单位修改只触发显示层换算。 */
    override fun onAction(action: WeatherAction) {
        val snapshot = state.value
        when (action) {
            WeatherAction.Resume -> snapshot.locations.firstOrNull { it.selected }?.let(::refreshIfNeeded)
            WeatherAction.Overview -> snapshot.locations.forEach(::refreshIfNeeded)
            WeatherAction.Units -> write { repository.setFahrenheit(!snapshot.fahrenheit) }
            is WeatherAction.Refresh -> snapshot.locations.find { it.id == action.id }?.let(::load)
            is WeatherAction.Select -> write { repository.select(action.id) }
            is WeatherAction.Add -> write { repository.add(action.city) }
            is WeatherAction.Remove -> write { repository.remove(action.id) }
            is WeatherAction.Move -> write { repository.move(action.id, action.delta) }
            is WeatherAction.Search -> find(action.query, action.language)
        }
    }

    /** 十五分钟内复用快照，七日旧缓存会立即尝试升级为十日预报。 */
    private fun refreshIfNeeded(location: WeatherLocation) {
        val cached = location.forecast
        if (cached == null || cached.days.size < 10 || System.currentTimeMillis() - cached.fetchedAt !in 0L until 900_000L) {
            load(location)
        }
    }

    /** 同一城市去重，不同城市独立刷新，失败后仍可查看该城市上次有效数据。 */
    private fun load(location: WeatherLocation) {
        val id = location.id
        if (id in state.value.loading) return
        state.update { it.copy(loading = it.loading + id, failed = it.failed - id) }
        viewModelScope.launch {
            val result = attempt { permits.withPermit { repository.refresh(location) } }
            state.update { old ->
                val failed = result.isFailure && old.locations.any { it.id == id }
                old.copy(loading = old.loading - id, failed = if (failed) old.failed + id else old.failed - id)
            }
        }
    }

    /** 少于两个字符不发请求；连续输入结束 350 毫秒后查找地点。 */
    private fun find(query: String, language: String) {
        searchJob?.cancel()
        val term = query.trim()
        if (term.length < 2) {
            results.value = SearchState(query, if (term.isEmpty()) featuredCities else emptyList())
            return
        }
        results.value = SearchState(query, emptyList(), loading = true)
        searchJob = viewModelScope.launch {
            delay(350)
            attempt { repository.search(term, language) }
                .onSuccess { results.value = SearchState(query, it) }
                .onFailure { results.value = SearchState(query, emptyList(), failed = true) }
        }
    }
}
