package com.jldaii.akstory.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import com.jldaii.akstory.core.model.LocalizedText
import com.jldaii.akstory.core.model.ThemeMode

/** 浅色模式使用浅灰画布与白色卡片，主色用于操作和当前选中项。 */
private val day = lightColorScheme(
    primary = Color(0xFF5044CD),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8E5FF),
    onPrimaryContainer = Color(0xFF302979),
    background = Color(0xFFF6F6FB),
    surface = Color.White,
    surfaceContainer = Color.White,
    onBackground = Color(0xFF17172B),
    onSurface = Color(0xFF17172B),
    onSurfaceVariant = Color(0xFF62637A),
    outlineVariant = Color(0xFFDEDEEA),
)

/** 深色模式保持卡片与底色的亮度差，避免选中项对比度不足。 */
private val night = darkColorScheme(
    primary = Color(0xFFC1BBFF),
    onPrimary = Color(0xFF281D72),
    primaryContainer = Color(0xFF403B73),
    onPrimaryContainer = Color(0xFFE8E5FF),
    background = Color(0xFF10101A),
    onBackground = Color(0xFFF2F2FA),
    surface = Color(0xFF202031),
    surfaceContainer = Color(0xFF202031),
    onSurface = Color(0xFFF2F2FA),
    onSurfaceVariant = Color(0xFFC4C4DB),
    outlineVariant = Color(0xFF42425A),
)

/** 仅在跟随系统时依赖系统夜间模式。 */
@Composable
fun ThemeMode.isDark() = this == ThemeMode.DARK || (this == ThemeMode.SYSTEM && isSystemInDarkTheme())

/** 为直接绘制在页面底色上的标题、正文和图标提供前景色，卡片、天气和阅读纸张可在局部覆盖。 */
@Composable
fun AkTheme(dark: Boolean, content: @Composable () -> Unit) {
    val colors = if (dark) night else day
    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(LocalContentColor provides colors.onBackground, content = content)
    }
}

/** 读取当前 Activity 的语言配置，切换语言时重新解析同一条数据。 */
@Composable
fun LocalizedText.localized(): String = resolve(LocalConfiguration.current.locales[0].language)
