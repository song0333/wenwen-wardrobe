package com.wenwen.wardrobe.ui.today

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.ui.gesture.cardSwipeDirection
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver

/** 单品图示种类。真照片接线后换成照片，种类只决定演示图示画法。 */
enum class GarmentKind { COAT, TOP, BOTTOM, SHOES, BAG, DRESS }

/** 今日页单品展示模型。数据先模拟，接口形状按 B2 仓库预留。 */
data class TodayItem(
    val name: String,
    val detail: String,
    val kind: GarmentKind,
    /** 图示配色档位，0 驼色、1 浅色、2 灰色、3 深色、4 蜜桃粉，只引用令牌色。 */
    val colorTier: Int = 0,
    /** 稳定单品 id，详情与定版清单按它解析；演示套与搭配池同件同 id。 */
    val id: String = "",
    /** 真实照片哈希（Issue #169）；演示单品为空，真实单品缺图也为空走占位。 */
    val photoHash: String? = null,
    /** 真实品类（Issue #368）：试穿单品条排序只按它推导，缺失排最后不按位置猜。 */
    val category: Category? = null,
    /** 真实保暖度 1..5（Issue #368）：只读单品正式字段，无数据为空整行隐藏，不编造。 */
    val warmth: Int? = null,
)

/** 一套今日搭配。理由只给一句话，天气一句带穿衣提示。 */
data class TodayOutfit(
    val id: String,
    val weatherLine: String,
    val reason: String,
    val items: List<TodayItem>,
    /** 已保存搭配的真人试穿照片哈希；没有就不冒充试穿效果（Issue #169）。 */
    val tryOnPhotoHash: String? = null,
    /** Room 已保存搭配的收藏/喜欢标记初值，双列表不合并（Issue #163/#169）。 */
    val isFavorite: Boolean = false,
    val isLiked: Boolean = false,
)

/** 今日页四种状态互斥，判定在数据层，界面只负责显示。 */
sealed interface TodayUiState {
    data object Loading : TodayUiState

    /**
     * 衣橱非空但凑不齐一套（Issue #232）：明说缺的必需部位，
     * 给录入入口，不回退演示套。衣橱为空才显示演示套。
     * missingLabels 如「下装」或「上装、下装」，连衣裙可替代上下装。
     */
    data class Empty(
        val missingLabels: List<String> = listOf("上装", "下装"),
        val wardrobeCount: Int = 0,
    ) : TodayUiState

    /** 推荐失败保留上一套，没有上一套时只显示失败卡。 */
    data class Error(val message: String, val retainedOutfit: TodayOutfit? = null) : TodayUiState

    data class Content(val outfits: List<TodayOutfit>) : TodayUiState
}

/**
 * 今日页交互状态。纯逻辑不依赖界面，方便单元测试。
 * 规则（Issue #137，用户 2026-12-19 裁决）：今日只留一个穿搭卡，
 * 每日推荐 10 套；大卡左滑跳过、右滑喜欢，两者都收集喜好信号
 * 并进下一套，刷完进入完成态保留最后一套，不循环；
 * 「换一套」只换不记态度（Issue #232）；点就穿这套后进入已确认，
 * 不再重复推荐，换一套与左右滑同时停用；
 * 昨天穿什么同屏一键确认，确认后只显示记录结果。
 */
class TodayController(outfits: List<TodayOutfit>) {
    init {
        require(outfits.isNotEmpty()) { "今日搭配至少要有一套" }
        // 今日推荐固定五部位，但收藏套件数不保证五件齐全（Issue #167
        // 点收藏卡进试穿复用本控制器），只要求每套至少一件不崩。
        require(outfits.all { it.items.isNotEmpty() }) { "每套搭配至少一件单品" }
    }

    private var outfits = outfits.toList()

    /** 当前牌组指纹（Issue #185）：有序套 id 加演示标记，换牌组即变化。 */
    var deckKey: String = todayDeckKey(this.outfits)
        private set

    /** 最近一次已应用的保存态，宿主重发同一保存态不重复恢复。 */
    private var appliedSavedState: TodaySavedState? = null

    var currentIndex: Int = 0
        private set
    var confirmed: Boolean = false
        private set

