package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.theme.WenwenTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenTest {
    @Test fun bottomBarTokensSchemeA() {
        // Issue #291 方案 A：四 Tab 五槽位，药丸 56x52，
        // 加号 56 凸起 8，栏高底距与内容留白不变
        assertEquals(24f, WenwenTokens.Size.tabIconSize.value)
        assertEquals(22f, WenwenTokens.BottomBar.iconSize.value)
        assertTrue(WenwenTokens.Spacing.minTouchTarget.value >= 44f)
        assertEquals(56f, WenwenTokens.BottomBar.pillWidth.value)
        assertEquals(52f, WenwenTokens.BottomBar.pillHeight.value)
        assertEquals(56f, WenwenTokens.BottomBar.addButtonSize.value)
        assertEquals(8f, WenwenTokens.BottomBar.addButtonProtrusion.value)
        assertEquals(10f, WenwenTokens.BottomBar.addDotSize.value)
        assertEquals(5, WenwenTokens.BottomBar.slotCount)
        assertEquals(92f, WenwenTokens.BottomBar.contentBottomPadding.value)
    }
    @Test fun bottomBarShadowStaysLight() {
        // Issue #145：胶囊下方灰影过重，下移 3dp、模糊 6dp、
        // 亮黑 8% 暗黑 6%，栏高底距总占用不变
        assertEquals(3f, WenwenTokens.BottomBar.shadowOffsetY.value)
        assertEquals(6f, WenwenTokens.BottomBar.shadowBlur.value)
        assertEquals(0x14 / 255f, WenwenTokens.lightColors.bottomBarShadow.alpha, 0.001f)
        assertEquals(0x0F / 255f, WenwenTokens.darkColors.bottomBarShadow.alpha, 0.001f)
        assertEquals(64f, WenwenTokens.BottomBar.height.value)
        assertEquals(12f, WenwenTokens.BottomBar.bottomMargin.value)
    }
    @Test fun motionDurationsAreFiveTiers() {
        val tiers = setOf(
            WenwenTokens.Motion.durationFast, WenwenTokens.Motion.durationFeedback,
            WenwenTokens.Motion.durationStandard, WenwenTokens.Motion.durationSwap,
            WenwenTokens.Motion.durationProgress,
        )
        assertEquals(5, tiers.size)
        assertEquals(setOf(200, 240, 280, 320, 480), tiers)
    }

    @Test fun bottomBarComponentDurationsKeepBaseline() {
        // Issue #385 语义裁决：药丸滑动与按压反馈同为 160ms 但分开命名，
        // 沿用 test.33 真机基线，不为凑五档改 200。
        assertEquals(160, WenwenTokens.BottomBar.pillSlideMs)
        assertEquals(160, WenwenTokens.BottomBar.pressFeedbackMs)
    }
}
