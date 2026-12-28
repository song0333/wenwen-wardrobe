package com.wenwen.wardrobe.ui.match

import androidx.annotation.DrawableRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.IdGenerator
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.rules.LocalRuleRecommender
import com.wenwen.wardrobe.domain.rules.RecommendationRequest
import com.wenwen.wardrobe.domain.rules.WearSignal
import com.wenwen.wardrobe.domain.rules.wearSignalComparator
import kotlin.random.Random
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.today.TodayItem
import com.wenwen.wardrobe.ui.today.TodayOutfit
import java.security.MessageDigest
import com.wenwen.wardrobe.ui.wardrobe.toGarmentKind

/**
 * 搭配部位枚举。ACCESSORY 只作历史兼容层保留（Issue #597）：
 * 旧保存态、旧搭配 itemIds 与历史会话附加件继续可读，搭配页
 * 可见槽位只剩外套、上衣、下装、鞋四槽，见 matchVisibleSlots。
 */
enum class MatchSlot(val label: String, val category: Category) {
    TOP("上衣", Category.TOP),
    BOTTOM("下装", Category.BOTTOM),
    OUTERWEAR("外套", Category.OUTERWEAR),
    SHOES("鞋", Category.SHOES),
    ACCESSORY("配饰", Category.ACCESSORY),
}

/**
 * 搭配页可见槽位真源（Issue #597）：外套、上衣、下装、鞋四槽，
 * 包随配饰槽离开搭配页。自动补全、洗牌、随机换件、缺口判定
 * 只认本表；ACCESSORY 已选只作历史附加件保留会话与保存。
 */
val matchVisibleSlots: List<MatchSlot> = listOf(
    MatchSlot.OUTERWEAR,
    MatchSlot.TOP,
    MatchSlot.BOTTOM,
    MatchSlot.SHOES,
)

/**
 * 试穿页换一套结果（Issue #669）：只有至少一个未锁定部位
 * 真实换了单品才 Swapped；无备选明示原因且不改任何状态，
 * 不假装换了。保存中单独成态，同样不改状态。
 */
sealed interface MatchSwapOutcome {
    data class Swapped(
        val outfit: TodayOutfit,
        val changedSlots: Set<MatchSlot>,
    ) : MatchSwapOutcome

    data class NoAlternative(val message: String) : MatchSwapOutcome

    data object SavingBlocked : MatchSwapOutcome
}

/**
 * 分类到搭配部位的历史映射（Issue #165、#597）：裙装归下装，
 * 包、配饰和其他归 ACCESSORY 兼容槽。映射保留供旧搭配、详情与
 * 心动按原单品清单展示；新搭配自动操作不从该池选件，不并入鞋槽。
 */
fun matchSlotFor(category: Category): MatchSlot = when (category) {
    Category.TOP -> MatchSlot.TOP
    Category.BOTTOM, Category.DRESS -> MatchSlot.BOTTOM
    Category.OUTERWEAR -> MatchSlot.OUTERWEAR
    Category.SHOES -> MatchSlot.SHOES
    Category.BAG, Category.ACCESSORY, Category.OTHER -> MatchSlot.ACCESSORY
}

/**
 * 搭配页单品展示模型。生产条目由 Room 单品映射，照片走 photoHash；
 * imageRes 只给演示数据，category 保留真实分类供推荐管线区分裙装和包。
 */
data class MatchItem(
    val id: String,
    val slot: MatchSlot,
    val name: String,
    val detail: String,
    val kind: GarmentKind,
    /** 图示配色档位，0 驼色、1 浅色、2 灰色、3 深色、4 蜜桃粉，只引用令牌色。 */
    val colorTier: Int = 0,
    @DrawableRes val imageRes: Int? = null,
    /** 真实照片内容哈希，宿主按 LIST 档解析文件；演示条目为空。 */
    val photoHash: String? = null,
    /** 真实分类。演示条目缺省取部位分类，裙装和包的推荐语义不被部位吞掉。 */
    val category: Category = slot.category,
    /** 真实保暖度 1..5（Issue #368），无数据为空。 */
    val warmth: Int? = null,
)

/** Room 单品到搭配候选的唯一映射（Issue #165）。不补演示图，照片只带哈希。 */
fun WardrobeItem.toMatchItem(): MatchItem = MatchItem(
    id = id,
    slot = matchSlotFor(category),
    name = name,
    detail = colorName.orEmpty(),
    kind = category.toGarmentKind(),
    photoHash = photoHash.takeIf { it.isNotBlank() },
    category = category,
    warmth = tagParams?.warmth,
)

/**
 * 搭配池单品转推荐候选单品。演示池与真实池同一形状进推荐请求；
 * 真实条目 photoHash 用实际照片哈希，演示条目用图资源占位，只作候选标识。
 * 其他分类按配饰保留历史分类口径；搭配补全候选已过滤配饰槽，
 * 今日推荐管线口径不动。裙装保留裙装分类。
 */
internal fun MatchItem.toCandidateItem(): WardrobeItem = WardrobeItem(
    id = id,
    name = name,
    category = if (category == Category.OTHER) Category.ACCESSORY else category,
    colorName = detail,
    photoHash = photoHash ?: imageRes?.toString() ?: id,
)

/** 搭配页状态互斥：加载、衣橱为空、读取失败保留已选、有内容。 */
sealed interface MatchUiState {
    data object Loading : MatchUiState

    /** 衣橱没有单品时引导录入，不硬凑搭配，不塞演示候选池。 */
    data object EmptyWardrobe : MatchUiState

    /** 读取失败。文案说日常话，界面给重试入口，已选单品保留。 */
    data class Error(val message: String) : MatchUiState

    data class Content(
        /** 有旧数据但这次没读成功时的提示，内容仍是上次读到的真实单品。 */
        val warning: String? = null,
    ) : MatchUiState
}

/**
 * 生产搭配状态判定（Issue #165）：首帧未到是加载，读失败且没有可用
 * 数据是错误，有旧数据时保留内容并明示没更新，空库是空态。
 * 任何分支都不塞演示数据。演示会话由宿主显式开启，不走这里。
 */
fun matchUiState(
    items: List<WardrobeItem>?,
    loadFailed: Boolean,
    refreshing: Boolean = false,
): MatchUiState = when {
    items == null && loadFailed ->
        MatchUiState.Error("请再试一次，已选的单品不会丢。")
    items == null -> MatchUiState.Loading
    items.isEmpty() && loadFailed ->
        MatchUiState.Error("请再试一次，已选的单品不会丢。")
    items.isEmpty() && refreshing -> MatchUiState.Loading
    items.isEmpty() -> MatchUiState.EmptyWardrobe
    loadFailed -> MatchUiState.Content(
        warning = "显示的是上次读到的单品",
    )
    else -> MatchUiState.Content()
}

/**
 * 搭配页可保存状态（Issue #187）。只存部位到单品 id、锁定部位、
 * 菜单展开与是否亲手改过，切 Tab、进选择器、杀进程后恢复。
 * userTouched 区分合法留空与尚未恢复：亲手留空不被自动补全填满。
 * 恢复时按真实候选池校验，单品已删或部位不符的部位清空解锁。
 */
