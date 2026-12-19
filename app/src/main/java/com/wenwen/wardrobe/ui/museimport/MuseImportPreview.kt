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

private val previewItems = listOf(
    MuseImportItem(
        id = "1", name = "米色针织开衫", selected = true,
        fields = listOf(
            MuseImportField("category", "品类", "上装 · 开衫", 0.96f, required = true),
            MuseImportField("season", "季节", "春 / 秋", 0.62f, required = true),
            MuseImportField("color", "主色", "米色", 0.88f),
        ),
    ),
    MuseImportItem(
        id = "2", name = "粉色连衣裙", hasConflict = true,
        fields = listOf(
            MuseImportField("category", "品类", "连衣裙", 0.93f, required = true),
            MuseImportField("season", "季节", "春 / 夏", 0.91f, required = true),
        ),
    ),
)

@Composable
private fun MuseImportPreviewContent() {
    val colors = LocalWenwenColors.current
    Column(
        Modifier.fillMaxSize().background(colors.pageBackground)
            .padding(horizontal = WenwenTokens.Spacing.pageMargin, vertical = 20.dp),
    ) {
        MuseImportFilterBar(museImportCounts(previewItems), MuseImportFilter.ALL, {})
        Spacer(Modifier.height(16.dp))
        MusePackageDetail("Muse 标签包 · 2 件", previewItems, Modifier.weight(1f))
        MuseBatchBar(selectedCount = 1, totalCount = 2, canUndo = true, onSelectAll = {}, onBatchEdit = {}, onUndo = {})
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
