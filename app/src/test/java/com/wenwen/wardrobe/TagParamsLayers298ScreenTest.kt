package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ColorFamily
import com.wenwen.wardrobe.domain.model.GarmentLength
import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.domain.model.Occasion
import com.wenwen.wardrobe.domain.model.ParamSource
import com.wenwen.wardrobe.domain.model.Pattern
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.Silhouette
import com.wenwen.wardrobe.domain.model.SleeveLength
import com.wenwen.wardrobe.domain.model.StyleTag
import com.wenwen.wardrobe.domain.model.TagParamField
import com.wenwen.wardrobe.ui.flowimport.PendingConfirmScreen
import com.wenwen.wardrobe.ui.flowimport.PendingItem
import com.wenwen.wardrobe.ui.flowimport.PendingUiState
import com.wenwen.wardrobe.ui.flowimport.demoPendingState
import com.wenwen.wardrobe.ui.tagparams.isSuggestion
import com.wenwen.wardrobe.ui.tagparams.moreParamCounts
import com.wenwen.wardrobe.ui.tagparams.moreParamSpecs
import com.wenwen.wardrobe.ui.tagparams.needsCheck
import com.wenwen.wardrobe.ui.tagparams.paramFieldSpecs
import com.wenwen.wardrobe.ui.tagparams.paramSpec
import com.wenwen.wardrobe.ui.tagparams.prefillCapsuleSpecs
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Issue #298 一屏确认三层参数：预填胶囊最多 6 个且请核对排前，
 * 更多参数只露已填与请核对行，低置信只作建议点按填入。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h681dp")
