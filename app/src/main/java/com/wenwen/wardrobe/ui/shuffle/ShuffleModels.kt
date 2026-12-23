package com.wenwen.wardrobe.ui.shuffle

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.ui.gesture.cardRotationDegrees
import com.wenwen.wardrobe.ui.gesture.cardSwipeDirection
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.today.TodayItem
import com.wenwen.wardrobe.ui.today.TodayOutfit
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.listSaver

/** 洗牌页状态互斥，判定在宿主，界面只负责显示。 */
sealed interface ShuffleUiState {
    data object Loading : ShuffleUiState

    /** 单品太少凑不出一套时提示录入，不硬凑，不回退演示牌组。 */
    data class Empty(val availableCount: Int) : ShuffleUiState

    /** 读取失败。文案说日常话，界面给重试入口，不塞演示牌组。 */
    data class Error(val message: String) : ShuffleUiState

    data class Content(
        val outfits: List<TodayOutfit>,
        /** 有旧牌组但这次没读成功时的提示，内容仍是上次读到的真实单品。 */
        val warning: String? = null,
    ) : ShuffleUiState
}

/** 滑动判定结果。左滑跳过、右滑喜欢，未过阈值弹回。 */
enum class SwipeDecision { SKIP, LIKE, NONE }

/**
 * 滑动判定，纯逻辑方便单元测试（Issue #386）。
 * 与今日共用同一套提交手感：位移阈值固定 72dp（不再按卡宽
 * 三成，约 99dp 太重），轻扫同向速度加最小位移也提交，
 * 强反向松手回弹不提交、绝不反向提交。阈值由界面按 dp
 * 换算成 px 与 px/s 传入，卡宽只决定飞出距离与旋转比例。
 */
fun swipeDecision(
    offsetPx: Float,
    velocityPxPerSec: Float,
    commitThresholdPx: Float,
    flickVelocityThresholdPxPerSec: Float,
    flickMinDistancePx: Float,
): SwipeDecision = when (
    cardSwipeDirection(
        offsetPx = offsetPx,
        velocityPxPerSec = velocityPxPerSec,
        commitThresholdPx = commitThresholdPx,
        flickVelocityThresholdPxPerSec = flickVelocityThresholdPxPerSec,
        flickMinDistancePx = flickMinDistancePx,
    )
) {
    -1 -> SwipeDecision.SKIP
    1 -> SwipeDecision.LIKE
    else -> SwipeDecision.NONE
}

/** 跟手旋转角度，与今日同式：按卡宽比例，钳制正负 5 度。 */
fun swipeRotationDegrees(offsetPx: Float, widthPx: Float): Float =
    cardRotationDegrees(offsetPx, widthPx)

/**
 * 洗牌页交互状态。纯逻辑不依赖界面，方便单元测试。
 * 规则：
 * - 跳过和喜欢都进下一张，喜欢同时把这套存下来，刷完进入完成态，可重新洗；
 * - 锁定的是单品部位，锁定的单品在后续含该部位的套里保留，
 *   不含该部位的套不注入（上装锁不进连衣裙套），其余部位继续换；
 * - 连续跳过五套提示可以锁定一件再洗，不强推；
 * - 重新洗牌回到第一套并清掉锁定，已喜欢的保留。
 */
class ShuffleController(outfits: List<TodayOutfit>) {
    init {
        require(outfits.isNotEmpty()) { "洗牌搭配至少要有一套" }
        // 复用今日成套门槛（Issue #307）：少于 5 件也能洗，件数 1 到 5。
        // 构成合法性由牌组过滤保证，演示套构成特殊不在此拦。
        require(outfits.all { it.items.size in 1..5 }) { "每套搭配 1 到 5 件单品" }
    }

    private var outfits = outfits.toList()

    /** 锁定按部位存：少件套构成不同，按下标锁会把外套顶到上装位置。 */
    private val lockedByKind = mutableMapOf<GarmentKind, TodayItem>()
    private val liked = mutableListOf<TodayOutfit>()

