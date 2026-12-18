package com.wenwen.wardrobe.ui.flowedit

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemStatus

/**
 * 20 编辑与身体信息 + 21 定版确认 + 22 失效搭配处理的状态与纯逻辑（Issue #87）。
 *
 * 规则来源 docs/FLOW-DESIGN-SPEC.md 20/21/22 节与通用规则：
 * 20 编辑即时生效可撤销，底部完成返回，无保存钮，不存草稿；
 * 换图/删除入口，删除先确认、删后可撤销；四态单选；
 * 身体信息身高体重单位校验，只存本机可清空，清空后尺码建议停用；
 * 单品缺尺码字段不虚构（本包不出现尺码字段）。
 * 21 试穿只定版一套；AI 理由一句话；部位清单逐件核对；
 * 就穿这套记入穿着记录，误确认可在今日页纠正；再换一套回搭配；
 * 生成 30 秒提示、60 秒超时，失败保留平铺重试；
 * 定版成功与试穿失败分开展示，不互相拖回滚。
 * 22 单品不可穿/删除不删搭配与计划；受影响周计划收藏明示；
 * 换一件进选择器，AI 补相近一件，或保留等恢复；
 * 已修复与仍不可用分列，全部修复才恢复可用；搭配已不存在返回来源列表。
 * 通用：失败保留输入与原选择，只重试失败件；部分成功分列不整批回滚。
 *
 * 本文件不碰数据层；导航与穿着记录写入在宿主层接线（WenwenApp 与
 * FinalizeWearRecorder）。生产默认不塞演示数据，
 * 演示数据只由测试与证据截图注入。
 */

/** 单品四态中文名。定版：可穿、洗衣中、已收纳、待修补，无待洗/闲置态。 */
fun ItemStatus.flowLabel(): String = when (this) {
    ItemStatus.WEARABLE -> "可穿"
    ItemStatus.WASHING -> "洗衣中"
    ItemStatus.STORED -> "已收纳"
    ItemStatus.NEEDS_REPAIR -> "待修补"
}

/** 保留等恢复的文案按状态区分（FLOW 规范双会话清单 A）。 */
fun ItemStatus.keepWaitingLabel(): String = when (this) {
    ItemStatus.WEARABLE -> "先保留"
    ItemStatus.WASHING -> "先保留，等洗好"
    ItemStatus.STORED -> "先保留，等取出"
    ItemStatus.NEEDS_REPAIR -> "先保留，等修好"
}

// ---------------------------------------------------------------- 20 编辑

/** 身体信息，只存本机。两项都可空，填了才参与尺码建议。 */
data class BodyInfo(
    val heightCm: Int? = null,
    val weightKg: Int? = null,
) {
    val isEmpty: Boolean get() = heightCm == null && weightKg == null

    /** 尺码建议只在身高体重齐全时可用，清空后停用。 */
    val sizeAdviceEnabled: Boolean get() = heightCm != null && weightKg != null

    fun displayText(): String = when {
        heightCm != null && weightKg != null -> "$heightCm cm · $weightKg kg"
        heightCm != null -> "$heightCm cm"
        weightKg != null -> "$weightKg kg"
        else -> "未填写"
    }
}

object BodyInfoValidation {
    const val MIN_HEIGHT_CM = 80
    const val MAX_HEIGHT_CM = 250
    const val MIN_WEIGHT_KG = 20
    const val MAX_WEIGHT_KG = 300

    /**
     * 单位校验：输入按 cm / kg 解析。空输入表示该项不填，合法；
     * 非数字或超出合理范围返回错误文案，调用方保留原输入不清空。
     */
    fun parse(heightText: String, weightText: String): Result<BodyInfo> {
        val height = parseField(heightText, "身高", "cm", MIN_HEIGHT_CM, MAX_HEIGHT_CM)
            .getOrElse { return Result.failure(it) }
        val weight = parseField(weightText, "体重", "kg", MIN_WEIGHT_KG, MAX_WEIGHT_KG)
            .getOrElse { return Result.failure(it) }
        return Result.success(BodyInfo(height, weight))
    }

    private fun parseField(
        text: String,
        name: String,
        unit: String,
        min: Int,
        max: Int,
    ): Result<Int?> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return Result.success(null)
        val value = trimmed.toIntOrNull()
            ?: return Result.failure(IllegalArgumentException("${name}请填数字，单位 $unit"))
        if (value !in min..max) {
            return Result.failure(
                IllegalArgumentException("${name}应在 $min–$max $unit 之间，请检查单位"),
            )
        }
        return Result.success(value)
    }
}

