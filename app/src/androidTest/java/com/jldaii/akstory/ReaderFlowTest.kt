package com.jldaii.akstory

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 在空书架的测试设备上验证离线试读、分页与搜索闭环。 */
@RunWith(AndroidJUnit4::class)
class ReaderFlowTest {
    /** 使用真实应用与导航，不依赖网络。 */
    @get:Rule val compose = createAndroidComposeRule<MainActivity>(ComposeUiTestConfig())

    /** 等待数据库和导航完成后再访问指定节点。 */
    private fun node(tag: String): SemanticsNodeInteraction {
        compose.waitUntil(12_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithTag(tag)
    }

    /** 点击中部显示菜单，不触发前后翻页。 */
    private fun menu() {
        node("book_content").performTouchInput { click(center) }
        node("book_search").assertExists()
    }

    /** 阅读者可以单页前进返回、保留书签、检索整本正文，并在重建后继续阅读。 */
    @Test fun turnFindBookmarkAndResume() {
        node("tab_READ").performClick()
        node("shelf").assertExists()
        compose.waitForIdle()
        val samples = compose.onAllNodesWithTag("book_sample").fetchSemanticsNodes()
        org.junit.Assume.assumeTrue("Use a fresh test bookshelf", samples.isNotEmpty())
        node("book_sample").performClick()
        node("leaf_0").assertExists()
        node("read_percent").assert(SemanticsMatcher.keyNotDefined(SemanticsActions.SetProgress))
        compose.onNodeWithTag("book_progress").assertDoesNotExist()
        node("book_content").performTouchInput {
            swipe(Offset(width * .84f, height * .977f), Offset(width * .12f, height * .977f), 420)
        }
        compose.waitForIdle()
        node("leaf_0").assertExists()
        menu()
        node("toggle_mark").performClick()
        compose.waitUntil(8000) { compose.onAllNodes(isOn() and hasTestTag("toggle_mark")).fetchSemanticsNodes().isNotEmpty() }
        node("book_content").performTouchInput { click(Offset(width * .88f, height * .65f)) }
        compose.waitForIdle()
        compose.waitUntil(6000) { compose.onAllNodesWithTag("leaf_0").fetchSemanticsNodes().isEmpty() }
        node("book_content").performTouchInput { swipeRight() }
        node("leaf_0").assertExists()
        compose.waitForIdle()
        menu()
        node("book_search").performClick()
        val chinese = compose.activity.resources.configuration.locales[0].language == "zh"
        node("book_query").performTextInput(if (chinese) "车铃" else "bicycle")
        node("result_0").performClick()
        node("leaf_17").assertExists()
        node("clear_hit").performClick()
        compose.activityRule.scenario.recreate()
        node("leaf_17").assertExists()
        menu()
        node("panel_MARKS").performClick()
        node("mark_0").performClick()
        node("leaf_0").assertExists()
        menu()
        node("toggle_mark").assertIsOn()
        node("panel_STYLE").performClick()
        node("papers").performScrollToNode(hasTestTag("paper_HILLS"))
        node("paper_HILLS").performClick()
        node("paper_HILLS").assertIsSelected()
        node("reset_layout").performClick()
        node("papers").performScrollToNode(hasTestTag("paper_CREAM"))
        node("paper_CREAM").assertIsSelected()
        androidx.test.espresso.Espresso.pressBack()
        compose.waitForIdle()
        node("panel_TURN").performClick()
        node("mode_SCROLL").performClick()
        node("book_content").assert(hasScrollAction())
        menu()
        node("panel_TURN").performClick()
        node("mode_CURL").performClick()
        node("leaf_0").assertExists()
        menu()
        node("reader_back").performClick()
        node("shelf").assertExists()
        node("reading_articles").performClick()
        node("articles").assertExists()
    }
}