    /** 已确认套 id，未确认时为空；保存态按它锚定确认，不存裸布尔。 */
    val confirmedOutfitId: String? get() = if (confirmed) current.id else null
    // 收藏/喜欢按套 id 记临时覆盖（Issue #185 方案评审）：初值来自
    // Room 已保存标记，宿主回写成功后经 setLiked/setFavorited 更新；
    // 牌组重排后覆盖仍跟套走，不按序号串到别的套。
    private val likedById = mutableMapOf<String, Boolean>()
    private val favoritedById = mutableMapOf<String, Boolean>()
    val liked: Boolean get() = likedById[current.id] ?: current.isLiked
    val favorited: Boolean get() = favoritedById[current.id] ?: current.isFavorite
    var swapExhausted: Boolean = false
        private set

    /** 今日 10 套是否已刷完（最后一套也滑过）。刷完保留最后一套展示。 */
    var finished: Boolean = false
        private set

    /** 本轮右滑喜欢的套数，喜好收集的可见反馈。 */
    var likedCount: Int = 0
        private set

    /** 本轮左滑跳过的套数。 */
    var skippedCount: Int = 0
        private set

    /** 最近一次滑动的喜好，null 表示还没滑过；界面据此给反馈文案。 */
    var lastSwipeLiked: Boolean? = null
        private set

    /** 昨天是否穿了那套，null 表示还没确认。 */
    var yesterdayWore: Boolean? = null
        private set

    /** 最近一次滑动的可撤销记录（Issue #232），后续操作或换牌组失效。 */
    private var lastSwipeUndo: SwipeUndo? = null
    val canUndoSwipe: Boolean get() = lastSwipeUndo != null && !confirmed

    /** 撤销一次滑动的产物：被滑的套与方向，界面据此反转喜好记录。 */
    data class UndoneSwipe(val outfit: TodayOutfit, val liked: Boolean)

    private data class SwipeUndo(
        val outfit: TodayOutfit,
        val liked: Boolean,
        val prevIndex: Int,
        val prevFinished: Boolean,
        val prevSwapExhausted: Boolean,
        val prevLikedCount: Int,
        val prevSkippedCount: Int,
        val prevLastSwipeLiked: Boolean?,
    )

    val current: TodayOutfit get() = outfits[currentIndex]
    val outfitCount: Int get() = outfits.size
    val pageLabel: String get() = "${currentIndex + 1} / ${outfits.size}"
    val canSwap: Boolean get() = !confirmed && !finished

    /**
     * 滑动收集喜好：右滑喜欢、左滑跳过，都进下一套；
     * 最后一套滑过后进入完成态。成功记录返回被滑的套，
     * 界面拿它持久化喜好信号；已确认或已刷完返回 null 不记录。
     */
    fun swipePreference(liked: Boolean): TodayOutfit? {
        if (confirmed || finished) return null
        val swiped = current
        lastSwipeUndo = SwipeUndo(
            outfit = swiped,
            liked = liked,
            prevIndex = currentIndex,
            prevFinished = finished,
            prevSwapExhausted = swapExhausted,
            prevLikedCount = likedCount,
            prevSkippedCount = skippedCount,
            prevLastSwipeLiked = lastSwipeLiked,
        )
        if (liked) likedCount++ else skippedCount++
        lastSwipeLiked = liked
        if (currentIndex >= outfits.lastIndex) {
            finished = true
            swapExhausted = true
        } else {
            currentIndex++
            if (currentIndex >= outfits.lastIndex) swapExhausted = true
        }
        return swiped
    }

    /**
     * 换一套只换不记态度（Issue #232）：中性进下一套，
     * 不收集喜好、不回调持久化；已确认、刷完或最后一套返回 false。
     */
    fun swap(): Boolean = advance()

    /**
     * 撤销最近一次滑动（Issue #232）：索引、完成态、计数与
     * 最近滑动方向原样恢复；没有可撤销记录或已确认返回 null。
     */
    fun undoSwipe(): UndoneSwipe? {
        val undo = lastSwipeUndo ?: return null
        if (confirmed) return null
        if (outfits.none { it.id == undo.outfit.id }) {
            lastSwipeUndo = null
            return null
        }
        currentIndex = undo.prevIndex.coerceIn(0, outfits.lastIndex)
        finished = undo.prevFinished
        swapExhausted = undo.prevSwapExhausted
        likedCount = undo.prevLikedCount
        skippedCount = undo.prevSkippedCount
        lastSwipeLiked = undo.prevLastSwipeLiked
        lastSwipeUndo = null
        return UndoneSwipe(undo.outfit, undo.liked)
    }

