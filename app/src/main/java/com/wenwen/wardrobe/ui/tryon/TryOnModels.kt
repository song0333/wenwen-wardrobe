package com.wenwen.wardrobe.ui.tryon

import com.wenwen.wardrobe.data.tryon.TryOnPagePhase
import com.wenwen.wardrobe.data.tryon.TryOnPageState
import com.wenwen.wardrobe.data.tryon.TryOnPageStates
import com.wenwen.wardrobe.data.tryon.TryOnRemoteState
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.ui.match.MatchSlot
import com.wenwen.wardrobe.ui.match.matchSlotFor
import com.wenwen.wardrobe.ui.match.matchVisibleSlots
import com.wenwen.wardrobe.ui.today.TodayController
import com.wenwen.wardrobe.ui.today.TodayItem
import com.wenwen.wardrobe.ui.today.TodayOutfit
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver

/**
 * 搭配页试穿入口状态（Issue #437）：label 只认真实结果文件与
 * 真实请求记录，不用乐观标记冒充已完成。试穿页单线（Issue #525）：
 * 确认→生成中→上身大图，入口不再带落地分段。
 */
enum class TryOnEntryState(val label: String) {
    TRY_THIS("试穿这套"),
    GENERATING("生成中·看进度"),
    VIEW_RESULT("看上身效果"),
}

fun tryOnEntryState(hasResult: Boolean, hasActiveRecord: Boolean): TryOnEntryState =
    when {
        hasActiveRecord -> TryOnEntryState.GENERATING
        hasResult -> TryOnEntryState.VIEW_RESULT
        else -> TryOnEntryState.TRY_THIS
    }

/** 旧保存态单线归一值（Issue #525）：旧分段值一律归一到它，不崩不丢搭配。 */
const val TRY_ON_SINGLE_LINE_SEGMENT: String = "ON_BODY"

/** 外到内排序档位：外层、内搭与连衣裙、下装、鞋履、配饰，缺失品类排最后。 */
fun tryOnLayerOrder(category: Category?): Int = when (category) {
    Category.OUTERWEAR -> 0
    Category.TOP, Category.DRESS -> 1
    Category.BOTTOM -> 2
    Category.SHOES -> 3
    Category.BAG, Category.ACCESSORY -> 4
    Category.OTHER, null -> 5
}

/** 单品条排列按外到内，同层保持搭配原序（稳定排序）。 */
fun sortedTryOnItems(items: List<TodayItem>): List<TodayItem> =
    items.sortedBy { tryOnLayerOrder(it.category) }

/**
 * 单品条稳定 key（Issue #385）：有业务 id 用 id；演示单品 id 可为空，
 * 用内容身份（名称/细节/种类/品类/照片哈希）兜底，不用排序后下标，
 * 重排后同一件仍是同一个 key。内容完全相同的多件按原序出现次序区分，
 * 它们彼此不可分辨，次序只保证 key 唯一。返回值与入参同序同长。
 */
fun tryOnItemKeys(items: List<TodayItem>): List<String> {
    val seen = mutableMapOf<String, Int>()
    return items.map { item ->
        val base = if (item.id.isNotBlank()) {
            "tryon:item:${item.id}"
        } else {
            // 长度前缀编码，字段含分隔符也不撞 key。
            val fields = listOf(
                item.name, item.detail, item.kind.name,
                item.category?.name.orEmpty(), item.photoHash.orEmpty(),
            )
            "tryon:anon:" + fields.joinToString("") { "${it.length}:$it" }
        }
        val occurrence = seen.getOrDefault(base, 0)
        seen[base] = occurrence + 1
        if (occurrence == 0) base else "$base#$occurrence"
    }
}

/** 主按钮文案与可用态，只认状态契约。 */
data class TryOnPrimaryAction(
    val label: String,
    val subtitle: String,
    val enabled: Boolean,
)

/** 本地乐观瞬时态（Issue #438）：只在界面层叠加，不持久化。 */
enum class TryOnOptimisticState { SENDING, CANCELLING }

