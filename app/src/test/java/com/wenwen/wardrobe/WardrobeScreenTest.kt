package com.wenwen.wardrobe

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.onAllNodesWithContentDescription
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.wardrobe.WardrobeDeleteController
import com.wenwen.wardrobe.ui.wardrobe.WardrobeDeleteOperation
import com.wenwen.wardrobe.ui.wardrobe.WardrobeDeleteState
import com.wenwen.wardrobe.ui.wardrobe.WardrobeEntry
import com.wenwen.wardrobe.ui.wardrobe.WardrobeScreen
import com.wenwen.wardrobe.ui.wardrobe.WardrobeUiState
import com.wenwen.wardrobe.ui.wardrobe.demoWardrobeEntries
import java.io.File
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 衣橱页交互：演示显式注入测搜索筛选删除，生产态测空/错误/真实照片。361dp 宽。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class WardrobeScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private fun setWardrobe(onNavigate: (WenwenRoute) -> Unit = {}) {
        val deleteController = WardrobeDeleteController()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                // 演示数据显式注入（Issue #164），删除走真实状态机加本地列表模拟落库。
                var entries by remember { mutableStateOf(demoWardrobeEntries) }
                val scope = rememberCoroutineScope()
                WardrobeScreen(
                    onNavigate = onNavigate,
                    state = WardrobeUiState.Content(entries),
                    isDemo = true,
                    deleteState = deleteController.state,
                    onDeleteRequested = { id ->
                        val entry = entries.firstOrNull { it.id == id }
                        if (entry != null) {
                            scope.launch {
                                deleteController.delete(id, entry.name) {
                                    entries = entries.filterNot { it.id == id }
                                }
                            }
                        }
                    },
                    onUndoDelete = {
                        scope.launch {
                            deleteController.undo { id ->
                                val entry = demoWardrobeEntries.first { it.id == id }
                                val index = demoWardrobeEntries.indexOf(entry)
                                entries = entries.toMutableList()
                                    .apply { add(index.coerceAtMost(size), entry) }
                            }
                        }
                    },
                    onDismissDeleteNotice = { deleteController.dismissFailure() },
                )
            }
        }
    }

    @Test
    fun searchFiltersGridByKeyword() {
        setWardrobe()
        composeRule.onNodeWithContentDescription("羊绒大衣，驼色").assertExists()
        composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .performTextInput("大衣")
        composeRule.onNodeWithContentDescription("羊绒大衣，驼色").assertExists()
        composeRule.onNodeWithContentDescription("衬衫，白色").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("清空搜索").performClick()
        composeRule.onNodeWithContentDescription("衬衫，白色").assertExists()
    }

    @Test
    fun categoryChipFiltersGrid() {
        setWardrobe()
        composeRule.onNodeWithContentDescription("上衣").performClick()
        composeRule.onNodeWithContentDescription("针织打底，奶白").assertExists()
        composeRule.onNodeWithContentDescription("羊绒大衣，驼色").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("衬衫，白色").assertExists()
        composeRule.onNodeWithContentDescription("按状态筛选").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("穿着统计").assertDoesNotExist()
    }

    @Test
    fun headerAndEntryCardsNavigate() {
        val visited = mutableListOf<WenwenRoute>()
        setWardrobe { visited.add(it) }
        composeRule.onNodeWithContentDescription("打开设置").performClick()
        composeRule.onNodeWithContentDescription("录入衣服").performClick()
        // 361x800 首屏六件两行后风格入口可见，不滚动直接点
        composeRule.onNodeWithContentDescription("我的风格").performClick()
        assertEquals(
            listOf(
                WenwenRoute.Settings,
                WenwenRoute.Import,
                WenwenRoute.Style,
            ),
            visited,
        )
    }

    @Test
    fun longPressDeleteCanUndo() {
        setWardrobe()
        composeRule.onNodeWithContentDescription("衬衫，白色")
            .performTouchInput { longClick() }
        composeRule.onNodeWithText("删除这件").performClick()
        composeRule.onNodeWithContentDescription("衬衫，白色").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("撤销删除").performClick()
        composeRule.onNodeWithContentDescription("衬衫，白色").assertExists()
    }

    @Test
    fun layoutBoundsWithinContract() {
        setWardrobe()
        fun bounds(description: String) =
            composeRule.onNodeWithContentDescription(description)
                .fetchSemanticsNode().boundsInRoot

        val search = bounds("搜索框")
        assertTrue("搜索框 y=${search.top}", search.top in 68f..78f)
        assertTrue("搜索框 x=${search.left}", search.left in 12f..14f)

        val plus = bounds("录入衣服")
        assertTrue("加号触摸盒 x=${plus.left}", plus.left in 271f..273f)
        assertTrue("加号触摸盒 y=${plus.top}", plus.top in 2f..10f)

        composeRule.onNodeWithText("共 24 件").assertExists()
        val style = bounds("我的风格")
        assertTrue("入口行 y=${style.top}", style.top in 544f..562f)
        assertTrue("我的风格底=${style.bottom}", style.bottom <= 692f)
        composeRule.onNodeWithContentDescription("穿着统计").assertDoesNotExist()
    }

    @Test
    fun defaultStateIsEmptyWithoutDemo() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { WardrobeScreen(onNavigate = {}) }
        }
        composeRule.onNodeWithText("衣橱还是空的").assertExists()
        composeRule.onNodeWithContentDescription("羊绒大衣，驼色").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("演示数据").assertDoesNotExist()
    }

    @Test
    fun errorRetryCallsHostAndStaysError() {
        var retries = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeScreen(
                    onNavigate = {},
                    state = WardrobeUiState.Error("衣橱没读出来，请再试一次"),
                    onRetry = { retries++ },
                )
            }
        }
        composeRule.onNodeWithText("重新读取").performClick()
        assertEquals(1, retries)
        // 重试只回调宿主真读，页面不自行塞演示内容变成功。
        composeRule.onNodeWithText("没能读出衣橱").assertExists()
        composeRule.onNodeWithContentDescription("羊绒大衣，驼色").assertDoesNotExist()
    }

    @Test
    fun realEntriesShowPhotoAndPlaceholder() {
        val photoFile = File.createTempFile("wardrobe-real", ".png")
        val bitmap = android.graphics.Bitmap.createBitmap(
            120, 150, android.graphics.Bitmap.Config.ARGB_8888,
        )
        bitmap.eraseColor(android.graphics.Color.rgb(185, 138, 94))
        photoFile.outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        val entries = listOf(
            WardrobeEntry(
                id = "real-coat", name = "我的大衣", colorName = "驼色",
                category = Category.OUTERWEAR, kind = GarmentKind.COAT,
                photoHash = "hash-coat",
            ),
            WardrobeEntry(
                id = "real-shirt", name = "我的衬衫", colorName = "白色",
                category = Category.TOP, kind = GarmentKind.TOP,
                photoHash = "hash-missing",
            ),
        )
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeScreen(
                    onNavigate = {},
                    state = WardrobeUiState.Content(entries),
                    isDemo = false,
                    photoFileFor = { hash ->
                        if (hash == "hash-coat") photoFile else null
                    },
                )
            }
        }
        composeRule.onNodeWithText("共 2 件").assertExists()
        composeRule.onNodeWithContentDescription("演示数据").assertDoesNotExist()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription("我的大衣的照片")
                .fetchSemanticsNodes().isNotEmpty()
        }
        // 照片缺失只占位，不出现演示衣服图。
        composeRule.onNodeWithContentDescription("我的衬衫，白色").assertExists()
        assertTrue(
            composeRule.onAllNodesWithContentDescription("我的衬衫的照片")
                .fetchSemanticsNodes().isEmpty(),
        )
        photoFile.delete()
    }

    @Test
    fun staleWarningOffersRetry() {
        var retries = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeScreen(
                    onNavigate = {},
                    state = WardrobeUiState.Content(
                        entries = listOf(
                            WardrobeEntry(
                                id = "real-coat", name = "我的大衣",
                                colorName = "驼色", category = Category.OUTERWEAR,
                                kind = GarmentKind.COAT, photoHash = "hash-coat",
                            ),
                        ),
                        warning = "衣橱没能更新，显示的是上次读到的",
                        canRetryWarning = true,
                    ),
                    onRetry = { retries++ },
                )
            }
        }
        composeRule.onNodeWithText("衣橱没能更新，显示的是上次读到的").assertExists()
        composeRule.onNodeWithContentDescription("重新读取衣橱").performClick()
        assertEquals(1, retries)
    }

    @Test
    fun corruptPhotoFileShowsPlaceholder() {
        val corrupt = File.createTempFile("wardrobe-corrupt", ".png")
        corrupt.writeText("not an image")
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeScreen(
                    onNavigate = {},
                    state = WardrobeUiState.Content(
                        listOf(
                            WardrobeEntry(
                                id = "real-coat", name = "我的大衣",
                                colorName = "驼色", category = Category.OUTERWEAR,
                                kind = GarmentKind.COAT, photoHash = "hash-corrupt",
                            ),
                        ),
                    ),
                    photoFileFor = { corrupt },
                )
            }
        }
        composeRule.onNodeWithContentDescription("我的大衣，驼色").assertExists()
        composeRule.waitForIdle()
        assertTrue(
            composeRule.onAllNodesWithContentDescription("我的大衣的照片")
                .fetchSemanticsNodes().isEmpty(),
        )
        corrupt.delete()
    }

    @Test
    fun failedDeleteBarKeepsEntryAndOffersRetry() {
        var retries = 0
        var dismissed = 0
        val entry = WardrobeEntry(
            id = "real-coat", name = "我的大衣", colorName = "驼色",
            category = Category.OUTERWEAR, kind = GarmentKind.COAT,
            photoHash = "hash-coat",
        )
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeScreen(
                    onNavigate = {},
                    state = WardrobeUiState.Content(listOf(entry)),
                    deleteState = WardrobeDeleteState.Failed(
                        id = "real-coat", name = "我的大衣",
                        operation = WardrobeDeleteOperation.DELETE,
                        message = "没能删除「我的大衣」，衣服还在衣橱里",
                    ),
                    onDeleteRequested = { retries++ },
                    onDismissDeleteNotice = { dismissed++ },
                )
            }
        }
        // 删除失败条目保留，提示可重试也可关闭，不报已删除。
        composeRule.onNodeWithContentDescription("我的大衣，驼色").assertExists()
        composeRule.onNodeWithText("没能删除「我的大衣」，衣服还在衣橱里").assertExists()
        composeRule.onNodeWithContentDescription("重试删除操作").performClick()
        assertEquals(1, retries)
        composeRule.onNodeWithContentDescription("关闭删除提示").performClick()
        assertEquals(1, dismissed)
    }
}
