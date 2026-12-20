package com.wenwen.wardrobe.ui.flowedit

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.Subcategory
import com.wenwen.wardrobe.domain.model.TagParamField
import com.wenwen.wardrobe.domain.model.markIdentityEdited


/**
 * 20 编辑 + 21 定版确认的状态与纯逻辑（Issue #87）。
 * 状态四态、身体信息与 22 失效搭配已随减法删除（Issue #132）：
 * 编辑只维护名称等基本标签，收藏引用已删单品在收藏/喜欢页直接提示移除。
 * 20 编辑即时生效可撤销，底部完成返回，无保存钮，不存草稿；
 * 换图/删除入口，删除先确认、删后可撤销。
 * 21 试穿只定版一套；AI 理由一句话；部位清单逐件核对；
 * 就穿这套记入穿着记录（只作后台信号），误确认可纠正；再换一套回搭配。
 * 本文件不碰数据层；导航与穿着记录写入在宿主层接线。
 */

// ---------------------------------------------------------------- 20 编辑

/** 20 页可编辑单品的界面数据。含结构化标签参数，不含尺码、状态、存放位置。 */
data class EditableItem(
    val id: String,
    val name: String,
    val categoryLabel: String,
    val seasonLabel: String,
    val photoLabel: String = "",
    val category: Category? = null,
    val seasons: Set<Season> = emptySet(),
    val tagParams: ItemTagParams? = null,
    /**
     * 参数是否由真实单品带入或朋友改过。为真时 tagParams 为空表示
     * 主动清空（含撤销回空），回写必须写空；为假表示本会话没提供
     * 参数，回写保留库里原值。
     */
    val hasTagParams: Boolean = false,
    /** 季节是否由真实单品带入或朋友改过；为真时空集合表示撤销回空，回写写空。 */
    val hasSeasons: Boolean = false,
    /** 真实照片哈希（Issue #239）：编辑页显真照片、换图回写落库。 */
    val photoHash: String? = null,
    /**
     * 照片是否由真实单品带入或朋友换过。为真时 photoHash 为空表示
     * 原本没照片或撤销回没照片，回写必须写空；为假保留库里原值。
     */
    val hasPhoto: Boolean = false,
)

sealed interface EditUiState {
    data object Loading : EditUiState

    /** 单品已不存在（被删或数据失效）：不假装能编辑，返回来源。 */
    data object Missing : EditUiState

    data class Error(val message: String) : EditUiState

    data class Content(
        val item: EditableItem,
    ) : EditUiState
}

/**
 * 20 页控制器。改动即时生效，每次改动记上一步快照供撤销；
 * 删除先确认，执行后同样可撤销。
 * 保存失败（[failNextSave] 模拟数据层失败）时保留当前输入与原选择，
 * 只提示重试，不回滚已生效的其它改动。
 */
class EditItemController(
    initialItem: EditableItem,
) {
    var item: EditableItem = initialItem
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
        val deleted: Boolean,
        val label: String,
    )

    private fun snapshot(label: String) {
        undoSnapshot = Snapshot(item, deleted, label)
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
        item = item.copy(
            name = trimmed,
            tagParams = item.tagParams.markIdentityEdited(
                TagParamField.NAME, System.currentTimeMillis(),
            ),
            hasTagParams = true,
        )
        message = "已改名为「$trimmed」，可撤销"
        return true
    }

    /** 品类拉框选定，即时生效可撤销。子品类来源记朋友修改。 */
    fun updateCategory(category: Category, label: String, subcategory: Subcategory?) {
        if (deleted) return
        snapshot("改品类")
        val editedAt = System.currentTimeMillis()
        val params = (item.tagParams ?: ItemTagParams()).withUserEdit(
            TagParamField.SUBCATEGORY, editedAt,
        ) { it.copy(subcategory = subcategory) }
            .withIdentityEdit(TagParamField.CATEGORY, editedAt)
        item = item.copy(
            category = category, categoryLabel = label,
            tagParams = params, hasTagParams = true,
        )
        message = "品类已改成$label，可撤销"
    }

    /** 季节胶囊切换，即时生效可撤销。季节不许清空，清空保留原季节并提示。 */
    fun toggleSeason(season: Season, seasonLabel: String): Boolean {
        if (deleted) return false
        val next = if (season in item.seasons) item.seasons - season else item.seasons + season
        if (next.isEmpty()) {
            message = "季节至少留一个，已保留原季节"
            return false
        }
        snapshot("改季节")
        item = item.copy(
            seasons = next,
            hasSeasons = true,
            seasonLabel = seasonLabel,
            tagParams = item.tagParams.markIdentityEdited(
                TagParamField.SEASONS, System.currentTimeMillis(),
            ),
            hasTagParams = true,
        )
        message = "季节已更新，可撤销"
        return true
    }

    /** 自动标签胶囊或更多参数改一项，即时生效可撤销。 */
    fun updateTagParams(params: ItemTagParams) {
        if (deleted) return
        snapshot("改标签")
        item = item.copy(tagParams = params, hasTagParams = true)
        message = "标签已更新，可撤销"
    }

    /**
     * 换照片选完并落盘后调用（Issue #239）：新照片哈希即时生效可撤销，
     * 撤销快照带旧哈希，回写把旧哈希写回库；旧照片文件不删，
     * 撤销和其它单品共享同一哈希时都还能用。
     */
    fun replacePhoto(photoHash: String) {
        if (deleted) return
        snapshot("换照片")
        item = item.copy(
            photoLabel = "已录入照片",
            photoHash = photoHash,
            hasPhoto = true,
        )
        message = "照片已更换，可撤销"
    }

    /** 删除先确认。确认后标记已删除，已保存的搭配不删，收藏里会提示移除。 */
    fun confirmDelete() {
        if (deleted) return
        snapshot("删除")
        deleted = true
        message = "已删除「${item.name}」，已保存的搭配不会被删，可撤销"
    }

    /** 界面提示（未选新照片等）：不动数据，只播报。 */
    fun note(text: String) {
        message = text
    }

    /** 数据层保存失败：保留当前输入与原选择，只提示重试失败件。 */
    fun onSaveFailed(reason: String) {
        message = "保存失败：$reason。已保留当前修改，可重试"
    }

    /** 撤销上一步改动（含删除）。 */
    fun undo(): Boolean {
        val snapshot = undoSnapshot ?: return false
        item = snapshot.item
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
    /** 真实照片哈希（Issue #233），定版预览拼真照片，缺图给补照片入口。 */
    val photoHash: String? = null,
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