/**
 * 单一动态状态区模型（Issue #438）：状态文案、主动作、次动作
 * 全部查这一张映射表，页面其他区域不再自判状态。排队与生成
 * 分开显示，已等待从受理时刻起算，文案不暴露后端。
 */
data class TryOnStatusZoneModel(
    val statusText: String,
    val primary: TryOnPrimaryAction,
    val showCancel: Boolean = false,
    val showRefresh: Boolean = false,
    val showManualSend: Boolean = false,
    /** 已等待起点（受理时刻）；为空不显示时长。 */
    val waitingStartMillis: Long? = null,
    val activeDot: Boolean = false,
    /**
     * 生成中蒙版状态词（Issue #654）：非空即忙碌蒙版态，状态只在
     * 蒙版中央说一遍，底部只留取消；本地待发送不算生成中，为空。
     */
    val busyMaskLabel: String? = null,
)

/** 蒙版真实计时分:秒（Issue #654）：时钟回拨钳零，不编百分比。 */
fun tryOnElapsedClockLabel(startMillis: Long, nowMillis: Long): String {
    val totalSeconds = ((nowMillis - startMillis) / 1_000L).coerceAtLeast(0L)
    val seconds = totalSeconds % 60L
    val minutes = (totalSeconds / 60L) % 60L
    val hours = totalSeconds / 3_600L
    val ss = seconds.toString().padStart(2, '0')
    return if (hours > 0L) {
        "$hours:${minutes.toString().padStart(2, '0')}:$ss"
    } else {
        "$minutes:$ss"
    }
}

/** 单品条部位标注（Issue #654）：部位加名字两行，缺品类只写单品。 */
fun tryOnCategoryLabel(category: Category?): String = when (category) {
    Category.OUTERWEAR -> "外套"
    Category.TOP -> "上衣"
    Category.BOTTOM -> "下装"
    Category.DRESS -> "连衣裙"
    Category.SHOES -> "鞋"
    Category.BAG -> "包"
    Category.ACCESSORY -> "配饰"
    Category.OTHER, null -> "单品"
}

/**
 * 试穿页四槽状态（Issue #684）：槽位状态归试穿页会话持有，
 * 入口套是基准，叉不穿、点卡换衣、空槽加回只改本状态；
 * 宿主经 onSlotOutfitChanged 同步当前组合供换一套与定版，
 * 不回写搭配页选择。历史附加件（包/配饰/同槽多余件）保留
 * 在组合清单里不丢，但新试穿生成只带四槽（Issue #597）。
 */
