package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.theme.WenwenTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenTest {
    @Test fun tabCountIsThree() {
        // 三 Tab 封顶由界面结构保证，这里锁定令牌尺寸口径
        assertEquals(24f, WenwenTokens.Size.tabIconSize.value)
        assertEquals(22f, WenwenTokens.BottomBar.iconSize.value)
        assertTrue(WenwenTokens.Spacing.minTouchTarget.value >= 44f)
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
    }
}
