package com.wenwen.wardrobe

import android.content.res.Configuration
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/**
 * Issue #387 截图基准冻结环境契约：两个截图类与环境探针共用同一份配置，
 * 不许各写一份慢慢漂移。数值来自 2026-12-21 tona 实测的原生效值
 * （sdk34、densityDpi160、density1.0、fontScale1.0、en-US、Etc/UTC、
 * port、mdpi），本次只把隐含默认值写显式，不换目标设备、不改数值。
 * 任一实际值漂移先在这里红并报实际值，不许静默改变基准图再批量重录。
 */
object ScreenshotBaselineEnvironment {
    const val SDK = 34
    const val QUALIFIERS = "en-rUS-w361dp-h800dp-port-mdpi"
    const val FONT_SCALE = 1.0f

    /** 今日页截图固定日期行：与旧 today 基准图一致（12月20日 星期日）。 */
    const val FIXED_DATE_LINE = "12月20日 星期日"

    /**
     * scaffold 截图固定日期行：旧 scaffold-dark 录于 12月21日 星期一，
     * 用同值保其原字节；旧 scaffold-light 是更早版式加 12月20日，
     * 与现行版式不一致，冻结时逐图纠正重录（Issue #387 登记）。
     */
    const val SCAFFOLD_DATE_LINE = "12月21日 星期一"

    private var savedLocale: Locale? = null
    private var savedTimeZone: TimeZone? = null

    /**
     * 渲染前固定进程级 locale/时区并断言实际环境。replay job 同时在
     * worker 启动层传 user.language/user.country/user.timezone，
     * 这里是第二道；@After 恢复，避免污染同 worker 其他测试。
     */
    fun pinAndAssert() {
        if (savedLocale == null) savedLocale = Locale.getDefault()
        if (savedTimeZone == null) savedTimeZone = TimeZone.getDefault()
        Locale.setDefault(Locale.US)
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        assertActual()
    }

    fun restore() {
        savedLocale?.let { Locale.setDefault(it) }
        savedTimeZone?.let { TimeZone.setDefault(it) }
        savedLocale = null
        savedTimeZone = null
    }

    fun assertActual() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val config: Configuration = context.resources.configuration
        val metrics = context.resources.displayMetrics
        val actual = "sdk=${Build.VERSION.SDK_INT} densityDpi=${config.densityDpi}" +
            " density=${metrics.density} fontScale=${config.fontScale}" +
            " widthPx=${metrics.widthPixels} heightPx=${metrics.heightPixels}" +
            " widthDp=${config.screenWidthDp} heightDp=${config.screenHeightDp}" +
            " orientation=${config.orientation}" +
            " configLocales=${config.locales.toLanguageTags()}" +
            " localeDefault=${Locale.getDefault().toLanguageTag()}" +
            " timeZoneDefault=${TimeZone.getDefault().id}"
        println("SCREENSHOT_ENV $actual")
        assertEquals("SDK 漂移：$actual", SDK, Build.VERSION.SDK_INT)
        assertEquals("densityDpi 漂移：$actual", 160, config.densityDpi)
        assertEquals("density 漂移：$actual", 1.0f, metrics.density)
        assertEquals("fontScale 漂移：$actual", FONT_SCALE, config.fontScale)
        assertEquals("widthPx 漂移：$actual", 361, metrics.widthPixels)
        assertEquals("heightPx 漂移：$actual", 800, metrics.heightPixels)
        assertEquals("widthDp 漂移：$actual", 361, config.screenWidthDp)
        assertEquals("heightDp 漂移：$actual", 800, config.screenHeightDp)
        assertEquals(
            "orientation 漂移：$actual",
            Configuration.ORIENTATION_PORTRAIT,
            config.orientation,
        )
        assertEquals("configLocales 漂移：$actual", "en-US", config.locales.toLanguageTags())
        assertEquals("localeDefault 漂移：$actual", "en-US", Locale.getDefault().toLanguageTag())
        assertTrue(
            "timeZoneDefault 漂移：$actual",
            TimeZone.getDefault().id in setOf("UTC", "Etc/UTC"),
        )
    }
}
