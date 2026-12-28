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
import com.wenwen.wardrobe.ui.wardrobe.WardrobeSearchGestureHolder
import com.wenwen.wardrobe.ui.wardrobe.WardrobeSearchGestureSaver
import com.wenwen.wardrobe.ui.wardrobe.WardrobeSearchGestureState
import com.wenwen.wardrobe.ui.wardrobe.WardrobeSearchIntent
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
    fun searchGestureSaverRoundTripsAndDropsCorruption() {
        // Issue #656：目标进度、手动展开、意图整份往返；
        // 从未保存过是空列表，恢复回空持有者认注入初值。
        val gesture = WardrobeSearchGestureState(
            targetProgress = 0f,
            manualExpanded = true,
            intent = WardrobeSearchIntent.USER_EXPANDED,
        )
        val savedList = with(saverScope) {
            with(WardrobeSearchGestureSaver) {
                save(WardrobeSearchGestureHolder(gesture))
            }
        }
        assertEquals(
            gesture,
            WardrobeSearchGestureSaver.restore(savedList!!)?.gesture,
        )
        val emptyList = with(saverScope) {
            with(WardrobeSearchGestureSaver) {
                save(WardrobeSearchGestureHolder())
            }
        }
        // listSaver 空列表保存为 null 表示不保存，恢复走初值。
        assertNull(emptyList)
        assertNull(
            WardrobeSearchGestureSaver.restore(emptyList<String>())
                ?.gesture,
        )
        // 损坏数据回空不崩；未知意图只丢意图，进度夹回合法区间。
        assertNull(
            WardrobeSearchGestureSaver
                .restore(listOf("x", "true", "NONE"))?.gesture,
        )
        assertNull(
            WardrobeSearchGestureSaver
                .restore(listOf("1.0", "yes", "NONE"))?.gesture,
        )
        assertEquals(
            WardrobeSearchGestureState(
                1f, false, WardrobeSearchIntent.NONE,
            ),
            WardrobeSearchGestureSaver
                .restore(listOf("2.5", "false", "NO_SUCH_INTENT"))
                ?.gesture,
        )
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
    fun gridIndexMappingCoversWarning() {
        // 无警告：标题、搜索、筛选常驻网格外（Issue #255），
        // 单品从 0 起连续排，网格不再插结构行。
        assertEquals(0, wardrobeGridIndexOfVisible(0, hasWarning = false))
        assertEquals(5, wardrobeGridIndexOfVisible(5, hasWarning = false))
        assertEquals(6, wardrobeGridIndexOfVisible(6, hasWarning = false))
        assertEquals(0, wardrobeVisibleIndexOfGrid(0, 24, hasWarning = false))
        assertEquals(5, wardrobeVisibleIndexOfGrid(5, 24, hasWarning = false))
        assertEquals(6, wardrobeVisibleIndexOfGrid(6, 24, hasWarning = false))
        assertNull(wardrobeVisibleIndexOfGrid(99, 24, hasWarning = false))
        // 警告行是网格内唯一结构项，出现时整体后移一位。
        assertEquals(1, wardrobeGridIndexOfVisible(0, hasWarning = true))
        assertEquals(7, wardrobeGridIndexOfVisible(6, hasWarning = true))
        assertEquals(6, wardrobeVisibleIndexOfGrid(7, 24, hasWarning = true))
        assertNull(wardrobeVisibleIndexOfGrid(0, 24, hasWarning = true))
    }

    @Test
    fun anchorCaptureAndResolveSurviveDataChanges() {
        val ids = (0 until 24).map { "item-$it" }
        // 首个可见是第七件，锚定单品 id。
        val anchor = captureWardrobeScrollAnchor(6, 30, ids, hasWarning = false)
        assertEquals(WardrobeScrollAnchor("item-6", 6, 30), anchor)
        // 锚点前新增两件，恢复按 id 定位到新序号，不用旧序号。
        val grown = listOf("new-1", "new-2") + ids
        assertEquals(
            8 to 30,
            resolveWardrobeScrollTarget(anchor, grown, hasWarning = false),
        )
        // 警告行出现时按当前结构定位。
        assertEquals(
            7 to 30,
            resolveWardrobeScrollTarget(anchor, ids, hasWarning = true),
        )
        // 锚点已删（159-4-03）：落原序号附近合法位置，不跳顶不越界。
        val shrunk = ids - "item-6"
        assertEquals(
            6 to 30,
            resolveWardrobeScrollTarget(anchor, shrunk, hasWarning = false),
        )
        // 全部删到只剩三件：序号夹到最后一项。
        assertEquals(
            2 to 30,
            resolveWardrobeScrollTarget(anchor, ids.take(3), hasWarning = false),
        )
        // 空结果（159-4-04）：只落无结果一行，不定位不存在的单品。
        assertEquals(
            0 to 30,
            resolveWardrobeScrollTarget(anchor, emptyList(), hasWarning = false),
        )
    }

    @Test
    fun structuralAnchorRestoresByIndexOnly() {
        val ids = (0 until 24).map { "item-$it" }
        // 首个可见是警告行：不锚单品，恢复保留警告行位置。
        val anchor = captureWardrobeScrollAnchor(0, 12, ids, hasWarning = true)
        assertEquals(WardrobeScrollAnchor(null, 0, 12), anchor)
        assertEquals(
            0 to 12,
            resolveWardrobeScrollTarget(anchor, ids, hasWarning = true),
        )
        assertTrue(resolveWardrobeScrollTarget(
            WardrobeScrollAnchor(), ids, hasWarning = false,
        ) == (0 to 0))
    }

    @Test
    fun legacyGridAnchorMigratesToResidentHeader() {
        val ids = (0 until 24).map { "item-$it" }
        // 旧结构版本 1：标题 0、搜索 1、单品从 2 起。
        // 旧结构项锚点回网格顶，偏移清零。
        assertEquals(
            0 to 0,
            resolveWardrobeScrollTarget(
                WardrobeScrollAnchor(null, 1, 12, gridVersion = 1),
                ids, hasWarning = false,
            ),
        )
        // 旧单品序号按旧前缀上限换算，偏移保留；警告出现时再加一位。
        assertEquals(
            5 to 30,
            resolveWardrobeScrollTarget(
                WardrobeScrollAnchor(null, 8, 30, gridVersion = 1),
                ids, hasWarning = false,
            ),
        )
        assertEquals(
            6 to 30,
            resolveWardrobeScrollTarget(
                WardrobeScrollAnchor(null, 8, 30, gridVersion = 1),
                ids, hasWarning = true,
            ),
        )
        // 旧锚点带 id 时仍按 id 优先，不走序号迁移。
        assertEquals(
            6 to 30,
            resolveWardrobeScrollTarget(
                WardrobeScrollAnchor("item-6", 8, 30, gridVersion = 1),
                ids, hasWarning = false,
            ),
        )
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
        composeRule.onNodeWithContentDescription("筛选").performClick()
        composeRule.onNodeWithContentDescription("上衣 6").performClick()
        composeRule.onNodeWithContentDescription("针织打底，奶白").assertExists()
        tester.emulateSavedInstanceStateRestore()
        composeRule.onNodeWithContentDescription("筛选，已应用 1 项").assertExists()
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
                            pendingCount = 1,
                        )
                    }
                } else {
                    // 借待确认横幅切走后，用空态录入入口切回，模拟 Tab 往返。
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
        composeRule.onNodeWithContentDescription("有 1 件待确认，点按去核对")
            .performClick()
        // 先断言确实离页，防切页变量没记住时假绿。
        composeRule.onNodeWithText("还没有衣服，先录常穿的").assertExists()
        composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .assertDoesNotExist()
        composeRule.onNodeWithText("开始录入").performClick()
        composeRule.onNodeWithContentDescription("羊绒大衣，驼色").assertExists()
        composeRule.onNodeWithContentDescription("衬衫，白色").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("清空搜索").assertExists()
    }
}