    var currentIndex: Int = 0
        private set
    var skippedCount: Int = 0
        private set
    /**
     * 牌组同步序号（Issue #521 终审）：宿主在 effect 里 reconcile
     * 换牌组时递增，界面读它触发重组，不留旧卡画面与新牌组错位。
     */
    var deckRevision: Int by mutableIntStateOf(0)
        private set

    var consecutiveSkips: Int = 0
        private set
    var finished: Boolean = false
        private set

    /** 当前选中的单品位置，锁定按钮作用在它身上。 */
    var selectedSlot: Int = 0
        private set

    val outfitCount: Int get() = outfits.size
    val likedOutfits: List<TodayOutfit> get() = liked.toList()
    /** 当前套里被锁部位对应的下标，抽屉与界面按下标展示。 */
    val lockedSlots: Set<Int>
        get() = outfits[currentIndex].items.indices
            .filter { outfits[currentIndex].items[it].kind in lockedByKind }
            .toSet()
    val pageLabel: String get() = "${currentIndex + 1} / ${outfits.size}"

    /** 连续跳过五套后提示锁定一件再洗；已经锁了单品就不再提示。 */
    val showLockHint: Boolean
        get() = consecutiveSkips >= 5 && !finished && lockedByKind.isEmpty()

    /** 把锁定单品覆盖到一套的同部位位置；套里没有该部位就不注入。 */
    private fun applyLocks(
        base: TodayOutfit,
        locks: Map<GarmentKind, TodayItem> = lockedByKind,
    ): TodayOutfit {
        if (locks.isEmpty()) return base
        return base.copy(items = base.items.map { item -> locks[item.kind] ?: item })
    }

    /** 当前套：锁定部位保留锁定单品，其余部位用本套单品。 */
    val current: TodayOutfit get() = applyLocks(outfits[currentIndex])

    val next: TodayOutfit?
        get() = outfits.getOrNull(currentIndex + 1)?.let { applyLocks(it) }

    fun isLocked(slot: Int): Boolean =
        outfits[currentIndex].items.getOrNull(slot)?.kind in lockedByKind

    fun selectSlot(slot: Int) {
        require(slot in outfits[currentIndex].items.indices) {
            "单品位置只能在当前套件数内"
        }
        selectedSlot = slot
    }

    /** 切套后选中位置钳制到新套件数内，少件套不越界。 */
    private fun clampSelectedSlot() {
        selectedSlot = selectedSlot.coerceIn(
            0, outfits[currentIndex].items.lastIndex.coerceAtLeast(0),
        )
    }

    /** 锁定或取消锁定选中单品的部位。返回锁定后的状态，true 表示已锁定。 */
    fun toggleLockSelected(): Boolean {
        clampSelectedSlot()
        val item = current.items[selectedSlot]
        return if (item.kind in lockedByKind) {
            lockedByKind.remove(item.kind)
            false
        } else {
            lockedByKind[item.kind] = item
            true
        }
    }

    /**
     * 按给定锁定位置还能不能组合出不同搭配（19 锁定抽屉判定）：
     * 后续还有套，且锁定位置固定后至少一个未锁定位置与当前实际组合不同。
     * 全锁定或剩余套覆盖后完全相同都算无可组合，不用数量阈值冒充。
     */
    fun canCombineWith(lockedSlots: Set<Int>): Boolean =
        nextCombinableIndex(lockedSlots) != null

    /** 抽屉下标映射为当前套部位锁定；下标越界整组无效返回 null。 */
    private fun locksForSlots(slots: Set<Int>): Map<GarmentKind, TodayItem>? {
        val base = outfits[currentIndex]
        if (slots.any { it !in base.items.indices }) return null
        val actual = current.items
        return slots.associate { slot -> actual[slot].kind to actual[slot] }
    }

    /**
     * 下一套可组合搭配的下标：按部位应用拟锁定后，
     * 候选套实际组合与当前拟锁定组合不同才算可组合，
     * 跨件数与跨构成都按最终组合判，不比下标。
     */
    private fun nextCombinableIndex(lockedSlots: Set<Int>): Int? {
        if (finished || currentIndex >= outfits.lastIndex) return null
        val locks = locksForSlots(lockedSlots) ?: return null
        val currentItems = applyLocks(outfits[currentIndex], locks).items
        return (currentIndex + 1..outfits.lastIndex).firstOrNull { index ->
            applyLocks(outfits[index], locks).items != currentItems
        }
    }

