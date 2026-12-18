package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.navigation.WenwenNavigator
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationTest {

    @Test fun twentyNineRoutesAndThreeTabs() {
        assertEquals(29, WenwenRoute.entries.size)
        assertEquals(
            listOf(WenwenRoute.Today, WenwenRoute.Wardrobe, WenwenRoute.Match),
            WenwenRoute.tabs,
        )
    }

    @Test fun bottomBarRules() {
        // 只有三 Tab 带底栏；录入、周计划是二级页，设计图无底栏（Issue #69/#70 开工先修旧口径）
        listOf(
            WenwenRoute.Today, WenwenRoute.Wardrobe, WenwenRoute.Match,
        ).forEach { assertTrue("$it 应带底栏", it.showsBottomBar) }
        listOf(
            WenwenRoute.Import, WenwenRoute.WeekPlan,
            WenwenRoute.ItemDetail, WenwenRoute.Settings, WenwenRoute.TryOn, WenwenRoute.Shuffle,
            WenwenRoute.Favorites, WenwenRoute.SizeAdvice, WenwenRoute.Share,
            WenwenRoute.Style, WenwenRoute.Stats, WenwenRoute.Likes,
            WenwenRoute.CaptureFlow, WenwenRoute.PendingConfirm,
            WenwenRoute.ItemSelector, WenwenRoute.LockDrawer,
            WenwenRoute.EditItem, WenwenRoute.Finalize, WenwenRoute.InvalidOutfit,
            WenwenRoute.ReminderSettings, WenwenRoute.UpdateSettings,
            WenwenRoute.AboutSettings, WenwenRoute.BackupSettings,
            WenwenRoute.ThemeSettings, WenwenRoute.NotificationSettings,
            WenwenRoute.PrivacySettings,
        ).forEach { assertFalse("$it 不应带底栏", it.showsBottomBar) }
    }

    @Test fun secondaryPagePushAndBack() {
        val navigator = WenwenNavigator()
        assertEquals(WenwenRoute.Today, navigator.current)
        navigator.navigate(WenwenRoute.WeekPlan)
        assertEquals(WenwenRoute.WeekPlan, navigator.current)
        assertEquals(WenwenRoute.Today, navigator.currentTab)
        assertTrue(navigator.canGoBack)
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.Today, navigator.current)
        // 根页再返回交给系统退出
        assertFalse(navigator.goBack())
    }

    @Test fun tabSwitchClearsSecondaryPages() {
        val navigator = WenwenNavigator()
        navigator.navigate(WenwenRoute.ItemDetail)
        navigator.navigate(WenwenRoute.Share)
        navigator.selectTab(WenwenRoute.Wardrobe)
        assertEquals(WenwenRoute.Wardrobe, navigator.current)
        assertFalse(navigator.canGoBack)
        // 用 navigate 跳 Tab 同样回根页
        navigator.navigate(WenwenRoute.Settings)
        navigator.navigate(WenwenRoute.Match)
        assertEquals(WenwenRoute.Match, navigator.current)
        assertFalse(navigator.canGoBack)
    }

    @Test fun duplicateNavigationDoesNotStack() {
        val navigator = WenwenNavigator()
        navigator.navigate(WenwenRoute.Settings)
        navigator.navigate(WenwenRoute.Settings)
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.Today, navigator.current)
    }

    @Test fun settingsDetailPushAndBack() {
        val navigator = WenwenNavigator()
        navigator.selectTab(WenwenRoute.Wardrobe)
        navigator.navigate(WenwenRoute.Settings)
        listOf(
            WenwenRoute.ReminderSettings, WenwenRoute.UpdateSettings,
            WenwenRoute.AboutSettings, WenwenRoute.BackupSettings,
            WenwenRoute.ThemeSettings, WenwenRoute.NotificationSettings,
            WenwenRoute.PrivacySettings,
        ).forEach { route ->
            navigator.navigate(route)
            assertEquals(route, navigator.current)
            assertEquals(WenwenRoute.Wardrobe, navigator.currentTab)
            assertTrue(navigator.goBack())
            assertEquals(WenwenRoute.Settings, navigator.current)
        }
    }
}
