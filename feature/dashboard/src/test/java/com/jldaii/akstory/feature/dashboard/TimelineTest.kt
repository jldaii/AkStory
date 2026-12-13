package com.jldaii.akstory.feature.dashboard

import org.junit.Assert.assertEquals
import org.junit.Test

class TimelineTest {
    /** 确保分段插值保留原位移动画的四个关键帧及端点。 */
    @Test
    fun matchesOriginalKeyframes() {
        listOf(0f to 0f, .2f to .4f, .8f to .6f, 1f to 1f).forEach { (time, position) ->
            assertEquals(position, slideFraction(time), .0001f)
        }
    }
}
