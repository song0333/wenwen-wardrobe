package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.ui.flowimport.BatchConfirmResult
import com.wenwen.wardrobe.ui.flowimport.PendingConfirmController
import com.wenwen.wardrobe.ui.flowimport.PendingConfirmScreen
import com.wenwen.wardrobe.ui.flowimport.PendingField
import com.wenwen.wardrobe.ui.flowimport.PendingItem
import com.wenwen.wardrobe.ui.flowimport.PendingUiState
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Issue #565 批量导入确认跳过件明示：混合批次只入库 ready 件，
 * 结果四类常驻明示，跳过与失败件给「先核对这 N 件」逐件入口，
 * ready gate 不放宽。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class BatchSkip565Test {
    @get:Rule val composeRule = createComposeRule()

    private fun item(
        id: String,
        category: Category? = Category.TOP,
        uncertain: Set<PendingField> = emptySet(),
    ) = PendingItem(
        id = id,
        name = "单品$id",
        aiLine = id,
        confidencePercent = 90,
        categoryLabel = if (category == null) "请选择品类" else "上衣",
        category = category,
        seasons = setOf(Season.SPRING),
        uncertainFields = uncertain,
    )

    private fun mixedItems() = listOf(
        item("ready-ok"),
        item("missing", category = null),
        item("unverified", uncertain = setOf(PendingField.SEASON)),
        item("ready-fail"),
    )

    @Test fun controllerSkippedIdsKeepQueueOrderAndScope() {
        val controller = PendingConfirmController(mixedItems())
        assertEquals(listOf("missing", "unverified"), controller.batchSkippedIds())
        assertEquals(
            listOf("unverified"),
            controller.batchSkippedIds(setOf("ready-ok", "unverified")),
        )
        assertEquals(emptyList<String>(), controller.batchSkippedIds(emptySet()))
        val preview = controller.batchPreview()
        assertEquals(2, preview.readyCount)
        assertEquals(1, preview.missingCount)
        assertEquals(1, preview.unverifiedCount)
    }

    @Test fun resultSummaryNamesAllFourKinds() {
        val result = BatchConfirmResult(
            confirmedCount = 1,
            skippedMissingCount = 1,
            skippedUnverifiedCount = 1,
            failedCount = 1,
        )
        assertEquals(
            "已入库 1 件，跳过缺必填 1 件、待核对 1 件，失败 1 件",
            result.summaryText(),
        )
        assertEquals(3, result.remainingCheckCount)
        // 零失败时浮层文案不带失败段，不误触发错误浮层。
        assertEquals(
            "已入库 2 件，跳过缺必填 1 件、待核对 1 件",
            BatchConfirmResult(2, 1, 1, 0).noticeText(),
        )
    }

    @Test fun mixedBatchShowsResultAndCheckEntry() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = PendingUiState.Content(mixedItems()),
                    onConfirmRequest = { item, done -> done(item.id != "ready-fail") },
                )
            }
        }
        // 按钮只承诺可直接入库的件，跳过构成与逐件入口在确认前就在。
        composeRule.onNodeWithContentDescription("确认可直接入库的 2 件")
            .assertIsDisplayed()
        composeRule.onNodeWithText("跳过的 2 件留待确认：缺必填 1 件、待核对 1 件")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("先核对这 2 件").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("确认可直接入库的 2 件")
            .performClick()

        // 结果四类常驻明示，失败件与跳过件一起进逐件核对入口。
        composeRule.onNodeWithText("已入库 1 件，跳过缺必填 1 件、待核对 1 件，失败 1 件")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("先核对这 3 件").performClick()
        // 第一件跳过件是缺品类的 missing，逐件表单明示还差品类。
        composeRule.onNodeWithText("还差品类，填完就能入库").assertIsDisplayed()
    }

    @Test fun checkEntryBeforeBatchOpensFirstSkipped() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = PendingUiState.Content(mixedItems()),
                )
            }
        }
        composeRule.onNodeWithContentDescription("先核对这 2 件").performClick()
        composeRule.onNodeWithText("还差品类，填完就能入库").assertIsDisplayed()
    }

    /** 终审 P1：第二批全失败清掉上一批撤销条，不残留误导。 */
    @Test fun allFailedBatchClearsPreviousUndoBar() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = PendingUiState.Content(
                        listOf(item("ready-ok"), item("ready-fail")),
                    ),
                    onConfirmRequest = { item, done -> done(item.id != "ready-fail") },
                )
            }
        }
        composeRule.onNodeWithContentDescription("确认可直接入库的 2 件")
            .performClick()
        composeRule.onNodeWithText("已批量入库 1 件").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("确认可直接入库的 1 件")
            .performClick()
        composeRule.onNodeWithContentDescription(
            "批量确认结果：已入库 0 件，跳过缺必填 0 件、待核对 0 件，失败 1 件",
        ).assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("已批量入库 1 件")
                .fetchSemanticsNodes().isEmpty(),
        )
    }

    /** 终审 P1：逐件确认后回总览，上一批结果件数不再常驻。 */
    @Test fun detailConfirmClearsStaleBatchResult() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = PendingUiState.Content(mixedItems()),
                    onConfirmRequest = { item, done -> done(item.id != "ready-fail") },
                )
            }
        }
        composeRule.onNodeWithContentDescription("确认可直接入库的 2 件")
            .performClick()
        composeRule.onNodeWithText("已入库 1 件，跳过缺必填 1 件、待核对 1 件，失败 1 件")
            .assertIsDisplayed()
        composeRule.onNodeWithText("单品unverified").performClick()
        composeRule.onNodeWithContentDescription("确认入库，下一件").performClick()
        composeRule.onNodeWithContentDescription("回总览").performClick()
        assertTrue(
            composeRule.onAllNodesWithText(
                "已入库 1 件，跳过缺必填 1 件、待核对 1 件，失败 1 件",
            ).fetchSemanticsNodes().isEmpty(),
        )
    }
}