    /**
     * 中性进下一套，不收集喜好（试穿页换一套用）：
     * 已确认、已刷完或已是最后一套返回 false 并保留当前套。
     */
    fun advance(): Boolean {
        if (confirmed || finished) return false
        lastSwipeUndo = null
        if (currentIndex >= outfits.lastIndex) {
            swapExhausted = true
            return false
        }
        currentIndex++
        if (currentIndex >= outfits.lastIndex) swapExhausted = true
        return true
    }

    /** 就穿这套。确认后不再重复推荐，重复点击不改变状态。 */
    fun confirm() {
        confirmed = true
        lastSwipeUndo = null
    }

    /** 宿主回写 Room 成功后才调用，失败不改显示状态（Issue #169）。 */
    fun setLiked(value: Boolean) {
        likedById[current.id] = value
    }

    fun setFavorited(value: Boolean) {
        favoritedById[current.id] = value
    }

    /** 异步回写按套 id 落状态（终审 P1）：期间滑到别的套不串卡。 */
    fun setLikedFor(outfitId: String, value: Boolean) {
        if (outfits.any { it.id == outfitId }) likedById[outfitId] = value
    }

    fun setFavoritedFor(outfitId: String, value: Boolean) {
        if (outfits.any { it.id == outfitId }) favoritedById[outfitId] = value
    }

    /**
     * 按保存态恢复索引、确认与轮次计数（Issue #185）。只在今日页
     * 调用；试穿页共用本控制器但不走恢复，语义不变。收藏/喜欢
     * 覆盖不保存也不清，仍以 Room 标记与回写为准，不双写。
     */
    fun restoreSavedState(saved: TodaySavedState, deckKey: String = this.deckKey) {
        this.deckKey = deckKey
        applyResolved(resolveTodaySavedState(saved, outfits, deckKey))
        appliedSavedState = saved
    }

    /**
     * 宿主重发牌组时对齐（Issue #185）：列表对象每次发射都新建，
     * 不能按对象身份重建控制器丢索引。套序或指纹变化、保存态
     * 变化时按保存态重新解析落点；同牌组只刷新套对象（照片与
     * Room 标记初值），索引与计数原样保留。覆盖值与新标记一致
     * 时清掉覆盖，之后别处改标记能正常显示；已删套的覆盖清掉。
     */
    fun reconcileOutfits(
        newOutfits: List<TodayOutfit>,
        newDeckKey: String,
        saved: TodaySavedState,
    ) {
        require(newOutfits.isNotEmpty()) { "今日搭配至少要有一套" }
        val idsChanged = newOutfits.map { it.id } != outfits.map { it.id }
        if (idsChanged) lastSwipeUndo = null
        outfits = newOutfits.toList()
        val deckIds = outfits.map { it.id }.toSet()
        likedById.keys.retainAll(deckIds)
        favoritedById.keys.retainAll(deckIds)
        outfits.forEach { outfit ->
            if (likedById[outfit.id] == outfit.isLiked) likedById.remove(outfit.id)
            if (favoritedById[outfit.id] == outfit.isFavorite) {
                favoritedById.remove(outfit.id)
            }
        }
        if (idsChanged || newDeckKey != deckKey || saved != appliedSavedState) {
            restoreSavedState(saved, newDeckKey)
        }
    }

    private fun applyResolved(resolved: TodaySavedState) {
        currentIndex = resolved.currentIndex
        confirmed = resolved.confirmedOutfitId != null
        finished = resolved.finished
        likedCount = resolved.likedCount
        skippedCount = resolved.skippedCount
        lastSwipeLiked = resolved.lastSwipeLiked
        yesterdayWore = resolved.yesterdayWore
        swapExhausted = finished || currentIndex >= outfits.lastIndex
    }

    /** 试穿页沿用内存切换（其真回写在治假试穿子项）；今日页不走这里。 */
    fun toggleLike() = setLiked(!liked)

    fun toggleFavorite() = setFavorited(!favorited)

