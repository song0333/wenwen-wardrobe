package com.wenwen.wardrobe

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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

    @Test fun headerTokensSchemeC() {
        // Issue #401 方案 C： 一级 24sp 左对齐总高 64（8+56），
        // 二级 17sp 居中顶栏 52（8+44），边距 16，返回 22/44，
        // 天气图标 24、胶囊视觉 40 热区 48，胶囊底亮暗同浅粉。
        assertEquals(24f, WenwenTokens.Typography.headerPrimaryTitle.fontSize.value)
        assertEquals(30f, WenwenTokens.Typography.headerPrimaryTitle.lineHeight.value)
        assertEquals(11.5f, WenwenTokens.Typography.headerPrimarySubtitle.fontSize.value)
        assertEquals(15f, WenwenTokens.Typography.headerPrimarySubtitle.lineHeight.value)
        assertEquals(17f, WenwenTokens.Typography.headerSecondaryTitle.fontSize.value)
        assertEquals(22f, WenwenTokens.Typography.headerSecondaryTitle.lineHeight.value)
        assertEquals(10.5f, WenwenTokens.Typography.headerSecondarySubtitle.fontSize.value)
        assertEquals(14f, WenwenTokens.Typography.headerSecondarySubtitle.lineHeight.value)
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
        // titleLarge 不全局改值冒充统一，内容标题继续 28sp
        assertEquals(28f, WenwenTokens.Typography.titleLarge.fontSize.value)
    }

    @Test fun token14StepKeepsCurrentValues() {
        // Issue #425 三步第一步补档：cardMedium=14dp、bodySmall=14sp
        // 与现行裸值同值，本步不替换调用处，界面零差异；
        // 既有档位数值不动，完整替换与收敛在第三步。
        assertEquals(RoundedCornerShape(14.dp), WenwenTokens.Radius.cardMedium)
        assertEquals(14f, WenwenTokens.Typography.bodySmall.fontSize.value)
        assertEquals(FontFamily.SansSerif, WenwenTokens.Typography.bodySmall.fontFamily)
        assertEquals(FontWeight.Normal, WenwenTokens.Typography.bodySmall.fontWeight)
        assertEquals(15f, WenwenTokens.Typography.body.fontSize.value)
        assertEquals(13f, WenwenTokens.Typography.caption.fontSize.value)
        assertEquals(RoundedCornerShape(16.dp), WenwenTokens.Radius.cardSmall)
        assertEquals(RoundedCornerShape(12.dp), WenwenTokens.Radius.smallSurface)
    }

    @Test fun tokenSlice0TiersKeepValues() {
        // Issue #425 第三步片 0 令牌先行（第二步映射锁定）：只加档与
        // 正名不改值，零像素预期。labelLine 同值承接 22 处
        // lineHeight=14 裸 copy；smallSurface 是 searchField 正名
        // 同值 12dp；contentGap 16dp 与 iconSmall 16dp 是 14dp
        // 间距/图标收敛目标档，本片不替换页面调用处。
        assertEquals(11f, WenwenTokens.Typography.labelLine.fontSize.value)
        assertEquals(14f, WenwenTokens.Typography.labelLine.lineHeight.value)
        assertEquals(FontFamily.SansSerif, WenwenTokens.Typography.labelLine.fontFamily)
        assertEquals(FontWeight.Normal, WenwenTokens.Typography.labelLine.fontWeight)
        assertEquals(11f, WenwenTokens.Typography.label.fontSize.value)
        assertEquals(RoundedCornerShape(12.dp), WenwenTokens.Radius.smallSurface)
        assertEquals(16f, WenwenTokens.Spacing.contentGap.value)
        assertEquals(12f, WenwenTokens.Spacing.cardGap.value)
        assertEquals(16f, WenwenTokens.Size.iconSmall.value)
        // 保留语义令牌不删：二级副题间距与行高 14 是定版语义值
        assertEquals(14f, WenwenTokens.Header.secondarySubtitleGap.value)
        assertEquals(14f, WenwenTokens.Typography.headerSecondarySubtitle.lineHeight.value)
    }

    @Test fun bottomBarComponentDurationsKeepBaseline() {
        // Issue #385 语义裁决：药丸滑动与按压反馈同为 160ms 但分开命名，
        // 沿用 test.33 真机基线，不为凑五档改 200。
        assertEquals(160, WenwenTokens.Motion.bottomBarPillMs)
        assertEquals(160, WenwenTokens.Motion.bottomBarPressMs)
    }
}
