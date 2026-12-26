package com.wenwen.wardrobe

import androidx.compose.ui.graphics.Color
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Issue #369 暗色大面积奶油底治理；#612 片4 容器与小图衬底换暖棕修正值。 */
class DarkCream369ControllerTest {

    @Test fun darkContainerIsWarmBrownNotCream() {
        assertEquals(Color(0xFF3B352F), WenwenTokens.darkColors.productCardBackground)
        assertEquals(Color(0xFF453D36), WenwenTokens.darkColors.photoBackdrop)
    }

    @Test fun lightTokensRecalibratedSlice3() {
        // Issue #611 片3：亮产品卡换白、照片衬底换暖白。
        assertEquals(Color(0xFFFFFFFF), WenwenTokens.lightColors.productCardBackground)
        assertEquals(Color(0xFFFBF6F3), WenwenTokens.lightColors.photoBackdrop)
    }

    @Test fun darkTextContrastOnContainer() {
        fun lum(c: Color): Double {
            fun f(v: Float): Double {
                val d = v.toDouble()
                return if (d <= 0.03928) d / 12.92 else Math.pow((d + 0.055) / 1.055, 2.4)
            }
            return 0.2126 * f(c.red) + 0.7152 * f(c.green) + 0.0722 * f(c.blue)
        }
        fun ratio(a: Color, b: Color): Double {
            val (hi, lo) = maxOf(lum(a), lum(b)) to minOf(lum(a), lum(b))
            return (hi + 0.05) / (lo + 0.05)
        }
        val bg = WenwenTokens.darkColors.productCardBackground
        assertTrue(ratio(WenwenTokens.darkColors.textPrimary, bg) >= 4.5)
        assertTrue(ratio(WenwenTokens.darkColors.textSecondary, bg) >= 4.5)
        // 白色衣服在暖棕容器上可区分
        assertTrue(ratio(Color.White, bg) >= 3.0)
    }
}