    fun confirmYesterday(wore: Boolean) {
        if (yesterdayWore == null) yesterdayWore = wore
    }
}

/**
 * 今日页可保存状态（Issue #185）。当前套、确认、轮次计数与滚动，
 * 切 Tab、进详情返回、进程被杀后原样恢复。宿主 SaveableStateHolder
 * 由 Issue #183 接入，本页只用 rememberSaveable 保存，不自创导航接口。
 *
 * 索引以 currentOutfitId 锚定、currentIndex 兜底，数据变化不展示
 * 不存在的套；确认以 confirmedOutfitId 锚定，确认套已删就清确认，
 * 不把确认套到别的套上。deckKey 是有序套 id 加演示标记的指纹，
 * 只判断牌组是否同一批：换批（演示切真实、跨天换牌）重置轮次
 * 计数与完成态，当前套恰好还在也不沿用旧计数。收藏/喜欢标记
 * 以 Room 为准不进保存态，不双写。滚动是单 Column 像素偏移，
 * scrollIndex 恒为 0，保留字段对齐 Issue 锚点契约；页面把滚动
 * 偏移单独保存，采样写入不触发全屏重组，本字段只作快照镜像。
 */
data class TodaySavedState(
    val schemaVersion: Int = 1,
    val deckKey: String? = null,
    val currentOutfitId: String? = null,
    val currentIndex: Int = 0,
    val confirmedOutfitId: String? = null,
    val finished: Boolean = false,
    val likedCount: Int = 0,
    val skippedCount: Int = 0,
    val lastSwipeLiked: Boolean? = null,
    val yesterdayWore: Boolean? = null,
    val scrollIndex: Int = 0,
    val scrollOffset: Int = 0,
)

/** 牌组指纹：演示与真实分开，套序变化即换批。分隔符用控制字符防 id 拼接碰撞。 */
fun todayDeckKey(outfits: List<TodayOutfit>, isDemo: Boolean = false): String =
    (if (isDemo) "demo" else "real") + "\u001F" +
        outfits.joinToString("\u001F") { it.id }

/** 当前控制器状态编成可保存状态，滚动偏移由页面单独保存后传入镜像。 */
fun todaySavedStateOf(
    controller: TodayController,
    deckKey: String,
    scrollOffset: Int,
): TodaySavedState = TodaySavedState(
    deckKey = deckKey,
    currentOutfitId = controller.current.id,
    currentIndex = controller.currentIndex,
    confirmedOutfitId = controller.confirmedOutfitId,
    finished = controller.finished,
    likedCount = controller.likedCount,
    skippedCount = controller.skippedCount,
    lastSwipeLiked = controller.lastSwipeLiked,
    yesterdayWore = controller.yesterdayWore,
    scrollIndex = 0,
    scrollOffset = scrollOffset.coerceAtLeast(0),
)

/**
 * 恢复校验：未知 schema 整份回退默认（返回 null）；负数归零，
 * 空 id 丢弃。计数上限在解析落点时按牌组套数再钳。
 */
fun TodaySavedState.validated(): TodaySavedState? {
    if (schemaVersion != 1) return null
    return copy(
        deckKey = deckKey?.takeIf { it.isNotEmpty() },
        currentOutfitId = currentOutfitId?.takeIf { it.isNotEmpty() },
        currentIndex = currentIndex.coerceAtLeast(0),
        confirmedOutfitId = confirmedOutfitId?.takeIf { it.isNotEmpty() },
        likedCount = likedCount.coerceAtLeast(0),
        skippedCount = skippedCount.coerceAtLeast(0),
        scrollIndex = scrollIndex.coerceAtLeast(0),
        scrollOffset = scrollOffset.coerceAtLeast(0),
    )
}

/**
 * 保存态对当前牌组解析合法落点（Issue #185）。确认套还在就落
 * 确认套并保留确认，确认优先于当前套；否则当前套还在落当前套；
 * 两个锚点都失效按保存序号钳到最近合法套并清确认。轮次计数、
 * 完成态与最近滑动只在同一牌组时保留，换批重置；昨天确认与
 * 牌组无关，换批也保留（跨日清理不在本项范围）。完成态与落点
 * 不一致（不在最后一套）视为损坏丢弃，不锁死中途牌组。
 */
