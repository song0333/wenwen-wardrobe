package com.wenwen.wardrobe.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val LocalWenwenColors = staticCompositionLocalOf { WenwenTokens.lightColors }

/** 当前是否暗色（跟随应用内手动亮暗，不只系统），亮暗双版图标资产据此选图。 */
val LocalWenwenDarkTheme = staticCompositionLocalOf { false }

/** 当前内容字体缩放倍率，内容文字据此 scaledContent，界面小字不读它。 */
val LocalContentFontScale = staticCompositionLocalOf { 1f }

/**
 * M3 角色映射（Issue #610 片2，逐角色核消费者后等值接线，零视觉差异）。
 *
 * 已映射（消费者）：primary/onPrimary=primaryButton/onPrimaryButton
 * （对话框 TextButton 文字、文本选择色；片3 亮/片4 暗 primaryButton
 * 等值 accent，对话框按钮随换色）、background/onBackground、
 * surface/onSurface、onSurfaceVariant=textSecondary（对话框正文）、
 * secondary=accentStrong（对话框图标）、
 * tertiary=accentSoft（现无明确消费者，保留既有
 * 映射不重新暴露默认色）、error=danger、onError=pageBackground
 * （片4 暗 onAccent 奶油对 danger 仅 1.57，改页底亮 5.04/暗 9.20
 * 均过 4.5，不新增 onDanger 字段，codex 方案裁决）、
 * errorContainer=dangerContainer、onErrorContainer=onDangerContainer
 * （danger 四角色接线收口，容器对等值承接基线 M3 默认实值）、
 * surfaceContainerLow=surface、surfaceContainer/surfaceContainerHigh=
 * surfaceRaised（菜单/对话框容器）、surfaceTint=surface（保持现值：改 accent 会经
 * tonal elevation 改变弹层底色，属换色，偏差登记 SPEC-CHANGELOG）。
 *
 * 未映射保留 M3 默认（当前无有效消费者或映射会改变观感，登记
 * SPEC-CHANGELOG）：primaryContainer/onPrimaryContainer、
 * secondaryContainer/onSecondaryContainer、tertiaryContainer/
 * onTertiaryContainer、onSecondary、onTertiary（无 FilledTonal/
 * Chip/FAB/导航栏等填充消费者）、surfaceVariant（Slider 非活动轨
 * 已显式、开关与胶囊自绘）、outline/outlineVariant（OutlinedTextField
 * 未聚焦边框是未迁移消费者，指 outlineStrong 会明显改变边框观感，
 * 归换色片）、inverseSurface/inverseOnSurface/inversePrimary
 * （无 Snackbar）、scrim（抽屉遮罩默认黑 32% 与 drawerScrim 等值，
 * 不统一改写）、surfaceContainerLowest/Highest、surfaceBright/Dim。
 * 页面直引 colorScheme 仍被 SCAN-COLOR-01 全禁，映射只服务框架组件。
 */
internal fun wenwenColorScheme(darkTheme: Boolean): ColorScheme {
    val tokens = if (darkTheme) WenwenTokens.darkColors else WenwenTokens.lightColors
    val base = if (darkTheme) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = tokens.primaryButton,
        onPrimary = tokens.onPrimaryButton,
        background = tokens.pageBackground,
        onBackground = tokens.textPrimary,
        surface = tokens.surface,
        onSurface = tokens.textPrimary,
        onSurfaceVariant = tokens.textSecondary,
        secondary = tokens.accentStrong,
        tertiary = tokens.accentSoft,
        error = tokens.danger,
        onError = tokens.pageBackground,
        errorContainer = tokens.dangerContainer,
        onErrorContainer = tokens.onDangerContainer,
        surfaceContainerLow = tokens.surface,
        surfaceContainer = tokens.surfaceRaised,
        surfaceContainerHigh = tokens.surfaceRaised,
        surfaceTint = tokens.surface,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WenwenWardrobeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    contentFontScalePercent: Int = ContentFontScale.DEFAULT_PERCENT,
    content: @Composable () -> Unit,
) {
    val contentFontScale = ContentFontScale.toScale(contentFontScalePercent)
    val tokens = if (darkTheme) WenwenTokens.darkColors else WenwenTokens.lightColors
    val scheme = wenwenColorScheme(darkTheme)
    val typography = Typography(
        headlineLarge = WenwenTokens.Typography.titleLarge,
        titleMedium = WenwenTokens.Typography.titleSmall,
        bodyMedium = WenwenTokens.Typography.body,
        bodySmall = WenwenTokens.Typography.caption,
        labelSmall = WenwenTokens.Typography.label,
    )
    // 窗口底色跟随当前主题，不只跟系统深浅色：手动亮暗与系统不一致时，
    // 只切 Compose 颜色的话，values / values-night 的窗口底色会留在胶囊外，
    // 形成异色轨道（test.10 真机反馈）。系统栏必须保持透明，让页面内容
    // 铺到胶囊和系统栏后面；#43 把系统栏设成不透明页面底色，只解决了
    // 异色问题，亮色下白色不透明栏本身就是白色轨道和白色遮罩（test.11 反馈）。
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val pageBackground = tokens.pageBackground.toArgb()
            WindowCompat.setDecorFitsSystemWindows(window, false)
            window.setBackgroundDrawable(ColorDrawable(pageBackground))
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.TRANSPARENT
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    // 只提供内容倍率：内容文字调用 scaledContent 缩放，界面小字与系统
    // fontScale 不动（fluxdo 口径，不改 LocalDensity 以免误伤按钮/角标/底栏）。
    CompositionLocalProvider(
        LocalWenwenColors provides tokens,
        LocalWenwenDarkTheme provides darkTheme,
        LocalContentFontScale provides contentFontScale,
    ) {
        // Issue #389：显式注入 MotionScheme.standard()，框架组件走
        // standard 档位；expressive 只经 WenwenMotion 预设给轻弹反馈，
        // 不作主题默认。页面动效只走 WenwenMotion 映射函数。
        MaterialTheme(
            colorScheme = scheme,
            typography = typography,
            motionScheme = WenwenMotion.standardScheme(),
            content = content,
        )
    }
}

private fun Context.findActivity(): Activity? {
    var context: Context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}