/** 20 页可编辑单品的界面数据。尺码字段缺失不虚构，这里不出现尺码。 */
data class EditableItem(
    val id: String,
    val name: String,
    val categoryLabel: String,
    val seasonLabel: String,
    val status: ItemStatus = ItemStatus.WEARABLE,
    val photoLabel: String = "",
)

sealed interface EditUiState {
    data object Loading : EditUiState

    /** 单品已不存在（被删或数据失效）：不假装能编辑，返回来源。 */
    data object Missing : EditUiState

    data class Error(val message: String) : EditUiState

    data class Content(
        val item: EditableItem,
        val bodyInfo: BodyInfo = BodyInfo(),
    ) : EditUiState
}

/**
 * 20 页控制器。改动即时生效，每次改动记上一步快照供撤销；
 * 删除与清空身体信息先确认，执行后同样可撤销。
 * 保存失败（[failNextSave] 模拟数据层失败）时保留当前输入与原选择，
 * 只提示重试，不回滚已生效的其它改动。
 */
class EditItemController(
    initialItem: EditableItem,
    initialBodyInfo: BodyInfo = BodyInfo(),
) {
    var item: EditableItem = initialItem
        private set
    var bodyInfo: BodyInfo = initialBodyInfo
        private set

    /** 删除已确认执行。撤销前界面显示已删除态，不再允许编辑。 */
    var deleted: Boolean = false
        private set

    /** 状态提示文案，liveRegion 播报。 */
    var message: String? = null
        private set

    /** 最近一次改动的撤销快照，只记上一步。 */
    private var undoSnapshot: Snapshot? = null
    val canUndo: Boolean get() = undoSnapshot != null

    private data class Snapshot(
        val item: EditableItem,
        val bodyInfo: BodyInfo,
        val deleted: Boolean,
        val label: String,
    )

    private fun snapshot(label: String) {
        undoSnapshot = Snapshot(item, bodyInfo, deleted, label)
    }

    /** 改名即时生效。空名不生效，保留原名并提示。 */
    fun rename(newName: String): Boolean {
        if (deleted) return false
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) {
            message = "名称不能为空，已保留原名"
            return false
        }
        if (trimmed == item.name) return true
        snapshot("改名")
        item = item.copy(name = trimmed)
        message = "已改名为「$trimmed」，可撤销"
        return true
    }

    /** 四态单选即时生效。改成不可穿会让相关搭配走 22 页提示，不静默删除。 */
    fun changeStatus(status: ItemStatus) {
        if (deleted || status == item.status) return
        snapshot("改状态")
        item = item.copy(status = status)
        message = if (status == ItemStatus.WEARABLE) {
            "已改为可穿，可撤销"
        } else {
            "已改为${status.flowLabel()}，相关搭配会提示调整，不会被删，可撤销"
        }
    }

    /** 换图入口选完新图后调用，即时生效可撤销。 */
    fun replacePhoto(photoLabel: String) {
        if (deleted) return
        snapshot("换照片")
        item = item.copy(photoLabel = photoLabel)
        message = "照片已更换，可撤销"
    }

    /** 删除先确认。确认后标记已删除，搭配与计划不删，走 22 页提示修复。 */
    fun confirmDelete() {
        if (deleted) return
        snapshot("删除")
        deleted = true
        message = "已删除「${item.name}」，已保存的搭配和周计划不会被删，可撤销"
    }

    /** 身体信息保存：先过单位校验，失败保留原输入与原值。 */
    fun saveBodyInfo(heightText: String, weightText: String): Boolean {
        val parsed = BodyInfoValidation.parse(heightText, weightText)
        val value = parsed.getOrElse {
            message = it.message ?: "身体信息不合规，已保留原值"
            return false
        }
        if (value == bodyInfo) return true
        // 两项都清空等于清空身体信息，必须走二次确认的清空入口，
        // 普通保存不许绕过确认直接清掉原值。
        if (value.isEmpty && !bodyInfo.isEmpty) {
            message = "要清空身体信息请用下方清空入口，确认后尺码建议停用"
            return false
        }
        snapshot("改身体信息")
        bodyInfo = value
        message = if (value.isEmpty) {
            "身体信息已清空，尺码建议停用，可撤销"
        } else {
            "身体信息已保存，只存本机，可撤销"
        }
        return true
    }

    /** 清空身体信息（界面先二次确认）。清空后尺码建议停用。 */
    fun clearBodyInfo() {
        if (bodyInfo.isEmpty) return
        snapshot("清空身体信息")
        bodyInfo = BodyInfo()
        message = "身体信息已清空，尺码建议停用，可撤销"
    }

    /** 界面提示（未选新照片等）：不动数据，只播报。 */
    fun note(text: String) {
        message = text
    }

    /** 数据层保存失败：保留当前输入与原选择，只提示重试失败件。 */
    fun onSaveFailed(reason: String) {
        message = "保存失败：$reason。已保留当前修改，可重试"
    }

    /** 撤销上一步改动（含删除与清空）。 */
    fun undo(): Boolean {
        val snapshot = undoSnapshot ?: return false
        item = snapshot.item
        bodyInfo = snapshot.bodyInfo
        deleted = snapshot.deleted
        undoSnapshot = null
        message = "已撤销${snapshot.label}"
        return true
    }
}

