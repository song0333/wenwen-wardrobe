package com.wenwen.wardrobe.ui.match

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 搭配页状态持有类（Issue #344）。
 *
 * 只迁状态所有权与纯判定，行为零变化：不继承 AndroidX
 * ViewModel、不引入 viewModelScope，仍由组合函数 remember 持有，
 * 离页丢弃、配置变更重建、协程随 rememberCoroutineScope 取消，
 * 与拆分前完全一致。搭配核心状态（已选、锁定、亲手留空、保存
 * 状态机）已在宿主持有的 MatchController，跨选择器与详情页共享，
 * 本项不动它的所有权；这里收组合函数里剩余的页面瞬时状态。
 *
 * 按拆分前的 remember 位置分两个持有类，不合并生命周期：
 * 页面级状态原为 MatchScreen 无 key remember，构建区状态原为
 * MatchBuilderSection 无 key remember，构建区隐藏时后者独立重置。
 */
class MatchViewModel {

    /** 页面临时提示，保存与取消收藏结果都走它；顶部浮层转发（#547）。 */
    var notice: String? by mutableStateOf<String?>(null)
        private set

    /** 提示序号：同文案重复赋值也递增，浮层据此脉冲不重播。 */
    var noticeSeq by mutableIntStateOf(0)
        private set

    fun showNotice(text: String?) {
        notice = text
        if (text != null) noticeSeq++
    }

    /** 取消收藏进行中，期间收藏按钮与改搭配入口冻结。 */
    var unfavoriting by mutableStateOf(false)

    /**
     * 重组计数。控制器内部集合非 Compose 可观察，靠它与
     * controller.revision 一起订阅变化；递增位置与拆分前逐一对应，
     * 保存发起、完成、无请求分支各加几次不合并。
     */
    var version by mutableIntStateOf(0)

    fun bumpVersion() {
        version++
    }
}

/**
 * 骰子洗牌未锁部位点击判定（Issue #520）：保存中短路优先；
 * 换了几件如实报数，锁定的没动；一件没换时区分全锁定与
 * 无备选，文案与扇形/顶栏入口一致。
 */
fun shuffleUnlockedNotice(controller: MatchController, saving: Boolean): String {
    if (saving) return "正在收藏，稍等一下再洗牌。"
    val changed = controller.shuffleUnlocked()
    return when {
        changed > 0 -> "已洗牌换了 $changed 件，锁定的没动。"
        controller.selectedCount > 0 &&
            controller.lockedCount == controller.selectedCount ->
            "都锁定了，先取消一件的锁定再洗牌。"
        else -> "没有可洗牌的单品，同部位要有备选才能换。"
    }
}

/**
 * AI 补全结果提示（Issue #344）：四分支顺序与文案逐字保留，
 * 缺口部位按部位顺序顿号拼接。
 */
fun completeNotice(outcome: MatchCompleteOutcome): String = when {
    outcome.changed && outcome.missingSlots.isEmpty() ->
        "已补全空位，已选的单品没动。"
    outcome.changed ->
        "补上了能补的空位，" +
            outcome.missingSlots.joinToString("、") { it.label } +
            "还没有可补的单品。"
    outcome.missingSlots.isEmpty() ->
        "已经选齐了，想换一件横滑部位带或长按选动作。"
    else ->
        outcome.missingSlots.joinToString("、") { it.label } +
            "还没有可补的单品，先录入或手动挑选。"
}

/**
 * 保存点击无请求分支提示（Issue #344）：stateBeforeBegin 是
 * beginSave 调用前读到的保存状态，无请求时按旧状态提示，
 * 不读调用后的状态。
 */
fun saveNoRequestNotice(stateBeforeBegin: MatchSaveState): String =
    when (stateBeforeBegin) {
        is MatchSaveState.Saved -> "已收藏，可在收藏里查看。"
        is MatchSaveState.Saving -> "正在收藏，稍等一下。"
        else -> "先选一件单品，再收藏搭配。"
    }

/**
 * 锁定/解锁统一命令（Issue #550）：扇形滑选、卡角标点按、
 * 空位角标、读屏自定义动作共用同一入口，显式按当前锁态
 * 派发目标值，不靠调用方猜测。空部位（非亲手留空）先选
 * 一件再锁定；保存中 setLocked 拒绝并如实提示。返回文案
 * 走顶部浮层，与今日长按切换同口径一步反馈。
 */
fun toggleMatchLockNotice(controller: MatchController, slot: MatchSlot): String {
    val item = controller.itemOf(slot)
    return when {
        item == null && !controller.isExplicitEmpty(slot) ->
            "${slot.label}还没有单品，先选一件再锁定。"
        controller.isLocked(slot) &&
            controller.setLocked(slot, locked = false) ->
            "已解锁${slot.label}，洗牌和 AI 补全可以换它。"
        !controller.isLocked(slot) &&
            controller.setLocked(slot, locked = true) ->
            "已锁定${slot.label}，洗牌和 AI 补全不会动它，点锁角标可解锁。"
        else -> "${slot.label}暂时改不了锁定，正在收藏时稍等一下再试。"
    }
}
