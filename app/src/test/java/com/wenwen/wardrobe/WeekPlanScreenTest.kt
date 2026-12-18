package com.wenwen.wardrobe
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.week.WeekPlanScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class WeekPlanScreenTest {
    @get:Rule val composeRule = createComposeRule()
    @Test fun weekPlanTodayConfirm() {
        composeRule.setContent { WenwenWardrobeTheme(false) { WeekPlanScreen({}, {}) } }
        composeRule.onNodeWithText("本周计划").assertExists()
        composeRule.onNodeWithContentDescription("周三 · 今天就穿这套").performClick()
        composeRule.onNodeWithContentDescription("周三 · 今天已穿").assertExists()
    }
}
