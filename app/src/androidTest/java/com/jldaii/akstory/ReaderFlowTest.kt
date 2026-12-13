package com.jldaii.akstory

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.view.WindowCompat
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

    /** 读取实际窗口标记，确保状态栏图标在切换纸张后立即反转，无需退出阅读器。 */
    private fun assertPaperBars(dark: Boolean) {
        compose.waitUntil("Status bar on paper (dark=$dark)", 5_000) {
            compose.runOnIdle {
                val window = compose.activity.window
                WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars == !dark
            }
        }
    }

    /** 通过显示名称找到刚刚持久化的分组，不假定数据库自增编号从一开始。 */
    private fun folder(name: String): SemanticsNodeInteraction {
        compose.waitUntil(8_000) { compose.onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithText(name)
    }

    /** 在阅读页依次验证新建并移入、返回根目录和再次移入，始终保留当前页和书签。 */
    private fun organizeWhileReading() {
        node("reader_move").performClick()
        node("move_new").performClick()
        node("folder_name").performTextInput("Travel")
        node("confirm_folder").performClick()
        node("reader_move").performClick()
        folder("Travel").assertIsNotEnabled()
        node("move_root").performClick()
        node("reader_move").performClick()
        node("move_root").assertIsNotEnabled()
        folder("Travel").performClick()
        node("leaf_0").assertExists()
        node("toggle_mark").assertIsOn()
    }

    /** 书架可多选移动、重命名和解散文件夹，移出最后一本书后原文件夹仍然存在。 */
    private fun organizeFromShelf() {
        folder("Travel").performClick()
        node("select_books").performClick()
        node("select_all").performClick()
        node("move_selected").performClick()
        node("move_new").performClick()
        node("folder_name").performTextInput("travel")
        node("confirm_folder").assertIsNotEnabled()
        node("folder_name").performTextReplacement("Stories")
        node("confirm_folder").performClick()
        node("folder_back").performClick()
        folder("Travel").assertExists()
        val tag = folder("Stories").fetchSemanticsNode().config[SemanticsProperties.TestTag]
        node("more_" + tag).performClick()
        node("edit_" + tag).performClick()
        node("folder_name").performTextReplacement("Island stories")
        node("confirm_folder").performClick()
        folder("Island stories").assertExists()
        node("more_" + tag).performClick()
        node("delete_" + tag).performClick()
        node("confirm_dissolve").performClick()
        node("select_books").assertExists()
        compose.onNodeWithText("Island stories").assertDoesNotExist()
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
        node("papers").performScrollToNode(hasTestTag("paper_DARK"))
        node("paper_DARK").performClick()
        node("paper_DARK").assertIsSelected()
        assertPaperBars(dark = true)
        node("papers").performScrollToNode(hasTestTag("paper_HILLS"))
        node("paper_HILLS").performClick()
        node("paper_HILLS").assertIsSelected()
        assertPaperBars(dark = false)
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
        organizeWhileReading()
        node("reader_back").performClick()
        node("shelf").assertExists()
        organizeFromShelf()
        node("reading_articles").performClick()
        node("articles").assertExists()
    }
}
