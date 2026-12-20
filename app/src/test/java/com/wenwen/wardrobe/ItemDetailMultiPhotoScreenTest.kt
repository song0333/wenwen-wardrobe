package com.wenwen.wardrobe

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.domain.model.PhotoKind
import com.wenwen.wardrobe.ui.detail.DetailPhotoRemoval
import com.wenwen.wardrobe.ui.detail.ItemDetailData
import com.wenwen.wardrobe.ui.detail.ItemDetailScreen
import com.wenwen.wardrobe.ui.detail.ItemDetailUiState
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 08 详情多图轮播（Issue #270）：页码、缩略图、长按设封面，单图无控件。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class ItemDetailMultiPhotoScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private fun photos() = listOf(
        ItemPhoto(
            id = "p1", itemId = "item-1", photoHash = "hash-front",
            sortOrder = 1000, isCover = true, caption = "平铺正面",
            kind = PhotoKind.FLAT,
        ),
        ItemPhoto(
            id = "p2", itemId = "item-1", photoHash = "hash-side",
            sortOrder = 2000, caption = "侧面", kind = PhotoKind.FLAT,
        ),
        ItemPhoto(
            id = "p3", itemId = "item-1", photoHash = "hash-detail",
            sortOrder = 3000, caption = "细节", kind = PhotoKind.DETAIL,
        ),
    )

    private fun data(photos: List<ItemPhoto>) = ItemDetailData(
        id = "item-1", name = "黑色直筒裤", meta = "黑色 · 下装",
        imageRes = null, photoHash = "hash-front", photos = photos,
        combos = emptyList(),
    )

    @Test fun multiPhotoShowsPagerCountCaptionAndThumbs() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ItemDetailScreen(
                    initialState = ItemDetailUiState.Content(data(photos())),
                    onSetCoverPhoto = {},
                    onRemovePhoto = { DetailPhotoRemoval(null) },
                )
            }
        }
        composeRule.onNodeWithText("1/3").assertExists()
        composeRule.onNodeWithText("平铺正面").assertExists()
        composeRule.onNodeWithText("封面").assertExists()
        composeRule.onNodeWithContentDescription(
            "第 2 张照片，侧面，点开查看，长按设封面或删除",
        ).assertExists()
    }

    @Test fun thumbClickJumpsAndLongPressSetsCover() {
        var coverId: String? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ItemDetailScreen(
                    initialState = ItemDetailUiState.Content(data(photos())),
                    reduceMotion = true,
                    onSetCoverPhoto = { coverId = it.id },
                    onRemovePhoto = { DetailPhotoRemoval(null) },
                )
            }
        }
        composeRule.onNodeWithContentDescription(
            "第 3 张照片，细节，点开查看，长按设封面或删除",
        ).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText("3/3"),
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription(
            "第 2 张照片，侧面，点开查看，长按设封面或删除",
        ).performTouchInput { longClick() }
        composeRule.onNodeWithText("设为封面").performClick()
        assertEquals("p2", coverId)
    }

    @Test fun longPressMenuDeletesPhotoAfterConfirmAndUndoRestores() {
        var removedId: String? = null
        var restoredId: String? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ItemDetailScreen(
                    initialState = ItemDetailUiState.Content(data(photos())),
                    onSetCoverPhoto = {},
                    onRemovePhoto = { photo ->
                        removedId = photo.id
                        DetailPhotoRemoval(promotedCoverId = null)
                    },
                    onRestorePhoto = { photo, _ ->
                        restoredId = photo.id
                        true
                    },
                )
            }
        }
        // 先确认再删（信任批 P0-7）：取消什么都不发生。
        composeRule.onNodeWithContentDescription(
            "第 2 张照片，侧面，点开查看，长按设封面或删除",
        ).performTouchInput { longClick() }
        composeRule.onNodeWithText("删除这张").performClick()
        composeRule.onNodeWithText("删除「侧面」？").assertExists()
        composeRule.onNodeWithText("取消").performClick()
        assertEquals(null, removedId)
        // 确认后才删，删后显撤销条，点撤销真回调恢复。
        composeRule.onNodeWithContentDescription(
            "第 2 张照片，侧面，点开查看，长按设封面或删除",
        ).performTouchInput { longClick() }
        composeRule.onNodeWithText("删除这张").performClick()
        composeRule.onNodeWithText("删除").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { removedId == "p2" }
        composeRule.onNodeWithText("已删一张照片").assertExists()
        composeRule.onNodeWithContentDescription("撤销删除照片").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { restoredId == "p2" }
    }

    @Test fun singlePhotoKeepsOldLayoutWithoutPagerControls() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ItemDetailScreen(
                    initialState = ItemDetailUiState.Content(
                        data(photos().take(1)),
                    ),
                    onSetCoverPhoto = {},
                    onRemovePhoto = { DetailPhotoRemoval(null) },
                )
            }
        }
        composeRule.onNodeWithText("1/1").assertDoesNotExist()
        composeRule.onNodeWithText("封面").assertDoesNotExist()
        composeRule.onNodeWithText("黑色直筒裤").assertExists()
    }
}