data class TryOnSlotState(
    val base: TodayOutfit,
    val slots: Map<MatchSlot, TodayItem?>,
    val extras: List<TodayItem> = emptyList(),
    /** 亲手留空的槽（叉不穿或入口带入），换一套不回填。 */
    val explicitEmptySlots: Set<MatchSlot> = emptySet(),
) {
    /** 当前穿着的四槽单品，按外套、上衣、下装、鞋顺序。 */
    val wornItems: List<TodayItem>
        get() = matchVisibleSlots.mapNotNull { slots[it] }

    /** 空槽部位，生成时不送该件且提示词明示不要。 */
    val omittedSlots: List<MatchSlot>
        get() = matchVisibleSlots.filter { slots[it] == null }

    val omittedLabels: List<String> get() = omittedSlots.map { it.label }

    /** 至少保留一件才能生成，全空主按钮置灰。 */
    val canGenerate: Boolean get() = wornItems.isNotEmpty()

    /** 叉不穿：槽位变空并记亲手留空。 */
    fun remove(slot: MatchSlot): TryOnSlotState =
        if (slots[slot] == null) {
            this
        } else {
            copy(
                slots = slots + (slot to null),
                explicitEmptySlots = explicitEmptySlots + slot,
            )
        }

    /**
     * 换上或加回一件。连衣裙与上衣互斥同搭配页守卫
     * （Issue #364/#520）：上衣在场下装不许换连衣裙，
     * 下装是连衣裙上衣不许换入，拒绝返回空且状态不变。
     */
    fun replace(slot: MatchSlot, item: TodayItem): TryOnSlotState? {
        if (slot == MatchSlot.BOTTOM &&
            item.category == Category.DRESS &&
            slots[MatchSlot.TOP] != null &&
            slots[MatchSlot.BOTTOM]?.id != item.id
        ) {
            return null
        }
        if (slot == MatchSlot.TOP &&
            slots[MatchSlot.BOTTOM]?.category == Category.DRESS &&
            slots[MatchSlot.TOP]?.id != item.id
        ) {
            return null
        }
        return copy(
            slots = slots + (slot to item),
            explicitEmptySlots = explicitEmptySlots - slot,
        )
    }

    /**
     * 当前组合。单品集合与入口套一致时原样返回（旧试穿图、
     * 收藏喜欢标记都还是这套的）；改过是新组合，新 id 按
     * 单品集合确定性生成，不冒充旧试穿图与已存标记。
     */
    fun outfit(): TodayOutfit {
        val items = wornItems + extras
        if (items.map { it.id }.toSet() == base.items.map { it.id }.toSet()) {
            return base
        }
        val key = items.map { it.id }.sorted().joinToString(",")
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray(Charsets.UTF_8))
        return base.copy(
            id = "tryon-slot-" +
                digest.joinToString("") { "%02x".format(it) }.take(32),
            reason = "",
            items = items,
            tryOnPhotoHash = null,
            isFavorite = false,
            isLiked = false,
        )
    }

    companion object {
        /**
         * 入口套拆四槽：按外到内每槽取第一件，同槽多余件与
         * 包/配饰/其他归历史附加件；无品类单品不猜槽位，
         * 同样归附加件保留。入口亲手留空只认当时确实空着的槽。
         */
        fun fromOutfit(
            outfit: TodayOutfit,
            explicitEmptySlots: Set<MatchSlot> = emptySet(),
        ): TryOnSlotState {
            val slots = matchVisibleSlots
                .associateWith { null as TodayItem? }
                .toMutableMap()
            val extras = mutableListOf<TodayItem>()
            for (item in sortedTryOnItems(outfit.items)) {
                val slot = item.category?.let { matchSlotFor(it) }
                if (slot != null && slot in matchVisibleSlots &&
                    slots[slot] == null
                ) {
                    slots[slot] = item
                } else {
                    extras += item
                }
            }
            return TryOnSlotState(
                base = outfit,
                slots = slots,
                extras = extras,
                explicitEmptySlots = explicitEmptySlots.filter {
                    slots[it] == null
                }.toSet(),
            )
        }
    }
}

/**
 * 换衣页候选（Issue #684）：候选池由宿主按现有数据通路给
 * （Room 未删单品或演示池），这里只按部位与连衣裙互斥过滤。
 * 当前穿着件永远在列标「穿着」，哪怕旧数据本身叠穿；
 * 连衣裙在场且上衣空着时上衣候选为空，不拼叠穿。
 */
fun tryOnSlotCandidates(
    slot: MatchSlot,
    pool: List<TodayItem>,
    state: TryOnSlotState,
): List<TodayItem> {
    val current = state.slots[slot]
    val dressWorn =
        state.slots[MatchSlot.BOTTOM]?.category == Category.DRESS
    val topWorn = state.slots[MatchSlot.TOP] != null
    val filtered = pool.filter { item ->
        val itemSlot = item.category?.let { matchSlotFor(it) }
        itemSlot == slot && when {
            item.id == current?.id && item.id.isNotBlank() -> true
            slot == MatchSlot.BOTTOM &&
                item.category == Category.DRESS && topWorn -> false
            slot == MatchSlot.TOP && dressWorn -> false
            else -> true
        }
    }.distinctBy { it.id.ifBlank { it.name } }
    // 当前件不在池里（已被删或演示池不同源）也补进列首标穿着，
    // 不让用户以为身上这件凭空消失。
    return if (current != null && filtered.none { it.id == current.id }) {
        listOf(current) + filtered
    } else {
        filtered
    }
}

