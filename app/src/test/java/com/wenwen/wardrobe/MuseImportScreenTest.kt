package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import com.wenwen.wardrobe.ui.museimport.MuseAttentionBadge
import com.wenwen.wardrobe.ui.museimport.MuseImportCounts
import com.wenwen.wardrobe.ui.museimport.MuseImportFilter
import com.wenwen.wardrobe.ui.museimport.MuseImportFilterBar
import com.wenwen.wardrobe.ui.museimport.MuseImportSummaryView
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class MuseImportScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun filterBarAndBadgeReadCounts() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                MuseImportFilterBar(
                    MuseImportCounts(all = 3, lowConfidence = 2, missingRequired = 1, conflict = 0),
                    MuseImportFilter.ALL,
                    {},
                )
                MuseAttentionBadge(
                    lowConfidenceCount = 2,
                    missingRequiredCount = 1,
                    hasConflict = false,
                )
            }
        }
        composeRule.onNodeWithContentDescription("低把握，共 2 件").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("缺 1 项必填，2 项请核对").assertIsDisplayed()
    }

    @Test fun summaryViewShowsDestinations() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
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
        composeRule.onNodeWithContentDescription("去衣橱看看").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("回今日").assertIsDisplayed()
    }

    /**
     * 死组件门禁（Issue #234）：museimport 公开组件必须有生产引用，
     * 只在 Preview 或测试里出现算死代码，新增死组件即红。
     */
    @Test fun museImportComponentsHaveProductionCallers() {
        val root = listOf(
            File("src/main/java/com/wenwen/wardrobe"),
            File("app/src/main/java/com/wenwen/wardrobe"),
        ).first { it.exists() }
        val componentsFile = File(root, "ui/museimport/MuseImportComponents.kt")
        val declared = Regex("""(?m)^fun (Muse\w+)\(""")
            .findAll(componentsFile.readText()).map { it.groupValues[1] }.toList()
        assertTrue("应声明待确认组件", declared.isNotEmpty())
        val productionSources = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { !it.path.contains("ui/museimport") }
            .joinToString("\n") { it.readText() }
        val dead = declared.filter { name ->
            !Regex("""\b$name\s*\(""").containsMatchIn(productionSources)
        }
        assertTrue("死组件零生产引用：$dead", dead.isEmpty())
    }
}