    /**
     * 整组应用锁定位置并继续洗牌（19 抽屉）：先校验可组合，
     * 一次替换全部锁定再进下一套；不可组合或位置越界整组不写入。
     * 不增加跳过计数，不自动喜欢当前套。
     */
    fun applyLockedSlotsAndContinue(lockedSlots: Set<Int>): Boolean {
        val locks = locksForSlots(lockedSlots) ?: return false
        // 先确认目标套存在再写锁定集合，失败整组不写入（原子）
        val target = nextCombinableIndex(lockedSlots) ?: return false
        lockedByKind.clear()
        lockedByKind.putAll(locks)
        currentIndex = target
        clampSelectedSlot()
        return true
    }

    /** 当前套是否已存到喜欢。按单品组合判重，锁定混搭也算一套。 */
    val currentLiked: Boolean get() = liked.any { sameOutfit(it, current) }

    /** 卡片右上角爱心：存下或取消存下当前套，不进下一张。返回存下后的状态。 */
    fun toggleSaveCurrent(): Boolean {
        val snapshot = current
        val existing = liked.indexOfFirst { sameOutfit(it, snapshot) }
        return if (existing >= 0) {
            liked.removeAt(existing)
            false
        } else {
            liked.add(snapshot)
            // 存下是喜欢信号，打断连续跳过；取消存下不重置
            consecutiveSkips = 0
            true
        }
    }

    /**
     * 喜欢指定套（落库回调专用）：只记这一套，不误伤届时当前套。
     * 指定套仍是当前套时才进下一张；已经切走只补记喜欢不推进。
     */
    fun likeOutfit(outfit: TodayOutfit): Boolean {
        if (liked.none { sameOutfit(it, outfit) }) liked.add(outfit)
        consecutiveSkips = 0
        return if (!finished && sameOutfit(current, outfit)) advance() else false
    }

    /**
     * 把指定套的喜欢状态设为目标值（落库回调专用），
     * 不操作届时当前套。返回设置后的状态。
     */
    fun setLiked(outfit: TodayOutfit, target: Boolean): Boolean {
        val existing = liked.indexOfFirst { sameOutfit(it, outfit) }
        if (target && existing < 0) {
            liked.add(outfit)
            consecutiveSkips = 0
        } else if (!target && existing >= 0) {
            liked.removeAt(existing)
        }
        return target
    }

    /**
     * 用 Room 已存喜欢同步会话（重进页面或 Room 发射后恢复）：
     * 爱心状态与完成页计数以已存标记为准，不只靠本次会话记忆。
     */
    fun setLikedOutfits(newLiked: List<TodayOutfit>) {
        liked.clear()
        newLiked.forEach { outfit ->
            if (liked.none { sameOutfit(it, outfit) }) liked.add(outfit)
        }
    }

    /** 跳过当前套。成功进下一张返回 true；刷完进入完成态返回 false。 */
    fun skip(): Boolean {
        if (finished) return false
        skippedCount++
        consecutiveSkips++
        return advance()
    }

    /** 喜欢当前套：存下来并进下一张。刷完进入完成态返回 false。 */
    fun like(): Boolean {
        if (finished) return false
        if (!currentLiked) liked.add(current)
        consecutiveSkips = 0
        return advance()
    }

    private fun advance(): Boolean {
        if (currentIndex >= outfits.lastIndex) {
            finished = true
            return false
        }
        currentIndex++
        clampSelectedSlot()
        return true
    }

    /** 重新洗牌：回到第一套，清掉锁定和跳过计数，已喜欢的保留。 */
    fun restart() {
        currentIndex = 0
        skippedCount = 0
        consecutiveSkips = 0
        finished = false
        selectedSlot = 0
        lockedByKind.clear()
    }

