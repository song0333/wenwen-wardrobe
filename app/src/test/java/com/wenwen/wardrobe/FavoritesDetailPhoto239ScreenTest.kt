package com.wenwen.wardrobe

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.ui.detail.ComboSuggestion
import com.wenwen.wardrobe.ui.detail.ItemDetailData
import com.wenwen.wardrobe.ui.detail.ItemDetailScreen
import com.wenwen.wardrobe.ui.detail.ItemDetailUiState
import com.wenwen.wardrobe.ui.navigation.detailCombosFor
import com.wenwen.wardrobe.ui.navigation.toDetailData
import com.wenwen.wardrobe.ui.navigation.toEditableItem
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Issue #239 线 B：详情大图真照片、常搭已保存搭配真数据、
 * 编辑映射带照片哈希。收藏/喜欢入口在 MatchScreenTest，
 * 换照片撤销在 FlowEditControllerTest。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class FavoritesDetailPhoto239ScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private fun item(id: String, hash: String, deletedAt: Long? = null) = WardrobeItem(
        id = id, name = id, category = Category.TOP,
        photoHash = hash, deletedAt = deletedAt,
    )

    @Test fun detailCombosUseSavedOutfitsOnly() {
        val items = listOf(
            item("coat", "h-coat"), item("pants", "h-pants"),
            item("skirt", "h-skirt"), item("gone", "h-gone", deletedAt = 1L),
        )
        val outfits = listOf(
            Outfit(
                id = "o-old", name = "旧搭配", itemIds = listOf("coat", "pants"),
                isFavorite = true, updatedAt = 10L,
            ),
            Outfit(
                id = "o-new", name = "新搭配", itemIds = listOf("coat", "skirt", "gone"),
                isLiked = true, updatedAt = 20L,
            ),
            Outfit(
                id = "o-deleted", name = "已删搭配", itemIds = listOf("coat", "pants"),
                deletedAt = 5L, updatedAt = 30L,
            ),
            Outfit(
                id = "o-other", name = "不含本件", itemIds = listOf("pants", "skirt"),
                updatedAt = 40L,
            ),
            Outfit(
                id = "o-third", name = "第三套", itemIds = listOf("coat", "pants"),
                updatedAt = 1L,
            ),
        )
        val combos = detailCombosFor("coat", outfits, items)
        // 最近两套、已删和不含本件不进；已删单品照片不冒充。
        assertEquals(listOf("o-new", "o-old"), combos.map { it.outfitId })
        assertEquals("h-skirt", combos[0].photoHashA)
        assertNull(combos[0].photoHashB)
        assertTrue(combos[0].isLiked)
        assertEquals("h-pants", combos[1].photoHashA)
        assertTrue(combos[1].isFavorite)
        assertTrue(detailCombosFor("shoes", outfits, items).isEmpty())
    }

    @Test fun realItemMappingsCarryPhotoHash() {
        val real = item("coat", "h-coat")
        assertEquals("h-coat", real.toDetailData().photoHash)
        assertNull(real.toDetailData().imageRes)
        val editable = real.toEditableItem()
        assertEquals("h-coat", editable.photoHash)
        assertTrue(editable.hasPhoto)
        val noPhoto = item("coat", "").toEditableItem()
        assertNull(noPhoto.photoHash)
        assertTrue(noPhoto.hasPhoto)
    }

    @Test fun detailRealNoPhotoAndEmptyCombosAreHonest() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ItemDetailScreen(
                    initialState = ItemDetailUiState.Content(
                        ItemDetailData(
                            id = "coat", name = "羊绒大衣", meta = "驼色 · 外套",
                            imageRes = null, photoHash = null, combos = emptyList(),
                        ),
                    ),
                )
            }
        }
        composeRule.onNodeWithText("还没有照片，去编辑里换一张").assertExists()
        composeRule.onNodeWithText(
            "还没有保存过含这件的搭配，去搭配页保存一套后会出现在这里。",
        ).assertExists()
    }

    @Test fun detailComboClickOpensCombo() {
        var opened: ComboSuggestion? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ItemDetailScreen(
                    initialState = ItemDetailUiState.Content(
                        ItemDetailData(
                            id = "coat", name = "羊绒大衣", meta = "驼色 · 外套",
                            imageRes = null, photoHash = "h-coat",
                            combos = listOf(
                                ComboSuggestion(
                                    label = "周末搭配", outfitId = "o1",
                                    photoHashA = "h-pants", isFavorite = true,
                                ),
                            ),
                        ),
                    ),
                    onOpenCombo = { opened = it },
                )
            }
        }
        composeRule.onNodeWithContentDescription("周末搭配").performClick()
        assertEquals("o1", opened?.outfitId)
    }
}
