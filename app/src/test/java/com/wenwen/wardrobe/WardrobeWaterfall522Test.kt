package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.GarmentLength
import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.wardrobe.WardrobeEntry
import com.wenwen.wardrobe.ui.wardrobe.WardrobeScreen
import com.wenwen.wardrobe.ui.wardrobe.WardrobeUiState
import com.wenwen.wardrobe.ui.wardrobe.demoWardrobeEntries
import com.wenwen.wardrobe.ui.wardrobe.wardrobeWaterfallAspectRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 衣橱双列瀑布流（Issue #522）：错落定高、卡片图加短名、长按围绕它搭配。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class WardrobeWaterfall522Test {
    @get:Rule val composeRule = createComposeRule()

    private fun entry(
        category: Category,
        length: GarmentLength? = null,
    ) = WardrobeEntry(
        id = "x-${category.name}",
        name = "测试件",
        colorName = "驼色",
        category = category,
        kind = GarmentKind.TOP,
        tagParams = length?.let { ItemTagParams(length = it) },
    )

    @Test
    fun aspectRatioStaggersByCategoryAndLength() {
        // 长款裙装最高、鞋最矮，错落只由品类与衣长决定。
        assertTrue(
            wardrobeWaterfallAspectRatio(entry(Category.DRESS, GarmentLength.LONG)) <
                wardrobeWaterfallAspectRatio(entry(Category.TOP)),
        )
        assertTrue(
            wardrobeWaterfallAspectRatio(entry(Category.TOP)) <
                wardrobeWaterfallAspectRatio(entry(Category.SHOES)),
        )
        assertEquals(
            0.60f,
            wardrobeWaterfallAspectRatio(entry(Category.DRESS, GarmentLength.ANKLE)),
            0.001f,
        )
        // 同一件重复算结果一致，筛选滚动不跳高。
        assertEquals(
            wardrobeWaterfallAspectRatio(entry(Category.BOTTOM)),
            wardrobeWaterfallAspectRatio(entry(Category.BOTTOM)),
            0f,
        )
    }

    @Test
    fun cardsShowImageAndShortNameOnlyInTwoColumns() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeScreen(
                    onNavigate = {},
                    state = WardrobeUiState.Content(demoWardrobeEntries),
                    isDemo = true,
                )
            }
        }
        // 首两件并排双列：第二件在第一件右侧。
        val first = composeRule.onNodeWithContentDescription("羊绒大衣，驼色")
            .fetchSemanticsNode().boundsInRoot
        val second = composeRule.onNodeWithContentDescription("针织打底，奶白")
            .fetchSemanticsNode().boundsInRoot
        assertTrue("second.left=${second.left} first.right=${first.right}",
            second.left >= first.right - 1f)
        // 卡片宽约半屏（361 边距 13x2 列距 11，单列约 162dp）。
        assertTrue("first.width=${first.width}", first.width in 150f..175f)
        // 图下只留短名，品类季节颜色详情行不再出现在卡片上。
        composeRule.onNodeWithText("羊绒大衣").assertIsDisplayed()
        composeRule.onNodeWithText(demoWardrobeEntries.first().detail)
            .assertDoesNotExist()
        // 搜索胶囊常驻。
        composeRule.onNodeWithContentDescription("搜索框").assertIsDisplayed()
    }

    @Test
    fun longPressAroundItIsPrimaryAction() {
        var aroundId: String? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeScreen(
                    onNavigate = {},
                    state = WardrobeUiState.Content(demoWardrobeEntries),
                    isDemo = true,
                    onUseInOutfit = { aroundId = it },
                )
            }
        }
        composeRule.onNodeWithContentDescription("羊绒大衣，驼色")
            .performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("围绕它搭配").assertIsDisplayed()
            .performClick()
        assertEquals("demo-coat", aroundId)
    }
}