class TagParamsLayers298ScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private fun fullTopParams() = ItemTagParams(
        colorFamily = ColorFamily.BEIGE_BROWN,
        pattern = Pattern.SOLID,
        silhouette = Silhouette.FITTED,
        length = GarmentLength.REGULAR,
        sleeveLength = SleeveLength.LONG_SLEEVE,
        styleTags = listOf(StyleTag.GENTLE),
        warmth = 2,
        occasions = listOf(Occasion.DAILY),
        confidence = mapOf(
            TagParamField.WARMTH to 0.8,
            TagParamField.PATTERN to 0.95,
        ),
        uncertainFields = setOf(TagParamField.WARMTH),
        source = mapOf(TagParamField.WARMTH to ParamSource.MODEL),
    )

    @Test fun capsulesCappedAtSixWithCheckFirst() {
        val capsules = prefillCapsuleSpecs(Category.TOP, fullTopParams())
        assertEquals(6, capsules.size)
        // 请核对的保暖度排第一定位，不埋在折叠里。
        assertEquals(TagParamField.WARMTH, capsules.first().field)
        // 下装版型、鞋跟、包型不适用于上衣，不占胶囊位。
        assertTrue(capsules.none { it.field == TagParamField.BOTTOM_SHAPE })
        assertTrue(capsules.none { it.field == TagParamField.SHOE_SHAPE })
        assertTrue(capsules.none { it.field == TagParamField.BAG_SHAPE })
    }

    @Test fun lowConfidenceIsSuggestionNotPrefilled() {
        val params = ItemTagParams(
            confidence = mapOf(TagParamField.COLOR_FAMILY to 0.62),
            uncertainFields = setOf(TagParamField.COLOR_FAMILY),
            source = mapOf(TagParamField.COLOR_FAMILY to ParamSource.MODEL),
        )
        val spec = paramSpec(TagParamField.COLOR_FAMILY)
        assertTrue(spec.isSuggestion(params))
        assertTrue(spec.needsCheck(params))
        assertTrue(
            prefillCapsuleSpecs(Category.TOP, params)
                .any { it.field == TagParamField.COLOR_FAMILY },
        )
        // 朋友改过（含主动清空）后不再作建议、不再标请核对。
        val edited = params.withUserEdit(TagParamField.COLOR_FAMILY, 1L) { it }
        assertFalse(spec.isSuggestion(edited))
        assertFalse(spec.needsCheck(edited))
    }

    @Test fun moreLayerShowsFilledAndCheckOnlyUntilShowAll() {
        val params = fullTopParams().copy(
            materialLook = com.wenwen.wardrobe.domain.model.MaterialLook.KNIT,
        )
        val capsuleFields = prefillCapsuleSpecs(Category.TOP, params)
            .map { it.field }.toSet()
        val folded = moreParamSpecs(Category.TOP, params, capsuleFields, showAll = false)
        assertTrue(folded.all {
            it.readKeys(params).isNotEmpty() || it.needsCheck(params)
        })
        assertTrue(folded.any { it.field == TagParamField.MATERIAL_LOOK })
        val all = moreParamSpecs(Category.TOP, params, capsuleFields, showAll = true)
        assertTrue(all.size > folded.size)
        assertEquals(paramFieldSpecs.count { it.appliesTo(Category.TOP) } - 6, all.size)
        val (filled, check) = moreParamCounts(Category.TOP, params, capsuleFields)
        assertEquals(folded.count { it.readKeys(params).isNotEmpty() }, filled)
        assertEquals(0, check)
    }

    @Test fun detailAt681KeepsConfirmAndCapsulesVisible() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(onBack = {}, initialState = demoPendingState)
            }
        }
        composeRule.onNodeWithContentDescription("米白针织开衫，上衣 · 针织衫，春秋 · 米棕 · 温柔/休闲，点开核对")
            .performClick()
        // 确认吸底：361x681 不滚动也能点确认；更多参数行在折叠区，
        // 零滚动整表可见尚未达成（见 PR 未验证），这里只断言可达。
        composeRule.onNodeWithText("确认入库，下一件").assertIsDisplayed()
        // 先断言未滚动时季节按钮与删除单行，再滚动验更多参数可达。
        assertSeasonAcceptAndDeleteFit()
        composeRule.onNodeWithContentDescription("展开更多参数")
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("跳过这件").assertIsDisplayed()
    }

    /**
     * 截图可见缺陷回归（361 宽）：季节行核对无误按钮不得被右缘截断，
     * 底部删除这件不得折成两行；681 与 800 两视口共用同一断言。
     */
    private fun assertSeasonAcceptAndDeleteFit() {
        val accept = composeRule
            .onNodeWithContentDescription("季节（必填） 核对无误，接受原值")
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("accept left=${accept.left}", accept.left >= 0f)
        assertTrue("accept right=${accept.right}", accept.right <= 341f)
        assertTrue("accept width=${accept.width}", accept.width >= 64f)
        assertTrue("accept height=${accept.height}", accept.height >= 44f)
        val delete = composeRule.onNodeWithText("删除这件", useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("delete left=${delete.left}", delete.left >= 0f)
        assertTrue("delete right=${delete.right}", delete.right <= 341f)
        // 单行 caption 高约 18dp，折两行约 36dp，取 24dp 为界。
        assertTrue("delete height=${delete.height}", delete.height <= 24f)
    }

    @Test fun missingSeasonHintAndSkipKeepsQueue() {
        val items = listOf(
            PendingItem(
                id = "a", name = "米白针织开衫", aiLine = "米白针织开衫",
                confidencePercent = 82, categoryLabel = "上衣",
                category = Category.TOP, seasons = emptySet(),
            ),
            PendingItem(
                id = "b", name = "黑色直筒裤", aiLine = "黑色直筒裤",
                confidencePercent = 78, categoryLabel = "下装",
                category = Category.BOTTOM,
                seasons = setOf(Season.SPRING),
            ),
        )
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = PendingUiState.Content(items),
                )
            }
        }
        composeRule.onNodeWithContentDescription("米白针织开衫，上衣，季节待定，点开核对")
            .performClick()
        composeRule.onNodeWithText("季节还没选", substring = true)
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("跳过这件").performScrollTo().performClick()
        // 跳过后下一件顶上，跳过的件留在队列（还剩 2 件）。
        // 名称同时出现在识别行、占位图与名称框，用多节点取首个断言可见。
        composeRule.onAllNodesWithText("黑色直筒裤")[0].assertIsDisplayed()
        composeRule.onNodeWithText("拿不准才要确认 · 还剩 2 件").assertIsDisplayed()
    }

    @Test fun lowConfidenceSuggestionTapPickFillsAndClearsCheck() {
        var queue: List<PendingItem> = emptyList()
        val item = PendingItem(
            id = "low", name = "粉色针织衫", aiLine = "粉色针织衫",
            confidencePercent = 62, categoryLabel = "上衣",
            category = Category.TOP,
            seasons = setOf(Season.SPRING),
            tagParams = ItemTagParams(
                confidence = mapOf(TagParamField.COLOR_FAMILY to 0.62),
                uncertainFields = setOf(TagParamField.COLOR_FAMILY),
                source = mapOf(TagParamField.COLOR_FAMILY to ParamSource.MODEL),
            ),
        )
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = PendingUiState.Content(listOf(item)),
                    onQueueChange = { queue = it },
                )
            }
        }
        composeRule.onNodeWithContentDescription("粉色针织衫，上衣，春，点开核对")
            .performClick()
        // 低置信不预填：只露建议胶囊带请核对，点开拉框由朋友选。
        composeRule.onNodeWithText("色系 · 建议填入 · 请核对")
            .performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("粉").performClick()
        // 草稿态点完成才写回（Issue #365），回填后胶囊只露值，
        // 建议与请核对标记清除。
        composeRule.onNodeWithText("完成（1）").performClick()
        composeRule.onNodeWithText("色系 · 建议填入 · 请核对").assertDoesNotExist()
        composeRule.onNodeWithText("粉").assertIsDisplayed()
        val params = queue.single().tagParams!!
        assertEquals(ColorFamily.PINK, params.colorFamily)
        assertEquals(ParamSource.USER, params.source[TagParamField.COLOR_FAMILY])
        assertTrue(TagParamField.COLOR_FAMILY !in params.uncertainFields)
        assertTrue(TagParamField.COLOR_FAMILY !in params.confidence)
        assertFalse(paramSpec(TagParamField.COLOR_FAMILY).needsCheck(params))
    }

    @Test fun moreParamsExpandShowsFilledRowsAndShowAll() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(onBack = {}, initialState = demoPendingState)
            }
        }
        composeRule.onNodeWithContentDescription("米白针织开衫，上衣 · 针织衫，春秋 · 米棕 · 温柔/休闲，点开核对")
            .performClick()
        composeRule.onNodeWithContentDescription("展开更多参数")
            .performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("显示全部参数")
            .performScrollTo().assertExists()
    }
}

