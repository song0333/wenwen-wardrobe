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

    /** 页面临时提示，保存与取消收藏结果都走它。 */
    var notice by mutableStateOf<String?>(null)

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
 * 搭配构建区状态（Issue #344）：AI 补全进行中与内联选择器展开
 * 部位，字段与初始值同拆分前逐一对应。协程取消时 completing
 * 不复位（无 finally），构建区销毁随组合丢弃，时机不变。
 */
class MatchBuilderViewModel {

    var completing by mutableStateOf(false)

    var pickerSlot by mutableStateOf<MatchSlot?>(null)

    /** 点同一部位收起内联选择器，点别的部位切换展开。 */
    fun togglePicker(slot: MatchSlot) {
        pickerSlot = if (pickerSlot == slot) null else slot
    }
}

/**
 * 随机换一件点击判定（Issue #344，拆分前在构建区点击回调）：
 * 保存中短路优先，不调用随机替换；成功、全锁定、无备选的
 * 判断顺序与文案逐字保留，锁定的单品永不参与替换。
 */
fun randomReplaceNotice(controller: MatchController, saving: Boolean): String =
    when {
        saving -> "正在收藏，稍等一下再换。"
        controller.randomReplaceOne() -> "已随机换一件，锁定的没动。"
        controller.selectedCount > 0 &&
            controller.lockedCount == controller.selectedCount ->
            "都锁定了，先取消一件的锁定再换。"
        else -> "没有可换的单品，同部位要有备选才能换。"
    }

/**
 * 锁定切换点击判定（Issue #344）：保存中先提示；空部位切换
 * 失败返回 null，调用方保持原提示不改；成功按新锁态生成文案。
 */
fun toggleLockNotice(
    controller: MatchController,
    slot: MatchSlot,
    saving: Boolean,
): String? = when {
    saving -> "正在收藏，稍等一下再改锁定。"
    controller.toggleLock(slot) ->
        if (controller.isLocked(slot)) {
            "已锁定${slot.label}，随机换一件不会动它。"
        } else {
            "已取消锁定${slot.label}。"
        }
    else -> null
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
        "已经选齐了，想换一件用随机换一件。"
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