    /**
     * 同步最新真实牌组（Issue #166）：Room 发射增删单品时换牌组，
     * 不重置洗牌会话。当前套按单品 id 集合在新牌组里定位，找不到
     * 时下标钳制到新牌组范围内；锁定只保留单品 id 没变的位置并
     * 换成新对象；已喜欢只保留仍在新牌组里的套；刷完状态按新
     * 牌组重算。空牌组不调用本方法，宿主走空状态。
     */
    fun reconcileOutfits(
        newOutfits: List<TodayOutfit>,
        availableItemIds: Set<String>? = null,
    ) {
        require(newOutfits.isNotEmpty()) { "洗牌搭配至少要有一套" }
        require(newOutfits.all { it.items.size in 1..5 }) { "每套搭配 1 到 5 件单品" }
        // 当前套按牌组原套定位，不按锁定覆盖后的组合定位，
        // 否则锁定件不在原套里时会误跳回含锁定件的那套。
        val baseIds = outfits[currentIndex].items.map { it.id }.toSet()
        val wasFinished = finished
        outfits = newOutfits.toList()
        val matchedIndex = outfits.indexOfFirst { outfit ->
            outfit.items.map { it.id }.toSet() == baseIds &&
                baseIds.all { it.isNotBlank() }
        }
        currentIndex = when {
            matchedIndex >= 0 -> matchedIndex
            else -> currentIndex.coerceIn(0, outfits.lastIndex)
        }
        // 锁定只保留单品还在衣橱里的位置；没给可用集合时按新牌组判。
        // 锁定件不在新牌组任何一套里也保留，只要它还没被删。
        val deckItemIds = outfits.flatMap { it.items }.map { it.id }.toSet()
        val available = availableItemIds ?: deckItemIds
        lockedByKind.entries.retainAll { (_, item) ->
            item.id.isNotBlank() && item.id in available
        }
        lockedByKind.keys.toList().forEach { kind ->
            val lockedId = lockedByKind.getValue(kind).id
            outfits.firstNotNullOfOrNull { outfit ->
                outfit.items.firstOrNull { it.id == lockedId }
            }?.let { fresh -> lockedByKind[kind] = fresh }
        }
        liked.retainAll { likedOutfit ->
            likedOutfit.items.all { it.id.isBlank() || it.id in available } &&
                (availableItemIds != null ||
                    outfits.any { sameOutfit(it, likedOutfit) })
        }
        finished = wasFinished && currentIndex >= outfits.lastIndex
        clampSelectedSlot()
        deckRevision++
    }

    /** 是否全新会话：宿主进程重建新建 controller 时为真，进抽屉回来为假。 */
    val isFreshSession: Boolean
        // 不看 liked：宿主恢复前可能先用 Room 喜欢同步新建 controller。
        get() = currentIndex == 0 && skippedCount == 0 && !finished &&
            lockedByKind.isEmpty()

    /** 保存当前会话快照（Issue #188）：游标按套 id 加单品 id 集合锚定。 */
    fun snapshot(): ShuffleSavedState = ShuffleSavedState(
        cursorOutfitId = outfits[currentIndex].id.takeIf { it.isNotBlank() },
        cursorIndex = currentIndex,
        cursorItemIds = outfits[currentIndex].items.map { it.id }.filter { it.isNotBlank() }.toSet(),
        // 旧格式字段只写当前套可见锁定，降级兼容；休眠锁靠 lockedItemIds 全量保存
        lockedItemIdsBySlot = lockedSlots.associateWith { slot -> current.items[slot].id },
        lockedSlots = lockedSlots,
        lockedItemIds = lockedByKind.values.map { it.id }.filter { it.isNotBlank() }.toSet(),
        likedOutfitIds = liked.map { it.id }.filter { it.isNotBlank() }.toSet(),
        skippedCount = skippedCount,
        consecutiveSkips = consecutiveSkips,
        finished = finished,
        selectedSlot = selectedSlot,
    )

