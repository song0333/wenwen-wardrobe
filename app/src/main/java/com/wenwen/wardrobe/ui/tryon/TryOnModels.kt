package com.wenwen.wardrobe.ui.tryon

import com.wenwen.wardrobe.ui.today.TodayController
import com.wenwen.wardrobe.ui.today.TodayOutfit

/** 试穿页三段：上身看真人效果，分解看单品平铺，图层看穿搭层次。 */
enum class TryOnViewMode(val label: String) {
    ON_BODY("上身"),
    EXPLODED("分解"),
    LAYERS("图层"),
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
 * 换一套不自动生成新试穿图，先看分解和图层，点就穿这套定版后才生成。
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

    /** 切换上身、分解、图层。只换大图区，单品横条不变，也不重新生成。 */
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

    /** 失败后重试，重新发起生成。 */
    fun retryGeneration() {
        if (generation !is TryOnGenerationState.Failed) return
        startGeneration()
    }
}
