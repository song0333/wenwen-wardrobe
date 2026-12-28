package com.wenwen.wardrobe.coordination

/**
 * B3 锁态跨页门（Issue #563，契约五）。
 *
 * 只做锁态跨页入口与选择器写回的判定与提示文案：目标单品解析
 * 顺序、预锁定成功与失败落点、选择器提交校验、留空与换件提示。
 * MatchController 仍是锁态唯一写入权威，本类不持有锁态副本；
 * 今日槽位锁与搭配部位锁不互通（#552 未裁决，本轮不打通）。
 */
object LockGate {

    /** 预锁定入口来源：衣橱围绕它与详情用它搭一套口径差异。 */
    enum class EntrySource { WardrobeAround, DetailUse, CategoryUse }

    /** 预锁定判定结果，宿主据此执行 controller 与导航命令。 */
    sealed interface PreLockDecision {
        /** 目标件解析不到，留在当前页明示，不切页。 */
        data class NotSynced(val message: String) : PreLockDecision

        /**
         * 可以预锁定：宿主执行 selectAndLock，衣橱围绕与类别
         * 二级页入口成功后 aroundSlot 只补空位，详情入口不补。
         * 类别入口（Issue #669）成功后直达试穿预览，只保留
         * 本件锁定、其他部位可换，宿主落点回调决定去向。
         */
        data class Attempt(val fillAroundSlot: Boolean) : PreLockDecision

        /** selectAndLock 失败（保存中），留在当前页明示。 */
        data class SavingBlocked(val message: String) : PreLockDecision

        /** 预锁定成功，切搭配页并浮层明示已锁定。 */
        data class Locked(val notice: String) : PreLockDecision

        /** 包、配饰和其他不进搭配页（Issue #597），留在当前页明示。 */
        data class NotInMatch(val message: String) : PreLockDecision
    }

    const val NOT_SYNCED_MESSAGE: String = "这件衣服还没同步好，稍后再试。"
    const val SAVING_MESSAGE: String = "搭配正在保存，这件没能换上，稍后再试。"
    const val NOT_IN_MATCH_MESSAGE: String =
        "包和配饰不进搭配页了，衣橱里照常能看。"

    /** 隐式锁定到达明示文案（Issue #550）。 */
    fun lockedNotice(itemName: String): String =
        "已锁定${itemName}，洗牌和 AI 补全不会动它，点锁角标可解锁。"

    /**
     * 预锁定第一段判定：目标件是否解析到。解析顺序（候选池、
     * Room 回退、详情演示件）由宿主完成，这里只判有无与入口差异。
     */
    fun preLockAttempt(
        source: EntrySource,
        itemResolved: Boolean,
        inMatchSlots: Boolean = true,
    ): PreLockDecision =
        if (!itemResolved) {
            PreLockDecision.NotSynced(NOT_SYNCED_MESSAGE)
        } else if (!inMatchSlots) {
            PreLockDecision.NotInMatch(NOT_IN_MATCH_MESSAGE)
        } else {
            PreLockDecision.Attempt(
                fillAroundSlot = source != EntrySource.DetailUse,
            )
        }

    /** 预锁定第二段判定：selectAndLock 结果转落点与提示。 */
    fun preLockResult(
        itemName: String,
        selectAndLockSucceeded: Boolean,
    ): PreLockDecision =
        if (selectAndLockSucceeded) {
            PreLockDecision.Locked(lockedNotice(itemName))
        } else {
            PreLockDecision.SavingBlocked(SAVING_MESSAGE)
        }

    /** 选择器提交校验结果。 */
    sealed interface SelectorSubmitDecision {
        /** 校验通过，宿主执行 replace 并清理草稿与上下文。 */
        data object Proceed : SelectorSubmitDecision

        /** 校验不通过，拒绝回写，草稿与上下文保留。 */
        data class Reject(val reason: Reason) : SelectorSubmitDecision

        enum class Reason {
            /** 提交携带锁定集合与当前锁定集合不一致。 */
            LockSetChanged,

            /** 选中件解析不到。 */
            ItemMissing,

            /** 生产会话选中件已不在 Room 列表。 */
            ItemDeleted,

            /** 配饰槽不进搭配（Issue #597），旧选择器上下文也不回写。 */
            NotInMatch,
        }
    }

    /**
     * 选择器提交校验。注意现状没有进入快照：比较的是提交携带
     * 集合与宿主现算集合，契约五按现状冻结，不在本轮补快照。
     */
    fun selectorSubmit(
        submittedLockedItemIds: Set<String>,
        currentLockedItemIds: Set<String>,
        itemResolved: Boolean,
        demoSession: Boolean,
        stillInWardrobe: Boolean,
        inMatchSlots: Boolean = true,
    ): SelectorSubmitDecision = when {
        // 配饰选择器提交防御（Issue #597）：入口已拦，旧上下文恢复也不回写。
        !inMatchSlots ->
            SelectorSubmitDecision.Reject(
                SelectorSubmitDecision.Reason.NotInMatch,
            )
        submittedLockedItemIds != currentLockedItemIds ->
            SelectorSubmitDecision.Reject(
                SelectorSubmitDecision.Reason.LockSetChanged,
            )
        !itemResolved ->
            SelectorSubmitDecision.Reject(
                SelectorSubmitDecision.Reason.ItemMissing,
            )
        !demoSession && !stillInWardrobe ->
            SelectorSubmitDecision.Reject(
                SelectorSubmitDecision.Reason.ItemDeleted,
            )
        else -> SelectorSubmitDecision.Proceed
    }

    /** 选择器锁态行可用条件：部位有件或亲手留空。 */
    fun targetLockAvailable(
        hasItem: Boolean,
        explicitEmpty: Boolean,
    ): Boolean = hasItem || explicitEmpty

    /** 亲手换件后仍锁定提示；未锁定返回空，不弹浮层。 */
    fun replaceNotice(
        itemName: String,
        slotLabel: String,
        stillLocked: Boolean,
    ): String? =
        if (stillLocked) {
            "已换上${itemName}，${slotLabel}仍锁定，点锁角标可解锁。"
        } else {
            null
        }

    /** 亲手留空后仍锁定提示；未锁定返回空，不弹浮层。 */
    fun leaveEmptyNotice(
        slotLabel: String,
        stillLocked: Boolean,
    ): String? =
        if (stillLocked) {
            "已留空，${slotLabel}仍锁定，AI 补全不会填，点锁角标可解锁。"
        } else {
            null
        }
}
