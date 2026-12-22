package com.wenwen.wardrobe.ui.tryon

import com.wenwen.wardrobe.data.tryon.TryOnPagePhase
import com.wenwen.wardrobe.data.tryon.TryOnPageState
import com.wenwen.wardrobe.data.tryon.TryOnPageStates
import com.wenwen.wardrobe.data.tryon.TryOnRemoteState
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.ui.today.TodayController
import com.wenwen.wardrobe.ui.today.TodayItem
import com.wenwen.wardrobe.ui.today.TodayOutfit
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver

/** 试穿页两段（Issue #368）：上身看真人效果，分解看单品网格。图层段已整合进分解。 */
enum class TryOnViewMode(val label: String) {
    ON_BODY("上身"),
    EXPLODED("分解"),
}

/**
 * 搭配页试穿入口状态（Issue #437）：label 与落地 tab 严格一致。
 * 只认真实结果文件与真实请求记录，不用乐观标记冒充已完成。
 */
enum class TryOnEntryState(val label: String, val landing: TryOnViewMode) {
    TRY_THIS("试穿这套", TryOnViewMode.EXPLODED),
    GENERATING("生成中·看进度", TryOnViewMode.EXPLODED),
    VIEW_RESULT("看上身效果", TryOnViewMode.ON_BODY),
}

fun tryOnEntryState(hasResult: Boolean, hasActiveRecord: Boolean): TryOnEntryState =
    when {
        hasActiveRecord -> TryOnEntryState.GENERATING
        hasResult -> TryOnEntryState.VIEW_RESULT
        else -> TryOnEntryState.TRY_THIS
    }

/** 旧保存态图层段名（Issue #368）：恢复时映射到分解，不崩不丢搭配。 */
const val LEGACY_LAYERS_SEGMENT: String = "LAYERS"

/** 外到内排序档位：外层、内搭与连衣裙、下装、鞋履、配饰，缺失品类排最后。 */
fun tryOnLayerOrder(category: Category?): Int = when (category) {
    Category.OUTERWEAR -> 0
    Category.TOP, Category.DRESS -> 1
    Category.BOTTOM -> 2
    Category.SHOES -> 3
    Category.BAG, Category.ACCESSORY -> 4
    Category.OTHER, null -> 5
}

/** 分解排列按外到内，同层保持搭配原序（稳定排序）。 */
fun sortedTryOnItems(items: List<TodayItem>): List<TodayItem> =
    items.sortedBy { tryOnLayerOrder(it.category) }

/**
 * 分解格稳定 key（Issue #385）：有业务 id 用 id；演示单品 id 可为空，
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

/**
 * 单品自适应网格行规则（Issue #420 片 2）：返回值是每行件数。
 * 1 件大图、2 件并排、3 件有外层上 1 下 2 无外层上 2 下 1、
 * 4 件 2x2、5 件上 2 下 3、6 件 3x2；7 件以上返回空，
 * 页面改走展示区内滚动小图网格，主按钮与状态区固定底部。
 */
