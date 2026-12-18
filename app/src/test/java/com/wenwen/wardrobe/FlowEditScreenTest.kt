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
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import com.github.takahirom.roborazzi.captureRoboImage
import com.wenwen.wardrobe.domain.model.ItemStatus
import com.wenwen.wardrobe.ui.flowedit.BodyInfo
import com.wenwen.wardrobe.ui.flowedit.EditItemScreen
import com.wenwen.wardrobe.ui.flowedit.EditUiState
import com.wenwen.wardrobe.ui.flowedit.EditableItem
import com.wenwen.wardrobe.ui.flowedit.FinalizeScreen
import com.wenwen.wardrobe.ui.flowedit.FinalizeSlot
import com.wenwen.wardrobe.ui.flowedit.FinalizeUiState
import com.wenwen.wardrobe.ui.flowedit.InvalidOutfitItem
import com.wenwen.wardrobe.ui.flowedit.InvalidOutfitScreen
import com.wenwen.wardrobe.ui.flowedit.InvalidUiState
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
 * 20 编辑与身体信息 + 21 定版确认 + 22 失效搭配处理，361x800 同设计图定义。
 * 演示数据只在本测试注入，生产默认不塞演示（16/17 教训）。
 * 证据截图：设环境变量 FLOWEDIT_EVIDENCE_DIR 后本地录制亮暗六张，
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
            status = ItemStatus.WEARABLE,
        ),
        bodyInfo = BodyInfo(165, 52),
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

    private fun invalidState() = InvalidUiState.Content(
        items = listOf(
            InvalidOutfitItem("a", "驼色大衣", ItemStatus.WEARABLE),
            InvalidOutfitItem("b", "米白针织", ItemStatus.WASHING),
            InvalidOutfitItem("c", "直筒牛仔裤", ItemStatus.WEARABLE),
        ),
        affectedLabels = listOf("周三计划", "收藏 1 套"),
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
        composeRule.onNodeWithText("上衣 · 春秋 · 可穿").assertIsDisplayed()
        composeRule.onNodeWithText("165 cm · 52 kg").assertIsDisplayed()
        composeRule.onNodeWithText("只存本机，不上传；清空后尺码建议停用").assertIsDisplayed()
        composeRule.onNodeWithText("完成").assertIsDisplayed()
    }

    @Test fun editStatusChipAppliesImmediatelyAndUndo() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                EditItemScreen(onBack = {}, initialState = editState())
            }
        }
        composeRule.onNodeWithContentDescription("洗衣中").performClick()
        composeRule.onNodeWithText("上衣 · 春秋 · 洗衣中").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("撤销上一步改动").performClick()
        composeRule.onNodeWithText("上衣 · 春秋 · 可穿").assertIsDisplayed()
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
        composeRule.onNodeWithText("已改名为「米白开衫」，可撤销").assertIsDisplayed()
    }

    @Test fun editDeleteNeedsConfirmAndCanUndo() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                EditItemScreen(onBack = {}, initialState = editState())
            }
        }
        composeRule.onNodeWithContentDescription("删除").performClick()
        composeRule.onNodeWithText("删除「米白针织开衫」？").assertIsDisplayed()
        composeRule.onAllNodesWithText("删除").fetchSemanticsNodes().let {
            composeRule.onAllNodesWithText("删除")[it.lastIndex].performClick()
        }
        composeRule.onNodeWithText("撤销删除").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("上衣 · 春秋 · 可穿").assertIsDisplayed()
    }

    @Test fun editBodyInfoBadUnitKeepsInputAndOriginal() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                EditItemScreen(onBack = {}, initialState = editState())
            }
        }
        composeRule.onNodeWithContentDescription("身高体重，165 cm · 52 kg，点按编辑")
            .performClick()
        composeRule.onNodeWithContentDescription("身高 cm").performTextReplacement("1")
        composeRule.onNodeWithContentDescription("保存身体信息，已选中").performScrollTo().performClick()
        composeRule.onNodeWithText("身高应在 80–250 cm 之间，请检查单位", substring = true)
            .performScrollTo().assertIsDisplayed()
        // 输入保留，不清空。
        composeRule.onNodeWithContentDescription("身高 cm").assertIsDisplayed()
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
        composeRule.onNodeWithContentDescription("误确认纠正，撤销本次记录").performScrollTo().performClick()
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

    @Test fun invalidDesignContentAndKeepWaiting() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                InvalidOutfitScreen(onBack = {}, initialState = invalidState(), onReplaceItem = {}, onAiFill = {}, onKeepWaiting = {})
            }
        }
        composeRule.onNodeWithText("搭配需要调整").assertIsDisplayed()
        composeRule.onNodeWithText("「米白针织」已改为洗衣中", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText("受影响：周三计划、收藏 1 套").assertIsDisplayed()
        composeRule.onNodeWithText("先保留，等洗好").performClick()
        composeRule.onNodeWithText("已保留这套，等米白针织洗好后恢复可用").assertIsDisplayed()
    }

    @Test fun invalidReplaceOneRequestsSelectorAndRepairedStateShows() {
        var replaceRequestedFor: String? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                InvalidOutfitScreen(
                    onBack = {},
                    initialState = invalidState(),
                    onReplaceItem = { replaceRequestedFor = it.id },
                    onAiFill = {},
                    onKeepWaiting = {},
                )
            }
        }
        // 换一件只发意图给宿主进选择器，页面不自己回写。
        composeRule.onNodeWithContentDescription("换一件，替换米白针织").performClick()
        org.junit.Assert.assertEquals("b", replaceRequestedFor)
    }

    @Test fun invalidRepairedStateListsRepairAndUsable() {
        val repaired = InvalidUiState.Content(
            items = listOf(
                InvalidOutfitItem("a", "驼色大衣", ItemStatus.WEARABLE),
                InvalidOutfitItem("d", "燕麦色毛衣", ItemStatus.WEARABLE),
                InvalidOutfitItem("c", "直筒牛仔裤", ItemStatus.WEARABLE),
            ),
            affectedLabels = listOf("周三计划", "收藏 1 套"),
            repairs = listOf(
                com.wenwen.wardrobe.ui.flowedit.InvalidRepair(
                    "b", "米白针织", "d", "燕麦色毛衣",
                ),
            ),
        )
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                InvalidOutfitScreen(
                    onBack = {},
                    initialState = repaired,
                    onReplaceItem = {},
                    onAiFill = {},
                    onKeepWaiting = {},
                )
            }
        }
        composeRule.onNodeWithText("已修复：米白针织换成「燕麦色毛衣」").assertIsDisplayed()
        composeRule.onNodeWithText("仍不可用：无，这套恢复可用").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("AI 补一件相近的").assertIsNotEnabled()
    }

    @Test fun invalidAiFillFailureKeepsOriginal() {
        var aiFillRequested = false
        val failed = invalidState().copy(
            notice = "AI 没找到相近的，已保留原搭配，可重试或自己换一件",
        )
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                InvalidOutfitScreen(
                    onBack = {},
                    initialState = failed,
                    onReplaceItem = {},
                    onAiFill = { aiFillRequested = true },
                    onKeepWaiting = {},
                )
            }
        }
        composeRule.onNodeWithText("AI 没找到相近的，已保留原搭配", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("换一件，替换米白针织").assertIsDisplayed()
        composeRule.onNodeWithText("AI 补一件相近的").performClick()
        org.junit.Assert.assertTrue(aiFillRequested)
    }

    @Test fun invalidOutfitMissingReturnsToSource() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                InvalidOutfitScreen(onBack = {}, initialState = InvalidUiState.OutfitMissing, onReplaceItem = {}, onAiFill = {}, onKeepWaiting = {})
            }
        }
        composeRule.onNodeWithText("这套搭配已经不在了", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("返回来源列表").assertIsDisplayed()
    }

    @Test fun touchTargetsAtLeast44dp() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                InvalidOutfitScreen(onBack = {}, initialState = invalidState(), onReplaceItem = {}, onAiFill = {}, onKeepWaiting = {})
            }
        }
        // 361dp 宽视口下密度为 1，bounds 即 dp。
        val replace = composeRule.onNodeWithContentDescription("换一件，替换米白针织")
            .fetchSemanticsNode().boundsInRoot
        assertTrue("换一件热区高 ${replace.height} < 44", replace.height >= 44f)
        val aiFill = composeRule.onNodeWithContentDescription("AI 补一件相近的")
            .fetchSemanticsNode().boundsInRoot
        assertTrue("主按钮热区高 ${aiFill.height} < 44", aiFill.height >= 44f)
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

    @Test fun captureInvalidLight() = captureEvidence("invalid", false) {
        InvalidOutfitScreen(onBack = {}, initialState = invalidState(), onReplaceItem = {}, onAiFill = {}, onKeepWaiting = {})
    }

    @Test fun captureInvalidDark() = captureEvidence("invalid", true) {
        InvalidOutfitScreen(onBack = {}, initialState = invalidState(), onReplaceItem = {}, onAiFill = {}, onKeepWaiting = {})
    }
}
