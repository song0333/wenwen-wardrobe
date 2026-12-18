package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.navigation.WenwenNavigator
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationTest {

    @Test fun twentyNineRoutesAndThreeTabs() {
        assertEquals(29, WenwenRoute.entries.size)
        assertEquals(
            listOf(WenwenRoute.Today, WenwenRoute.Wardrobe, WenwenRoute.Match),
            WenwenRoute.tabs,
        )
    }

    @Test fun bottomBarRules() {
        // 只有三 Tab 带底栏；录入、周计划是二级页，设计图无底栏（Issue #69/#70 开工先修旧口径）
        listOf(
            WenwenRoute.Today, WenwenRoute.Wardrobe, WenwenRoute.Match,
        ).forEach { assertTrue("$it 应带底栏", it.showsBottomBar) }
        listOf(
            WenwenRoute.Import, WenwenRoute.WeekPlan,
            WenwenRoute.ItemDetail, WenwenRoute.Settings, WenwenRoute.TryOn, WenwenRoute.Shuffle,
            WenwenRoute.Favorites, WenwenRoute.SizeAdvice, WenwenRoute.Share,
            WenwenRoute.Style, WenwenRoute.Stats, WenwenRoute.Likes,
            WenwenRoute.CaptureFlow, WenwenRoute.PendingConfirm,
            WenwenRoute.ItemSelector, WenwenRoute.LockDrawer,
            WenwenRoute.EditItem, WenwenRoute.Finalize, WenwenRoute.InvalidOutfit,
            WenwenRoute.ReminderSettings, WenwenRoute.UpdateSettings,
            WenwenRoute.AboutSettings, WenwenRoute.BackupSettings,
            WenwenRoute.ThemeSettings, WenwenRoute.NotificationSettings,
            WenwenRoute.PrivacySettings,
        ).forEach { assertFalse("$it 不应带底栏", it.showsBottomBar) }
    }

    @Test fun secondaryPagePushAndBack() {
        val navigator = WenwenNavigator()
        assertEquals(WenwenRoute.Today, navigator.current)
        navigator.navigate(WenwenRoute.WeekPlan)
        assertEquals(WenwenRoute.WeekPlan, navigator.current)
        assertEquals(WenwenRoute.Today, navigator.currentTab)
        assertTrue(navigator.canGoBack)
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.Today, navigator.current)
        // 根页再返回交给系统退出
        assertFalse(navigator.goBack())
    }

    @Test fun tabSwitchClearsSecondaryPages() {
        val navigator = WenwenNavigator()
        navigator.navigate(WenwenRoute.ItemDetail)
        navigator.navigate(WenwenRoute.Share)
        navigator.selectTab(WenwenRoute.Wardrobe)
        assertEquals(WenwenRoute.Wardrobe, navigator.current)
        assertFalse(navigator.canGoBack)
        // 用 navigate 跳 Tab 同样回根页
        navigator.navigate(WenwenRoute.Settings)
        navigator.navigate(WenwenRoute.Match)
        assertEquals(WenwenRoute.Match, navigator.current)
        assertFalse(navigator.canGoBack)
    }

    @Test fun duplicateNavigationDoesNotStack() {
        val navigator = WenwenNavigator()
        navigator.navigate(WenwenRoute.Settings)
        navigator.navigate(WenwenRoute.Settings)
        assertTrue(navigator.goBack())
        assertEquals(WenwenRoute.Today, navigator.current)
    }

    @Test fun settingsDetailPushAndBack() {
        val navigator = WenwenNavigator()
        navigator.selectTab(WenwenRoute.Wardrobe)
        navigator.navigate(WenwenRoute.Settings)
        listOf(
            WenwenRoute.ReminderSettings, WenwenRoute.UpdateSettings,
            WenwenRoute.AboutSettings, WenwenRoute.BackupSettings,
            WenwenRoute.ThemeSettings, WenwenRoute.NotificationSettings,
            WenwenRoute.PrivacySettings,
        ).forEach { route ->
            navigator.navigate(route)
            assertEquals(route, navigator.current)
            assertEquals(WenwenRoute.Wardrobe, navigator.currentTab)
            assertTrue(navigator.goBack())
            assertEquals(WenwenRoute.Settings, navigator.current)
        }
    }

    // ------------------------------------------------------------------
    // 可达性防再断门禁（Issue #126 线C）
    //
    // 静态扫描 main 源码（去注释、去字符串、剔除 @Preview 函数体）：
    // 1. 每条路由至少一条真实入边：屏幕/宿主的 navigate/onNavigate/
    //    selectTab(WenwenRoute.X) 字面调用；底部三 Tab 是根，不要求普通入边。
    // 2. 宿主分发覆盖全部路由（route == WenwenRoute.X），else 分支不可达。
    // 3. 禁空点击：clickable{}/combinedClickable{}/onClick={}/onClick={Unit}/
    //    onClick=null。合理例外进白名单并登记文件、理由与确切数量（当前仅共享组件展示页 6 处）。
    // 4. entriesOf 入口表已删除，禁止复活第二份入口表。
    //
    // 已知局限：这是静态入边检查，不是运行时导航图遍历。变量传路由
    // （onNavigate(it) 转发）不产生字面入边，靠来源屏的字面调用计边；
    // 死代码里的字面调用也可能计边。新增间接传路由方式时须同步扩扫描
    // 规则，不许靠豁免绕过；真实可达性靠页面交互测试与真机抽检补。
    // ------------------------------------------------------------------

    /** 临时豁免：路由 -> 理由。豁免项必须确实零入边，入边接通后本测试变红逼删豁免。 */
    private val pendingInboundExemptions: Map<WenwenRoute, String> = mapOf(
        // 22 失效搭配入口由线B修复（Issue #126），合入后删本行启用全量门禁。
        WenwenRoute.InvalidOutfit to "线B待合入：22 失效搭配真实入口（Issue #126）",
    )

    /**
     * 空点击白名单：相对路径 -> (理由, 允许数量)。
     * 数量必须与实际命中相等，多一个少一个都变红，防止白名单掩盖新空点击。
     */
    private val emptyClickWhitelist: Map<String, Pair<String, Int>> = mapOf(
        // SharedComponentsShowcase 只给 Preview 与截图测试，不进正式导航；
        // 展示用胶囊与按钮无真实动作。改此文件会动今日页截图指纹，故登记不改。
        "ui/components/SharedComponents.kt" to
            ("共享组件展示页不进正式导航（Issue #126 线C 登记）" to 6),
    )

    private fun mainSourceRoot(): File {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        repeat(5) {
            val fromRoot = File(dir, "app/src/main/java/com/wenwen/wardrobe")
            if (fromRoot.isDirectory) return fromRoot
            val fromModule = File(dir, "src/main/java/com/wenwen/wardrobe")
            if (fromModule.isDirectory) return fromModule
            dir = dir?.parentFile
        }
        error("找不到 main 源码目录，user.dir=${System.getProperty("user.dir")}")
    }

    private fun mainSources(): List<Pair<String, String>> {
        val root = mainSourceRoot()
        return root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .map { it.relativeTo(root).path to stripCommentsAndStrings(it.readText()) }
            .toList()
    }

    /** 去块注释、行注释与字符串字面量，保留换行以便定位行号。 */
    private fun stripCommentsAndStrings(source: String): String {
        val out = StringBuilder(source.length)
        var i = 0
        while (i < source.length) {
            when {
                source.startsWith("/*", i) -> {
                    var depth = 1
                    i += 2
                    while (i < source.length && depth > 0) {
                        if (source.startsWith("/*", i)) { depth++; i += 2 }
                        else if (source.startsWith("*/", i)) { depth--; i += 2 }
                        else { if (source[i] == '\n') out.append('\n'); i++ }
                    }
                    out.append(' ')
                }
                source.startsWith("//", i) -> {
                    while (i < source.length && source[i] != '\n') i++
                }
                source.startsWith("\"\"\"", i) -> {
                    i += 3
                    while (i < source.length && !source.startsWith("\"\"\"", i)) {
                        if (source[i] == '\n') out.append('\n')
                        i++
                    }
                    i = minOf(i + 3, source.length)
                    out.append("\"\"")
                }
                source[i] == '"' -> {
                    i++
                    while (i < source.length && source[i] != '"' && source[i] != '\n') {
                        if (source[i] == '\\') i++
                        i++
                    }
                    i = minOf(i + 1, source.length)
                    out.append("\"\"")
                }
                source[i] == '\'' -> {
                    i++
                    while (i < source.length && source[i] != '\'' && source[i] != '\n') {
                        if (source[i] == '\\') i++
                        i++
                    }
                    i = minOf(i + 1, source.length)
                    out.append("' '")
                }
                else -> { out.append(source[i]); i++ }
            }
        }
        return out.toString()
    }

    /** 剔除 @Preview 函数体：Preview 里的空回调不进生产，不算空点击。 */
    private fun stripPreviewFunctions(source: String): String {
        var result = source
        while (true) {
            val at = result.indexOf("@Preview")
            if (at < 0) return result
            val funAt = result.indexOf("fun ", at)
            if (funAt < 0) return result
            var paren = 0
            var i = funAt
            var bodyStart = -1
            while (i < result.length) {
                when (result[i]) {
                    '(' -> paren++
                    ')' -> paren--
                    '{' -> if (paren == 0) { bodyStart = i; break }
                }
                i++
            }
            if (bodyStart < 0) return result
            var depth = 0
            var j = bodyStart
            while (j < result.length) {
                when (result[j]) {
                    '{' -> depth++
                    '}' -> { depth--; if (depth == 0) break }
                }
                j++
            }
            val end = minOf(j + 1, result.length)
            result = result.substring(0, at) +
                result.substring(at, end).map { if (it == '\n') '\n' else ' ' }.joinToString("") +
                result.substring(end)
        }
    }

    @Test fun everyRouteHasRealInboundEdge() {
        val edgePattern = Regex("""(?:onNavigate|navigate|selectTab)\s*\(\s*WenwenRoute\.(\w+)""")
        val inbound = mutableMapOf<WenwenRoute, MutableList<String>>()
        mainSources().forEach { (path, source) ->
            edgePattern.findAll(stripPreviewFunctions(source)).forEach { match ->
                val route = WenwenRoute.valueOf(match.groupValues[1])
                inbound.getOrPut(route) { mutableListOf() }.add(path)
            }
        }
        val problems = mutableListOf<String>()
        WenwenRoute.entries.forEach { route ->
            val edges = inbound[route].orEmpty()
            when {
                route in WenwenRoute.tabs -> Unit // 三 Tab 是根，底栏直达
                route in pendingInboundExemptions -> {
                    if (edges.isNotEmpty()) {
                        problems += "$route 豁免已过期（已有入边 $edges），" +
                            "删 pendingInboundExemptions 中该行启用全量门禁"
                    }
                }
                edges.isEmpty() -> problems += "$route（${route.title}）零入边，无真实入口"
            }
        }
        assertTrue("可达性门禁失败：\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    @Test fun hostDispatchCoversEveryRoute() {
        val host = mainSources().first { it.first.endsWith("navigation/WenwenApp.kt") }.second
        val dispatched = Regex("""route == WenwenRoute\.(\w+)""")
            .findAll(host).map { WenwenRoute.valueOf(it.groupValues[1]) }.toSet()
        assertEquals(
            "宿主分发未覆盖全部路由，缺失：${WenwenRoute.entries.toSet() - dispatched}",
            WenwenRoute.entries.toSet(),
            dispatched,
        )
    }

    @Test fun noEntriesOfSecondSourceOfTruth() {
        val offenders = mainSources()
            .filter { (_, source) -> "entriesOf" in source }
            .map { it.first }
        assertTrue("entriesOf 入口表不许复活，真实入口以导航调用为准：$offenders", offenders.isEmpty())
    }

    @Test fun noEmptyClickHandlers() {
        val patterns = listOf(
            Regex("""\.clickable\s*(\([^()]*\))?\s*\{\s*(Unit\s*)?\}"""),
            Regex("""\.combinedClickable\s*(\([^()]*\))?\s*\{\s*(Unit\s*)?\}"""),
            Regex("""\bonClick\s*=\s*\{\s*(Unit\s*)?\}"""),
            Regex("""\bonClick\s*=\s*null\b"""),
        )
        val problems = mutableListOf<String>()
        val whitelistHits = mutableMapOf<String, Int>()
        mainSources().forEach { (path, source) ->
            val scanned = stripPreviewFunctions(source)
            patterns.forEach { pattern ->
                pattern.findAll(scanned).forEach { match ->
                    if (path in emptyClickWhitelist) {
                        whitelistHits[path] = (whitelistHits[path] ?: 0) + 1
                    } else {
                        val line = scanned.substring(0, match.range.first).count { it == '\n' } + 1
                        problems += "$path:$line 空点击 ${match.value.trim()}"
                    }
                }
            }
        }
        emptyClickWhitelist.forEach { (path, allowed) ->
            val actual = whitelistHits[path] ?: 0
            if (actual != allowed.second) {
                problems += "$path 白名单登记 ${allowed.second} 处、实际 $actual 处" +
                    "（${allowed.first}），请核对后更新登记或修掉空点击"
            }
        }
        assertTrue(
            "空点击门禁失败（接真实功能或删可点样式，例外进白名单登记理由）：\n" +
                problems.joinToString("\n"),
            problems.isEmpty(),
        )
    }
}
