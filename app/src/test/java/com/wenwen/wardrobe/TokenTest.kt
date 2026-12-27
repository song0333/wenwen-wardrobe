package com.wenwen.wardrobe

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.wenwenColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenTest {
    @Test fun bottomBarTokensSchemeA() {
        // Issue #625 加号几何对齐预期效果图（用户裁决约 34dp
        // 档）：鼓包宽 60 高出栏顶 6，加号圆 34 圆心栏顶下
        // 20、圆顶低于栏顶 3、热区 48 不缩，选中胶囊 56x52
        // 圆角 26 罩图标+文字（用户新裁决），栏高 64 与留白 92 不变
        // （92 量测依据见令牌注释：毛玻璃占用 82 留净空 10）。
        // 实心字段只从 #606 修正令牌派生。
        assertEquals(24f, WenwenTokens.Size.tabIconSize.value)
        assertEquals(22f, WenwenTokens.BottomBar.iconSize.value)
        assertTrue(WenwenTokens.Spacing.minTouchTarget.value >= 44f)
        assertEquals(56f, WenwenTokens.BottomBar.pillWidth.value)
        assertEquals(56f, WenwenTokens.BottomBar.solidPillWidth.value)
        assertEquals(52f, WenwenTokens.BottomBar.pillHeight.value)
        assertEquals(26f, WenwenTokens.BottomBar.pillCornerRadius.value)
        assertEquals(60f, WenwenTokens.BottomBar.bumpWidth.value)
        assertEquals(6f, WenwenTokens.BottomBar.bumpHeight.value)
        assertEquals(20f, WenwenTokens.BottomBar.solidTopCornerRadius.value)
        assertEquals(34f, WenwenTokens.BottomBar.addButtonSize.value)
        assertEquals(-3f, WenwenTokens.BottomBar.addButtonProtrusion.value)
        assertEquals(48f, WenwenTokens.BottomBar.addTouchSize.value)
        assertEquals(10f, WenwenTokens.BottomBar.addDotSize.value)
        assertEquals(5, WenwenTokens.BottomBar.slotCount)
        assertEquals(20f, WenwenTokens.BottomBar.addCenterOffset.value)
        assertEquals(6f, WenwenTokens.BottomBar.pillTopInset.value)
        // 圆顶低于栏顶：圆心偏移减半径等于 3，protrusion 取负
        assertEquals(
            WenwenTokens.BottomBar.addCenterOffset.value -
                WenwenTokens.BottomBar.addButtonSize.value / 2,
            -WenwenTokens.BottomBar.addButtonProtrusion.value,
        )
        assertEquals(92f, WenwenTokens.BottomBar.contentBottomPadding.value)
        val light = WenwenTokens.lightColors
        val dark = WenwenTokens.darkColors
        assertEquals(light.surface, light.bottomBarSolid)
        assertEquals(light.outlineSubtle, light.bottomBarSolidBorder)
        assertEquals(light.accentSoft, light.bottomBarSolidPill)
        assertEquals(light.accentStrong, light.bottomBarSolidSelected)
        assertEquals(light.textSecondary, light.bottomBarSolidUnselected)
        assertEquals(dark.outlineSubtle, dark.bottomBarSolidBorder)
        assertEquals(dark.accentSoft, dark.bottomBarSolidPill)
        assertEquals(dark.accentStrong, dark.bottomBarSolidSelected)
        assertEquals(dark.textSecondary, dark.bottomBarSolidUnselected)
        fun argb(c: androidx.compose.ui.graphics.Color): Long =
            (c.alpha * 255).toLong().shl(24) or (c.red * 255).toLong().shl(16) or
                (c.green * 255).toLong().shl(8) or (c.blue * 255).toLong()
        assertEquals(0xFFFFFFFFL, argb(light.bottomBarSolid))
        assertEquals(0xFF2A241EL, argb(dark.bottomBarSolid))
    }
    @Test fun bottomBarShadowStaysLight() {
        // Issue #145：胶囊下方灰影过重，下移 3dp、模糊 6dp；
        // #551 亮黑 8% 调淡 5%，暗黑 6% 评估保留，栏高底距不变
        assertEquals(3f, WenwenTokens.BottomBar.shadowOffsetY.value)
        assertEquals(6f, WenwenTokens.BottomBar.shadowBlur.value)
        assertEquals(0x0D / 255f, WenwenTokens.lightColors.bottomBarShadow.alpha, 0.001f)
        assertEquals(0x0F / 255f, WenwenTokens.darkColors.bottomBarShadow.alpha, 0.001f)
        assertEquals(64f, WenwenTokens.BottomBar.height.value)
        assertEquals(12f, WenwenTokens.BottomBar.bottomMargin.value)
    }
    @Test fun overlayBaseIsPureBlackBothThemes() {
        // Issue #578 片1：FanMenu 聚光压暗与弧盘阴影原用 Color.Black
        // 动态 alpha，等值承接为 overlayBase 语义基色，零视觉差异；
        // alpha 仍由调用点令牌/进度给，基色本身不透明纯黑。
        assertEquals(1f, WenwenTokens.lightColors.overlayBase.alpha, 0.001f)
        assertEquals(1f, WenwenTokens.darkColors.overlayBase.alpha, 0.001f)
        assertEquals(
            WenwenTokens.lightColors.overlayBase,
            WenwenTokens.darkColors.overlayBase,
        )
        assertEquals(0f, WenwenTokens.lightColors.overlayBase.red, 0.001f)
        assertEquals(0f, WenwenTokens.lightColors.overlayBase.green, 0.001f)
        assertEquals(0f, WenwenTokens.lightColors.overlayBase.blue, 0.001f)
    }
    @Test fun outlineTokensRecalibratedBothThemes() {
        // Issue #611 片3 亮、#612 片4 暗 outlineSubtle/Strong
        // 换修正值，与 bottomBarBorder/surfaceMuted 脱钩
        // （玻璃边与图标底各走各的）。switchTrackOff 亮暗
        // 冻结现值（无参考元素，登记未验证）。
        fun argb(c: androidx.compose.ui.graphics.Color): Long =
            (c.alpha * 255).toLong().shl(24) or (c.red * 255).toLong().shl(16) or
                (c.green * 255).toLong().shl(8) or (c.blue * 255).toLong()
        assertEquals(0xFFEFE3E1L, argb(WenwenTokens.lightColors.outlineSubtle))
        assertEquals(0xFFE4D5D2L, argb(WenwenTokens.lightColors.outlineStrong))
        assertEquals(0xFF4A423BL, argb(WenwenTokens.darkColors.outlineSubtle))
        assertEquals(0xFF5D534AL, argb(WenwenTokens.darkColors.outlineStrong))
        assertEquals(0x1A111111L, argb(WenwenTokens.lightColors.switchTrackOff))
        assertEquals(0x33F3EDE4L, argb(WenwenTokens.darkColors.switchTrackOff))
        assertTrue(WenwenTokens.lightColors.outlineSubtle != WenwenTokens.lightColors.outlineStrong)
        assertTrue(WenwenTokens.darkColors.outlineSubtle != WenwenTokens.darkColors.outlineStrong)
    }
    @Test fun dangerEqualsFormerM3ErrorAndContrastPasses() {
        // Issue #578 片3 danger 语义、#611 片3 亮换修正值
        // #C0392B、#612 片4 暗 #F2B8B5 不变未验证；对页面底与卡面对比度
        // 亮暗均不低于 4.5:1。
        fun argb(c: androidx.compose.ui.graphics.Color): Long =
            (c.alpha * 255).toLong().shl(24) or (c.red * 255).toLong().shl(16) or
                (c.green * 255).toLong().shl(8) or (c.blue * 255).toLong()
        assertEquals(0xFFC0392BL, argb(WenwenTokens.lightColors.danger))
        assertEquals(0xFFF2B8B5L, argb(WenwenTokens.darkColors.danger))
        fun contrast(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Float {
            val (hi, lo) = maxOf(a.luminance(), b.luminance()) to minOf(a.luminance(), b.luminance())
            return (hi + 0.05f) / (lo + 0.05f)
        }
        for (colors in listOf(WenwenTokens.lightColors, WenwenTokens.darkColors)) {
            assertTrue(contrast(colors.danger, colors.pageBackground) >= 4.5f)
            assertTrue(contrast(colors.danger, colors.surface) >= 4.5f)
        }
    }
    @Test fun lightLockedAndDarkPaletteRecalibrated() {
        // Issue #611 片3 亮、#612 片4 暗换 #606 确认修正色板，
        // 组件字段单源等值指向语义字段（旧名片6 #614 已删）；亮色
        // 修正表锁定防漂移，暗色 54 字段全表断言新值。
        fun argb(c: androidx.compose.ui.graphics.Color): Long =
            (c.alpha * 255).toLong().shl(24) or (c.red * 255).toLong().shl(16) or
                (c.green * 255).toLong().shl(8) or (c.blue * 255).toLong()
        val light = WenwenTokens.lightColors
        val expectedLight = mapOf(
            "pageBackground" to 0xFFFEF4F5L, "surface" to 0xFFFFFFFFL,
            "productCardBackground" to 0xFFFFFFFFL, "surfaceRaised" to 0xFFFFFFFFL,
            "surfaceMuted" to 0xFFF7F2F0L, "photoBackdrop" to 0xFFFBF6F3L,
            "selectedWash" to 0xFFFBECEBL, "textPrimary" to 0xFF1D1718L,
            "textSecondary" to 0xFF7D7370L, "accent" to 0xFFFF8493L,
            "primaryGradientStart" to 0xFFFFA3AEL, "primaryGradientEnd" to 0xFFFF7A8AL,
            "addGradientStart" to 0xFFFFB6BFL, "addGradientEnd" to 0xFFFF93A2L,
            "onAccent" to 0xFFFFFFFFL, "accentStrong" to 0xFFD34E67L,
            "accentSoft" to 0xFFFFE4E6L, "aiStrip" to 0xFFFFE7EAL,
            "outlineSubtle" to 0xFFEFE3E1L, "outlineStrong" to 0xFFE4D5D2L,
            "selectedBorder" to 0xFFF6A8B2L, "danger" to 0xFFC0392BL,
        )
        val lightByName = mapOf(
            "pageBackground" to light.pageBackground, "surface" to light.surface,
            "productCardBackground" to light.productCardBackground,
            "surfaceRaised" to light.surfaceRaised, "surfaceMuted" to light.surfaceMuted,
            "photoBackdrop" to light.photoBackdrop, "selectedWash" to light.selectedWash,
            "textPrimary" to light.textPrimary, "textSecondary" to light.textSecondary,
            "accent" to light.accent, "primaryGradientStart" to light.primaryGradientStart,
            "primaryGradientEnd" to light.primaryGradientEnd,
            "addGradientStart" to light.addGradientStart,
            "addGradientEnd" to light.addGradientEnd, "onAccent" to light.onAccent,
            "accentStrong" to light.accentStrong, "accentSoft" to light.accentSoft,
            "aiStrip" to light.aiStrip, "outlineSubtle" to light.outlineSubtle,
            "outlineStrong" to light.outlineStrong, "selectedBorder" to light.selectedBorder,
            "danger" to light.danger,
        )
        for ((name, value) in expectedLight) {
            assertEquals(name, value, argb(lightByName.getValue(name)))
        }
        // 组件字段亮值单源等值关系（不留双源字面量，#614 收口）。
        assertEquals(light.accent, light.primaryButton)
        assertEquals(light.accent, light.shadowAccent)
        assertEquals(light.onAccent, light.onPrimaryButton)
        assertEquals(light.accentSoft, light.chipSelected)
        assertEquals(light.accentSoft, light.stateSelected)
        assertEquals(light.accentStrong, light.onChipSelected)
        assertEquals(light.accentStrong, light.onStateSelected)
        assertEquals(light.surfaceMuted, light.settingsSegmentTrack)
        assertEquals(light.surface, light.settingsCardSurface)
        assertEquals(light.textSecondary, light.bottomBarUnselected)
        // 冻结项亮值不动：开关、天气胶囊、毛玻璃、图示固定驼色。
        assertEquals(0xFFFCE4E9L, argb(light.weatherCapsuleBackground))
        assertEquals(0xCCFFFFFFL, argb(light.bottomBarGlass))
        assertEquals(0xFFB98A5EL, argb(WenwenTokens.IllustrationColors.camel))
        // 对比度逐对（#606 实测口径）；白字例外如实断言数值不达标。
        fun contrast(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Float {
            val (hi, lo) = maxOf(a.luminance(), b.luminance()) to minOf(a.luminance(), b.luminance())
            return (hi + 0.05f) / (lo + 0.05f)
        }
        assertEquals(16.39f, contrast(light.textPrimary, light.pageBackground), 0.05f)
        assertEquals(4.61f, contrast(light.textSecondary, light.surface), 0.05f)
        assertEquals(4.15f, contrast(light.accentStrong, light.surface), 0.05f)
        assertEquals(3.46f, contrast(light.accentStrong, light.accentSoft), 0.05f)
        assertTrue(contrast(light.danger, light.surface) >= 4.5f)
        assertEquals(2.34f, contrast(light.onAccent, light.accent), 0.05f)
        assertEquals(2.50f, contrast(light.onAccent, light.primaryGradientEnd), 0.05f)
        assertTrue(contrast(light.onAccent, light.accent) < 4.5f)
        // 渐变渲染：亮暗均走渐变（片3 亮/片4 暗启用）。
        assertTrue(light.primaryBrush() !is androidx.compose.ui.graphics.SolidColor)
        assertTrue(light.addBrush() !is androidx.compose.ui.graphics.SolidColor)
        assertTrue(WenwenTokens.darkColors.primaryBrush() !is androidx.compose.ui.graphics.SolidColor)
        assertTrue(WenwenTokens.darkColors.addBrush() !is androidx.compose.ui.graphics.SolidColor)
        // 暗色对比度逐对（#606 实测口径）；奶油字例外数值断言。
        val darkC = WenwenTokens.darkColors
        assertEquals(13.77f, contrast(darkC.textPrimary, darkC.pageBackground), 0.05f)
        assertEquals(10.60f, contrast(darkC.textPrimary, darkC.surface), 0.05f)
        assertEquals(4.80f, contrast(darkC.textSecondary, darkC.surface), 0.05f)
        assertEquals(4.74f, contrast(darkC.accentStrong, darkC.surface), 0.05f)
        assertEquals(4.37f, contrast(darkC.accentStrong, darkC.accentSoft), 0.05f)
        assertEquals(3.21f, contrast(darkC.onAccent, darkC.accent), 0.05f)
        assertEquals(3.43f, contrast(darkC.onAccent, darkC.primaryGradientEnd), 0.05f)
        assertTrue(contrast(darkC.onAccent, darkC.accent) < 4.5f)
        // 组件字段暗值单源等值关系（不留双源字面量，#614 收口）。
        assertEquals(darkC.accent, darkC.primaryButton)
        assertEquals(darkC.accent, darkC.shadowAccent)
        assertEquals(darkC.onAccent, darkC.onPrimaryButton)
        assertEquals(darkC.onAccent, darkC.onBottomBarAdd)
        assertEquals(darkC.onAccent, darkC.bottomBarAddBorder)
        assertEquals(darkC.accentSoft, darkC.chipSelected)
        assertEquals(darkC.accentSoft, darkC.stateSelected)
        assertEquals(darkC.accentStrong, darkC.onChipSelected)
        assertEquals(darkC.accentStrong, darkC.onStateSelected)
        assertEquals(darkC.surfaceMuted, darkC.settingsSegmentTrack)
        assertEquals(darkC.surface, darkC.settingsCardSurface)
        assertEquals(darkC.surface, darkC.productCardBackground)
        assertEquals(darkC.textSecondary, darkC.bottomBarUnselected)
        // 暗色 54 字段全表（片4 修正值加片5 实心栏，片6 删旧名后）。
        val dark = WenwenTokens.darkColors
        val expectedDark = mapOf(
            "pageBackground" to 0xFF28221DL,
            "surface" to 0xFF3B352FL,
            "outlineSubtle" to 0xFF4A423BL,
            "outlineStrong" to 0xFF5D534AL,
            "switchTrackOff" to 0x33F3EDE4L,
            "textPrimary" to 0xFFF7EFE3L,
            "textSecondary" to 0xFFAEA196L,
            "primaryButton" to 0xFFCD7049L,
            "onPrimaryButton" to 0xFFFFF4E1L,
            "danger" to 0xFFF2B8B5L,
            "dangerContainer" to 0xFF8C1D18L,
            "onDangerContainer" to 0xFFF9DEDCL,
            "productCardBackground" to 0xFF3B352FL,
            "photoBackdrop" to 0xFF453D36L,
            "bottomBarGlass" to 0xCC3A3129L,
            "bottomBarBorder" to 0x33F3EDE4L,
            "bottomBarUnselected" to 0xFFAEA196L,
            "bottomBarPill" to 0x33CD7049L,
            "bottomBarPillPressed" to 0x42CD7049L,
            "onBottomBarAdd" to 0xFFFFF4E1L,
            "bottomBarAddBorder" to 0xFFFFF4E1L,
            "drawerScrim" to 0x52000000L,
            "overlayBase" to 0xFF000000L,
            "bottomBarShadow" to 0x0F000000L,
            "bottomBarSolid" to 0xFF2A241EL,
            "bottomBarSolidBorder" to 0xFF4A423BL,
            "bottomBarSolidPill" to 0xFF533423L,
            "bottomBarSolidPillPressed" to 0xFF63402BL,
            "bottomBarSolidSelected" to 0xFFDE8F66L,
            "bottomBarSolidUnselected" to 0xFFAEA196L,
            "chipSelected" to 0xFF533423L,
            "onChipSelected" to 0xFFDE8F66L,
            "stateSelected" to 0xFF533423L,
            "onStateSelected" to 0xFFDE8F66L,
            "settingsCardSurface" to 0xFF3B352FL,
            "settingsSegmentTrack" to 0xFF4A423AL,
            "settingsSwitchThumb" to 0xFFF0E6D6L,
            "imageBadgeBackground" to 0x52000000L,
            "onImageBadge" to 0xEBFFFFFFL,
            "weatherCapsuleBackground" to 0xFFFCE4E9L,
            "accent" to 0xFFCD7049L,
            "accentStrong" to 0xFFDE8F66L,
            "accentSoft" to 0xFF533423L,
            "onAccent" to 0xFFFFF4E1L,
            "surfaceRaised" to 0xFF453D36L,
            "surfaceMuted" to 0xFF4A423AL,
            "selectedWash" to 0xFF4C4039L,
            "aiStrip" to 0xFF453228L,
            "selectedBorder" to 0xFFB57553L,
            "shadowAccent" to 0xFFCD7049L,
            "primaryGradientStart" to 0xFFCD7049L,
            "primaryGradientEnd" to 0xFFC96A44L,
            "addGradientStart" to 0xFFCD7049L,
            "addGradientEnd" to 0xFFC66A45L,
        )
        val darkByName = mapOf(
            "pageBackground" to dark.pageBackground, "surface" to dark.surface,
            "outlineSubtle" to dark.outlineSubtle,
            "outlineStrong" to dark.outlineStrong, "switchTrackOff" to dark.switchTrackOff,
            "textPrimary" to dark.textPrimary, "textSecondary" to dark.textSecondary,
            "primaryButton" to dark.primaryButton, "onPrimaryButton" to dark.onPrimaryButton,
            "danger" to dark.danger, "dangerContainer" to dark.dangerContainer,
            "onDangerContainer" to dark.onDangerContainer,
            "productCardBackground" to dark.productCardBackground,
            "photoBackdrop" to dark.photoBackdrop, "bottomBarGlass" to dark.bottomBarGlass,
            "bottomBarBorder" to dark.bottomBarBorder,
            "bottomBarUnselected" to dark.bottomBarUnselected,
            "bottomBarPill" to dark.bottomBarPill,
            "bottomBarPillPressed" to dark.bottomBarPillPressed,
            "onBottomBarAdd" to dark.onBottomBarAdd,
            "bottomBarAddBorder" to dark.bottomBarAddBorder, "drawerScrim" to dark.drawerScrim,
            "overlayBase" to dark.overlayBase, "bottomBarShadow" to dark.bottomBarShadow,
            "bottomBarSolid" to dark.bottomBarSolid,
            "bottomBarSolidBorder" to dark.bottomBarSolidBorder,
            "bottomBarSolidPill" to dark.bottomBarSolidPill,
            "bottomBarSolidPillPressed" to dark.bottomBarSolidPillPressed,
            "bottomBarSolidSelected" to dark.bottomBarSolidSelected,
            "bottomBarSolidUnselected" to dark.bottomBarSolidUnselected,
            "chipSelected" to dark.chipSelected, "onChipSelected" to dark.onChipSelected,
            "stateSelected" to dark.stateSelected, "onStateSelected" to dark.onStateSelected,
            "settingsCardSurface" to dark.settingsCardSurface,
            "settingsSegmentTrack" to dark.settingsSegmentTrack,
            "settingsSwitchThumb" to dark.settingsSwitchThumb,
            "imageBadgeBackground" to dark.imageBadgeBackground,
            "onImageBadge" to dark.onImageBadge,
            "weatherCapsuleBackground" to dark.weatherCapsuleBackground,
            "accent" to dark.accent, "accentStrong" to dark.accentStrong,
            "accentSoft" to dark.accentSoft, "onAccent" to dark.onAccent,
            "surfaceRaised" to dark.surfaceRaised, "surfaceMuted" to dark.surfaceMuted,
            "selectedWash" to dark.selectedWash, "aiStrip" to dark.aiStrip,
            "selectedBorder" to dark.selectedBorder, "shadowAccent" to dark.shadowAccent,
            "primaryGradientStart" to dark.primaryGradientStart,
            "primaryGradientEnd" to dark.primaryGradientEnd,
            "addGradientStart" to dark.addGradientStart,
            "addGradientEnd" to dark.addGradientEnd,
        )
        assertEquals(expectedDark.size, darkByName.size)
        for ((name, value) in expectedDark) {
            assertEquals(name, value, argb(darkByName.getValue(name)))
        }
    }
    @Test fun legacyNamesGoneAndContrastPairsPerBackground() {
        // Issue #614 片6：旧名字段不存在（反射枚举 ColorTokens
        // 字段名，54 档），图示驼色走 IllustrationColors 固定板。
        val names = WenwenTokens.ColorTokens::class.java.declaredFields
            .filter { !it.name.contains("$") && it.name != "Companion" }
            .map { it.name }.toSet()
        assertEquals(54, names.size)
        for (legacy in listOf("accentCamel", "accentPink", "iconBackground",
            "bottomBarAdd", "accentSoftPressed")) {
            assertTrue(legacy, legacy !in names)
        }
        // 对比度逐对（#614）：文字与实际底组合逐对断言实测值；
        // 达 4.5 的组合另断言达标，不达的如实数值断言并登记
        // 例外（参考图口径或次级字不上浅底），不降阈值假装。
        fun contrast(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Float {
            val (hi, lo) = maxOf(a.luminance(), b.luminance()) to minOf(a.luminance(), b.luminance())
            return (hi + 0.05f) / (lo + 0.05f)
        }
        val light = WenwenTokens.lightColors
        val dark = WenwenTokens.darkColors
        // 主字对各底：亮暗均达标。
        for ((c, expected) in listOf(
            light to listOf(15.92f, 14.72f, 15.40f, 15.04f, 17.68f),
            dark to listOf(8.64f, 9.78f, 8.77f, 10.58f, 9.33f),
        )) {
            val backs = listOf(c.surfaceMuted, c.accentSoft, c.selectedWash,
                c.aiStrip, c.surfaceRaised)
            for ((back, value) in backs.zip(expected)) {
                assertEquals(value, contrast(c.textPrimary, back), 0.05f)
                assertTrue(contrast(c.textPrimary, back) >= 4.5f)
            }
            assertTrue(contrast(c.textPrimary, c.settingsSegmentTrack) >= 4.5f)
            assertTrue(contrast(c.onDangerContainer, c.dangerContainer) >= 4.5f)
            assertTrue(contrast(c.danger, c.surfaceMuted) >= 4.5f)
        }
        // 次级字对浅底不达 4.5：数值断言登记，次级字只上
        // pageBackground/surface（亮页底 4.27 例外已断言）。
        assertEquals(4.15f, contrast(light.textSecondary, light.surfaceMuted), 0.05f)
        assertEquals(3.84f, contrast(light.textSecondary, light.accentSoft), 0.05f)
        assertEquals(4.01f, contrast(light.textSecondary, light.selectedWash), 0.05f)
        assertEquals(3.92f, contrast(light.textSecondary, light.aiStrip), 0.05f)
        assertEquals(3.91f, contrast(dark.textSecondary, dark.surfaceMuted), 0.05f)
        assertEquals(4.43f, contrast(dark.textSecondary, dark.accentSoft), 0.05f)
        assertEquals(3.97f, contrast(dark.textSecondary, dark.selectedWash), 0.05f)
        assertEquals(4.79f, contrast(dark.textSecondary, dark.aiStrip), 0.05f)
        // 强调小字对各底与底栏栏体逐对。
        assertEquals(3.85f, contrast(light.accentStrong, light.pageBackground), 0.05f)
        assertEquals(3.62f, contrast(light.accentStrong, light.selectedWash), 0.05f)
        assertEquals(3.53f, contrast(light.accentStrong, light.aiStrip), 0.05f)
        assertEquals(6.15f, contrast(dark.accentStrong, dark.pageBackground), 0.05f)
        assertEquals(3.92f, contrast(dark.accentStrong, dark.selectedWash), 0.05f)
        assertEquals(4.73f, contrast(dark.accentStrong, dark.aiStrip), 0.05f)
        assertEquals(4.15f, contrast(light.bottomBarSolidSelected, light.bottomBarSolid), 0.05f)
        assertEquals(4.61f, contrast(light.bottomBarSolidUnselected, light.bottomBarSolid), 0.05f)
        assertEquals(3.46f, contrast(light.bottomBarSolidSelected, light.bottomBarSolidPill), 0.05f)
        assertEquals(6.01f, contrast(dark.bottomBarSolidSelected, dark.bottomBarSolid), 0.05f)
        assertEquals(6.09f, contrast(dark.bottomBarSolidUnselected, dark.bottomBarSolid), 0.05f)
        assertEquals(4.37f, contrast(dark.bottomBarSolidSelected, dark.bottomBarSolidPill), 0.05f)
        // 天气胶囊无文字消费者（只有图标），不作文字对比度断言；
        // 冻结浅粉暗协调性归 #467，未验证不写成达标。
        assertEquals(light.weatherCapsuleBackground, dark.weatherCapsuleBackground)
    }
    @Test fun m3MappingAndDangerWiringEqualBaseline() {
        // Issue #610 片2：M3 映射逐角色核消费者后等值接线。
        // primary 保持 primaryButton（切 accent 会改对话框
        // TextButton 色，归换色片）；secondary/tertiary 等值改指
        // accentStrong/accentSoft；danger 四角色接线，容器对
        // 等值承接基线 M3 默认实值（tona 探针实测当前 BOM 默认
        // errorContainer/onErrorContainer）；无消费者角色保留
        // M3 默认未接线，断言防意外改动。danger 亮值本片不变。
        fun argb(c: androidx.compose.ui.graphics.Color): Long =
            (c.alpha * 255).toLong().shl(24) or (c.red * 255).toLong().shl(16) or
                (c.green * 255).toLong().shl(8) or (c.blue * 255).toLong()
        assertEquals(0xFFF9DEDCL, argb(WenwenTokens.lightColors.dangerContainer))
        assertEquals(0xFF410E0BL, argb(WenwenTokens.lightColors.onDangerContainer))
        assertEquals(0xFF8C1D18L, argb(WenwenTokens.darkColors.dangerContainer))
        assertEquals(0xFFF9DEDCL, argb(WenwenTokens.darkColors.onDangerContainer))
        fun contrast(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Float {
            val (hi, lo) = maxOf(a.luminance(), b.luminance()) to minOf(a.luminance(), b.luminance())
            return (hi + 0.05f) / (lo + 0.05f)
        }
        for (dark in listOf(false, true)) {
            val colors = if (dark) WenwenTokens.darkColors else WenwenTokens.lightColors
            val scheme = wenwenColorScheme(dark)
            val base = if (dark) darkColorScheme() else lightColorScheme()
            assertEquals(colors.primaryButton, scheme.primary)
            assertEquals(colors.onPrimaryButton, scheme.onPrimary)
            assertEquals(colors.pageBackground, scheme.background)
            assertEquals(colors.textPrimary, scheme.onBackground)
            assertEquals(colors.surface, scheme.surface)
            assertEquals(colors.textPrimary, scheme.onSurface)
            assertEquals(colors.textSecondary, scheme.onSurfaceVariant)
            assertEquals(colors.accentStrong, scheme.secondary)
            assertEquals(colors.accentSoft, scheme.tertiary)
            assertEquals(colors.danger, scheme.error)
            assertEquals(colors.pageBackground, scheme.onError)
            assertEquals(colors.dangerContainer, scheme.errorContainer)
            assertEquals(colors.onDangerContainer, scheme.onErrorContainer)
            assertEquals(colors.surface, scheme.surfaceContainerLow)
            assertEquals(colors.surfaceRaised, scheme.surfaceContainer)
            assertEquals(colors.surfaceRaised, scheme.surfaceContainerHigh)
            assertEquals(colors.surface, scheme.surfaceTint)
            // 未接线角色保持 M3 默认（无消费者或映射会改观感）。
            assertEquals(base.primaryContainer, scheme.primaryContainer)
            assertEquals(base.onPrimaryContainer, scheme.onPrimaryContainer)
            assertEquals(base.secondaryContainer, scheme.secondaryContainer)
            assertEquals(base.onSecondaryContainer, scheme.onSecondaryContainer)
            assertEquals(base.tertiaryContainer, scheme.tertiaryContainer)
            assertEquals(base.onTertiaryContainer, scheme.onTertiaryContainer)
            assertEquals(base.onSecondary, scheme.onSecondary)
            assertEquals(base.onTertiary, scheme.onTertiary)
            assertEquals(base.surfaceVariant, scheme.surfaceVariant)
            assertEquals(base.outline, scheme.outline)
            assertEquals(base.outlineVariant, scheme.outlineVariant)
            assertEquals(base.inverseSurface, scheme.inverseSurface)
            assertEquals(base.inverseOnSurface, scheme.inverseOnSurface)
            assertEquals(base.inversePrimary, scheme.inversePrimary)
            assertEquals(base.scrim, scheme.scrim)
            assertEquals(base.surfaceContainerLowest, scheme.surfaceContainerLowest)
            assertEquals(base.surfaceContainerHighest, scheme.surfaceContainerHighest)
            assertTrue(contrast(colors.pageBackground, colors.danger) >= 4.5f)
            assertTrue(contrast(colors.onDangerContainer, colors.dangerContainer) >= 4.5f)
        }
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

    @Test fun headerTokensSchemeC() {
        // Issue #401 方案 C： 一级 24sp 左对齐总高 64（8+56），
        // 二级 15sp 居中顶栏 52（8+44，#524 三档），边距 16，返回 22/44，
        // 天气图标 24、胶囊视觉 40 热区 48，胶囊底亮暗同浅粉。
        assertEquals(24f, WenwenTokens.Typography.headerPrimaryTitle.fontSize.value)
        assertEquals(30f, WenwenTokens.Typography.headerPrimaryTitle.lineHeight.value)
        assertEquals(13f, WenwenTokens.Typography.headerPrimarySubtitle.fontSize.value)
        assertEquals(17f, WenwenTokens.Typography.headerPrimarySubtitle.lineHeight.value)
        assertEquals(15f, WenwenTokens.Typography.headerSecondaryTitle.fontSize.value)
        assertEquals(19f, WenwenTokens.Typography.headerSecondaryTitle.lineHeight.value)
        assertEquals(13f, WenwenTokens.Typography.headerSecondarySubtitle.fontSize.value)
        assertEquals(17f, WenwenTokens.Typography.headerSecondarySubtitle.lineHeight.value)
        assertEquals(8f, WenwenTokens.Header.topInset.value)
        assertEquals(16f, WenwenTokens.Header.sideMargin.value)
        assertEquals(64f, (WenwenTokens.Header.topInset +
            WenwenTokens.Header.primaryContentHeight).value)
        assertEquals(52f, (WenwenTokens.Header.topInset +
            WenwenTokens.Header.secondaryTitleRowHeight).value)
        assertEquals(14f, WenwenTokens.Header.secondarySubtitleGap.value)
        assertEquals(22f, WenwenTokens.Header.backIconSize.value)
        assertTrue(WenwenTokens.Header.backTouchSize.value >= 44f)
        assertEquals(24f, WenwenTokens.Header.weatherIconSize.value)
        assertEquals(40f, WenwenTokens.Header.weatherCapsuleHeight.value)
        assertEquals(48f, WenwenTokens.Header.weatherTouchHeight.value)
        assertEquals(
            WenwenTokens.lightColors.weatherCapsuleBackground,
            WenwenTokens.darkColors.weatherCapsuleBackground,
        )
        // titleLarge 三档收敛归标题档 24sp（#524）
        assertEquals(24f, WenwenTokens.Typography.titleLarge.fontSize.value)
    }

    @Test fun tokenSlice0TiersKeepValues() {
        // Issue #425 第三步片 0 令牌先行（第二步映射锁定）：只加档与
        // 正名不改值，零像素预期。labelLine 同值承接 22 处
        // lineHeight=14 裸 copy；smallSurface 是 searchField 正名
        // 同值 12dp；contentGap 16dp 与 iconSmall 16dp 是 14dp
        // 间距/图标收敛目标档，本片不替换页面调用处。
        assertEquals(13f, WenwenTokens.Typography.labelLine.fontSize.value)
        assertEquals(17f, WenwenTokens.Typography.labelLine.lineHeight.value)
        assertEquals(FontFamily.SansSerif, WenwenTokens.Typography.labelLine.fontFamily)
        assertEquals(FontWeight.Normal, WenwenTokens.Typography.labelLine.fontWeight)
        assertEquals(13f, WenwenTokens.Typography.label.fontSize.value)
        assertEquals(RoundedCornerShape(12.dp), WenwenTokens.Radius.smallSurface)
        assertEquals(16f, WenwenTokens.Spacing.contentGap.value)
        assertEquals(12f, WenwenTokens.Spacing.cardGap.value)
        assertEquals(16f, WenwenTokens.Size.iconSmall.value)
        // 末片删档后 14 档不存在（编译期保证），保留语义令牌不删
        assertEquals(14f, WenwenTokens.Header.secondarySubtitleGap.value)
        assertEquals(17f, WenwenTokens.Typography.headerSecondarySubtitle.lineHeight.value)
    }

    @Test fun bottomBarComponentDurationsKeepBaseline() {
        // Issue #385 语义裁决：药丸滑动与按压反馈同为 160ms 但分开命名，
        // 沿用 test.33 真机基线，不为凑五档改 200。
        assertEquals(160, WenwenTokens.Motion.bottomBarPillMs)
        assertEquals(160, WenwenTokens.Motion.bottomBarPressMs)
    }

    @Test fun typographyFontSizesAreThreeTiers() {
        // Issue #524 字号三档收敛、#577 1a 字阶复合化：反射枚举
        // Typography 全部 TextStyle 语义档，字号只许 24/15/13，
        // 分布 3/19/32 共 54 档（新增 5 个复合档、删除 6 个无调用
        // 档）；新增语义档须有意改本断言与迁移登记，不许静默加档。
        val styles = WenwenTokens.Typography::class.java.declaredFields
            .filter { it.type == TextStyle::class.java }
            .map { it.isAccessible = true; it.get(WenwenTokens.Typography) as TextStyle }
        assertEquals(54, styles.size)
        val bySize = styles.groupingBy { it.fontSize.value }.eachCount()
        assertEquals(mapOf(24f to 3, 15f to 19, 13f to 32), bySize)
        // 39 档带行高、15 档无行高（无行高不强行补齐，#577）；
        // letterSpacing 全档未指定（中文不加非零字距、不写 0.sp）。
        assertEquals(39, styles.count { it.lineHeight.isSpecified })
        assertTrue(styles.none { it.letterSpacing.isSpecified })
    }

    @Test fun compoundTypeStylesEqualBaseCopyWeight() {
        // Issue #577 1a：复合档与「基底档 copy 固定字重」逐字段相等，
        // 1b 迁移零视觉差异的机器依据；任一档改值先改本断言登记。
        val type = WenwenTokens.Typography
        assertEquals(type.body.copy(fontWeight = FontWeight.Medium), type.bodyMedium)
        assertEquals(type.body.copy(fontWeight = FontWeight.SemiBold), type.bodyStrong)
        assertEquals(type.titleSmall.copy(fontWeight = FontWeight.SemiBold), type.bodyStrong)
        assertEquals(type.caption.copy(fontWeight = FontWeight.SemiBold), type.captionStrong)
        assertEquals(type.labelLarge.copy(fontWeight = FontWeight.SemiBold), type.captionStrong)
        assertEquals(type.bodyLine.copy(fontWeight = FontWeight.SemiBold), type.bodyLineStrong)
        assertEquals(
            type.captionDense.copy(fontWeight = FontWeight.SemiBold),
            type.captionDenseStrong,
        )
    }
}
