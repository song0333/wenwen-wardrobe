package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.today.TodayScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 今日大卡左右滑实证（Issue #137）：真实手势链路，不只测纯逻辑。
 * 左滑跳过、右滑喜欢，都进下一套并收集喜好；竖滑不切换，
 * 卡内喜欢按钮仍可点，演示套可见标注「演示」。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class TodayScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun heroSwipeLeftSkipRightLikeAndDemoLabelVisible() {
        val preferences = mutableListOf<Boolean>()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayScreen(
                    onNavigate = {},
                    onPreference = { _, liked -> preferences += liked },
                )
            }
        }
        // 演示套普通界面可见标注，不只写无障碍文案
        composeRule.onNodeWithText("试穿效果 · 演示").assertIsDisplayed()
        composeRule.onNodeWithText("1 / 10").assertIsDisplayed()
        composeRule.onNodeWithText("羊绒大衣").assertIsDisplayed()

        val hero = composeRule.onNodeWithContentDescription(
            "演示素材，试穿效果，共 5 件单品",
        )
        // 左滑跳过进下一套，喜好回调记 false
        hero.performTouchInput { swipeLeft() }
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("2 / 10").assertIsDisplayed()
        composeRule.onNodeWithText("米色风衣").assertIsDisplayed()
        assert(preferences == listOf(false)) { "左滑应记录跳过：$preferences" }

        // 右滑喜欢进下一套，喜好回调记 true
        hero.performTouchInput { swipeRight() }
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("3 / 10").assertIsDisplayed()
        assert(preferences == listOf(false, true)) { "右滑应记录喜欢：$preferences" }

        // 卡内喜欢按钮不被手势层挡住，与右滑同义进下一套
        composeRule.onNodeWithContentDescription("喜欢这套搭配").performClick()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("4 / 10").assertIsDisplayed()
        assert(preferences == listOf(false, true, true)) {
            "爱心应记录喜欢：$preferences"
        }
    }

    @Test fun heroVerticalSwipeDoesNotSwitchOutfit() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { TodayScreen(onNavigate = {}) }
        }
        composeRule.onNodeWithText("1 / 10").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("演示素材，试穿效果，共 5 件单品")
            .performTouchInput { swipeUp() }
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("1 / 10").assertExists()
    }
}
