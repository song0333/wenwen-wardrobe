package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.ui.category.CategoryDetailScreen
import com.wenwen.wardrobe.ui.category.WardrobeCategory
import com.wenwen.wardrobe.ui.category.categoryDeleteLandingId
import com.wenwen.wardrobe.ui.category.categoryIntroPageIndex
import com.wenwen.wardrobe.ui.category.categoryPagerPageCount
import com.wenwen.wardrobe.ui.category.categorySelectedId
import com.wenwen.wardrobe.ui.category.demoCategoryItems
import com.wenwen.wardrobe.ui.category.wardrobeCategoryCounts
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 类别二级页 A2（Issue #651）：映射、件数、翻页、删后落位与页面定位。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class CategoryA2Test {
    @get:Rule val composeRule = createComposeRule()

    @Test fun mappingDressToBottomOtherToAccessoryShoesBagSeparate() {
        assertEquals(
            listOf("全部", "外套", "上衣", "下装", "鞋", "包", "配饰"),
            WardrobeCategory.entries.map { it.label },
        )
        assertEquals(WardrobeCategory.BOTTOM, WardrobeCategory.of(Category.DRESS))
        assertEquals(
            WardrobeCategory.ACCESSORY,
            WardrobeCategory.of(Category.OTHER),
        )
        assertEquals(WardrobeCategory.SHOES, WardrobeCategory.of(Category.SHOES))
        assertEquals(WardrobeCategory.BAG, WardrobeCategory.of(Category.BAG))
        assertEquals(WardrobeCategory.ALL, WardrobeCategory.fromKey("NOPE"))
        assertEquals(WardrobeCategory.TOP, WardrobeCategory.fromKey("TOP"))
    }

    @Test fun countsAreFullQuantity() {
        val counts = wardrobeCategoryCounts(
            listOf(
                Category.TOP, Category.TOP, Category.DRESS, Category.SHOES,
                Category.BAG, Category.OTHER,
            ),
        )
        assertEquals(6, counts[WardrobeCategory.ALL])
        assertEquals(2, counts[WardrobeCategory.TOP])
        assertEquals(1, counts[WardrobeCategory.BOTTOM])
        assertEquals(1, counts[WardrobeCategory.SHOES])
        assertEquals(1, counts[WardrobeCategory.BAG])
        assertEquals(1, counts[WardrobeCategory.ACCESSORY])
        assertEquals(0, counts[WardrobeCategory.OUTERWEAR])
    }

    @Test fun pagerSinglePhotoIsCoverPlusIntro() {
        assertEquals(2, categoryPagerPageCount(0))
        assertEquals(2, categoryPagerPageCount(1))
        assertEquals(1, categoryIntroPageIndex(1))
        assertEquals(4, categoryPagerPageCount(3))
        assertEquals(3, categoryIntroPageIndex(3))
    }

    @Test fun deleteLandingNextThenPreviousThenEmpty() {
        val ids = listOf("a", "b", "c")
        assertEquals("c", categoryDeleteLandingId(ids, "b"))
        assertEquals("b", categoryDeleteLandingId(ids, "c"))
        assertNull(categoryDeleteLandingId(listOf("a"), "a"))
        assertEquals("b", categorySelectedId(ids, "gone", "b"))
        assertEquals("a", categorySelectedId(ids, null, null))
        assertNull(categorySelectedId(emptyList(), "a", "b"))
    }

    @Test fun screenLocatesFocusAndThumbnailSwitches() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                CategoryDetailScreen(
                    category = WardrobeCategory.TOP,
                    items = demoCategoryItems(),
                    focusItemId = "demo-shirt",
                    isDemo = true,
                    reduceMotion = true,
                )
            }
        }
        composeRule.onNodeWithText("共 3 件 · 2 / 3").assertIsDisplayed()
        composeRule.onNodeWithText("用它搭一套").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("编辑").assertIsDisplayed()
        // 点小图换件，序号跟随。
        composeRule.onNodeWithContentDescription("针织打底").performClick()
        composeRule.onNodeWithText("共 3 件 · 1 / 3").assertIsDisplayed()
    }

    @Test fun screenIntroShowsNoteTagsFields() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                CategoryDetailScreen(
                    category = WardrobeCategory.TOP,
                    items = demoCategoryItems(),
                    focusItemId = "demo-knit",
                    isDemo = true,
                    reduceMotion = true,
                    returnIntroToken = 1L,
                )
            }
        }
        composeRule.onNodeWithText("领口不勒，单穿不透。配大衣和西裤都顺。")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("标签详情，点按编辑")
            .assertIsDisplayed()
    }

    @Test fun screenEmptyCategoryOffersImport() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                CategoryDetailScreen(
                    category = WardrobeCategory.BAG,
                    items = emptyList(),
                    isDemo = true,
                    reduceMotion = true,
                )
            }
        }
        composeRule.onNodeWithText("共 0 件").assertIsDisplayed()
        composeRule.onNodeWithText("开始录入").assertIsDisplayed()
    }
}