    /**
     * 从快照恢复（Issue #188）：游标先按套 id、再按单品 id 集合定位，
     * 都找不到钳制下标；锁定单品不在牌组里丢该锁；喜欢只恢复牌组内套，
     * Room 已存标记仍是真相，宿主随后 setLikedOutfits 覆盖；
     * 用完态只在游标落在末尾时恢复，不循环回第一套。
     */
    fun restoreSavedState(saved: ShuffleSavedState) {
        val valid = saved.validated() ?: return
        val byId = valid.cursorOutfitId?.let { id ->
            outfits.indexOfFirst { it.id == id }.takeIf { it >= 0 }
        }
        val byItems = if (valid.cursorItemIds.isNotEmpty()) {
            outfits.indexOfFirst { outfit ->
                outfit.items.map { it.id }.toSet() == valid.cursorItemIds
            }.takeIf { it >= 0 }
        } else {
            null
        }
        currentIndex = (byId ?: byItems ?: valid.cursorIndex)
            .coerceIn(0, outfits.lastIndex)
        lockedByKind.clear()
        // 按单品 id 恢复部位锁，含当前套没有该部位的休眠锁；
        // 旧存档只有下标到 id 的映射，同样按 id 定位推导部位。
        val lockedIds = valid.lockedItemIds +
            valid.lockedItemIdsBySlot.values.filter { it.isNotBlank() }
        lockedIds.forEach { id ->
            outfits.firstNotNullOfOrNull { outfit ->
                outfit.items.firstOrNull { it.id == id }
            }?.let { item -> lockedByKind[item.kind] = item }
        }
        valid.lockedSlots.forEach { slot ->
            val itemId = valid.lockedItemIdsBySlot[slot]
            if (itemId.isNullOrBlank()) {
                outfits[currentIndex].items.getOrNull(slot)
                    ?.let { item -> lockedByKind[item.kind] = item }
            }
        }
        liked.clear()
        outfits.filter { it.id in valid.likedOutfitIds }.forEach { liked.add(it) }
        skippedCount = valid.skippedCount
        consecutiveSkips = valid.consecutiveSkips
        finished = valid.finished && currentIndex >= outfits.lastIndex
        selectedSlot = valid.selectedSlot
        clampSelectedSlot()
    }

    /** 两套是否同一组合：单品 id 齐全时按 id 集合判，演示套按条目判。 */
    private fun sameOutfit(a: TodayOutfit, b: TodayOutfit): Boolean {
        val aIds = a.items.map { it.id }
        val bIds = b.items.map { it.id }
        return if (aIds.all { it.isNotBlank() } && bIds.all { it.isNotBlank() }) {
            aIds.toSet() == bIds.toSet()
        } else {
            a.items == b.items
        }
    }
}

