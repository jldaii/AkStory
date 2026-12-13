package com.jldaii.akstory.domain

import com.jldaii.akstory.core.model.featuredCities
import org.junit.Assert.*
import org.junit.Test

/** 固定日期和坐标验证天文算法，不需要联网或读取设备位置。 */
class AstronomyTest {
    /** 对照武汉冬季样例，日出前有曙光，日落后有暮光，盈月朝向正确。 */
    @Test
    fun calculatesWuhanInLocalTime() {
        val city = featuredCities.first { it.name.en == "Wuhan" }
        val result = requireNotNull(calculateAstronomy(city, "Asia/Shanghai", "2026-12-13", 725))
        assertTrue(result.dawn!! in "06:40".."06:48")
        assertTrue(result.dusk!! in "17:45".."17:54")
        assertTrue(result.light in .12.. .18)
        assertTrue(result.waxing)
        assertEquals(11L, result.remaining)
        assertEquals(1, result.phase)
        assertNull(calculateAstronomy(city, null, "2026-12-13", 720))
    }
}
