package com.wenwen.wardrobe.ui.today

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
     * 常穿不足时引导录入。生产宿主在真实衣橱凑不齐五部位时回退演示套
     * 显示穿搭卡（Issue #137），不再用本状态整卡消失；本状态只留作
     * 界面预览与截图基准，文案口径与真实判定不一致的问题随之退役。
     */
    data class Empty(val commonCount: Int, val targetCount: Int = 30) : TodayUiState

    /** 推荐失败保留上一套，没有上一套时只显示失败卡。 */
    data class Error(val message: String, val retainedOutfit: TodayOutfit? = null) : TodayUiState

    data class Content(val outfits: List<TodayOutfit>) : TodayUiState
}

/**
 * 今日页交互状态。纯逻辑不依赖界面，方便单元测试。
 * 规则（Issue #137，用户 2026-12-19 裁决）：今日只留一个穿搭卡，
 * 每日推荐 10 套；大卡左滑跳过、右滑喜欢，两者都收集喜好信号
 * 并进下一套，刷完进入完成态保留最后一套，不循环；
 * 「换一套」按钮与左滑同义（跳过）；点就穿这套后进入已确认，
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

    private val outfits = outfits.toList()

    var currentIndex: Int = 0
        private set
    var confirmed: Boolean = false
        private set
    // 收藏/喜欢按套记：初值来自 Room 已保存标记，宿主回写成功后
    // 经 setLiked/setFavorited 更新；滑到别的套再滑回来不串套。
    private val likedByIndex = mutableMapOf<Int, Boolean>()
    private val favoritedByIndex = mutableMapOf<Int, Boolean>()
    val liked: Boolean get() = likedByIndex[currentIndex] ?: current.isLiked
    val favorited: Boolean get() = favoritedByIndex[currentIndex] ?: current.isFavorite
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

    /** 换一套按钮与左滑同义：跳过当前套并收集不喜欢信号。 */
    fun swap(): Boolean = swipePreference(liked = false) != null

    /**
     * 中性进下一套，不收集喜好（试穿页换一套用）：
     * 已确认、已刷完或已是最后一套返回 false 并保留当前套。
     */
    fun advance(): Boolean {
        if (confirmed || finished) return false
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
    }

    /** 宿主回写 Room 成功后才调用，失败不改显示状态（Issue #169）。 */
    fun setLiked(value: Boolean) {
        likedByIndex[currentIndex] = value
    }

    fun setFavorited(value: Boolean) {
        favoritedByIndex[currentIndex] = value
    }

    /** 异步回写按套 id 落状态（终审 P1）：期间滑到别的套不串卡。 */
    fun setLikedFor(outfitId: String, value: Boolean) {
        val index = outfits.indexOfFirst { it.id == outfitId }
        if (index >= 0) likedByIndex[index] = value
    }

    fun setFavoritedFor(outfitId: String, value: Boolean) {
        val index = outfits.indexOfFirst { it.id == outfitId }
        if (index >= 0) favoritedByIndex[index] = value
    }

    /** 试穿页沿用内存切换（其真回写在治假试穿子项）；今日页不走这里。 */
    fun toggleLike() = setLiked(!liked)

    fun toggleFavorite() = setFavorited(!favorited)

    fun confirmYesterday(wore: Boolean) {
        if (yesterdayWore == null) yesterdayWore = wore
    }
}

/** 今日大卡滑动判定结果。左滑跳过、右滑喜欢，未过阈值不切换。 */
enum class TodaySwipe { SKIP, LIKE, NONE }

/**
 * 按水平拖拽总位移判定切换方向。阈值由界面按 dp 换算传入，
 * 纯逻辑方便单元测试；位移不足或阈值非法都不切换。
 */
fun todaySwipeDecision(totalDragPx: Float, thresholdPx: Float): TodaySwipe {
    if (thresholdPx <= 0f) return TodaySwipe.NONE
    return when {
        totalDragPx <= -thresholdPx -> TodaySwipe.SKIP
        totalDragPx >= thresholdPx -> TodaySwipe.LIKE
        else -> TodaySwipe.NONE
    }
}

/** 天气拿不到时只显示日期，不显示假天气。 */
fun todaySubtitle(weatherLine: String?, dateLine: String): String =
    weatherLine?.takeIf { it.isNotBlank() } ?: dateLine

