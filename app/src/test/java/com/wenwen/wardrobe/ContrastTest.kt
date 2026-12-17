package com.wenwen.wardrobe

import androidx.compose.ui.graphics.Color
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 对比度自动检查：文字组合不低于 4.5:1（TEST-PLAN 界面层）。
 * 蜜桃粉是小面积装饰点缀，不承载文字，不进本检查；驼色只作图形强调。
 * 改令牌色值导致本测试失败时，先登记 SPEC-CHANGELOG 再调整，不许降阈值。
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
        assertReadable("亮色次级文字/页面底", c.textSecondary, c.pageBackground)
        assertReadable("亮色次级文字/表面", c.textSecondary, c.surface)
        assertReadable("亮色主按钮", c.onPrimaryButton, c.primaryButton)
        assertReadable("亮色分类胶囊", c.onChipSelected, c.chipSelected)
        assertReadable("亮色状态胶囊", c.onStateSelected, c.stateSelected)
        assertReadable("亮色底栏未选中/页面底", c.bottomBarUnselected, c.pageBackground)
    }

    @Test fun darkTextPairsAreReadable() {
        val c = WenwenTokens.darkColors
        assertReadable("暗色主文字/页面底", c.textPrimary, c.pageBackground)
        assertReadable("暗色主文字/表面", c.textPrimary, c.surface)
        assertReadable("暗色次级文字/页面底", c.textSecondary, c.pageBackground)
        assertReadable("暗色次级文字/表面", c.textSecondary, c.surface)
        assertReadable("暗色主按钮", c.onPrimaryButton, c.primaryButton)
        assertReadable("暗色分类胶囊", c.onChipSelected, c.chipSelected)
        assertReadable("暗色状态胶囊", c.onStateSelected, c.stateSelected)
        assertReadable("暗色底栏未选中/页面底", c.bottomBarUnselected, c.pageBackground)
    }
}
