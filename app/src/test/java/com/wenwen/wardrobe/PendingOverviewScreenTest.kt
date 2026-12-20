package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.domain.model.ParamSource
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.ui.flowimport.BatchConfirmUndoResult
import com.wenwen.wardrobe.ui.flowimport.PendingConfirmScreen
import com.wenwen.wardrobe.ui.flowimport.PendingField
import com.wenwen.wardrobe.ui.flowimport.PendingItem
import com.wenwen.wardrobe.ui.flowimport.PendingUiState
import com.wenwen.wardrobe.ui.flowimport.demoPendingMultiState
import com.wenwen.wardrobe.ui.flowimport.demoPendingState
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Issue #234 待确认总览界面：筛选、逐件、删除撤销、汇总、空态下一步。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class PendingOverviewScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun overviewShowsFilterCountsAndItems() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(onBack = {}, initialState = demoPendingState)
            }
        }
        composeRule.onNodeWithContentDescription("全部，共 3 件").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("低把握，共 2 件").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("缺必填，共 0 件").assertIsDisplayed()
        composeRule.onNodeWithText("米白针织开衫").assertIsDisplayed()
        // 总览不显示置信百分比
        assertTrue(
            composeRule.onAllNodesWithText("%", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test fun tapItemOpensDetailWithoutPercentOrCropEntry() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(onBack = {}, initialState = demoPendingState)
            }
        }
        composeRule.onNodeWithContentDescription("米白针织开衫，上衣 · 针织衫，春秋 · 米棕 · 温柔/休闲，点开核对")
            .performClick()
        composeRule.onNodeWithText("有拿不准的地方，已标请核对").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("删除这件").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("下一件").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("裁剪旋转").fetchSemanticsNodes().isEmpty(),
        )
        assertTrue(
            composeRule.onAllNodesWithText("%", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test fun deleteThenUndoRestoresItem() {
        var deletedIds: Set<String> = emptySet()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = demoPendingState,
                    onDeletedIdsChange = { deletedIds = it },
                )
            }
        }
        composeRule.onNodeWithContentDescription("米白针织开衫，上衣 · 针织衫，春秋 · 米棕 · 温柔/休闲，点开核对")
            .performClick()
        composeRule.onNodeWithContentDescription("删除这件").performClick()
        assertEquals(setOf("pending-1"), deletedIds)
        composeRule.onNodeWithContentDescription("撤销删除").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("撤销删除").performClick()
        assertEquals(emptySet<String>(), deletedIds)
        composeRule.onNodeWithText("有拿不准的地方，已标请核对").assertIsDisplayed()
    }

    @Test fun emptyStateOffersNextSteps() {
        var wentIntake = false
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = PendingUiState.Empty,
                    onGoIntake = { wentIntake = true },
                    onGoToday = {},
                )
            }
        }
        composeRule.onNodeWithContentDescription("去录入").performClick()
        assertTrue(wentIntake)
        composeRule.onNodeWithContentDescription("回今日").assertIsDisplayed()
    }

    @Test fun batchSelectAllDeleteAndUndo() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(onBack = {}, initialState = demoPendingState)
            }
        }
        composeRule.onNodeWithContentDescription("批量处理").performClick()
        composeRule.onNodeWithContentDescription("全选").performClick()
        composeRule.onNodeWithText("已选 3 件").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("批量删除").performClick()
        composeRule.onNodeWithText("已批量删除 3 件").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("撤销批量删除").performClick()
        composeRule.onNodeWithText("米白针织开衫").assertIsDisplayed()
    }

    /**
     * Issue #297/#296：总览底部主按钮预告确认 N 跳过 M，只确认
     * ready 件，中置信必填未核对的跳过留队列；整批撤销回总览。
     * 演示数据 3 件只有碎花连衣裙 ready，另两件必填待核对。
     */
    @Test fun batchConfirmThenUndoRestoresAll() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(onBack = {}, initialState = demoPendingState)
            }
        }
        composeRule.onNodeWithText("可直接确认 1 件 · 跳过 2 件").assertIsDisplayed()
        composeRule.onNodeWithText("春秋 · 米棕 · 温柔/休闲").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("批量确认 1 件，跳过 2 件")
            .performClick()
        composeRule.onNodeWithText("已批量入库 1 件").assertIsDisplayed()
        composeRule.onNodeWithText("米白针织开衫").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("撤销批量入库").performClick()
        composeRule.onNodeWithText("已撤销入库 1 件，回到待确认").assertIsDisplayed()
        composeRule.onNodeWithText("碎花连衣裙").assertIsDisplayed()
    }

    /** Issue #296：逐件点核对无误接受原值落盘通知，件变 ready 进批量预告。 */
    @Test fun acceptRequiredFieldMakesItemReady() {
        var savedQueue: List<PendingItem> = emptyList()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = demoPendingState,
                    onQueueChange = { savedQueue = it },
                )
            }
        }
        composeRule.onNodeWithContentDescription(
            "米白针织开衫，上衣 · 针织衫，春秋 · 米棕 · 温柔/休闲，点开核对",
        ).performClick()
        composeRule.onNodeWithContentDescription("季节（必填） 核对无误，接受原值")
            .performClick()
        composeRule.onNodeWithText("季节已核对，就按现在的来").assertIsDisplayed()
        val saved = savedQueue.first { it.id == "pending-1" }
        assertTrue(saved.isReadyForBatch)
        composeRule.onNodeWithContentDescription("回总览").performClick()
        composeRule.onNodeWithContentDescription("批量确认 2 件，跳过 1 件")
            .assertIsDisplayed()
    }

    /** Issue #239：整批撤销部分失败只恢复成功的，失败件保留撤销条重试。 */
    @Test fun batchConfirmUndoPartialFailureKeepsRetryBar() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = PendingUiState.Content(
                        listOf("a", "b", "c").map { id ->
                            PendingItem(
                                id = id,
                                name = "单品$id",
                                aiLine = id,
                                confidencePercent = 95,
                                categoryLabel = "上衣",
                                category = com.wenwen.wardrobe.domain.model.Category.TOP,
                                seasons = setOf(Season.SPRING),
                            )
                        },
                    ),
                    onConfirmRequest = { _, done -> done(true) },
                    onUndoConfirmRequest = { items, _, done ->
                        done(
                            BatchConfirmUndoResult(
                                restoredIds = listOf(items.first().id),
                                failedIds = items.drop(1).map { it.id },
                            ),
                        )
                    },
                )
            }
        }
        composeRule.onNodeWithContentDescription("批量确认 3 件").performClick()
        composeRule.onNodeWithContentDescription("撤销批量入库").performClick()
        composeRule.onNodeWithText("已撤销 1 件，2 件没撤销成，还在衣橱里，可以再试")
            .assertIsDisplayed()
        composeRule.onNodeWithText("已批量入库 2 件").assertIsDisplayed()
    }

    /** Issue #239：批量改季节先预览再应用，整队通知宿主落盘。 */
    @Test fun batchSeasonPreviewThenApply() {
        var savedQueue: List<PendingItem> = emptyList()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = demoPendingState,
                    onQueueChange = { savedQueue = it },
                )
            }
        }
        composeRule.onNodeWithContentDescription("批量处理").performClick()
        composeRule.onNodeWithContentDescription("全选").performClick()
        composeRule.onNodeWithContentDescription("批量改季节").performClick()
        composeRule.onNodeWithText("先选目标季节，再看每件怎么改。").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("目标季节冬").performClick()
        composeRule.onNodeWithText("可改 3 件，跳过 0 件").assertIsDisplayed()
        composeRule.onNodeWithText("米白针织开衫：春秋 改成 冬").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("改 3 件").performClick()
        assertEquals(3, savedQueue.size)
        assertTrue(savedQueue.all { it.seasons == setOf(Season.WINTER) })
        composeRule.onNodeWithText("已把 3 件改成冬").assertIsDisplayed()
    }

    /** Issue #296：接受原值落盘往返不回退，复用队列格式无新字段。 */
    @Test fun acceptedRequiredFieldSurvivesCodecRoundTrip() {
        val controller = com.wenwen.wardrobe.ui.flowimport.PendingConfirmController(
            demoPendingState.items,
        )
        assertTrue(controller.select("pending-1"))
        assertTrue(
            controller.acceptRequiredField(
                com.wenwen.wardrobe.ui.flowimport.PendingField.SEASON,
                editedAt = 456L,
            ),
        )
        val accepted = controller.current!!
        val decoded = com.wenwen.wardrobe.ui.flowimport.IntakeCodec.decodePending(
            com.wenwen.wardrobe.ui.flowimport.IntakeCodec.encodePending(accepted),
        )
        assertEquals(accepted, decoded)
        assertTrue(decoded.isReadyForBatch)
    }

    /** 终审 P2：ready 为 0 时跳过构成仍显示，缺必填与待核对各几件。 */
    @Test fun zeroReadyStillShowsSkipComposition() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = PendingUiState.Content(
                        listOf(
                            PendingItem(
                                id = "missing",
                                name = "缺品类件",
                                aiLine = "missing",
                                confidencePercent = 82,
                                categoryLabel = "请选择品类",
                                category = null,
                                seasons = setOf(Season.SPRING),
                            ),
                            PendingItem(
                                id = "unverified",
                                name = "待核对件",
                                aiLine = "unverified",
                                confidencePercent = 82,
                                categoryLabel = "上衣",
                                category =
                                    com.wenwen.wardrobe.domain.model.Category.TOP,
                                seasons = setOf(Season.SPRING),
                                uncertainFields = setOf(PendingField.SEASON),
                            ),
                        ),
                    ),
                )
            }
        }
        composeRule.onNodeWithText("暂无可直接确认的件，跳过 2 件")
            .assertIsDisplayed()
        composeRule.onNodeWithText(
            "跳过的 2 件留待确认：缺必填 1 件、待核对 1 件",
        ).assertIsDisplayed()
    }

    /** Issue #271：多图件总览角标、逐件角度图条、点选设封面记 USER。 */
    @Test fun multiPhotoStripSetsCoverAsUser() {
        var queue: List<PendingItem> = emptyList()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = demoPendingMultiState,
                    onQueueChange = { queue = it },
                )
            }
        }
        composeRule.onNodeWithText("3 张").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("黑色皮鞋，鞋子，春秋，点开核对").performClick()
        composeRule.onNodeWithText("角度图 3 张，点一张设为封面").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("侧面，点按设为封面").performClick()
        composeRule.onNodeWithContentDescription("侧面，当前封面").assertIsDisplayed()
        val updated = queue.single()
        assertEquals("demo-side-hash", updated.photoHash)
        assertEquals(ParamSource.USER, updated.coverSource)
        assertEquals(1, updated.photos.count { it.isCover })
    }
}