// ---------------------------------------------------------------- 21 定版

/** 定版部位清单一行。默认未核对，逐件点过才算核对，不许跳过。 */
data class FinalizeSlot(
    val partLabel: String,
    val itemName: String,
    val checked: Boolean = false,
    /** 真实单品 id。为空表示未关联真实单品，确认时不许写入穿着记录。 */
    val itemId: String = "",
)

/** 试穿生成状态。失败保留平铺，定版确认不受试穿失败拖累。 */
sealed interface TryOnState {
    /** 还没开始生成，预览区显示平铺。 */
    data object FlatLay : TryOnState

    /** 生成中。elapsedSec 到 30 提示再等等，到 60 超时。 */
    data class Generating(val elapsedSec: Int = 0) : TryOnState {
        val showSlowHint: Boolean get() = elapsedSec >= SLOW_HINT_SEC
    }

    data object Ready : TryOnState

    data class Failed(val reason: String) : TryOnState

    /** 60 秒超时。保留平铺，可重试。 */
    data object Timeout : TryOnState

    companion object {
        const val SLOW_HINT_SEC = 30
        const val TIMEOUT_SEC = 60
    }
}

sealed interface FinalizeUiState {
    data object Loading : FinalizeUiState

    /** 没有可定版的搭配：空状态，回搭配页选一套。 */
    data object Empty : FinalizeUiState

    data class Error(val message: String) : FinalizeUiState

    data class Content(
        val slots: List<FinalizeSlot>,
        val aiReason: String,
        val tryOn: TryOnState = TryOnState.FlatLay,
    ) : FinalizeUiState
}

/**
 * 21 页控制器。定版确认与试穿生成两条线分开：
 * 试穿失败或超时只影响预览，定版照常记入穿着记录；
 * 误确认可纠正（撤销本次记录），纠正后回到未定版。
 */