data class MatchSavedState(
    val schemaVersion: Int = 1,
    val selectedBySlot: Map<String, String> = emptyMap(),
    val lockedSlots: Set<String> = emptySet(),
    /** 亲手留空的部位（Issue #441）：与未选区分，AI 补全不回填。 */
    val explicitEmptySlots: Set<String> = emptySet(),
    val menuExpanded: Boolean = false,
    val userTouched: Boolean = false,
) {
    /** 未知 schema 整份回退（null）；未知部位名只丢该项。 */
    fun validated(): MatchSavedState? {
        if (schemaVersion != 1) return null
        val slots = MatchSlot.entries.map { it.name }.toSet()
        val selected = selectedBySlot.filterKeys { it in slots }
            .filterValues { it.isNotEmpty() }
        val explicitEmpty = explicitEmptySlots.intersect(slots) - selected.keys
        return copy(
            selectedBySlot = selected,
            // 锁定只防自动改（Issue #441）：亲手留空的部位可保持锁定，
            // 锁态与留空一起恢复，手动操作仍放行。
            lockedSlots = lockedSlots.intersect(selected.keys + explicitEmpty),
            explicitEmptySlots = explicitEmpty,
        )
    }
}

private const val EXPLICIT_EMPTY_MARKER = "__explicitEmpty__"

/** 保存态 Saver：全部转字符串列表，部位与 id 交替存，不拼分隔符防碰撞。 */
val MatchSavedStateSaver: Saver<MatchSavedState, Any> = listSaver<MatchSavedState, String>(
    save = { state ->
        buildList<String> {
            add(state.schemaVersion.toString())
            add(if (state.menuExpanded) "1" else "0")
            add(if (state.userTouched) "1" else "0")
            add(state.lockedSlots.sorted().joinToString(","))
            state.selectedBySlot.entries.sortedBy { it.key }.forEach { (slot, id) ->
                add(slot); add(id)
            }
            // 亲手留空以标记对追加在末尾（Issue #441）：旧版读到未知
            // 部位名会在 validated 丢弃，新版读旧存档无标记即无留空。
            if (state.explicitEmptySlots.isNotEmpty()) {
                add(EXPLICIT_EMPTY_MARKER)
                add(state.explicitEmptySlots.sorted().joinToString(","))
            }
        }
    },
    restore = { saved ->
        runCatching {
            val allPairs = saved.drop(4).chunked(2)
            require(allPairs.all { it.size == 2 })
            val explicitEmpty = allPairs
                .firstOrNull { it[0] == EXPLICIT_EMPTY_MARKER }
                ?.get(1)?.split(",")?.filter { it.isNotEmpty() }?.toSet()
                ?: emptySet()
            val pairs = allPairs.filter { it[0] != EXPLICIT_EMPTY_MARKER }
                .flatten()
            MatchSavedState(
                schemaVersion = saved[0].toInt(),
                menuExpanded = saved[1] == "1",
                userTouched = saved[2] == "1",
                lockedSlots = saved[3].split(",").filter { it.isNotEmpty() }.toSet(),
                selectedBySlot = pairs.chunked(2).associate { it[0] to it[1] },
                explicitEmptySlots = explicitEmpty,
            ).validated()
        }.getOrNull() ?: MatchSavedState()
    },
)

/**
 * 保存搭配请求。outfitId 在同一次收藏的失败/取消重试间固定，
 * 复用不重复建收藏；attemptId 每次发起保存都新生成，
 * 回执和取消通知只认当前 attemptId，旧尝试的延迟通知
 * 不会误伤复用同一 outfitId 的新尝试（Issue #165 复审）。
 */
data class SaveOutfitRequest(
    val outfitId: String,
    val attemptId: String,
    val name: String,
    val itemIds: List<String>,
    val lockedItemIds: List<String>,
    /** 当前套的真实 AI 理由（Issue #598），无理由为空，落库不造假。 */
    val aiReason: String? = null,
)

/** 保存结果由宿主落库后给出，界面只认 Success 才显示已保存。 */
sealed interface SaveOutfitResult {
    data class Success(val outfit: Outfit) : SaveOutfitResult
    data class Failure(val message: String) : SaveOutfitResult
}

/** 落库成功回执与当前选择的关系，界面按它给诚实提示。 */
enum class MatchSaveCompletion {
    /** 回执对应当前尝试且选择没变，已保存。 */
    MATCHED,
    /** 回执对应当前尝试但选择已变，上一套已保存、当前还没保存。 */
    CHANGED,
    /** 回执不对应当前保存尝试，忽略，不改状态。 */
    STALE,
}

/** 保存状态互斥：未保存、保存中、已保存、保存失败保留选择可重试。 */
sealed interface MatchSaveState {
    data object Idle : MatchSaveState
    data object Saving : MatchSaveState
    data class Saved(val outfitId: String) : MatchSaveState
    data class Failed(val message: String) : MatchSaveState
}

/** AI 补全结果：是否填进了新单品，以及仍空着且补不上的部位。 */
data class MatchCompleteOutcome(
    val changed: Boolean,
    val missingSlots: List<MatchSlot>,
    /** 推荐一句话理由（Issue #441 AI 挑一件展示），无推荐时为空。 */
    val reason: String? = null,
)

/** 选择页「让 AI 挑一件」结果（Issue #441）：填入单品与一句话理由。 */
data class MatchAiPickOutcome(
    val changed: Boolean,
    val item: MatchItem?,
    val reason: String,
)

/** 搭配页保存的默认名称。保存即收藏，名称后续在收藏页可辨认即可。 */
const val MATCH_OUTFIT_NAME = "我的搭配"

/**
 * 搭配页交互状态。纯逻辑不依赖界面，方便单元测试。
 * 规则：AI 补全只填空位，已选单品不论锁定与否都不换（Issue #235）；
 * 随机换一件只换未锁定的已选部位，真随机选部位和单品；
 * 部位选择列出候选单品；保存允许不满四件，至少选一件，
 * 历史配饰附加件保存不丢、新试穿不带；只有宿主落库成功回执才进已保存，
 * 失败保留选择可重试。
 * 真实候选池由宿主随 Room 发射 reconcilePool 同步，
 * 已删单品的已选部位清空解锁，其余已选和锁定保留。
 */
