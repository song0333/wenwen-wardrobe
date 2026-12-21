package com.wenwen.wardrobe.ui.tryon

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.ui.today.TodayController
import com.wenwen.wardrobe.ui.today.TodayItem
import com.wenwen.wardrobe.ui.today.TodayOutfit
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver

/** 试穿页两段（Issue #368）：上身看真人效果，分解看单品平铺并带层名。图层段已整合进分解。 */
enum class TryOnViewMode(val label: String) {
    ON_BODY("上身"),
    EXPLODED("分解"),
}

/** 旧保存态图层段名（Issue #368）：恢复时映射到分解，不崩不丢搭配。 */
const val LEGACY_LAYERS_SEGMENT: String = "LAYERS"

/**
 * 分解格层名只按真实品类推导（Issue #368），禁止按列表位置硬套。
 * 连衣裙显示独立品类名，品类缺失或其他类隐藏层名。
 */
fun tryOnLayerLabel(category: Category?): String? = when (category) {
    Category.OUTERWEAR -> "外层"
    Category.TOP -> "内搭"
    Category.BOTTOM -> "下装"
    Category.SHOES -> "鞋履"
    Category.BAG, Category.ACCESSORY -> "配饰"
    Category.DRESS -> "连衣裙"
    Category.OTHER, null -> null
}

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

/** 分解版式按件数决定，不留空位格（Issue #368）。 */
enum class ExplodedLayout { SINGLE, PAIR, OUTER_TOP, FIVE_OUTER, GRID, GRID_SCROLL }

fun explodedLayout(items: List<TodayItem>): ExplodedLayout {
    val hasOuter = items.any { it.category == Category.OUTERWEAR }
    return when {
        items.size <= 1 -> ExplodedLayout.SINGLE
        items.size == 2 -> ExplodedLayout.PAIR
        items.size == 3 && hasOuter -> ExplodedLayout.OUTER_TOP
        items.size == 5 && hasOuter -> ExplodedLayout.FIVE_OUTER
        items.size > 5 -> ExplodedLayout.GRID_SCROLL
        else -> ExplodedLayout.GRID
    }
}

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
