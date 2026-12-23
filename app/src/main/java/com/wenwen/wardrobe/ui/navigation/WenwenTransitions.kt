package com.wenwen.wardrobe.ui.navigation

import com.wenwen.wardrobe.ui.theme.WenwenTokens

/**
 * 页面转场与预测性返回的纯逻辑（Issue #194）。
 *
 * 口径：二级页短淡入、无横向滑入，避免与今日叠卡和洗牌
 * 左右滑手势混淆；预测性返回进度只驱动当前页轻微缩放与变淡，
 * 取消手势不改栈；减少动效（系统动画缩放为 0 或应用内开关）
 * 时静态切换。淡入时长单一入口是令牌 durationStandard 280ms
 * （Issue #389 收敛原转场常量双入口），spec 经
 * WenwenMotion.pageEnterSpec 取用，曲线标准缓出。
 */
object WenwenTransitions {


    /** 预测返回拖满时当前页最小缩放。 */
    const val PREDICTIVE_MIN_SCALE: Float = 0.94f

    /** 预测返回拖满时当前页最小不透明度。 */
    const val PREDICTIVE_MIN_ALPHA: Float = 0.65f

    /** 快速连退防重复弹栈窗口毫秒。 */
    const val BACK_DEBOUNCE_MS: Long = 80L

    /**
     * 是否减少动效：系统动画缩放为 0 或应用内开关开启任一成立。
     * 与设置页 reduceMotionEffective 同口径，不新增设置项。
     */
    fun reduceMotion(systemAnimatorScale: Float, manualSwitch: Boolean): Boolean =
        systemAnimatorScale == 0f || manualSwitch

    /** 转场时长：减少动效时为 0（静态切换），否则短淡入淡出。 */
    fun enterDurationMs(reduceMotion: Boolean): Int =
        if (reduceMotion) 0 else WenwenTokens.Motion.durationStandard


    /** 预测返回进度（0..1，越界钳制）映射到当前页缩放。 */
    fun predictiveScale(progress: Float, reduceMotion: Boolean): Float {
        if (reduceMotion) return 1f
        val p = progress.coerceIn(0f, 1f)
        return 1f - (1f - PREDICTIVE_MIN_SCALE) * p
    }

    /** 导航转换类型（Issue #370）：按语义决定是否淡入，不只看 stateKey。 */
    enum class TransitionKind { FIRST, TAB_SWITCH, STACK, SAME }

    /**
     * 判定转换类型：首帧与恢复不淡入，切 Tab 直切不淡入，
     * 同 Tab 栈内 push/pop（条目身份变化，含同路由不同实例）才淡入。
     */
    fun transitionKind(
        prevTab: WenwenRoute?,
        prevStateKey: String?,
        tab: WenwenRoute,
        stateKey: String,
    ): TransitionKind = when {
        prevTab == null || prevStateKey == null -> TransitionKind.FIRST
        prevStateKey == stateKey -> TransitionKind.SAME
        prevTab != tab -> TransitionKind.TAB_SWITCH
        else -> TransitionKind.STACK
    }

    /** 是否执行进入淡入：仅栈内转换且未减少动效且非预测返回提交。 */
    fun shouldFade(kind: TransitionKind, reduceMotion: Boolean, predictiveCommit: Boolean): Boolean =
        kind == TransitionKind.STACK && !reduceMotion && !predictiveCommit

    /**
     * 是否走衣橱网格到详情共享转场（Issue #390）：只有衣橱 Tab 内
     * 衣橱根页与单品详情互转才共享，详情须带单品 id。切 Tab、
     * 今日或收藏等异来源进详情、详情进编辑、减少动效、预测返回
     * 提交（手势缩放已表意，提交后再飞一次是重复动画）一律降级
     * 为原有淡入或直切。首帧没有上一帧不共享。
     */
    fun isSharedItemTransition(
        prev: WenwenTransitionTarget?,
        next: WenwenTransitionTarget,
        reduceMotion: Boolean,
        predictiveCommit: Boolean,
    ): Boolean {
        if (prev == null || reduceMotion || predictiveCommit) return false
        if (prev.tab != WenwenRoute.Wardrobe || next.tab != WenwenRoute.Wardrobe) return false
        val prevRoute = prev.entry.route
        val nextRoute = next.entry.route
        val pair = setOf(prevRoute, nextRoute)
        if (pair != setOf(WenwenRoute.Wardrobe, WenwenRoute.ItemDetail)) return false
        val detailEntry = if (nextRoute == WenwenRoute.ItemDetail) next.entry else prev.entry
        return !detailEntry.itemId.isNullOrBlank()
    }

    /**
     * 内容最终不透明度单一控制源：预测返回手势阶段只由进度驱动，
     * 不与进入淡入叠乘；其余阶段用进入淡入值。
     */
    fun contentAlpha(enterAlpha: Float, backProgress: Float, reduceMotion: Boolean): Float =
        if (backProgress > 0f) predictiveAlpha(backProgress, reduceMotion) else enterAlpha

    /** 预测返回进度（0..1，越界钳制）映射到当前页不透明度。 */
    fun predictiveAlpha(progress: Float, reduceMotion: Boolean): Float {
        if (reduceMotion) return 1f
        val p = progress.coerceIn(0f, 1f)
        return 1f - (1f - PREDICTIVE_MIN_ALPHA) * p
    }
}

/**
 * 返回防重复弹栈闸门：同一窗口内只放行第一次返回，
 * 快速连退、预测返回完成与普通返回同帧到达时不重复弹栈。
 * 三种返回（系统手势、系统按钮、页面返回按钮）共用同一闸门
 * 与同一清理逻辑，落点一致。
 */
class BackGestureGuard(
    private val debounceMs: Long = WenwenTransitions.BACK_DEBOUNCE_MS,
) {
    private var lastAcceptedAtMs: Long? = null
    private var lastAcceptedKey: String? = null

    /**
     * 是否放行本次返回：同一页面（key 相同）窗口内重复触发拒绝，
     * 落到新页（key 不同）立即放行，逐级返回不被吞。
     */
    fun tryAccept(nowMs: Long, key: String = ""): Boolean {
        val last = lastAcceptedAtMs
        if (last != null && key == lastAcceptedKey && nowMs - last < debounceMs) {
            return false
        }
        lastAcceptedAtMs = nowMs
        lastAcceptedKey = key
        return true
    }

    /** 测试重置。 */
    fun reset() {
        lastAcceptedAtMs = null
        lastAcceptedKey = null
    }
}

/**
 * 转场目标：Tab 加导航条目。不能只用路由，否则详情页不同
 * itemId 会复用错误页面状态（codex 方案评审）。
 */
data class WenwenTransitionTarget(
    val tab: WenwenRoute,
    val entry: WenwenNavEntry,
) {
    val stateKey: String
        get() = wenwenSaveableStateKey(tab, entry)
}