fun tryOnGridRows(itemCount: Int, hasOuter: Boolean): List<Int> = when {
    itemCount <= 0 -> emptyList()
    itemCount == 1 -> listOf(1)
    itemCount == 2 -> listOf(2)
    itemCount == 3 -> if (hasOuter) listOf(1, 2) else listOf(2, 1)
    itemCount == 4 -> listOf(2, 2)
    itemCount == 5 -> listOf(2, 3)
    itemCount == 6 -> listOf(3, 3)
    else -> emptyList()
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
)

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
        )
        TryOnOptimisticState.CANCELLING -> return TryOnStatusZoneModel(
            statusText = "正在取消…",
            primary = TryOnPrimaryAction("取消中…", "正在取消这次生成", false),
            activeDot = true,
        )
        null -> Unit
    }
    if (legacyGenerating) {
        return TryOnStatusZoneModel(
            statusText = if (legacySlowHint) "还在生成，稍等一下…" else "生成中",
            primary = TryOnPrimaryAction(
                "生成中…", "好了会切到上身图给你看", false,
            ),
            showCancel = true,
            activeDot = true,
        )
    }
    if (legacyFailedMessage != null) {
        return TryOnStatusZoneModel(
            statusText = TryOnPageStates.humanFailureReason(legacyFailedMessage),
            primary = TryOnPrimaryAction("再试一次", "重新生成这套", true),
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
                "上身试穿", "好了会切到上身图给你看", true,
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
                "上身试穿", "先看清照片会发到哪里", true,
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
                    "再发一次", "还是这次发送，不会重复生成", true,
                ),
                showCancel = true,
                showRefresh = true,
                activeDot = true,
            )
        } else {
            TryOnStatusZoneModel(
                statusText = "已发送，排队中",
                primary = TryOnPrimaryAction(
                    "排队中…", "好了会切到上身图给你看", false,
                ),
                showCancel = true,
                showRefresh = true,
                waitingStartMillis = waitingStart,
                activeDot = true,
            )
        }
        TryOnPagePhase.GENERATING -> TryOnStatusZoneModel(
            statusText = "生成中",
            primary = TryOnPrimaryAction(
                "生成中…", "好了会切到上身图给你看", false,
            ),
            showCancel = true,
            showRefresh = true,
            waitingStartMillis = waitingStart,
            activeDot = true,
        )
        TryOnPagePhase.FAILED -> TryOnStatusZoneModel(
            statusText = state.statusLabel,
            primary = TryOnPrimaryAction(
                "再试一次", "重新生成这套", state.canSubmitNew,
            ),
            showManualSend = true,
        )
        TryOnPagePhase.RESULT_READY -> if (
            record?.state == TryOnRemoteState.RESULT_READY
        ) {
            TryOnStatusZoneModel(
                statusText = "试穿图好了，正在取回来",
                primary = TryOnPrimaryAction(
                    "取回中…", "马上就能看上身图", false,
                ),
                showRefresh = true,
                activeDot = true,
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
                    "上身试穿", "可以重新发送", state.canSubmitNew,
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
 * 生成失败保留分解视图和已选单品，不丢搭配；取消回到生成前状态。
 */
sealed interface TryOnGenerationState {
    /** 已有试穿图，可以直接看上身效果。 */
    data object Ready : TryOnGenerationState

    /** 生成中。旧图保留到新图出来，页面不白屏。 */
    data class Generating(val elapsedSeconds: Int = 0) : TryOnGenerationState {
        /** 满 30 秒提示仍在生成。 */
        val showSlowHint: Boolean get() = elapsedSeconds >= SLOW_HINT_SECONDS
    }

    /** 生成失败。界面保留分解视图，并给重试入口。 */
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
        /** 没有本人照片时用默认模特图，并提示可以上传，上传不挡使用。 */
        val hasPersonalPhoto: Boolean = false,
        val initialMode: TryOnViewMode = TryOnViewMode.ON_BODY,
        val initialGeneration: TryOnGenerationState = TryOnGenerationState.Ready,
    ) : TryOnUiState
}

/**
 * 试穿页交互状态。纯逻辑不依赖界面，方便单元测试。
 * 就穿这套和换一套的规则与今日页一致，复用 TodayController。
 * 真人试穿只在定版时生成：分段切换只换大图区，不重新生成；
 * 换一套不自动生成新试穿图，先看分解，点就穿这套定版后才生成。
 */
class TryOnController(
    outfits: List<TodayOutfit>,
    initialMode: TryOnViewMode = TryOnViewMode.ON_BODY,
    initialGeneration: TryOnGenerationState = TryOnGenerationState.Ready,
) {
    private val today = TodayController(outfits)

    var mode: TryOnViewMode = initialMode
        private set
    var generation: TryOnGenerationState = initialGeneration
        private set

    /**
     * 当前套有没有试穿图。Ready 只表示没在生成，不等于有图：
     * 换套后回到 Ready 但新套还没生成，手动切到上身段定版也不能跳过生成。
     * 初始 Ready 表示初始套已有图；生成成功才置真，取消和失败不改变它。
     */
    private var hasTryOnImage: Boolean = initialGeneration is TryOnGenerationState.Ready

    /** 真正发起生成的次数。分段切换和换一套都不该让它增加。 */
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

    /** 切换上身、分解。只换大图区，单品横条不变，也不重新生成。 */
    fun selectMode(mode: TryOnViewMode) {
        this.mode = mode
    }

    /**
     * 换下一套。规则和今日页一致：换完提示就这几套并保留当前套，
     * 已确认后不能再换。换套不自动生成试穿图，回到分解先看单品，
     * 等点就穿这套定版时再生成。
     */
    fun swap(): Boolean {
        if (isGenerating) return false
        val swapped = today.advance()
        if (swapped) {
            mode = TryOnViewMode.EXPLODED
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
     * 推进生成计时。满 60 秒转失败，并切到分解视图保留单品。
     * 离开页面后生成完成或失败，回来直接显示结果，状态存在这里不丢。
     */
    fun advanceGeneration(seconds: Int) {
        val current = generation as? TryOnGenerationState.Generating ?: return
        val elapsed = current.elapsedSeconds + seconds
        generation = if (elapsed >= TryOnGenerationState.TIMEOUT_SECONDS) {
            mode = TryOnViewMode.EXPLODED
            TryOnGenerationState.Failed("生成超时，先看分解图，稍后再重试。")
        } else {
            TryOnGenerationState.Generating(elapsedSeconds = elapsed)
        }
    }

    /** 生成完成。回到上身段看真人效果。 */
    fun completeGeneration() {
        if (!isGenerating) return
        hasTryOnImage = true
        generation = TryOnGenerationState.Ready
        mode = TryOnViewMode.ON_BODY
    }

    /** 生成失败。保留分解视图和已选单品，给重试入口。 */
    fun failGeneration(message: String = "试穿图没生成成功，先看分解图。") {
        if (!isGenerating) return
        generation = TryOnGenerationState.Failed(message)
        mode = TryOnViewMode.EXPLODED
    }

    /** 取消生成，回到生成前的状态，旧图保留。 */
    fun cancelGeneration() {
        if (!isGenerating) return
        generation = TryOnGenerationState.Ready
    }

    /** 保存分段与生成状态快照（Issue #188），生成中只记种类不记计时。 */
    fun snapshot(): TryOnSavedState = TryOnSavedState(
        segment = mode.name,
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
     * 从快照恢复（Issue #188）：分段原样恢复；生成中进程被杀后没有任务在跑，
     * 落可重试失败态并切分解视图，不恢复成永久转圈；手动队列请求状态以
     * 队列存储为准，本快照不双写。套 id 对不上当前套时只恢复分段。
     */
    fun restoreSavedState(saved: TryOnSavedState) {
        val valid = saved.validated() ?: return
        mode = when (valid.segment) {
            LEGACY_LAYERS_SEGMENT -> TryOnViewMode.EXPLODED
            else -> TryOnViewMode.entries.firstOrNull { it.name == valid.segment } ?: mode
        }
        if (valid.outfitId != null && valid.outfitId != current.id) return
        if (valid.outfitId == null && valid.outfitItemIds.isNotEmpty() &&
            valid.outfitItemIds != current.items.map { it.id }.toSet()
        ) return
        when (valid.generationKind) {
            TryOnSavedState.KIND_GENERATING -> {
                generation = TryOnGenerationState.Failed(
                    "上次生成中断了，先看分解图，点重试再生成。",
                )
                mode = TryOnViewMode.EXPLODED
            }
            TryOnSavedState.KIND_FAILED -> {
                generation = TryOnGenerationState.Failed(
                    valid.failureMessage ?: "试穿图没生成成功，先看分解图。",
                )
                mode = TryOnViewMode.EXPLODED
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
 * 试穿可保存状态（Issue #188）。只存分段、套 id 与生成种类；
 * 生成中不持久化为加载中，恢复映射可重试失败；手动队列不双写。
 */
data class TryOnSavedState(
    val schemaVersion: Int = 1,
    val segment: String = TryOnViewMode.ON_BODY.name,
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

/** 恢复校验：未知 schema 整份回退；未知分段回上身，未知种类回就绪。 */
fun TryOnSavedState.validated(): TryOnSavedState? {
    if (schemaVersion != 1) return null
    return copy(
        segment = when (segment) {
            LEGACY_LAYERS_SEGMENT -> TryOnViewMode.EXPLODED.name
            else -> TryOnViewMode.entries.firstOrNull { it.name == segment }?.name
                ?: TryOnViewMode.ON_BODY.name
        },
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
