package com.wenwen.wardrobe.coordination

/**
 * B3 导航适配判定（Issue #563，契约三与契约六）。
 *
 * 只做 holder key 差集、延迟清理时机与系统返回 effect 判定：
 * 导航状态仍由宿主可保存状态单份持有，WenwenNavigator 仍是
 * 导航命令执行者，本类不另存一份导航栈副本。切 Tab 不清状态，
 * 栈里明确移除的页面才进待清理集，转场结束后再真正 removeState。
 */
object NavigationAdapter {

    /**
     * 导航变更后新增的待清理 holder key：旧栈有、新栈没有的
     * key。切 Tab 时全部栈保留，差集为空，不清任何页面状态。
     */
    fun removedHolderKeys(
        oldKeys: Set<String>,
        newKeys: Set<String>,
    ): Set<String> = oldKeys - newKeys

    /**
     * 本轮可以真正清理的 key：转场进行中不清（退出帧的
     * SaveableStateProvider 还活着，删了会被重新保存回来）；
     * 转场结束后只删已不在当前全部栈中的待清理 key。
     */
    fun removableKeys(
        pendingRemoval: Set<String>,
        currentKeys: Set<String>,
        transitionRunning: Boolean,
    ): Set<String> =
        if (transitionRunning) {
            emptySet()
        } else {
            pendingRemoval - currentKeys
        }

    /**
     * 清理后剩余的待清理集：转场进行中原样保留；转场结束后
     * 本轮待清理集整体清空，仍在当前栈中的 key 是活页面，
     * 不继续挂待清理，将来真移除时由差集重新登记。
     */
    fun pendingAfterCleanup(
        pendingRemoval: Set<String>,
        transitionRunning: Boolean,
    ): Set<String> =
        if (transitionRunning) pendingRemoval else emptySet()

    /**
     * 系统返回判定：闸门拒绝不导航不清上下文；放行时选择器页
     * 先清上下文再退栈，其余页直接退栈。与 reducer 的
     * BackRequested 事件同一口径，宿主按 effect 顺序执行。
     */
    fun backEffects(
        currentRouteName: String,
        guardAccepted: Boolean,
    ): List<AppEffect> = AppReducer.reduce(
        AppState(),
        AppEvent.BackRequested(currentRouteName, guardAccepted),
    ).effects
}
