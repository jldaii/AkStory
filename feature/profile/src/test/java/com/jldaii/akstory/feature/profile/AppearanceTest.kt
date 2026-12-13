package com.jldaii.akstory.feature.profile

import com.jldaii.akstory.core.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test

/** 验证滑轨量化规则与存储枚举顺序互相独立。 */
class AppearanceTest {
    /** 越界拖动停在端点，两个分界位置均向右吸附。 */
    @Test
    fun snapsAtMidpointsAndClampsOutsideTheTrack() {
        assertEquals(ThemeMode.LIGHT, themeAt(-1f))
        assertEquals(ThemeMode.LIGHT, themeAt(.49f))
        assertEquals(ThemeMode.DARK, themeAt(.5f))
        assertEquals(ThemeMode.DARK, themeAt(1.49f))
        assertEquals(ThemeMode.SYSTEM, themeAt(1.5f))
        assertEquals(ThemeMode.SYSTEM, themeAt(4f))
    }
}
