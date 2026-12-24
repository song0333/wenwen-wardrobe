package com.wenwen.wardrobe

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.data.backup.BackupSettings
import com.wenwen.wardrobe.ui.settingsdetail.SettingsDetailController
import com.wenwen.wardrobe.ui.theme.ContentFontScale
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.scaledContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import java.io.File
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentFontScaleControllerTest {
    @Test fun normalizeClampsAndStepsByFive() {
        assertEquals(80, ContentFontScale.normalizePercent(0))
        assertEquals(80, ContentFontScale.normalizePercent(82))
        assertEquals(85, ContentFontScale.normalizePercent(83))
        assertEquals(100, ContentFontScale.normalizePercent(100))
        assertEquals(140, ContentFontScale.normalizePercent(999))
        assertEquals(1.15f, ContentFontScale.toScale(115), 0.001f)
    }

    @Test fun allThirteenStepsAreStableAndIdempotent() {
        val steps = (80..140 step 5).toList()
        assertEquals(13, steps.size)
        steps.forEach { percent ->
            assertEquals(percent, ContentFontScale.normalizePercent(percent))
            assertEquals(
                percent,
                ContentFontScale.normalizePercent(
                    ContentFontScale.normalizePercent(percent + 2),
                ),
            )
        }
        assertEquals(80, ContentFontScale.normalizePercent(79.9f))
        assertEquals(140, ContentFontScale.normalizePercent(140.4f))
    }

    @Test fun controllerNormalizesSliderValue() {
        val controller = SettingsDetailController()
        assertEquals(100, controller.state.contentFontScalePercent)
        assertEquals(115, controller.setContentFontScalePercent(114).contentFontScalePercent)
        assertEquals(140, controller.setContentFontScalePercent(200).contentFontScalePercent)
    }

    @Test fun scaledContentScalesFontSizeAndLineHeightOnly() {
        val base = TextStyle(fontSize = 15.sp, lineHeight = 20.sp)
        val scaled = base.scaledContent(1.4f)
        assertEquals(21f, scaled.fontSize.value, 0.001f)
        assertEquals(28f, scaled.lineHeight.value, 0.001f)
        // 默认 100% 原样返回，设计令牌外观不变。
        assertSame(base, base.scaledContent(1f))
        // 未写明的行高保持未指定，不凭空补行高。
        val noLineHeight = WenwenTokens.Typography.body.scaledContent(0.8f)
        assertEquals(12f, noLineHeight.fontSize.value, 0.001f)
    }

    @Test fun contentBaselineIsFifteenAndUiTokensUnchanged() {
        // 内容正文基准 15sp（fluxdo 14-15 口径）；界面小字令牌不随滑杆改值。
        assertEquals(15f, WenwenTokens.Typography.body.fontSize.value, 0.001f)
        assertEquals(13f, WenwenTokens.Typography.label.fontSize.value, 0.001f)
        assertEquals(13f, WenwenTokens.Typography.nano.fontSize.value, 0.001f)
    }

    @Test fun backupSettingsFontFieldDefaultsToNullForOldBackups() {
        // 旧备份缺字段：null 表示恢复时保留本机值，不覆盖成 100。
        assertNull(BackupSettings().contentFontScalePercent)
        assertEquals(
            115,
            BackupSettings(contentFontScalePercent = 115).contentFontScalePercent,
        )
    }

    @Test fun contentNameSitesUseScaledContent() {
        // 终审 P1 审计：搭配/试穿/洗牌单品名称与合并收藏页卡片名称
        // 必须接入倍率，漏接或删页迁移漏带时本测试变红。
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        var root: File? = null
        repeat(5) {
            val fromRoot = File(dir, "app/src/main/java/com/wenwen/wardrobe/ui")
            val fromModule = File(dir, "src/main/java/com/wenwen/wardrobe/ui")
            if (root == null && fromRoot.isDirectory) root = fromRoot
            if (root == null && fromModule.isDirectory) root = fromModule
            dir = dir?.parentFile
        }
        val uiRoot = root ?: error("找不到 ui 源码目录")
        val expected = mapOf(
            // 槽位名、槽位说明、选择器单品名
            "match/MatchScreen.kt" to 3,
            // 横条名/说明（Issue #368 图层整合后；状态文案迁状态区 #438）
            "tryon/TryOnScreen.kt" to 2,
            // 状态/主按钮/次动作/通知（Issue #438 单一状态区）
            "tryon/TryOnStatusZone.kt" to 6,
            // 单品名、说明
            "shuffle/ShuffleScreen.kt" to 2,
            // 合并页卡片名、日期、明细（301 删旧收藏/喜欢页后迁移）
            "myoutfits/MyOutfitsScreen.kt" to 3,
        )
        for ((rel, minCount) in expected) {
            val source = File(uiRoot, rel).readText()
            val count = source.split(".scaledContent(LocalContentFontScale.current)").size - 1
            assertTrue("$rel 内容名称 scaledContent 接入 $count 处，期望至少 $minCount", count >= minCount)
        }
        // 启动恢复中断备份后倍率同步（终审 P1）：恢复完成重读偏好。
        val app = File(uiRoot, "navigation/WenwenApp.kt").readText()
        assertTrue("启动恢复后须重读内容字体偏好同步", "ContentFontScalePrefs.load(context)" in app)
    }
}
