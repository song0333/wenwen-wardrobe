package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.ui.match.MatchSwapOutcome
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.today.demoTodayOutfits
import com.wenwen.wardrobe.ui.tryon.TryOnScreen
import com.wenwen.wardrobe.ui.tryon.TryOnUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Issue #669：宿主只带单套进试穿时「换一套」不再灰色禁用；
 * 无备选可点明示原因；不传回调保持旧禁用。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class TryOnSwap669UiTest {
    @get:Rule
    val composeRule =
        createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test fun singleOutfitSwapEnabledAndNoAlternativeExplains() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TryOnScreen(
                    onBack = {},
                    onNavigate = {},
                    initialState = TryOnUiState.Content(
                        listOf(demoTodayOutfits.first()),
                    ),
                    isDemo = true,
                    onSwapOutfit = {
                        MatchSwapOutcome.NoAlternative(
                            "没有可换的了，衣橱里同部位只有这些，先录几件再换。",
                        )
                    },
                )
            }
        }
        composeRule.onNodeWithContentDescription("换一套搭配")
            .assertIsEnabled()
            .performClick()
        composeRule.onNodeWithText(
            "没有可换的了，衣橱里同部位只有这些，先录几件再换。",
        ).assertExists()
    }

    @Test fun singleOutfitWithoutCallbackStaysDisabled() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TryOnScreen(
                    onBack = {},
                    onNavigate = {},
                    initialState = TryOnUiState.Content(
                        listOf(demoTodayOutfits.first()),
                    ),
                    isDemo = true,
                )
            }
        }
        composeRule.onNodeWithContentDescription("换一套搭配")
            .assertIsNotEnabled()
    }
}