fun resolveTodaySavedState(
    saved: TodaySavedState,
    outfits: List<TodayOutfit>,
    deckKey: String,
): TodaySavedState {
    require(outfits.isNotEmpty()) { "今日搭配至少要有一套" }
    val valid = saved.validated() ?: TodaySavedState()
    val sameDeck = valid.deckKey == deckKey
    val confirmedIndex = valid.confirmedOutfitId
        ?.let { id -> outfits.indexOfFirst { it.id == id } }
        ?.takeIf { it >= 0 }
    val currentAnchorIndex = valid.currentOutfitId
        ?.let { id -> outfits.indexOfFirst { it.id == id } }
        ?.takeIf { it >= 0 }
    val index = confirmedIndex ?: currentAnchorIndex
        ?: valid.currentIndex.coerceIn(0, outfits.lastIndex)
    var liked = if (sameDeck) valid.likedCount else 0
    var skipped = if (sameDeck) valid.skippedCount else 0
    // 一轮每套至多记一次，计数总和超过套数是损坏数据，整组重置。
    if (liked + skipped > outfits.size) {
        liked = 0
        skipped = 0
    }
    return TodaySavedState(
        deckKey = deckKey,
        currentOutfitId = outfits[index].id,
        currentIndex = index,
        confirmedOutfitId = confirmedIndex?.let { outfits[it].id },
        finished = sameDeck && valid.finished && index == outfits.lastIndex,
        likedCount = liked,
        skippedCount = skipped,
        lastSwipeLiked = if (sameDeck) valid.lastSwipeLiked else null,
        yesterdayWore = valid.yesterdayWore,
        scrollIndex = 0,
        scrollOffset = valid.scrollOffset,
    )
}

/**
 * 保存态 Saver。全部转成 Bundle 可存的字符串列表，布尔三态用
 * 1/0/空编码；恢复数据损坏或未知 schema 回默认状态，不猜测恢复。
 */
val TodaySavedStateSaver: Saver<TodaySavedState, Any> = listSaver(
    save = { state ->
        fun tri(value: Boolean?): String = when (value) {
            true -> "1"
            false -> "0"
            null -> ""
        }
        listOf(
            state.schemaVersion.toString(),
            state.deckKey.orEmpty(),
            state.currentOutfitId.orEmpty(),
            state.currentIndex.toString(),
            state.confirmedOutfitId.orEmpty(),
            if (state.finished) "1" else "0",
            state.likedCount.toString(),
            state.skippedCount.toString(),
            tri(state.lastSwipeLiked),
            tri(state.yesterdayWore),
            state.scrollIndex.toString(),
            state.scrollOffset.toString(),
        )
    },
    restore = { saved ->
        fun tri(raw: String): Boolean? = when (raw) {
            "1" -> true
            "0" -> false
            "" -> null
            else -> throw IllegalArgumentException("三态字段损坏")
        }
        runCatching {
            TodaySavedState(
                schemaVersion = saved[0].toInt(),
                deckKey = saved[1].takeIf { it.isNotEmpty() },
                currentOutfitId = saved[2].takeIf { it.isNotEmpty() },
                currentIndex = saved[3].toInt(),
                confirmedOutfitId = saved[4].takeIf { it.isNotEmpty() },
                finished = when (saved[5]) {
                    "1" -> true
                    "0" -> false
                    else -> throw IllegalArgumentException("完成态字段损坏")
                },
                likedCount = saved[6].toInt(),
                skippedCount = saved[7].toInt(),
                lastSwipeLiked = tri(saved[8]),
                yesterdayWore = tri(saved[9]),
                scrollIndex = saved[10].toInt(),
                scrollOffset = saved[11].toInt(),
            ).validated()
        }.getOrNull() ?: TodaySavedState()
    },
)

/** 今日大卡滑动判定结果。左滑跳过、右滑喜欢，未过阈值不切换。 */
enum class TodaySwipe { SKIP, LIKE, NONE }

/**
 * 按水平拖拽总位移判定切换方向。阈值由界面按 dp 换算传入，
 * 纯逻辑方便单元测试；位移不足或阈值非法都不切换。
 */
/**
 * 单品短名（Issue #363）：一行 4-6 字，超长取前 5 字加省略号，
 * 不改卡高；完整名称仍在读屏文案与单品详情里。
 */
