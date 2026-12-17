package com.wenwen.wardrobe

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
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
import com.wenwen.wardrobe.ui.tryon.TryOnGenerationState
import com.wenwen.wardrobe.ui.tryon.TryOnScreen
import com.wenwen.wardrobe.ui.tryon.TryOnUiState
import com.wenwen.wardrobe.ui.tryon.TryOnViewMode
import com.wenwen.wardrobe.ui.shuffle.ShuffleScreen
import com.wenwen.wardrobe.ui.shuffle.ShuffleUiState
import com.wenwen.wardrobe.ui.shuffle.demoShuffleOutfits
import com.wenwen.wardrobe.ui.settings.SettingsScreen
import com.wenwen.wardrobe.ui.theme.AppearanceMode
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 截图测试：所有页面固定 361x800 视口（w361dp-h800dp），亮暗双份。
 * scaffold 是今日页完整页面加底栏，components 是共享组件展示，同样包满 361x800。
 * 今日页内容、空、加载、失败四状态分开截，全部同一视口，不截全页长图。
 * 基准图尺寸必须为 361x800，规范见 docs/ENGINEERING-SPECS.md 固定视口节。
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

    @Test fun settingsLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                SettingsScreen(appearance = AppearanceMode.Light, onBack = {}, showUpdateCard = false)
            }
        }
        capture("src/test/screenshots/settings-light.png")
    }

    @Test fun settingsDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                SettingsScreen(appearance = AppearanceMode.Dark, onBack = {}, showUpdateCard = false)
            }
        }
        capture("src/test/screenshots/settings-dark.png")
    }

    @Test fun componentsLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                ) { SharedComponentsShowcase() }
            }
        }
        capture("src/test/screenshots/components-light.png")
    }

    @Test fun componentsDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                ) { SharedComponentsShowcase() }
            }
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

    @Test fun todayContentLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayWithBottomBar(TodayUiState.Content(demoTodayOutfits))
            }
        }
        capture("src/test/screenshots/today-content-light.png")
    }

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

    @Composable
    private fun TryOn(state: TryOnUiState) {
        TryOnScreen(onBack = {}, onNavigate = {}, initialState = state)
    }

    @Test fun tryOnContentLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { TryOn(TryOnUiState.Content(demoTodayOutfits)) }
        }
        capture("src/test/screenshots/tryon-content-light.png")
    }

    @Test fun tryOnContentDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { TryOn(TryOnUiState.Content(demoTodayOutfits)) }
        }
        capture("src/test/screenshots/tryon-content-dark.png")
    }

    @Test fun tryOnExplodedLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TryOn(TryOnUiState.Content(demoTodayOutfits, initialMode = TryOnViewMode.EXPLODED))
            }
        }
        capture("src/test/screenshots/tryon-exploded-light.png")
    }

    @Test fun tryOnExplodedDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                TryOn(TryOnUiState.Content(demoTodayOutfits, initialMode = TryOnViewMode.EXPLODED))
            }
        }
        capture("src/test/screenshots/tryon-exploded-dark.png")
    }

    @Test fun tryOnLayersLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TryOn(TryOnUiState.Content(demoTodayOutfits, initialMode = TryOnViewMode.LAYERS))
            }
        }
        capture("src/test/screenshots/tryon-layers-light.png")
    }

    @Test fun tryOnLayersDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                TryOn(TryOnUiState.Content(demoTodayOutfits, initialMode = TryOnViewMode.LAYERS))
            }
        }
        capture("src/test/screenshots/tryon-layers-dark.png")
    }

    @Test fun tryOnGeneratingLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TryOn(
                    TryOnUiState.Content(
                        demoTodayOutfits,
                        initialGeneration = TryOnGenerationState.Generating(elapsedSeconds = 35),
                    ),
                )
            }
        }
        capture("src/test/screenshots/tryon-generating-light.png")
    }

    @Test fun tryOnGeneratingDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                TryOn(
                    TryOnUiState.Content(
                        demoTodayOutfits,
                        initialGeneration = TryOnGenerationState.Generating(elapsedSeconds = 35),
                    ),
                )
            }
        }
        capture("src/test/screenshots/tryon-generating-dark.png")
    }

    @Test fun tryOnFailedLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TryOn(
                    TryOnUiState.Content(
                        demoTodayOutfits,
                        initialMode = TryOnViewMode.EXPLODED,
                        initialGeneration = TryOnGenerationState.Failed("生成超时，先看分解图，稍后再重试。"),
                    ),
                )
            }
        }
        capture("src/test/screenshots/tryon-failed-light.png")
    }

    @Test fun tryOnFailedDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                TryOn(
                    TryOnUiState.Content(
                        demoTodayOutfits,
                        initialMode = TryOnViewMode.EXPLODED,
                        initialGeneration = TryOnGenerationState.Failed("生成超时，先看分解图，稍后再重试。"),
                    ),
                )
            }
        }
        capture("src/test/screenshots/tryon-failed-dark.png")
    }

    @Test fun tryOnEmptyLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { TryOn(TryOnUiState.Empty) }
        }
        capture("src/test/screenshots/tryon-empty-light.png")
    }

    @Test fun tryOnEmptyDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { TryOn(TryOnUiState.Empty) }
        }
        capture("src/test/screenshots/tryon-empty-dark.png")
    }

    @Composable
    private fun Shuffle(
        state: ShuffleUiState = ShuffleUiState.Content(demoShuffleOutfits),
        finished: Boolean = false,
    ) {
        // 设计图 05 无底栏，三圆标签和滑动提示首屏全露
        ShuffleScreen(onBack = {}, onNavigate = {}, initialState = state, initialFinished = finished)
    }

    @Test fun shuffleContentLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { Shuffle() }
        }
        capture("src/test/screenshots/shuffle-content-light.png")
    }

    @Test fun shuffleContentDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { Shuffle() }
        }
        capture("src/test/screenshots/shuffle-content-dark.png")
    }

    @Test fun shuffleFinishedLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { Shuffle(finished = true) }
        }
        capture("src/test/screenshots/shuffle-finished-light.png")
    }

    @Test fun shuffleFinishedDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { Shuffle(finished = true) }
        }
        capture("src/test/screenshots/shuffle-finished-dark.png")
    }

    @Test fun shuffleEmptyLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                Shuffle(state = ShuffleUiState.Empty(wearableCount = 3))
            }
        }
        capture("src/test/screenshots/shuffle-empty-light.png")
    }

    @Test fun shuffleEmptyDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                Shuffle(state = ShuffleUiState.Empty(wearableCount = 3))
            }
        }
        capture("src/test/screenshots/shuffle-empty-dark.png")
    }
}
