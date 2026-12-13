package com.jldaii.akstory.feature.weather

import org.junit.Assert.assertEquals
import org.junit.Test

/** 不依赖网络或设备时钟的天气显示规则。 */
class ForecastDisplayTest {
    /** 摄氏度和华氏度在零下四十度重合，零摄氏度对应三十二华氏度。 */
    @Test
    fun convertsOnlyForDisplay() {
        assertEquals("32°", 0.0.degrees(true))
        assertEquals("-40°", (-40.0).degrees(true))
        assertEquals("0°", (-0.1).degrees(false))
    }

    /** 同一晴天编码根据昼夜使用不同图标，缺失编码不能伪装成晴天。 */
    @Test
    fun distinguishesNightAndPrecipitation() {
        assertEquals(Sky.NIGHT, sky(0, false))
        assertEquals(Sky.SUN, sky(0, true))
        assertEquals(Sky.SNOW, sky(86))
        assertEquals(Sky.STORM, sky(99))
        assertEquals(Sky.UNKNOWN, sky(-1))
    }
}