class MatchController(
    pool: List<MatchItem>,
    initialSelections: Map<MatchSlot, MatchItem?> = emptyMap(),
    initialLocked: Set<MatchSlot> = emptySet(),
    initialExplicitEmpty: Set<MatchSlot> = emptySet(),
) {
    /** 当前候选池。真实模式只含 Room 未删除单品，演示模式是演示池。 */
    var poolItems: List<MatchItem> = pool.toList()
        private set

    private val selections = MatchSlot.entries.associateWith { slot ->
        // 初始选择和 replace 同一口径：部位对不上就不算已选
        initialSelections[slot]?.takeIf { it.slot == slot }
    }.toMutableMap()

    /** 亲手留空部位（Issue #441）：AI 补全与随机整套不回填。 */
    private val explicitEmpty = initialExplicitEmpty
        .filter { selections[it] == null }
        .toMutableSet()

    private val locked = initialLocked
        .filter { selections[it] != null || it in explicitEmpty }
        .toMutableSet()

    /**
     * 选择和候选池的修订计数。界面读它订阅变化：Room 发射删掉已选、
     * 选择器回写换件时控制器对象不变，靠计数触发重组，不显旧选择。
     */
    var revision by mutableIntStateOf(0)
        private set

    /** 保存状态机。界面读它显示保存中、已保存或失败重试，不另存布尔。 */
    var saveState: MatchSaveState by mutableStateOf(MatchSaveState.Idle)
        private set

    /**
     * 当前套的 AI 理由一行（Issue #598）：只认真实推荐管线理由，
     * 与当前选择绑定。AI 补全或起始自动补全成功应用推荐套且理由
     * 非空才写入；亲手换件、清槽、洗牌、单部位 AI 挑一件等实际
     * 改变当前套的操作清除，AI 应用新套但无理由同样清空旧理由，
     * 不让旧理由挂在新套上。锁定、保存、心动不清除。无理由整行
     * 隐藏，不造假、不写暂无理由。
     */
    var aiReason: String? by mutableStateOf(null)
        private set

    /** 单次收藏固定的搭配 id，失败/取消重试复用，成功后清空下次新建。 */
    private var pendingAttemptId: String? = null

    /** 当前正在保存的尝试令牌，每次 beginSave 新生成，回执按它认人。 */
    private var activeAttemptId: String? = null

    /**
     * 用户是否亲手改过搭配。没改过且一个部位都没选时，真实池到达后
     * 走推荐管线自动补全一套起始搭配；不拿池里第一件冒充推荐，
     * 也不在用户改过之后悄悄换掉他的选择。
     */
    private var userTouched: Boolean = false

    /**
     * 待恢复保存态（Issue #187）。真实池到达前只挂起不应用，
     * reconcilePool 先应用恢复再决定自动补全，恢复不被首轮补全覆盖。
     */
    private var pendingRestore: MatchSavedState? = null

    /** 是否有待恢复状态，宿主同步保存态时不拿空选择覆盖它。 */
    val hasPendingRestore: Boolean get() = pendingRestore != null

    /**
     * 当前选择快照。待恢复未应用时原样返回待恢复态，
     * 池到达前宿主回写不会把恢复内容冲成空搭配。
     */
    fun savedState(menuExpanded: Boolean): MatchSavedState =
        pendingRestore?.copy(menuExpanded = menuExpanded) ?: MatchSavedState(
            selectedBySlot = MatchSlot.entries.mapNotNull { slot ->
                selections[slot]?.let { slot.name to it.id }
            }.toMap(),
            lockedSlots = locked.map { it.name }.toSet(),
            explicitEmptySlots = explicitEmpty.map { it.name }.toSet(),
            menuExpanded = menuExpanded,
            userTouched = userTouched,
        )

    /**
     * 恢复保存态。池已到立即按池校验应用；池未到挂 pending，
     * 等 reconcilePool 拿到权威池再应用。演示会话不调用。
     */
    fun restoreSavedState(state: MatchSavedState) {
        val valid = state.validated() ?: return
        if (poolItems.isEmpty() &&
            (valid.selectedBySlot.isNotEmpty() || valid.userTouched)
        ) {
            pendingRestore = valid
            userTouched = valid.userTouched
            return
        }
        applySavedState(valid, poolItems)
    }

    private fun applySavedState(state: MatchSavedState, pool: List<MatchItem>) {
        val byId = pool.associateBy { it.id }
        MatchSlot.entries.forEach { slot ->
            val id = state.selectedBySlot[slot.name]
            val item = id?.let { byId[it] }?.takeIf { it.slot == slot }
            selections[slot] = item
        }
        explicitEmpty.clear()
        explicitEmpty.addAll(
            state.explicitEmptySlots.mapNotNull { name ->
                MatchSlot.entries.firstOrNull { it.name == name }
            }.filter { selections[it] == null },
        )
        locked.clear()
        locked.addAll(
            state.lockedSlots.mapNotNull { name ->
                MatchSlot.entries.firstOrNull { it.name == name }
            }.filter { selections[it] != null || it in explicitEmpty },
        )
        userTouched = state.userTouched || selectedCount > 0
        // 恢复的选择没有随附真实理由，旧理由不挂恢复套（Issue #598）。
        aiReason = null
        pendingRestore = null
        revision++
    }

    /**
     * 穿了记录的后台信号，宿主持续观察穿着仓储聚合后注入（Issue #132）。
     * AI 补全构造推荐请求时传入，只影响排序，不在界面展示次数。
     */
    var wearSignals: Map<String, WearSignal> = emptyMap()

    fun itemOf(slot: MatchSlot): MatchItem? = selections[slot]

    fun isLocked(slot: MatchSlot): Boolean = slot in locked

    /** 该部位是否亲手留空（Issue #441），与还没选区分。 */
    fun isExplicitEmpty(slot: MatchSlot): Boolean = slot in explicitEmpty

    val selectedCount: Int get() = selections.values.count { it != null }

    val lockedCount: Int get() = locked.size

    /** 还空着的可见部位。配饰空不算缺口（Issue #597），补全只填这些。 */
    val emptySlots: List<MatchSlot>
        get() = matchVisibleSlots.filter { selections[it] == null }

    /** 至少选一件就能保存（Issue #235）；只剩历史附加件也可原样保存。 */
    val canSave: Boolean get() = selectedCount > 0

    /** 下装已选连衣裙时上衣不适用（Issue #364）：不算空位、不补上衣。 */
    val dressSelected: Boolean
        get() = selections[MatchSlot.BOTTOM]?.category == Category.DRESS

    /** 随机换一件是否有可换件：已选、未锁定且同部位有备选（Issue #364 置灰判定）。 */
    val canRandomReplace: Boolean
        get() = !isSaving && matchVisibleSlots.any {
            it !in locked && selections[it] != null && optionsOf(it).size >= 2
        }

    /** 当前已选单品，按部位顺序。 */
    /**
     * 当前已选套转试穿套（Issue #233）：搭配预览进试穿必须带当前套，
     * 不拿今日牌组顶替。一件没选返回空，调用方明示先选。
     * id 按单品集合确定性生成，同一套重复进试穿/收藏不建重复行；
     * 理由只带当前套真实 AI 理由，无理由留空不造假；照片哈希原样带过去。
     */
    fun currentTryOnOutfit(): TodayOutfit? {
        // 新试穿只带可见四槽（Issue #597）：历史配饰附加件不带入，
        // 历史试穿与穿了记录按原清单不变。
        val items = matchVisibleSlots.mapNotNull { selections[it] }
        if (items.isEmpty()) return null
        val key = items.map { it.id }.sorted().joinToString(",")
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray(Charsets.UTF_8))
        return TodayOutfit(
            id = "match-" + digest.joinToString("") { "%02x".format(it) }.take(32),
            weatherLine = "",
            reason = aiReason.orEmpty(),
            items = items.map { item ->
                TodayItem(
                    name = item.name,
                    detail = item.detail,
                    kind = item.kind,
                    colorTier = item.colorTier,
                    id = item.id,
                    photoHash = item.photoHash,
                    category = item.category,
                    warmth = item.warmth,
                )
            },
        )
    }

    fun selectedItems(): List<MatchItem> =
        MatchSlot.entries.mapNotNull { selections[it] }

    fun selectedItemIds(): List<String> = selectedItems().map { it.id }

    fun lockedItemIds(): List<String> =
        MatchSlot.entries.filter { it in locked }
            .mapNotNull { selections[it]?.id }

    /** 亲手留空部位快照，试穿换一套不回填（Issue #669）。 */
    fun explicitEmptySlots(): Set<MatchSlot> = explicitEmpty.toSet()

    /**
     * 成套核心部位是否齐（Issue #669 类别直达试穿门槛）：
     * 上装加下装或连衣裙；亲手留空的部位算用户选择不拦，
     * 外套与鞋缺失不拦。补空位后核心仍缺，宿主留原页明示，
     * 不带不成套搭配进试穿。
     */
    fun coreMissingSlots(): List<MatchSlot> =
        listOf(MatchSlot.TOP, MatchSlot.BOTTOM).filter { slot ->
            selections[slot] == null && slot !in explicitEmpty &&
                !(slot == MatchSlot.TOP && dressSelected)
        }

    /** 亲手留空又锁定的部位，换一套后仍保留锁态（Issue #669）。 */
    fun lockedEmptySlots(): Set<MatchSlot> =
        locked.intersect(explicitEmpty)

    /** 某部位的可选单品。 */
    fun optionsOf(slot: MatchSlot): List<MatchItem> =
        poolItems.filter { it.slot == slot }

    private val isSaving: Boolean get() = saveState is MatchSaveState.Saving

    /**
     * 选择真变更后已保存和失败态回未保存；保存中不许变更，见各入口守卫。
     * 失败后改了选择就不再是同一次重试，清掉尝试 id，下次保存新建收藏，
     * 不复用旧尝试 id 覆盖可能部分写入的记录。
     */
    private fun resetSaveAfterMutation() {
        // 失败或取消后改了选择都不是同一次重试，清尝试 id 新建收藏；
        // 没改选择直接重试仍复用，防重复建。保存中不许变更，不会走到这。
        if (saveState !is MatchSaveState.Saving) {
            pendingAttemptId = null
        }
        if (saveState is MatchSaveState.Saved || saveState is MatchSaveState.Failed) {
            saveState = MatchSaveState.Idle
        }
    }

    /**
     * 同步最新候选池（Issue #165）：已选单品被删的部位清空并解锁，
     * 还在池里的已选换成新对象（名称和照片跟上），锁定保留。
     * 没亲手改过且全空时走推荐管线自动补全起始搭配，凑不齐就留空部位，
     * 不拿第一件冒充推荐。保存中删掉已选靠 completeSave 一致性判定收口。
     */
    fun reconcilePool(newPool: List<MatchItem>) {
        // 待恢复先于自动补全应用（Issue #187）：权威池到达一次性
        // 校验恢复 id，亲手留空或已恢复选择都不被首轮补全覆盖。
        pendingRestore?.let { pending ->
            poolItems = newPool.toList()
            applySavedState(pending, newPool)
            if (!userTouched && selectedCount == 0 &&
                poolItems.isNotEmpty() && !isSaving
            ) {
                aiCompleteInternal(fail = false, fillFallback = false)
            }
            revision++
            return
        }
        val byId = newPool.associateBy { it.id }
        var selectionCleared = false
        MatchSlot.entries.forEach { slot ->
            val current = selections[slot] ?: return@forEach
            val fresh = byId[current.id]
            if (fresh == null || fresh.slot != slot) {
                selections[slot] = null
                locked.remove(slot)
                selectionCleared = true
            } else if (fresh != current) {
                selections[slot] = fresh
            }
        }
        val poolChanged = poolItems != newPool
        poolItems = newPool.toList()
        if (selectionCleared) {
            // 已选被删当前套已变，旧理由清除（Issue #598）。
            aiReason = null
            resetSaveAfterMutation()
        }
        if (!userTouched && selectedCount == 0 && poolItems.isNotEmpty() && !isSaving) {
            aiCompleteInternal(fail = false, fillFallback = false)
        }
        if (poolChanged || selectionCleared) revision++
    }

    /** 锁定或取消锁定。空部位和保存中不能锁定，返回 false。 */
    fun toggleLock(slot: MatchSlot): Boolean {
        if (isSaving) return false
        if (selections[slot] == null && slot !in explicitEmpty) return false
        if (slot in locked) locked.remove(slot) else locked.add(slot)
        userTouched = true
        revision++
        resetSaveAfterMutation()
        return true
    }

    /**
     * 幂等设锁（Issue #520 扇形「锁定」）：扇形滑选松手执行只表达
     * 「锁上它」，已锁定时重复执行保持锁定，不像 toggleLock 反向
     * 解锁。空部位（非亲手留空）与保存中拒绝，返回 false；
     * 状态已是目标值时返回 true 且不产生变更。
     */
    fun setLocked(slot: MatchSlot, locked: Boolean): Boolean {
        if (isSaving) return false
        if (selections[slot] == null && slot !in explicitEmpty) return false
        if ((slot in this.locked) == locked) return true
        if (locked) this.locked.add(slot) else this.locked.remove(slot)
        userTouched = true
        revision++
        resetSaveAfterMutation()
        return true
    }

    /**
     * 骰子洗牌未锁部位（Issue #520）：每个未锁定、已选且同部位有
     * 备选的部位各随机换一件，锁定的与亲手留空的部位不动，
     * 空位不回填（回填归 AI 补全）。下装洗到连衣裙与上衣互斥：
     * 上衣已选时下装备选排除连衣裙；下装已选连衣裙时上衣本就
     * 空着不参与。返回实际换掉的部位数，保存中返回 0。
     * random 可注入种子供测试确定性复现。
     */
    fun shuffleUnlocked(random: Random = Random.Default): Int {
        if (isSaving) return 0
        var changed = 0
        // 历史配饰附加件不被洗牌替换（Issue #597），只洗可见槽。
        matchVisibleSlots.forEach { slot ->
            if (slot in locked || slot in explicitEmpty) return@forEach
            val current = selections[slot] ?: return@forEach
            val alternatives = optionsOf(slot).filter { option ->
                option.id != current.id &&
                    !(slot == MatchSlot.BOTTOM &&
                        selections[MatchSlot.TOP] != null &&
                        option.category == Category.DRESS)
            }
            if (alternatives.isEmpty()) return@forEach
            selections[slot] = alternatives.random(random)
            changed++
        }
        if (changed > 0) {
            aiReason = null
            userTouched = true
            revision++
            resetSaveAfterMutation()
        }
        return changed
    }

    /** 骰子洗牌是否有可换部位（Issue #520 顶栏置灰判定）。 */
    val canShuffleUnlocked: Boolean
        get() = !isSaving && matchVisibleSlots.any { slot ->
            slot !in locked && slot !in explicitEmpty &&
                selections[slot] != null && optionsOf(slot).size >= 2
        }

    /**
     * 围绕它搭（Issue #520 扇形「围绕它」）：本件预锁定为锚点，
     * 其余只补空位，已选单品不论锁定与否不换（与 AI 补全只填
     * 空位的既有规则一致，不重搭已有未锁单品）。亲手留空的
     * 部位不回填。保存中或本部位没选时不执行，返回未变更结果。
     */
    fun aroundSlot(slot: MatchSlot): MatchCompleteOutcome {
        // 配饰不进搭配（Issue #597）：历史附加件不作锚点、无状态变更。
        if (slot == MatchSlot.ACCESSORY) {
            return MatchCompleteOutcome(changed = false, missingSlots = missingSlots())
        }
        val item = selections[slot]
        if (isSaving || item == null) {
            return MatchCompleteOutcome(changed = false, missingSlots = missingSlots())
        }
        selectAndLock(item)
        userTouched = true
        return aiCompleteInternal(fail = false, fillFallback = true)
    }

    /**
     * 把某部位换成指定单品（亲手操作，锁定放行保持锁态，Issue #441）；新单品必须同部位；
     * 保存中不许换。成功返回 true，失败不改当前选择。
     */
    fun replace(slot: MatchSlot, item: MatchItem): Boolean {
        if (isSaving) return false
        // 配饰槽只保留历史附加件（Issue #597）：不新建、不换历史件。
        if (slot == MatchSlot.ACCESSORY) return false
        // 锁定只防随机/AI 自动改（Issue #441）：亲手换件放行且保持锁态。
        if (item.slot != slot) return false
        // 连衣裙与上衣互斥（Issue #364/#520 终审 P1）：上衣已选时
        // 下装不许换成连衣裙，下装已选连衣裙时上衣不许换入，
        // 横滑、选择器共用本守卫，不拼出叠穿。
        if (slot == MatchSlot.BOTTOM && item.category == Category.DRESS &&
            selections[MatchSlot.TOP] != null
        ) return false
        if (slot == MatchSlot.TOP && dressSelected) return false
        if (selections[slot]?.id != item.id) aiReason = null
        selections[slot] = item
        explicitEmpty.remove(slot)
        userTouched = true
        revision++
        resetSaveAfterMutation()
        return true
    }

    /**
     * 详情「用它搭一套」默认锁定本件（信任批 P0-3）：把本件换进
     * 它自己的部位并锁定，一次完成。原部位锁的是另一件也换，
     * 这是用户亲手选的件；本件已选且已锁定时重复点保持锁定，
     * 不 toggle 成解锁。保存中拒绝且原选择、原锁定原样不动，
     * 返回 false 让宿主留在详情明说。失败检查都在变更之前，
     * 不存在换到一半失败要回滚的中间态。
     */
    fun selectAndLock(item: MatchItem, clearOtherLocks: Boolean = false): Boolean {
        if (isSaving) return false
        // 包、配饰和其他不进搭配页（Issue #597），入口文案由 LockGate 明示。
        if (item.slot == MatchSlot.ACCESSORY) return false
        val slot = item.slot
        if (selections[slot]?.id == item.id && slot in locked) {
            // 类别二级页直达试穿（Issue #669）：只保留本件锁定，
            // 旧锁不污染「其他部位可换」。
            if (clearOtherLocks && locked != setOf(slot)) {
                locked.clear()
                locked.add(slot)
                revision++
                resetSaveAfterMutation()
            }
            return true
        }
        // 亲手用它搭以本件为准（Issue #520 终审 P1）：连衣裙与
        // 上衣冲突时清空冲突部位，不拼出上衣加连衣裙叠穿。
        if (slot == MatchSlot.BOTTOM && item.category == Category.DRESS) {
            if (selections[MatchSlot.TOP] != null) aiReason = null
            selections[MatchSlot.TOP] = null
            locked.remove(MatchSlot.TOP)
        }
        if (slot == MatchSlot.TOP && dressSelected) {
            aiReason = null
            selections[MatchSlot.BOTTOM] = null
            locked.remove(MatchSlot.BOTTOM)
        }
        if (selections[slot]?.id != item.id) aiReason = null
        selections[slot] = item
        explicitEmpty.remove(slot)
        if (clearOtherLocks) locked.clear()
        locked.add(slot)
        userTouched = true
        revision++
        resetSaveAfterMutation()
        return true
    }

    /**
     * 试穿页换一套（Issue #669，用户定版）：以当前试穿套为
     * 基准规划，锁定件不动、亲手留空不回填、未锁已选换不同
     * 件、未锁空槽补位；今日/心动套与搭配当前选择不一致时
     * 不跳无关旧套，锁只认与当前套的交集。先全量规划再一次
     * 提交，无任何真实变化返回 NoAlternative 且状态原样不动；
     * 成功才回写选择与锁态。历史配饰附加件原样保留。
     */
    fun swapTryOnOutfit(
        currentItemIds: List<String>,
        lockedItemIds: Set<String>,
        explicitEmptySlots: Set<MatchSlot>,
        lockedEmptySlots: Set<MatchSlot> = emptySet(),
        random: Random = Random.Default,
    ): MatchSwapOutcome {
        if (isSaving) return MatchSwapOutcome.SavingBlocked
        val byId = poolItems.associateBy { it.id }
        if (currentItemIds.none { it in byId }) {
            return MatchSwapOutcome.NoAlternative(
                "这套不在衣橱候选里了，先去搭配页选一套再换。",
            )
        }
        val current = matchVisibleSlots.associateWith { slot ->
            currentItemIds.mapNotNull { byId[it] }
                .firstOrNull { it.slot == slot }
        }
        val currentAccessory = currentItemIds.mapNotNull { byId[it] }
            .firstOrNull { it.slot == MatchSlot.ACCESSORY }
        val effectiveLocked = lockedItemIds.intersect(currentItemIds.toSet())
        fun isLockedSlot(slot: MatchSlot): Boolean =
            current[slot]?.id in effectiveLocked
        fun fillableEmpty(slot: MatchSlot): Boolean =
            current[slot] == null && slot !in explicitEmptySlots
        // 上衣在场或可补位时下装备选排除连衣裙，防叠穿；
        // 上衣亲手留空或池里没有上衣时才允许换入连衣裙。
        val topWillBePresent = current[MatchSlot.TOP] != null ||
            (fillableEmpty(MatchSlot.TOP) &&
                optionsOf(MatchSlot.TOP).isNotEmpty())
        val planned = current.toMutableMap()
        fun planSlot(slot: MatchSlot, excludeDress: Boolean) {
            if (isLockedSlot(slot)) return
            val item = current[slot]
            if (item == null && slot in explicitEmptySlots) return
            val candidates = optionsOf(slot).filter { option ->
                option.id != item?.id &&
                    !(excludeDress && option.category == Category.DRESS)
            }
            if (candidates.isNotEmpty()) {
                planned[slot] = candidates.random(random)
            }
        }
        planSlot(MatchSlot.BOTTOM, excludeDress = topWillBePresent)
        // 规划后下装是连衣裙时上衣不补不换，保持互斥。
        if (planned[MatchSlot.BOTTOM]?.category != Category.DRESS) {
            planSlot(MatchSlot.TOP, excludeDress = false)
        }
        planSlot(MatchSlot.OUTERWEAR, excludeDress = false)
        planSlot(MatchSlot.SHOES, excludeDress = false)
        val changed = matchVisibleSlots.filter { slot ->
            planned[slot]?.id != current[slot]?.id
        }.toSet()
        if (changed.isEmpty()) {
            val anyUnlocked = matchVisibleSlots.any { slot ->
                !isLockedSlot(slot) &&
                    !(current[slot] == null && slot in explicitEmptySlots)
            }
            return MatchSwapOutcome.NoAlternative(
                if (anyUnlocked) {
                    "没有可换的了，衣橱里同部位只有这些，先录几件再换。"
                } else {
                    "其他部位都锁定或留空了，先解锁一件再换。"
                },
            )
        }
        matchVisibleSlots.forEach { slot -> selections[slot] = planned[slot] }
        if (currentAccessory != null) {
            selections[MatchSlot.ACCESSORY] = currentAccessory
        }
        explicitEmpty.clear()
        explicitEmpty.addAll(
            explicitEmptySlots.filter { planned[it] == null },
        )
        locked.clear()
        locked.addAll(
            matchVisibleSlots.filter { slot ->
                planned[slot]?.id in effectiveLocked
            },
        )
        locked.addAll(lockedEmptySlots.intersect(explicitEmpty))
        aiReason = null
        userTouched = true
        revision++
        resetSaveAfterMutation()
        val outfit = currentTryOnOutfit()
            ?: return MatchSwapOutcome.NoAlternative(
                "没有可换的了，衣橱里同部位只有这些，先录几件再换。",
            )
        val withAccessory = if (currentAccessory == null) {
            outfit
        } else {
            outfit.copy(
                items = outfit.items + TodayItem(
                    name = currentAccessory.name,
                    detail = currentAccessory.detail,
                    kind = currentAccessory.kind,
                    colorTier = currentAccessory.colorTier,
                    id = currentAccessory.id,
                    photoHash = currentAccessory.photoHash,
                    category = currentAccessory.category,
                    warmth = currentAccessory.warmth,
                ),
            )
        }
        return MatchSwapOutcome.Swapped(withAccessory, changed)
    }

    /** 同部位轮换到下一件单品。锁定、空部位、保存中或没有备选时返回 false。 */
    fun rotate(slot: MatchSlot): Boolean {
        if (isSaving) return false
        if (slot == MatchSlot.ACCESSORY) return false
        // 亲手轮换放行锁定部位并保持锁态（Issue #441）。
        val current = selections[slot] ?: return false
        // 连衣裙互斥（Issue #520 终审 P1）：上衣已选时下装轮换
        // 跳过连衣裙候选，下装已选连衣裙时上衣不轮换。
        if (slot == MatchSlot.TOP && dressSelected) return false
        val options = optionsOf(slot).filterNot {
            slot == MatchSlot.BOTTOM && it.category == Category.DRESS &&
                selections[MatchSlot.TOP] != null
        }
        if (options.size < 2) return false
        val index = options.indexOfFirst { it.id == current.id }
        if (index < 0) return false
        val next = options[(index + 1).mod(options.size)]
        aiReason = null
        selections[slot] = next
        userTouched = true
        revision++
        resetSaveAfterMutation()
        return true
    }

    /**
     * 亲手留空（Issue #441）：选择页「不穿这一件」回写。锁定部位
     * 也放行且保持锁态；留空后 AI 补全与随机整套不回填，
     * 保存/收藏/试穿只带已选件，空部位诚实缺席。
     */
    fun clearSlot(slot: MatchSlot): Boolean {
        if (isSaving) return false
        // 历史附加件不亲手清掉（Issue #597），保存不丢；显式空旧状态只读保留。
        if (slot == MatchSlot.ACCESSORY) return false
        if (selections[slot] != null) aiReason = null
        selections[slot] = null
        explicitEmpty.add(slot)
        userTouched = true
        revision++
        resetSaveAfterMutation()
        return true
    }

    /**
     * 选择页「让 AI 挑一件」（Issue #441）：按当前这套已选件走推荐
     * 管线只挑本部位，锁定也放行且保持锁态，亲手留空随之解除。
     * 挑不到（池里没有该部位）保留原选择，理由一句话说清。
     */
    fun aiPickForSlot(slot: MatchSlot): MatchAiPickOutcome {
        if (slot == MatchSlot.ACCESSORY) {
            return MatchAiPickOutcome(
                false,
                selections[slot],
                "包和配饰不进搭配页了，衣橱里照常能看。",
            )
        }
        if (isSaving) {
            return MatchAiPickOutcome(false, selections[slot], "正在保存，稍等一下再挑。")
        }
        val previous = selections[slot]
        val wasExplicitEmpty = slot in explicitEmpty
        selections[slot] = null
        explicitEmpty.remove(slot)
        userTouched = true
        // 单部位挑一件的理由只属于这一件，不作整套理由（Issue #598）：
        // 成功换件清整套旧理由，失败回滚保留。
        val outcome = aiCompleteInternal(
            fail = false,
            fillFallback = true,
            onlySlot = slot,
            recordReason = false,
        )
        val picked = selections[slot]
        if (!outcome.changed || picked == null) {
            selections[slot] = previous
            // 失败完整回滚（终审 P1）：原亲手留空标记恢复，
            // 后续 AI 补全仍不回填。
            if (wasExplicitEmpty) {
                explicitEmpty.add(slot)
            } else {
                explicitEmpty.remove(slot)
            }
            revision++
            return MatchAiPickOutcome(
                changed = false,
                item = previous,
                reason = "这个部位暂时没有合适的，先按现在的来。",
            )
        }
        return MatchAiPickOutcome(
            changed = true,
            item = picked,
            reason = outcome.reason
                ?: "按这套的风格，AI 挑了「${picked.name}」。",
        )
    }

    /**
     * AI 补全只填空位（Issue #235）：已选单品不论锁定与否原位不动，
     * 空部位先走推荐请求管线（全部已选件进 lockedItemIds，穿着后台
     * 信号进 wearSignals）。亲手点补全时推荐套补不上的空位再从候选池
     * 按穿着信号挑一件补上，池里也没有的部位留空并在结果里报缺口，
     * 不整次回滚、不拿别的部位冒充。没有空位返回 changed=false 且
     * missingSlots 为空，界面提示已选齐、想换用随机换一件。
     * fail 为真模拟补全失败，已选全部保留。保存中不补全。
     */
    fun aiComplete(fail: Boolean = false): MatchCompleteOutcome {
        if (isSaving) {
            return MatchCompleteOutcome(changed = false, missingSlots = missingSlots())
        }
        userTouched = true
        return aiCompleteInternal(fail, fillFallback = true)
    }

    /**
     * 补不上也不该报缺口的空位：下装已选连衣裙时上衣本就该空着，
     * 不算缺口、不往裙子上再套一件上衣。
     */
    private fun missingSlots(): List<MatchSlot> =
        emptySlots.filterNot {
            it in explicitEmpty || (it == MatchSlot.TOP && dressSelected)
        }

    private fun aiCompleteInternal(
        fail: Boolean,
        fillFallback: Boolean,
        onlySlot: MatchSlot? = null,
        recordReason: Boolean = true,
    ): MatchCompleteOutcome {
        // 亲手留空不回填（Issue #441）；onlySlot 时只挑该部位。
        val targetSlots = emptySlots.filter {
            it !in explicitEmpty && (onlySlot == null || it == onlySlot)
        }
        if (fail || targetSlots.isEmpty()) {
            return MatchCompleteOutcome(changed = false, missingSlots = missingSlots())
        }
        val before = selections.toMap()
        val request = RecommendationRequest(
            // 候选与锁定只传可见槽（Issue #597）：不从包、配饰、其他池选件，
            // 历史附加件不在候选内也不让推荐器整套返回空。
            candidateItems = poolItems
                .filter { it.slot in matchVisibleSlots }
                .map { it.toCandidateItem() },
            lockedItemIds = matchVisibleSlots.mapNotNull { selections[it]?.id },
            count = 1,
            wearSignals = wearSignals,
        )
        val poolById = poolItems.associateBy { it.id }
        val recommendedOutfit = LocalRuleRecommender.recommend(request)
            .firstOrNull()
        val recommendedBySlot = recommendedOutfit?.itemIds
            ?.mapNotNull { poolById[it] }
            ?.associateBy { it.slot }
            .orEmpty()
        targetSlots.forEach { slot ->
            // 推荐填入与兜底填入共同守连衣裙互斥（终审 P2）：推荐套
            // 下装是连衣裙时上衣不兜底填入，上衣已填时下装不写连衣裙，
            // 不按遍历顺序拼出上衣加连衣裙。
            val recommended = recommendedBySlot[slot]
            val pick = when {
                slot == MatchSlot.TOP &&
                    (selections[MatchSlot.BOTTOM]?.category == Category.DRESS ||
                        recommendedBySlot[MatchSlot.BOTTOM]?.category ==
                        Category.DRESS) -> null
                slot == MatchSlot.BOTTOM &&
                    recommended?.category == Category.DRESS &&
                    selections[MatchSlot.TOP] != null ->
                    if (fillFallback) fallbackPick(slot) else null
                else -> recommended ?: if (fillFallback) {
                    fallbackPick(slot)
                } else {
                    null
                }
            }
            if (pick != null) selections[slot] = pick
        }
        val changed = selections != before
        if (changed) {
            // 理由与应用后的当前套绑定（Issue #598）：有真实理由
            // 写入，应用了新套但无理由清空旧理由不残留。
            aiReason = if (recordReason) {
                recommendedOutfit?.reason?.trim()?.takeIf { it.isNotEmpty() }
            } else {
                null
            }
            revision++
            resetSaveAfterMutation()
        }
        return MatchCompleteOutcome(
            changed = changed,
            missingSlots = missingSlots(),
            reason = recommendedOutfit?.reason?.takeIf { changed },
        )
    }

    /**
     * 推荐套凑不齐整套时的逐部位兜底（亲手补全专用）：按穿着信号
     * 穿得少、久未穿优先，再按候选池顺序挑。起始自动补全不走兜底，
     * 凑不齐一套就留空，不拿池里第一件冒充推荐（Issue #165）。
     * 已选上衣时下装不填连衣裙，已选连衣裙时不填上衣。
     */
    private fun fallbackPick(slot: MatchSlot): MatchItem? {
        if (slot == MatchSlot.TOP &&
            selections[MatchSlot.BOTTOM]?.category == Category.DRESS
        ) {
            return null
        }
        return optionsOf(slot)
            .filterNot {
                slot == MatchSlot.BOTTOM &&
                    selections[MatchSlot.TOP] != null &&
                    it.category == Category.DRESS
            }
            .sortedWith(
                wearSignalComparator<MatchItem>(wearSignals) { it.id }
                    .thenBy { poolItems.indexOf(it) },
            )
            .firstOrNull()
    }

    /**
     * 随机换一件（Issue #235）：真随机选一个未锁定、已选且有备选的
     * 部位，再随机换成该部位的另一件；锁定的部位永不参与。
     * 全部锁定、全空、无备选或保存中时返回 false。
     * random 可注入种子供测试确定性复现。
     */
    fun randomReplaceOne(random: Random = Random.Default): Boolean {
        if (isSaving) return false
        val candidates = matchVisibleSlots.filter {
            it !in locked && selections[it] != null && optionsOf(it).size >= 2
        }
        if (candidates.isEmpty()) return false
        val slot = candidates.random(random)
        // 连衣裙互斥（Issue #520）：随机换一件也不把连衣裙换到上衣下。
        val alternatives = optionsOf(slot).filter {
            it.id != selections[slot]?.id &&
                !(slot == MatchSlot.BOTTOM && it.category == Category.DRESS &&
                    selections[MatchSlot.TOP] != null)
        }
        if (alternatives.isEmpty()) return false
        return replace(slot, alternatives.random(random))
    }

    /**
     * 取消收藏成功回执（Issue #364 顶栏书签）：只认当前已保存的那套，
     * 回未保存态，之后再收藏新建一套，不复用已取消的 id。
     */
    /**
     * 进程重建后恢复收藏状态（Issue #364 终审 P1）：当前选择与某套
     * 已收藏搭配的单品集合一致时回已保存态，顶栏书签填充，
     * 再点走取消收藏而不是新建一套。只在未保存态恢复，
     * 保存中与已保存不覆盖。
     */
    fun restoreFavorite(outfitId: String, itemIds: List<String>): Boolean {
        if (saveState !is MatchSaveState.Idle) return false
        if (selectedCount == 0) return false
        if (selectedItemIds().toSet() != itemIds.toSet()) return false
        saveState = MatchSaveState.Saved(outfitId)
        revision++
        return true
    }

    fun clearSavedAfterUnfavorite(outfitId: String): Boolean {
        val saved = saveState as? MatchSaveState.Saved ?: return false
        if (saved.outfitId != outfitId) return false
        saveState = MatchSaveState.Idle
        pendingAttemptId = null
        revision++
        return true
    }

    /**
     * 开始保存（Issue #165、#235）：至少选一件（不满四件也可保存，
     * 历史配饰附加件一并写入 itemIds 不丢）、没在保存中、当前选择还没保存过才返回请求并进
     * 保存中，否则返回 null，界面按状态提示原因。
     * 每次成功保存都是一套新收藏；失败重试复用同一次尝试的 id，
     * 不因重试重复建收藏。落库由宿主执行，成功回执才算已保存。
     */
    fun beginSave(): SaveOutfitRequest? {
        if (!canSave) return null
        if (saveState is MatchSaveState.Saving) return null
        if (saveState is MatchSaveState.Saved) return null
        val outfitId = pendingAttemptId ?: IdGenerator.newId().also {
            pendingAttemptId = it
        }
        saveState = MatchSaveState.Saving
        val attemptId = IdGenerator.newId().also { activeAttemptId = it }
        return SaveOutfitRequest(
            outfitId = outfitId,
            attemptId = attemptId,
            name = MATCH_OUTFIT_NAME,
            itemIds = selectedItemIds(),
            lockedItemIds = lockedItemIds(),
            aiReason = aiReason,
        )
    }

    /**
     * 落库成功回执。只接受当前保存尝试的回执，过期或重复回执忽略。
     * 当前选择和锁定与请求一致才进已保存；保存期间已选被删等原因
     * 变了样，回到未保存，界面如实提示，不把新选择冒充已保存。
     */
    fun completeSave(request: SaveOutfitRequest): MatchSaveCompletion {
        if (saveState !is MatchSaveState.Saving ||
            request.attemptId != activeAttemptId
        ) {
            return MatchSaveCompletion.STALE
        }
        pendingAttemptId = null
        activeAttemptId = null
        val matched = selectedItemIds() == request.itemIds &&
            lockedItemIds() == request.lockedItemIds
        saveState = if (matched) {
            MatchSaveState.Saved(request.outfitId)
        } else {
            MatchSaveState.Idle
        }
        return if (matched) MatchSaveCompletion.MATCHED else MatchSaveCompletion.CHANGED
    }

    /**
     * 保存协程被取消（离开页面等）时结束当前尝试（Issue #165 终审）：
     * 回到未保存不卡在保存中，选择原样保留；尝试 id 不清，
     * 返回后重试复用同一 id，落库其实已完成时 upsert 同一套不重复建收藏。
     * 只接受当前保存尝试，过期取消通知忽略并返回 false。
     */
    fun cancelSave(request: SaveOutfitRequest): Boolean {
        if (saveState !is MatchSaveState.Saving ||
            request.attemptId != activeAttemptId
        ) {
            return false
        }
        activeAttemptId = null
        saveState = MatchSaveState.Idle
        return true
    }

    /**
     * 落库失败回执。只接受当前保存尝试的回执，过期或重复回执忽略并
     * 返回 false；接受时不显示已保存，选择原样保留，同一尝试 id 可重试。
     */
    fun failSave(request: SaveOutfitRequest, message: String): Boolean {
        if (saveState !is MatchSaveState.Saving ||
            request.attemptId != activeAttemptId
        ) {
            return false
        }
        activeAttemptId = null
        saveState = MatchSaveState.Failed(message)
        return true
    }
}