class FinalizeController(
    initialSlots: List<FinalizeSlot>,
    val aiReason: String,
    initialTryOn: TryOnState = TryOnState.FlatLay,
) {
    init {
        // AI 理由只给一句话，与 WardrobeValidation 上限一致。
        require(aiReason.length <= 30) { "AI 理由只给一句话，最长 30 字" }
    }

    private val _slots = initialSlots.toMutableList()
    val slots: List<FinalizeSlot> get() = _slots.toList()

    var tryOn: TryOnState = initialTryOn
        private set

    /** 已点「就穿这套」记入穿着记录。 */
    var confirmed: Boolean = false
        private set

    var message: String? = null
        private set

    /** 清单全部核对过才允许定版。 */
    val allChecked: Boolean get() = _slots.isNotEmpty() && _slots.all { it.checked }

    fun toggleSlot(index: Int) {
        // 已记入记录后清单锁定，改清单先走误确认纠正，避免记录与界面不一致。
        if (confirmed) return
        if (index !in _slots.indices) return
        _slots[index] = _slots[index].copy(checked = !_slots[index].checked)
    }

    fun startTryOn() {
        if (confirmed) return
        tryOn = TryOnState.Generating(0)
        message = "正在生成上身预览，先看平铺也可以定版"
    }

    /** 生成计时推进。满 60 秒自动超时，保留平铺。 */
    fun tickTryOn(elapsedSec: Int) {
        val current = tryOn as? TryOnState.Generating ?: return
        tryOn = if (elapsedSec >= TryOnState.TIMEOUT_SEC) {
            message = "生成超时，已保留平铺，可重试或直接定版"
            TryOnState.Timeout
        } else {
            current.copy(elapsedSec = elapsedSec)
        }
        if ((tryOn as? TryOnState.Generating)?.showSlowHint == true) {
            message = "生成有点慢，再等一会儿，平铺不受影响"
        }
    }

    fun tryOnReady() {
        if (tryOn is TryOnState.Generating) {
            tryOn = TryOnState.Ready
            message = "上身预览好了"
        }
    }

    /** 试穿失败只报预览失败，不动定版与清单。迟到失败不覆盖超时/已完成。 */
    fun tryOnFailed(reason: String) {
        if (tryOn !is TryOnState.Generating) return
        tryOn = TryOnState.Failed(reason)
        message = "上身预览没生成出来，已保留平铺，可重试或直接定版"
    }

    /** 就穿这套：记入穿着记录。清单未核对完不许确认；重复确认幂等，不重复记。 */
    fun confirm(): Boolean {
        if (confirmed) return false
        if (!allChecked) {
            message = "还有部位没核对，核对完再定版"
            return false
        }
        confirmed = true
        message = when (tryOn) {
            is TryOnState.Failed, TryOnState.Timeout ->
                "已记入穿着记录。上身预览没生成出来，不影响这套，误确认可在今日页纠正"
            else -> "已记入穿着记录，误确认可在今日页纠正"
        }
        return true
    }

    /** 外部写入失败提示：不动定版状态，只播报，保留清单可重试。 */
    fun note(text: String) {
        message = text
    }

    /** 误确认纠正：撤销本次穿着记录，回到未定版。 */
    fun correctConfirmation(): Boolean {
        if (!confirmed) return false
        confirmed = false
        message = "已纠正，本次记录已撤销"
        return true
    }
}

// ---------------------------------------------------------------- 22 失效

/** 失效搭配里的一件。deleted 为真表示单品已删除或查不到。 */
data class InvalidOutfitItem(
    val id: String,
    val name: String,
    val status: ItemStatus = ItemStatus.WEARABLE,
    val deleted: Boolean = false,
    /** 已换成的新单品名。非空表示这一件已修复。 */
    val replacedWith: String? = null,
    /** 已换成的新单品 id。身份走 id，名称只用于显示。 */
    val replacedWithId: String? = null,
    /** 品类，换一件进选择器定目标部位用。查不到单品时为空，不许猜品类。 */
    val category: Category? = null,
) {
    val isUsable: Boolean
        get() = replacedWith != null || (!deleted && status == ItemStatus.WEARABLE)

    val statusLabel: String
        get() = when {
            replacedWith != null -> "已换成「$replacedWith」"
            deleted -> "已删除"
            else -> status.flowLabel()
        }

    /** 保留文案：删除走撤销，其余按状态。 */
    val keepLabel: String
        get() = if (deleted) "先保留，撤销删除" else status.keepWaitingLabel()
}

sealed interface InvalidUiState {
    data object Loading : InvalidUiState

    /** 搭配已不存在：返回来源列表，不停在失效页。 */
    data object OutfitMissing : InvalidUiState

    data class Error(val message: String) : InvalidUiState

    data class Content(
        val items: List<InvalidOutfitItem>,
        /** 受影响明示，如「周三计划、收藏 1 套」。 */
        val affectedLabels: List<String> = emptyList(),
        /** 本会话已完成的修复，回选择器/重进 22 后仍分列展示。 */
        val repairs: List<InvalidRepair> = emptyList(),
        /** 已选保留等恢复。保留不等于修复，失效徽标仍在。 */
        val keptWaiting: Boolean = false,
        /** 宿主回填的一次性提示，如选择器取消、AI 没补上。 */
        val notice: String? = null,
    ) : InvalidUiState
}

/** 一次已完成的修复：旧单品换成新单品，id 与名称都留。 */
data class InvalidRepair(
    val oldItemId: String,
    val oldName: String,
    val newItemId: String,
    val newName: String,
)

