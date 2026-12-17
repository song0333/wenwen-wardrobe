package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.theme.AppearanceMode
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
}