/**
 * 换一套的留空约束（Issue #684，终审二轮 P2）：未编辑的
 * 入口套与编辑后仍有穿着件都保留宿主留空/锁空集合；
 * 只有编辑到四槽全空、回退入口套重换时才放开，
 * 不困在空组合。未编辑不等于全空回退。
 */
fun resolveTryOnSwapEmptySlots(
    hasEditedOutfit: Boolean,
    editedWornCount: Int,
    explicitEmptySlots: Set<MatchSlot>,
    lockedEmptySlots: Set<MatchSlot>,
): Pair<Set<MatchSlot>, Set<MatchSlot>> =
    if (hasEditedOutfit && editedWornCount == 0) {
        emptySet<MatchSlot>() to emptySet()
    } else {
        explicitEmptySlots to lockedEmptySlots
    }

fun tryOnStatusZoneModel(
    state: TryOnPageState?,
    optimistic: TryOnOptimisticState? = null,
    legacyGenerating: Boolean = false,
    legacySlowHint: Boolean = false,
    legacyFailedMessage: String? = null,
): TryOnStatusZoneModel {
    when (optimistic) {
        TryOnOptimisticState.SENDING -> return TryOnStatusZoneModel(
            statusText = "正在发送…",
            primary = TryOnPrimaryAction("发送中…", "照片正在发出去", false),
            showCancel = true,
            activeDot = true,
            busyMaskLabel = "发送中",
        )
        TryOnOptimisticState.CANCELLING -> return TryOnStatusZoneModel(
            statusText = "正在取消…",
            primary = TryOnPrimaryAction("取消中…", "正在取消这次生成", false),
            activeDot = true,
            busyMaskLabel = "正在取消",
        )
        null -> Unit
    }
    if (legacyGenerating) {
        return TryOnStatusZoneModel(
            statusText = if (legacySlowHint) "还在生成，稍等一下…" else "生成中",
            primary = TryOnPrimaryAction(
                "生成中…", "生成完成后显示上身效果图", false,
            ),
            showCancel = true,
            activeDot = true,
            busyMaskLabel = "生成中",
        )
    }
    if (legacyFailedMessage != null) {
        return TryOnStatusZoneModel(
            statusText = TryOnPageStates.humanFailureReason(legacyFailedMessage),
            primary = TryOnPrimaryAction(
                "再试一次",
                TryOnPageStates.humanFailureReason(legacyFailedMessage),
                true,
            ),
            showManualSend = true,
        )
    }
    val record = state?.record
    val waitingStart = record?.let {
        it.enqueuedAtMillis.takeIf { millis -> millis > 0L }
            ?: it.updatedAtMillis.takeIf { millis -> millis > 0L }
    }
    return when (state?.phase) {
        null, TryOnPagePhase.READY -> TryOnStatusZoneModel(
            statusText = "可以生成这套的上身效果",
            primary = TryOnPrimaryAction(
                "开始试穿", "生成上身效果图", true,
            ),
        )
        TryOnPagePhase.NOT_CONFIGURED -> TryOnStatusZoneModel(
            statusText = state.statusLabel,
            primary = TryOnPrimaryAction("去配置", "配好就能生成试穿图", true),
            showManualSend = true,
        )
        TryOnPagePhase.CONFIG_EXPIRED -> TryOnStatusZoneModel(
            statusText = state.statusLabel,
            primary = TryOnPrimaryAction("更新配置", "更新后就能生成", true),
            showManualSend = true,
        )
        TryOnPagePhase.NOT_CONSENTED -> TryOnStatusZoneModel(
            statusText = state.statusLabel,
            primary = TryOnPrimaryAction(
                "开始试穿", "先看清照片会发到哪里", true,
            ),
        )
        TryOnPagePhase.NO_PERSON_PHOTO -> TryOnStatusZoneModel(
            statusText = state.statusLabel,
            primary = TryOnPrimaryAction(
                "添加人物照", "选好后就开始生成", true,
            ),
        )
        TryOnPagePhase.QUEUED -> if (
            record?.state == TryOnRemoteState.LOCAL_PENDING
        ) {
            TryOnStatusZoneModel(
                statusText = "还没发出去，联网后可以重试，" +
                    "不要同时手动转发同一套",
                primary = TryOnPrimaryAction(
                    "再发一次", "还没发出去，联网后重试", true,
                ),
                showCancel = true,
                showRefresh = true,
                activeDot = true,
            )
        } else {
            TryOnStatusZoneModel(
                statusText = "已发送，排队中",
                primary = TryOnPrimaryAction(
                    "排队中…", "生成完成后显示上身效果图", false,
                ),
                showCancel = true,
                showRefresh = true,
                waitingStartMillis = waitingStart,
                activeDot = true,
                busyMaskLabel = "排队中",
            )
        }
        TryOnPagePhase.GENERATING -> TryOnStatusZoneModel(
            statusText = "生成中",
            primary = TryOnPrimaryAction(
                "生成中…", "生成完成后显示上身效果图", false,
            ),
            showCancel = true,
            showRefresh = true,
            waitingStartMillis = waitingStart,
            activeDot = true,
            busyMaskLabel = "生成中",
        )
        TryOnPagePhase.FAILED -> TryOnStatusZoneModel(
            statusText = state.statusLabel,
            primary = TryOnPrimaryAction(
                "再试一次", state.statusLabel, state.canSubmitNew,
            ),
            showManualSend = true,
        )
        TryOnPagePhase.RESULT_READY -> if (
            record?.state == TryOnRemoteState.RESULT_READY
        ) {
            TryOnStatusZoneModel(
                statusText = "试穿图好了，正在取回来",
                primary = TryOnPrimaryAction(
                    "取回中…", "取回后显示上身效果图", false,
                ),
                showRefresh = true,
                activeDot = true,
                waitingStartMillis = waitingStart,
                busyMaskLabel = "取回中",
            )
        } else {
            TryOnStatusZoneModel(
                statusText = "试穿图好了",
                primary = TryOnPrimaryAction(
                    "重新生成", "旧图保留到新图就绪", state.canSubmitNew,
                ),
            )
        }
        TryOnPagePhase.CANCELLED -> if (record?.cancelUnconfirmed == true) {
            TryOnStatusZoneModel(
                statusText = state.statusLabel,
                primary = TryOnPrimaryAction(
                    "取消确认中…", "确认完就能重新发送", false,
                ),
                showRefresh = true,
                activeDot = true,
            )
        } else {
            TryOnStatusZoneModel(
                statusText = "已取消",
                primary = TryOnPrimaryAction(
                    "开始试穿", "可以重新发送", state.canSubmitNew,
                ),
            )
        }
    }
}

