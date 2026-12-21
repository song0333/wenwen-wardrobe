package com.wenwen.wardrobe.ui.flowedit

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.IdGenerator
import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.domain.model.PhotoKind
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
    /** 全部角度图按顺序（Issue #270）；宿主观察照片流注入，演示为空。 */
    val photos: List<ItemPhoto> = emptyList(),
    /** 照片组是否由真实单品带入；为假时回写不携带照片组，保留库里原组。 */
    val hasPhotos: Boolean = false,
    /**
     * 本会话是否改过照片组。只有改过才整组回写，未改照片的改名等
     * 不携带旧照片快照，避免覆盖别处刚完成的照片操作（Issue #270）。
     */
    val photosDirty: Boolean = false,
    /**
     * 进入编辑时照片组的签名（Issue #270）。整组回写前宿主与库里
     * 当前组比对：别处已改组则保留最新组，不用旧快照覆盖。
     */
    val photosBaseSignature: String? = null,
)

/**
 * 季节摘要（Issue #366）：四季全选或 ALL_SEASON 显示「四季皆宜」，
 * 未选显示「未设置」，其余按春夏秋冬固定顺序。数据仍是四选项集合，
 * 不存独立摘要值；编辑态仍是春夏秋冬四勾选项。
 */
fun seasonSummaryLabel(seasons: Set<Season>): String {
    val four = listOf(Season.SPRING, Season.SUMMER, Season.AUTUMN, Season.WINTER)
    if (Season.ALL_SEASON in seasons || seasons.containsAll(four)) return "四季皆宜"
    val picked = four.filter { it in seasons }
    if (picked.isEmpty()) return "未设置"
    return picked.joinToString("、") {
        when (it) {
            Season.SPRING -> "春季"
            Season.SUMMER -> "夏季"
            Season.AUTUMN -> "秋季"
            Season.WINTER -> "冬季"
            Season.ALL_SEASON -> "四季皆宜"
        }
    }
}

/** 照片组签名：顺序、哈希、封面、说明与种类任一变化都不同。 */
fun photoGroupSignature(photos: List<ItemPhoto>): String =
    photos.sortedBy { it.sortOrder }.joinToString("|") {
        "${it.id}:${it.photoHash}:${it.isCover}:${it.caption}:${it.kind}"
    }

/**
 * 整组回写冲突判定（Issue #270）：库里当前组与进入编辑时的基线不同，
 * 且既不是本次要写的组、也不是本会话上一笔自己写的组，才是别处改的。
 * 基线非空而当前组被别处删空同样是冲突，不许旧快照把照片写复活；
 * 基线与当前都为空（老单品尚无照片行）不算冲突，首次建组照常回写。
 * 无基线（演示或旧入口）不判定冲突。
 */
