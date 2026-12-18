package com.wenwen.wardrobe

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.ui.detail.ItemDetailScreen
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 08 单品详情交互：状态切换、喜欢、用它搭一套跳转。361x800 同截图口径。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class ItemDetailScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun detailShowsDesignContentAndNavigates() {
        var navigated: WenwenRoute? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ItemDetailScreen(onBack = {}, onNavigate = { navigated = it })
            }
        }
        composeRule.onNodeWithText("羊绒大衣").assertExists()
        composeRule.onNodeWithText("12 次").assertExists()
        composeRule.onNodeWithText("主卧衣柜").assertExists()
        composeRule.onNodeWithContentDescription("洗衣中").performClick()
        composeRule.onNodeWithContentDescription("洗衣中，已选中").assertExists()
        composeRule.onNodeWithText("已改为洗衣中，不进推荐").assertExists()
        composeRule.onNodeWithContentDescription("可穿").performClick()
        composeRule.onNodeWithContentDescription("喜欢").performClick()
        composeRule.onNodeWithContentDescription("已喜欢").assertExists()
        composeRule.onNodeWithContentDescription("用它搭一套").performClick()
        assertEquals(WenwenRoute.Match, navigated)
    }
}