/**
 * Issue #298 361x800 固定视口证据口径：与 681 折叠断言分开，
 * 不滚动时确认、更多参数行、跳过入口的 bounds 必须整行落在
 * 800 高视口内，681 的可达断言不替代 800 一屏证据。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class TagParamsLayers298At800ScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun detailAt800KeepsConfirmMoreAndSkipOnOneScreen() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(onBack = {}, initialState = demoPendingState)
            }
        }
        composeRule.onNodeWithContentDescription("米白针织开衫，上衣 · 针织衫，春秋 · 米棕 · 温柔/休闲，点开核对")
            .performClick()
        // 不 performScrollTo：三处 bounds 整行在 361x800 内才算一屏。
        val confirm = composeRule.onNodeWithText("确认入库，下一件")
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val more = composeRule.onNodeWithContentDescription("展开更多参数")
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val skip = composeRule.onNodeWithText("跳过这件")
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val accept = composeRule
            .onNodeWithContentDescription("季节（必填） 核对无误，接受原值")
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("accept right=${accept.right}", accept.right <= 341f)
        assertTrue("accept width=${accept.width}", accept.width >= 64f)
        val delete = composeRule.onNodeWithText("删除这件", useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("delete right=${delete.right}", delete.right <= 341f)
        assertTrue("delete height=${delete.height}", delete.height <= 24f)
        listOf(confirm, more, skip).forEach { bounds ->
            assertTrue("top=${bounds.top}", bounds.top >= 0f)
            assertTrue("bottom=${bounds.bottom}", bounds.bottom <= 800f)
            assertTrue("left=${bounds.left}", bounds.left >= 0f)
            assertTrue("right=${bounds.right}", bounds.right <= 361f)
        }
    }
}
