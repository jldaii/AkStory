package com.jldaii.akstory

import android.graphics.Bitmap
import android.graphics.Color
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 不依赖真实天气或文章响应的跨模块冒烟测试。 */
@RunWith(AndroidJUnit4::class)
class AkStoryFlowTest {
    /** 为每个用例启动真实应用容器，使用生产导航、数据库与偏好存储。 */
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>(ComposeUiTestConfig())

    /** 通过稳定语义标识查找界面元素，不依赖测试设备的语言。 */
    private fun node(tag: String) = compose.onNodeWithTag(tag)

    /** 等待异步导航、首次目录初始化或语言切换完成。 */
    private fun waitFor(tag: String) {
        compose.waitUntil(15_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    }

    /** 从标题或返回键的留白处采样底色，要求至少八个笔画像素与背景的对比度达到 4.5 倍。 */
    private fun Bitmap.hasReadableInk(bounds: Rect, dark: Boolean): Boolean {
        val w = bounds.width.toInt()
        val h = bounds.height.toInt()
        if (w == 0 || h == 0) return false
        val pixels = IntArray(w * h)
        getPixels(pixels, 0, w, bounds.left.toInt(), bounds.top.toInt(), w, h)
        val background = Color.luminance(pixels[(h / 16) * w + w / 16])
        if ((dark && background > .1f) || (!dark && background < .8f)) return false
        var count = 0
        for (pixel in pixels) {
            val ink = Color.luminance(pixel)
            val contrast = (maxOf(ink, background) + .05f) / (minOf(ink, background) + .05f)
            if (contrast >= 4.5f && ++count >= 8) return true
        }
        return false
    }

    /** 截取已合成的应用画面，覆盖 API 24 以及 Compose 外的原生控件，等待主题动画结束。 */
    private fun assertContrast(dark: Boolean, vararg tags: String) {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        for (tag in tags) {
            waitFor(tag)
            compose.waitUntil("Contrast of $tag (dark=$dark)", 5_000) {
                val bounds = node(tag).fetchSemanticsNode().boundsInWindow
                val image = automation.takeScreenshot() ?: return@waitUntil false
                try {
                    !bounds.isEmpty && image.hasReadableInk(bounds, dark)
                } finally {
                    image.recycle()
                }
            }
        }
    }

    /** 在系统主题不变时切换应用外观，验证通用标题栏、独立标题和原生画笔均跟随当前外观。 */
    @Test
    fun headersAndNativeTextFollowAppearance() {
        node("tab_ME").performClick()
        node("open_settings").performClick()
        node("theme_slider").performTouchInput { swipeLeft() }
        assertContrast(false, "page_title", "back")
        node("theme_slider").performTouchInput { swipe(Offset(width * .1f, centerY), center) }
        assertContrast(true, "page_title", "back")
        node("info_PRIVACY").performScrollTo().performClick()
        waitFor("topic_PRIVACY")
        assertContrast(true, "page_title", "back")
        node("back").performClick()
        waitFor("theme_slider")
        node("back").performClick()
        assertContrast(true, "page_title")
        node("tab_READ").performClick()
        assertContrast(true, "shelf_title")
        node("tab_LAB").performClick()
        assertContrast(true, "lab_title")
        node("gallery").performScrollToNode(hasTestTag("demo_PROVINCE"))
        node("demo_PROVINCE").performClick()
        waitFor("preview_PROVINCE")
        assertContrast(true, "page_title", "back", "preview_PROVINCE")
        node("back").performClick()
        node("tab_ME").performClick()
        node("open_settings").performClick()
        node("theme_slider").performTouchInput { swipeRight() }
    }

    /** 从主页面进入设置，选择实际的应用语言。 */
    private fun changeLanguage(tag: String) {
        waitFor("language")
        node("language").performClick()
        waitFor("option_$tag")
        node("option_$tag").performClick()
    }

    /** 验证双语、Activity 重建、滑动吸附与恢复自动模式。 */
    @Test
    fun languageAndThemeSurviveRecreation() {
        val original = compose.runOnIdle { AppCompatDelegate.getApplicationLocales() }
        try {
            node("tab_ME").performClick()
            node("open_settings").performClick()
            changeLanguage("ZH")
            compose.waitUntil(15_000) { compose.onAllNodesWithText("主题外观").fetchSemanticsNodes().isNotEmpty() }
            node("theme_slider").performTouchInput { swipeLeft() }
            compose.waitForIdle()
            node("theme_slider").assert(SemanticsMatcher.expectValue(
                androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "浅色"))
            node("theme_slider").performTouchInput { swipe(Offset(width * .1f, centerY), Offset(width * .5f, centerY)) }
            compose.waitForIdle()
            node("theme_slider").assert(SemanticsMatcher.expectValue(
                androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "深色"))
            changeLanguage("EN")
            compose.waitUntil(15_000) { compose.onAllNodesWithText("Appearance").fetchSemanticsNodes().isNotEmpty() }
            compose.activityRule.scenario.recreate()
            waitFor("theme_slider")
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasStateDescription("Dark")).fetchSemanticsNodes().isNotEmpty()
            }
            node("theme_slider").performTouchInput { swipeRight() }
            compose.waitUntil(10_000) { compose.onAllNodes(hasStateDescription("Auto")).fetchSemanticsNodes().isNotEmpty() }
            changeLanguage("SYSTEM")
            compose.waitUntil(10_000) { AppCompatDelegate.getApplicationLocales().isEmpty }
        } finally {
            compose.runOnIdle { AppCompatDelegate.setApplicationLocales(original) }
        }
    }

    /** 验证目录可切换、搜索支持另一种语言、原生 XML 输入框和自绘 View 均可进入并返回。 */
    @Test
    fun opensEveryDemoAndRestoresSearch() {
        node("tab_LAB").performClick()
        waitFor("demo_FLIP")
        node("search").performTextInput("圆点")
        waitFor("demo_POINT")
        node("demo_POINT").performClick()
        waitFor("preview_POINT")
        node("back").performClick()
        node("search").assertTextContains("圆点")
        node("search").performTextClearance()
        waitFor("demo_FLIP")
        for (id in listOf("FLIP", "ZOOM", "PROVINCE", "GRID", "LABEL", "GAUGE", "PIE", "BLEND", "SLIDE")) {
            node("gallery").performScrollToNode(hasTestTag("demo_$id"))
            node("demo_$id").performClick()
            waitFor("preview_$id")
            node("back").performClick()
            waitFor("gallery")
        }
    }

    /** 所有说明页都可离线进入并返回，覆盖滚动到屏幕下部的选项。 */
    @Test
    fun opensLocalInformationPages() {
        node("tab_ME").performClick()
        node("open_settings").performClick()
        for (topic in listOf("SOURCES", "TECHNOLOGY", "PRIVACY")) {
            waitFor("info_$topic")
            node("info_$topic").performScrollTo().performClick()
            waitFor("topic_$topic")
            node("back").performClick()
        }
        waitFor("theme_slider")
    }

    /** 城市管理与全屏模式不依赖网络，关闭后主导航必须可访问。 */
    @Test
    fun cityListAndFullscreenAreReversible() {
        waitFor("city_list")
        node("fullscreen").performClick()
        node("tab_ME").assertDoesNotExist()
        node("add_city").performClick()
        waitFor("city_search")
        node("city_Beijing").assertExists()
        node("close_cities").performClick()
        waitFor("fullscreen")
        node("fullscreen").performClick()
        waitFor("tab_ME")
        node("city_list").performClick()
        waitFor("edit_cities")
        node("edit_cities").performClick()
        waitFor("up_0")
        node("up_0").assertIsNotEnabled()
        node("edit_cities").performClick()
        node("close_cities").performClick()
        waitFor("cities")
    }

    /** 即使第一次启动时离线，也能在预览中切换全部天气、四个时段并返回城市实况。 */
    @Test
    fun previewsWeatherWithoutChangingCity() {
        waitFor("weather_preview")
        node("weather_preview").performClick()
        waitFor("preview_options")
        for (scene in listOf("SUN", "PARTLY", "CLOUD", "FOG", "DRIZZLE", "RAIN", "SHOWER", "SNOW", "STORM")) {
            val tag = "preview_$scene"
            node("preview_options").performScrollToNode(hasTestTag(tag))
            node(tag).performClick()
            node(tag).assertIsSelected()
        }
        repeat(4) { node("preview_day").performClick() }
        node("preview_close").performClick()
        node("preview_options").assertDoesNotExist()
        node("city_list").assertIsDisplayed()
    }

    /** 玻璃导航拖动和点击共享同一条返回栈，天气页保留下拉入口。 */
    @Test
    fun slidesBetweenGlassTabs() {
        waitFor("weather_pull")
        node("reload").assertDoesNotExist()
        node("glass_tabs").performTouchInput {
            swipe(Offset(width * .125f, centerY), Offset(width * .625f, centerY), 500)
        }
        waitFor("gallery")
        node("tab_LAB").assertIsSelected()
        node("tab_WEATHER").performClick()
        waitFor("weather_pull")
        node("tab_WEATHER").assertIsSelected()
    }
}
