package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.navigation.WenwenNavigator
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationTest {

    @Test fun fifteenRoutesAndThreeTabs() {
        assertEquals(15, WenwenRoute.entries.size)
        assertEquals(
            listOf(WenwenRoute.Today, WenwenRoute.Wardrobe, WenwenRoute.Match),
            WenwenRoute.tabs,
        )
    }

    @Test fun bottomBarRules() {
        // 三 Tab 和周计划、录入带底栏；洗牌设计图无底栏，三圆和滑动提示不被遮挡
        listOf(
            WenwenRoute.Today, WenwenRoute.Wardrobe, WenwenRoute.Match,
            WenwenRoute.WeekPlan, WenwenRoute.Import,
        ).forEach { assertTrue("$it 应带底栏", it.showsBottomBar) }
        // 单品详情和设置无底栏，其余二级页同样无底栏
        listOf(
            WenwenRoute.ItemDetail, WenwenRoute.Settings, WenwenRoute.TryOn, WenwenRoute.Shuffle,
            WenwenRoute.Favorites, WenwenRoute.SizeAdvice, WenwenRoute.Share,
            WenwenRoute.Style, WenwenRoute.Stats, WenwenRoute.Likes,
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
}
