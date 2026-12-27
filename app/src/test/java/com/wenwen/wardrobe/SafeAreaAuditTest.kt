package com.wenwen.wardrobe

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 全页安全区门禁（Issue #139 搭配页、#142 试穿页真机反馈）：
 * 沉浸铺满后每页根容器必须避开状态栏，底部留白必须叠加导航栏高度。
 * 新增页面时把页面文件登记到下表；走共享容器（FlowEditCommon 等）的
 * 登记共享文件。漏登记或漏 insets 本测试变红，不靠真机截图才发现。
 *
 * 输入页键盘避让（Issue #193）：带文本输入的页面必须走共享
 * wenwenScrollableContent / wenwenBottomContentPadding，底部 inset
 * 只在共享件里算一次；登记文件里禁手写 imePadding、
 * navigationBarsPadding 或手算 navigationBars 高度，防双算。
 * ModalBottomSheet 内的搜索框走 Material3 sheet 自带 inset，
 * 登记为例外且禁再叠手写避让。新增输入框文件未登记同样变红。
 */
class SafeAreaAuditTest {

    /** 页面 -> 承担安全区的文件（相对 ui/）。 */
    private val pageSafeAreaFiles = mapOf(
        "01 今日" to "shuffle/ShuffleScreen.kt", // 今日只洗牌（Issue #521），安全区由洗牌页承担
        "02 衣橱" to "wardrobe/WardrobeScreen.kt",
        "03 搭配" to "match/MatchScreen.kt",
        "04 虚拟试穿" to "tryon/TryOnScreen.kt",
        "05 洗牌" to "shuffle/ShuffleScreen.kt",
        "06 录入" to "imports/ImportScreen.kt",
        "08 单品详情" to "detail/ItemDetailScreen.kt",
        "09 设置" to "settings/SettingsScreen.kt",
        "10/15 我的搭配" to "myoutfits/MyOutfitsScreen.kt",
        "13 我的风格" to "style/StyleScreen.kt",
        "16 连拍录入" to "flowimport/CaptureFlowScreen.kt",
        "17 待确认" to "flowimport/PendingConfirmScreen.kt",
        "18 单品选择器" to "flowselector/ItemSelectorScreen.kt",
        "20 编辑/21 定版" to "flowedit/FlowEditCommon.kt",
        "23-29 设置二级" to "settingsdetail/SettingsDetailCommon.kt",
    )

    /** 输入页 -> 承担键盘/底部避让的文件（相对 ui/）。 */
    private val inputPageFiles = mapOf(
        "20 编辑（页壳）" to "flowedit/FlowEditCommon.kt",
        "17 待确认" to "flowimport/PendingConfirmScreen.kt",
        "18 单品选择器" to "flowselector/ItemSelectorScreen.kt",
        "02 衣橱搜索" to "wardrobe/WardrobeScreen.kt",
        "23-29 设置二级（页壳）" to "settingsdetail/SettingsDetailCommon.kt",
    )

    /** 带文本输入框的文件 -> 覆盖它的避让登记文件（相对 ui/）。 */
    private val textFieldCoverFiles = mapOf(
        "flowedit/EditItemScreen.kt" to "flowedit/FlowEditCommon.kt",
        "flowimport/PendingConfirmScreen.kt" to "flowimport/PendingConfirmScreen.kt",
        "flowselector/ItemSelectorScreen.kt" to "flowselector/ItemSelectorScreen.kt",
        "wardrobe/WardrobeScreen.kt" to "wardrobe/WardrobeScreen.kt",
        "settingsdetail/ReminderUpdateAboutScreens.kt" to
            "settingsdetail/SettingsDetailCommon.kt",
        // 底部弹层例外：Material3 ModalBottomSheet 自带 inset 管理
        "tagparams/TagParamsComponents.kt" to "tagparams/TagParamsComponents.kt",
        // 队列配置弹窗由 29 隐私页脚手架承载，键盘避让走 SettingsDetailCommon
        "tryon/TryOnSemiAutoUi.kt" to "settingsdetail/SettingsDetailCommon.kt",
        // 输码弹窗同由 29 隐私页脚手架承载（Issue #645 片 2）
        "tryon/TryOnConfigImportUi.kt" to "settingsdetail/SettingsDetailCommon.kt",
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
            val source = codeOnly(file)
            val topApplied = ".windowInsetsPadding(" in source ||
                Regex("""\.padding\(\s*WindowInsets\.safeDrawing""").containsMatchIn(source)
            if (!topApplied || "WindowInsetsSides.Top" !in source) {
                failures += "$page 缺顶部 safeDrawing 避让：$rel"
            }
            val bottomApplied = Regex("""navigationBarBottom\s*\+""").containsMatchIn(source) ||
                Regex("""\+\s*WindowInsets\.navigationBars""").containsMatchIn(source) ||
                "wenwenScrollableContent(" in source ||
                "wenwenBottomContentPadding(" in source
            if (!bottomApplied) {
                failures += "$page 底部留白未叠加 navigationBars 高度：$rel"
            }
        }
        assertTrue("安全区审计未通过：\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    /**
     * 去掉块注释、行注释与字符串字面量，注释或字符串里的词串不算数。
     * 状态机扫描，避免字符串里的斜杠星号被误判为块注释起点。
     */
    private fun codeOnly(file: File): String {
        val text = file.readText()
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            when {
                text.startsWith("//", i) -> {
                    while (i < text.length && text[i] != '\n') i++
                }
                text.startsWith("/*", i) -> {
                    var depth = 1
                    i += 2
                    while (i < text.length && depth > 0) {
                        when {
                            text.startsWith("/*", i) -> { depth++; i += 2 }
                            text.startsWith("*/", i) -> { depth--; i += 2 }
                            else -> i++
                        }
                    }
                    out.append(' ')
                }
                text.startsWith("\"\"\"", i) -> {
                    val end = text.indexOf("\"\"\"", i + 3)
                    i = if (end < 0) text.length else end + 3
                    out.append("\"\"")
                }
                text[i] == '"' -> {
                    i++
                    while (i < text.length && text[i] != '"' && text[i] != '\n') {
                        if (text[i] == '\\') i++
                        i++
                    }
                    if (i < text.length && text[i] == '"') i++
                    out.append("\"\"")
                }
                text[i] == '\'' -> {
                    i++
                    while (i < text.length && text[i] != '\'' && text[i] != '\n') {
                        if (text[i] == '\\') i++
                        i++
                    }
                    if (i < text.length && text[i] == '\'') i++
                    out.append("''")
                }
                else -> {
                    out.append(text[i])
                    i++
                }
            }
        }
        return out.toString()
    }

