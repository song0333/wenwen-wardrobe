package com.wenwen.wardrobe.ui.shuffle

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 洗牌牌组状态持有类（Issue #344）。
 *
 * 只迁状态所有权与纯判定，行为零变化：不继承 AndroidX
 * ViewModel、不引入 viewModelScope，仍由 ShuffleDeck 以
 * remember(initialFinished) 持有，initialFinished 变化时与
 * 拆分前一样整组重置。牌组游标、锁定与喜欢计数已在
 * ShuffleController，本项不动它的所有权；卡宽测量、位移
 * Animatable 与速度观察是动画/手势对象，仍留在组合函数。
 * 协程取消时 animating 与 likeBusy 不复位（无 finally），
 * 离页随组合丢弃，时机不变。
 */
class ShuffleViewModel {

    /**
     * 重组与快照回写计数：组合函数读它订阅变化，
     * LaunchedEffect 以它为 key 回写保存快照，递增位置不变。
     */
    var version by mutableIntStateOf(0)

    /** 牌组临时提示，跳过、喜欢、锁定结果都走短暂浮层（Issue #536）。 */
    var notice by mutableStateOf<String?>(null)

    /** 浮层序号：新提示覆盖旧提示，旧提示的定时清除不误删新提示。 */
    var noticeSeq by mutableIntStateOf(0)
        private set

    /** 当前浮层是否错误反馈：停留更久，不许连带删掉（Issue #536）。 */
    var noticeIsError by mutableStateOf(false)
        private set

    fun showNotice(text: String?, isError: Boolean = false) {
        notice = text
        noticeIsError = isError && text != null
        if (text != null) noticeSeq++
    }

    /** 定时到期只清自己那条，序号对不上说明已有新提示。 */
    fun clearNotice(seq: Int) {
        if (noticeSeq == seq) {
            notice = null
            noticeIsError = false
        }
    }

    /** 卡片飞出动画进行中，期间不接受新的切卡决定。 */
    var animating by mutableStateOf(false)

    /** 喜欢落库进行中，期间不切卡、不改锁定。 */
    var likeBusy by mutableStateOf(false)

    /**
     * 手势资格锁存（Issue #386）：down 时忙碌开始的手势
     * 整次无提交资格，中途忙碌结束也不补交。
     */
    var gestureEligible by mutableStateOf(false)

    fun bumpVersion() {
        version++
    }
}

/**
 * 跳过后提示（Issue #344）：跳过好几套才提示锁定，
 * 其余情况清空提示，文案逐字保留。
 */
fun shuffleSkipNotice(showLockHint: Boolean): String? =
    if (showLockHint) {
        "跳过好几套了，可以锁定一件喜欢的再洗。"
    } else {
        null
    }

/**
 * 忙时长按锁定提示（Issue #550）：落库与动画期间长按不再
 * 静默无反应，走顶部浮层明说等什么；同文案重复触发只
 * 脉冲重置时序（#547 单通道），不刷屏。
 */
fun shuffleLockBusyNotice(likeBusy: Boolean, animating: Boolean): String? = when {
    likeBusy -> "正在保存，完成后再锁定。"
    animating -> "等当前动画结束后再锁定。"
    else -> null
}

/** 锁定切换提示（Issue #344）：按切换后的锁态生成，文案逐字保留。 */
fun shuffleLockNotice(locked: Boolean, itemName: String): String =
    if (locked) {
        "已锁定${itemName}，洗牌时保留它，其余继续换。"
    } else {
        "已取消锁定${itemName}。"
    }

/**
 * 单品条长按锁定纯判定（Issue #536）：按住 520ms 触发，
 * 200ms 起环形进度，横移超 8dp 取消转卡片横滑，竖移超
 * 8dp 取消转页面竖滑，提前松手取消不触发。数值取令牌层，
 * 本函数只做判定，Compose 手势旁观等待不消费事件。
 */
enum class ShuffleLongPressState { WAITING, RING, TRIGGER, CANCELLED }

fun shuffleLongPressState(
    elapsedMs: Long,
    deltaXDp: Float,
    deltaYDp: Float,
    released: Boolean,
    longPressMs: Long,
    ringDelayMs: Long,
    cancelDistanceDp: Float,
): ShuffleLongPressState = when {
    released -> ShuffleLongPressState.CANCELLED
    kotlin.math.abs(deltaXDp) > cancelDistanceDp ||
        kotlin.math.abs(deltaYDp) > cancelDistanceDp ->
        ShuffleLongPressState.CANCELLED
    elapsedMs >= longPressMs -> ShuffleLongPressState.TRIGGER
    elapsedMs >= ringDelayMs -> ShuffleLongPressState.RING
    else -> ShuffleLongPressState.WAITING
}

/** 环形进度 0 到 1：200ms 前无环，200 到 520ms 线性走满。 */
fun shuffleRingProgress(
    elapsedMs: Long,
    longPressMs: Long,
    ringDelayMs: Long,
): Float = if (elapsedMs < ringDelayMs) {
    0f
} else {
    ((elapsedMs - ringDelayMs).toFloat() / (longPressMs - ringDelayMs))
        .coerceIn(0f, 1f)
}
