package com.jldaii.akstory.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.jldaii.akstory.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException

/** 进程内复用同一份偏好文件，避免重复打开。 */
private val Context.userStore by preferencesDataStore(name = "akstory_settings")

class UserPreferences(context: Context) {
    /** 通过应用上下文持有偏好，避免引用活动。 */
    private val store = context.applicationContext.userStore

    /** 主题枚举的稳定存储键。 */
    private val themeKey = stringPreferencesKey("theme")

    /** 读取失败时回退默认值，非 I/O 异常交由上层处理。 */
    private val preferences = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    /** 兼容旧版本或未知枚举值，缺省跟随系统。 */
    val theme: Flow<ThemeMode> = preferences
        .map { prefs -> ThemeMode.entries.find { it.name == prefs[themeKey] } ?: ThemeMode.SYSTEM }
        .distinctUntilChanged()

    /** 在单次编辑事务中保存主题枚举名称。 */
    suspend fun setTheme(mode: ThemeMode) {
        store.edit { it[themeKey] = mode.name }
    }

    /** 全局温度显示单位，默认摄氏度。 */
    private val unitKey = booleanPreferencesKey("fahrenheit")

    /** 仅在单位实际改变时通知天气页面。 */
    val fahrenheit = preferences.map { it[unitKey] ?: false }.distinctUntilChanged()

    /** 写入华氏度开关，缓存中的摄氏温度保持原值。 */
    suspend fun setFahrenheit(enabled: Boolean) {
        store.edit { it[unitKey] = enabled }
    }
}
