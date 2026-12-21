package com.wenwen.wardrobe.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable

/**
 * MotionScheme 对接的令牌层映射（Issue #389 试点）。
 *
 * 唯一调用边界：页面只调本文件的映射函数，不散用
 * MaterialTheme.motionScheme；主题层显式注入 MotionScheme.standard()，
 * 框架组件（抽屉、对话框、菜单）走 standard 档位。expressive 只给
 * 锁定、喜欢、确认等有信息价值的轻弹反馈，默认不改变普通页面节奏。
 *
 * 档位映射表（令牌五档对 MotionScheme 档位）：
 * - durationFast 200 / durationFeedback 240 对 standard fastEffects
 * - durationStandard 280 对 standard defaultEffects（页面淡入）
 * - durationSwap 320 对 standard slowEffects
 * - durationProgress 480 对 standard slowEffects 的进度预设，
 *   仅真实进度调用时映射，不制造引用
 * - cardStagger 40 是语义延迟，MotionScheme 不管错开延迟
 * - springFeedback 对 expressive defaultSpatial，默认不用
 *
 * 试点期映射保留现有数值与曲线作 fallback，静态帧零漂移、中间帧
 * 不变；切到 MotionScheme 预设数值须真机手感对比后另 PR。回退只切
 * 本文件 USE_SCHEME_SPECS，不改页面行为、不重录截图基准掩盖问题。
 * 已登记组件特定时长（底栏 160、书签 80x2、叠卡结算与搜索收放
 * 180）暂不改接，不为凑档改手感。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
object WenwenMotion {

    /**
     * 是否直接用 MotionScheme 预设 spec。试点期为 false，走令牌
     * fallback；回退与切换都只改这一处。
     */
    const val USE_SCHEME_SPECS: Boolean = false

    /** 当前主题 MotionScheme 的唯一读取入口，页面不直接读。 */
    @Composable
    fun currentScheme(): MotionScheme = MaterialTheme.motionScheme

    /** 主题注入的 standard 方案，框架组件与普通转场共用。 */
    fun standardScheme(): MotionScheme = MotionScheme.standard()

    /** expressive 方案，只供轻弹反馈预设，不作主题默认。 */
    fun expressiveScheme(): MotionScheme = MotionScheme.expressive()

    /**
     * 页面进入淡入（standard defaultEffects 档）：280ms 标准缓出，
     * 与原 WenwenTransitions.ENTER_FADE_MS 同值同曲线，单一入口。
     * 减少动效时静态切换。
     */
    fun pageEnterSpec(
        scheme: MotionScheme,
        reduceMotion: Boolean,
    ): FiniteAnimationSpec<Float> = when {
        reduceMotion -> snap()
        USE_SCHEME_SPECS -> scheme.defaultEffectsSpec()
        else -> tween(
            durationMillis = WenwenTokens.Motion.durationStandard,
            easing = WenwenTokens.Motion.easingStandard,
        )
    }

    /**
     * 今日提示淡入淡出（standard fastEffects 档）：240ms 沿用原
     * tween 默认曲线，数值曲线零变化。减少动效时静态切换。
     */
    fun noticeFadeSpec(
        scheme: MotionScheme,
        reduceMotion: Boolean,
    ): FiniteAnimationSpec<Float> = when {
        reduceMotion -> snap()
        USE_SCHEME_SPECS -> scheme.fastEffectsSpec()
        else -> tween(durationMillis = WenwenTokens.Motion.durationFeedback)
    }

    /**
     * expressive 轻弹反馈预设（expressive defaultSpatial 档）：
     * 只给锁定、喜欢、确认，默认不用，当前无生产调用点。
     * 减少动效时静态切换，不位移不回弹。
     */
    fun expressiveFeedbackSpec(
        scheme: MotionScheme = expressiveScheme(),
        reduceMotion: Boolean,
    ): FiniteAnimationSpec<Float> = when {
        reduceMotion -> snap()
        USE_SCHEME_SPECS -> scheme.defaultSpatialSpec()
        else -> WenwenTokens.Motion.springFeedback
    }
}
