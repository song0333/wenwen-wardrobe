package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.ui.imports.ImportScreen
import com.wenwen.wardrobe.ui.imports.ImportUiState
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
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { ImportScreen(onBack = {}) }
        }
        composeRule.onNodeWithText("录入衣服").assertIsDisplayed()
        composeRule.onNodeWithText("常穿24/30件").assertIsDisplayed()
        composeRule.onNodeWithText("80%").assertIsDisplayed()
        listOf("连拍", "相册批量", "拍今日穿搭", "待确认").forEach {
            composeRule.onNodeWithText(it).assertIsDisplayed()
        }
        composeRule.onNodeWithText("开始连拍").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("待确认，AI 识别待核对，确认后加入衣橱")
            .performClick()
        composeRule.onNodeWithText("暂时没有待确认的单品").assertIsDisplayed()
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