/** 主按钮文案与可用态，与状态区映射同源。 */
fun tryOnPrimaryAction(state: TryOnPageState?): TryOnPrimaryAction =
    tryOnStatusZoneModel(state).primary

/** 取消只在发送中、排队或生成中显示（Issue #438）。 */
fun tryOnCanCancel(state: TryOnPageState?): Boolean =
    state?.phase == TryOnPagePhase.QUEUED ||
        state?.phase == TryOnPagePhase.GENERATING

/**
 * 试穿图生成状态。定版口径：30 秒提示仍在生成，60 秒超时转失败。
 * 生成失败保留确认区和已选单品，不丢搭配；取消回到生成前状态。
 */
sealed interface TryOnGenerationState {
    /** 已有试穿图，可以直接看上身效果。 */
    data object Ready : TryOnGenerationState

    /** 生成中。旧图保留到新图出来，页面不白屏。 */
    data class Generating(val elapsedSeconds: Int = 0) : TryOnGenerationState {
        /** 满 30 秒提示仍在生成。 */
        val showSlowHint: Boolean get() = elapsedSeconds >= SLOW_HINT_SECONDS
    }

    /** 生成失败。界面保留确认区与单品条，并给重试入口。 */
    data class Failed(val message: String) : TryOnGenerationState

