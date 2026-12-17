package com.wenwen.wardrobe

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.wenwen.wardrobe.ui.components.SharedComponentsShowcase
import com.wenwen.wardrobe.ui.components.WenwenBottomBar
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.today.TodayScreen
import com.wenwen.wardrobe.ui.today.TodayUiState
import com.wenwen.wardrobe.ui.today.demoTodayOutfits
import com.wenwen.wardrobe.ui.navigation.WenwenApp
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 截图测试：361dp 宽、亮暗双份。
 * scaffold 是今日页完整页面加底栏，components 是共享组件展示。
 * 今日页内容态截全页高度，空、加载、失败三状态分开截，全部 361dp 宽亮暗双份。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class ScreenshotTest {
    @get:Rule val composeRule = createComposeRule()

    private fun capture(filePath: String) {
        composeRule.onRoot().captureRoboImage(
            filePath = filePath,
            roborazziOptions = RoborazziOptions(
                compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f),
            ),
        )
    }

    @Test fun scaffoldLight() {
        composeRule.setContent { WenwenWardrobeTheme(darkTheme = false) { WenwenApp() } }
        capture("src/test/screenshots/scaffold-light.png")
    }

    @Test fun scaffoldDark() {
        composeRule.setContent { WenwenWardrobeTheme(darkTheme = true) { WenwenApp() } }
        capture("src/test/screenshots/scaffold-dark.png")
    }

    @Test fun componentsLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { SharedComponentsShowcase() }
        }
        capture("src/test/screenshots/components-light.png")
    }

    @Test fun componentsDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { SharedComponentsShowcase() }
        }
        capture("src/test/screenshots/components-dark.png")
    }

    @Composable
    private fun TodayWithBottomBar(state: TodayUiState) {
        Scaffold(
            bottomBar = { WenwenBottomBar(selectedTab = WenwenRoute.Today, onSelectTab = {}) },
        ) { padding ->
            TodayScreen(onNavigate = {}, initialState = state, modifier = Modifier.padding(padding))
        }
    }

    @Config(sdk = [34], qualifiers = "w361dp-h1080dp")
    @Test fun todayContentLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayWithBottomBar(TodayUiState.Content(demoTodayOutfits))
            }
        }
        capture("src/test/screenshots/today-content-light.png")
    }

    @Config(sdk = [34], qualifiers = "w361dp-h1080dp")
    @Test fun todayContentDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                TodayWithBottomBar(TodayUiState.Content(demoTodayOutfits))
            }
        }
        capture("src/test/screenshots/today-content-dark.png")
    }

    @Test fun todayEmptyLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayWithBottomBar(TodayUiState.Empty(commonCount = 12))
            }
        }
        capture("src/test/screenshots/today-empty-light.png")
    }

    @Test fun todayEmptyDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                TodayWithBottomBar(TodayUiState.Empty(commonCount = 12))
            }
        }
        capture("src/test/screenshots/today-empty-dark.png")
    }

    @Test fun todayLoadingLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayWithBottomBar(TodayUiState.Loading)
            }
        }
        capture("src/test/screenshots/today-loading-light.png")
    }

    @Test fun todayLoadingDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                TodayWithBottomBar(TodayUiState.Loading)
            }
        }
        capture("src/test/screenshots/today-loading-dark.png")
    }

    @Config(sdk = [34], qualifiers = "w361dp-h1080dp")
    @Test fun todayErrorLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayWithBottomBar(
                    TodayUiState.Error(
                        message = "先看上一套，网络好了再重试。",
                        retainedOutfit = demoTodayOutfits.first(),
                    ),
                )
            }
        }
        capture("src/test/screenshots/today-error-light.png")
    }

    @Config(sdk = [34], qualifiers = "w361dp-h1080dp")
    @Test fun todayErrorDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                TodayWithBottomBar(
                    TodayUiState.Error(
                        message = "先看上一套，网络好了再重试。",
                        retainedOutfit = demoTodayOutfits.first(),
                    ),
                )
            }
        }
        capture("src/test/screenshots/today-error-dark.png")
    }
}
