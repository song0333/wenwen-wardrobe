package com.wenwen.wardrobe
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.wenwen.wardrobe.ui.stats.StatsScreen
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class StatsScreenTest {
    @get:Rule val composeRule = createComposeRule()
    @Test fun statsShowsUtilizationAndIdle() {
        composeRule.setContent { WenwenWardrobeTheme(false) { StatsScreen({}, {}) } }
        composeRule.onNodeWithContentDescription("利用率 75%，本月穿过 18 件").assertExists()
        composeRule.onNodeWithText("碎花连衣裙").assertExists()
        composeRule.onNodeWithText("62 天未穿").assertExists()
    }
}
