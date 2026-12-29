package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.wenwen.wardrobe.ui.navigation.WenwenApp
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 设置二级入口宿主集成实证（Issue #88、#291）：底栏设置 Tab
 * 进 09 设置根页，七个入口逐一到达 23–29、无底栏、返回 09。
 * 24 只进页面不点检查，避免测试联网。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class SettingsDetailHostScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private fun launchToSettings() {
        composeRule.setContent { WenwenWardrobeTheme(darkTheme = false) { WenwenApp() } }
        composeRule.onNodeWithContentDescription("设置").performClick()
        composeRule.onNodeWithText("主题外观").assertIsDisplayed()
    }

    private fun openAndBack(
        entry: String,
        marker: String,
        scroll: Boolean = false,
        markerScroll: Boolean = false,
    ) {
        val node = composeRule.onNodeWithText(entry)
        if (scroll) node.performScrollTo()
        // 设置根页带底栏（Issue #291）：列表滚到底部时入口可能在
        // 底栏下方，坐标点击会打到底栏；语义点击验入口接线本身，
        // 最后一行可达性靠底部留白 92 与真机自检。
        node.performSemanticsAction(SemanticsActions.OnClick)
        // 隐私页试穿配置卡增高后「导出我的数据」在首屏下（Issue #402），
        // 滚到再断言，验入口到达与标记可达，不放宽为仅存在。
        val markerNode = composeRule.onNodeWithText(marker)
        if (markerScroll) markerNode.performScrollTo()
        markerNode.assertIsDisplayed()
        // 二级页无底栏：底栏衣橱 Tab 不在语义树里
        val bottomBarNodes = composeRule.onAllNodesWithContentDescription("衣橱")
            .fetchSemanticsNodes()
        assertTrue(
            "二级页 $entry 不应有底栏，衣橱节点数 ${bottomBarNodes.size}",
            bottomBarNodes.isEmpty(),
        )
        // 隐私页滚到标记后坐标点击返回会打偏（Issue #402），
        // 与入口一致用语义点击验返回接线。
        composeRule.onNodeWithContentDescription("返回")
            .performSemanticsAction(SemanticsActions.OnClick)
        // 返回设置页保留滚动位置（Issue #183 页面状态保留），
        // 主题外观可能不在首屏，滚回再断言
        composeRule.onNodeWithText("主题外观").performScrollTo().assertIsDisplayed()
    }

    @Test fun dailyReminderOnlyIn23AndPersisted() {
        launchToSettings()
        // 28 不再重复每日搭配开关（Issue #239）
        composeRule.onNodeWithText("通知").performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithContentDescription("每日搭配，每天最多一条")
            .assertDoesNotExist()
        composeRule.onNodeWithContentDescription("返回").performClick()
        // 23 是每日提醒开关唯一处，关掉后 09 摘要报已关闭并落盘
        composeRule.onNodeWithText("每日搭配提醒").performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithContentDescription("每日搭配提醒，已开启").performClick()
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.onNodeWithText("已关闭").assertIsDisplayed()
        val prefs = ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("settings-ui", Context.MODE_PRIVATE)
        assertTrue(!prefs.getBoolean("reminder", true))
    }

    @Test fun channelTogglePersists() {
        val prefs = ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("update-channel", Context.MODE_PRIVATE)
        val before = prefs.getString("channel", "stable")
        launchToSettings()
        composeRule.onNodeWithText("检查更新").performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithText("更新渠道").performClick()
        val after = prefs.getString("channel", "stable")
        assertTrue("渠道应切换并落盘：$before -> $after", before != after)
        // 返回再进 24，渠道标签从偏好恢复
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.onNodeWithText("检查更新").performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        val label = if (after == "test") "测试版 · 点按切换" else "稳定版 · 点按切换"
        composeRule.onNodeWithText(label).assertIsDisplayed()
    }

    @Test fun backupPageShowsPickFileEntryAndHonestUnwiredWithoutDatabase() {
        // 宿主测试不注入 database：执行未接线必须明示，不假装可恢复。
        launchToSettings()
        composeRule.onNodeWithText("备份与恢复").performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithText("照片和记录都在本机").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("从备份恢复，点选备份文件，默认合并，可选覆盖")
            .performClick()
        composeRule.onNodeWithText("备份恢复执行未接线，尚未恢复。").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("返回").performClick()
    }

    @Test fun allSettingsEntriesOpenAndReturn() {
        launchToSettings()
        openAndBack("每日搭配提醒", "每天最多一条，不催不愧疚")
        openAndBack("备份与恢复", "照片和记录都在本机", scroll = true)
        openAndBack("检查更新", "更新渠道", scroll = true)
        openAndBack("关于文文衣橱", "设计与规范", scroll = true)
        openAndBack("主题外观", "贴底栏", scroll = true)
        openAndBack("通知", "更新可用", scroll = true)
        openAndBack("隐私与数据", "导出我的数据", scroll = true, markerScroll = true)
        openAndBack("试穿设置", "上传知情同意", scroll = true, markerScroll = true)
    }
}
