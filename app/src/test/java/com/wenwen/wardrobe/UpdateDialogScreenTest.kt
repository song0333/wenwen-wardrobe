package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.onNodeWithContentDescription
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.update.UpdateDialog
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 升级弹窗（Issue #157）：标题是版本号，正文是升级详情，
 * 立即更新与稍后两个按钮各自回调。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class UpdateDialogScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun titleIsVersionAndNotesAndButtonsWork() {
        var action = ""
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                UpdateDialog(
                    versionName = "0.1.0-test.21",
                    channelLabel = "测试版",
                    releaseNotes = "多了什么：\n- 打开 App 有新版会弹窗。",
                    onUpdateNow = { action = "update" },
                    onLater = { action = "later" },
                )
            }
        }
        composeRule.onNodeWithText("v0.1.0-test.21").assertIsDisplayed()
        composeRule.onNodeWithText("多了什么：").assertIsDisplayed()
        composeRule.onNodeWithText("- 打开 App 有新版会弹窗。").assertIsDisplayed()
        composeRule.onNodeWithText("稍后").assertIsDisplayed().performClick()
        assertEquals("later", action)
        composeRule.onNodeWithText("立即更新").assertIsDisplayed().performClick()
        assertEquals("update", action)
    }

    @Test
    fun blankNotesShowFallbackText() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                UpdateDialog(
                    versionName = "0.1.0",
                    channelLabel = "稳定版",
                    releaseNotes = "  ",
                    onUpdateNow = {},
                    onLater = {},
                )
            }
        }
        composeRule.onNodeWithText("v0.1.0").assertIsDisplayed()
        composeRule.onNodeWithText("这次更新没有附说明，更新后可以在设置页查看。")
            .assertIsDisplayed()
    }

    @Test
    fun longNotesScrollContainerReachesEnd() {
        // Issue #230：长日志正文独立滚动容器，可滑到底看全文末尾
        val notes = (1..40).joinToString("\n") { "- 第 $it 条变化说明，内容足够长。" } +
            "\n- 最后一行日志"
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                UpdateDialog(
                    versionName = "0.1.0-test.24",
                    channelLabel = "测试版",
                    releaseNotes = notes,
                    onUpdateNow = {},
                    onLater = {},
                )
            }
        }
        val container = composeRule
            .onNodeWithContentDescription("升级详情，可上下滑动看全文")
            .assertIsDisplayed()
        repeat(6) {
            container.performTouchInput { swipeUp() }
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithText("- 最后一行日志").assertIsDisplayed()
        composeRule.onNodeWithText("立即更新").assertIsDisplayed()
    }
}
