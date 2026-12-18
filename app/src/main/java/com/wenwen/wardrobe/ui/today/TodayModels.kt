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
)

/** 一套今日搭配。理由只给一句话，天气一句带穿衣提示。 */
data class TodayOutfit(
    val id: String,
    val weatherLine: String,
    val reason: String,
    val items: List<TodayItem>,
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
 * 规则：换一套换到最后一套为止，换完提示就这几套并保留当前套；
 * 大卡左滑下一套、右滑上一套（Issue #137），首尾停住不循环，
 * 与换一套按钮共用同一状态；点就穿这套后进入已确认，不再重复
 * 推荐，换一套与左右滑同时停用；
 * 昨天穿什么同屏一键确认，确认后只显示记录结果。
 */
class TodayController(outfits: List<TodayOutfit>) {
    init {
        require(outfits.isNotEmpty()) { "今日搭配至少要有一套" }
        require(outfits.all { it.items.size == 5 }) { "每套搭配固定展示 5 件单品" }
    }

    private val outfits = outfits.toList()

    var currentIndex: Int = 0
        private set
    var confirmed: Boolean = false
        private set
    var liked: Boolean = false
        private set
    var favorited: Boolean = false
        private set
    var swapExhausted: Boolean = false
        private set

    /** 昨天是否穿了那套，null 表示还没确认。 */
    var yesterdayWore: Boolean? = null
        private set

    val current: TodayOutfit get() = outfits[currentIndex]
    val outfitCount: Int get() = outfits.size
    val pageLabel: String get() = "${currentIndex + 1} / ${outfits.size}"
    val canSwap: Boolean get() = !confirmed

    /** 换下一套。成功返回 true；已确认或换完返回 false 并保留当前套。 */
    fun swap(): Boolean {
        if (confirmed) return false
        if (currentIndex >= outfits.lastIndex) {
            swapExhausted = true
            return false
        }
        currentIndex++
        liked = false
        favorited = false
        if (currentIndex >= outfits.lastIndex) swapExhausted = true
        return true
    }

    /** 回上一套（大卡右滑）。成功返回 true；已确认或已是第一套返回 false。 */
    fun previous(): Boolean {
        if (confirmed) return false
        if (currentIndex <= 0) return false
        currentIndex--
        liked = false
        favorited = false
        swapExhausted = currentIndex >= outfits.lastIndex
        return true
    }

    /** 就穿这套。确认后不再重复推荐，重复点击不改变状态。 */
    fun confirm() {
        confirmed = true
    }

    fun toggleLike() {
        liked = !liked
    }

    fun toggleFavorite() {
        favorited = !favorited
    }

    fun confirmYesterday(wore: Boolean) {
        if (yesterdayWore == null) yesterdayWore = wore
    }
}

/** 今日大卡滑动判定结果。左滑下一套、右滑上一套，未过阈值不切换。 */
enum class TodaySwipe { NEXT, PREVIOUS, NONE }

/**
 * 按水平拖拽总位移判定切换方向。阈值由界面按 dp 换算传入，
 * 纯逻辑方便单元测试；位移不足或阈值非法都不切换。
 */
fun todaySwipeDecision(totalDragPx: Float, thresholdPx: Float): TodaySwipe {
    if (thresholdPx <= 0f) return TodaySwipe.NONE
    return when {
        totalDragPx <= -thresholdPx -> TodaySwipe.NEXT
        totalDragPx >= thresholdPx -> TodaySwipe.PREVIOUS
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
