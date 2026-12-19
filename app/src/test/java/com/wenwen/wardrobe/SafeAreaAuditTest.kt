package com.wenwen.wardrobe

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 全页安全区门禁（Issue #139 搭配页、#142 试穿页真机反馈）：
 * 沉浸铺满后每页根容器必须避开状态栏，底部留白必须叠加导航栏高度。
 * 新增页面时把页面文件登记到下表；走共享容器（FlowEditCommon 等）的
 * 登记共享文件。漏登记或漏 insets 本测试变红，不靠真机截图才发现。
 */
class SafeAreaAuditTest {

    /** 页面 -> 承担安全区的文件（相对 ui/）。 */
    private val pageSafeAreaFiles = mapOf(
        "01 今日" to "today/TodayScreen.kt",
        "02 衣橱" to "wardrobe/WardrobeScreen.kt",
        "03 搭配" to "match/MatchScreen.kt",
        "04 虚拟试穿" to "tryon/TryOnScreen.kt",
        "05 洗牌" to "shuffle/ShuffleScreen.kt",
        "06 录入" to "imports/ImportScreen.kt",
        "08 单品详情" to "detail/ItemDetailScreen.kt",
        "09 设置" to "settings/SettingsScreen.kt",
        "10 收藏" to "favorites/FavoritesScreen.kt",
        "13 我的风格" to "style/StyleScreen.kt",
        "15 喜欢" to "likes/LikesScreen.kt",
        "16 连拍录入" to "flowimport/CaptureFlowScreen.kt",
        "17 待确认" to "flowimport/PendingConfirmScreen.kt",
        "18 单品选择器" to "flowselector/ItemSelectorScreen.kt",
        "19 锁定抽屉" to "flowselector/LockDrawerScreen.kt",
        "20 编辑/21 定版" to "flowedit/FlowEditCommon.kt",
        "23-29 设置二级" to "settingsdetail/SettingsDetailCommon.kt",
    )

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

    @Test fun everyPageRespectsSafeAreaInsets() {
        val root = uiSourceRoot()
        val failures = mutableListOf<String>()
        for ((page, rel) in pageSafeAreaFiles) {
            val file = File(root, rel)
            if (!file.isFile) {
                failures += "$page 登记文件不存在：$rel"
                continue
            }
            // 去掉行注释，注释里写了词串不算数；必须真作用到 modifier 上
            val source = file.readLines()
                .joinToString("\n") { it.substringBefore("//") }
            val topApplied = ".windowInsetsPadding(" in source ||
                Regex("""\.padding\(\s*WindowInsets\.safeDrawing""").containsMatchIn(source)
            if (!topApplied || "WindowInsetsSides.Top" !in source) {
                failures += "$page 缺顶部 safeDrawing 避让：$rel"
            }
            val bottomApplied = Regex("""navigationBarBottom\s*\+""").containsMatchIn(source) ||
                Regex("""\+\s*WindowInsets\.navigationBars""").containsMatchIn(source)
            if (!bottomApplied) {
                failures += "$page 底部留白未叠加 navigationBars 高度：$rel"
            }
        }
        assertTrue("安全区审计未通过：\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}
