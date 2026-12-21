package com.wenwen.wardrobe

import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Issue #387 截图基准环境契约探针：与两个截图类同 @Config，
 * 进 CI Test 名单。环境漂移先在这里红，不等基准图批量变样才发现。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [ScreenshotBaselineEnvironment.SDK],
    qualifiers = ScreenshotBaselineEnvironment.QUALIFIERS,
    fontScale = ScreenshotBaselineEnvironment.FONT_SCALE,
)
class ScreenshotEnvironmentTest {

    @Before fun pinEnvironment() = ScreenshotBaselineEnvironment.pinAndAssert()

    @After fun restoreEnvironment() = ScreenshotBaselineEnvironment.restore()

    @Test fun environmentMatchesFrozenContract() {
        ScreenshotBaselineEnvironment.assertActual()
    }
}
