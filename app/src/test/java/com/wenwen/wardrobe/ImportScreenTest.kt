package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.ui.imports.ImportScreen
import com.wenwen.wardrobe.ui.imports.ImportUiState
import com.wenwen.wardrobe.ui.imports.demoImportState
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 06 录入页：四宫格、进度、待确认入口和权限拒绝替代入口，361x800 同截图定义。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class ImportScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun designContentIsShownAndEntriesRespond() {
        var navigated: com.wenwen.wardrobe.ui.navigation.WenwenRoute? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ImportScreen(onBack = {}, onNavigate = { navigated = it }, initialState = demoImportState)
            }
        }
        composeRule.onNodeWithText("录入衣服").assertIsDisplayed()
        composeRule.onNodeWithText("常穿24/30件").assertIsDisplayed()
        composeRule.onNodeWithText("80%").assertIsDisplayed()
        listOf("连拍", "相册批量", "拍今日穿搭", "待确认").forEach {
            composeRule.onNodeWithText(it).assertIsDisplayed()
        }
        composeRule.onNodeWithText("开始连拍").assertIsDisplayed()
        // 二级流程接线（Issue #85）：待确认入口进 17 待确认表单。
        composeRule.onNodeWithContentDescription("待确认，AI 识别待核对，确认后加入衣橱")
            .performClick()
        org.junit.Assert.assertEquals(
            com.wenwen.wardrobe.ui.navigation.WenwenRoute.PendingConfirm,
            navigated,
        )
    }

    @Test fun cameraDeniedOffersAlbumFallback() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                ImportScreen(onBack = {}, initialState = ImportUiState.CameraDenied)
            }
        }
        composeRule.onNodeWithText("从相册批量导入").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("相机用来拍衣服录入，不开相机也能从相册批量导入。")
            .assertIsDisplayed()
    }

    @Test fun emptyStateStartsAtZero() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ImportScreen(onBack = {}, initialState = ImportUiState.Empty)
            }
        }
        composeRule.onNodeWithText("常穿0/30件").assertIsDisplayed()
        composeRule.onNodeWithText("先录常穿的，不用一次录完").assertIsDisplayed()
    }
}