/** 演示数据，带演示标签使用。真数据接线后删除，界面零改动。 */
val demoTodayOutfits: List<TodayOutfit> = listOf(
    TodayOutfit(
        id = "demo-1",
        weatherLine = "今天 12°C 多云 · 微风",
        reason = "羊绒大衣配直筒西裤，保暖又利落。",
        items = listOf(
            TodayItem("羊绒大衣", "驼色", GarmentKind.COAT, colorTier = 0, id = "outer-coat"),
            TodayItem("针织打底", "奶白", GarmentKind.TOP, colorTier = 1, id = "top-knit"),
            TodayItem("直筒西裤", "浅灰", GarmentKind.BOTTOM, colorTier = 2, id = "bottom-trousers"),
            TodayItem("乐福鞋", "黑色", GarmentKind.SHOES, colorTier = 3, id = "shoes-loafers"),
            TodayItem("小号托特包", "燕麦棕", GarmentKind.BAG, colorTier = 0, id = "bag-tote"),
        ),
    ),
    TodayOutfit(
        id = "demo-2",
        weatherLine = "今天 12°C 多云 · 微风",
        reason = "米色风衣配牛仔裤，轻便又精神。",
        items = listOf(
            TodayItem("米色风衣", "米色", GarmentKind.COAT, colorTier = 1, id = "demo2-coat"),
            TodayItem("条纹衬衫", "蓝白", GarmentKind.TOP, colorTier = 2, id = "top-stripe"),
            TodayItem("直筒牛仔裤", "深蓝", GarmentKind.BOTTOM, colorTier = 3, id = "bottom-jeans"),
            TodayItem("小白鞋", "白色", GarmentKind.SHOES, colorTier = 1, id = "shoes-white"),
            TodayItem("帆布包", "米白", GarmentKind.BAG, colorTier = 1, id = "bag-canvas"),
        ),
    ),
    TodayOutfit(
        id = "demo-3",
        weatherLine = "今天 12°C 多云 · 微风",
        reason = "深灰大衣配针织裙，温柔里带一点利落。",
        items = listOf(
            TodayItem("深灰大衣", "深灰", GarmentKind.COAT, colorTier = 3, id = "demo3-coat"),
            TodayItem("高领针织", "燕麦", GarmentKind.TOP, colorTier = 0, id = "demo3-top"),
            TodayItem("针织半裙", "奶白", GarmentKind.DRESS, colorTier = 1, id = "bottom-skirt"),
            TodayItem("短靴", "黑色", GarmentKind.SHOES, colorTier = 3, id = "demo3-shoes"),
            TodayItem("腋下包", "黑色", GarmentKind.BAG, colorTier = 3, id = "bag-underarm"),
        ),
    ),
    TodayOutfit(
        id = "demo-4",
        weatherLine = "今天 12°C 多云 · 微风",
        reason = "蜜桃针织配浅色西裤，气色看起来更好。",
        items = listOf(
            TodayItem("短款外套", "奶白", GarmentKind.COAT, colorTier = 1, id = "demo4-coat"),
            TodayItem("蜜桃针织", "蜜桃粉", GarmentKind.TOP, colorTier = 4, id = "top-peach"),
            TodayItem("浅色西裤", "米白", GarmentKind.BOTTOM, colorTier = 1, id = "demo4-bottom"),
            TodayItem("玛丽珍鞋", "驼色", GarmentKind.SHOES, colorTier = 0, id = "shoes-maryjane"),
            TodayItem("小方包", "驼色", GarmentKind.BAG, colorTier = 0, id = "demo4-bag"),
        ),
    ),
)

/**
 * 每日推荐演示套 10 套（Issue #137）：前四套与设计初始套一致，
 * 后六套复用演示池已有单品 id 组合，详情与定版按 id 可解析。
 * 真实衣橱凑不齐五部位时今日页回退本组并标演示；
 * 真实推荐由宿主管线按每日 10 套产出，组合不足时如实少于 10 套。
 */
