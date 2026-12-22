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

    /** 牌组临时提示，跳过、喜欢、锁定结果都走它。 */
    var notice by mutableStateOf<String?>(null)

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

/** 锁定切换提示（Issue #344）：按切换后的锁态生成，文案逐字保留。 */
fun shuffleLockNotice(locked: Boolean, itemName: String): String =
    if (locked) {
        "已锁定${itemName}，洗牌时保留它，其余继续换。"
    } else {
        "已取消锁定${itemName}。"
    }
