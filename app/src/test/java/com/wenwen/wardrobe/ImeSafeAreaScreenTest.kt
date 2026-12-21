package com.wenwen.wardrobe

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.github.takahirom.roborazzi.captureRoboImage
import com.wenwen.wardrobe.ui.flowedit.EditItemScreen
import com.wenwen.wardrobe.ui.flowedit.EditUiState
import com.wenwen.wardrobe.ui.flowedit.EditableItem
import com.wenwen.wardrobe.ui.flowimport.PendingConfirmScreen
import com.wenwen.wardrobe.ui.flowimport.demoPendingState
import com.wenwen.wardrobe.ui.flowselector.ItemSelectorScreen
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.navigation.WenwenShell
import com.wenwen.wardrobe.ui.settingsdetail.AboutSettingsScreen
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.wardrobe.WardrobeScreen
import com.wenwen.wardrobe.ui.wardrobe.WardrobeUiState
import com.wenwen.wardrobe.ui.wardrobe.demoWardrobeEntries
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 输入页键盘避让行为（Issue #193）：361x800 注入模拟 ime/nav inset，
 * 断言主按钮与输入框落在键盘上方。模拟 inset 不冒充系统软键盘截图；
 * 证据图设 IME_EVIDENCE_DIR 后本地录制，CI 不设变量只跑断言。
 * 视口高 800dp，模拟键盘高 300dp，键盘顶边在 y=500。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class ImeSafeAreaScreenTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun dispatchInsets(imeBottomPx: Int, navBottomPx: Int = 24) {
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, imeBottomPx))
            .setInsets(
                WindowInsetsCompat.Type.navigationBars(),
                Insets.of(0, 0, 0, navBottomPx),
            )
            .setVisible(WindowInsetsCompat.Type.ime(), imeBottomPx > 0)
            .build()
        composeRule.runOnUiThread {
            ViewCompat.dispatchApplyWindowInsets(
                composeRule.activity.window.decorView,
                insets,
            )
        }
        composeRule.waitForIdle()
    }

    private fun captureEvidence(name: String) {
        val dir = System.getenv("IME_EVIDENCE_DIR") ?: return
        File(dir).mkdirs()
        composeRule.onRoot().captureRoboImage(filePath = "$dir/$name.png")
    }

    private fun assertAboveKeyboard(description: String) {
        val node = composeRule.onNodeWithContentDescription(description)
            .assertIsDisplayed()
            .fetchSemanticsNode()
        assertTrue(
            "$description 底边 ${node.boundsInRoot.bottom} 应在键盘顶边 500 上方",
            node.boundsInRoot.bottom <= 500f,
        )
    }

    private fun editContent(darkTheme: Boolean) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                EditItemScreen(
                    onBack = {},
                    initialState = EditUiState.Content(
                        item = EditableItem(
                            id = "demo-20",
                            name = "米白针织开衫",
                            categoryLabel = "上衣",
                            seasonLabel = "春秋",
                        ),
                    ),
                )
            }
        }
    }

    @Test fun editKeyboardOpenKeepsPrimaryButtonVisibleLight() {
        editContent(darkTheme = false)
        dispatchInsets(imeBottomPx = 0)
        captureEvidence("ime-edit-closed-light")
        dispatchInsets(imeBottomPx = 300)
        assertAboveKeyboard("完成")
        composeRule.onNodeWithContentDescription("单品名称")
            .performScrollTo().assertIsDisplayed()
        captureEvidence("ime-edit-open-light")
        // 收起后回到迁移前几何：按钮底边 800-导航栏24-占用16-按钮下留白32=728
        dispatchInsets(imeBottomPx = 0)
        val bottom = composeRule.onNodeWithContentDescription("完成")
            .fetchSemanticsNode().boundsInRoot.bottom
        assertTrue("收起后完成钮底边应为 728，实际 $bottom", bottom == 728f)
    }

    @Test fun editKeyboardOpenKeepsPrimaryButtonVisibleDark() {
        editContent(darkTheme = true)
        dispatchInsets(imeBottomPx = 0)
        captureEvidence("ime-edit-closed-dark")
        dispatchInsets(imeBottomPx = 300)
        assertAboveKeyboard("完成")
        captureEvidence("ime-edit-open-dark")
    }

    @Test fun editKeyboardOpenWithLargerFontKeepsButtonVisible() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale = 1.3f),
            ) {
                WenwenWardrobeTheme(darkTheme = false) {
                    EditItemScreen(
                        onBack = {},
                        initialState = EditUiState.Content(
                            item = EditableItem(
                                id = "demo-20",
                                name = "米白针织开衫",
                                categoryLabel = "上衣",
                                seasonLabel = "春秋",
                            ),
                        ),
                    )
                }
            }
        }
        dispatchInsets(imeBottomPx = 300)
        assertAboveKeyboard("完成")
    }

    @Test fun pendingKeyboardOpenKeepsConfirmVisible() {
        pendingContent(darkTheme = false)
        captureEvidence("ime-pending-open-light")
    }

    @Test fun pendingKeyboardOpenKeepsConfirmVisibleDark() {
        pendingContent(darkTheme = true)
        captureEvidence("ime-pending-open-dark")
    }

    private fun pendingContent(darkTheme: Boolean) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                PendingConfirmScreen(onBack = {}, initialState = demoPendingState)
            }
        }
        composeRule.onNodeWithContentDescription("米白针织开衫，上衣 · 针织衫，春秋 · 米棕 · 温柔/休闲，点开核对")
            .performClick()
        dispatchInsets(imeBottomPx = 300)
        val confirm = listOf("确认入库，下一件", "确认入库").firstOrNull { text ->
            runCatching {
                composeRule.onNodeWithContentDescription(text).fetchSemanticsNode()
            }.isSuccess
        }
        assertTrue("待确认主按钮应存在", confirm != null)
        assertAboveKeyboard(confirm!!)
    }

    @Test fun selectorKeyboardOpenKeepsPrimaryButtonVisible() {
        selectorContent(darkTheme = false)
        captureEvidence("ime-selector-open-light")
    }

    @Test fun selectorKeyboardOpenKeepsPrimaryButtonVisibleDark() {
        selectorContent(darkTheme = true)
        captureEvidence("ime-selector-open-dark")
    }

    private fun selectorContent(darkTheme: Boolean) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                ItemSelectorScreen(onBack = {}, isDemo = true)
            }
        }
        dispatchInsets(imeBottomPx = 300)
        assertAboveKeyboard("就换这件")
    }

    @Test fun wardrobeKeyboardOpenKeepsSearchVisible() {
        wardrobeContent(darkTheme = false)
        captureEvidence("ime-wardrobe-closed-light")
        dispatchInsets(imeBottomPx = 300)
        assertSearchAboveKeyboard()
        captureEvidence("ime-wardrobe-open-light")
    }

    @Test fun wardrobeKeyboardOpenKeepsSearchVisibleDark() {
        wardrobeContent(darkTheme = true)
        captureEvidence("ime-wardrobe-closed-dark")
        dispatchInsets(imeBottomPx = 300)
        assertSearchAboveKeyboard()
        captureEvidence("ime-wardrobe-open-dark")
    }

    private fun assertSearchAboveKeyboard() {
        val node = composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .assertIsDisplayed()
            .fetchSemanticsNode()
        assertTrue(
            "搜索框底边 ${node.boundsInRoot.bottom} 应在键盘顶边 500 上方",
            node.boundsInRoot.bottom <= 500f,
        )
    }

    private fun wardrobeContent(darkTheme: Boolean) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                WenwenShell(
                    showsBottomBar = true,
                    selectedTab = WenwenRoute.Wardrobe,
                    onSelectTab = {},
                ) {
                    WardrobeScreen(
                        onNavigate = {},
                        state = WardrobeUiState.Content(demoWardrobeEntries),
                        isDemo = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        dispatchInsets(imeBottomPx = 0)
    }

    @Test fun aboutFeedbackKeyboardOpenKeepsSendVisible() {
        aboutContent(darkTheme = false)
        captureEvidence("ime-about-open-light")
    }

    @Test fun aboutFeedbackKeyboardOpenKeepsSendVisibleDark() {
        aboutContent(darkTheme = true)
        captureEvidence("ime-about-open-dark")
    }

    private fun aboutContent(darkTheme: Boolean) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                AboutSettingsScreen(onBack = {})
            }
        }
        composeRule.onNodeWithText("反馈").performClick()
        composeRule.onNodeWithContentDescription("反馈内容").assertIsDisplayed()
        dispatchInsets(imeBottomPx = 300)
        val send = composeRule.onNodeWithText("发送反馈")
            .assertIsDisplayed()
            .fetchSemanticsNode()
        assertTrue(
            "发送反馈底边 ${send.boundsInRoot.bottom} 应在键盘顶边 500 上方",
            send.boundsInRoot.bottom <= 500f,
        )
    }
}