fun todayShortItemName(name: String): String {
    val trimmed = name.trim()
    return if (trimmed.length <= 6) trimmed else trimmed.take(5) + "…"
}

fun todaySwipeDecision(totalDragPx: Float, thresholdPx: Float): TodaySwipe {
    if (thresholdPx <= 0f) return TodaySwipe.NONE
    return when {
        totalDragPx <= -thresholdPx -> TodaySwipe.SKIP
        totalDragPx >= thresholdPx -> TodaySwipe.LIKE
        else -> TodaySwipe.NONE
    }
}

/**
 * 带速度的滑动判定（Issue #386）：位移阈值 72dp 口径不变，
 * 轻扫（同向速度达到阈值且位移达到最小距离）也提交，
 * 强反向松手回弹不提交、绝不反向提交。判定规则与洗牌共用
 * cardSwipeDirection，阈值由界面按 dp 换算成 px 与 px/s 传入。
 */
fun todaySwipeDecision(
    totalDragPx: Float,
    thresholdPx: Float,
    velocityPxPerSec: Float,
    flickVelocityThresholdPxPerSec: Float,
    flickMinDistancePx: Float,
): TodaySwipe = when (
    cardSwipeDirection(
        offsetPx = totalDragPx,
        velocityPxPerSec = velocityPxPerSec,
        commitThresholdPx = thresholdPx,
        flickVelocityThresholdPxPerSec = flickVelocityThresholdPxPerSec,
        flickMinDistancePx = flickMinDistancePx,
    )
) {
    -1 -> TodaySwipe.SKIP
    1 -> TodaySwipe.LIKE
    else -> TodaySwipe.NONE
}

/**
 * 真实日期行（Issue #232）：按当天日期生成，不写死，
 * 也不带假温度；天气走查看天气入口跳本地天气应用。
 */
fun todayDateLine(date: java.time.LocalDate): String {
    val weekday = when (date.dayOfWeek) {
        java.time.DayOfWeek.MONDAY -> "星期一"
        java.time.DayOfWeek.TUESDAY -> "星期二"
        java.time.DayOfWeek.WEDNESDAY -> "星期三"
        java.time.DayOfWeek.THURSDAY -> "星期四"
        java.time.DayOfWeek.FRIDAY -> "星期五"
        java.time.DayOfWeek.SATURDAY -> "星期六"
        java.time.DayOfWeek.SUNDAY -> "星期日"
    }
    return "${date.monthValue}月${date.dayOfMonth}日 $weekday"
}

