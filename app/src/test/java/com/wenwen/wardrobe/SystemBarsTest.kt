package com.wenwen.wardrobe

import android.content.Context
import android.graphics.Color
import androidx.core.view.WindowCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 系统栏回归测试（test.4、test.10 真机反馈）：
 * 顶部状态栏不能有灰条，底栏胶囊外不能有异色轨道条。
 * 手动亮暗与系统不一致时，窗口底色和系统栏颜色必须跟手动模式走，
 * 不能只切 Compose 颜色、把 values / values-night 的底色留在胶囊外。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SystemBarsTest {

    private fun setAppearance(value: String) {
        RuntimeEnvironment.getApplication()
            .getSharedPreferences("settings-ui", Context.MODE_PRIVATE)
            .edit().putString("appearance", value).commit()
    }

    @Test fun lightThemeBarsMatchPageBackgroundWithDarkIcons() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val window = activity.window
        assertEquals(Color.WHITE, window.statusBarColor)
        assertEquals(Color.WHITE, window.navigationBarColor)
        assertFalse(window.isStatusBarContrastEnforced)
        assertFalse(window.isNavigationBarContrastEnforced)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        assertTrue("亮色要用深色状态栏图标", controller.isAppearanceLightStatusBars)
        assertTrue("亮色要用深色导航栏图标", controller.isAppearanceLightNavigationBars)
    }

    @Test fun darkThemeBarsMatchPageBackgroundWithLightIcons() {
        RuntimeEnvironment.setQualifiers("+night")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val window = activity.window
        assertEquals(0xFF100E0C.toInt(), window.statusBarColor)
        assertEquals(0xFF100E0C.toInt(), window.navigationBarColor)
        assertFalse(window.isStatusBarContrastEnforced)
        assertFalse(window.isNavigationBarContrastEnforced)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        assertFalse("暗色要用浅色状态栏图标", controller.isAppearanceLightStatusBars)
        assertFalse("暗色要用浅色导航栏图标", controller.isAppearanceLightNavigationBars)
    }

    @Test fun manualDarkOnLightSystemLeavesNoLightTrack() {
        setAppearance("dark")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val window = activity.window
        assertEquals("手动暗色时导航栏不能留亮色轨道", 0xFF100E0C.toInt(), window.navigationBarColor)
        assertEquals(0xFF100E0C.toInt(), window.statusBarColor)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        assertFalse(controller.isAppearanceLightNavigationBars)
    }

    @Test fun manualLightOnDarkSystemLeavesNoDarkTrack() {
        RuntimeEnvironment.setQualifiers("+night")
        setAppearance("light")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val window = activity.window
        assertEquals("手动亮色时导航栏不能留暗色轨道", Color.WHITE, window.navigationBarColor)
        assertEquals(Color.WHITE, window.statusBarColor)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        assertTrue(controller.isAppearanceLightNavigationBars)
    }
}
