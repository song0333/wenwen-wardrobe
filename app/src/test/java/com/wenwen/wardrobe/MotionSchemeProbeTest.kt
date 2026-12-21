package com.wenwen.wardrobe

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import org.junit.Test

// 编译探针（Issue #389）：打印 material3 1.5 MotionScheme 各档 spec 形态与时长，
// 结论登记后删除，不进最终 PR diff。
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
class MotionSchemeProbeTest {
    @Test fun probeSpecShapes() {
        listOf("standard" to MotionScheme.standard(), "expressive" to MotionScheme.expressive())
            .forEach { (name, scheme) ->
                listOf(
                    "defaultSpatial" to scheme.defaultSpatialSpec<Float>(),
                    "fastSpatial" to scheme.fastSpatialSpec<Float>(),
                    "slowSpatial" to scheme.slowSpatialSpec<Float>(),
                    "defaultEffects" to scheme.defaultEffectsSpec<Float>(),
                    "fastEffects" to scheme.fastEffectsSpec<Float>(),
                    "slowEffects" to scheme.slowEffectsSpec<Float>(),
                ).forEach { (tier, spec) ->
                    println(
                        "MOTION_PROBE $name $tier type=${spec.javaClass.simpleName} " +
                            "durationMs=${spec.getDurationMillis(0f, 1f, 0f)} spec=$spec",
                    )
                }
            }
    }
}