/** 演示数据，带演示标签使用。真数据接线后删除，界面零改动。 */
val demoTodayOutfits: List<TodayOutfit> = listOf(
    TodayOutfit(
        id = "demo-1",
        weatherLine = "",
        reason = "羊绒大衣配直筒西裤，保暖又利落。",
        items = listOf(
            TodayItem("羊绒大衣", "驼色", GarmentKind.COAT, colorTier = 0, id = "outer-coat", category = Category.OUTERWEAR),
            TodayItem("针织打底", "奶白", GarmentKind.TOP, colorTier = 1, id = "top-knit", category = Category.TOP),
            TodayItem("直筒西裤", "浅灰", GarmentKind.BOTTOM, colorTier = 2, id = "bottom-trousers", category = Category.BOTTOM),
            TodayItem("乐福鞋", "黑色", GarmentKind.SHOES, colorTier = 3, id = "shoes-loafers", category = Category.SHOES),
            TodayItem("小号托特包", "燕麦棕", GarmentKind.BAG, colorTier = 0, id = "bag-tote", category = Category.BAG),
        ),
    ),
    TodayOutfit(
        id = "demo-2",
        weatherLine = "",
        reason = "米色风衣配牛仔裤，轻便又精神。",
        items = listOf(
            TodayItem("米色风衣", "米色", GarmentKind.COAT, colorTier = 1, id = "demo2-coat", category = Category.OUTERWEAR),
            TodayItem("条纹衬衫", "蓝白", GarmentKind.TOP, colorTier = 2, id = "top-stripe", category = Category.TOP),
            TodayItem("直筒牛仔裤", "深蓝", GarmentKind.BOTTOM, colorTier = 3, id = "bottom-jeans", category = Category.BOTTOM),
            TodayItem("小白鞋", "白色", GarmentKind.SHOES, colorTier = 1, id = "shoes-white", category = Category.SHOES),
            TodayItem("帆布包", "米白", GarmentKind.BAG, colorTier = 1, id = "bag-canvas", category = Category.BAG),
        ),
    ),
    TodayOutfit(
        id = "demo-3",
        weatherLine = "",
        reason = "深灰大衣配针织裙，温柔里带一点利落。",
        items = listOf(
            TodayItem("深灰大衣", "深灰", GarmentKind.COAT, colorTier = 3, id = "demo3-coat", category = Category.OUTERWEAR),
            TodayItem("高领针织", "燕麦", GarmentKind.TOP, colorTier = 0, id = "demo3-top", category = Category.TOP),
            TodayItem("针织半裙", "奶白", GarmentKind.DRESS, colorTier = 1, id = "bottom-skirt", category = Category.DRESS),
            TodayItem("短靴", "黑色", GarmentKind.SHOES, colorTier = 3, id = "demo3-shoes", category = Category.SHOES),
            TodayItem("腋下包", "黑色", GarmentKind.BAG, colorTier = 3, id = "bag-underarm", category = Category.BAG),
        ),
    ),
    TodayOutfit(
        id = "demo-4",
        weatherLine = "",
        reason = "蜜桃针织配浅色西裤，气色看起来更好。",
        items = listOf(
            TodayItem("短款外套", "奶白", GarmentKind.COAT, colorTier = 1, id = "demo4-coat", category = Category.OUTERWEAR),
            TodayItem("蜜桃针织", "蜜桃粉", GarmentKind.TOP, colorTier = 4, id = "top-peach", category = Category.TOP),
            TodayItem("浅色西裤", "米白", GarmentKind.BOTTOM, colorTier = 1, id = "demo4-bottom", category = Category.BOTTOM),
            TodayItem("玛丽珍鞋", "驼色", GarmentKind.SHOES, colorTier = 0, id = "shoes-maryjane", category = Category.SHOES),
            TodayItem("小方包", "驼色", GarmentKind.BAG, colorTier = 0, id = "demo4-bag", category = Category.BAG),
        ),
    ),
)

/**
 * 每日推荐演示套 10 套（Issue #137）：前四套与设计初始套一致，
 * 后六套复用演示池已有单品 id 组合，详情与定版按 id 可解析。
 * 只有衣橱为空时今日页才回退本组并标演示（Issue #232）；
 * 真实推荐由宿主管线按每日 10 套产出，组合不足时如实少于 10 套。
 */