    companion object {
        const val SLOW_HINT_SECONDS: Int = 30
        const val TIMEOUT_SECONDS: Int = 60
    }
}

/** 试穿页状态互斥：没有搭配时引导去搭配页，有搭配时显示内容。 */
sealed interface TryOnUiState {
    data object Empty : TryOnUiState

    data class Content(
        val outfits: List<TodayOutfit>,
        /** 没有本人照片时确认区诚实占位，并提示可以上传，上传不挡使用。 */
        val hasPersonalPhoto: Boolean = false,
        val initialGeneration: TryOnGenerationState = TryOnGenerationState.Ready,
    ) : TryOnUiState
}

/**
 * 试穿页交互状态。纯逻辑不依赖界面，方便单元测试。
 * 就穿这套和换一套的规则与今日页一致，复用 TodayController。
 * 试穿单线（Issue #525）：确认→生成中→上身大图，无分段切换；
 * 换一套不自动生成新试穿图，先确认单品，点就穿这套定版后才生成。
 */
class TryOnController(
    outfits: List<TodayOutfit>,
    initialGeneration: TryOnGenerationState = TryOnGenerationState.Ready,
) {
    private val today = TodayController(outfits)

    var generation: TryOnGenerationState = initialGeneration
        private set

    /**
     * 当前套有没有试穿图。Ready 只表示没在生成，不等于有图：
     * 换套后回到 Ready 但新套还没生成，定版也不能跳过生成。
     * 初始 Ready 表示初始套已有图；生成成功才置真，取消和失败不改变它。
     */
    private var hasTryOnImage: Boolean = initialGeneration is TryOnGenerationState.Ready

    /** 真正发起生成的次数。换一套不该让它增加。 */
    var generationCount: Int = 0
        private set

    val current: TodayOutfit get() = today.current
    val outfitCount: Int get() = today.outfitCount
    val pageLabel: String get() = today.pageLabel
    val confirmed: Boolean get() = today.confirmed
    val liked: Boolean get() = today.liked
    val favorited: Boolean get() = today.favorited
    val swapExhausted: Boolean get() = today.swapExhausted
    val canSwap: Boolean get() = today.canSwap
    val isGenerating: Boolean get() = generation is TryOnGenerationState.Generating

    /**
     * 换下一套。规则和今日页一致：换完提示就这几套并保留当前套，
     * 已确认后不能再换。换套不自动生成试穿图，回到确认区先看单品，
     * 等点就穿这套定版时再生成。
     */
    fun swap(): Boolean {
        if (isGenerating) return false
        val swapped = today.advance()
        if (swapped) {
            generation = TryOnGenerationState.Ready
            hasTryOnImage = false
        }
        return swapped
    }

    /**
     * 就穿这套。确认后不再重复推荐。
     * 这是定版动作：如果当前还没有这套的试穿图，在这里发起生成。
     */
    fun confirm() {
        val wasConfirmed = today.confirmed
        today.confirm()
        if (!wasConfirmed && !hasTryOnImage) {
            startGeneration()
        }
    }

    fun toggleLike() = today.toggleLike()

    fun toggleFavorite() = today.toggleFavorite()

    /** 宿主落库成功后才翻状态（Issue #233），失败不翻。 */
    fun setLiked(value: Boolean) = today.setLikedFor(current.id, value)

    fun setFavorited(value: Boolean) = today.setFavoritedFor(current.id, value)

    /** 发起生成。已经在生成中时不重复发起。 */
    fun startGeneration() {
        if (isGenerating) return
        generationCount++
        generation = TryOnGenerationState.Generating(elapsedSeconds = 0)
    }

    /**
     * 推进生成计时。满 60 秒转失败，保留确认区与单品。
     * 离开页面后生成完成或失败，回来直接显示结果，状态存在这里不丢。
     */
    fun advanceGeneration(seconds: Int) {
        val current = generation as? TryOnGenerationState.Generating ?: return
        val elapsed = current.elapsedSeconds + seconds
        generation = if (elapsed >= TryOnGenerationState.TIMEOUT_SECONDS) {
            TryOnGenerationState.Failed("生成超时，先看本套单品，稍后再重试。")
        } else {
            TryOnGenerationState.Generating(elapsedSeconds = elapsed)
        }
    }

    /** 生成完成。单线直接显示上身大图。 */
    fun completeGeneration() {
        if (!isGenerating) return
        hasTryOnImage = true
        generation = TryOnGenerationState.Ready
    }

    /** 生成失败。保留确认区和已选单品，给重试入口。 */
    fun failGeneration(message: String = "试穿图没生成成功，先看本套单品。") {
        if (!isGenerating) return
        generation = TryOnGenerationState.Failed(message)
    }

    /** 取消生成，回到生成前的状态，旧图保留。 */
    fun cancelGeneration() {
        if (!isGenerating) return
        generation = TryOnGenerationState.Ready
    }

    /** 保存生成状态快照（Issue #188），生成中只记种类不记计时。 */
    fun snapshot(): TryOnSavedState = TryOnSavedState(
        segment = TRY_ON_SINGLE_LINE_SEGMENT,
        outfitId = current.id.takeIf { it.isNotBlank() },
        outfitItemIds = current.items.map { it.id }.filter { it.isNotBlank() }.toSet(),
        generationKind = when (generation) {
            is TryOnGenerationState.Ready -> TryOnSavedState.KIND_READY
            is TryOnGenerationState.Generating -> TryOnSavedState.KIND_GENERATING
            is TryOnGenerationState.Failed -> TryOnSavedState.KIND_FAILED
        },
        failureMessage = (generation as? TryOnGenerationState.Failed)?.message,
    )

    /**
     * 从快照恢复（Issue #188）：旧分段值已在 validated 归一单线，
     * 这里不解释分段；生成中进程被杀后没有任务在跑，落可重试失败态，
     * 不恢复成永久转圈；手动队列请求状态以队列存储为准，本快照不双写。
     * 套 id 对不上当前套时不恢复生成状态。
     */
    fun restoreSavedState(saved: TryOnSavedState) {
        val valid = saved.validated() ?: return
        if (valid.outfitId != null && valid.outfitId != current.id) return
        if (valid.outfitId == null && valid.outfitItemIds.isNotEmpty() &&
            valid.outfitItemIds != current.items.map { it.id }.toSet()
        ) return
        when (valid.generationKind) {
            TryOnSavedState.KIND_GENERATING -> {
                generation = TryOnGenerationState.Failed(
                    "上次生成中断了，先看本套单品，点重试再生成。",
                )
            }
            TryOnSavedState.KIND_FAILED -> {
                generation = TryOnGenerationState.Failed(
                    valid.failureMessage?.replace("先看分解图", "先看本套单品")
                    ?: "试穿图没生成成功，先看本套单品。",
                )
            }
            else -> Unit
        }
    }

    /** 失败后重试，重新发起生成。 */
    fun retryGeneration() {
        if (generation !is TryOnGenerationState.Failed) return
        startGeneration()
    }
}

