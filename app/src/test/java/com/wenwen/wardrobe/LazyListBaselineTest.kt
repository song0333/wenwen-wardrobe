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
            "wardrobe/WardrobeScreen.kt" to listOf(
                // Issue #522 双列瀑布流，稳定 key 口径不变。
                "LazyVerticalStaggeredGrid", "\"wardrobe:item:${'$'}{it.id}\"",
                "WenwenLazyContentType.ITEM_CARD", "\"wardrobe:loading\"",
                "\"wardrobe:skeleton:${'$'}index\"",
            ),
            "flowselector/ItemSelectorScreen.kt" to listOf(
                "LazyVerticalGrid", "\"item-selector:item:${'$'}{it.id}\"",
                "WenwenLazyContentType.ITEM_CARD", "\"item-selector:footer\"",
            ),
            "flowselector/LockDrawerScreen.kt" to listOf(
                "LazyColumn", "key = { it.id }", "\"lock-drawer:item-row\"",
            ),
            "tagparams/TagParamsComponents.kt" to listOf(
                "LazyColumn", "\"tag-params:option:${'$'}{it.key}\"",
                "\"tag-params:sub:${'$'}{it.name}\"", "\"tag-params:unset\"",
                "WenwenLazyContentType.HEADER",
            ),
            "detail/ItemDetailScreen.kt" to listOf("WenwenLazyContentType.PHOTO_CELL"),
            "flowedit/EditItemScreen.kt" to listOf(
                "WenwenLazyContentType.PHOTO_CELL", "\"edit-item:add-photo-cell\"",
            ),
            "tryon/TryOnScreen.kt" to listOf(
                "tryOnItemKeys(items)", "WenwenLazyContentType.ITEM_CARD",
            ),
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
        // 心动搭配是无界整套集合，走双列瀑布流稳定业务 key（Issue #523）。
        val wired = mapOf(
            "myoutfits/MyOutfitsScreen.kt" to listOf(
                "LazyVerticalStaggeredGrid", "StaggeredGridCells.Fixed(2)",
                "\"outfit:${'$'}{segment.name}:${'$'}{it.id}\"",
            ),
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

    @Test fun everyLazyEmissionDeclaresKeyAndContentType() {
        // Issue #385 全仓盘点门禁：每个 Lazy 发射点（items/itemsIndexed/item）
        // 的参数块里必须同时出现 key 与 contentType；封装 WenwenLazyColumn
        // 的透传行同样满足。新增发射点漏写任一项，这里先红，
        // 同步更新 docs/issue-385-audit.md 清单后才许过。
        val root = uiSourceRoot()
        val emission = Regex("""(?m)^\s*(items|itemsIndexed|item)\s*\(""")
        val offenders = mutableListOf<String>()
        root.walkTopDown().filter { it.extension == "kt" }.forEach { file ->
            val source = file.readText()
            emission.findAll(source).forEach { match ->
                // 参数块取发射调用的括号配平范围，跳过字符串字面量，
                // 长参数块不漏检、尾随 lambda 里的 key 字样不误判。
                val block = emissionBlock(source, match.range.first)
                if ("key" !in block || "contentType" !in block) {
                    val line = source.substring(0, match.range.first).count { it == '\n' } + 1
                    offenders += "${file.name}:$line ${match.value.trim()}"
                }
            }
            // 业务列表不许用排序后下标兜底身份（骨架固定槽位除外，
            // 其 key 带 wardrobe:skeleton 前缀加槽位号并在审计表登记）。
            assertTrue(
                "${file.name} 不许下标回退式 key",
                "cell-" !in source,
            )
        }
        assertTrue("Lazy 发射点缺 key/contentType：$offenders", offenders.isEmpty())
    }

    /** 取发射调用从名称到配平右括号的参数块文本。 */
    private fun emissionBlock(source: String, start: Int): String {
        var depth = 0
        var inString = false
        var i = start
        while (i < source.length) {
            val c = source[i]
            when {
                inString -> if (c == '"' && source[i - 1] != '\\') inString = false
                c == '"' -> inString = true
                c == '(' -> depth++
                c == ')' -> {
                    depth--
                    if (depth == 0) return source.substring(start, i + 1)
                }
            }
            i++
        }
        return source.substring(start)
    }

    @Test fun shortFormScreensEvaluatedNotForcedLazy() {
        val root = uiSourceRoot()
        // 192b 逐页评估不强改：洗牌/试穿/搭配是单套五件固定结构，待确认总览已在 234 接懒列，
        // 无无界集合，强改 Lazy 只增嵌套滚动与状态风险，理由见 docs/LAZY-LIST-BASELINE.md。
        val evaluated = listOf(
            "shuffle/ShuffleScreen.kt",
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
