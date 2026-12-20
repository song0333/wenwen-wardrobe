package com.wenwen.wardrobe

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 全生产页面演示隔离回归（Issue #170，父 #158）。
 *
 * 演示数据只许出现在显式演示会话、Preview、截图与界面测试；
 * 生产页面默认参数不许是演示状态，isDemo 默认不许为 true。
 * 今日真实单品不足时回退演示 10 套带演示标记是定版规则，
 * 由宿主显式传状态与标记，不靠页面默认值。
 */
class ProductionDemoIsolationTest {

    private fun sourceRoot(): File {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        repeat(5) {
            val fromRoot = File(dir, "app/src/main/java/com/wenwen/wardrobe")
            if (fromRoot.isDirectory) return fromRoot
            val fromModule = File(dir, "src/main/java/com/wenwen/wardrobe")
            if (fromModule.isDirectory) return fromModule
            dir = dir?.parentFile
        }
        error("找不到源码目录，user.dir=${System.getProperty("user.dir")}")
    }

    private fun testRoot(): File {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        repeat(5) {
            val fromRoot = File(dir, "app/src/test/java/com/wenwen/wardrobe")
            if (fromRoot.isDirectory) return fromRoot
            val fromModule = File(dir, "src/test/java/com/wenwen/wardrobe")
            if (fromModule.isDirectory) return fromModule
            dir = dir?.parentFile
        }
        error("找不到测试源码目录，user.dir=${System.getProperty("user.dir")}")
    }

    @Test fun noProductionDefaultParameterIsDemo() {
        val offenders = mutableListOf<String>()
        sourceRoot().walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                file.readLines().forEachIndexed { index, line ->
                    val trimmed = line.trim()
                    val isDefaultParam = Regex(
                        """^(initialState|state|todayState|isDemo)\s*:[^=]+=""",
                    ).containsMatchIn(trimmed)
                    if (isDefaultParam &&
                        (Regex("""\bdemo[A-Z]""").containsMatchIn(trimmed) ||
                            "isDemo: Boolean = true" in trimmed ||
                            "ItemDetailData()" in trimmed)
                    ) {
                        offenders += "${file.name}:${index + 1}: $trimmed"
                    }
                }
            }
        assertTrue("生产默认参数不许演示：$offenders", offenders.isEmpty())
    }

    @Test fun honestProductionDefaults() {
        val root = sourceRoot()
        val expectations = mapOf(
            "ui/today/TodayScreen.kt" to
                "initialState: TodayUiState = TodayUiState.Loading",
            "ui/navigation/WenwenShell.kt" to
                "todayState: TodayUiState = TodayUiState.Loading",
            "ui/imports/ImportScreen.kt" to
                "initialState: ImportUiState = ImportUiState.Loading",
            "ui/flowimport/CaptureFlowScreen.kt" to
                "initialState: CaptureUiState = CaptureUiState.Loading",
            "ui/flowimport/PendingConfirmScreen.kt" to
                "initialState: PendingUiState = PendingUiState.Loading",
            "ui/detail/ItemDetailScreen.kt" to
                "initialState: ItemDetailUiState = ItemDetailUiState.Loading",
            "ui/tryon/TryOnScreen.kt" to
                "initialState: TryOnUiState = TryOnUiState.Empty",
            "ui/wardrobe/WardrobeScreen.kt" to
                "state: WardrobeUiState = WardrobeUiState.Empty",
            "ui/myoutfits/MyOutfitsScreen.kt" to
                "favoritesState: FavoritesUiState",
            "ui/shuffle/ShuffleScreen.kt" to
                "initialState: ShuffleUiState = ShuffleUiState.Empty(availableCount = 0)",
        )
        expectations.forEach { (path, expected) ->
            assertTrue(
                "$path 生产默认应为诚实状态：$expected",
                expected in File(root, path).readText(),
            )
        }
    }

    @Test fun styleHostRouteDoesNotInjectDemoProfile() {
        val app = File(sourceRoot(), "ui/navigation/WenwenApp.kt").readText()
        val routeStart = app.indexOf("route == WenwenRoute.Style")
        assertTrue("宿主应有风格路由", routeStart >= 0)
        val segment = app.substring(
            routeStart,
            minOf(app.length, routeStart + 500),
        )
        assertFalse("风格宿主段不许塞演示画像", "demoStyleProfile" in segment)
        // 风格页接真实衣橱统计（Issue #308）：宿主必须显式传推导状态，
        // 页面不许再有默认空态，防止恒空死页复发。
        assertTrue(
            "风格宿主段应传真实推导状态",
            "styleUiState(roomItems, wardrobeLoadFailed)" in segment,
        )
        val styleScreen = File(sourceRoot(), "ui/style/StyleScreen.kt").readText()
        assertFalse(
            "风格页不许有默认状态",
            "initialState: StyleUiState =" in styleScreen,
        )
    }

    @Test fun previewAndScreenshotDemoIsExplicit() {
        val root = sourceRoot()
        val previewExpectations = mapOf(
            "ui/today/TodayScreen.kt" to "demoDailyOutfits",
            "ui/imports/ImportScreen.kt" to "demoImportState",
            "ui/style/StyleScreen.kt" to "demoStyleProfile",
            "ui/flowimport/CaptureFlowScreen.kt" to "demoCaptureState",
            "ui/flowimport/PendingConfirmScreen.kt" to "demoPendingState",
        )
        previewExpectations.forEach { (path, demoSymbol) ->
            val source = File(root, path).readText()
            val previewStart = source.indexOf("@Preview")
            assertTrue("$path 应保留 Preview", previewStart >= 0)
            assertFalse(
                "$path 生产段不许引用 $demoSymbol",
                demoSymbol in source.substring(0, previewStart),
            )
            assertTrue(
                "$path Preview 应显式传演示状态",
                demoSymbol in source.substring(previewStart),
            )
        }
        val screenshot = File(testRoot(), "ScreenshotTest.kt").readText()
        listOf(
            "initialState = demoCaptureState",
            "initialState = demoPendingState",
            "initialState = demoImportState",
            "StyleUiState.Content(demoStyleProfile)",
            "ItemDetailUiState.Content(ItemDetailData())",
            "initialState = state, isDemo = true",
        ).forEach { expected ->
            assertTrue("截图演示应显式传参：$expected", expected in screenshot)
        }
    }
}
