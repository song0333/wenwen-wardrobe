package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import com.github.takahirom.roborazzi.captureRoboImage
import com.wenwen.wardrobe.ui.flowedit.EditItemScreen
import com.wenwen.wardrobe.ui.flowedit.EditUiState
import com.wenwen.wardrobe.ui.flowedit.EditableItem
import com.wenwen.wardrobe.ui.flowedit.FinalizeScreen
import com.wenwen.wardrobe.ui.flowedit.FinalizeSlot
import com.wenwen.wardrobe.ui.flowedit.FinalizeUiState
import com.wenwen.wardrobe.ui.flowedit.TryOnState
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 20 编辑 + 21 定版确认，361x800 同设计图定义。状态、身体信息与失效页已删。
 * 演示数据只在本测试注入，生产默认不塞演示（16/17 教训）。
 * 证据截图：设环境变量 FLOWEDIT_EVIDENCE_DIR 后本地录制亮暗四张，
 * CI 不设该变量自动跳过，不改 ScreenshotTest 共享热点。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class FlowEditScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private fun editState() = EditUiState.Content(
        item = EditableItem(
            id = "demo-20",
            name = "米白针织开衫",
            categoryLabel = "上衣",
            seasonLabel = "春秋",
        ),
    )

    private fun finalizeState(tryOn: TryOnState = TryOnState.Ready) = FinalizeUiState.Content(
        slots = listOf(
            FinalizeSlot("外套", "驼色大衣", checked = true),
            FinalizeSlot("上衣", "米白针织", checked = true),
            FinalizeSlot("下装", "直筒牛仔裤", checked = true),
            FinalizeSlot("鞋", "白色运动鞋", checked = true),
        ),
        aiReason = "驼色大衣配米白针织，温柔利落。",
        tryOn = tryOn,
    )

    // ------------------------------------------------------------ 20 编辑

    @Test fun editDesignContentLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                EditItemScreen(onBack = {}, initialState = editState())
            }
        }
        composeRule.onNodeWithText("编辑单品").assertIsDisplayed()
        composeRule.onNodeWithText("改动即时生效，可撤销").assertIsDisplayed()
        composeRule.onNodeWithText("上衣 · 春秋").assertIsDisplayed()
        composeRule.onNodeWithText("165 cm · 52 kg").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("洗衣中").assertDoesNotExist()
        composeRule.onNodeWithText("完成").assertIsDisplayed()
    }

    @Test fun editRenameViaFieldAndBlankKeepsOriginal() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                EditItemScreen(onBack = {}, initialState = editState())
            }
        }
        composeRule.onNodeWithContentDescription("单品名称")
            .performTextReplacement("米白开衫")
        composeRule.onNodeWithContentDescription("单品名称").performImeAction()
        // 顶部浮层胶囊不占布局，无需滚动即可见（#547）。
        composeRule.onNodeWithText("已改名为「米白开衫」，可撤销")
            .assertIsDisplayed()
    }

    @Test fun editDeleteNeedsConfirmAndCanUndo() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                EditItemScreen(onBack = {}, initialState = editState())
            }
        }
        composeRule.onNodeWithContentDescription("更多").performClick()
        composeRule.onNodeWithText("删除单品").performClick()
        composeRule.onNodeWithText("删除「米白针织开衫」？").assertIsDisplayed()
        composeRule.onAllNodesWithText("删除").fetchSemanticsNodes().let {
            composeRule.onAllNodesWithText("删除")[it.lastIndex].performClick()
        }
        composeRule.onNodeWithContentDescription("撤销删除")
            .assertIsDisplayed().performClick()
        composeRule.onNodeWithText("上衣 · 春秋").assertIsDisplayed()
    }

    @Test fun editMissingItemOffersReturn() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                EditItemScreen(onBack = {}, initialState = EditUiState.Missing)
            }
        }
        composeRule.onNodeWithText("这件单品已经不在衣橱里了", substring = true)
            .assertIsDisplayed()
    }

    // ------------------------------------------------------------ 21 定版

    @Test fun finalizeDesignContentAndConfirm() {
        var confirmed = false
        var corrected = false
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                FinalizeScreen(
                    onBack = {},
                    initialState = finalizeState(),
                    onConfirmed = { confirmed = true; true },
                    onConfirmationCorrected = { corrected = true; true },
                )
            }
        }
        composeRule.onNodeWithText("定版确认").assertIsDisplayed()
        composeRule.onNodeWithText("驼色大衣配米白针织，温柔利落。").assertIsDisplayed()
        composeRule.onNodeWithText("直筒牛仔裤").assertIsDisplayed()
        composeRule.onNodeWithText("就穿这套").performClick()
        assertTrue(confirmed)
        composeRule.onNodeWithText("已记入记录").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("误确认纠正，撤销本次记录")
            .performScrollTo()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        assertTrue(corrected)
        composeRule.onNodeWithText("就穿这套").assertIsDisplayed()
    }

    @Test fun finalizeUncheckedSlotBlocksConfirm() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                FinalizeScreen(onBack = {}, initialState = finalizeState(), onConfirmed = { true }, onConfirmationCorrected = { true })
            }
        }
        composeRule.onNodeWithContentDescription("上衣 米白针织，已核对").performClick()
        composeRule.onNodeWithText("就穿这套").performClick()
        composeRule.onNodeWithText("还有部位没核对，核对完再定版").assertIsDisplayed()
    }

    @Test fun finalizeTryOnFailureKeepsFlatLayAndRetry() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                FinalizeScreen(
                    onBack = {},
                    initialState = finalizeState(TryOnState.Failed("生成服务无响应")),
                    onConfirmed = { true },
                    onConfirmationCorrected = { true },
                    // 重试只在生成服务真接通时出现（Issue #233）。
                    tryOnGenerator = { kotlinx.coroutines.delay(60_000); true },
                )
            }
        }
        composeRule.onNodeWithContentDescription("重试生成").assertIsDisplayed()
            .performClick()
        composeRule.onNodeWithText("正在生成上身预览，先看平铺也可以定版").assertIsDisplayed()
        // 试穿生成中不挡定版。
        composeRule.onNodeWithText("就穿这套").performClick()
        composeRule.onNodeWithText("已记入记录").assertIsDisplayed()
    }

    @Test fun finalizeEmptyOffersBackToMatch() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                FinalizeScreen(onBack = {}, initialState = FinalizeUiState.Empty, onConfirmed = { true }, onConfirmationCorrected = { true })
            }
        }
        composeRule.onNodeWithText("还没有可定版的搭配", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("回搭配").assertIsDisplayed()
    }

    // ------------------------------------------------------------ 22 失效

    @Test fun touchTargetsAtLeast44dp() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                FinalizeScreen(onBack = {}, initialState = finalizeState(), onConfirmed = { true }, onConfirmationCorrected = { true })
            }
        }
        // 361dp 宽视口下密度为 1，bounds 即 dp。
        val confirm = composeRule.onNodeWithContentDescription("就穿这套")
            .fetchSemanticsNode().boundsInRoot
        assertTrue("主按钮热区高 ${confirm.height} < 44", confirm.height >= 44f)
    }

    @Test fun finalizeChecklistRowsPartitionedNoOverlap() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                FinalizeScreen(onBack = {}, initialState = finalizeState(), onConfirmed = { true }, onConfirmationCorrected = { true })
            }
        }
        // 整行分区命中：行高 28 与行距相等，相邻行不重叠，宽满行。
        val first = composeRule.onNodeWithContentDescription("外套 驼色大衣，已核对")
            .fetchSemanticsNode().boundsInRoot
        val second = composeRule.onNodeWithContentDescription("上衣 米白针织，已核对")
            .fetchSemanticsNode().boundsInRoot
        assertTrue("清单行宽 ${first.width} 应满行", first.width >= 300f)
        assertTrue(
            "相邻清单行重叠：first.bottom=${first.bottom} second.top=${second.top}",
            first.bottom <= second.top + 0.5f,
        )
        assertTrue("清单行高 ${first.height} 应为 28", kotlin.math.abs(first.height - 28f) <= 0.5f)
    }

    @Test fun finalizeChecklistOverflowHotzoneTogglesEdgeRows() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                FinalizeScreen(onBack = {}, initialState = finalizeState(), onConfirmed = { true }, onConfirmationCorrected = { true })
            }
        }
        // 首行 44dp 热区上溢出 8dp：点行上方 4dp 仍命中首行。
        val first = composeRule.onNodeWithContentDescription("外套 驼色大衣，已核对")
            .fetchSemanticsNode().boundsInRoot
        composeRule.onRoot().performTouchInput {
            click(Offset(first.center.x, first.top - 4f))
        }
        composeRule.onNodeWithContentDescription("外套 驼色大衣，未核对").assertIsDisplayed()
        // 末行下溢出 8dp：点行下方 4dp 命中末行。
        val last = composeRule.onNodeWithContentDescription("鞋 白色运动鞋，已核对")
            .fetchSemanticsNode().boundsInRoot
        composeRule.onRoot().performTouchInput {
            click(Offset(last.center.x, last.bottom + 4f))
        }
        composeRule.onNodeWithContentDescription("鞋 白色运动鞋，未核对").assertIsDisplayed()
    }

    @Test fun largeFontKeepsPrimaryButtonVisible() {
        composeRule.setContent {
            val density = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(density.density, fontScale = 1.3f),
            ) {
                WenwenWardrobeTheme(darkTheme = false) {
                    FinalizeScreen(onBack = {}, initialState = finalizeState(), onConfirmed = { true }, onConfirmationCorrected = { true })
                }
            }
        }
        composeRule.onNodeWithText("就穿这套").assertIsDisplayed()
        composeRule.onNodeWithText("再换一套").assertIsDisplayed()
    }

    // ------------------------------------------------------------ 证据录制

    private fun captureEvidence(
        name: String,
        dark: Boolean,
        page: @androidx.compose.runtime.Composable () -> Unit,
    ) {
        val dir = System.getenv("FLOWEDIT_EVIDENCE_DIR")
        assumeTrue("未设 FLOWEDIT_EVIDENCE_DIR，跳过证据录制", !dir.isNullOrBlank())
        val outDir = File(dir!!).apply { mkdirs() }
        composeRule.setContent { WenwenWardrobeTheme(darkTheme = dark) { page() } }
        composeRule.onRoot().captureRoboImage(
            filePath = File(
                outDir,
                "flow-edit-$name-${if (dark) "dark" else "light"}.png",
            ).absolutePath,
        )
    }

    @Test fun captureEditLight() = captureEvidence("edit", false) {
        EditItemScreen(onBack = {}, initialState = editState())
    }

    @Test fun captureEditDark() = captureEvidence("edit", true) {
        EditItemScreen(onBack = {}, initialState = editState())
    }

    @Test fun captureFinalizeLight() = captureEvidence("finalize", false) {
        FinalizeScreen(onBack = {}, initialState = finalizeState(), onConfirmed = { true }, onConfirmationCorrected = { true })
    }

    @Test fun captureFinalizeDark() = captureEvidence("finalize", true) {
        FinalizeScreen(onBack = {}, initialState = finalizeState(), onConfirmed = { true }, onConfirmationCorrected = { true })
    }

}
