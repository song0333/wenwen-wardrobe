package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.wardrobe.WardrobeEntry
import com.wenwen.wardrobe.ui.wardrobe.WardrobeScreen
import com.wenwen.wardrobe.ui.wardrobe.WardrobeUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 衣橱长按预览（Issue #292）：松手保留、多图页码角度、操作收纳。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class WardrobeLongPressPreviewScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private fun entry() = WardrobeEntry(
        id = "a",
        name = "浅蓝长款连帽羽绒服",
        colorName = "浅蓝",
        category = Category.OUTERWEAR,
        tags = listOf("连帽", "长款", "保暖", "多余标签"),
        kind = GarmentKind.COAT,
        photoHash = "hash-a",
        seasons = setOf(Season.WINTER),
        photoCount = 2,
    )

    private fun photos() = listOf(
        ItemPhoto(
            id = "p1", itemId = "a", photoHash = "hash-a",
            sortOrder = 0, isCover = true, caption = "正面",
        ),
        ItemPhoto(
            id = "p2", itemId = "a", photoHash = "hash-b",
            sortOrder = 1, caption = "侧面",
        ),
    )

    @Test fun longPressOpensPreviewWithPageCaptionAndDetail() {
        var opened: String? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeScreen(
                    onNavigate = {},
                    onOpenItem = { opened = it },
                    state = WardrobeUiState.Content(listOf(entry())),
                    itemPhotosFor = { photos() },
                    onEditItem = {},
                    onUseInOutfit = {},
                )
            }
        }
        composeRule.onNodeWithContentDescription(
            "浅蓝长款连帽羽绒服，浅蓝，共 2 张照片",
        ).performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1 / 2").assertIsDisplayed()
        composeRule.onNodeWithText("正面").assertIsDisplayed()
        composeRule.onNodeWithText("连帽").assertIsDisplayed()
        composeRule.onNodeWithText("多余标签").assertDoesNotExist()
        // 围绕它搭配是主按钮（Issue #522），查看详情收进更多。
        composeRule.onNodeWithText("围绕它搭配").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("更多操作").performClick()
        composeRule.onNodeWithText("查看详情").performClick()
        assertEquals("a", opened)
    }

    @Test fun nonFirstCoverLandsOnCoverPage() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeScreen(
                    onNavigate = {},
                    state = WardrobeUiState.Content(listOf(entry())),
                    itemPhotosFor = {
                        listOf(
                            ItemPhoto(
                                id = "p1", itemId = "a", photoHash = "hash-a",
                                sortOrder = 0, caption = "侧面",
                            ),
                            ItemPhoto(
                                id = "p2", itemId = "a", photoHash = "hash-b",
                                sortOrder = 1, isCover = true, caption = "正面",
                            ),
                        )
                    },
                )
            }
        }
        composeRule.onNodeWithContentDescription(
            "浅蓝长款连帽羽绒服，浅蓝，共 2 张照片",
        ).performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("2 / 2").assertIsDisplayed()
        composeRule.onNodeWithText("正面").assertIsDisplayed()
    }

    @Test fun photoLoadFailureShowsRetryAndRecovers() {
        var attempts = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeScreen(
                    onNavigate = {},
                    state = WardrobeUiState.Content(listOf(entry())),
                    itemPhotosFor = {
                        attempts++
                        if (attempts == 1) error("boom")
                        photos()
                    },
                )
            }
        }
        composeRule.onNodeWithContentDescription(
            "浅蓝长款连帽羽绒服，浅蓝，共 2 张照片",
        ).performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("多图没读出来，先看封面").assertIsDisplayed()
        composeRule.onNodeWithText("重新读取").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1 / 2").assertIsDisplayed()
    }

    @Test fun reopenSameItemReloadsPhotos() {
        var loads = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeScreen(
                    onNavigate = {},
                    state = WardrobeUiState.Content(listOf(entry())),
                    itemPhotosFor = { loads++; photos() },
                    onOpenItem = {},
                    onEditItem = {},
                    onUseInOutfit = {},
                )
            }
        }
        val card = composeRule.onNodeWithContentDescription(
            "浅蓝长款连帽羽绒服，浅蓝，共 2 张照片",
        )
        card.performTouchInput { longClick() }
        composeRule.waitForIdle()
        // 围绕它搭配是主按钮（Issue #522），查看详情收进更多。
        composeRule.onNodeWithText("围绕它搭配").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("更多操作").performClick()
        composeRule.onNodeWithText("查看详情").performClick()
        composeRule.waitForIdle()
        card.performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1 / 2").assertIsDisplayed()
        org.junit.Assert.assertEquals(2, loads)
    }

    @Test fun moreMenuDeleteRequiresConfirmation() {
        var deleted: String? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeScreen(
                    onNavigate = {},
                    state = WardrobeUiState.Content(listOf(entry())),
                    itemPhotosFor = { photos() },
                    onDeleteRequested = { deleted = it },
                    onEditItem = {},
                    onUseInOutfit = {},
                )
            }
        }
        composeRule.onNodeWithContentDescription(
            "浅蓝长款连帽羽绒服，浅蓝，共 2 张照片",
        ).performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("更多操作").performClick()
        composeRule.onNodeWithText("查看详情").assertIsDisplayed()
        composeRule.onNodeWithText("编辑").assertIsDisplayed()
        composeRule.onNodeWithText("删除").performClick()
        composeRule.onNodeWithText("删除这件？").assertIsDisplayed()
        assertEquals(null, deleted)
        composeRule.onNodeWithContentDescription("确认删除").performClick()
        assertEquals("a", deleted)
    }
}