/**
 * 试穿可保存状态（Issue #188）。segment 只为兼容旧保存态的
 * 位置与 schema 保留（Issue #525），值恒归一单线、不再解释；
 * 生成中不持久化为加载中，恢复映射可重试失败；手动队列不双写。
 */
data class TryOnSavedState(
    val schemaVersion: Int = 1,
    val segment: String = TRY_ON_SINGLE_LINE_SEGMENT,
    val outfitId: String? = null,
    val outfitItemIds: Set<String> = emptySet(),
    val generationKind: String = KIND_READY,
    val failureMessage: String? = null,
) {
    val isDefault: Boolean get() = this == TryOnSavedState()

    companion object {
        const val KIND_READY: String = "ready"
        const val KIND_GENERATING: String = "generating"
        const val KIND_FAILED: String = "failed"
    }
}

/** 恢复校验：未知 schema 整份回退；旧分段值恒归一单线，未知种类回就绪。 */
fun TryOnSavedState.validated(): TryOnSavedState? {
    if (schemaVersion != 1) return null
    return copy(
        segment = TRY_ON_SINGLE_LINE_SEGMENT,
        outfitId = outfitId?.takeIf { it.isNotBlank() },
        outfitItemIds = outfitItemIds.filter { it.isNotBlank() }.toSet(),
        generationKind = generationKind.takeIf {
            it in setOf(
                TryOnSavedState.KIND_READY,
                TryOnSavedState.KIND_GENERATING,
                TryOnSavedState.KIND_FAILED,
            )
        } ?: TryOnSavedState.KIND_READY,
    )
}

