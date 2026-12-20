package com.wenwen.wardrobe

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.domain.model.PhotoKind
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.ui.flowedit.EditItemScreen
import com.wenwen.wardrobe.ui.flowedit.EditUiState
import com.wenwen.wardrobe.ui.flowedit.EditableItem
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 20 编辑角度图条交互（Issue #270）：长按菜单、改角度、预览、排序。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class FlowEditMultiPhotoScreenTest {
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

    private fun setContent(onChanged: (EditableItem) -> Unit) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                EditItemScreen(
                    onBack = {},
                    initialState = EditUiState.Content(
                        EditableItem(
                            id = "item-1", name = "黑色直筒裤",
                            categoryLabel = "下装 · 直筒裤",
                            seasonLabel = "春季、秋季",
                            category = Category.BOTTOM,
                            seasons = setOf(Season.SPRING, Season.AUTUMN),
                            photoHash = "hash-front", hasPhoto = true,
                            photos = photos(), hasPhotos = true,
                        ),
                    ),
                    onItemChanged = { item, _ -> onChanged(item) },
                )
            }
        }
    }

    private fun longPressSecond() {
        // 设封面后读屏文案多「封面」一段，用子串匹配同一张。
        composeRule.onNodeWithContentDescription(
            "第 2 张照片，侧面", substring = true,
        ).performTouchInput { longClick() }
    }

    @Test fun longPressMenuSetsCoverAndMoves() {
        var latest: EditableItem? = null
        setContent { latest = it }
        composeRule.onNodeWithText("3/9 张，长按照片可设封面").assertExists()
        longPressSecond()
        composeRule.onNodeWithText("设为封面").performClick()
        assertEquals("hash-side", latest?.photoHash)
        assertTrue(latest!!.photosDirty)
        longPressSecond()
        composeRule.onNodeWithText("左移").performClick()
        assertEquals(
            listOf("p2", "p1", "p3"), latest!!.photos.map { it.id },
        )
    }

    @Test fun captionDialogUpdatesCaptionAndKind() {
        var latest: EditableItem? = null
        setContent { latest = it }
        // 菜单关闭与对话框打开动画叠加时 Robolectric 永不 idle，
        // 手动推进时钟验对话框逻辑，动画本身真机待验。
        composeRule.mainClock.autoAdvance = false
        longPressSecond()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onNodeWithText("改角度说明").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        // 对话框内输入框聚焦后光标闪烁让 Robolectric 永不 idle，
        // 文字改动由控制器单测覆盖，这里验对话框打开、选种类、保存。
        composeRule.onNodeWithContentDescription("角度说明").assertExists()
        composeRule.onNodeWithText("细节图").performClick()
        composeRule.onNodeWithText("保存").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.mainClock.autoAdvance = true
        val updated = latest!!.photos.first { it.id == "p2" }
        assertEquals("侧面", updated.caption)
        assertEquals(PhotoKind.DETAIL, updated.kind)
    }

    @Test fun tapThumbPreviewsAndDeleteRemoves() {
        var latest: EditableItem? = null
        setContent { latest = it }
        composeRule.onNodeWithContentDescription(
            "第 3 张照片，细节，点开看大图，长按设封面、改角度、排序或删除",
        ).performClick()
        composeRule.onNodeWithText("细节图").assertExists()
        composeRule.onNodeWithText("关闭").performClick()
        longPressSecond()
        composeRule.onNodeWithText("删除这张").performClick()
        assertEquals(listOf("p1", "p3"), latest!!.photos.map { it.id })
    }
}
