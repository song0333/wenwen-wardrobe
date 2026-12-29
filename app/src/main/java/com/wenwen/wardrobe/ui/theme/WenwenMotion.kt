package com.wenwen.wardrobe.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable

/**
 * MotionScheme 对接的令牌层映射（Issue #389 逐页清零）。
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
 * 映射保留现有数值与曲线作 fallback，静态帧零漂移、中间帧
 * 不变；切到 MotionScheme 预设数值须真机手感对比后另 PR。回退分两层：
 * 应用动效切回本文件 USE_SCHEME_SPECS=false 的令牌 fallback；若框架
 * 组件因主题显式注入 standard 出现回归，移除 Theme 的 motionScheme
 * 注入恢复框架默认。两层都不改页面行为、不重录截图基准掩盖问题。
 * 已登记组件特定时长（底栏 160、书签 80x2、叠卡结算与搜索收放
 * 180、锁定抽屉移出 160 与回弹弹簧）全部经本层语义 spec 取用，
 * 数值曲线与减少动效行为不变，不为凑档改手感。非动画等待
 * （提示停留、撤销节拍、焦点等待、换一套 320ms 等待）与框架
 * 默认动效（抽屉、对话框、菜单、Pager、进度指示）登记保留，
 * 不属散写动画时长。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
object WenwenMotion {

    /**
     * 是否直接用 MotionScheme 预设 spec。当前为 false，走令牌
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
     * 衣橱到详情共享转场（Issue #390）：与页面淡入同档
     * durationStandard 标准缓出，容器与图片飞行和页面淡入
     * 同节奏落位。不用弹簧，落点时间确定、圆角不回弹。
     * 减少动效时宿主根本不启动共享转场，这里 snap 兜底。
     */
    fun <T> sharedTransitionSpec(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) {
            snap()
        } else {
            tween(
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

    /** 顶部浮层上滑半拖弹回与徽章变身回弹（#631）：默认弹簧。 */
    fun noticeSpringSpec(): FiniteAnimationSpec<Float> = spring()

    /** 顶部浮层滑入滑出（Issue #547）：退场倒放入场同 spec。 */
    fun noticeSlideSpec(scheme: MotionScheme): FiniteAnimationSpec<androidx.compose.ui.unit.IntOffset> =
        if (USE_SCHEME_SPECS) scheme.fastSpatialSpec()
        else tween(durationMillis = WenwenTokens.Motion.durationFeedback)

    // ---------- 组件特定时长（#385 语义裁决，数值曲线零变化） ----------
    // 以下 spec 不映射 MotionScheme 预设数值，保留已验基线；
    // 统一经本层取用是为了清零页面散写时长与曲线。

    /** 底栏按压反馈 160ms 默认曲线，减少动效静态落位。 */
    fun <T> bottomBarPressSpec(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else tween(WenwenTokens.Motion.bottomBarPressMs)

    /** 衣橱底栏滑出滑入 220ms easeOutCubic（#627），减少动效直切。 */
    fun <T> wardrobeBottomBarAutoHideSpec(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) {
            snap()
        } else {
            tween(
                durationMillis = WenwenTokens.Motion.wardrobeBottomBarAutoHideMs,
                easing = WenwenTokens.Motion.easingEaseOutCubic,
            )
        }

    /** 回顶图标变形 220ms easeOutCubic（#627），减少动效直切。 */
    fun <T> wardrobeBottomBarIconMorphSpec(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) {
            snap()
        } else {
            tween(
                durationMillis = WenwenTokens.Motion.wardrobeBottomBarIconMorphMs,
                easing = WenwenTokens.Motion.easingEaseOutCubic,
            )
        }

    /** 底栏药丸滑动 160ms 默认曲线，减少动效静态落位。 */
    fun <T> bottomBarPillSpec(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else tween(WenwenTokens.Motion.bottomBarPillMs)

    /** 滑动选择松手落定（#630）：临界阻尼弹簧刚度 1000，减少动效直切。 */
    fun bottomBarPillSettleSpec(reduceMotion: Boolean): FiniteAnimationSpec<Float> =
        if (reduceMotion) {
            snap()
        } else {
            spring(
                dampingRatio = 1f,
                stiffness = WenwenTokens.Motion.bottomBarPillSettleStiffness,
            )
        }

    /** 今日收藏书签脉冲单段 80ms 默认曲线；减少动效由调用方不缩放。 */
    fun bookmarkPulseSpec(): FiniteAnimationSpec<Float> =
        tween(WenwenTokens.Motion.bookmarkPulseLegMs)

    /** 今日叠卡结算 180ms 默认曲线；减少动效由调用方不飞出。 */
    fun todayCardSettleSpec(): FiniteAnimationSpec<Float> =
        tween(WenwenTokens.Motion.cardSettleMs)

    /** 洗牌叠卡结算 180ms 标准缓出；减少动效由调用方不自动结算。 */
    fun shuffleCardSettleSpec(): FiniteAnimationSpec<Float> = tween(
        durationMillis = WenwenTokens.Motion.cardSettleMs,
        easing = WenwenTokens.Motion.easingStandard,
    )

    /** 扇形展开 220ms easeOutCubic（Issue #534）；减少动效直切。 */
    /** 搭配整页半拖回弹（Issue #599）：临界阻尼弹簧不 overshoot。 */
    fun matchReboundSpec(reduceMotion: Boolean): FiniteAnimationSpec<Float> =
        if (reduceMotion) snap() else spring(dampingRatio = 1f)

    fun fanEnterSpec(reduceMotion: Boolean): FiniteAnimationSpec<Float> =
        if (reduceMotion) {
            snap()
        } else {
            tween(
                durationMillis = WenwenTokens.Motion.fanEnterMs,
                easing = WenwenTokens.Motion.easingEaseOutCubic,
            )
        }

    /** 扇形收回 180ms easeOutCubic（Issue #534）；减少动效直切。 */
    fun fanExitSpec(reduceMotion: Boolean): FiniteAnimationSpec<Float> =
        if (reduceMotion) {
            snap()
        } else {
            tween(
                durationMillis = WenwenTokens.Motion.fanExitMs,
                easing = WenwenTokens.Motion.easingEaseOutCubic,
            )
        }

    /**
     * 衣橱搜索胶囊收放弹簧（Issue #255/#544，#560 收回令牌层）：
     * 临界阻尼刚度取 Motion.searchSpringStiffness，数值与页面原散写
     * spring(dampingRatio=1f, stiffness=500f) 完全一致，手感不变；
     * 减少动效由调用方 snapTo 直切，不走本 spec。
     */
    fun searchCollapseSpec(): FiniteAnimationSpec<Float> = SpringSpec(
        dampingRatio = 1f,
        stiffness = WenwenTokens.Motion.searchSpringStiffness.toFloat(),
    )

    /** 浮岛按压回弹弹簧（Issue #536）：只动缩放，减少动效直切。 */
    fun shufflePressSpec(reduceMotion: Boolean): FiniteAnimationSpec<Float> =
        if (reduceMotion) snap() else WenwenTokens.Motion.springShufflePress

    /** 浮岛爱心跳 220ms（Issue #536）：峰值在中段，只动缩放。 */
    fun shuffleHeartJumpSpec(): FiniteAnimationSpec<Float> = keyframes {
        durationMillis = WenwenTokens.Motion.shuffleHeartJumpMs
        1f at 0
        WenwenTokens.Motion.shuffleHeartJumpPeak at
            WenwenTokens.Motion.shuffleHeartJumpMs / 2
        1f at WenwenTokens.Motion.shuffleHeartJumpMs
    }

    /**
     * 卡片入场淡入（standard defaultEffects 档，Issue #348）：
     * durationStandard 标准缓出，错开延迟由调用方按 cardStagger
     * 语义令牌排。减少动效时静态全显。
     */
    fun cardEntranceSpec(reduceMotion: Boolean): FiniteAnimationSpec<Float> =
        if (reduceMotion) {
            snap()
        } else {
            tween(
                durationMillis = WenwenTokens.Motion.durationStandard,
                easing = WenwenTokens.Motion.easingStandard,
            )
        }

    /**
     * expressive 轻弹反馈预设（expressive defaultSpatial 档，
     * Issue #348 接生产）：只给锁定、喜欢、确认成功轻弹，
     * 经 rememberExpressivePulseScale 共用。减少动效时静态
     * 切换，不位移不回弹。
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
