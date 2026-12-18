package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.weekplan.WeekPlanScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 07 周计划页：日期条、计划卡、今天确认、AI 排满，361x800 同截图定义。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class WeekPlanScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun designContentAndTodayConfirm() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { WeekPlanScreen() }
        }
        composeRule.onNodeWithText("本周计划").assertIsDisplayed()
        composeRule.onNodeWithText("12月15日 - 12月21日").assertIsDisplayed()
        composeRule.onNodeWithText("周三 · 今天").assertIsDisplayed()
        composeRule.onNodeWithText("就穿这套").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("周五，未安排，点这里排一套").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("周三，今天，羊绒大衣 + 针织打底，就穿这套")
            .performClick()
        composeRule.onNodeWithText("已记为已穿").assertIsDisplayed()
    }

    @Test fun aiFillWeekFillsUnplanned() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { WeekPlanScreen() }
        }
        composeRule.onNodeWithText("AI 排满本周").performClick()
        composeRule.onNodeWithText("已排满 3 天，只用可穿单品").assertIsDisplayed()
    }
}
