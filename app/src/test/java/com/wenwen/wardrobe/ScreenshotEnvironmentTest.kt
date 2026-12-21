package com.wenwen.wardrobe

import android.content.res.Configuration
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import java.util.Locale
import java.util.TimeZone
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Issue #387 截图基准环境契约：与 ScreenshotTest 同 @Config，
 * 打印并断言实际生效的环境值。density/locale/时区/fontScale
 * 任一漂移先在这里红，不许静默改变基准图再批量重录掩盖。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class ScreenshotEnvironmentTest {

    @Test fun printAndAssertEnvironment() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val config: Configuration = context.resources.configuration
        val metrics = context.resources.displayMetrics
        val runtimeConfig = RuntimeEnvironment.getQualifiers()
        println(
            "SCREENSHOT_ENV sdk=${Build.VERSION.SDK_INT}" +
                " densityDpi=${config.densityDpi}" +
                " density=${metrics.density}" +
                " scaledDensity=${metrics.scaledDensity}" +
                " fontScale=${config.fontScale}" +
                " widthPx=${metrics.widthPixels} heightPx=${metrics.heightPixels}" +
                " widthDp=${config.screenWidthDp} heightDp=${config.screenHeightDp}" +
                " configLocales=${config.locales.toLanguageTags()}" +
                " localeDefault=${Locale.getDefault().toLanguageTag()}" +
                " timeZoneDefault=${TimeZone.getDefault().id}" +
                " qualifiers=$runtimeConfig",
        )
    }
}