    @Test fun inputPagesUseSharedImeModifierOnly() {
        val root = uiSourceRoot()
        val failures = mutableListOf<String>()
        val handWritten = listOf(
            "imePadding(",
            "navigationBarsPadding(",
            "WindowInsets.ime",
            "navigationBarBottom",
            "WindowInsets.navigationBars",
        )
        for ((page, rel) in inputPageFiles) {
            val file = File(root, rel)
            if (!file.isFile) {
                failures += "$page 登记文件不存在：$rel"
                continue
            }
            val source = codeOnly(file)
            if ("wenwenScrollableContent(" !in source &&
                "wenwenBottomContentPadding(" !in source
            ) {
                failures += "$page 未用统一键盘避让 Modifier：$rel"
            }
            for (token in handWritten) {
                if (token in source) {
                    failures += "$page 手写底部 inset（$token），须走统一 Modifier：$rel"
                }
            }
        }
        // 共享件本体：唯一允许读 ime/navigationBars 并消费 inset 的地方
        val shared = File(root, "layout/WenwenInsets.kt")
        val sharedSource = if (shared.isFile) codeOnly(shared) else ""
        for (token in listOf(
            "fun Modifier.wenwenScrollableContent(",
            "fun wenwenBottomInsetDp(",
            "WindowInsets.ime",
            "WindowInsets.navigationBars",
            "consumeWindowInsets(",
        )) {
            if (token !in sharedSource) {
                failures += "共享件缺 $token：layout/WenwenInsets.kt"
            }
        }
        // 弹层例外：只许 sheet 自带 inset，禁叠手写避让防双算
        val sheet = File(root, "tagparams/TagParamsComponents.kt")
        val sheetSource = if (sheet.isFile) codeOnly(sheet) else ""
        if ("ModalBottomSheet(" !in sheetSource) {
            failures += "标签弹层例外登记失效，未找到 ModalBottomSheet"
        }
        for (token in listOf("imePadding(", "navigationBarsPadding(", "wenwenScrollableContent(")) {
            if (token in sheetSource) {
                failures += "标签弹层叠加手写避让（$token），与 sheet 自带 inset 双算"
            }
        }
        assertTrue("输入页键盘避让审计未通过：\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun everyTextFieldFileIsRegistered() {
        val root = uiSourceRoot()
        val failures = mutableListOf<String>()
        val found = mutableSetOf<String>()
        root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val source = codeOnly(file)
                val hasTextField = listOf(
                    "BasicTextField(", "OutlinedTextField(", "TextField(",
                ).any { it in source }
                if (hasTextField) {
                    found += file.relativeTo(root).path.replace(File.separatorChar, '/')
                }
            }
        for (rel in found) {
            if (rel !in textFieldCoverFiles) {
                failures += "新增输入框文件未登记键盘避让覆盖：$rel"
            }
        }
        for (rel in textFieldCoverFiles.keys) {
            if (rel !in found) {
                failures += "输入框登记已失效（文件无输入框或已删除）：$rel"
            }
        }
        assertTrue("输入框登记审计未通过：\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}
