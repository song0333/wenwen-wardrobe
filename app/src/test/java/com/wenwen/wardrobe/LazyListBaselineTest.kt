package com.wenwen.wardrobe

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.ui.lazy.WenwenLazyColumn
import com.wenwen.wardrobe.ui.lazy.WenwenLazyContentType
import com.wenwen.wardrobe.ui.lazy.wenwenLazyBottomPadding
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Issue #192a Lazy 基础门禁：通用懒列只组合可见项、稳定 key 增删不串位、
 * 底部留白令牌口径；源码审计锁住已 Lazy 页的稳定 key 与待接线清单，
 * 192b 接线时同步更新清单，不许页面悄悄退回全量组合。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class LazyListBaselineTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun bottomPaddingMatchesToken() {
        assertEquals(92.dp, WenwenTokens.BottomBar.contentBottomPadding)
        assertEquals(
            WenwenTokens.BottomBar.contentBottomPadding,
            wenwenLazyBottomPadding().calculateBottomPadding(),
        )
    }

    @Test fun onlyVisibleItemsCompose() {
        val composed = mutableSetOf<Int>()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WenwenLazyColumn(
                    items = (1..100).toList(),
                    key = { it },
                    contentType = { WenwenLazyContentType.OUTFIT_CARD },
                ) { id ->
                    composed += id
                    Box(Modifier.fillMaxWidth().height(120.dp)) { Text("套 $id") }
                }
            }
        }
        composeRule.waitForIdle()
        assertTrue("首屏不应全量组合 100 项，实际 ${composed.size}", composed.size < 30)
        assertTrue("首项应已组合", 1 in composed)
        assertTrue("末项不应首屏组合", 100 !in composed)
    }

    @Test fun stableKeyKeepsIdentityAfterRemoval() {
        val ids = mutableStateListOf(1, 2, 3, 4, 5)
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WenwenLazyColumn(
                    items = ids.toList(),
                    key = { it },
                    contentType = { WenwenLazyContentType.ITEM_CARD },
                ) { id ->
                    // 状态只在首组合时按业务 id 初始化；key 串位时标记会跟错行。
                    var marker by remember { mutableStateOf(id) }
                    Box(Modifier.fillMaxWidth().height(80.dp)) { Text("件 $id 标记 $marker") }
                }
            }
        }
        composeRule.waitForIdle()
        ids.remove(2)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("件 3 标记 3").assertExists()
        composeRule.onNodeWithText("件 2 标记 2").assertDoesNotExist()
        // 重排后状态仍跟随业务 key，不跟随下标位置。
        ids.reverse()
        composeRule.waitForIdle()
        for (id in listOf(1, 3, 4, 5)) {
            composeRule.onNodeWithText("件 $id 标记 $id").assertExists()
        }
    }

    private fun uiSourceRoot(): File {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        repeat(5) {
            val fromRoot = File(dir, "app/src/main/java/com/wenwen/wardrobe/ui")
            if (fromRoot.isDirectory) return fromRoot
            val fromModule = File(dir, "src/main/java/com/wenwen/wardrobe/ui")
            if (fromModule.isDirectory) return fromModule
            dir = dir?.parentFile
        }
        error("找不到 ui 源码目录，user.dir=${System.getProperty("user.dir")}")
    }

    @Test fun alreadyLazyScreensKeepStableKeys() {
        val root = uiSourceRoot()
        val expectations = mapOf(
            "wardrobe/WardrobeScreen.kt" to listOf("LazyVerticalGrid", "key = { it.id }"),
            "flowselector/ItemSelectorScreen.kt" to listOf("LazyVerticalGrid", "key = { it.id }"),
            "flowselector/LockDrawerScreen.kt" to listOf("LazyColumn", "key = { it.id }"),
            "tagparams/TagParamsComponents.kt" to listOf("LazyColumn", "key = { it.key }", "key = { it.name }"),
        )
        for ((rel, needles) in expectations) {
            val source = File(root, rel).readText()
            for (needle in needles) {
                assertTrue("$rel 缺 $needle，Lazy 稳定 key 不许退回", needle in source)
            }
        }
    }

    @Test fun wiredCollectionScreensUseLazyColumn() {
        val root = uiSourceRoot()
        // 192b 已接线：收藏、喜欢是无界整套集合，走 WenwenLazyColumn 稳定业务 key。
        val wired = mapOf(
            "favorites/FavoritesScreen.kt" to listOf("WenwenLazyColumn", "key = { \"outfit:\${it.id}\" }", "\"header:favorites\""),
            "likes/LikesScreen.kt" to listOf("WenwenLazyColumn", "key = { \"outfit:\${it.outfitId}\" }", "\"header:likes\""),
            // 234 待确认总览是无界队列，走 WenwenLazyColumn 稳定业务 key。
            "flowimport/PendingConfirmScreen.kt" to listOf("WenwenLazyColumn", "WenwenLazyContentType.PENDING_ROW"),
        )
        for ((rel, needles) in wired) {
            val source = File(root, rel).readText()
            for (needle in needles) {
                assertTrue("$rel 缺 $needle，192b 接线不许退回全量组合", needle in source)
            }
            if (!rel.contains("PendingConfirm")) {
                assertTrue("$rel 不应再 verticalScroll 全量组合", "verticalScroll" !in source)
            }
        }
    }

    @Test fun shortFormScreensEvaluatedNotForcedLazy() {
        val root = uiSourceRoot()
        // 192b 逐页评估不强改：洗牌/试穿/搭配是单套五件固定结构，待确认总览已在 234 接懒列，
        // 无无界集合，强改 Lazy 只增嵌套滚动与状态风险，理由见 docs/LAZY-LIST-BASELINE.md。
        val evaluated = listOf(
            "shuffle/ShuffleScreen.kt",
            "tryon/TryOnScreen.kt",
            "match/MatchScreen.kt",
        )
        for (rel in evaluated) {
            val source = File(root, rel).readText()
            assertTrue(
                "$rel 结构变化，请重新评估 Lazy 并同步基线文档",
                "verticalScroll(rememberScrollState())" in source &&
                    "WenwenLazyColumn" !in source,
            )
        }
    }
}
