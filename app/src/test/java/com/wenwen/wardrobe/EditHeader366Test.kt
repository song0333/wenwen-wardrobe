package com.wenwen.wardrobe

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.ui.flowedit.EditItemController
import com.wenwen.wardrobe.ui.flowedit.EditItemScreen
import com.wenwen.wardrobe.ui.flowedit.EditUiState
import com.wenwen.wardrobe.ui.flowedit.EditableItem
import com.wenwen.wardrobe.ui.flowedit.seasonSummaryLabel
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Issue #366 编辑单品头部：全宽轮播、双按钮平分、删除进更多菜单、
 * 四季皆宜摘要、封面第一张与删封面递补。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class EditHeader366Test {
    @get:Rule val composeRule = createComposeRule()

    private fun photos() = listOf(
        ItemPhoto("p1", "item-1", "hash-front", 1000, isCover = true, caption = "正面"),
        ItemPhoto("p2", "item-1", "hash-side", 2000, caption = "侧面"),
        ItemPhoto("p3", "item-1", "hash-detail", 3000, caption = "细节"),
    )

    private fun item(
        seasons: Set<Season> = setOf(
            Season.WINTER, Season.SPRING, Season.AUTUMN, Season.SUMMER,
        ),
        withPhotos: Boolean = true,
        name: String = "浅驼色厚绒雪地靴",
    ) = EditableItem(
        id = "item-1", name = name,
        categoryLabel = "鞋 · 靴子", seasonLabel = "春季",
        category = Category.SHOES, seasons = seasons,
        photoHash = if (withPhotos) "hash-front" else null,
        hasPhoto = true,
        photos = if (withPhotos) photos() else emptyList(),
        hasPhotos = withPhotos,
    )

    @Test fun seasonSummaryOrderAndAllSeason() {
        assertEquals("四季皆宜", seasonSummaryLabel(item().seasons))
        assertEquals("四季皆宜", seasonSummaryLabel(setOf(Season.ALL_SEASON)))
        assertEquals("未设置", seasonSummaryLabel(emptySet()))
        assertEquals(
            "春季、冬季",
            seasonSummaryLabel(setOf(Season.WINTER, Season.SPRING)),
        )
        assertEquals("夏季", seasonSummaryLabel(setOf(Season.SUMMER)))
    }

    @Test fun coverFirstAfterSetCoverMoveAndRemove() {
        val controller = EditItemController(item())
        assertTrue(controller.setCover("p2"))
        assertEquals(listOf("p2", "p1", "p3"), controller.item.photos.map { it.id })
        assertTrue(controller.item.photos.first().isCover)
        assertEquals("hash-side", controller.item.photoHash)
        // 删封面下一张提升并轻提示。
        assertTrue(controller.removePhoto("p2"))
        assertEquals(listOf("p1", "p3"), controller.item.photos.map { it.id })
        assertTrue(controller.item.photos.first().isCover)
        assertTrue(controller.message!!.contains("新封面"))
        // 撤销恢复参数、照片与顺序。
        assertTrue(controller.undo())
        assertEquals(listOf("p2", "p1", "p3"), controller.item.photos.map { it.id })
    }

    @Test fun deleteUndoRestoresItemPhotosAndOrder() {
        val controller = EditItemController(item())
        controller.confirmDelete()
        assertTrue(controller.deleted)
        assertTrue(controller.undo())
        assertEquals(listOf("p1", "p2", "p3"), controller.item.photos.map { it.id })
        assertEquals("hash-front", controller.item.photoHash)
    }

    @Test fun headerLayoutBoundsAndSeasonSummary() {
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            WenwenWardrobeTheme(darkTheme = false) {
                EditItemScreen(
                    onBack = {},
                    initialState = EditUiState.Content(item()),
                )
            }
        }
        composeRule.onNodeWithText("鞋 · 靴子 · 四季皆宜").assertIsDisplayed()
        composeRule.onNodeWithContentDescription(
            "照片轮播，第 1 张，共 3 张，正面，封面",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("1/3").assertIsDisplayed()
        fun bounds(desc: String): Triple<Float, Float, Float> {
            // 轮播容器与页内节点可能同名，取最宽的容器节点量测。
            val b = composeRule.onAllNodesWithContentDescription(desc)
                .fetchSemanticsNodes()
                .maxByOrNull { it.boundsInRoot.width }!!.boundsInRoot
            return Triple(b.left / density, b.width / density, b.height / density)
        }
        val carousel = bounds("照片轮播，第 1 张，共 3 张，正面，封面")
        assertTrue("carousel w ${carousel.second}", abs(carousel.second - 321f) <= 1f)
        assertTrue("carousel h ${carousel.third}", abs(carousel.third - 240f) <= 1f)
        val replace = bounds("换照片")
        val add = bounds("加照片")
        assertTrue("replace w ${replace.second}", abs(replace.second - 154.5f) <= 1f)
        assertTrue("add w ${add.second}", abs(add.second - 154.5f) <= 1f)
        assertTrue("width diff", abs(replace.second - add.second) <= 2f)
        assertTrue("replace h ${replace.third}", replace.third >= 48f - 1f)
        assertTrue("add h ${add.third}", add.third >= 48f - 1f)
        // 删除不在头部按钮行，只在更多菜单。
        composeRule.onNodeWithText("删除").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("更多").assertIsDisplayed()
    }

    @Test fun deleteViaMoreMenuConfirmCancelAndUndoBar() {
        var deletedFlag: Boolean? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                EditItemScreen(
                    onBack = {},
                    initialState = EditUiState.Content(item()),
                    onItemChanged = { _, deleted -> deletedFlag = deleted },
                )
            }
        }
        composeRule.onNodeWithContentDescription("更多").performClick()
        composeRule.onNodeWithText("删除单品").assertIsDisplayed().performClick()
        composeRule.onNodeWithText(
            "将删除这件单品和它的 3 张照片", substring = true,
        ).assertIsDisplayed()
        composeRule.onNodeWithText("取消").performClick()
        composeRule.onAllNodesWithText("浅驼色厚绒雪地靴")[0].assertIsDisplayed()
        // 再删并确认，撤销条出现，撤销恢复。
        composeRule.onNodeWithContentDescription("更多").performClick()
        composeRule.onNodeWithText("删除单品").performClick()
        val deleteNodes = composeRule.onAllNodesWithText("删除")
            .fetchSemanticsNodes()
        composeRule.onAllNodesWithText("删除")[deleteNodes.lastIndex]
            .performClick()
        assertEquals(true, deletedFlag)
        composeRule.onNodeWithContentDescription("撤销删除")
            .assertIsDisplayed().performClick()
        assertEquals(false, deletedFlag)
        composeRule.onNodeWithText("鞋 · 靴子 · 四季皆宜").assertIsDisplayed()
    }

    @Test fun noPhotoAndUnsetSeasonHeader() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                EditItemScreen(
                    onBack = {},
                    initialState = EditUiState.Content(
                        item(seasons = emptySet(), withPhotos = false)
                            .copy(seasonLabel = "未标注"),
                    ),
                )
            }
        }
        composeRule.onNodeWithText("鞋 · 靴子 · 未设置").assertIsDisplayed()
        composeRule.onNodeWithText("还没有照片").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("换照片").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("加照片").assertIsDisplayed()
    }
}