/**
 * 22 页控制器。失效不删搭配与计划；换一件、AI 补、保留三条路；
 * 已修复与仍不可用分列，全部修复才恢复可用。
 * AI 补失败保留原选择，只重试失败件。
 */
class InvalidOutfitController(
    initialItems: List<InvalidOutfitItem>,
    val affectedLabels: List<String> = emptyList(),
    initialRepairs: List<InvalidRepair> = emptyList(),
    initialKeptWaiting: Boolean = false,
    initialMessage: String? = null,
) {
    private val _items = initialItems.toMutableList()
    val items: List<InvalidOutfitItem> get() = _items.toList()

    private val _repairs = initialRepairs.toMutableList()
    val repairs: List<InvalidRepair> get() = _repairs.toList()

    /** 已选保留等恢复。保留不删搭配，恢复可穿后自动可用。 */
    var keptWaiting: Boolean = initialKeptWaiting
        private set

    var message: String? = initialMessage
        private set

    val brokenItems: List<InvalidOutfitItem> get() = _items.filter { !it.isUsable }
    val repairedItems: List<InvalidOutfitItem>
        get() = _items.filter { it.replacedWith != null }
    val stillBrokenItems: List<InvalidOutfitItem> get() = brokenItems

    /** 全部修复（或本来就全可穿）才恢复可用。 */
    val outfitUsable: Boolean get() = _items.isNotEmpty() && brokenItems.isEmpty()

    /** 顶部提示：点名第一件失效单品，说明搭配和计划不会被删。 */
    fun bannerText(): String {
        val first = brokenItems.firstOrNull()
            ?: return "这套已经恢复可用，已保存的搭配和周计划都在。"
        val cause = if (first.deleted) {
            "「${first.name}」已被删除"
        } else {
            "「${first.name}」已改为${first.status.flowLabel()}"
        }
        return "$cause，这套暂时不能穿。已保存的搭配和周计划不会被删。"
    }

    fun affectedText(): String? =
        affectedLabels.takeIf { it.isNotEmpty() }?.joinToString("、")?.let { "受影响：$it" }

    /** 换一件：从选择器选回新单品后调用，只修这一件。 */
    fun replaceItem(id: String, newItemName: String, newItemId: String? = null): Boolean {
        if (newItemName.isBlank()) {
            message = "还没选新的，原搭配保留不改"
            return false
        }
        val index = _items.indexOfFirst { it.id == id }
        if (index < 0 || _items[index].isUsable) return false
        _repairs.add(
            InvalidRepair(id, _items[index].name, newItemId ?: "", newItemName),
        )
        _items[index] = _items[index].copy(
            replacedWith = newItemName,
            replacedWithId = newItemId,
        )
        keptWaiting = false
        message = if (outfitUsable) {
            "已换成「$newItemName」，这套恢复可用"
        } else {
            "已换成「$newItemName」，还有 ${brokenItems.size} 件不能穿"
        }
        return true
    }

    /**
     * AI 补相近一件：补第一件失效的。候选为空表示没补上，
     * 保留原搭配与原选择，可重试或改走换一件。
     */
    fun aiFill(candidateName: String?, candidateId: String? = null): Boolean {
        val target = brokenItems.firstOrNull() ?: return false
        if (candidateName.isNullOrBlank()) {
            message = "AI 没找到相近的，已保留原搭配，可重试或自己换一件"
            return false
        }
        return replaceItem(target.id, candidateName, candidateId)
    }

    /** 选择器返回没选：不改原搭配，保留原选择。 */
    fun noteReplaceCancelled(item: InvalidOutfitItem) {
        message = "还没选新的，「${item.name}」先保留原样，搭配不改"
    }

    /** 先保留等恢复。文案按第一件失效状态，删除走撤销删除。 */
    fun keepWaiting() {
        keptWaiting = true
        val first = brokenItems.firstOrNull()
        message = when {
            first == null -> "这套已经恢复可用"
            first.deleted -> "已保留这套，撤销删除后恢复可用，搭配和计划都不会被删"
            else -> "已保留这套，等${first.name}${when (first.status) {
                ItemStatus.WASHING -> "洗好"
                ItemStatus.STORED -> "取出"
                ItemStatus.NEEDS_REPAIR -> "修好"
                ItemStatus.WEARABLE -> "恢复可穿"
            }}后恢复可用"
        }
    }
}
