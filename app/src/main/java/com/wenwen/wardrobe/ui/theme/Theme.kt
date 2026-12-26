package com.wenwen.wardrobe.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.isSystemInDarkTheme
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WenwenWardrobeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    contentFontScalePercent: Int = ContentFontScale.DEFAULT_PERCENT,
    content: @Composable () -> Unit,
) {
    val contentFontScale = ContentFontScale.toScale(contentFontScalePercent)
    val tokens = if (darkTheme) WenwenTokens.darkColors else WenwenTokens.lightColors
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = tokens.primaryButton,
            onPrimary = tokens.onPrimaryButton,
            background = tokens.pageBackground,
            onBackground = tokens.textPrimary,
            surface = tokens.surface,
            onSurface = tokens.textPrimary,
            onSurfaceVariant = tokens.textSecondary,
            secondary = tokens.accentCamel,
            tertiary = tokens.accentPink,
            error = tokens.danger,
            // Issue #124 令牌映射第一批：弹层容器角色统一走 surface 令牌，
            // 不再漏 M3 默认紫灰。AlertDialog 用 surfaceContainerHigh、
            // DropdownMenu 用 surfaceContainer、ModalBottomSheet 用
            // surfaceContainerLow，surfaceTint 同值避免 tonal elevation 调色。
            // error 已由 danger 语义承接（Issue #578 片3，等值原 M3
            // 默认）；outline/primaryContainer 等角色暂缓，outline
            // 改浅色会明显改变描边边界，随各自消费者迁移时再映射。
            surfaceContainerLow = tokens.surface,
            surfaceContainer = tokens.surface,
            surfaceContainerHigh = tokens.surface,
            surfaceTint = tokens.surface,
        )
    } else {
        lightColorScheme(
            primary = tokens.primaryButton,
            onPrimary = tokens.onPrimaryButton,
            background = tokens.pageBackground,
            onBackground = tokens.textPrimary,
            surface = tokens.surface,
            onSurface = tokens.textPrimary,
            onSurfaceVariant = tokens.textSecondary,
            secondary = tokens.accentCamel,
            tertiary = tokens.accentPink,
            error = tokens.danger,
            surfaceContainerLow = tokens.surface,
            surfaceContainer = tokens.surface,
            surfaceContainerHigh = tokens.surface,
            surfaceTint = tokens.surface,
        )
    }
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