/** 演示数据，带演示标签使用。第一套对齐洗牌页基准图，真数据接线后删除。 */
val demoShuffleOutfits: List<TodayOutfit> = listOf(
    TodayOutfit(
        id = "shuffle-demo-1",
        weatherLine = "滑动发现新组合",
        reason = "奶油开衫配百褶长裙，温柔又利落。",
        items = listOf(
            TodayItem("奶油开衫", "米白", GarmentKind.COAT, colorTier = 0, category = Category.OUTERWEAR),
            TodayItem("白衬衫", "白色", GarmentKind.TOP, colorTier = 1, category = Category.TOP),
            TodayItem("百褶长裙", "黑色", GarmentKind.DRESS, colorTier = 3, category = Category.DRESS),
            TodayItem("乐福鞋", "黑色", GarmentKind.SHOES, colorTier = 3, category = Category.SHOES),
            TodayItem("托特包", "燕麦棕", GarmentKind.BAG, colorTier = 0, category = Category.BAG),
        ),
    ),
    TodayOutfit(
        id = "shuffle-demo-2",
        weatherLine = "滑动发现新组合",
        reason = "驼色大衣压住浅色内搭，气场刚好。",
        items = listOf(
            TodayItem("羊绒大衣", "驼色", GarmentKind.COAT, colorTier = 0, category = Category.OUTERWEAR),
            TodayItem("针织打底", "奶白", GarmentKind.TOP, colorTier = 1, category = Category.TOP),
            TodayItem("直筒西裤", "浅灰", GarmentKind.BOTTOM, colorTier = 2, category = Category.BOTTOM),
            TodayItem("短靴", "黑色", GarmentKind.SHOES, colorTier = 3, category = Category.SHOES),
            TodayItem("腋下包", "黑色", GarmentKind.BAG, colorTier = 3, category = Category.BAG),
        ),
    ),
    TodayOutfit(
        id = "shuffle-demo-3",
        weatherLine = "滑动发现新组合",
        reason = "这件蜜桃针织很久没穿了，配浅色裤正好。",
        items = listOf(
            TodayItem("短款外套", "奶白", GarmentKind.COAT, colorTier = 1, category = Category.OUTERWEAR),
            TodayItem("蜜桃针织", "蜜桃粉", GarmentKind.TOP, colorTier = 4, category = Category.TOP),
            TodayItem("浅色西裤", "米白", GarmentKind.BOTTOM, colorTier = 1, category = Category.BOTTOM),
            TodayItem("玛丽珍鞋", "驼色", GarmentKind.SHOES, colorTier = 0, category = Category.SHOES),
            TodayItem("小方包", "驼色", GarmentKind.BAG, colorTier = 0, category = Category.BAG),
        ),
    ),
    TodayOutfit(
        id = "shuffle-demo-4",
        weatherLine = "滑动发现新组合",
        reason = "米色风衣配牛仔裤，轻便又精神。",
        items = listOf(
            TodayItem("米色风衣", "米色", GarmentKind.COAT, colorTier = 1, category = Category.OUTERWEAR),
            TodayItem("条纹衬衫", "蓝白", GarmentKind.TOP, colorTier = 2, category = Category.TOP),
            TodayItem("直筒牛仔裤", "深蓝", GarmentKind.BOTTOM, colorTier = 3, category = Category.BOTTOM),
            TodayItem("小白鞋", "白色", GarmentKind.SHOES, colorTier = 1, category = Category.SHOES),
            TodayItem("帆布包", "米白", GarmentKind.BAG, colorTier = 1, category = Category.BAG),
        ),
    ),
    TodayOutfit(
        id = "shuffle-demo-5",
        weatherLine = "滑动发现新组合",
        reason = "深灰大衣配针织裙，温柔里带一点利落。",
        items = listOf(
            TodayItem("深灰大衣", "深灰", GarmentKind.COAT, colorTier = 3, category = Category.OUTERWEAR),
            TodayItem("高领针织", "燕麦", GarmentKind.TOP, colorTier = 0, category = Category.TOP),
            TodayItem("针织半裙", "奶白", GarmentKind.DRESS, colorTier = 1, category = Category.DRESS),
            TodayItem("乐福鞋", "黑色", GarmentKind.SHOES, colorTier = 3, category = Category.SHOES),
            TodayItem("托特包", "燕麦棕", GarmentKind.BAG, colorTier = 0, category = Category.BAG),
        ),
    ),
    TodayOutfit(
        id = "shuffle-demo-6",
        weatherLine = "滑动发现新组合",
        reason = "灰色西装配白衬衫，通勤不出错。",
        items = listOf(
            TodayItem("灰色西装", "浅灰", GarmentKind.COAT, colorTier = 2, category = Category.OUTERWEAR),
            TodayItem("白衬衫", "白色", GarmentKind.TOP, colorTier = 1, category = Category.TOP),
            TodayItem("黑色西裤", "黑色", GarmentKind.BOTTOM, colorTier = 3, category = Category.BOTTOM),
            TodayItem("乐福鞋", "黑色", GarmentKind.SHOES, colorTier = 3, category = Category.SHOES),
            TodayItem("小方包", "驼色", GarmentKind.BAG, colorTier = 0, category = Category.BAG),
        ),
    ),
)

/**
 * 洗牌可保存状态（Issue #188）。切 Tab、进抽屉返回、进程被杀后恢复当前牌、
 * 锁定与喜欢/跳过计数。喜欢真相仍是 Room 已存标记，本快照只保会话呈现，
 * 不双写；宿主同步 Room 喜欢后覆盖。
 */
