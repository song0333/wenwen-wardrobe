package com.wenwen.wardrobe

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 截图测试骨架：361dp 宽、亮暗双份。
 * 后续十五页逐屏接入，每页亮暗各一张，和 visual-baseline 对照。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class ScreenshotTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun scaffoldLight() {
        composeRule.setContent { WenwenWardrobeTheme(darkTheme = false) { WenwenApp() } }
        composeRule.onRoot().captureRoboImage(
            filePath = "src/test/screenshots/scaffold-light.png",
            roborazziOptions = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f)),
        )
    }

    @Test fun scaffoldDark() {
        composeRule.setContent { WenwenWardrobeTheme(darkTheme = true) { WenwenApp() } }
        composeRule.onRoot().captureRoboImage(
            filePath = "src/test/screenshots/scaffold-dark.png",
            roborazziOptions = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f)),
        )
    }
}
