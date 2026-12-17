package com.wenwen.wardrobe.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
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
    // 系统栏图标亮暗跟随当前主题：亮色深图标，暗色浅图标。
    // 以后加手动亮暗切换时，这里会自动跟上，不依赖系统深浅色。
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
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