val demoDailyOutfits: List<TodayOutfit> = demoTodayOutfits + listOf(
    TodayOutfit(
        id = "demo-5",
        weatherLine = "今天 12°C 多云 · 微风",
        reason = "深灰西装配条纹衬衫，通勤利落不出错。",
        items = listOf(
            TodayItem("深灰西装", "深灰", GarmentKind.COAT, colorTier = 3, id = "outer-blazer"),
            TodayItem("条纹衬衫", "蓝白", GarmentKind.TOP, colorTier = 2, id = "top-stripe"),
            TodayItem("直筒西裤", "浅灰", GarmentKind.BOTTOM, colorTier = 2, id = "bottom-trousers"),
            TodayItem("乐福鞋", "黑色", GarmentKind.SHOES, colorTier = 3, id = "shoes-loafers"),
            TodayItem("小号托特包", "燕麦棕", GarmentKind.BAG, colorTier = 0, id = "bag-tote"),
        ),
    ),
    TodayOutfit(
        id = "demo-6",
        weatherLine = "今天 12°C 多云 · 微风",
        reason = "奶白开衫配针织半裙，温柔又轻便。",
        items = listOf(
            TodayItem("针织开衫", "奶白", GarmentKind.COAT, colorTier = 1, id = "outer-cardigan"),
            TodayItem("白衬衫", "白色", GarmentKind.TOP, colorTier = 1, id = "top-washing"),
            TodayItem("针织半裙", "奶白", GarmentKind.DRESS, colorTier = 1, id = "bottom-skirt"),
            TodayItem("玛丽珍鞋", "驼色", GarmentKind.SHOES, colorTier = 0, id = "shoes-maryjane"),
            TodayItem("帆布包", "米白", GarmentKind.BAG, colorTier = 1, id = "bag-canvas"),
        ),
    ),
    TodayOutfit(
        id = "demo-7",
        weatherLine = "今天 12°C 多云 · 微风",
        reason = "羊绒大衣配牛仔裤，保暖里带休闲。",
        items = listOf(
            TodayItem("羊绒大衣", "驼色", GarmentKind.COAT, colorTier = 0, id = "outer-coat"),
            TodayItem("蜜桃针织", "蜜桃粉", GarmentKind.TOP, colorTier = 4, id = "top-peach"),
            TodayItem("直筒牛仔裤", "深蓝", GarmentKind.BOTTOM, colorTier = 3, id = "bottom-jeans"),
            TodayItem("小白鞋", "白色", GarmentKind.SHOES, colorTier = 1, id = "shoes-white"),
            TodayItem("帆布包", "米白", GarmentKind.BAG, colorTier = 1, id = "bag-canvas"),
        ),
    ),
    TodayOutfit(
        id = "demo-8",
        weatherLine = "今天 12°C 多云 · 微风",
        reason = "深灰西装配针织半裙，柔和又有型。",
        items = listOf(
            TodayItem("深灰西装", "深灰", GarmentKind.COAT, colorTier = 3, id = "outer-blazer"),
            TodayItem("针织打底", "奶白", GarmentKind.TOP, colorTier = 1, id = "top-knit"),
            TodayItem("针织半裙", "奶白", GarmentKind.DRESS, colorTier = 1, id = "bottom-skirt"),
            TodayItem("乐福鞋", "黑色", GarmentKind.SHOES, colorTier = 3, id = "shoes-loafers"),
            TodayItem("腋下包", "黑色", GarmentKind.BAG, colorTier = 3, id = "bag-underarm"),
        ),
    ),
    TodayOutfit(
        id = "demo-9",
        weatherLine = "今天 12°C 多云 · 微风",
        reason = "奶白开衫配西裤，干净清爽。",
        items = listOf(
            TodayItem("针织开衫", "奶白", GarmentKind.COAT, colorTier = 1, id = "outer-cardigan"),
            TodayItem("条纹衬衫", "蓝白", GarmentKind.TOP, colorTier = 2, id = "top-stripe"),
            TodayItem("直筒西裤", "浅灰", GarmentKind.BOTTOM, colorTier = 2, id = "bottom-trousers"),
            TodayItem("小白鞋", "白色", GarmentKind.SHOES, colorTier = 1, id = "shoes-white"),
            TodayItem("小号托特包", "燕麦棕", GarmentKind.BAG, colorTier = 0, id = "bag-tote"),
        ),
    ),
    TodayOutfit(
        id = "demo-10",
        weatherLine = "今天 12°C 多云 · 微风",
        reason = "羊绒大衣配针织半裙，暖和又显气质。",
        items = listOf(
            TodayItem("羊绒大衣", "驼色", GarmentKind.COAT, colorTier = 0, id = "outer-coat"),
            TodayItem("白衬衫", "白色", GarmentKind.TOP, colorTier = 1, id = "top-washing"),
            TodayItem("针织半裙", "奶白", GarmentKind.DRESS, colorTier = 1, id = "bottom-skirt"),
            TodayItem("玛丽珍鞋", "驼色", GarmentKind.SHOES, colorTier = 0, id = "shoes-maryjane"),
            TodayItem("腋下包", "黑色", GarmentKind.BAG, colorTier = 3, id = "bag-underarm"),
        ),
    ),
)

/** 每日推荐套数（Issue #137 用户裁决）：今日页每天推 10 套左右滑。 */
const val DAILY_RECOMMENDATION_COUNT = 10