/**
 * 演示候选池，只在显式演示会话、Preview、截图和测试里带演示标签使用。
 * 三只包保留在池中不移除（Issue #597）：演示、详情与今日演示仍用，
 * 新搭配自动操作不从配饰池选件，真实单品不静默消失原则不变。
 */
val demoMatchPool: List<MatchItem> = listOf(
    MatchItem("top-knit", MatchSlot.TOP, "针织打底", "奶白", GarmentKind.TOP, colorTier = 1, imageRes = R.drawable.demo_item_knit),
    MatchItem("top-stripe", MatchSlot.TOP, "条纹衬衫", "蓝白", GarmentKind.TOP, colorTier = 2, imageRes = R.drawable.demo_alt_stripe_shirt),
    MatchItem("top-peach", MatchSlot.TOP, "蜜桃针织", "蜜桃粉", GarmentKind.TOP, colorTier = 4, imageRes = R.drawable.demo_alt_peach_knit),
    MatchItem(
        "top-washing", MatchSlot.TOP, "白衬衫", "白色", GarmentKind.TOP,
        colorTier = 1, imageRes = R.drawable.demo_item_shirt),
    MatchItem("bottom-trousers", MatchSlot.BOTTOM, "直筒西裤", "浅灰", GarmentKind.BOTTOM, colorTier = 2, imageRes = R.drawable.demo_item_trousers),
    MatchItem("bottom-jeans", MatchSlot.BOTTOM, "直筒牛仔裤", "深蓝", GarmentKind.BOTTOM, colorTier = 3, imageRes = R.drawable.demo_alt_jeans),
    MatchItem("bottom-skirt", MatchSlot.BOTTOM, "针织半裙", "奶白", GarmentKind.DRESS, colorTier = 1, imageRes = R.drawable.demo_alt_cream_skirt, category = Category.DRESS),
    MatchItem("outer-coat", MatchSlot.OUTERWEAR, "羊绒大衣", "驼色", GarmentKind.COAT, colorTier = 0, imageRes = R.drawable.demo_item_coat),
    MatchItem("outer-blazer", MatchSlot.OUTERWEAR, "深灰西装", "深灰", GarmentKind.COAT, colorTier = 3, imageRes = R.drawable.demo_item_blazer),
    MatchItem("outer-cardigan", MatchSlot.OUTERWEAR, "针织开衫", "奶白", GarmentKind.COAT, colorTier = 1, imageRes = R.drawable.demo_item_cardigan),
    MatchItem("shoes-loafers", MatchSlot.SHOES, "乐福鞋", "黑色", GarmentKind.SHOES, colorTier = 3, imageRes = R.drawable.demo_item_loafers),
    MatchItem("shoes-white", MatchSlot.SHOES, "小白鞋", "白色", GarmentKind.SHOES, colorTier = 1, imageRes = R.drawable.demo_alt_sneakers),
    MatchItem("shoes-maryjane", MatchSlot.SHOES, "玛丽珍鞋", "驼色", GarmentKind.SHOES, colorTier = 0, imageRes = R.drawable.demo_alt_maryjanes),
    MatchItem("bag-tote", MatchSlot.ACCESSORY, "小号托特包", "燕麦棕", GarmentKind.BAG, colorTier = 0, imageRes = R.drawable.demo_item_tote),
    MatchItem("bag-canvas", MatchSlot.ACCESSORY, "帆布包", "米白", GarmentKind.BAG, colorTier = 1, imageRes = R.drawable.demo_alt_canvas_bag),
    MatchItem("bag-underarm", MatchSlot.ACCESSORY, "腋下包", "黑色", GarmentKind.BAG, colorTier = 3, imageRes = R.drawable.demo_alt_underarm_bag),
)

/**
 * 演示初始搭配：四可见槽选齐加一只历史包附加件，上衣锁定。
 * 初始包是历史含配饰会话夹具（Issue #597），不是新搭配填充结果；
 * 片1 不改截图靠它保持基准，片2 四带布局时同步改夹具口径。
 * emptySlot 指定一个空部位时，该部位未选择，用来展示空部位引导。
 * 只给显式演示会话、Preview、截图和测试，生产不调用。
 */
fun demoMatchController(emptySlot: MatchSlot? = null): MatchController {
    fun firstOf(slot: MatchSlot): MatchItem? =
        if (slot == emptySlot) null else demoMatchPool.first { it.slot == slot }
    return MatchController(
        pool = demoMatchPool,
        initialSelections = MatchSlot.entries.associateWith { firstOf(it) },
        initialLocked = if (emptySlot == MatchSlot.TOP) emptySet() else setOf(MatchSlot.TOP),
    )
}
