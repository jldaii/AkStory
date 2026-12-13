package com.jldaii.akstory.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.jldaii.akstory.core.model.*
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.File
import java.io.IOException

/** 与应用外观隔离，切换全局主题不会覆盖自选纸张和文字色。 */
private val Context.reading by preferencesDataStore("book_layout")

/** 读取排版时校验边界，系统恢复后缺失的本地素材回退到默认选项。 */
class ReaderPreferences(context: Context) {
    /** 进程单例通过应用上下文取得。 */
    private val store = context.applicationContext.reading

    /** 私有图片与字体无法跨设备恢复，只有仍存在的文件可以入选。 */
    private fun Preferences.file(key: String) = this[stringPreferencesKey(key)]?.takeIf { File(it).isFile }

    /** 初次安装或磁盘读取失败采用默认排版。 */
    val style = store.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }.map { prefs ->
        val font = prefs.file("typeface")
        val photo = prefs.file("photo")
        ReaderStyle(
            mode = PageMode.entries.find { it.name == prefs[stringPreferencesKey("mode")] } ?: PageMode.CURL,
            font = BookFont.entries.find { it.name == prefs[stringPreferencesKey("font")] &&
                (it != BookFont.CUSTOM || font != null) } ?: BookFont.SYSTEM,
            size = (prefs[intPreferencesKey("size")] ?: 19).coerceIn(12, 36),
            spacing = (prefs[intPreferencesKey("spacing")] ?: 165).coerceIn(120, 220),
            margin = (prefs[intPreferencesKey("margin")] ?: 22).coerceIn(8, 48),
            paper = BookPaper.entries.find { it.name == prefs[stringPreferencesKey("paper")] &&
                (it != BookPaper.PHOTO || photo != null) } ?: BookPaper.CREAM,
            ink = prefs[intPreferencesKey("ink")], fontFile = font, photoFile = photo,
        )
    }

    /** 同一次提交内写入完整设置，避免新纸张短暂配上旧字体色。 */
    suspend fun save(style: ReaderStyle) {
        store.edit { prefs ->
            prefs.clear()
            prefs[stringPreferencesKey("mode")] = style.mode.name
            prefs[stringPreferencesKey("font")] = style.font.name
            prefs[intPreferencesKey("size")] = style.size
            prefs[intPreferencesKey("spacing")] = style.spacing
            prefs[intPreferencesKey("margin")] = style.margin
            prefs[stringPreferencesKey("paper")] = style.paper.name
            style.ink?.let { prefs[intPreferencesKey("ink")] = it }
            style.fontFile?.let { prefs[stringPreferencesKey("typeface")] = it }
            style.photoFile?.let { prefs[stringPreferencesKey("photo")] = it }
        }
    }
}
