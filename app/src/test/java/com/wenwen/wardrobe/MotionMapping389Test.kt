package com.wenwen.wardrobe

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.test.junit4.createComposeRule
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
 * MotionScheme 对接试点（Issue #389）：令牌层映射唯一边界、
 * 试点数值曲线零变化、减少动效静态切换、中间帧固定时钟采样。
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
        assertEquals(240, (spec as TweenSpec<Float>).durationMillis)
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
        // 唯一边界门禁：ui/theme 之外生产代码不许散用
        // MaterialTheme.motionScheme，不许残留双入口与已删令牌。
        val root = sourceRoot()
        val banned = listOf(
            "MaterialTheme.motionScheme",
            "ENTER_FADE_MS",
            "splashLoop",
            "sparkleLoop",
            "easingSine",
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
            }
        assertTrue("边界外残留：$offenders", offenders.isEmpty())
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