val demoDailyOutfits: List<TodayOutfit> = demoTodayOutfits + listOf(
    TodayOutfit(
        id = "demo-5",
        weatherLine = "",
        reason = "深灰西装配条纹衬衫，通勤利落不出错。",
        items = listOf(
            TodayItem("深灰西装", "深灰", GarmentKind.COAT, colorTier = 3, id = "outer-blazer", category = Category.OUTERWEAR),
            TodayItem("条纹衬衫", "蓝白", GarmentKind.TOP, colorTier = 2, id = "top-stripe", category = Category.TOP),
            TodayItem("直筒西裤", "浅灰", GarmentKind.BOTTOM, colorTier = 2, id = "bottom-trousers", category = Category.BOTTOM),
            TodayItem("乐福鞋", "黑色", GarmentKind.SHOES, colorTier = 3, id = "shoes-loafers", category = Category.SHOES),
            TodayItem("小号托特包", "燕麦棕", GarmentKind.BAG, colorTier = 0, id = "bag-tote", category = Category.BAG),
        ),
    ),
    TodayOutfit(
        id = "demo-6",
        weatherLine = "",
        reason = "奶白开衫配针织半裙，温柔又轻便。",
        items = listOf(
            TodayItem("针织开衫", "奶白", GarmentKind.COAT, colorTier = 1, id = "outer-cardigan", category = Category.OUTERWEAR),
            TodayItem("白衬衫", "白色", GarmentKind.TOP, colorTier = 1, id = "top-washing", category = Category.TOP),
            TodayItem("针织半裙", "奶白", GarmentKind.DRESS, colorTier = 1, id = "bottom-skirt", category = Category.DRESS),
            TodayItem("玛丽珍鞋", "驼色", GarmentKind.SHOES, colorTier = 0, id = "shoes-maryjane", category = Category.SHOES),
            TodayItem("帆布包", "米白", GarmentKind.BAG, colorTier = 1, id = "bag-canvas", category = Category.BAG),
        ),
    ),
    TodayOutfit(
        id = "demo-7",
        weatherLine = "",
        reason = "羊绒大衣配牛仔裤，保暖里带休闲。",
        items = listOf(
            TodayItem("羊绒大衣", "驼色", GarmentKind.COAT, colorTier = 0, id = "outer-coat", category = Category.OUTERWEAR),
            TodayItem("蜜桃针织", "蜜桃粉", GarmentKind.TOP, colorTier = 4, id = "top-peach", category = Category.TOP),
            TodayItem("直筒牛仔裤", "深蓝", GarmentKind.BOTTOM, colorTier = 3, id = "bottom-jeans", category = Category.BOTTOM),
            TodayItem("小白鞋", "白色", GarmentKind.SHOES, colorTier = 1, id = "shoes-white", category = Category.SHOES),
            TodayItem("帆布包", "米白", GarmentKind.BAG, colorTier = 1, id = "bag-canvas", category = Category.BAG),
        ),
    ),
    TodayOutfit(
        id = "demo-8",
        weatherLine = "",
        reason = "深灰西装配针织半裙，柔和又有型。",
        items = listOf(
            TodayItem("深灰西装", "深灰", GarmentKind.COAT, colorTier = 3, id = "outer-blazer", category = Category.OUTERWEAR),
            TodayItem("针织打底", "奶白", GarmentKind.TOP, colorTier = 1, id = "top-knit", category = Category.TOP),
            TodayItem("针织半裙", "奶白", GarmentKind.DRESS, colorTier = 1, id = "bottom-skirt", category = Category.DRESS),
            TodayItem("乐福鞋", "黑色", GarmentKind.SHOES, colorTier = 3, id = "shoes-loafers", category = Category.SHOES),
            TodayItem("腋下包", "黑色", GarmentKind.BAG, colorTier = 3, id = "bag-underarm", category = Category.BAG),
        ),
    ),
    TodayOutfit(
        id = "demo-9",
        weatherLine = "",
        reason = "奶白开衫配西裤，干净清爽。",
        items = listOf(
            TodayItem("针织开衫", "奶白", GarmentKind.COAT, colorTier = 1, id = "outer-cardigan", category = Category.OUTERWEAR),
            TodayItem("条纹衬衫", "蓝白", GarmentKind.TOP, colorTier = 2, id = "top-stripe", category = Category.TOP),
            TodayItem("直筒西裤", "浅灰", GarmentKind.BOTTOM, colorTier = 2, id = "bottom-trousers", category = Category.BOTTOM),
            TodayItem("小白鞋", "白色", GarmentKind.SHOES, colorTier = 1, id = "shoes-white", category = Category.SHOES),
            TodayItem("小号托特包", "燕麦棕", GarmentKind.BAG, colorTier = 0, id = "bag-tote", category = Category.BAG),
        ),
    ),
    TodayOutfit(
        id = "demo-10",
        weatherLine = "",
        reason = "羊绒大衣配针织半裙，暖和又显气质。",
        items = listOf(
            TodayItem("羊绒大衣", "驼色", GarmentKind.COAT, colorTier = 0, id = "outer-coat", category = Category.OUTERWEAR),
            TodayItem("白衬衫", "白色", GarmentKind.TOP, colorTier = 1, id = "top-washing", category = Category.TOP),
            TodayItem("针织半裙", "奶白", GarmentKind.DRESS, colorTier = 1, id = "bottom-skirt", category = Category.DRESS),
            TodayItem("玛丽珍鞋", "驼色", GarmentKind.SHOES, colorTier = 0, id = "shoes-maryjane", category = Category.SHOES),
            TodayItem("腋下包", "黑色", GarmentKind.BAG, colorTier = 3, id = "bag-underarm", category = Category.BAG),
        ),
    ),
)

/** 每日推荐套数（Issue #137 用户裁决）：今日页每天推 10 套左右滑。 */
const val DAILY_RECOMMENDATION_COUNT = 10
