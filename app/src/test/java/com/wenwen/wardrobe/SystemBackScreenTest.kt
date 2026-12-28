package com.wenwen.wardrobe

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.repository.ItemRepository
import com.wenwen.wardrobe.ui.navigation.WenwenApp
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 系统返回宿主回归（Issue #145）：真机全面屏手势返回退出桌面。
 * 这里发的是 Activity 的系统返回事件，不是页面返回按钮，
 * 证明 BackHandler 真收到并按返回栈处理：
 * 二级页退上一页，衣橱和搭配根页回今日，只有今日根页退出。
 * 真机手势本身仍待荣耀和一加抽检，本测试不替代真机。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class SystemBackScreenTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val activity: ComponentActivity
        get() = composeRule.activity

    private fun systemBack() {
        activity.runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }

    @Test fun todayRootSystemBackExits() {
        composeRule.setContent { WenwenWardrobeTheme(darkTheme = false) { WenwenApp() } }
        composeRule.onNodeWithText("今日穿搭").assertIsDisplayed()
        systemBack()
        assertTrue("今日根页系统返回应交给系统退出", activity.isFinishing)
    }

    @Test fun wardrobeRootSystemBackReturnsToToday() {
        composeRule.setContent { WenwenWardrobeTheme(darkTheme = false) { WenwenApp() } }
        composeRule.onNodeWithContentDescription("衣橱").performClick()
        composeRule.onNodeWithText("我的衣橱").assertIsDisplayed()
        systemBack()
        assertFalse("衣橱根页系统返回不许退出桌面", activity.isFinishing)
        composeRule.onNodeWithText("今日穿搭").assertIsDisplayed()
    }

    @Test fun matchRootSystemBackReturnsToToday() {
        // 演示会话显式开启（Issue #165），搭配页才有演示内容可返回。
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { WenwenApp(demoSession = true) }
        }
        composeRule.onNodeWithContentDescription("搭配").performClick()
        composeRule.onNodeWithContentDescription("AI 补全，只填空位，不替换已选单品").assertExists()
        systemBack()
        assertFalse("搭配根页系统返回不许退出桌面", activity.isFinishing)
        composeRule.onNodeWithText("今日穿搭").assertIsDisplayed()
    }

    @Test fun tryOnSystemBackReturnsToPreviousPage() {
        // 真实入口：今日点搭配 Tab，搭配页放大预览进试穿，
        // 系统返回回搭配，再返回回今日
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { WenwenApp(demoSession = true) }
        }
        composeRule.onNodeWithContentDescription("搭配").performClick()
        composeRule.onNodeWithContentDescription("试穿这套，当前搭配共 4 件")
            .performClick()
        composeRule.onNodeWithContentDescription("换一套搭配").assertExists()
        systemBack()
        assertFalse(activity.isFinishing)
        composeRule.onNodeWithContentDescription("AI 补全，只填空位，不替换已选单品").assertExists()
        systemBack()
        assertFalse(activity.isFinishing)
        composeRule.onNodeWithText("今日穿搭").assertIsDisplayed()
    }

    @Test fun categoryDetailSystemBackReturnsToPreviousPage() {
        // 真实入口：衣橱点单品卡进所属类别页（Issue #651），系统返回回衣橱，再返回回今日。
        // 衣橱已接 Room 真实数据（Issue #164），注入一件真实单品进详情。
        val item = WardrobeItem(
            id = "real-coat", name = "羊绒大衣", category = Category.OUTERWEAR,
            colorName = "驼色", photoHash = "hash-coat",
        )
        val repository = object : ItemRepository {
            private val items = MutableStateFlow(listOf(item))
            override fun observeItems(): Flow<List<WardrobeItem>> = items
            override suspend fun getItem(id: String): WardrobeItem? =
                items.value.firstOrNull { it.id == id }
            override suspend fun upsertItem(item: WardrobeItem): WardrobeItem = item
            override suspend fun deleteItem(id: String) {
                items.value = items.value.filterNot { it.id == id }
            }
            override suspend fun restoreItem(id: String) {
                if (items.value.none { it.id == id }) items.value += item
            }
        }
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WenwenApp(itemRepository = repository)
            }
        }
        composeRule.onNodeWithContentDescription("衣橱").performClick()
        composeRule.onNodeWithContentDescription("羊绒大衣，驼色").performClick()
        composeRule.onNodeWithText("用它搭一套").assertExists()
        systemBack()
        assertFalse(activity.isFinishing)
        composeRule.onNodeWithText("我的衣橱").assertExists()
        systemBack()
        assertFalse(activity.isFinishing)
        composeRule.onNodeWithText("今日穿搭").assertIsDisplayed()
    }

    @Test fun settingsSecondarySystemBackStepByStep() {
        composeRule.setContent { WenwenWardrobeTheme(darkTheme = false) { WenwenApp() } }
        // 设置是底栏第 4 个 Tab（Issue #291）：二级页返回设置根页，
        // 设置根页系统返回回今日，不再回衣橱
        composeRule.onNodeWithContentDescription("设置").performClick()
        composeRule.onNodeWithText("主题外观").assertIsDisplayed()
        composeRule.onNodeWithText("通知").performScrollTo()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        systemBack()
        assertFalse(activity.isFinishing)
        // 设置列表保留滚动位置，主题外观可能在首屏上方，只断言存在
        composeRule.onNodeWithText("主题外观").assertExists()
        systemBack()
        assertFalse(activity.isFinishing)
        composeRule.onNodeWithText("今日穿搭").assertIsDisplayed()
    }
}
