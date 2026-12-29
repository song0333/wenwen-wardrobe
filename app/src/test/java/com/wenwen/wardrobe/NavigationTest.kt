package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.navigation.WenwenNavEntry
import com.wenwen.wardrobe.ui.navigation.WenwenNavState
import com.wenwen.wardrobe.ui.navigation.WenwenNavigator
import com.wenwen.wardrobe.ui.navigation.BackGestureGuard
import com.wenwen.wardrobe.ui.navigation.SharedItemGroup
import com.wenwen.wardrobe.ui.navigation.SharedItemKey
import com.wenwen.wardrobe.ui.navigation.SharedItemOrigin
import com.wenwen.wardrobe.ui.navigation.WenwenTransitionTarget
import com.wenwen.wardrobe.ui.navigation.WenwenTransitions
import com.wenwen.wardrobe.ui.navigation.wenwenSaveableStateKey
import com.wenwen.wardrobe.ui.navigation.SavedOutfitSegment
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.navigation.shouldRefreshPendingQueue
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationTest {

    @Test fun twentySevenRoutesAndFourTabs() {
        // 25 个页面加收藏/喜欢两个旧路由兼容别名（Issue #294），
        // 试穿设置独立成页新增一路由（Issue #675），
        // 锁定抽屉路由随长按锁定删除（Issue #536）
        assertEquals(27, WenwenRoute.entries.size)
        assertEquals(
            listOf(
                WenwenRoute.Today, WenwenRoute.Wardrobe,
                WenwenRoute.Match, WenwenRoute.Settings,
            ),
            WenwenRoute.tabs,
        )
    }

    @Test fun bottomBarRules() {
        // 只有四 Tab 根页带底栏；其余是二级页，无底栏（Issue #291）。
        // 周计划/尺码/分享/统计/失效已删（Issue #132）
        listOf(
            WenwenRoute.Today, WenwenRoute.Wardrobe,
            WenwenRoute.Match, WenwenRoute.Settings,
        ).forEach { assertTrue("$it 应带底栏", it.showsBottomBar) }
        listOf(
            WenwenRoute.Import,
            WenwenRoute.WardrobeCategoryDetail,
            WenwenRoute.ItemDetail, WenwenRoute.TryOn, WenwenRoute.Shuffle,
            WenwenRoute.MyOutfits, WenwenRoute.Favorites,
            WenwenRoute.Style, WenwenRoute.Likes,
            WenwenRoute.CaptureFlow, WenwenRoute.PendingConfirm,
            WenwenRoute.ItemSelector,
            WenwenRoute.EditItem, WenwenRoute.Finalize,
            WenwenRoute.ReminderSettings, WenwenRoute.UpdateSettings,
            WenwenRoute.UpdateChangelog,
            WenwenRoute.AboutSettings, WenwenRoute.BackupSettings,
            WenwenRoute.ThemeSettings, WenwenRoute.NotificationSettings,
            WenwenRoute.PrivacySettings, WenwenRoute.TryOnSettings,
        ).forEach { assertFalse("$it 不应带底栏", it.showsBottomBar) }
    }

    @Test fun secondaryPagePushAndBack() {
        val navigator = WenwenNavigator()
        assertEquals(WenwenRoute.Today, navigator.current)
        navigator.navigate(WenwenRoute.Favorites)
        assertEquals(WenwenRoute.MyOutfits, navigator.current)
        assertEquals(SavedOutfitSegment.Favorites, navigator.currentEntry.segment)
        assertEquals(WenwenRoute.Today, navigator.currentTab)
        assertTrue(navigator.canGoBack)
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.Today, navigator.current)
        // 根页再返回交给系统退出
        assertFalse(navigator.goBack())
    }

    // Issue #183 治顺 1/12、Issue #291 扩四栈：四 Tab 独立栈，
    // 切 Tab 不清二级页；再点当前 Tab 只回本 Tab 根页。

    @Test fun tabStacksAreIndependent() {
        // 四 Tab 独立栈，设置栈与衣橱栈互不影响
        val navigator = WenwenNavigator()
        navigator.navigate(WenwenRoute.ItemDetail, itemId = "coat")
        navigator.selectTab(WenwenRoute.Wardrobe)
        navigator.navigate(WenwenRoute.Import)
        navigator.selectTab(WenwenRoute.Match)
        navigator.navigate(WenwenRoute.ItemSelector)
        navigator.selectTab(WenwenRoute.Settings)
        navigator.navigate(WenwenRoute.NotificationSettings)
        // 轮流切回，各栈原样保留
        navigator.selectTab(WenwenRoute.Today)
        assertEquals(WenwenRoute.ItemDetail, navigator.current)
        assertEquals("coat", navigator.currentEntry.itemId)
        navigator.selectTab(WenwenRoute.Wardrobe)
        assertEquals(WenwenRoute.Import, navigator.current)
        navigator.selectTab(WenwenRoute.Match)
        assertEquals(WenwenRoute.ItemSelector, navigator.current)
        navigator.selectTab(WenwenRoute.Settings)
        assertEquals(WenwenRoute.NotificationSettings, navigator.current)
        assertEquals(WenwenRoute.Settings, navigator.currentTab)
    }

    @Test fun retapCurrentTabReturnsToItsRootOnly() {
        // 159-1-02 再点当前 Tab
        val navigator = WenwenNavigator()
        navigator.selectTab(WenwenRoute.Settings)
        navigator.navigate(WenwenRoute.NotificationSettings)
        navigator.selectTab(WenwenRoute.Today)
        navigator.navigate(WenwenRoute.Favorites)
        navigator.navigate(WenwenRoute.Likes)
        navigator.selectTab(WenwenRoute.Today)
        assertEquals(WenwenRoute.Today, navigator.current)
        assertFalse(navigator.canGoBack)
        // 设置栈不变；再点设置 Tab 只回设置根页
        navigator.selectTab(WenwenRoute.Settings)
        assertEquals(WenwenRoute.NotificationSettings, navigator.current)
        navigator.selectTab(WenwenRoute.Settings)
        assertEquals(WenwenRoute.Settings, navigator.current)
        assertFalse(navigator.canGoBack)
    }

    @Test fun wardrobeRootBackReturnsToTodayStackTop() {
        // 159-1-03 返回规则：衣橱根页回今日，今日栈停在详情就回详情
        val navigator = WenwenNavigator()
        navigator.navigate(WenwenRoute.Favorites)
        navigator.selectTab(WenwenRoute.Wardrobe)
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.Today, navigator.currentTab)
        assertEquals(WenwenRoute.MyOutfits, navigator.current)
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.Today, navigator.current)
        assertFalse(navigator.goBack())
    }

    @Test fun navStateEncodeDecodeRoundTrip() {
        // 159-1-04 进程恢复：编码再解码，Tab 与各栈原样回来
        val navigator = WenwenNavigator()
        navigator.navigate(WenwenRoute.ItemDetail, itemId = "coat|1:2")
        navigator.selectTab(WenwenRoute.Match)
        navigator.navigate(WenwenRoute.Finalize, outfitId = "outfit-9")
        val restored = WenwenNavState.decodeOrDefault(navigator.snapshot().encode())
        assertEquals(navigator.snapshot(), restored)
        val restoredNavigator = WenwenNavigator(restored) {}
        assertEquals(WenwenRoute.Match, restoredNavigator.currentTab)
        assertEquals(WenwenRoute.Finalize, restoredNavigator.current)
    }

    @Test fun corruptedNavStateFallsBackSafely() {
        // 159-1-05 损坏恢复：未知 schema、截断、乱码都回今日根页不崩
        assertEquals(WenwenNavState.default(), WenwenNavState.decodeOrDefault(null))
        assertEquals(WenwenNavState.default(), WenwenNavState.decodeOrDefault(""))
        assertEquals(WenwenNavState.default(), WenwenNavState.decodeOrDefault("garbage"))
        val encoded = WenwenNavState.default().encode()
        assertEquals(
            WenwenNavState.default(),
            WenwenNavState.decodeOrDefault(encoded.dropLast(3)),
        )
        // schema 改成未知版本
        assertEquals(
            WenwenNavState.default(),
            WenwenNavState.decodeOrDefault(encoded.replaceFirst("1:4", "1:9")),
        )
    }

    @Test fun corruptedSingleStackResetsOnlyThatStack() {
        // 单栈路由未知只重置该栈，其余栈与 activeTab 照常恢复
        val navigator = WenwenNavigator()
        navigator.navigate(WenwenRoute.Favorites)
        navigator.selectTab(WenwenRoute.Wardrobe)
        navigator.navigate(WenwenRoute.Import)
        val encoded = navigator.snapshot().encode()
        val corrupted = encoded.replace("6:Import", "6:NoSuch")
        val restored = WenwenNavState.decodeOrDefault(corrupted)
        assertEquals(WenwenRoute.Wardrobe, restored.activeTab)
        assertEquals(
            listOf(WenwenNavEntry(WenwenRoute.Wardrobe)),
            restored.tabStacks.getValue(WenwenRoute.Wardrobe),
        )
        assertEquals(
            WenwenRoute.MyOutfits,
            restored.tabStacks.getValue(WenwenRoute.Today).last().route,
        )
    }

    @Test fun saveableStateKeyDoesNotCollideOnSeparators() {
        // 159-1-06 key 不碰撞：itemId 含分隔符也不同 key
        val a = wenwenSaveableStateKey(
            WenwenRoute.Today,
            WenwenNavEntry(WenwenRoute.ItemDetail, itemId = "a|4:Edit"),
        )
        val b = wenwenSaveableStateKey(
            WenwenRoute.Today,
            WenwenNavEntry(WenwenRoute.ItemDetail, itemId = "a"),
        )
        val c = wenwenSaveableStateKey(
            WenwenRoute.Wardrobe,
            WenwenNavEntry(WenwenRoute.ItemDetail, itemId = "a|4:Edit"),
        )
        assertTrue(a != b)
        assertTrue(a != c)
    }

    @Test fun categoryDetailEntryRoundTripAndReplaceCurrent() {
        val navigator = WenwenNavigator()
        navigator.selectTab(WenwenRoute.Wardrobe)
        navigator.navigate(
            WenwenRoute.WardrobeCategoryDetail,
            categoryKey = "TOP",
            focusItemId = "knit|1",
        )
        assertEquals(WenwenRoute.WardrobeCategoryDetail, navigator.current)
        assertFalse(navigator.current.showsBottomBar)
        val restored = WenwenNavState.decodeOrDefault(
            navigator.snapshot().encode(),
        )
        assertEquals(navigator.snapshot(), restored)
        // 编辑改类别返回：替换当前页不叠栈。
        navigator.navigate(WenwenRoute.EditItem, itemId = "knit|1")
        navigator.goBack()
        navigator.replaceCurrent(
            WenwenNavEntry(
                WenwenRoute.WardrobeCategoryDetail,
                categoryKey = "BOTTOM",
                focusItemId = "knit|1",
            ),
        )
        assertEquals("BOTTOM", navigator.currentEntry.categoryKey)
        assertEquals(
            2,
            navigator.snapshot().tabStacks
                .getValue(WenwenRoute.Wardrobe).size,
        )
        // holder key 区分类别与定位件。
        val a = wenwenSaveableStateKey(
            WenwenRoute.Wardrobe,
            WenwenNavEntry(
                WenwenRoute.WardrobeCategoryDetail,
                categoryKey = "TOP", focusItemId = "a",
            ),
        )
        val b = wenwenSaveableStateKey(
            WenwenRoute.Wardrobe,
            WenwenNavEntry(
                WenwenRoute.WardrobeCategoryDetail,
                categoryKey = "TOP", focusItemId = "b",
            ),
        )
        assertTrue(a != b)
    }

    @Test fun categoryParamsOnlyOnCategoryRoute() {
        var threw = false
        try {
            WenwenNavEntry(WenwenRoute.ItemDetail, categoryKey = "TOP")
        } catch (e: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test fun schemaV3DecodesWithoutCategoryFields() {
        // v3 编码：每条只有 route/itemId/outfitId/segment 四字段。
        val fields = mutableListOf("3", "Wardrobe")
        listOf("Today", "Wardrobe", "Match", "Settings").forEach { tab ->
            if (tab == "Wardrobe") {
                fields += listOf(
                    "2",
                    "Wardrobe", "", "", "Favorites",
                    "ItemDetail", "coat", "", "Favorites",
                )
            } else {
                fields += listOf("1", tab, "", "", "Favorites")
            }
        }
        val raw = fields.joinToString("") { "${it.length}:$it" }
        val restored = WenwenNavState.decodeOrDefault(raw)
        assertEquals(WenwenRoute.Wardrobe, restored.activeTab)
        assertEquals(
            "coat",
            restored.tabStacks.getValue(WenwenRoute.Wardrobe)
                .last().itemId,
        )
        assertEquals(restored, WenwenNavState.decodeOrDefault(restored.encode()))
    }

    @Test fun navigatingToExistingEntryPopsBackInsteadOfDuplicating() {
        // 同栈 A→B→A 不重复压栈，退回 A，保证 holder key 对应唯一页面实例
        val navigator = WenwenNavigator()
        navigator.selectTab(WenwenRoute.Wardrobe)
        navigator.navigate(WenwenRoute.ItemDetail, itemId = "a")
        navigator.navigate(WenwenRoute.EditItem, itemId = "a")
        navigator.navigate(WenwenRoute.ItemDetail, itemId = "a")
        assertEquals(WenwenRoute.ItemDetail, navigator.current)
        assertEquals(2, navigator.snapshot().tabStacks.getValue(WenwenRoute.Wardrobe).size)
    }

    @Test fun emptyStackResetsOnlyThatStack() {
        // 某栈编码为 0 条时只重置该栈，其余栈与 activeTab 照常恢复
        val navigator = WenwenNavigator()
        navigator.navigate(WenwenRoute.Favorites)
        navigator.selectTab(WenwenRoute.Wardrobe)
        navigator.navigate(WenwenRoute.Import)
        // 长度前缀字段重组：把 Wardrobe 栈改成空栈
        val fields = mutableListOf<String>()
        var rest = navigator.snapshot().encode()
        while (rest.isNotEmpty()) {
            val colon = rest.indexOf(':')
            val len = rest.substring(0, colon).toInt()
            fields += rest.substring(colon + 1, colon + 1 + len)
            rest = rest.substring(colon + 1 + len)
        }
        // 字段: 2, Wardrobe, Today栈大小2, Today,.., MyOutfits,.., Wardrobe栈大小2, ...
        val wardrobeSizeIndex = 2 + 1 + 2 * 6
        assertEquals("2", fields[wardrobeSizeIndex])
        fields[wardrobeSizeIndex] = "0"
        repeat(2 * 6) { fields.removeAt(wardrobeSizeIndex + 1) }
        val restored = WenwenNavState.decodeOrDefault(
            fields.joinToString("") { "${it.length}:$it" },
        )
        assertEquals(WenwenRoute.Wardrobe, restored.activeTab)
        assertEquals(
            listOf(WenwenNavEntry(WenwenRoute.Wardrobe)),
            restored.tabStacks.getValue(WenwenRoute.Wardrobe),
        )
        assertEquals(
            WenwenRoute.MyOutfits,
            restored.tabStacks.getValue(WenwenRoute.Today).last().route,
        )
    }

    @Test fun decodeTruncatesNonAdjacentDuplicateEntries() {
        // 恢复数据里 A→B→A 截断到首次 A，同栈页面实例唯一
        val fields = listOf(
            "3", "Wardrobe",
            "1", "Today", "", "", "Favorites",
            "4", "Wardrobe", "", "", "Favorites",
            "ItemDetail", "a", "", "Favorites",
            "EditItem", "a", "", "Favorites",
            "ItemDetail", "a", "", "Favorites",
            "1", "Match", "", "", "Favorites",
            "1", "Settings", "", "", "Favorites",
        )
        val restored = WenwenNavState.decodeOrDefault(
            fields.joinToString("") { "${it.length}:$it" },
        )
        assertEquals(
            listOf(
                WenwenNavEntry(WenwenRoute.Wardrobe),
                WenwenNavEntry(WenwenRoute.ItemDetail, itemId = "a"),
            ),
            restored.tabStacks.getValue(WenwenRoute.Wardrobe),
        )
    }

    @Test fun navigateToTabLandsOnItsRoot() {
        // 程序化跳 Tab 落根页，不落在该 Tab 保留的二级页上
        val navigator = WenwenNavigator()
        navigator.selectTab(WenwenRoute.Wardrobe)
        navigator.navigate(WenwenRoute.Import)
        navigator.selectTab(WenwenRoute.Today)
        navigator.navigate(WenwenRoute.Wardrobe)
        assertEquals(WenwenRoute.Wardrobe, navigator.current)
        assertFalse(navigator.canGoBack)
    }

    @Test fun navigatorReportsStateChanges() {
        val seen = mutableListOf<WenwenNavState>()
        val navigator = WenwenNavigator(WenwenNavState.default()) { seen += it }
        navigator.navigate(WenwenRoute.Favorites)
        navigator.selectTab(WenwenRoute.Wardrobe)
        navigator.selectTab(WenwenRoute.Wardrobe)
        assertEquals(2, seen.size)
        assertEquals(navigator.snapshot(), seen.last())
    }

    // Issue #145：手势返回退出桌面。衣橱和搭配根页栈深为 1，
    // 旧口径 canGoBack=false，系统返回不拦截直接退出；
    // 新口径只有今日根页交给系统，衣橱和搭配根页回今日。

    @Test fun todayRootBackIsLeftToSystem() {
        val navigator = WenwenNavigator()
        assertFalse(navigator.canHandleSystemBack)
        assertFalse(navigator.goBack())
        assertEquals(WenwenRoute.Today, navigator.current)
    }

    @Test fun wardrobeRootBackReturnsToToday() {
        val navigator = WenwenNavigator()
        navigator.selectTab(WenwenRoute.Wardrobe)
        assertFalse(navigator.canGoBack)
        assertTrue(navigator.canHandleSystemBack)
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.Today, navigator.current)
        assertFalse(navigator.canHandleSystemBack)
    }

    @Test fun matchRootBackReturnsToToday() {
        val navigator = WenwenNavigator()
        navigator.selectTab(WenwenRoute.Match)
        assertTrue(navigator.canHandleSystemBack)
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.Today, navigator.current)
    }

    @Test fun tryOnBackReturnsToPreviousPage() {
        val navigator = WenwenNavigator()
        navigator.navigate(WenwenRoute.TryOn)
        assertTrue(navigator.canHandleSystemBack)
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.Today, navigator.current)
        // 搭配进试穿，返回回搭配而不是今日
        navigator.selectTab(WenwenRoute.Match)
        navigator.navigate(WenwenRoute.TryOn)
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.Match, navigator.current)
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.Today, navigator.current)
    }

    @Test fun itemDetailBackReturnsToWardrobeThenToday() {
        val navigator = WenwenNavigator()
        navigator.selectTab(WenwenRoute.Wardrobe)
        navigator.navigate(WenwenRoute.ItemDetail, itemId = "coat")
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.Wardrobe, navigator.current)
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.Today, navigator.current)
        assertFalse(navigator.goBack())
    }

    @Test fun settingsSecondaryBackStepByStep() {
        // 设置二级页逐层回设置根页，设置根页返回回今日，
        // 今日根页再返回交给系统退出（Issue #291）
        val navigator = WenwenNavigator()
        navigator.selectTab(WenwenRoute.Settings)
        navigator.navigate(WenwenRoute.NotificationSettings)
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.Settings, navigator.current)
        assertTrue(navigator.canHandleSystemBack)
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.Today, navigator.current)
        assertFalse(navigator.canHandleSystemBack)
        assertFalse(navigator.goBack())
    }

    @Test fun settingsRootBackReturnsToTodayStackTop() {
        val navigator = WenwenNavigator()
        navigator.navigate(WenwenRoute.Favorites)
        navigator.selectTab(WenwenRoute.Settings)
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.Today, navigator.currentTab)
        assertEquals(WenwenRoute.MyOutfits, navigator.current)
    }

    @Test fun openSettingsDetailLandsOnSettingsStack() {
        // 更新通知直达：从衣橱打开应用更新页，返回回设置根页，
        // 不回衣橱；设置栈原有二级页保留在下层
        val navigator = WenwenNavigator()
        navigator.selectTab(WenwenRoute.Settings)
        navigator.navigate(WenwenRoute.ThemeSettings)
        navigator.selectTab(WenwenRoute.Wardrobe)
        navigator.openSettingsDetail(WenwenRoute.UpdateSettings)
        assertEquals(WenwenRoute.Settings, navigator.currentTab)
        assertEquals(WenwenRoute.UpdateSettings, navigator.current)
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.ThemeSettings, navigator.current)
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.Settings, navigator.current)
    }

    @Test fun updateChangelogStacksAboveUpdateSettingsAndRestores() {
        // Issue #400 方案 A：日志二级页压在应用更新页之上，
        // 返回回更新页；编解码恢复后栈序不变，无底栏。
        val navigator = WenwenNavigator()
        navigator.selectTab(WenwenRoute.Settings)
        navigator.navigate(WenwenRoute.UpdateSettings)
        navigator.navigate(WenwenRoute.UpdateChangelog)
        assertEquals(WenwenRoute.UpdateChangelog, navigator.current)
        assertFalse(WenwenRoute.UpdateChangelog.showsBottomBar)
        val restored = WenwenNavState.decodeOrDefault(navigator.snapshot().encode())
        assertEquals(navigator.snapshot(), restored)
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.UpdateSettings, navigator.current)
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.Settings, navigator.current)
    }

    @Test fun drawerEntriesReturnToOriginRoot() {
        // 抽屉入口压在打开抽屉的根页栈上：从任一根页进录入、
        // 连拍、待确认，返回都落回该根页（Issue #291）
        listOf(
            WenwenRoute.Today, WenwenRoute.Wardrobe,
            WenwenRoute.Match, WenwenRoute.Settings,
        ).forEach { root ->
            listOf(
                WenwenRoute.Import, WenwenRoute.CaptureFlow,
                WenwenRoute.PendingConfirm,
            ).forEach { entryRoute ->
                val navigator = WenwenNavigator()
                navigator.selectTab(root)
                navigator.navigate(entryRoute)
                assertEquals(entryRoute, navigator.current)
                assertTrue(navigator.goBack())
                assertEquals(root, navigator.current)
                assertEquals(root, navigator.currentTab)
            }
        }
    }

    /** 旧版 v1 三栈编码：字段长度前缀，栈序今日、衣橱、搭配。 */
    private fun legacyEncoded(
        active: String,
        stacks: List<List<String>>,
    ): String {
        val fields = mutableListOf("1", active)
        stacks.forEach { stack ->
            fields += stack.size.toString()
            stack.forEach { route ->
                fields += route
                fields += ""
                fields += ""
            }
        }
        return fields.joinToString("") { "${it.length}:$it" }
    }

    @Test fun legacyThreeStacksMigrateToFour() {
        // 旧状态无设置段：三栈保留，补设置根栈，当前 Tab 不变
        val restored = WenwenNavState.decodeOrDefault(
            legacyEncoded(
                "Wardrobe",
                listOf(
                    listOf("Today", "Favorites"),
                    listOf("Wardrobe", "Import"),
                    listOf("Match"),
                ),
            ),
        )
        assertEquals(WenwenRoute.Wardrobe, restored.activeTab)
        assertEquals(
            WenwenRoute.Import,
            restored.tabStacks.getValue(WenwenRoute.Wardrobe).last().route,
        )
        assertEquals(
            listOf(WenwenNavEntry(WenwenRoute.Settings)),
            restored.tabStacks.getValue(WenwenRoute.Settings),
        )
        // 迁移后编码为 v2 且可往返
        assertEquals(restored, WenwenNavState.decodeOrDefault(restored.encode()))
    }

    @Test fun legacySettingsSegmentMovesToSettingsStack() {
        // 升级前停在衣橱栈的设置二级页：设置段移入设置栈并激活
        // 设置 Tab，衣橱栈保留设置之前的页面
        val restored = WenwenNavState.decodeOrDefault(
            legacyEncoded(
                "Wardrobe",
                listOf(
                    listOf("Today"),
                    listOf(
                        "Wardrobe", "ItemDetail", "Settings",
                        "NotificationSettings",
                    ),
                    listOf("Match"),
                ),
            ),
        )
        assertEquals(WenwenRoute.Settings, restored.activeTab)
        assertEquals(
            listOf(
                WenwenNavEntry(WenwenRoute.Settings),
                WenwenNavEntry(WenwenRoute.NotificationSettings),
            ),
            restored.tabStacks.getValue(WenwenRoute.Settings),
        )
        assertEquals(
            listOf(
                WenwenNavEntry(WenwenRoute.Wardrobe),
                WenwenNavEntry(WenwenRoute.ItemDetail),
            ),
            restored.tabStacks.getValue(WenwenRoute.Wardrobe),
        )
        // 返回逐层回设置根页，再回今日
        val navigator = WenwenNavigator(restored) {}
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.Settings, navigator.current)
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.Today, navigator.current)
    }

    @Test fun legacyMultipleSettingsSegmentsKeepCurrentOnly() {
        // 多个旧栈含设置段：优先当前栈，其余栈截去设置段
        val restored = WenwenNavState.decodeOrDefault(
            legacyEncoded(
                "Match",
                listOf(
                    listOf("Today", "Settings", "AboutSettings"),
                    listOf("Wardrobe", "Settings", "ThemeSettings"),
                    listOf("Match", "Settings", "PrivacySettings"),
                ),
            ),
        )
        assertEquals(WenwenRoute.Settings, restored.activeTab)
        assertEquals(
            WenwenRoute.PrivacySettings,
            restored.tabStacks.getValue(WenwenRoute.Settings).last().route,
        )
        assertEquals(
            listOf(WenwenNavEntry(WenwenRoute.Today)),
            restored.tabStacks.getValue(WenwenRoute.Today),
        )
        assertEquals(
            listOf(WenwenNavEntry(WenwenRoute.Wardrobe)),
            restored.tabStacks.getValue(WenwenRoute.Wardrobe),
        )
    }

    @Test fun legacySettingsSegmentInInactiveStackKeepsActiveTab() {
        // 设置段在非当前栈：移入设置栈，当前 Tab 不被抢走
        val restored = WenwenNavState.decodeOrDefault(
            legacyEncoded(
                "Today",
                listOf(
                    listOf("Today", "Favorites"),
                    listOf("Wardrobe", "Settings", "ThemeSettings"),
                    listOf("Match"),
                ),
            ),
        )
        assertEquals(WenwenRoute.Today, restored.activeTab)
        assertEquals(
            WenwenRoute.ThemeSettings,
            restored.tabStacks.getValue(WenwenRoute.Settings).last().route,
        )
    }

    @Test fun duplicateNavigationDoesNotStack() {
        val navigator = WenwenNavigator()
        navigator.navigate(WenwenRoute.Import)
        navigator.navigate(WenwenRoute.Import)
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.Today, navigator.current)
    }

    @Test fun settingsDetailPushAndBack() {
        val navigator = WenwenNavigator()
        navigator.selectTab(WenwenRoute.Settings)
        listOf(
            WenwenRoute.ReminderSettings, WenwenRoute.UpdateSettings,
            WenwenRoute.AboutSettings, WenwenRoute.BackupSettings,
            WenwenRoute.ThemeSettings, WenwenRoute.NotificationSettings,
            WenwenRoute.PrivacySettings,
        ).forEach { route ->
            navigator.navigate(route)
            assertEquals(route, navigator.current)
            assertEquals(WenwenRoute.Settings, navigator.currentTab)
            assertTrue(navigator.goBack())
            assertEquals(WenwenRoute.Settings, navigator.current)
        }
    }

    // ------------------------------------------------------------------
    // 可达性防再断门禁（Issue #126 线C）
    //
    // 静态扫描 main 源码（去注释、去字符串、剔除 @Preview 函数体）：
    // 1. 每条路由至少一条真实入边：屏幕/宿主的 navigate/onNavigate/
    //    selectTab(WenwenRoute.X) 字面调用；底部四 Tab 是根，不要求普通入边。
    // 2. 宿主分发覆盖全部路由（route == WenwenRoute.X），else 分支不可达。
    // 3. 禁空点击：clickable{}/combinedClickable{}/onClick={}/onClick={Unit}/
    //    onClick=null。合理例外进白名单并登记文件、理由与确切数量（当前仅共享组件展示页 6 处）。
    // 4. entriesOf 入口表已删除，禁止复活第二份入口表。
    //
    // 已知局限：这是静态入边检查，不是运行时导航图遍历。变量传路由
    // （onNavigate(it) 转发）不产生字面入边，靠来源屏的字面调用计边；
    // 死代码里的字面调用也可能计边。新增间接传路由方式时须同步扩扫描
    // 规则，不许靠豁免绕过；真实可达性靠页面交互测试与真机抽检补。
    // ------------------------------------------------------------------

    /** 临时豁免：路由 -> 理由。豁免项必须确实零入边，入边接通后本测试变红逼删豁免。当前无豁免，全量门禁生效（减法删五页后每路由仍有真实入边）。 */
    private val pendingInboundExemptions: Map<WenwenRoute, String> = mapOf(
        // 收藏是旧入口兼容别名（Issue #294），真实入口是我的搭配收藏段；
        // 试穿页菜单收藏项已按 #420 片 2 删除，别名只留恢复兼容。
        WenwenRoute.Favorites to "旧入口兼容别名，真实入口为 MyOutfits 收藏段",
        // 洗牌页入口随 #520 骰子本页洗牌暂时撤下，页面与路由保留，
        // 入口随专题 #519 子项 2 今日只洗牌安家到今日页，届时删本豁免。
        WenwenRoute.Shuffle to "入口待 #519 子项 2 安家到今日页（#520 暂时撤下）",
    )

    /**
     * 空点击白名单：相对路径 -> (理由, 允许数量)。
     * 数量必须与实际命中相等，多一个少一个都变红，防止白名单掩盖新空点击。
     */
    private val emptyClickWhitelist: Map<String, Pair<String, Int>> = mapOf(
        // SharedComponentsShowcase 只给 Preview 与截图测试，不进正式导航；
        // 展示用胶囊与按钮无真实动作。改此文件会动今日页截图指纹，故登记不改。
        "ui/components/SharedComponents.kt" to
            ("共享组件展示页不进正式导航（Issue #126 线C 登记）" to 6),
    )

    private fun mainSourceRoot(): File {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        repeat(5) {
            val fromRoot = File(dir, "app/src/main/java/com/wenwen/wardrobe")
            if (fromRoot.isDirectory) return fromRoot
            val fromModule = File(dir, "src/main/java/com/wenwen/wardrobe")
            if (fromModule.isDirectory) return fromModule
            dir = dir?.parentFile
        }
        error("找不到 main 源码目录，user.dir=${System.getProperty("user.dir")}")
    }

    private fun mainSources(): List<Pair<String, String>> {
        val root = mainSourceRoot()
        return root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .map { it.relativeTo(root).path to stripCommentsAndStrings(it.readText()) }
            .toList()
    }

    /** 去块注释、行注释与字符串字面量，保留换行以便定位行号。 */
    private fun stripCommentsAndStrings(source: String): String {
        val out = StringBuilder(source.length)
        var i = 0
        while (i < source.length) {
            when {
                source.startsWith("/*", i) -> {
                    var depth = 1
                    i += 2
                    while (i < source.length && depth > 0) {
                        if (source.startsWith("/*", i)) { depth++; i += 2 }
                        else if (source.startsWith("*/", i)) { depth--; i += 2 }
                        else { if (source[i] == '\n') out.append('\n'); i++ }
                    }
                    out.append(' ')
                }
                source.startsWith("//", i) -> {
                    while (i < source.length && source[i] != '\n') i++
                }
                source.startsWith("\"\"\"", i) -> {
                    i += 3
                    while (i < source.length && !source.startsWith("\"\"\"", i)) {
                        if (source[i] == '\n') out.append('\n')
                        i++
                    }
                    i = minOf(i + 3, source.length)
                    out.append("\"\"")
                }
                source[i] == '"' -> {
                    i++
                    while (i < source.length && source[i] != '"' && source[i] != '\n') {
                        if (source[i] == '\\') i++
                        i++
                    }
                    i = minOf(i + 1, source.length)
                    out.append("\"\"")
                }
                source[i] == '\'' -> {
                    i++
                    while (i < source.length && source[i] != '\'' && source[i] != '\n') {
                        if (source[i] == '\\') i++
                        i++
                    }
                    i = minOf(i + 1, source.length)
                    out.append("' '")
                }
                else -> { out.append(source[i]); i++ }
            }
        }
        return out.toString()
    }

    /** 剔除 @Preview 函数体：Preview 里的空回调不进生产，不算空点击。 */
    private fun stripPreviewFunctions(source: String): String {
        var result = source
        while (true) {
            val at = result.indexOf("@Preview")
            if (at < 0) return result
            val funAt = result.indexOf("fun ", at)
            if (funAt < 0) return result
            var paren = 0
            var i = funAt
            var bodyStart = -1
            while (i < result.length) {
                when (result[i]) {
                    '(' -> paren++
                    ')' -> paren--
                    '{' -> if (paren == 0) { bodyStart = i; break }
                }
                i++
            }
            if (bodyStart < 0) return result
            var depth = 0
            var j = bodyStart
            while (j < result.length) {
                when (result[j]) {
                    '{' -> depth++
                    '}' -> { depth--; if (depth == 0) break }
                }
                j++
            }
            val end = minOf(j + 1, result.length)
            result = result.substring(0, at) +
                result.substring(at, end).map { if (it == '\n') '\n' else ' ' }.joinToString("") +
                result.substring(end)
        }
    }

    @Test fun everyRouteHasRealInboundEdge() {
        val edgePattern = Regex("""(?:onNavigate|navigate|selectTab)\s*\(\s*WenwenRoute\.([A-Z]\w*)""")
        // B3 路由器轴（Issue #563）：跨页意图经 reducer effect 分发，
        // Navigate("路由名") 与连拍、待确认专用 effect 同样是真实入边，
        // 按 effect 语义映射回路由，不放宽零入边门禁。
        val effectEdgePattern = Regex("""AppEffect\.Navigate\(\s*"(\w+)"\s*\)""")
        val inbound = mutableMapOf<WenwenRoute, MutableList<String>>()
        fun addEdge(route: WenwenRoute, path: String) {
            inbound.getOrPut(route) { mutableListOf() }.add(path)
        }
        mainSources().forEach { (path, source) ->
            val scanned = stripPreviewFunctions(source)
            edgePattern.findAll(scanned).forEach { match ->
                addEdge(WenwenRoute.valueOf(match.groupValues[1]), path)
            }
            // mainSources 已剥字符串字面量，effect 路由名须读原文扫描，
            // 否则 Navigate("Import") 永不命中、门禁假验证（终审 P1）。
            val raw = stripPreviewFunctions(
                java.io.File(mainSourceRoot(), path).readText(),
            )
            effectEdgePattern.findAll(raw).forEach { match ->
                addEdge(WenwenRoute.valueOf(match.groupValues[1]), path)
            }
            if ("AppEffect.OpenCaptureFlow" in scanned) {
                addEdge(WenwenRoute.CaptureFlow, path)
            }
            if ("AppEffect.OpenPendingQueue" in scanned) {
                addEdge(WenwenRoute.PendingConfirm, path)
            }
        }
        val problems = mutableListOf<String>()
        WenwenRoute.entries.forEach { route ->
            val edges = inbound[route].orEmpty()
            when {
                route in WenwenRoute.tabs -> Unit // 四 Tab 是根，底栏直达
                route in pendingInboundExemptions -> {
                    if (edges.isNotEmpty()) {
                        problems += "$route 豁免已过期（已有入边 $edges），" +
                            "删 pendingInboundExemptions 中该行启用全量门禁"
                    }
                }
                edges.isEmpty() -> problems += "$route（${route.title}）零入边，无真实入口"
            }
        }
        assertTrue("可达性门禁失败：\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    @Test fun hostDispatchCoversEveryRoute() {
        val host = mainSources().first { it.first.endsWith("navigation/WenwenApp.kt") }.second
        val dispatched = Regex("""route == WenwenRoute\.(\w+)""")
            .findAll(host).map { WenwenRoute.valueOf(it.groupValues[1]) }.toSet()
        // 收藏/喜欢是旧入口兼容别名，navigate 时映射到 MyOutfits，
        // 宿主不单独分发（Issue #294）。
        val aliases = setOf(WenwenRoute.Favorites, WenwenRoute.Likes)
        assertEquals(
            "宿主分发未覆盖全部页面路由，缺失：" +
                "${WenwenRoute.entries.toSet() - aliases - dispatched}",
            WenwenRoute.entries.toSet() - aliases,
            dispatched,
        )
    }

    @Test fun noEntriesOfSecondSourceOfTruth() {
        val offenders = mainSources()
            .filter { (_, source) -> "entriesOf" in source }
            .map { it.first }
        assertTrue("entriesOf 入口表不许复活，真实入口以导航调用为准：$offenders", offenders.isEmpty())
    }

    @Test fun noEmptyClickHandlers() {
        val patterns = listOf(
            Regex("""\.clickable\s*(\([^()]*\))?\s*\{\s*(Unit\s*)?\}"""),
            Regex("""\.combinedClickable\s*(\([^()]*\))?\s*\{\s*(Unit\s*)?\}"""),
            Regex("""\bonClick\s*=\s*\{\s*(Unit\s*)?\}"""),
            Regex("""\bonClick\s*=\s*null\b"""),
        )
        val problems = mutableListOf<String>()
        val whitelistHits = mutableMapOf<String, Int>()
        mainSources().forEach { (path, source) ->
            val scanned = stripPreviewFunctions(source)
            patterns.forEach { pattern ->
                pattern.findAll(scanned).forEach { match ->
                    if (path in emptyClickWhitelist) {
                        whitelistHits[path] = (whitelistHits[path] ?: 0) + 1
                    } else {
                        val line = scanned.substring(0, match.range.first).count { it == '\n' } + 1
                        problems += "$path:$line 空点击 ${match.value.trim()}"
                    }
                }
            }
        }
        emptyClickWhitelist.forEach { (path, allowed) ->
            val actual = whitelistHits[path] ?: 0
            if (actual != allowed.second) {
                problems += "$path 白名单登记 ${allowed.second} 处、实际 $actual 处" +
                    "（${allowed.first}），请核对后更新登记或修掉空点击"
            }
        }
        assertTrue(
            "空点击门禁失败（接真实功能或删可点样式，例外进白名单登记理由）：\n" +
                problems.joinToString("\n"),
            problems.isEmpty(),
        )
    }

    // Issue #194 转场与预测性返回纯逻辑
    @Test fun reduceMotionFromSystemOrManual() {
        assertTrue(WenwenTransitions.reduceMotion(0f, false))
        assertTrue(WenwenTransitions.reduceMotion(1f, true))
        assertFalse(WenwenTransitions.reduceMotion(1f, false))
        assertEquals(0, WenwenTransitions.enterDurationMs(true))
        assertEquals(280, WenwenTransitions.enterDurationMs(false))
    }

    @Test fun predictiveProgressMapsAndClamps() {
        assertEquals(1f, WenwenTransitions.predictiveScale(0f, false), 0.001f)
        assertEquals(WenwenTransitions.PREDICTIVE_MIN_SCALE, WenwenTransitions.predictiveScale(1f, false), 0.001f)
        assertEquals(WenwenTransitions.PREDICTIVE_MIN_SCALE, WenwenTransitions.predictiveScale(2f, false), 0.001f)
        assertEquals(1f, WenwenTransitions.predictiveAlpha(-1f, false), 0.001f)
        assertEquals(WenwenTransitions.PREDICTIVE_MIN_ALPHA, WenwenTransitions.predictiveAlpha(1f, false), 0.001f)
        // 减少动效时进度不驱动缩放与透明
        assertEquals(1f, WenwenTransitions.predictiveScale(1f, true), 0.001f)
        assertEquals(1f, WenwenTransitions.predictiveAlpha(1f, true), 0.001f)
    }

    @Test fun backGuardDebouncesRapidReturns() {
        val guard = BackGestureGuard(debounceMs = 350)
        assertTrue(guard.tryAccept(1_000))
        assertFalse(guard.tryAccept(1_100))
        assertFalse(guard.tryAccept(1_349))
        assertTrue(guard.tryAccept(1_350))
        guard.reset()
        assertTrue(guard.tryAccept(1_360))
        // 同页重复拒绝、落到新页立即放行（逐级返回不被吞）
        val keyed = BackGestureGuard(debounceMs = 350)
        assertTrue(keyed.tryAccept(2_000, "page-c"))
        assertFalse(keyed.tryAccept(2_010, "page-c"))
        assertTrue(keyed.tryAccept(2_020, "page-b"))
        assertFalse(keyed.tryAccept(2_030, "page-b"))
    }

    // 终审 P1：录入页主按钮等入口 onNavigate(PendingConfirm) 在真实
    // 模式必须先 openPendingQueue 刷新 pendingState，裸 navigate 会
    // 看到初始空队列或旧队列；演示模式不刷新，免清演示队列。
    @Test fun realPendingNavigationRefreshesQueueFirst() {
        assertTrue(shouldRefreshPendingQueue(WenwenRoute.PendingConfirm, true))
        assertFalse(shouldRefreshPendingQueue(WenwenRoute.PendingConfirm, false))
        assertFalse(shouldRefreshPendingQueue(WenwenRoute.Import, true))
        assertFalse(shouldRefreshPendingQueue(WenwenRoute.Today, true))
        // 宿主接线审计：各页 onNavigate 与 Muse 摘要去待确认都走
        // navigateRoute，不许再出现裸 navigator.navigate(it) 绕过刷新。
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        var host: File? = null
        repeat(5) {
            val fromRoot = File(
                dir,
                "app/src/main/java/com/wenwen/wardrobe/ui/navigation/WenwenApp.kt",
            )
            val fromModule = File(
                dir,
                "src/main/java/com/wenwen/wardrobe/ui/navigation/WenwenApp.kt",
            )
            if (host == null && fromRoot.isFile) host = fromRoot
            if (host == null && fromModule.isFile) host = fromModule
            dir = dir?.parentFile
        }
        val source = host?.readText()
            ?: error("找不到 WenwenApp.kt，user.dir=${System.getProperty("user.dir")}")
        assertFalse(
            "onNavigate 裸跳绕过待确认队列刷新",
            "navigator.navigate(it)" in source,
        )
        assertTrue("navigateRoute(it)" in source)
        assertTrue("navigateRoute(WenwenRoute.PendingConfirm)" in source)
        assertTrue("openPendingQueue()" in source)
    }

    @Test fun savedOutfitSegmentSwitchDoesNotPushStack() {
        // Issue #294：旧双入口落同一页对应分段，页内切分段不压栈，
        // 返回直接回来源根页，不在双分段间来回跳。
        val navigator = WenwenNavigator()
        navigator.selectTab(WenwenRoute.Match)
        navigator.navigate(WenwenRoute.Favorites)
        assertEquals(WenwenRoute.MyOutfits, navigator.current)
        assertEquals(SavedOutfitSegment.Favorites, navigator.currentEntry.segment)
        navigator.setSavedOutfitSegment(SavedOutfitSegment.Likes)
        assertEquals(SavedOutfitSegment.Likes, navigator.currentEntry.segment)
        assertEquals(2, navigator.entries.size)
        // 旧喜欢入口再进同一页只换分段不压栈
        navigator.navigate(WenwenRoute.Favorites)
        assertEquals(SavedOutfitSegment.Favorites, navigator.currentEntry.segment)
        assertEquals(2, navigator.entries.size)
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.Match, navigator.current)
    }

    @Test fun legacyV1SavedStateMapsFavoritesAndLikesToMergedPage() {
        // Issue #294：v1 保存态里收藏、喜欢同栈，恢复成一页，
        // 分段以靠上的喜欢页为准。
        val fields = listOf(
            "1", "Today",
            "3", "Today", "", "",
            "Favorites", "", "",
            "Likes", "", "",
            "1", "Wardrobe", "", "",
            "1", "Match", "", "",
        )
        val restored = WenwenNavState.decodeOrDefault(
            fields.joinToString("") { "${it.length}:$it" },
        )
        assertEquals(
            listOf(
                WenwenNavEntry(WenwenRoute.Today),
                WenwenNavEntry(
                    WenwenRoute.MyOutfits,
                    segment = SavedOutfitSegment.Likes,
                ),
            ),
            restored.tabStacks.getValue(WenwenRoute.Today),
        )
        // v2 编解码保留分段
        val roundTrip = WenwenNavState.decodeOrDefault(restored.encode())
        assertEquals(restored, roundTrip)
    }

    // Issue #390 共享转场资格矩阵：只有衣橱 Tab 内根页与详情互转
    @Test fun sharedItemTransitionOnlyWardrobeChain() {
        fun target(tab: WenwenRoute, route: WenwenRoute, itemId: String? = null) =
            WenwenTransitionTarget(tab, WenwenNavEntry(route, itemId = itemId))
        val wardrobe = target(WenwenRoute.Wardrobe, WenwenRoute.Wardrobe)
        val detail = target(WenwenRoute.Wardrobe, WenwenRoute.ItemDetail, "coat")
        // 正向与普通返回都共享
        assertTrue(WenwenTransitions.isSharedItemTransition(wardrobe, detail, false, false))
        assertTrue(WenwenTransitions.isSharedItemTransition(detail, wardrobe, false, false))
        // 首帧、减少动效、预测返回提交降级
        assertFalse(WenwenTransitions.isSharedItemTransition(null, detail, false, false))
        assertFalse(WenwenTransitions.isSharedItemTransition(wardrobe, detail, true, false))
        assertFalse(WenwenTransitions.isSharedItemTransition(detail, wardrobe, false, true))
        // 异来源进详情不共享：今日、搭配 Tab 栈内详情
        val todayDetail = target(WenwenRoute.Today, WenwenRoute.ItemDetail, "coat")
        val today = target(WenwenRoute.Today, WenwenRoute.Today)
        assertFalse(WenwenTransitions.isSharedItemTransition(today, todayDetail, false, false))
        assertFalse(WenwenTransitions.isSharedItemTransition(wardrobe, todayDetail, false, false))
        // 详情进编辑、根页切 Tab 不共享
        val edit = target(WenwenRoute.Wardrobe, WenwenRoute.EditItem, "coat")
        assertFalse(WenwenTransitions.isSharedItemTransition(detail, edit, false, false))
        val match = target(WenwenRoute.Match, WenwenRoute.Match)
        assertFalse(WenwenTransitions.isSharedItemTransition(wardrobe, match, false, false))
        // 详情缺单品 id 不共享，同页不共享
        val detailNoId = target(WenwenRoute.Wardrobe, WenwenRoute.ItemDetail)
        assertFalse(WenwenTransitions.isSharedItemTransition(wardrobe, detailNoId, false, false))
        assertFalse(WenwenTransitions.isSharedItemTransition(wardrobe, wardrobe, false, false))
    }

    // Issue #390 匹配键：id 加来源加组别，两组不碰撞、异件不串
    @Test fun sharedItemKeyDistinguishesGroupAndItem() {
        val bounds = SharedItemKey("coat", SharedItemOrigin.WARDROBE_GRID, SharedItemGroup.BOUNDS)
        val image = SharedItemKey("coat", SharedItemOrigin.WARDROBE_GRID, SharedItemGroup.IMAGE)
        assertEquals(bounds, bounds.copy())
        assertFalse(bounds == image)
        assertFalse(
            image == SharedItemKey(
                "dress", SharedItemOrigin.WARDROBE_GRID, SharedItemGroup.IMAGE,
            ),
        )
    }
}
