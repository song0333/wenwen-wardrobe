package com.wenwen.wardrobe
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.wenwen.wardrobe.ui.flowedit.BodyInfo
import androidx.test.core.app.ApplicationProvider
import com.wenwen.wardrobe.ui.size.SharedPrefsBodyInfoStore
import com.wenwen.wardrobe.ui.size.SizeAdviceScreen
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class SizeAdviceScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun sizeAdviceShowsFiveItems() {
        // 演示身高体重只在测试显式注入，生产默认未填写（Issue #126 线C）
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                SizeAdviceScreen({}, {}, initialBodyInfo = BodyInfo(165, 48))
            }
        }
        composeRule.onNodeWithText("165cm").assertExists()
        composeRule.onNodeWithContentDescription("羊绒大衣偏大").assertExists()
        composeRule.onNodeWithContentDescription("乐福鞋偏小").assertExists()
        composeRule.onNodeWithContentDescription("演示数据").assertExists()
    }

    @Test fun emptyBodyInfoGuidesToFillAndHidesAdvice() {
        composeRule.setContent { WenwenWardrobeTheme(false) { SizeAdviceScreen({}, {}) } }
        composeRule.onNodeWithContentDescription("身高体重未填写完整，点按填写").assertExists()
        composeRule.onNodeWithText("填好身高体重后，这里会逐件看这套衣服合不合身。").assertExists()
        composeRule.onNodeWithContentDescription("羊绒大衣偏大").assertDoesNotExist()
    }

    @Test fun editBodyInfoSavesAndCallsBack() {
        var saved: BodyInfo? = null
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                SizeAdviceScreen({}, {}, onBodyInfoChange = { saved = it })
            }
        }
        composeRule.onNodeWithContentDescription("身高体重未填写完整，点按填写").performClick()
        composeRule.onNodeWithContentDescription("身高 cm").performTextReplacement("168")
        composeRule.onNodeWithContentDescription("体重 kg").performTextReplacement("52")
        composeRule.onNodeWithContentDescription("保存，已选中").performClick()
        composeRule.onNodeWithText("168cm").assertExists()
        composeRule.onNodeWithText("已保存，只存本机").assertExists()
        composeRule.onNodeWithContentDescription("羊绒大衣偏大").assertExists()
        assertEquals(BodyInfo(168, 52), saved)
    }

    @Test fun invalidBodyInfoKeepsInputAndShowsError() {
        var saved: BodyInfo? = null
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                SizeAdviceScreen({}, {}, onBodyInfoChange = { saved = it })
            }
        }
        composeRule.onNodeWithContentDescription("身高体重未填写完整，点按填写").performClick()
        composeRule.onNodeWithContentDescription("身高 cm").performTextReplacement("1")
        composeRule.onNodeWithContentDescription("体重 kg").performTextReplacement("52")
        composeRule.onNodeWithContentDescription("保存，已选中").performClick()
        composeRule.onNodeWithText("身高应在 80–250 cm 之间，请检查单位", substring = true)
            .assertExists()
        // 校验失败保留输入、不落盘
        composeRule.onNodeWithContentDescription("身高 cm").assertExists()
        assertEquals(null, saved)
    }

    @Test fun clearBodyInfoNeedsConfirmAndDisablesAdvice() {
        var saved: BodyInfo? = null
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                SizeAdviceScreen(
                    {}, {},
                    initialBodyInfo = BodyInfo(165, 48),
                    onBodyInfoChange = { saved = it },
                )
            }
        }
        composeRule.onNodeWithContentDescription("身高 165cm 体重 48kg，点按编辑").performClick()
        composeRule.onNodeWithContentDescription("清空").performClick()
        composeRule.onNodeWithText("清空身体信息？").assertExists()
        // 编辑区清空胶囊与对话框确认钮同名，取对话框里后出现的那个
        composeRule.onAllNodesWithText("清空").fetchSemanticsNodes().let { nodes ->
            assertEquals(2, nodes.size)
        }
        composeRule.onAllNodesWithText("清空")[1].performClick()
        composeRule.onNodeWithText("已清空，尺码建议停用").assertExists()
        composeRule.onNodeWithContentDescription("羊绒大衣偏大").assertDoesNotExist()
        assertEquals(BodyInfo(), saved)
    }

    @Test fun bodyInfoStoreRoundTripAndClear() {
        val store = SharedPrefsBodyInfoStore(ApplicationProvider.getApplicationContext())
        store.save(BodyInfo())
        assertEquals(BodyInfo(), store.load())
        store.save(BodyInfo(168, 52))
        assertEquals(BodyInfo(168, 52), store.load())
        store.save(BodyInfo(heightCm = 168))
        assertEquals(BodyInfo(heightCm = 168), store.load())
        store.save(BodyInfo())
        assertEquals(BodyInfo(), store.load())
    }
}