fun isPhotoGroupConflict(
    baseSignature: String?,
    currentGroup: List<ItemPhoto>,
    photosToWrite: List<ItemPhoto>,
    lastWrittenSignature: String?,
): Boolean {
    if (baseSignature == null) return false
    val currentSignature = photoGroupSignature(currentGroup)
    return currentSignature != baseSignature &&
        currentSignature != photoGroupSignature(photosToWrite) &&
        currentSignature != lastWrittenSignature
}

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
            // 摘要由集合统一生成（Issue #366），不信任调用方拼的顺序。
            seasonLabel = seasonSummaryLabel(next),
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
     * 撤销和其它单品共享同一哈希时都还能用。多图时只换封面行哈希，
     * 角度图保留；新哈希已是角度图则改设它为封面（Issue #270）。
     */
    fun replacePhoto(photoHash: String) {
        if (deleted) return
        val photos = currentPhotos()
        if (photos.isEmpty()) {
            snapshot("换照片")
            item = item.copy(
                photoLabel = "已录入照片",
                photoHash = photoHash,
                hasPhoto = true,
            )
            message = "照片已更换，可撤销"
            return
        }
        val dup = photos.firstOrNull { it.photoHash == photoHash }
        val next = if (dup != null) {
            photos.map { it.copy(isCover = it.id == dup.id) }
        } else {
            photos.map {
                if (it.isCover) {
                    // 换了照片内容，旧角度说明不再可信，一并清掉不冒充。
                    it.copy(photoHash = photoHash, caption = null, kind = PhotoKind.UNKNOWN)
                } else {
                    it
                }
            }
        }
        applyPhotos(next, "换照片", "封面照片已更换，角度图保留，可撤销")
    }

    /** 每件最多照片张数，与导入 v2 口径一致（Issue #268）。 */
    val maxPhotos: Int get() = MAX_PHOTOS

    /** 当前照片组；组为空但有封面哈希时合成一行封面，整组回写不丢封面。 */
    private fun currentPhotos(): List<ItemPhoto> {
        if (item.photos.isNotEmpty()) return item.photos
        val hash = item.photoHash?.takeIf { it.isNotBlank() } ?: return emptyList()
        return listOf(
            ItemPhoto(
                id = IdGenerator.newId(), itemId = item.id, photoHash = hash,
                sortOrder = 1000, isCover = true,
            ),
        )
    }

    /**
     * 照片组改动统一落点：重排 sortOrder、同步封面哈希、记撤销快照。
     * Issue #366 定版第一张即封面：封面归一到第一张，isCover 只标
     * 第一张，编辑轮播、详情与列表共用同一组顺序与封面哈希。
     * 存量封面不在第一张时，下一次照片组改动一并归一落库。
     */
    private fun applyPhotos(next: List<ItemPhoto>, label: String, doneMessage: String) {
        snapshot(label)
        val coverFirst = next.sortedByDescending { it.isCover }
        val normalized = coverFirst.mapIndexed { index, photo ->
            photo.copy(sortOrder = (index + 1) * 1000, isCover = index == 0)
        }
        val cover = normalized.first()
        item = item.copy(
            photos = normalized,
            hasPhotos = true,
            photosDirty = true,
            photoHash = cover.photoHash,
            hasPhoto = true,
            photoLabel = "已录入照片",
        )
        message = doneMessage
    }

    /**
     * 加角度图（Issue #270）：新图排在末尾不抢封面；同件重复哈希跳过
     * 并明示；补到 [MAX_PHOTOS] 张为止，超出的不加并明示。返回实际加入张数。
     */
    fun addPhotos(hashes: List<String>): Int {
        if (deleted) return 0
        val photos = currentPhotos()
        val existing = photos.map { it.photoHash }.toSet()
        val fresh = hashes.filter { it.isNotBlank() && it !in existing }.distinct()
        val room = (MAX_PHOTOS - photos.size).coerceAtLeast(0)
        val accepted = fresh.take(room)
        if (accepted.isEmpty()) {
            message = when {
                photos.size >= MAX_PHOTOS ->
                    "最多 $MAX_PHOTOS 张照片，先删一张再加"
                fresh.isEmpty() && hashes.isNotEmpty() ->
                    "选的照片已经在这件里了，没有重复添加"
                else -> "还没选新照片，原照片保留"
            }
            return 0
        }
        val added = accepted.mapIndexed { index, hash ->
            ItemPhoto(
                id = IdGenerator.newId(), itemId = item.id, photoHash = hash,
                sortOrder = (photos.size + index + 1) * 1000,
                isCover = photos.isEmpty() && index == 0,
            )
        }
        val skippedDup = hashes.size - fresh.size
        val skippedOver = fresh.size - accepted.size
        val notes = buildList {
            if (skippedDup > 0) add("$skippedDup 张已在这件里跳过")
            if (skippedOver > 0) add("超出 $MAX_PHOTOS 张的 $skippedOver 张没加")
        }
        applyPhotos(
            photos + added, "加照片",
            "已加 ${accepted.size} 张照片" +
                (if (notes.isEmpty()) "" else "，" + notes.joinToString("，")) +
                "，可撤销",
        )
        return accepted.size
    }

    /** 删一张角度图；最后一张被拦，删封面按顺序递补并提示新封面。 */
    fun removePhoto(photoId: String): Boolean {
        if (deleted) return false
        val photos = currentPhotos()
        val target = photos.firstOrNull { it.id == photoId } ?: return false
        if (photos.size <= 1) {
            message = "最后一张照片不能删，先加一张再删"
            return false
        }
        val remaining = photos.filter { it.id != photoId }
        val next = if (target.isCover) {
            remaining.mapIndexed { index, photo ->
                photo.copy(isCover = index == 0)
            }
        } else {
            remaining
        }
        val newCover = next.first { it.isCover }
        applyPhotos(
            next, "删照片",
            if (target.isCover) {
                "封面已删，新封面是${photoDisplayName(newCover, next)}，可撤销"
            } else {
                "已删一张照片，可撤销"
            },
        )
        return true
    }

    /** 设封面；已是封面不重复记撤销。 */
    fun setCover(photoId: String): Boolean {
        if (deleted) return false
        val photos = currentPhotos()
        val target = photos.firstOrNull { it.id == photoId } ?: return false
        if (target.isCover) {
            message = "这张已经是封面了"
            return false
        }
        applyPhotos(
            photos.map { it.copy(isCover = it.id == photoId) },
            "设封面", "已设为封面并移到第一张，衣橱和搭配里都显示这张，可撤销",
        )
        return true
    }

    /** 左右移一位排序，无障碍兜底拖动；到边不动并明示。 */
    fun movePhoto(photoId: String, delta: Int): Boolean {
        if (deleted) return false
        val photos = currentPhotos().toMutableList()
        val index = photos.indexOfFirst { it.id == photoId }
        if (index < 0) return false
        val target = index + delta
        if (target !in photos.indices) {
            message = if (delta < 0) "已经是第一张了" else "已经是最后一张了"
            return false
        }
        val moved = photos.removeAt(index)
        photos.add(target, moved)
        // 第一张即封面（Issue #366）：排序后新第一张成为封面，
        // 封面变化时明说，不让用户以为只是换了顺序。
        val coverChanged = photos.first().id !=
            currentPhotos().firstOrNull { it.isCover }?.id
        val reordered = photos.mapIndexed { i, photo ->
            photo.copy(isCover = i == 0)
        }
        applyPhotos(
            reordered, "排序",
            if (coverChanged) {
                "照片顺序已更新，第一张已成为封面，可撤销"
            } else {
                "照片顺序已更新，可撤销"
            },
        )
        return true
    }

    /** 改角度说明与种类；说明去空白、超 30 字被拦不落库。 */
    fun updateCaption(photoId: String, caption: String?, kind: PhotoKind): Boolean {
        if (deleted) return false
        val trimmed = caption?.trim()?.takeIf { it.isNotEmpty() }
        if ((trimmed?.length ?: 0) > MAX_CAPTION_LENGTH) {
            message = "角度说明最长 $MAX_CAPTION_LENGTH 字，已保留原说明"
            return false
        }
        val photos = currentPhotos()
        if (photos.none { it.id == photoId }) return false
        applyPhotos(
            photos.map {
                if (it.id == photoId) it.copy(caption = trimmed, kind = kind) else it
            },
            "改角度", "角度说明已更新，可撤销",
        )
        return true
    }

    companion object {
        const val MAX_PHOTOS = 9
        const val MAX_CAPTION_LENGTH = 30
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
        val photosChanged = snapshot.item.photos != item.photos ||
            snapshot.item.photoHash != item.photoHash
        item = if (photosChanged && snapshot.item.photos.isNotEmpty()) {
            // 撤销照片改动必须整组回写恢复，不能因快照里 dirty 为假
            // 只改界面不改库（Issue #270）。
            snapshot.item.copy(hasPhotos = true, photosDirty = true)
        } else {
            snapshot.item
        }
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

/** 照片在提示文案里的叫法：有角度说明用说明，没有用第几张。 */
fun photoDisplayName(photo: ItemPhoto, photos: List<ItemPhoto>): String {
    val caption = photo.caption?.takeIf { it.isNotBlank() }
    if (caption != null) return "「$caption」"
    val index = photos.indexOfFirst { it.id == photo.id }
    return if (index >= 0) "第 ${index + 1} 张" else "这张"
}

/** 照片种类日常话标签，详情/编辑共用。 */
fun PhotoKind.label(): String = when (this) {
    PhotoKind.FLAT -> "平面图"
    PhotoKind.WORN -> "上身图"
    PhotoKind.DETAIL -> "细节图"
    PhotoKind.UNKNOWN -> "未标注"
}
