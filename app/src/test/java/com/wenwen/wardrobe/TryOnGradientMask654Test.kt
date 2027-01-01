package com.wenwen.wardrobe

import com.wenwen.wardrobe.data.tryon.TryOnPagePhase
import com.wenwen.wardrobe.data.tryon.TryOnPageState
import com.wenwen.wardrobe.data.tryon.TryOnRemoteRecord
import com.wenwen.wardrobe.data.tryon.TryOnRemoteState
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.ui.tryon.TryOnOptimisticState
import com.wenwen.wardrobe.ui.tryon.tryOnCategoryLabel
import com.wenwen.wardrobe.ui.tryon.tryOnElapsedClockLabel
import com.wenwen.wardrobe.ui.tryon.tryOnStatusZoneModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText

/**
 * Issue #654：生成中粉紫渐变蒙版忙碌判定、真实计时与部位标注。
 * 状态只在蒙版说一遍，本地待发送不误判生成中，不编百分比。
 */
class TryOnGradientMask654Test {

    private fun record(state: TryOnRemoteState) = TryOnRemoteRecord(
        id = "req-654",
        state = state,
        outfitId = "outfit-1",
        enqueuedAtMillis = 1_000_000L,
        updatedAtMillis = 1_000_000L,
    )

    private fun state(phase: TryOnPagePhase, record: TryOnRemoteRecord? = null) =
        TryOnPageState(phase = phase, record = record)

    @Test fun busyMaskLabelsCoverGeneratingStates() {
        assertEquals(
            "生成中",
            tryOnStatusZoneModel(
                state(TryOnPagePhase.GENERATING, record(TryOnRemoteState.CLAIMED)),
            ).busyMaskLabel,
        )
        assertEquals(
            "排队中",
            tryOnStatusZoneModel(
                state(TryOnPagePhase.QUEUED, record(TryOnRemoteState.QUEUED)),
            ).busyMaskLabel,
        )
        assertEquals(
            "取回中",
            tryOnStatusZoneModel(
                state(TryOnPagePhase.RESULT_READY, record(TryOnRemoteState.RESULT_READY)),
            ).busyMaskLabel,
        )
        assertEquals(
            "发送中",
            tryOnStatusZoneModel(
                state(TryOnPagePhase.READY),
                optimistic = TryOnOptimisticState.SENDING,
            ).busyMaskLabel,
        )
        assertEquals(
            "正在取消",
            tryOnStatusZoneModel(
                state(TryOnPagePhase.GENERATING, record(TryOnRemoteState.CLAIMED)),
                optimistic = TryOnOptimisticState.CANCELLING,
            ).busyMaskLabel,
        )
        assertEquals(
            "生成中",
            tryOnStatusZoneModel(
                state(TryOnPagePhase.READY),
                legacyGenerating = true,
            ).busyMaskLabel,
        )
    }

    @Test fun localPendingAndIdleStatesHaveNoMask() {
        assertNull(
            tryOnStatusZoneModel(
                state(TryOnPagePhase.QUEUED, record(TryOnRemoteState.LOCAL_PENDING)),
            ).busyMaskLabel,
        )
        assertNull(tryOnStatusZoneModel(state(TryOnPagePhase.READY)).busyMaskLabel)
        assertNull(
            tryOnStatusZoneModel(
                state(TryOnPagePhase.RESULT_READY, record(TryOnRemoteState.DONE)),
            ).busyMaskLabel,
        )
        assertNull(
            tryOnStatusZoneModel(
                state(TryOnPagePhase.FAILED, record(TryOnRemoteState.FAILED)),
            ).busyMaskLabel,
        )
    }

    @Test fun elapsedClockLabelIsRealTime() {
        assertEquals("0:00", tryOnElapsedClockLabel(1_000L, 1_000L))
        assertEquals("0:00", tryOnElapsedClockLabel(2_000L, 1_000L))
        assertEquals("1:02", tryOnElapsedClockLabel(0L, 62_000L))
        assertEquals("3:01", tryOnElapsedClockLabel(0L, 181_500L))
        assertEquals("1:02:03", tryOnElapsedClockLabel(0L, 3_723_000L))
    }

    @Test fun categoryLabelsForItemStrip() {
        assertEquals("外套", tryOnCategoryLabel(Category.OUTERWEAR))
        assertEquals("上衣", tryOnCategoryLabel(Category.TOP))
        assertEquals("下装", tryOnCategoryLabel(Category.BOTTOM))
        assertEquals("连衣裙", tryOnCategoryLabel(Category.DRESS))
        assertEquals("鞋", tryOnCategoryLabel(Category.SHOES))
        assertEquals("单品", tryOnCategoryLabel(null))
    }

    @Test fun primarySubtitlesAreNotColloquial() {
        val ready = tryOnStatusZoneModel(state(TryOnPagePhase.READY))
        assertEquals("生成上身效果图", ready.primary.subtitle)
        val generating = tryOnStatusZoneModel(
            state(TryOnPagePhase.GENERATING, record(TryOnRemoteState.CLAIMED)),
        )
        assertEquals("生成完成后显示上身效果图", generating.primary.subtitle)
    }
}

/** 生成中蒙版交互锁定（Issue #654 codex P1）：除取消外不可点。 */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(
    org.robolectric.annotation.GraphicsMode.Mode.NATIVE,
)
@org.robolectric.annotation.Config(sdk = [34], qualifiers = "w361dp-h800dp")
class TryOnGradientMask654UiTest {
    @get:org.junit.Rule
    val composeRule = androidx.compose.ui.test.junit4
        .createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @org.junit.Test fun generatingMaskLocksEverythingExceptCancel() {
        val start = System.currentTimeMillis() - 61_500L
        composeRule.setContent {
            com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme(darkTheme = false) {
                com.wenwen.wardrobe.ui.tryon.TryOnScreen(
                    onBack = {},
                    onNavigate = {},
                    initialState = com.wenwen.wardrobe.ui.tryon.TryOnUiState
                        .Content(com.wenwen.wardrobe.ui.today.demoTodayOutfits),
                    isDemo = true,
                    previewPageState = TryOnPageState(
                        phase = TryOnPagePhase.GENERATING,
                        record = TryOnRemoteRecord(
                            id = "req-654",
                            state = TryOnRemoteState.CLAIMED,
                            outfitId = "demo-1",
                            enqueuedAtMillis = start,
                            updatedAtMillis = start,
                        ),
                    ),
                )
            }
        }
        composeRule.onNodeWithText("生成中").assertExists()
        composeRule.onNodeWithText("1:01").assertExists()
        composeRule.onNodeWithText("取消").assertExists()
        composeRule.onNodeWithContentDescription("换一套搭配")
            .assertIsNotEnabled()
        // 四槽卡与小叉生成中全锁（Issue #684）。
        composeRule.onNodeWithContentDescription("外套，羊绒大衣，点按换一件")
            .assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("不穿外套")
            .assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("更多操作")
            .assertDoesNotExist()
        composeRule.onNodeWithText("就穿这套").assertDoesNotExist()
        composeRule.onNodeWithText("收藏搭配").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("全屏查看结果图")
            .assertDoesNotExist()
    }
}
