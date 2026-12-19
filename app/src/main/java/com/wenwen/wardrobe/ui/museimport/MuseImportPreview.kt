package com.wenwen.wardrobe.ui.museimport

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme

@Composable
private fun MuseImportPreviewContent() {
    val colors = LocalWenwenColors.current
    Column(
        Modifier.fillMaxSize().background(colors.pageBackground)
            .padding(horizontal = WenwenTokens.Spacing.pageMargin, vertical = 20.dp),
    ) {
        MuseImportFilterBar(
            MuseImportCounts(all = 3, lowConfidence = 2, missingRequired = 1, conflict = 0),
            MuseImportFilter.ALL,
            {},
        )
        Spacer(Modifier.height(16.dp))
        MuseAttentionBadge(lowConfidenceCount = 2, missingRequiredCount = 1, hasConflict = false)
        Spacer(Modifier.height(24.dp))
        MuseImportSummaryView(
            title = "都处理完了",
            detail = "已入库 2 件，已删除 1 件。",
            primaryLabel = "去衣橱看看",
            onPrimary = {},
            secondaryLabel = "回今日",
            onSecondary = {},
        )
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun MuseImportPreviewLight() {
    WenwenWardrobeTheme(darkTheme = false) { MuseImportPreviewContent() }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun MuseImportPreviewDark() {
    WenwenWardrobeTheme(darkTheme = true) { MuseImportPreviewContent() }
}
