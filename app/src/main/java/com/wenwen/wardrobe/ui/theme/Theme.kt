package com.wenwen.wardrobe.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.isSystemInDarkTheme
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

@Composable
fun WenwenWardrobeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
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
        )
    }
    val typography = Typography(
        headlineLarge = WenwenTokens.Typography.titleLarge,
        titleMedium = WenwenTokens.Typography.titleSmall,
        bodyMedium = WenwenTokens.Typography.body,
        bodySmall = WenwenTokens.Typography.caption,
        labelSmall = WenwenTokens.Typography.label,
    )
    // 系统栏跟随当前主题，不只跟系统深浅色：手动亮暗与系统不一致时，
    // 窗口底色和系统栏颜色必须一起切到页面底色。只切 Compose 颜色的话，
    // values / values-night 的窗口底色会留在胶囊外，亮色下就是一条轨道，
    // 暗色下就是一条亮色轨道（test.10 真机反馈）。
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val pageBackground = tokens.pageBackground.toArgb()
            WindowCompat.setDecorFitsSystemWindows(window, false)
            window.setBackgroundDrawable(ColorDrawable(pageBackground))
            window.statusBarColor = pageBackground
            window.navigationBarColor = pageBackground
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    CompositionLocalProvider(LocalWenwenColors provides tokens) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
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
