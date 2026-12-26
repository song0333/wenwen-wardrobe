package com.wenwen.wardrobe

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import com.wenwen.wardrobe.ui.match.MatchScreen
import com.wenwen.wardrobe.ui.match.MatchUiState
import com.wenwen.wardrobe.ui.match.demoMatchController
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Issue #599 GIF 逐帧证据临时捕获：慢拖预览、半拖回弹、快甩换套。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class MatchGestureGifCaptureTest {
    @get:Rule val composeRule = createComposeRule()

    private fun capture(name: String) {
        val dir = File("build/gesture-evidence").apply { mkdirs() }
        val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
        File(dir, "$name.png").outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        println("GESTURE_EVIDENCE $name ${File(dir, "$name.png").length()}")
    }

    @Test fun captureGestureFrames() {
        val controller = demoMatchController()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                MatchScreen(
                    onNavigate = {},
                    state = MatchUiState.Content(),
                    controller = controller,
                    isDemo = true,
                )
            }
        }
        val node = composeRule.onNodeWithContentDescription(
            "下装，直筒西裤，未锁定，点按看详情，双击锁定，横滑换件，长按选动作",
        )
        composeRule.mainClock.autoAdvance = false
        capture("f00-rest")
        // 慢拖向下跟手预览：分步移动并逐帧捕获中间帧。
        node.performTouchInput {
            down(center)
            advanceEventTime(50)
            moveBy(Offset(0f, 15f))
        }
        composeRule.mainClock.advanceTimeBy(16)
        capture("f01-drag40")
        node.performTouchInput {
            advanceEventTime(50)
            moveBy(Offset(0f, 15f))
        }
        composeRule.mainClock.advanceTimeBy(16)
        capture("f02-drag80")
        node.performTouchInput {
            advanceEventTime(50)
            moveBy(Offset(0f, 20f))
        }
        composeRule.mainClock.advanceTimeBy(16)
        capture("f03-drag140")
        // 半拖松手回弹中间帧。
        node.performTouchInput {
            advanceEventTime(200)
            up()
        }
        composeRule.mainClock.advanceTimeBy(50)
        capture("f04-rebound50")
        composeRule.mainClock.advanceTimeBy(100)
        capture("f05-rebound150")
        composeRule.mainClock.advanceTimeBy(300)
        capture("f06-settled")
        // 快甩向上换套后帧。
        composeRule.mainClock.autoAdvance = true
        composeRule.onNodeWithContentDescription(
            "外套，羊绒大衣，未锁定，点按看详情，双击锁定，横滑换件，长按选动作",
        ).performTouchInput {
            down(center)
            repeat(6) {
                advanceEventTime(16)
                moveBy(Offset(0f, -50f))
            }
            advanceEventTime(16)
            up()
        }
        composeRule.waitForIdle()
        capture("f07-after-fling")
    }
}
