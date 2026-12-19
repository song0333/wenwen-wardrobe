package com.wenwen.wardrobe

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.wenwen.wardrobe.domain.model.ColorFamily
import com.wenwen.wardrobe.domain.model.GarmentLength
import com.wenwen.wardrobe.domain.model.Occasion
import com.wenwen.wardrobe.domain.model.Pattern
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.Silhouette
import com.wenwen.wardrobe.domain.model.StyleTag
import com.wenwen.wardrobe.domain.model.Subcategory
import com.wenwen.wardrobe.domain.model.TagParamField
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.wardrobe.WardrobeController
import com.wenwen.wardrobe.ui.wardrobe.WardrobeFilter
import com.wenwen.wardrobe.ui.wardrobe.WardrobeParamFilter
import com.wenwen.wardrobe.ui.wardrobe.WardrobeSavedState
import com.wenwen.wardrobe.ui.wardrobe.WardrobeSavedStateSaver
import com.wenwen.wardrobe.ui.wardrobe.WardrobeScreen
import com.wenwen.wardrobe.ui.wardrobe.WardrobeScrollAnchor
import com.wenwen.wardrobe.ui.wardrobe.WardrobeScrollAnchorSaver
import com.wenwen.wardrobe.ui.wardrobe.WardrobeUiState
import com.wenwen.wardrobe.ui.wardrobe.captureWardrobeScrollAnchor
import com.wenwen.wardrobe.ui.wardrobe.demoWardrobeEntries
import com.wenwen.wardrobe.ui.wardrobe.resolveWardrobeScrollTarget
import com.wenwen.wardrobe.ui.wardrobe.toParamFilter
import com.wenwen.wardrobe.ui.wardrobe.toWardrobeFilter
import com.wenwen.wardrobe.ui.wardrobe.validated
import com.wenwen.wardrobe.ui.wardrobe.wardrobeGridIndexOfVisible
import com.wenwen.wardrobe.ui.wardrobe.wardrobeSavedStateOf
import com.wenwen.wardrobe.ui.wardrobe.wardrobeVisibleIndexOfGrid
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
 * 衣橱页状态恢复（Issue #186，159-4-01 至 04）：保存态编解码与词表校验、
 * 网格锚点映射与已删落点、保存恢复和 holder 切页后搜索筛选保留。
 * 真实 Tab 与详情返回路径等 #183 宿主合入后验，本文件只验页面内保存。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class WardrobeSavedStateTest {
    @get:Rule val composeRule = createComposeRule()

    private val saverScope = object : SaverScope {
        override fun canBeSaved(value: Any): Boolean = true
    }

    private fun fullParamFilter() = WardrobeParamFilter(
        seasons = setOf(Season.WINTER, Season.AUTUMN),
        colorFamily = ColorFamily.PINK,
        subcategory = Subcategory.CARDIGAN,
        pattern = Pattern.SOLID,
        length = GarmentLength.LONG,
        silhouette = Silhouette.FITTED,
        warmth = 3,
        styleTag = StyleTag.GENTLE,
        occasion = Occasion.DATE,
        formality = 2,
    )

    @Test
    fun savedStateRoundTripsAllFields() {
        val anchor = WardrobeScrollAnchor("demo-coat", 9, 42)
        val saved = wardrobeSavedStateOf(
            "大衣", WardrobeFilter.OUTERWEAR, fullParamFilter(), anchor,
        )
        assertEquals("OUTERWEAR", saved.category)
        assertEquals(setOf("WINTER", "AUTUMN"), saved.seasons)
        assertEquals(setOf("PINK"), saved.moreFilters[TagParamField.COLOR_FAMILY])
        assertEquals(setOf("3"), saved.moreFilters[TagParamField.WARMTH])
        assertEquals(WardrobeFilter.OUTERWEAR, saved.toWardrobeFilter())
        assertEquals(fullParamFilter(), saved.toParamFilter())
        assertEquals(anchor, saved.scrollAnchor())
        // Saver 往返后整份一致，搜索词含分隔符也不串位。
        val tricky = saved.copy(query = "a;b=c,d")
        val savedList = with(saverScope) {
            with(WardrobeSavedStateSaver) { save(tricky) }
        }
        val restored = WardrobeSavedStateSaver.restore(savedList!!)
        assertEquals(tricky, restored)
        val anchorList = with(saverScope) {
            with(WardrobeScrollAnchorSaver) { save(anchor) }
        }
        val anchorRestored = WardrobeScrollAnchorSaver.restore(anchorList!!)
        assertEquals(anchor, anchorRestored)
    }

    @Test
    fun unknownSchemaAndValuesAreDropped() {
        assertNull(WardrobeSavedState(schemaVersion = 99).validated())
        val saved = WardrobeSavedState(
            query = "针织",
            category = "NO_SUCH_CATEGORY",
            seasons = setOf("WINTER", "NO_SUCH_SEASON"),
            moreFilters = mapOf(
                TagParamField.COLOR_FAMILY to setOf("NO_SUCH_COLOR"),
                TagParamField.WARMTH to setOf("9"),
                TagParamField.FORMALITY to setOf("abc", "4"),
                "noSuchField" to setOf("X"),
            ),
            anchorItemId = "",
            firstVisibleIndex = -3,
            firstVisibleOffset = -1,
        ).validated()!!
        assertEquals("针织", saved.query)
        assertNull(saved.category)
        assertEquals(setOf("WINTER"), saved.seasons)
        assertEquals(
            mapOf(TagParamField.FORMALITY to setOf("4")),
            saved.moreFilters,
        )
        assertNull(saved.anchorItemId)
        assertEquals(0, saved.firstVisibleIndex)
        assertEquals(0, saved.firstVisibleOffset)
        // 损坏的 Saver 数据回默认，不崩。
        val corrupted = WardrobeSavedStateSaver.restore(listOf("x"))
        assertEquals(WardrobeSavedState(), corrupted)
    }

    @Test
    fun controllerRestoresSavedFilterAndRecomputes() {
        val saved = wardrobeSavedStateOf(
            "针织", WardrobeFilter.TOP,
            WardrobeParamFilter(colorFamily = ColorFamily.PINK),
        )
        val controller = WardrobeController(demoWardrobeEntries)
        controller.restoreSavedState(saved)
        assertEquals("针织", controller.query)
        assertEquals(WardrobeFilter.TOP, controller.filter)
        assertEquals(listOf("粉色开衫"), controller.visibleEntries.map { it.name })
        // 未知 schema 整份回默认，结果集回到全部。
        controller.restoreSavedState(WardrobeSavedState(schemaVersion = 99, query = "针织"))
        assertEquals("", controller.query)
        assertEquals(demoWardrobeEntries.size, controller.visibleEntries.size)
    }

    @Test
    fun gridIndexMappingCoversEntryRowAndWarning() {
        // 无警告：标题 0、搜索 1、首屏六件 2..7、入口行 8、第七件 9。
        assertEquals(2, wardrobeGridIndexOfVisible(0, hasWarning = false))
        assertEquals(7, wardrobeGridIndexOfVisible(5, hasWarning = false))
        assertEquals(9, wardrobeGridIndexOfVisible(6, hasWarning = false))
        assertEquals(0, wardrobeVisibleIndexOfGrid(2, 24, hasWarning = false))
        assertEquals(5, wardrobeVisibleIndexOfGrid(7, 24, hasWarning = false))
        assertNull(wardrobeVisibleIndexOfGrid(8, 24, hasWarning = false))
        assertEquals(6, wardrobeVisibleIndexOfGrid(9, 24, hasWarning = false))
        assertNull(wardrobeVisibleIndexOfGrid(1, 24, hasWarning = false))
        assertNull(wardrobeVisibleIndexOfGrid(99, 24, hasWarning = false))
        // 警告行出现时整体后移一位，按当前结构映射不错位。
        assertEquals(3, wardrobeGridIndexOfVisible(0, hasWarning = true))
        assertEquals(10, wardrobeGridIndexOfVisible(6, hasWarning = true))
        assertEquals(6, wardrobeVisibleIndexOfGrid(10, 24, hasWarning = true))
    }

    @Test
    fun anchorCaptureAndResolveSurviveDataChanges() {
        val ids = (0 until 24).map { "item-$it" }
        // 首个可见是第七件（入口行之后），锚定单品 id。
        val anchor = captureWardrobeScrollAnchor(9, 30, ids, hasWarning = false)
        assertEquals(WardrobeScrollAnchor("item-6", 9, 30), anchor)
        // 锚点前新增两件，恢复按 id 定位到新序号，不用旧序号。
        val grown = listOf("new-1", "new-2") + ids
        assertEquals(
            11 to 30,
            resolveWardrobeScrollTarget(anchor, grown, hasWarning = false),
        )
        // 警告行出现时按当前结构定位。
        assertEquals(
            10 to 30,
            resolveWardrobeScrollTarget(anchor, ids, hasWarning = true),
        )
        // 锚点已删（159-4-03）：落原序号附近合法位置，不跳顶不越界。
        val shrunk = ids - "item-6"
        assertEquals(
            9 to 30,
            resolveWardrobeScrollTarget(anchor, shrunk, hasWarning = false),
        )
        // 全部删到只剩三件：序号夹到最后一项。
        assertEquals(
            5 to 30,
            resolveWardrobeScrollTarget(anchor, ids.take(3), hasWarning = false),
        )
        // 空结果（159-4-04）：只落结构项范围，不定位不存在的单品。
        assertEquals(
            3 to 30,
            resolveWardrobeScrollTarget(anchor, emptyList(), hasWarning = false),
        )
    }

    @Test
    fun structuralAnchorRestoresByIndexOnly() {
        val ids = (0 until 24).map { "item-$it" }
        // 首个可见是搜索行：不锚单品，恢复保留标题和搜索的相对位置。
        val anchor = captureWardrobeScrollAnchor(1, 12, ids, hasWarning = false)
        assertEquals(WardrobeScrollAnchor(null, 1, 12), anchor)
        assertEquals(
            1 to 12,
            resolveWardrobeScrollTarget(anchor, ids, hasWarning = false),
        )
        assertTrue(resolveWardrobeScrollTarget(
            WardrobeScrollAnchor(), ids, hasWarning = false,
        ) == (0 to 0))
    }

    @Test
    fun searchAndFilterSurviveSavedStateRestore() {
        // 159-4-01 页面内口径：模拟进程被杀的保存恢复，搜索词与分类保留。
        val tester = StateRestorationTester(composeRule)
        tester.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeScreen(
                    onNavigate = {},
                    state = WardrobeUiState.Content(demoWardrobeEntries),
                    isDemo = true,
                )
            }
        }
        composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .performTextInput("针织")
        composeRule.onNodeWithContentDescription("上衣").performClick()
        composeRule.onNodeWithContentDescription("针织打底，奶白").assertExists()
        tester.emulateSavedInstanceStateRestore()
        composeRule.onNodeWithContentDescription("上衣").assertIsSelected()
        composeRule.onNodeWithContentDescription("针织打底，奶白").assertExists()
        composeRule.onNodeWithContentDescription("羊绒大衣，驼色").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("清空搜索").assertExists()
    }

    @Test
    fun searchAndFilterSurviveHolderTabSwitch() {
        // 模拟 #183 宿主 SaveableStateProvider：切走再回来页面状态保留，
        // 本页不自创导航接口，只验 rememberSaveable 与 holder 兼容。
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                val holder = rememberSaveableStateHolder()
                var showWardrobe by remember { mutableStateOf(true) }
                if (showWardrobe) {
                    holder.SaveableStateProvider(key = "wardrobe") {
                        WardrobeScreen(
                            onNavigate = { showWardrobe = false },
                            state = WardrobeUiState.Content(demoWardrobeEntries),
                            isDemo = true,
                        )
                    }
                } else {
                    // 借设置入口切走后，用同一回调切回，模拟 Tab 往返。
                    WardrobeScreen(
                        onNavigate = { showWardrobe = true },
                        state = WardrobeUiState.Empty,
                    )
                }
            }
        }
        composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .performTextInput("大衣")
        composeRule.onNodeWithContentDescription("羊绒大衣，驼色").assertExists()
        composeRule.onNodeWithContentDescription("打开设置").performClick()
        // 先断言确实离页，防切页变量没记住时假绿。
        composeRule.onNodeWithText("还没有衣服，先录常穿的").assertExists()
        composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .assertDoesNotExist()
        composeRule.onNodeWithContentDescription("打开设置").performClick()
        composeRule.onNodeWithContentDescription("羊绒大衣，驼色").assertExists()
        composeRule.onNodeWithContentDescription("衬衫，白色").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("清空搜索").assertExists()
    }
}
