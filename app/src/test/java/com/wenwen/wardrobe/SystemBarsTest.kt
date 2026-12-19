package com.wenwen.wardrobe

import android.content.Context
import android.content.Intent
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
 * 系统栏回归测试（test.4、test.10、test.11 真机反馈）：
 * 顶部状态栏不能有灰条，底栏胶囊外不能有轨道条和白色遮罩。
 * 手动亮暗与系统不一致时，窗口底色必须跟手动模式走，
 * 不能只切 Compose 颜色、把 values / values-night 的底色留在胶囊外；
 * 系统栏本身必须透明，设成不透明页面底色时亮色下白色栏就是白色轨道。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SystemBarsTest {

    /** 启动 MainActivity 时关闭升级自动检查，单元测试不访问网络（Issue #157）。 */
    private fun launchMainActivity(): MainActivity {
        val intent = Intent(
            RuntimeEnvironment.getApplication(),
            MainActivity::class.java,
        ).putExtra(MainActivity.EXTRA_AUTO_CHECK_UPDATE, false)
        return Robolectric.buildActivity(MainActivity::class.java, intent).setup().get()
    }

    private fun setAppearance(value: String) {
        RuntimeEnvironment.getApplication()
            .getSharedPreferences("settings-ui", Context.MODE_PRIVATE)
            .edit().putString("appearance", value).commit()
    }

    @Test fun lightThemeTransparentBarsWithDarkIcons() {
        val activity = launchMainActivity()
        val window = activity.window
        assertEquals(Color.TRANSPARENT, window.statusBarColor)
        assertEquals(Color.TRANSPARENT, window.navigationBarColor)
        assertFalse(window.isStatusBarContrastEnforced)
        assertFalse(window.isNavigationBarContrastEnforced)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        assertTrue("亮色要用深色状态栏图标", controller.isAppearanceLightStatusBars)
        assertTrue("亮色要用深色导航栏图标", controller.isAppearanceLightNavigationBars)
    }

    @Test fun darkThemeTransparentBarsWithLightIcons() {
        RuntimeEnvironment.setQualifiers("+night")
        val activity = launchMainActivity()
        val window = activity.window
        assertEquals(Color.TRANSPARENT, window.statusBarColor)
        assertEquals(Color.TRANSPARENT, window.navigationBarColor)
        assertFalse(window.isStatusBarContrastEnforced)
        assertFalse(window.isNavigationBarContrastEnforced)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        assertFalse("暗色要用浅色状态栏图标", controller.isAppearanceLightStatusBars)
        assertFalse("暗色要用浅色导航栏图标", controller.isAppearanceLightNavigationBars)
    }

    @Test fun manualDarkOnLightSystemLeavesNoLightTrack() {
        setAppearance("dark")
        val activity = launchMainActivity()
        val window = activity.window
        assertEquals("手动暗色时导航栏必须透明，不能留亮色轨道", Color.TRANSPARENT, window.navigationBarColor)
        assertEquals(Color.TRANSPARENT, window.statusBarColor)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        assertFalse(controller.isAppearanceLightNavigationBars)
    }

    @Test fun manualLightOnDarkSystemLeavesNoDarkTrack() {
        RuntimeEnvironment.setQualifiers("+night")
        setAppearance("light")
        val activity = launchMainActivity()
        val window = activity.window
        assertEquals("手动亮色时导航栏必须透明，不能留白色轨道", Color.TRANSPARENT, window.navigationBarColor)
        assertEquals(Color.TRANSPARENT, window.statusBarColor)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        assertTrue(controller.isAppearanceLightNavigationBars)
    }
}
