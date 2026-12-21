package com.wenwen.wardrobe.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable

// 编译探针（Issue #389 落码首步）：核 material3 1.5 MotionScheme API 形态，
// 探针结论登记后本文件删除，不进最终 PR diff。
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
object MotionSchemeProbe {
    val standard: MotionScheme = MotionScheme.standard()
    val expressive: MotionScheme = MotionScheme.expressive()

    val standardDefaultSpatial: FiniteAnimationSpec<Float> = standard.defaultSpatialSpec()
    val standardFastSpatial: FiniteAnimationSpec<Float> = standard.fastSpatialSpec()
    val standardSlowSpatial: FiniteAnimationSpec<Float> = standard.slowSpatialSpec()
    val standardDefaultEffects: FiniteAnimationSpec<Float> = standard.defaultEffectsSpec()
    val standardFastEffects: FiniteAnimationSpec<Float> = standard.fastEffectsSpec()
    val standardSlowEffects: FiniteAnimationSpec<Float> = standard.slowEffectsSpec()

    val expressiveDefaultSpatial: FiniteAnimationSpec<Float> = expressive.defaultSpatialSpec()
    val expressiveFastSpatial: FiniteAnimationSpec<Float> = expressive.fastSpatialSpec()
    val expressiveDefaultEffects: FiniteAnimationSpec<Float> = expressive.defaultEffectsSpec()

    @Composable
    fun current(): MotionScheme = MaterialTheme.motionScheme

    @Composable
    fun themed(content: @Composable () -> Unit) {
        MaterialTheme(motionScheme = MotionScheme.standard(), content = content)
    }
}
