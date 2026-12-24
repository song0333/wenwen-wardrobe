package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.tryon.TryOnFailureReason
import com.wenwen.wardrobe.domain.tryon.TryOnGenerationRequest
import com.wenwen.wardrobe.domain.tryon.TryOnGenerationResult
import com.wenwen.wardrobe.domain.tryon.TryOnRepository
import com.wenwen.wardrobe.domain.tryon.UnavailableTryOnRepository
import com.wenwen.wardrobe.ui.today.demoTodayOutfits
import com.wenwen.wardrobe.ui.tryon.TryOnController
import com.wenwen.wardrobe.ui.tryon.TryOnGenerationState
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 试穿诚实失败与演示隔离回归（Issue #170）。
 *
 * 生产默认不许演示搭配冒充真实，失败重试必须重新调用生成接口，
 * 接口失败保持失败，不许延迟后假成功。演示只在 Preview、截图
 * 测试或显式 isDemo=true 分支。
 */
class TryOnHonestFailureTest {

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

    @Test fun unavailableRepositoryFailsImmediatelyWithoutSuccess() = runBlocking {
        val result = UnavailableTryOnRepository.generate(
            TryOnGenerationRequest(
                outfitId = "outfit-1",
                itemIds = listOf("item-1"),
            ),
        )
        val failure = result as TryOnGenerationResult.Failure
        assertEquals(TryOnFailureReason.UNAVAILABLE, failure.reason)
        assertTrue(failure.message.contains("开始试穿"))
    }

    @Test fun retryCallsRepositoryAgainAndFailureStaysFailed() = runBlocking {
        var calls = 0
        val repository = object : TryOnRepository {
            override suspend fun generate(
                request: TryOnGenerationRequest,
            ): TryOnGenerationResult {
                calls++
                return TryOnGenerationResult.Failure(
                    reason = TryOnFailureReason.UNAVAILABLE,
                    message = "这次没生成成功，先看本套单品。",
                )
            }
        }
        val controller = TryOnController(
            outfits = demoTodayOutfits,
            initialGeneration = TryOnGenerationState.Failed("还没生成"),
        )
        repeat(2) {
            controller.retryGeneration()
            assertTrue(controller.isGenerating)
            val result = repository.generate(
                TryOnGenerationRequest(
                    outfitId = controller.current.id,
                    itemIds = controller.current.items.map { it.id },
                ),
            )
            when (result) {
                is TryOnGenerationResult.Success -> controller.completeGeneration()
                is TryOnGenerationResult.Failure ->
                    controller.failGeneration(result.message)
            }
            assertTrue(controller.generation is TryOnGenerationState.Failed)
        }
        assertEquals(2, calls)
        assertEquals(2, controller.generationCount)
    }

    @Test fun productionTryOnDefaultsAreEmptyAndNotDemo() {
        val screen = File(sourceRoot(), "ui/tryon/TryOnScreen.kt").readText()
        assertTrue(
            "TryOnScreen 生产默认必须是 Empty",
            "initialState: TryOnUiState = TryOnUiState.Empty" in screen,
        )
        assertTrue(
            "TryOnScreen 生产默认 isDemo 必须是 false",
            "isDemo: Boolean = false" in screen,
        )
        assertFalse(
            "TryOnScreen 默认不许演示搭配",
            "initialState: TryOnUiState = TryOnUiState.Content(demoTodayOutfits)" in screen,
        )
        // demoTodayOutfits 只许出现在 Preview 段，且每个 Preview 显式 isDemo=true
        val previewStart = screen.indexOf("@Preview")
        assertTrue("TryOnScreen 应保留 Preview", previewStart >= 0)
        val productionPart = screen.substring(0, previewStart)
        assertFalse(
            "生产段不许引用 demoTodayOutfits",
            "demoTodayOutfits" in productionPart.replace(
                "import com.wenwen.wardrobe.ui.today.demoTodayOutfits",
                "",
            ),
        )
        val previewPart = screen.substring(previewStart)
        assertEquals(
            "每个演示 Preview 都要显式 isDemo=true",
            Regex("demoTodayOutfits").findAll(previewPart).count(),
            Regex("isDemo = true").findAll(previewPart).count(),
        )
    }

    @Test fun retryDoesNotDelayIntoFakeSuccess() {
        val screen = File(sourceRoot(), "ui/tryon/TryOnScreen.kt").readText()
        val retryStart = screen.indexOf("fun retryLegacyGeneration()")
        assertTrue("应有失败动作入口", retryStart >= 0)
        assertTrue("手动退路入口保留", "手动发给 Marley" in screen)
        val retrySegment = screen.substring(
            retryStart,
            minOf(screen.length, retryStart + 7000),
        )
        assertTrue(
            "重试必须重新调用生成接口",
            "onGenerateTryOn(" in retrySegment,
        )
        assertFalse(
            "重试不许延迟后直接报成功",
            Regex("""delay\([^)]*\)\s*\n\s*controller\.completeGeneration\(\)""")
                .containsMatchIn(retrySegment),
        )
        assertTrue(
            "接口失败必须落回失败态",
            "controller.failGeneration(result.message)" in retrySegment,
        )
    }

    @Test fun hostPassesTryOnStateAndDemoFlagExplicitly() {
        val app = File(sourceRoot(), "ui/navigation/WenwenApp.kt").readText()
        val routeStart = app.indexOf("route == WenwenRoute.TryOn")
        assertTrue("宿主应有试穿路由", routeStart >= 0)
        val segment = app.substring(
            routeStart,
            minOf(app.length, routeStart + 9000),
        )
        assertTrue("宿主必须显式传 initialState", "initialState =" in segment)
        assertTrue("宿主必须显式传 isDemo", "isDemo = tryOnIsDemo" in segment)
        assertFalse("宿主试穿段不许直接塞演示套", "demoTodayOutfits" in segment)
    }

    @Test fun screenshotTryOnHelperOptsIntoDemoExplicitly() {
        val screenshot = File(testRoot(), "ScreenshotTest.kt").readText()
        // helper 的 isDemo 无默认值，调用点不显式声明就编译不过；
        // 旧断言找单行字面量，helper 改多行后陈旧失效（Issue #560）。
        val helper = screenshot.substringAfter("private fun TryOn(")
            .substringBefore("TryOnScreen(")
        assertTrue(
            "截图 TryOn helper 的 isDemo 必须无默认值",
            "isDemo: Boolean," in helper &&
                "isDemo: Boolean =" !in helper,
        )
        assertTrue(
            "演示套截图必须显式 isDemo=true",
            "TryOn(TryOnUiState.Content(demoTodayOutfits), isDemo = true)" in
                screenshot,
        )
        assertTrue(
            "真实确认套截图必须显式 isDemo=false",
            "TryOn(TryOnUiState.Content(tryOnConfirmOutfits()), isDemo = false)" in
                screenshot,
        )
        // helper 内部把声明原样传给生产屏，不许改写成演示。
        assertTrue(
            "helper 必须原样传 isDemo",
            "initialState = state," in screenshot &&
                "isDemo = isDemo," in screenshot,
        )
    }
}
