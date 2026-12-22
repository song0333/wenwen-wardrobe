package com.wenwen.wardrobe

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.wenwen.wardrobe.data.backup.BackupArchive
import com.wenwen.wardrobe.data.backup.BackupService
import com.wenwen.wardrobe.data.backup.BackupSettings
import com.wenwen.wardrobe.data.backup.WardrobeData
import com.wenwen.wardrobe.data.local.WardrobeDatabase
import com.wenwen.wardrobe.ui.settingsdetail.SettingsDetailState
import com.wenwen.wardrobe.ui.settingsdetail.ThemeSettingsScreen
import com.wenwen.wardrobe.ui.theme.ContentFontScalePrefs
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 字体滑杆实际链路（Issue #380，#288 合入后 P2 收尾）：
 * 滑杆真交互改倍率与步进钳制、持久化新实例读回、
 * 备份导出导入往返含旧备份缺字段保留本机值。
 * 归一化/控制器纯逻辑在 ContentFontScaleControllerTest，这里只钉链路。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class ContentFontScaleChainTest {
    @get:Rule val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: WardrobeDatabase
    private var now = 1_700_000_000_000L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        // Robolectric 文件与偏好跨用例可能残留，先清干净。
        listOf("photos", "backup-snapshots", "backup-undo", "backup-staging")
            .forEach { File(context.filesDir, it).deleteRecursively() }
        listOf("settings-ui", "liked-items", "backup-meta").forEach {
            context.getSharedPreferences(it, Context.MODE_PRIVATE)
                .edit().clear().commit()
        }
        db = Room.databaseBuilder(
            context,
            WardrobeDatabase::class.java,
            "font-scale-chain-test-${System.nanoTime()}.db",
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = db.close()

    private fun newService() = BackupService(context, db, "test.33") { now }

    // ---- 滑杆交互：真渲染主题外观页，SetProgress 驱动真实 Slider 节点 ----

    @Test
    fun sliderInteractionStepsAndClampsPercent() {
        var saved: SettingsDetailState? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ThemeSettingsScreen(
                    onBack = {},
                    initialState = SettingsDetailState(contentFontScalePercent = 100),
                    onStateChange = { saved = it },
                )
            }
        }
        val slider = composeRule.onNodeWithContentDescription("内容字体大小")
        slider.performScrollTo().assertIsDisplayed()
        // 100%/80%/140% 同时是刻度文案，当前值以滑杆 stateDescription 断言。
        fun sliderState() =
            slider.fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        assertEquals("100%", sliderState())

        // 113 按 5% 步进取整到 115，回调与界面百分比同步。
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(113f) }
        composeRule.waitForIdle()
        assertEquals(115, saved?.contentFontScalePercent)
        assertEquals("115%", sliderState())

        // 112 向下取整到 110。
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(112f) }
        composeRule.waitForIdle()
        assertEquals(110, saved?.contentFontScalePercent)
        assertEquals("110%", sliderState())

        // 超出量程钳制到两端。
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(200f) }
        composeRule.waitForIdle()
        assertEquals(140, saved?.contentFontScalePercent)
        assertEquals("140%", sliderState())

        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(10f) }
        composeRule.waitForIdle()
        assertEquals(80, saved?.contentFontScalePercent)
        assertEquals("80%", sliderState())
    }

    // ---- TalkBack 语义去重（Issue #122b）：名称/当前值/量程只由滑杆播报 ----

    @Test
    fun sliderSemanticsAnnounceOnceWithoutVisualDuplicates() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false, contentFontScalePercent = 115) {
                ThemeSettingsScreen(
                    onBack = {},
                    initialState = SettingsDetailState(contentFontScalePercent = 115),
                )
            }
        }
        val slider = composeRule.onNodeWithContentDescription("内容字体大小")
        slider.performScrollTo().assertIsDisplayed()
        val config = slider.fetchSemanticsNode().config
        assertEquals("115%", config[SemanticsProperties.StateDescription])
        val range = config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(80f, range.range.start, 0.001f)
        assertEquals(140f, range.range.endInclusive, 0.001f)
        assertEquals(115f, range.current, 0.001f)
        // 视觉标签、当前百分比与 80/100/140 刻度不进语义树，不重复播报。
        composeRule.onAllNodesWithText("内容字体大小").assertCountEquals(0)
        composeRule.onAllNodesWithText("115%").assertCountEquals(0)
        composeRule.onAllNodesWithText("80%").assertCountEquals(0)
        composeRule.onAllNodesWithText("100%").assertCountEquals(0)
        composeRule.onAllNodesWithText("140%").assertCountEquals(0)
    }

    // ---- 系统 fontScale 叠加（Issue #122b）：不设应用内上限，尊重系统倍率 ----

    @Test
    fun systemFontScaleStacksWithApp140WithoutLosingSlider() {
        // 系统大字体 1.3 与应用 140% 叠加，有效内容倍率 1.82；口径是不钳制
        // 系统倍率（无障碍优先），只要求滑杆与预览仍可达、不崩溃不截断主操作。
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale = 1.3f),
            ) {
                WenwenWardrobeTheme(darkTheme = false, contentFontScalePercent = 140) {
                    ThemeSettingsScreen(
                        onBack = {},
                        initialState = SettingsDetailState(contentFontScalePercent = 140),
                    )
                }
            }
        }
        val slider = composeRule.onNodeWithContentDescription("内容字体大小")
        slider.performScrollTo().assertIsDisplayed()
        assertEquals(
            "140%",
            slider.fetchSemanticsNode().config[SemanticsProperties.StateDescription],
        )
        composeRule.onNodeWithText("米白针织开衫").performScrollTo().assertIsDisplayed()
    }

    // ---- 持久化：写入后新实例读回（重启恢复口径） ----

    @Test
    fun persistedPercentSurvivesNewInstanceReadBack() {
        // 未写过偏好：默认 100%。
        assertEquals(100, ContentFontScalePrefs.load(context))
        assertEquals(100, newService().loadSettings().contentFontScalePercent)

        // 写入非步进值 127，落盘归一化为 125；新服务实例与重新 load 都读回 125，
        // 不依赖写入方的内存状态。
        ContentFontScalePrefs.save(context, 127)
        assertEquals(125, ContentFontScalePrefs.load(context))
        assertEquals(125, newService().loadSettings().contentFontScalePercent)
    }

    @Test
    fun dirtyPersistedPercentClampsOnReadBack() {
        // 偏好里是越界/非步进脏值（旧版本或手改）：读回钳制到步进档位。
        val prefs = context.getSharedPreferences("settings-ui", Context.MODE_PRIVATE)
        prefs.edit().putInt("content-font-scale-percent", 999).commit()
        assertEquals(140, ContentFontScalePrefs.load(context))
        assertEquals(140, newService().loadSettings().contentFontScalePercent)

        prefs.edit().putInt("content-font-scale-percent", 82).commit()
        assertEquals(80, ContentFontScalePrefs.load(context))
        assertEquals(80, newService().loadSettings().contentFontScalePercent)
    }

    // ---- 备份往返：真实导出 → 改本机 → 覆盖恢复 ----

    @Test
    fun backupExportImportRoundTripRestoresPercent() = runBlocking {
        ContentFontScalePrefs.save(context, 115)
        val service = newService()
        val out = ByteArrayOutputStream()
        service.exportTo(out)
        val backup = out.toByteArray()

        // 本机改成另一档，再覆盖恢复导出包：偏好与 appliedSettings 回到 115。
        ContentFontScalePrefs.save(context, 90)
        assertEquals(90, ContentFontScalePrefs.load(context))
        service.prepareRestore(ByteArrayInputStream(backup))
        val result = service.applyOverwrite()
        assertEquals(115, result.appliedSettings?.contentFontScalePercent)
        assertEquals(115, ContentFontScalePrefs.load(context))
        assertEquals(115, newService().loadSettings().contentFontScalePercent)
    }

    @Test
    fun oldBackupMissingFieldKeepsLocalPercent() = runBlocking {
        // 旧备份 settings 缺 contentFontScalePercent 字段（null 不写字段）。
        val out = ByteArrayOutputStream()
        BackupArchive.write(
            output = out,
            data = WardrobeData(),
            settings = BackupSettings(contentFontScalePercent = null),
            photoDir = null,
            appVersion = "test.20",
            exportedAtMillis = now,
        )
        ContentFontScalePrefs.save(context, 125)
        val service = newService()
        service.prepareRestore(ByteArrayInputStream(out.toByteArray()))
        val result = service.applyOverwrite()
        // 缺字段保留本机值，不覆盖成默认 100。
        assertNull(result.appliedSettings?.contentFontScalePercent)
        assertEquals(125, ContentFontScalePrefs.load(context))
        assertEquals(125, newService().loadSettings().contentFontScalePercent)
    }

    @Test
    fun backupPercentOutOfRangeClampsOnRestore() = runBlocking {
        val out = ByteArrayOutputStream()
        BackupArchive.write(
            output = out,
            data = WardrobeData(),
            settings = BackupSettings(contentFontScalePercent = 999),
            photoDir = null,
            appVersion = "test.33",
            exportedAtMillis = now,
        )
        ContentFontScalePrefs.save(context, 100)
        val service = newService()
        service.prepareRestore(ByteArrayInputStream(out.toByteArray()))
        service.applyOverwrite()
        assertEquals(140, ContentFontScalePrefs.load(context))
        assertEquals(140, newService().loadSettings().contentFontScalePercent)
    }
}
