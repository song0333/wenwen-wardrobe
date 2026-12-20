package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.domain.model.StyleTag as DomainStyleTag
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.ui.style.StyleCategory
import com.wenwen.wardrobe.ui.style.StyleUiState
import com.wenwen.wardrobe.ui.style.demoStyleProfile
import com.wenwen.wardrobe.ui.style.styleUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StyleProfileTest {

    private var seq = 0

    private fun item(
        category: Category = Category.TOP,
        colorName: String? = null,
        styleTags: List<DomainStyleTag> = emptyList(),
        deleted: Boolean = false,
    ): WardrobeItem {
        seq++
        return WardrobeItem(
            id = "item-$seq",
            name = "单品$seq",
            category = category,
            colorName = colorName,
            photoHash = "hash-$seq",
            tagParams = if (styleTags.isEmpty()) {
                null
            } else {
                ItemTagParams(styleTags = styleTags)
            },
            deletedAt = if (deleted) 1L else null,
        )
    }

    private fun content(state: StyleUiState) =
        (state as StyleUiState.Content).profile

    @Test fun demoProfileMatchesDesign13() {
        assertEquals(
            listOf("温柔", "通勤", "休闲", "简约", "法式", "甜酷"),
            demoStyleProfile.tags.map { it.label },
        )
        assertEquals(
            listOf("奶白", "驼色", "浅灰", "蜜桃粉", "黑色"),
            demoStyleProfile.colors.map { it.name },
        )
        assertEquals(listOf(86, 72, 64, 48), demoStyleProfile.categories.map { it.percent })
    }

    @Test fun loadingAndErrorStates() {
        assertEquals(StyleUiState.Loading, styleUiState(null, loadFailed = false))
        assertTrue(styleUiState(null, loadFailed = true) is StyleUiState.Error)
        // 已有列表时读取失败也用已有数据显示，不整页报错。
        assertTrue(
            styleUiState(listOf(item()), loadFailed = true) is StyleUiState.Content,
        )
    }

    @Test fun emptyAndAllDeletedAreInsufficient() {
        assertEquals(
            StyleUiState.Insufficient,
            styleUiState(emptyList(), loadFailed = false),
        )
        assertEquals(
            StyleUiState.Insufficient,
            styleUiState(
                listOf(item(deleted = true), item(deleted = true)),
                loadFailed = false,
            ),
        )
    }

    @Test fun singleItemShowsRealStatsWithoutThreshold() {
        val profile = content(
            styleUiState(
                listOf(item(Category.DRESS, colorName = "奶白")),
                loadFailed = false,
            ),
        )
        assertEquals(listOf(StyleCategory("连衣裙", 100)), profile.categories)
        assertEquals(listOf("奶白"), profile.colors.map { it.name })
        assertTrue(profile.tags.isEmpty())
        assertTrue(profile.summary.contains("共 1 件"))
        assertTrue(profile.summary.contains("件数还不多"))
    }

    @Test fun categoryPercentUsesAllItemsAndStableTieOrder() {
        // 上衣 3、下装 3、连衣裙 2、外套 1、鞋 1：分母 10，
        // 并列按枚举序，前四截断，百分比不凑 100。
        val items = List(3) { item(Category.TOP) } +
            List(3) { item(Category.BOTTOM) } +
            List(2) { item(Category.DRESS) } +
            listOf(item(Category.OUTERWEAR), item(Category.SHOES))
        val profile = content(styleUiState(items, loadFailed = false))
        assertEquals(
            listOf(
                StyleCategory("上衣", 30),
                StyleCategory("下装", 30),
                StyleCategory("连衣裙", 20),
                StyleCategory("外套", 10),
            ),
            profile.categories,
        )
        // 最高品类并列全列，不只写一个。
        assertTrue(profile.summary.contains("占比最高的是上衣、下装（30%）"))
        // 输入顺序打乱结果不变。
        val shuffled = content(styleUiState(items.reversed(), loadFailed = false))
        assertEquals(profile.categories, shuffled.categories)
        assertEquals(profile.summary, shuffled.summary)
    }

    @Test fun colorsTrimmedCountedAndTierMapped() {
        val items = listOf(
            item(colorName = " 驼色 "),
            item(colorName = "驼色"),
            item(colorName = "奶白"),
            item(colorName = "黑色"),
            item(colorName = "  "),
            item(colorName = null),
        )
        val profile = content(styleUiState(items, loadFailed = false))
        assertEquals(listOf("驼色", "奶白", "黑色"), profile.colors.map { it.name })
        assertEquals(listOf(0, 1, 3), profile.colors.map { it.colorTier })
        assertTrue(profile.summary.contains("颜色最多的是驼色、奶白"))
    }

    @Test fun styleTagsCountedOncePerItemAndRanked() {
        val items = listOf(
            item(styleTags = listOf(DomainStyleTag.GENTLE, DomainStyleTag.GENTLE)),
            item(styleTags = listOf(DomainStyleTag.GENTLE, DomainStyleTag.COMMUTE)),
            item(styleTags = listOf(DomainStyleTag.COMMUTE)),
            item(),
        )
        val profile = content(styleUiState(items, loadFailed = false))
        // 温柔与通勤各 2 件，并列按枚举序温柔在前。
        assertEquals(listOf("温柔", "通勤"), profile.tags.map { it.label })
        assertTrue(profile.summary.contains("风格最多的是温柔、通勤"))
    }

    @Test fun missingDimensionsStayEmptyForSectionHiding() {
        val profile = content(
            styleUiState(List(6) { item() }, loadFailed = false),
        )
        assertTrue(profile.tags.isEmpty())
        assertTrue(profile.colors.isEmpty())
        assertEquals(listOf(StyleCategory("上衣", 100)), profile.categories)
        assertTrue(!profile.summary.contains("颜色最多"))
        assertTrue(!profile.summary.contains("风格最多"))
        assertTrue(!profile.summary.contains("件数还不多"))
    }

    @Test fun tinyCategoryPercentLabelIsNotZero() {
        // 200 件上衣加 1 件鞋：鞋真实存在但占比四舍五入为 0，展示小于 1%。
        val items = List(200) { item(Category.TOP) } + item(Category.SHOES)
        val profile = content(styleUiState(items, loadFailed = false))
        val shoes = profile.categories.first { it.name == "鞋" }
        assertEquals(0, shoes.percent)
        assertEquals("<1%", shoes.percentLabel)
    }

    @Test(expected = IllegalArgumentException::class)
    fun categoryPercentOutOfRangeRejected() {
        StyleCategory("针织", 101)
    }
}