data class ShuffleSavedState(
    val schemaVersion: Int = 2,
    val cursorOutfitId: String? = null,
    val cursorIndex: Int = 0,
    val cursorItemIds: Set<String> = emptySet(),
    val lockedItemIdsBySlot: Map<Int, String> = emptyMap(),
    val lockedSlots: Set<Int> = emptySet(),
    /** 全部锁定单品 id（schema 2，Issue #307）：含休眠锁，恢复按 id 推导部位。 */
    val lockedItemIds: Set<String> = emptySet(),
    val likedOutfitIds: Set<String> = emptySet(),
    val skippedCount: Int = 0,
    val consecutiveSkips: Int = 0,
    val finished: Boolean = false,
    val selectedSlot: Int = 0,
) {
    val isDefault: Boolean get() = this == ShuffleSavedState()
}

/** 恢复校验：未知 schema 整份回退；越界字段钳制或丢弃，不崩页面。 */
fun ShuffleSavedState.validated(): ShuffleSavedState? {
    if (schemaVersion !in 1..2) return null
    return copy(
        cursorOutfitId = cursorOutfitId?.takeIf { it.isNotBlank() },
        cursorIndex = cursorIndex.coerceAtLeast(0),
        cursorItemIds = cursorItemIds.filter { it.isNotBlank() }.toSet(),
        lockedItemIdsBySlot = lockedItemIdsBySlot
            .filterKeys { it in 0..4 }
            .filterValues { it.isNotBlank() },
        lockedSlots = (lockedSlots + lockedItemIdsBySlot.keys)
            .filter { it in 0..4 }.toSet(),
        lockedItemIds = lockedItemIds.filter { it.isNotBlank() }.toSet(),
        likedOutfitIds = likedOutfitIds.filter { it.isNotBlank() }.toSet(),
        skippedCount = skippedCount.coerceAtLeast(0),
        consecutiveSkips = consecutiveSkips.coerceAtLeast(0),
        selectedSlot = selectedSlot.coerceIn(0, 4),
    )
}

/** 保存态 Saver，全部转 Bundle 可存字符串；id 不含分隔符口径与衣橱页一致。 */
val ShuffleSavedStateSaver: Saver<ShuffleSavedState, Any> = listSaver(
    save = { state ->
        listOf(
            state.schemaVersion.toString(),
            state.cursorOutfitId.orEmpty(),
            state.cursorIndex.toString(),
            state.cursorItemIds.sorted().joinToString(","),
            state.lockedItemIdsBySlot.entries.sortedBy { it.key }
                .joinToString(";") { "${it.key}=${it.value}" },
            state.likedOutfitIds.sorted().joinToString(","),
            state.skippedCount.toString(),
            state.consecutiveSkips.toString(),
            state.finished.toString(),
            state.selectedSlot.toString(),
            state.lockedSlots.sorted().joinToString(","),
            state.lockedItemIds.sorted().joinToString(","),
        )
    },
    restore = { saved ->
        runCatching {
            ShuffleSavedState(
                schemaVersion = saved[0].toInt(),
                cursorOutfitId = saved[1].takeIf { it.isNotEmpty() },
                cursorIndex = saved[2].toInt(),
                cursorItemIds = saved[3].split(",").filter { it.isNotEmpty() }.toSet(),
                lockedItemIdsBySlot = saved[4].split(";").filter { it.isNotEmpty() }
                    .associate { entry ->
                        entry.substringBefore("=").toInt() to entry.substringAfter("=")
                    },
                likedOutfitIds = saved[5].split(",").filter { it.isNotEmpty() }.toSet(),
                skippedCount = saved[6].toInt(),
                consecutiveSkips = saved[7].toInt(),
                finished = saved[8].toBoolean(),
                selectedSlot = saved[9].toInt(),
                lockedSlots = saved.getOrNull(10)?.split(",")
                    ?.mapNotNull { it.toIntOrNull() }?.toSet().orEmpty(),
                lockedItemIds = saved.getOrNull(11)?.split(",")
                    ?.filter { it.isNotEmpty() }?.toSet().orEmpty(),
            ).validated()
        }.getOrNull() ?: ShuffleSavedState()
    },
)
