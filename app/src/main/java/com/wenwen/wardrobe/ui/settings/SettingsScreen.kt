package com.wenwen.wardrobe.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.wenwen.wardrobe.ui.components.WenwenTitleBar
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.update.UpdateCard

/** 最小可用设置页。完整设置项后续按设计图补，更新入口先保持可达。 */
@Composable
fun SettingsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.pageBackground)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                ),
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = WenwenTokens.Spacing.pageMargin)
            .padding(vertical = WenwenTokens.Spacing.pageMargin),
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        WenwenTitleBar(title = "设置", subtitle = "应用更新和版本记录", onBack = onBack)
        UpdateCard()
    }
}