/** 保存态 Saver，全部转 Bundle 可存字符串。 */
val TryOnSavedStateSaver: Saver<TryOnSavedState, Any> = listSaver(
    save = { state ->
        listOf(
            state.schemaVersion.toString(),
            state.segment,
            state.outfitId.orEmpty(),
            state.generationKind,
            state.failureMessage.orEmpty(),
            state.outfitItemIds.sorted().joinToString(","),
        )
    },
    restore = { saved ->
        runCatching {
            TryOnSavedState(
                schemaVersion = saved[0].toInt(),
                segment = saved[1],
                outfitId = saved[2].takeIf { it.isNotEmpty() },
                generationKind = saved[3],
                failureMessage = saved[4].takeIf { it.isNotEmpty() },
                outfitItemIds = saved.getOrNull(5)?.split(",")
                    ?.filter { it.isNotEmpty() }?.toSet().orEmpty(),
            ).validated()
        }.getOrNull() ?: TryOnSavedState()
    },
)

/**
 * 结果未查看红点边沿（Issue #438/#525 终审）：只在完成记录对应
 * 的图片 bitmap 实际显示时记 seen。进页已完成记一次；换套到已有
 * 结果的套不记，且跨解码等待保留换套身份，bitmap 迟到也不误清；
 * 同套新完成（身份不同于换套时已存在的候选）记一次。
 * candidateKey 是当前套已完成记录身份（不看 bitmap），
 * visibleKey 是该身份图片已实际显示时的同一身份，否则为空。
 */
class TryOnResultSeenTracker {
    private var initialized = false
    private var previousOutfitId: String? = null
    private var lastSeenKey: String? = null
    private var suppressedKey: String? = null
    private var suppressPending = false

    /**
     * 返回需要记 seen 的身份，无则返回空。sourceExists 是当前套
     * 已有结果图来源（已保存照片或导入结果）：换套时来源已在但
     * 记录身份异步未到，先挂 suppressPending，身份晚到仍抑制。
     */
    fun onFrame(
        outfitId: String,
        candidateKey: String?,
        visibleKey: String?,
        sourceExists: Boolean = false,
    ): String? {
        if (!initialized) {
            initialized = true
            previousOutfitId = outfitId
            if (visibleKey != null) {
                lastSeenKey = visibleKey
                return visibleKey
            }
            return null
        }
        if (previousOutfitId != outfitId) {
            previousOutfitId = outfitId
            // 换套进入：该套已存在的完成身份不记 seen，bitmap
            // 迟到时凭 suppressedKey 继续抑制；新完成身份不同则记。
            suppressedKey = candidateKey
            suppressPending = sourceExists && candidateKey == null
            if (visibleKey != null) {
                lastSeenKey = visibleKey
            }
            return null
        }
        if (suppressPending && candidateKey != null) {
            suppressedKey = candidateKey
            suppressPending = false
        }
        if (visibleKey == null || visibleKey == lastSeenKey) return null
        if (visibleKey == suppressedKey) {
            lastSeenKey = visibleKey
            suppressedKey = null
            return null
        }
        lastSeenKey = visibleKey
        suppressedKey = null
        return visibleKey
    }
}
