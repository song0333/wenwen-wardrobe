package com.wenwen.wardrobe
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.ui.likes.LikeEntry
import com.wenwen.wardrobe.ui.likes.LikesScreen
import com.wenwen.wardrobe.ui.likes.LikesUiState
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
class LikesScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private val realEntries = listOf(
        LikeEntry(
            outfitId = "liked-1",
            name = "羊绒大衣搭配",
            itemNames = "羊绒大衣 · 直筒西裤 · 乐福鞋",
            hasMissingItem = false,
            dateLabel = "12月19日",
        ),
        LikeEntry(
            outfitId = "liked-2",
            name = "针织开衫搭配",
            itemNames = "针织开衫 · 牛仔裤",
            hasMissingItem = true,
            dateLabel = "12月18日",
        ),
    )

    @Test fun likesShowsRealEntriesAndCountWithoutDemoBadge() {
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                LikesScreen({}, {}, LikesUiState.Content(realEntries), {}, {}, {}, {})
            }
        }
        composeRule.onNodeWithText("羊绒大衣搭配").assertExists()
        composeRule.onNodeWithText("共 2 套 · 右滑喜欢的").assertExists()
        composeRule.onNodeWithText("演示数据").assertDoesNotExist()
        composeRule.onNodeWithText("共 12 套 · 洗牌时喜欢的").assertDoesNotExist()
    }

    @Test fun missingItemCardPromptsAndRemoveCallsBackWithoutOptimisticDelete() {
        var removed: String? = null
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                LikesScreen(
                    {}, {}, LikesUiState.Content(realEntries),
                    { removed = it }, {}, {}, {},
                )
            }
        }
        composeRule.onNodeWithText("这套里有单品已删除").assertExists()
        composeRule.onNodeWithContentDescription("移除喜欢，针织开衫搭配")
            .performClick()
        assertEquals("liked-2", removed)
        // 不做乐观删除：宿主落库成功刷新状态前卡还在，失败可再试。
        composeRule.onNodeWithText("针织开衫搭配").assertExists()
    }

    @Test fun normalCardCanAlsoRemoveLike() {
        var removed: String? = null
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                LikesScreen(
                    {}, {}, LikesUiState.Content(realEntries),
                    { removed = it }, {}, {}, {},
                )
            }
        }
        composeRule.onNodeWithContentDescription("移除喜欢，羊绒大衣搭配")
            .performClick()
        assertEquals("liked-1", removed)
    }

    @Test fun emptyStateIsHonest() {
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                LikesScreen({}, {}, LikesUiState.Empty, {}, {}, {}, {})
            }
        }
        composeRule.onNodeWithText("还没有喜欢的搭配").assertExists()
        composeRule.onNodeWithText("在今日或洗牌里右滑喜欢一套，这里就会留下来。")
            .assertExists()
        composeRule.onNodeWithText("柔和通勤").assertDoesNotExist()
    }

    @Test fun errorStateRetries() {
        var retried = false
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                LikesScreen(
                    {}, {},
                    LikesUiState.Error("喜欢的搭配没读出来，请再试一次"),
                    {}, { retried = true }, {}, {},
                )
            }
        }
        composeRule.onNodeWithText("重新读取").performClick()
        assertEquals(true, retried)
    }

    @Test fun removeFailureMessageKeepsCard() {
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                LikesScreen(
                    {}, {}, LikesUiState.Content(realEntries), {}, {}, {}, {},
                    removeMessage = "移除没成功，这套还在喜欢里，可以再试一次",
                )
            }
        }
        composeRule.onNodeWithText("移除没成功，这套还在喜欢里，可以再试一次")
            .assertExists()
        composeRule.onNodeWithText("羊绒大衣搭配").assertExists()
    }

    @Test fun cardClickOpensSelectedLikeIncludingPartialMissing() {
        var opened: String? = null
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                LikesScreen(
                    {}, {}, LikesUiState.Content(realEntries),
                    {}, {}, { opened = it }, {},
                )
            }
        }
        composeRule.onNodeWithContentDescription("羊绒大衣搭配")
            .performClick()
        assertEquals("liked-1", opened)
        // 部分单品已删的卡也能打开，宿主只带未删单品进试穿。
        composeRule.onNodeWithContentDescription("针织开衫搭配，有单品已删除，可移除喜欢")
            .performClick()
        assertEquals("liked-2", opened)
    }

    @Test fun undoNoticeClickCallsBack() {
        var undone = false
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                LikesScreen(
                    {}, {}, LikesUiState.Empty, {}, {}, {}, { undone = true },
                    undoNotice = "已移除喜欢「羊绒大衣搭配」",
                )
            }
        }
        composeRule.onNodeWithText("已移除喜欢「羊绒大衣搭配」").assertExists()
        composeRule.onNodeWithContentDescription("撤销移除喜欢").performClick()
        assertEquals(true, undone)
    }
}
