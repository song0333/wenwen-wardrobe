package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.theme.AppearanceMode
import com.wenwen.wardrobe.ui.theme.BottomBarStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppearanceModeTest {
    @Test fun systemFollowsSystem() {
        assertTrue(AppearanceMode.System.isDark(systemDark = true))
        assertFalse(AppearanceMode.System.isDark(systemDark = false))
    }

    @Test fun lightAndDarkOverrideSystem() {
        assertFalse(AppearanceMode.Light.isDark(systemDark = true))
        assertTrue(AppearanceMode.Dark.isDark(systemDark = false))
    }

    @Test fun storageRoundTripAndLegacyLabels() {
        AppearanceMode.entries.forEach {
            assertEquals(it, AppearanceMode.fromStorage(it.storageValue))
            assertEquals(it, AppearanceMode.fromStorage(it.label))
        }
        assertEquals(AppearanceMode.System, AppearanceMode.fromStorage(null))
        assertEquals(AppearanceMode.System, AppearanceMode.fromStorage("unknown"))
    }

    @Test fun bottomBarStyleDefaultsSolidAndRoundTrips() {
        // Issue #613：默认实心贴底栏，未知/缺失回退实心。
        BottomBarStyle.entries.forEach {
            assertEquals(it, BottomBarStyle.fromStorage(it.storageValue))
        }
        assertEquals(BottomBarStyle.Solid, BottomBarStyle.fromStorage(null))
        assertEquals(BottomBarStyle.Solid, BottomBarStyle.fromStorage("unknown"))
        assertEquals(BottomBarStyle.Glass, BottomBarStyle.fromStorage("glass"))
    }
}
