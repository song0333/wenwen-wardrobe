package com.wenwen.wardrobe
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.ui.share.ShareScreen
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class ShareScreenTest {
    @get:Rule val composeRule = createComposeRule()
    @Test fun shareCopyFeedback() {
        composeRule.setContent { WenwenWardrobeTheme(false) { ShareScreen({}, {}) } }
        composeRule.onNodeWithText("驼色大衣配奶白针织，温柔又利落。").assertExists()
        composeRule.onNodeWithContentDescription("复制文案").performClick()
        composeRule.onNodeWithText("文案已复制").assertExists()
    }
    @Test fun shareSaveSuccessFeedback() {
        composeRule.setContent {
            WenwenWardrobeTheme(false) { ShareScreen({}, {}, saveShareImage = { true }) }
        }
        composeRule.onNodeWithContentDescription("保存图片").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("已保存到相册").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("已保存到相册").assertExists()
    }
    @Test fun shareSaveFailureFeedback() {
        composeRule.setContent {
            WenwenWardrobeTheme(false) { ShareScreen({}, {}, saveShareImage = { false }) }
        }
        composeRule.onNodeWithContentDescription("保存图片").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("保存失败，请重试").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("保存失败，请重试").assertExists()
    }
    @Test fun shareSaveExceptionRecovers() {
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                ShareScreen({}, {}, saveShareImage = { throw IllegalStateException("boom") })
            }
        }
        composeRule.onNodeWithContentDescription("保存图片").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("保存失败，请重试").fetchSemanticsNodes().isNotEmpty()
        }
        // 异常后按钮恢复可点，不卡在保存中
        composeRule.onNodeWithText("保存图片").assertExists()
    }
    @Test fun shareSaveIgnoresRepeatClicks() {
        val calls = java.util.concurrent.atomic.AtomicInteger(0)
        val gate = kotlinx.coroutines.CompletableDeferred<Boolean>()
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                ShareScreen({}, {}, saveShareImage = { calls.incrementAndGet(); gate.await() })
            }
        }
        composeRule.onNodeWithContentDescription("保存图片").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("保存中…").fetchSemanticsNodes().isNotEmpty()
        }
        // 保存中按钮禁用且无障碍描述变"正在保存图片"，重复点击无从触发
        composeRule.onNodeWithContentDescription("正在保存图片")
            .assertIsNotEnabled()
        gate.complete(true)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("已保存到相册").fetchSemanticsNodes().isNotEmpty()
        }
        org.junit.Assert.assertEquals(1, calls.get())
    }

    @Test fun shareMoreMenuSharesToOtherApp() {
        var shared = false
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                ShareScreen({}, {}, shareToOtherApp = { shared = true; true })
            }
        }
        composeRule.onNodeWithContentDescription("更多").performClick()
        composeRule.onNodeWithContentDescription("分享到其他应用").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("已打开分享").fetchSemanticsNodes().isNotEmpty()
        }
        org.junit.Assert.assertTrue(shared)
    }
    @Test fun shareMoreMenuFailureFeedback() {
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                ShareScreen({}, {}, shareToOtherApp = { false })
            }
        }
        composeRule.onNodeWithContentDescription("更多").performClick()
        composeRule.onNodeWithContentDescription("分享到其他应用").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("分享失败，请重试").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("分享失败，请重试").assertExists()
    }
}
