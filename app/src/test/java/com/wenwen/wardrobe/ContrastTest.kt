package com.wenwen.wardrobe

import androidx.compose.ui.graphics.Color
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 对比度自动检查：文字组合不低于 4.5:1（TEST-PLAN 界面层）。
 * 例外（Issue #606/#611/#612，用户 2026-12-26 确认参考图口径）：
 * 亮主按钮白字/主粉 2.34、选中字/胶囊底 3.46（粗体标签）、
 * 次级字/粉页底 4.27；暗奶油字/陶土 3.21、选中字/胶囊底
 * 4.37，如实断言实测数值，不降阈值冒充达标。改令牌色值导致本测试失败时，
 * 先登记 SPEC-CHANGELOG 再调整。
 */
class ContrastTest {

    private fun luminance(color: Color): Double {
        fun channel(value: Float): Double {
            val v = value.toDouble()
            return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) +
            0.7152 * channel(color.green) +
            0.0722 * channel(color.blue)
    }

    private fun ratio(foreground: Color, background: Color): Double {
        val a = luminance(foreground)
        val b = luminance(background)
        return (max(a, b) + 0.05) / (min(a, b) + 0.05)
    }

    private fun assertReadable(name: String, foreground: Color, background: Color) {
        val value = ratio(foreground, background)
        assertTrue("$name 对比度 $value 低于 4.5", value >= 4.5)
    }

    @Test fun lightTextPairsAreReadable() {
        val c = WenwenTokens.lightColors
        assertReadable("亮色主文字/页面底", c.textPrimary, c.pageBackground)
        assertReadable("亮色主文字/表面", c.textPrimary, c.surface)
        assertReadable("亮色次级文字/表面", c.textSecondary, c.surface)
        // 用户确认例外：逐对断言实测值，低于 4.5 如实标注。
        assertEquals(4.27, ratio(c.textSecondary, c.pageBackground), 0.05)
        assertEquals(2.34, ratio(c.onPrimaryButton, c.primaryButton), 0.05)
        assertEquals(2.50, ratio(c.onPrimaryButton, c.primaryGradientEnd), 0.05)
        assertEquals(3.46, ratio(c.onChipSelected, c.chipSelected), 0.05)
        assertEquals(3.46, ratio(c.onStateSelected, c.stateSelected), 0.05)
        assertEquals(4.27, ratio(c.bottomBarUnselected, c.pageBackground), 0.05)
    }

    @Test fun darkTextPairsAreReadable() {
        val c = WenwenTokens.darkColors
        assertReadable("暗色主文字/页面底", c.textPrimary, c.pageBackground)
        assertReadable("暗色主文字/表面", c.textPrimary, c.surface)
        assertReadable("暗色次级文字/页面底", c.textSecondary, c.pageBackground)
        assertReadable("暗色次级文字/表面", c.textSecondary, c.surface)
        // 用户确认例外：奶油字/陶土与选中字/胶囊底数值断言。
        assertEquals(3.21, ratio(c.onPrimaryButton, c.primaryButton), 0.05)
        assertEquals(3.43, ratio(c.onPrimaryButton, c.primaryGradientEnd), 0.05)
        assertEquals(4.37, ratio(c.onChipSelected, c.chipSelected), 0.05)
        assertEquals(4.37, ratio(c.onStateSelected, c.stateSelected), 0.05)
        assertReadable("暗色强调小字/表面", c.accentStrong, c.surface)
        assertReadable("暗色底栏未选中/页面底", c.bottomBarUnselected, c.pageBackground)
    }
}
