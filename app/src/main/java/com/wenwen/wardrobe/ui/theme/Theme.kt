package com.wenwen.wardrobe.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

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
    CompositionLocalProvider(LocalWenwenColors provides tokens) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
