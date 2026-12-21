package com.wenwen.wardrobe

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.wenwen.wardrobe.data.analytics.AnalyticsEvent
import com.wenwen.wardrobe.data.analytics.AnalyticsEventName
import com.wenwen.wardrobe.data.analytics.AnalyticsLogger
import com.wenwen.wardrobe.ui.navigation.WenwenApp
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 埋点接线调用点（Issue #156 A2）：宿主冷启动发会话事件，
 * 演示会话不发。业务成功点接线由代码评审与白名单测试覆盖。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AnalyticsWiring156ScreenTest {

    @get:Rule val composeRule = createComposeRule()

    private class FakeLogger : AnalyticsLogger(
        context = ApplicationProvider.getApplicationContext(),
        appVersionCode = 1,
    ) {
        val events = mutableListOf<AnalyticsEvent>()
        override fun log(event: AnalyticsEvent) {
            events += event
        }
    }

    @Test fun sessionStartedLoggedOnColdStart() {
        val logger = FakeLogger()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WenwenApp(analyticsLogger = logger)
            }
        }
        composeRule.waitForIdle()
        assertTrue(
            logger.events.any { it.name == AnalyticsEventName.SESSION_STARTED },
        )
    }

    @Test fun demoSessionLogsNothing() {
        val logger = FakeLogger()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WenwenApp(analyticsLogger = logger, demoSession = true)
            }
        }
        composeRule.waitForIdle()
        assertTrue(logger.events.isEmpty())
    }
}
