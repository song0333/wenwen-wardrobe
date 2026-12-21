package com.wenwen.wardrobe

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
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
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import com.github.takahirom.roborazzi.captureRoboImage
import com.wenwen.wardrobe.ui.components.WenwenBottomBar
import com.wenwen.wardrobe.ui.flowselector.DemoLockedIds
import com.wenwen.wardrobe.ui.flowselector.LockDrawerScreen
import com.wenwen.wardrobe.ui.flowselector.LockUiState
import com.wenwen.wardrobe.ui.flowselector.demoLockItems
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
        assertEquals(180, tweenOf(WenwenMotion.searchCapsuleSpec(false)).durationMillis)
        assertTrue(WenwenMotion.searchCapsuleSpec(true) is SnapSpec<*>)
        assertEquals(160, tweenOf(WenwenMotion.drawerDismissSpec()).durationMillis)
        assertEquals(FastOutLinearInEasing, tweenOf(WenwenMotion.drawerDismissSpec()).easing)
        val rebound = WenwenMotion.drawerReboundSpec()
        assertTrue(rebound is SpringSpec<*>)
        rebound as SpringSpec<Float>
        assertEquals(1f, rebound.dampingRatio, 0.001f)
        assertEquals(600f, rebound.stiffness, 0.001f)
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

    @Test fun lockDrawerReboundMidFrame() {
        // 真实组件中间帧：小位移慢拖松手回弹中途采样，
        // 不关闭、内容仍在。
        var dismissCount = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                LockDrawerScreen(
                    onBack = {},
                    initialState = LockUiState.Content(demoLockItems()),
                    initialLockedIds = DemoLockedIds,
                    canCombine = { true },
                    applyLocks = { true },
                    onDismiss = { dismissCount++ },
                    isDemo = true,
                )
            }
        }
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithContentDescription("抽屉把手，下滑关闭")
            .performTouchInput {
                swipeDown(startY = centerY, endY = centerY + 30f, durationMillis = 1000)
            }
        composeRule.mainClock.advanceTimeBy(80)
        captureEvidence("389-midframe-drawer-rebound-dark")
        composeRule.mainClock.advanceTimeBy(1_000)
        assertEquals(0, dismissCount)
        composeRule.onNodeWithText("锁定喜欢的单品").assertIsDisplayed()
    }

    private fun captureEvidence(name: String) {
        val dir = File("build/motion-evidence").apply { mkdirs() }
        composeRule.onRoot().captureRoboImage(filePath = "${dir.path}/$name.png")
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
