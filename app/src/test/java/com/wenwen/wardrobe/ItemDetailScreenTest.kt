package com.wenwen.wardrobe

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.wenwen.wardrobe.ui.detail.ItemDetailData
import com.wenwen.wardrobe.ui.detail.ItemDetailScreen
import com.wenwen.wardrobe.ui.detail.ItemDetailUiState
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 08 单品详情交互：喜欢、记录穿着、用它搭一套跳转。361x800 同截图口径。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class ItemDetailScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun detailShowsBasicContentAndNavigates() {
        var navigated: WenwenRoute? = null
        var lockItemId: String? = null
        var recordWearCalls = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ItemDetailScreen(
                    onBack = {},
                    onNavigate = { navigated = it },
                    initialState = ItemDetailUiState.Content(ItemDetailData()),
                    isDemo = true,
                    onRecordWear = { recordWearCalls++ },
                    onUseInOutfit = { lockItemId = it },
                )
            }
        }
        composeRule.onNodeWithText("羊绒大衣").assertExists()
        composeRule.onNodeWithText("驼色 · 外套").assertExists()
        composeRule.onNodeWithText("12 次").assertDoesNotExist()
        composeRule.onNodeWithText("主卧衣柜").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("洗衣中").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("喜欢").performClick()
        composeRule.onNodeWithContentDescription("已喜欢").assertExists()
        composeRule.onNodeWithContentDescription("记录穿着")
            .performScrollTo().performClick()
        composeRule.onNodeWithText("已记录穿着").assertExists()
        assertEquals(1, recordWearCalls)
        // 用它搭一套必须把本件 id 交给宿主锁定（信任批 P0-3），
        // 不能只跳搭配页把本件丢下。
        composeRule.onNodeWithContentDescription("用它搭一套")
            .performScrollTo().performClick()
        assertEquals("coat", lockItemId)
        assertEquals(null, navigated)
    }

    @Test
    fun primaryButtonMovesUpAfterSubtraction() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ItemDetailScreen(onBack = {}, onNavigate = {}, initialState = ItemDetailUiState.Content(ItemDetailData()), isDemo = true)
            }
        }
        // 361x800 口径密度 1，boundsInRoot 像素即 dp。
        // 方案 A 核心表格两行在常搭组合上方，位置按表格高度下移。
        val combo = composeRule.onNodeWithContentDescription("配直筒西裤")
            .fetchSemanticsNode().boundsInRoot
        val button = composeRule.onNodeWithContentDescription("用它搭一套")
            .fetchSemanticsNode().boundsInRoot
        assertEquals(20f, combo.left, 1f)
        assertTrue("常搭组合 y=${combo.top}", combo.top in 520f..570f)
        assertEquals(20f, button.left, 1f)
        // 暂不参与推荐开关行（Issue #342）占位后主按钮下移，页面可滚动。
        assertTrue("主按钮 y=${button.top}", button.top in 740f..775f)
        assertEquals(321f, button.width, 1f)
        assertTrue("主按钮高=${button.height}", button.height in 50f..58f)
    }

    @Test
    fun deleteItemConfirmsFirstAndUndoRestores() {
        var deleteCalls = 0
        var undoCalls = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ItemDetailScreen(
                    onBack = {},
                    onNavigate = {},
                    initialState = ItemDetailUiState.Content(ItemDetailData()),
                    isDemo = true,
                    onDeleted = { deleteCalls++; true },
                    onUndoDelete = { undoCalls++; true },
                )
            }
        }
        // 先确认再删（信任批 P0-7）：取消不删、内容还在。
        composeRule.onNodeWithContentDescription("更多").performClick()
        composeRule.onNodeWithContentDescription("删除单品").performClick()
        composeRule.onNodeWithText("删除「羊绒大衣」？").assertExists()
        composeRule.onNodeWithText("取消").performClick()
        assertEquals(0, deleteCalls)
        composeRule.onNodeWithText("羊绒大衣").assertExists()
        // 确认后进已删除态，文案与编辑页一致；撤销后内容回来。
        composeRule.onNodeWithContentDescription("更多").performClick()
        composeRule.onNodeWithContentDescription("删除单品").performClick()
        composeRule.onNodeWithText("删除").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { deleteCalls == 1 }
        composeRule.onNodeWithText(
            "「羊绒大衣」已删除。已保存的搭配不会被删，收藏里会提示移除。",
        ).assertExists()
        composeRule.onNodeWithContentDescription("撤销删除").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { undoCalls == 1 }
        composeRule.onNodeWithText("羊绒大衣").assertExists()
    }
}
