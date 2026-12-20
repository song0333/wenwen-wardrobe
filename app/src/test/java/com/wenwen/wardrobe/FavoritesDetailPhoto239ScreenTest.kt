package com.wenwen.wardrobe

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.domain.model.MaterialLook
import com.wenwen.wardrobe.domain.model.Occasion
import com.wenwen.wardrobe.domain.model.ParamSource
import com.wenwen.wardrobe.domain.model.Pattern
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.Silhouette
import com.wenwen.wardrobe.domain.model.StyleTag
import com.wenwen.wardrobe.domain.model.Subcategory
import com.wenwen.wardrobe.domain.model.Waistline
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
        // 方案 A：常搭为空整段不占位，不显标题也不显空文案。
        composeRule.onNodeWithText("常搭组合").assertDoesNotExist()
        composeRule.onNodeWithText(
            "还没有保存过含这件的搭配，去搭配页保存一套后会出现在这里。",
        ).assertDoesNotExist()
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

    @Test fun detailFieldsUseSavedValuesOnly() {
        val real = WardrobeItem(
            id = "pants", name = "黑色直筒裤", category = Category.BOTTOM,
            colorName = "黑色", seasons = listOf(Season.SPRING, Season.AUTUMN),
            photoHash = "h-pants",
            tagParams = ItemTagParams(
                subcategory = Subcategory.TROUSERS,
                silhouette = Silhouette.STRAIGHT,
                pattern = Pattern.SOLID,
                waistline = Waistline.HIGH_WAIST,
                materialLook = MaterialLook.COTTON,
                warmth = 2,
                styleTags = listOf(StyleTag.COMMUTE),
                occasions = listOf(Occasion.WORK, Occasion.DAILY),
                confidence = mapOf("pattern" to 0.91),
                source = mapOf("pattern" to ParamSource.MODEL),
            ),
        ).toDetailData()
        assertEquals(
            listOf(
                "品类" to "下装", "子品类" to "长裤", "颜色" to "黑色",
                "季节" to "春季、秋季", "版型" to "直筒", "图案" to "纯色",
            ),
            real.coreFields.map { it.label to it.value },
        )
        assertEquals(
            listOf(
                "腰线" to "高腰", "材质外观" to "棉感", "保暖度" to "2/5",
                "风格" to "通勤", "场合" to "上班、日常",
            ),
            real.moreFields.map { it.label to it.value },
        )
        val labels = (real.coreFields + real.moreFields).map { it.label }
        listOf("置信度", "来源", "尺码", "身高", "体重", "存放位置", "状态", "上次穿", "利用率")
            .forEach { assertTrue(it !in labels) }

        // 没填不占行：只有品类一行，更多参数为空。
        val bare = item("bare", "h-bare").toDetailData()
        assertEquals(listOf("品类" to "上衣"), bare.coreFields.map { it.label to it.value })
        assertTrue(bare.moreFields.isEmpty())
    }

    @Test fun detailMoreParamsExpandOnTap() {
        val data = WardrobeItem(
            id = "pants", name = "黑色直筒裤", category = Category.BOTTOM,
            colorName = "黑色", photoHash = "h-pants",
            tagParams = ItemTagParams(waistline = Waistline.HIGH_WAIST),
        ).toDetailData()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ItemDetailScreen(initialState = ItemDetailUiState.Content(data))
            }
        }
        composeRule.onNodeWithText("品类").assertExists()
        composeRule.onNodeWithText("下装").assertExists()
        composeRule.onNodeWithText("高腰").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("展开更多参数").performClick()
        composeRule.onNodeWithText("腰线").assertExists()
        composeRule.onNodeWithText("高腰").assertExists()
        composeRule.onNodeWithContentDescription("收起更多参数").performClick()
        composeRule.onNodeWithText("高腰").assertDoesNotExist()
    }
}
