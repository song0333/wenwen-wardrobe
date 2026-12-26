package com.wenwen.wardrobe

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import com.wenwen.wardrobe.ui.components.WenwenBottomBar
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.navigation.WenwenTransitions
import com.wenwen.wardrobe.ui.theme.WenwenMotion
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
 * MotionScheme 对接与清零（Issue #389）：令牌层映射唯一边界、
 * 数值曲线零变化、减少动效静态切换、真实组件中间帧固定时钟采样。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class MotionMapping389Test {
    @get:Rule val composeRule = createComposeRule()

    @Test fun pageEnterKeepsBaselineSpec() {
        val spec = WenwenMotion.pageEnterSpec(WenwenMotion.standardScheme(), false)
        assertTrue(spec is TweenSpec<*>)
        spec as TweenSpec<Float>
        assertEquals(280, spec.durationMillis)
        assertEquals(WenwenTokens.Motion.easingStandard, spec.easing)
        assertEquals(280, WenwenTransitions.enterDurationMs(false))
    }

    @Test fun noticeFadeKeepsBaselineSpec() {
        val spec = WenwenMotion.noticeFadeSpec(WenwenMotion.standardScheme(), false)
        assertTrue(spec is TweenSpec<*>)
        spec as TweenSpec<Float>
        assertEquals(240, spec.durationMillis)
        // 原调用点用 tween 默认曲线，映射后保持同一曲线对象。
        assertEquals(FastOutSlowInEasing, spec.easing)
    }

    @Test fun componentSpecsKeepBaselineValuesAndCurves() {
        fun tweenOf(spec: Any): TweenSpec<*> {
            assertTrue(spec is TweenSpec<*>)
            return spec as TweenSpec<*>
        }
        assertEquals(160, tweenOf(WenwenMotion.bottomBarPressSpec<Float>(false)).durationMillis)
        assertEquals(160, tweenOf(WenwenMotion.bottomBarPillSpec<Float>(false)).durationMillis)
        assertEquals(FastOutSlowInEasing, tweenOf(WenwenMotion.bottomBarPillSpec<Float>(false)).easing)
        assertTrue(WenwenMotion.bottomBarPressSpec<Float>(true) is SnapSpec<*>)
        assertTrue(WenwenMotion.bottomBarPillSpec<Float>(true) is SnapSpec<*>)
        assertEquals(80, tweenOf(WenwenMotion.bookmarkPulseSpec()).durationMillis)
        assertEquals(180, tweenOf(WenwenMotion.todayCardSettleSpec()).durationMillis)
        assertEquals(FastOutSlowInEasing, tweenOf(WenwenMotion.todayCardSettleSpec()).easing)
        assertEquals(180, tweenOf(WenwenMotion.shuffleCardSettleSpec()).durationMillis)
        assertEquals(
            WenwenTokens.Motion.easingStandard,
            tweenOf(WenwenMotion.shuffleCardSettleSpec()).easing,
        )
        // 搜索胶囊改临界阻尼弹簧刚度 500（Issue #255），旧 180ms 退役。
        assertEquals(500.0, WenwenTokens.Motion.searchSpringStiffness, 0.0)
        // 浮岛按压弹簧与爱心跳（Issue #536，锁定抽屉 spec 已退役）
        val press = WenwenMotion.shufflePressSpec(false)
        assertTrue(press is SpringSpec<*>)
        press as SpringSpec<Float>
        assertEquals(0.7f, press.dampingRatio, 0.001f)
        assertEquals(400f, press.stiffness, 0.001f)
        assertTrue(WenwenMotion.shufflePressSpec(true) is SnapSpec<*>)
        assertEquals(220, WenwenTokens.Motion.shuffleHeartJumpMs)
        assertEquals(520, WenwenTokens.Motion.shuffleLongPressMs)
        assertEquals(200, WenwenTokens.Motion.shuffleRingDelayMs)
    }

    @Test fun expressivePresetKeepsSpringToken() {
        val spec = WenwenMotion.expressiveFeedbackSpec(reduceMotion = false)
        assertTrue(spec is SpringSpec<*>)
        spec as SpringSpec<Float>
        assertEquals(0.7f, spec.dampingRatio, 0.001f)
        assertEquals(400f, spec.stiffness, 0.001f)
    }

    @Test fun reduceMotionSnapsAllPilotSpecs() {
        val scheme = WenwenMotion.standardScheme()
        assertTrue(WenwenMotion.pageEnterSpec(scheme, true) is SnapSpec<*>)
        assertTrue(WenwenMotion.noticeFadeSpec(scheme, true) is SnapSpec<*>)
        assertTrue(WenwenMotion.expressiveFeedbackSpec(reduceMotion = true) is SnapSpec<*>)
        assertEquals(0, WenwenTransitions.enterDurationMs(true))
    }

    @Test fun schemeApiShapesAreStable() {
        // 编译探针结论固化：standard/expressive 六档 spec 均可取，
        // 形态打印进测试日志作证据，不锁死框架内部数值。
        listOf("standard" to WenwenMotion.standardScheme(), "expressive" to WenwenMotion.expressiveScheme())
            .forEach { (name, scheme) ->
                listOf(
                    "defaultSpatial" to scheme.defaultSpatialSpec<Float>(),
                    "fastSpatial" to scheme.fastSpatialSpec<Float>(),
                    "slowSpatial" to scheme.slowSpatialSpec<Float>(),
                    "defaultEffects" to scheme.defaultEffectsSpec<Float>(),
                    "fastEffects" to scheme.fastEffectsSpec<Float>(),
                    "slowEffects" to scheme.slowEffectsSpec<Float>(),
                ).forEach { (tier, spec) ->
                    println("MOTION_SCHEME_389 $name $tier ${spec.javaClass.simpleName} $spec")
                }
            }
    }

    @Test fun pageEnterMidFrameWithFixedClock() {
        composeRule.mainClock.autoAdvance = false
        var alpha = -1f
        composeRule.setContent {
            WenwenWardrobeTheme {
                val scheme = WenwenMotion.currentScheme()
                val anim = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    anim.animateTo(1f, WenwenMotion.pageEnterSpec(scheme, false))
                }
                alpha = anim.value
                Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = anim.value })
            }
        }
        composeRule.mainClock.advanceTimeBy(140)
        val mid = alpha
        println("MOTION_MIDFRAME_389 pageEnter alphaAt140ms=$mid")
        assertTrue("140ms 中间帧应在淡入中途，实际 $mid", mid > 0.5f && mid < 1f)
        composeRule.mainClock.advanceTimeBy(200)
        assertEquals(1f, alpha, 0.001f)
    }

    @Test fun pageEnterReduceMotionIsStatic() {
        composeRule.mainClock.autoAdvance = false
        var alpha = -1f
        composeRule.setContent {
            WenwenWardrobeTheme {
                val scheme = WenwenMotion.currentScheme()
                val anim = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    anim.animateTo(1f, WenwenMotion.pageEnterSpec(scheme, true))
                }
                alpha = anim.value
                Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = anim.value })
            }
        }
        composeRule.mainClock.advanceTimeBy(16)
        assertEquals(1f, alpha, 0.001f)
    }

    @Test fun pagesDoNotReadMotionSchemeDirectly() {
        // 唯一边界门禁（散写时长清零）：ui/theme 之外生产代码
        // 不许散用主题动效方案、不许构造动画 spec（tween/spring/
        // snap/keyframes，含全限定名与别名导入）、不许残留双入口
        // 与已删令牌。snapTo 是状态落位不是 spec 构造，放行；
        // 非动画等待 delay 与框架默认动效登记保留，不在本门禁内。
        val root = sourceRoot()
        val banned = listOf(
            "MaterialTheme.motionScheme",
            "MotionScheme",
            "ENTER_FADE_MS",
            "splashLoop",
            "sparkleLoop",
            "easingSine",
        )
        val specConstruction = Regex(
            """(?<![A-Za-z0-9_])(tween|spring|snap|keyframes|""" +
                """TweenSpec|SpringSpec|SnapSpec|KeyframesSpec)\s*(<[^>]*>)?\s*\(""",
        )
        val specImport = Regex(
            """import\s+androidx\.compose\.animation\.core\.""" +
                """(tween|spring|snap|keyframes|TweenSpec|SpringSpec|""" +
                """SnapSpec|KeyframesSpec)(\s+as\s+\w+)?""",
        )
        val offenders = mutableListOf<String>()
        root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val rel = file.relativeTo(root).path
                if (rel.startsWith("ui/theme/")) return@forEach
                val text = file.readText()
                banned.forEach { token ->
                    if (text.contains(token)) offenders += "$rel: $token"
                }
                specConstruction.findAll(text).forEach {
                    offenders += "$rel: spec 构造 ${it.value}"
                }
                specImport.findAll(text).forEach {
                    offenders += "$rel: spec 导入 ${it.value}"
                }
            }
        assertTrue("边界外残留：$offenders", offenders.isEmpty())
        // 门禁正反例自检：构造写法必须命中，snapTo 必须放行。
        assertTrue(specConstruction.containsMatchIn("tween(160)"))
        assertTrue(specConstruction.containsMatchIn("spring(dampingRatio = 1f)"))
        assertTrue(specConstruction.containsMatchIn(
            "androidx.compose.animation.core.tween<Float>(160)",
        ))
        assertTrue(specConstruction.containsMatchIn("TweenSpec<Float>(160)"))
        assertTrue(specConstruction.containsMatchIn("SpringSpec<Float>(1f, 600f)"))
        assertTrue(specImport.containsMatchIn(
            "import androidx.compose.animation.core.tween as tw",
        ))
        assertTrue(!specConstruction.containsMatchIn("offsetX.snapTo(0f)"))
    }

    @Test fun bottomBarPillMidFrameAndReduceToggle() {
        // 真实组件中间帧：切 Tab 后 80ms（160ms 中途）采样，
        // 动效中开启减少动效立即落位。证据图写 build 目录，
        // 人工核看后入仓 docs/pr-evidence，不作基准。
        composeRule.mainClock.autoAdvance = false
        var tab by mutableStateOf(WenwenRoute.Today)
        var reduce by mutableStateOf(false)
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize()) {
                    WenwenBottomBar(
                        selectedTab = tab,
                        onSelectTab = { tab = it },
                        reduceMotion = reduce,
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(16)
        composeRule.onNodeWithText("衣橱").performClick()
        composeRule.mainClock.advanceTimeBy(80)
        captureEvidence("389-midframe-bottombar-light")
        reduce = true
        composeRule.mainClock.advanceTimeBy(16)
        captureEvidence("389-midframe-bottombar-reduce-light")
        composeRule.onNodeWithText("衣橱").assertIsDisplayed()
    }


    @Test fun bottomBarPillCrossAddFrames613() {
        // Issue #613 动效证据：实心底栏药丸从今日滑到搭配，
        // 跨加号时淡出，逐帧捕获入 build 目录拼 GIF 自检，
        // 不作基准。160ms 全程取 0/40/80/120/160 五帧。
        composeRule.mainClock.autoAdvance = false
        var tab by mutableStateOf(WenwenRoute.Today)
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize()) {
                    WenwenBottomBar(
                        selectedTab = tab,
                        onSelectTab = { tab = it },
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(16)
        captureEvidence("613-pill-0")
        composeRule.onNodeWithText("搭配").performClick()
        for ((index, step) in listOf(40L, 40L, 40L, 40L).withIndex()) {
            composeRule.mainClock.advanceTimeBy(step)
            captureEvidence("613-pill-${(index + 1) * 40}")
        }
        composeRule.onNodeWithText("搭配").assertIsDisplayed()
    }

    private fun captureEvidence(name: String) {
        val dir = File("build/motion-evidence").apply { mkdirs() }
        // captureRoboImage(filePath) 在当前 Roborazzi 版本不落文件
        // （实测长度 0），改 captureToImage 手工写 PNG。
        val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
        File(dir, "$name.png").outputStream().use { out ->
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
        }
        println("MOTION_EVIDENCE_389 $name ${File(dir, "$name.png").length()}")
    }

    private fun sourceRoot(): File {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        while (dir != null) {
            val fromRoot = File(dir, "app/src/main/java/com/wenwen/wardrobe")
            if (fromRoot.isDirectory) return fromRoot
            val fromModule = File(dir, "src/main/java/com/wenwen/wardrobe")
            if (fromModule.isDirectory) return fromModule
            dir = dir.parentFile
        }
        error("找不到源码目录，user.dir=${System.getProperty("user.dir")}")
    }
}
