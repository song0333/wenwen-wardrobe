package com.wenwen.wardrobe

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Occasion
import com.wenwen.wardrobe.domain.model.Subcategory
import com.wenwen.wardrobe.domain.model.TagParamField
import com.wenwen.wardrobe.ui.tagparams.CategorySubcategorySheetContent
import com.wenwen.wardrobe.ui.tagparams.ParamOptionSheetContent
import com.wenwen.wardrobe.ui.tagparams.paramSpec
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * Issue #365 参数选择抽屉：草稿提交、选满提示、计数三处同步、
 * 底部双按钮平分、单选与品类抽屉同语言回归。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class TagParamsSheet365Test {
    @get:Rule val composeRule = createComposeRule()

    private fun setOccasionSheet(
        selected: Set<String>,
        confirmed: MutableList<Set<String>>,
        dismissed: MutableList<Boolean>,
    ) {
        val spec = paramSpec(TagParamField.OCCASIONS)
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                Box(
                    Modifier.fillMaxSize()
                        .background(LocalWenwenColors.current.pageBackground),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    ParamOptionSheetContent(
                        title = spec.title,
                        options = spec.options,
                        selectedKeys = selected,
                        multi = spec.multi,
                        maxSelect = spec.maxSelect,
                        onConfirm = { confirmed.add(it) },
                        onDismiss = { dismissed.add(true) },
                    )
                }
            }
        }
    }

    @Test
    fun fullSelectionHintAndCountSync() {
        val confirmed = mutableListOf<Set<String>>()
        val dismissed = mutableListOf<Boolean>()
        setOccasionSheet(
            selected = setOf(
                Occasion.DAILY.name, Occasion.WORK.name, Occasion.DATE.name,
            ),
            confirmed = confirmed,
            dismissed = dismissed,
        )
        // 打开展示已保存值，计数三处同步：标题胶囊、勾选、完成按钮。
        composeRule.onNodeWithText("已选 3/3").assertIsDisplayed()
        composeRule.onNodeWithText("最多选 3 个，点完成才保存").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("日常，已选").assertIsDisplayed()
        composeRule.onNodeWithText("完成（3）").assertIsDisplayed()
        // 选满再点未选项给轻提示，不静默，计数不变。
        composeRule.onNodeWithContentDescription("聚会").performClick()
        composeRule.onNodeWithText("最多选择 3 个场合").assertIsDisplayed()
        composeRule.onNodeWithText("已选 3/3").assertIsDisplayed()
        // 取消已选后提示消失，其余恢复可选。
        composeRule.onNodeWithContentDescription("日常，已选").performClick()
        composeRule.onNodeWithText("已选 2/3").assertIsDisplayed()
        composeRule.onNodeWithText("完成（2）").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("聚会").performClick()
        composeRule.onNodeWithText("已选 3/3").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("聚会，已选").assertIsDisplayed()
        // 草稿未点完成不写回。
        assertTrue(confirmed.isEmpty())
        composeRule.onNodeWithText("完成（3）").performClick()
        assertEquals(
            listOf(setOf(Occasion.WORK.name, Occasion.DATE.name, Occasion.PARTY.name)),
            confirmed,
        )
        assertTrue(dismissed.isEmpty())
    }

    @Test
    fun cancelAbandonsDraft() {
        val confirmed = mutableListOf<Set<String>>()
        val dismissed = mutableListOf<Boolean>()
        setOccasionSheet(
            selected = setOf(Occasion.DAILY.name),
            confirmed = confirmed,
            dismissed = dismissed,
        )
        composeRule.onNodeWithText("已选 1/3").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("上班").performClick()
        composeRule.onNodeWithText("完成（2）").assertIsDisplayed()
        composeRule.onNodeWithText("取消").performClick()
        assertEquals(listOf(true), dismissed)
        assertTrue(confirmed.isEmpty())
    }

    @Test
    fun singleSelectDraftAndClear() {
        val spec = paramSpec(TagParamField.COLOR_FAMILY)
        val confirmed = mutableListOf<Set<String>>()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ParamOptionSheetContent(
                    title = spec.title,
                    options = spec.options,
                    selectedKeys = setOf(spec.options[0].key),
                    multi = spec.multi,
                    maxSelect = spec.maxSelect,
                    onConfirm = { confirmed.add(it) },
                    onDismiss = {},
                )
            }
        }
        composeRule.onNodeWithText("已选 1/1").assertIsDisplayed()
        composeRule.onNodeWithText("选一个，点完成才保存").assertIsDisplayed()
        // 单选点选只改草稿，不立即写回关闭。
        composeRule.onNodeWithContentDescription(spec.options[1].label).performClick()
        assertTrue(confirmed.isEmpty())
        composeRule.onNodeWithText("完成（1）").performClick()
        assertEquals(listOf(setOf(spec.options[1].key)), confirmed)
    }

    @Test
    fun categorySheetDraftConfirm() {
        val picked = mutableListOf<Pair<Category, Subcategory?>>()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                CategorySubcategorySheetContent(
                    currentCategory = Category.TOP,
                    currentSubcategory = Subcategory.T_SHIRT,
                    onPick = { c, s -> picked.add(c to s) },
                    onDismiss = {},
                )
            }
        }
        composeRule.onNodeWithText("已选 1/1").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("衬衫").performClick()
        assertTrue(picked.isEmpty())
        composeRule.onNodeWithText("完成（1）").performClick()
        assertEquals(listOf(Category.TOP to Subcategory.SHIRT), picked)
    }

    @Test
    fun actionBarEqualWidthAndRowHeight() {
        val confirmed = mutableListOf<Set<String>>()
        val dismissed = mutableListOf<Boolean>()
        setOccasionSheet(
            selected = setOf(Occasion.DAILY.name),
            confirmed = confirmed,
            dismissed = dismissed,
        )
        val density = composeRule.density.density
        fun boundsDp(text: String): Triple<Float, Float, Float> {
            val b = composeRule.onNodeWithText(text)
                .fetchSemanticsNode().boundsInRoot
            return Triple(b.left / density, b.width / density, b.height / density)
        }
        val cancel = boundsDp("取消")
        val confirm = boundsDp("完成（1）")
        // 361dp 外边距各 16、间距 12、平分各约 158.5dp，高 48dp。
        assertTrue("cancel left ${cancel.first}", abs(cancel.first - 16f) <= 1f)
        assertTrue("cancel width ${cancel.second}", abs(cancel.second - 158.5f) <= 1f)
        assertTrue("confirm width ${confirm.second}", abs(confirm.second - 158.5f) <= 1f)
        assertTrue("cancel height ${cancel.third}", abs(cancel.third - 48f) <= 1f)
        assertTrue("confirm height ${confirm.third}", abs(confirm.third - 48f) <= 1f)
        val row = composeRule.onNodeWithContentDescription("日常，已选")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "row height ${row.height / density}",
            abs(row.height / density - 56f) <= 1f,
        )
    }

    @Test
    fun fontScale140ConfirmNotTruncated() {
        val spec = paramSpec(TagParamField.OCCASIONS)
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                val density = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(density.density, fontScale = 1.4f),
                ) {
                    ParamOptionSheetContent(
                        title = spec.title,
                        options = spec.options,
                        selectedKeys = setOf(
                            Occasion.DAILY.name, Occasion.WORK.name,
                            Occasion.DATE.name,
                        ),
                        multi = spec.multi,
                        maxSelect = spec.maxSelect,
                        onConfirm = {},
                        onDismiss = {},
                    )
                }
            }
        }
        composeRule.onNodeWithText("完成（3）").assertIsDisplayed()
        composeRule.onNodeWithText("取消").assertIsDisplayed()
        val density = composeRule.density.density
        val b = composeRule.onNodeWithText("完成（3）")
            .fetchSemanticsNode().boundsInRoot
        assertTrue("right ${b.right / density}", b.right / density <= 361f)
    }
}
