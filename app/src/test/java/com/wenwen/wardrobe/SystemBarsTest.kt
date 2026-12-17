package com.wenwen.wardrobe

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
 * 系统栏回归测试（test.4 真机反馈）：
 * 顶部状态栏不能有灰条，底栏下方不能有白色轨道条。
 * 两条都来自没开 edge-to-edge、系统栏用了主题默认底色。
 * 修法是系统栏透明、页面底色铺满，图标亮暗跟随主题。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SystemBarsTest {

    @Test fun lightThemeTransparentBarsWithDarkIcons() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val window = activity.window
        assertEquals(Color.TRANSPARENT, window.statusBarColor)
        assertEquals(Color.TRANSPARENT, window.navigationBarColor)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        assertTrue("亮色要用深色状态栏图标", controller.isAppearanceLightStatusBars)
        assertTrue("亮色要用深色导航栏图标", controller.isAppearanceLightNavigationBars)
    }

    @Test fun darkThemeTransparentBarsWithLightIcons() {
        RuntimeEnvironment.setQualifiers("+night")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val window = activity.window
        assertEquals(Color.TRANSPARENT, window.statusBarColor)
        assertEquals(Color.TRANSPARENT, window.navigationBarColor)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        assertFalse("暗色要用浅色状态栏图标", controller.isAppearanceLightStatusBars)
        assertFalse("暗色要用浅色导航栏图标", controller.isAppearanceLightNavigationBars)
    }
}
