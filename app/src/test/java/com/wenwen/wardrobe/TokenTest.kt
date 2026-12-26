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
    @Test fun outlineTokensEqualBorrowedValues() {
        // Issue #578 片2：outlineSubtle 等值承接 bottomBarBorder、
        // outlineStrong 等值承接 iconBackground 描边值、
        // switchTrackOff 等值承接开关轨原借值，零视觉差异；
        // 两档值不同不并档，底栏专属 bottomBarBorder 保留。
        assertEquals(WenwenTokens.lightColors.bottomBarBorder, WenwenTokens.lightColors.outlineSubtle)
        assertEquals(WenwenTokens.darkColors.bottomBarBorder, WenwenTokens.darkColors.outlineSubtle)
        assertEquals(WenwenTokens.lightColors.iconBackground, WenwenTokens.lightColors.outlineStrong)
        assertEquals(WenwenTokens.darkColors.iconBackground, WenwenTokens.darkColors.outlineStrong)
        assertEquals(WenwenTokens.lightColors.outlineSubtle, WenwenTokens.lightColors.switchTrackOff)
        assertEquals(WenwenTokens.darkColors.outlineSubtle, WenwenTokens.darkColors.switchTrackOff)
        assertTrue(WenwenTokens.lightColors.outlineSubtle != WenwenTokens.lightColors.outlineStrong)
        assertTrue(WenwenTokens.darkColors.outlineSubtle != WenwenTokens.darkColors.outlineStrong)
    }
    @Test fun dangerEqualsFormerM3ErrorAndContrastPasses() {
        // Issue #578 片3：danger 等值承接迁移前 MaterialTheme
        // colorScheme.error 实际渲染值（tona 探针实测当前 BOM
        // lightColorScheme/darkColorScheme 默认 error），零视觉差异；
        // 对页面底与卡面对比度均不低于 4.5:1。
        fun argb(c: androidx.compose.ui.graphics.Color): Long =
            (c.alpha * 255).toLong().shl(24) or (c.red * 255).toLong().shl(16) or
                (c.green * 255).toLong().shl(8) or (c.blue * 255).toLong()
        assertEquals(0xFFB3261EL, argb(WenwenTokens.lightColors.danger))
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
    @Test fun semanticAccentFieldsEqualLegacyValues() {
        // Issue #609 片1：14 个语义字段等值承接旧用途，零视觉差异；
        // 换色归片3/片4，onAccent 片1 等值 onPrimaryButton 现值
        // （亮白/暗 #100E0C），未来值不在本片落码。
        for (colors in listOf(WenwenTokens.lightColors, WenwenTokens.darkColors)) {
            assertEquals(colors.accentCamel, colors.accent)
            assertEquals(colors.accentCamel, colors.accentStrong)
            assertEquals(colors.accentCamel, colors.shadowAccent)
            assertEquals(colors.accentPink, colors.accentSoft)
            assertEquals(colors.accentPink, colors.selectedBorder)
            assertEquals(colors.accentPink, colors.aiStrip)
            assertEquals(colors.onPrimaryButton, colors.onAccent)
            assertEquals(colors.surface, colors.surfaceRaised)
            assertEquals(colors.surface, colors.selectedWash)
            assertEquals(colors.iconBackground, colors.surfaceMuted)
            assertEquals(colors.primaryButton, colors.primaryGradientStart)
            assertEquals(colors.primaryButton, colors.primaryGradientEnd)
            assertEquals(colors.bottomBarAdd, colors.addGradientStart)
            assertEquals(colors.bottomBarAdd, colors.addGradientEnd)
        }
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
            assertEquals(colors.onAccent, scheme.onError)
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
            assertTrue(contrast(colors.onAccent, colors.danger) >= 4.5f)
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
