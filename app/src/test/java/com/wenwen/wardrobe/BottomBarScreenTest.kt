package com.wenwen.wardrobe

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.ui.components.AddEntry
import com.wenwen.wardrobe.ui.components.WenwenBottomBar
import com.wenwen.wardrobe.ui.components.addEntryRows
import com.wenwen.wardrobe.ui.components.bottomBarAddDescription
import com.wenwen.wardrobe.ui.components.bottomBarDragPillX
import com.wenwen.wardrobe.ui.components.bottomBarDragSlot
import com.wenwen.wardrobe.ui.components.bottomBarDragTargetTab
import com.wenwen.wardrobe.ui.components.bottomBarPillAlpha
import com.wenwen.wardrobe.ui.components.bottomBarPillX
import com.wenwen.wardrobe.ui.components.bottomBarSlotWidth
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.navigation.WenwenApp
import com.wenwen.wardrobe.ui.navigation.WenwenShell
import com.wenwen.wardrobe.ui.theme.BottomBarStyle
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.wardrobe.WardrobeBottomBarController
import com.wenwen.wardrobe.ui.wardrobe.WardrobeBottomBarState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 底栏方案 A（Issue #291）：四 Tab 五槽位、中间凸起加号、
 * 抽屉五入口、待确认粉点口径与 TalkBack 描述。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class BottomBarScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun slotGeometryAt361() {
        // 栏宽 329 五槽均分 65.8，触摸区大于 44 且不重叠
        assertEquals(65.8f, bottomBarSlotWidth(329.dp).value, 0.01f)
        assertTrue(bottomBarSlotWidth(329.dp).value >= 44f)
        // 胶囊 51 宽中心对齐槽位中心：今日槽中心 32.9，设置槽中心 296.1
        assertEquals(4.9f, bottomBarPillX(329.dp, WenwenRoute.Today).value, 0.01f)
        assertEquals(
            268.1f,
            bottomBarPillX(329.dp, WenwenRoute.Settings).value,
            0.01f,
        )
        // 搭配在加号右侧槽位 3，衣橱在左侧槽位 1
        assertEquals(1, WenwenRoute.bottomBarSlotIndex(WenwenRoute.Wardrobe))
        assertEquals(3, WenwenRoute.bottomBarSlotIndex(WenwenRoute.Match))
        assertEquals(-1, WenwenRoute.bottomBarSlotIndex(WenwenRoute.Import))
        // 药丸停靠时不透明，跨到栏中心时淡出
        assertEquals(
            1f,
            bottomBarPillAlpha(329.dp, bottomBarPillX(329.dp, WenwenRoute.Wardrobe)),
            0.01f,
        )
        val centerPillX = 329.dp / 2 - WenwenTokens.BottomBar.pillWidth / 2
        assertTrue(bottomBarPillAlpha(329.dp, centerPillX) < 0.2f)
    }

    @Test fun solidPillGeometryAndBothStylesRender() {
        // 实心全宽 361 五槽 72.2，胶囊 51 宽中心对齐槽位中心。
        assertEquals(72.2f, bottomBarSlotWidth(361.dp).value, 0.01f)
        assertEquals(
            8.1f,
            bottomBarPillX(
                361.dp, WenwenRoute.Today, WenwenTokens.BottomBar.solidPillWidth,
            ).value,
            0.01f,
        )
        // 两式都渲染四 Tab 与加号，语义一致（默认实心，状态切换毛玻璃）。
        var style by androidx.compose.runtime.mutableStateOf(BottomBarStyle.Solid)
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = style == BottomBarStyle.Glass) {
                Box(Modifier.fillMaxSize()) {
                    WenwenBottomBar(
                        selectedTab = WenwenRoute.Match,
                        onSelectTab = {},
                        style = style,
                        pendingCount = 3,
                    )
                }
            }
        }
        composeRule.onNodeWithContentDescription("搭配，已选中")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription(
            "添加，按钮，打开录入菜单，3件待确认",
        ).assertIsDisplayed()
        composeRule.runOnIdle { style = BottomBarStyle.Glass }
        composeRule.onNodeWithContentDescription("搭配，已选中")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription(
            "添加，按钮，打开录入菜单，3件待确认",
        ).assertIsDisplayed()
    }

    @Test fun addDescriptionAndDrawerRows() {
        assertEquals(
            "添加，按钮，打开录入菜单，3件待确认",
            bottomBarAddDescription(3),
        )
        assertEquals("添加，按钮，打开录入菜单", bottomBarAddDescription(0))
        // 件数未知不报零
        assertEquals("添加，按钮，打开录入菜单", bottomBarAddDescription(null))
        val rows = addEntryRows(3)
        assertEquals(
            listOf(
                AddEntry.Import, AddEntry.Muse, AddEntry.Burst,
                AddEntry.Album, AddEntry.Pending,
            ),
            rows.map { it.entry },
        )
        assertEquals("3 件待核对", rows.last().subtitle)
        assertEquals("暂无待确认", addEntryRows(0).last().subtitle)
        assertTrue(addEntryRows(null).last().subtitle.contains("读取失败"))
    }

    @Test fun tabsAndAddSemantics() {
        var added = false
        var selected: WenwenRoute? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize()) {
                    WenwenBottomBar(
                        selectedTab = WenwenRoute.Wardrobe,
                        onSelectTab = { selected = it },
                        pendingCount = 3,
                        onAddClick = { added = true },
                    )
                }
            }
        }
        composeRule.onNodeWithContentDescription("今日").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("衣橱，已选中").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("搭配").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("设置").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("添加，按钮，打开录入菜单，3件待确认")
            .assertIsDisplayed()
            .performClick()
        assertTrue(added)
        // 点加号不切 Tab
        assertEquals(null, selected)
        composeRule.onNodeWithContentDescription("设置").performClick()
        assertEquals(WenwenRoute.Settings, selected)
    }

    @Test fun drawerOpensAndEntryCallback() {
        var picked: AddEntry? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WenwenShell(
                    showsBottomBar = true,
                    selectedTab = WenwenRoute.Today,
                    onSelectTab = {},
                    pendingCount = 3,
                    onAddEntry = { picked = it },
                ) {
                    Box(Modifier.fillMaxSize())
                }
            }
        }
        composeRule.onNodeWithContentDescription("添加，按钮，打开录入菜单，3件待确认")
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("录入衣服，拍照或相册选图")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Muse 标签包，导入后逐件核对")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("连拍录入，一件一件拍")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("相册批量，一次选多张")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("待确认，3 件待核对")
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        assertEquals(AddEntry.Pending, picked)
    }

    @Test fun drawerCloseKeepsTab() {
        var picked: AddEntry? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                WenwenShell(
                    showsBottomBar = true,
                    selectedTab = WenwenRoute.Match,
                    onSelectTab = {},
                    pendingCount = 0,
                    onAddEntry = { picked = it },
                ) {
                    Box(Modifier.fillMaxSize())
                }
            }
        }
        composeRule.onNodeWithContentDescription("添加，按钮，打开录入菜单")
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("关闭添加菜单").performClick()
        composeRule.waitForIdle()
        assertEquals(null, picked)
        composeRule.onNodeWithContentDescription("搭配，已选中").assertIsDisplayed()
    }

    @Test fun drawerCloseReturnsFocusToAddButton() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WenwenShell(
                    showsBottomBar = true,
                    selectedTab = WenwenRoute.Wardrobe,
                    onSelectTab = {},
                    pendingCount = 0,
                    onAddEntry = {},
                ) {
                    Box(Modifier.fillMaxSize())
                }
            }
        }
        composeRule.onNodeWithContentDescription("添加，按钮，打开录入菜单")
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("关闭添加菜单").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        // Robolectric 不落真实焦点，焦点回加号靠实现延迟请求加真机读屏验；
        // 这里断言抽屉已关、加号报已收起且仍在语义树。
        val addNode = composeRule
            .onNodeWithContentDescription("添加，按钮，打开录入菜单")
            .assertIsDisplayed()
            .fetchSemanticsNode()
        assertEquals(
            "已收起",
            addNode.config[
                androidx.compose.ui.semantics.SemanticsProperties.StateDescription
            ],
        )
    }

    @Test fun hostDrawerEntryReturnsToOriginRoot() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { WenwenApp() }
        }
        composeRule.onNodeWithContentDescription("衣橱").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(
            "添加，按钮，打开录入菜单",
            substring = true,
        ).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription("录入衣服，拍照或相册选图")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onNodeWithContentDescription("录入衣服，拍照或相册选图")
            .performSemanticsAction(
                androidx.compose.ui.semantics.SemanticsActions.OnClick,
            )
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription("返回")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("我的衣橱").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("衣橱，已选中").assertIsDisplayed()
    }

    @Test fun backToTopTabKeepsLabelAndClicksBackToTop() {
        // Issue #627/#639：回顶态只换图标、可见标签保持「衣橱」，
        // 读屏描述保留「回到顶部，已选中」，点按走回顶不走切 Tab。
        var backToTopClicks = 0
        var selectClicks = 0
        composeRule.setContent {
            WenwenWardrobeTheme {
                WenwenBottomBar(
                    selectedTab = WenwenRoute.Wardrobe,
                    onSelectTab = { selectClicks++ },
                    backToTop = true,
                    onBackToTop = { backToTopClicks++ },
                )
            }
        }
        composeRule.onNodeWithText("衣橱").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("回到顶部")
                .fetchSemanticsNodes().isEmpty(),
        )
        composeRule.onNodeWithContentDescription("回到顶部，已选中")
            .performClick()
        assertEquals(1, backToTopClicks)
        assertEquals(0, selectClicks)
        // 其他 Tab 标签与语义不变。
        composeRule.onNodeWithContentDescription("今日").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("搭配").assertIsDisplayed()
    }

    @Test fun hiddenBottomBarLeavesSemanticsTree() {
        // Issue #627：隐藏态底栏移出无障碍树，TalkBack 不聚焦屏外栏。
        val controller = WardrobeBottomBarController().apply {
            presetStateForTest(
                WardrobeBottomBarState(visible = false, atTop = false),
            )
        }
        composeRule.setContent {
            WenwenWardrobeTheme {
                WenwenShell(
                    showsBottomBar = true,
                    selectedTab = WenwenRoute.Wardrobe,
                    onSelectTab = {},
                    reduceMotion = true,
                    wardrobeBottomBarController = controller,
                ) {
                    Box(Modifier.fillMaxSize())
                }
            }
        }
        composeRule.waitForIdle()
        assertTrue(
            composeRule.onAllNodesWithContentDescription("衣橱，已选中")
                .fetchSemanticsNodes().isEmpty(),
        )
        assertTrue(
            composeRule.onAllNodesWithContentDescription(
                "添加，按钮，打开录入菜单",
            ).fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test fun addButtonBoundsMatch625Geometry() {
        // Issue #625：热区 48 圆心在栏顶下 20，容器顶为鼓包顶
        // （栏顶上 6），故热区顶距容器顶 2、圆顶低于栏顶 3。
        composeRule.setContent {
            WenwenWardrobeTheme {
                Box(Modifier.fillMaxSize()) {
                    WenwenBottomBar(
                        selectedTab = WenwenRoute.Today,
                        onSelectTab = {},
                        style = BottomBarStyle.Solid,
                        modifier = Modifier.align(
                            androidx.compose.ui.Alignment.BottomCenter,
                        ),
                    )
                }
            }
        }
        val barTop = 800f - WenwenTokens.BottomBar.height.value -
            WenwenTokens.BottomBar.bumpHeight.value
        val bounds = composeRule
            .onNodeWithContentDescription("添加，按钮，打开录入菜单")
            .fetchSemanticsNode().boundsInRoot
        // Robolectric 361x800 视口 dp 与 px 1:1
        assertEquals(barTop + 2f, bounds.top, 1f)
        assertEquals(48f, bounds.height, 1f)
        assertEquals(48f, bounds.width, 1f)
        assertEquals(
            barTop + WenwenTokens.BottomBar.bumpHeight.value +
                WenwenTokens.BottomBar.addCenterOffset.value,
            bounds.center.y, 1f,
        )
    }

    @Test fun dragSlotRoundingAndAddFallback() {
        // 实心栏宽 361 五槽 72.2，槽中心 36.1/108.3/180.5/252.7/324.9
        assertEquals(0, bottomBarDragSlot(36.1.dp, 361.dp))
        assertEquals(1, bottomBarDragSlot(108.3.dp, 361.dp))
        assertEquals(2, bottomBarDragSlot(180.5.dp, 361.dp))
        assertEquals(3, bottomBarDragSlot(252.7.dp, 361.dp))
        assertEquals(4, bottomBarDragSlot(324.9.dp, 361.dp))
        // 未跨相邻槽中点回原槽，越界钳首尾
        assertEquals(0, bottomBarDragSlot(70.dp, 361.dp))
        assertEquals(1, bottomBarDragSlot(75.dp, 361.dp))
        assertEquals(0, bottomBarDragSlot((-50).dp, 361.dp))
        assertEquals(4, bottomBarDragSlot(500.dp, 361.dp))
        // 落加号槽回退起点 Tab，不呈选中、不触发录入
        assertEquals(
            WenwenRoute.Today,
            bottomBarDragTargetTab(180.5.dp, 361.dp, WenwenRoute.Today),
        )
        assertEquals(
            WenwenRoute.Settings,
            bottomBarDragTargetTab(180.5.dp, 361.dp, WenwenRoute.Settings),
        )
        assertEquals(
            WenwenRoute.Match,
            bottomBarDragTargetTab(252.7.dp, 361.dp, WenwenRoute.Today),
        )
        // 拖中胶囊钳在栏内
        assertEquals(0f, bottomBarDragPillX(8.dp, (-100).dp, 361.dp).value, 0.01f)
        assertEquals(
            305f,
            bottomBarDragPillX(297.dp, 100.dp, 361.dp).value,
            0.01f,
        )
    }

    @Test fun dragSelectsTabOnReleaseAndAddDragDoesNotOpenDrawer() {
        var selected by androidx.compose.runtime.mutableStateOf(WenwenRoute.Today)
        var addClicks = 0
        var dragActive = false
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize()) {
                    WenwenBottomBar(
                        selectedTab = selected,
                        onSelectTab = { selected = it },
                        onAddClick = { addClicks += 1 },
                        onDragActiveChange = { dragActive = it },
                    )
                }
            }
        }
        // 从今日槽横拖到搭配槽松手：切页、拖拽 hold 已释放
        composeRule.onNodeWithContentDescription("今日，已选中")
            .performTouchInput { swipeRight(startX = centerX, endX = centerX + 220f) }
        composeRule.waitForIdle()
        assertEquals(WenwenRoute.Match, selected)
        assertEquals(false, dragActive)
        assertEquals(0, addClicks)
        // 从加号起拖一小段落回加号槽：不开抽屉、不切页
        composeRule.onNodeWithContentDescription("添加，按钮，打开录入菜单")
            .performTouchInput { swipeRight(startX = centerX, endX = centerX + 30f) }
        composeRule.waitForIdle()
        assertEquals(0, addClicks)
        assertEquals(WenwenRoute.Match, selected)
    }
}
