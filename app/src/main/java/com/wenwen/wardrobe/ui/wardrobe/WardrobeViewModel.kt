package com.wenwen.wardrobe.ui.wardrobe

import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wenwen.wardrobe.domain.model.TagParamField

/**
 * 衣橱页搜索筛选状态持有类（Issue #345）。
 *
 * 口径与已落地 #343/#344/#346 一致：普通状态持有类加 mutableStateOf，
 * 不继承 AndroidX ViewModel、不引入 StateFlow/viewModelScope/
 * SavedStateHandle，仍由 WardrobeScreen 无 key remember 持有，
 * 初值只认创建时的 initialSearchCollapsed 与 entries，与拆分前一致。
 *
 * VM 持有运行时搜索/筛选状态与状态转换逻辑；Screen 持有需要经过
 * Compose SaveableStateRegistry 保存的宿主状态及 UI 副作用。已应用的
 * 搜索/筛选仍由 WardrobeSavedState 表示，与 scrollAnchor、sortName、
 * consumedFilterSeq 一起继续由 rememberSaveable 保存（切 Tab、进详情
 * 返回、进程被杀恢复，滚动锚点单独保存防采样连带重组），不进本类；
 * 本类方法算出下一份保存态与排序，Screen 写回 saveable 委托并执行
 * 回顶等副作用。进程恢复后本类重建，Screen 每轮用恢复出的保存态、
 * 排序与条目同步 controller，与拆分前逐轮派生一致。搜索弹簧、
 * 焦点请求器、网格状态与长按预览状态不属搜索筛选，仍在 Screen。
 */
class WardrobeViewModel(
    initialSearchCollapsed: Boolean,
    entries: List<WardrobeEntry>,
    /** 只有截图注入中间帧进度时非空（Issue #549），生产恒 null。 */
    initialSearchProgress: Float? = null,
) {

    /** 筛选派生控制器，保存态是唯一真源，Screen 每轮按它同步。 */
    val controller = WardrobeController(entries)

    /**
     * 每轮同步控制器，顺序与拆分前逐一对应：先排序、再换条目、
     * 最后按保存态恢复搜索筛选。状态写回后下一轮重组统一派生，
     * 不在提交方法里提前更新控制器。
     */
    fun syncController(
        entries: List<WardrobeEntry>,
        sort: WardrobeSort,
        savedState: WardrobeSavedState,
    ) {
        controller.setSort(sort)
        controller.updateEntries(entries)
        controller.restoreSavedState(savedState)
    }

    // 搜索胶囊完整版（Issue #255）：目标进度由网格真实位置驱动，
    // 显示进度经临界阻尼弹簧跟随；状态只在本页，不进保存态。
    var searchTargetProgress by mutableFloatStateOf(
        initialSearchProgress?.coerceIn(0f, 1f)
            ?: if (initialSearchCollapsed) 1f else 0f,
    )

    /**
     * 显示进度 State（Issue #544）：页面主体不读值，标题槽宽、
     * 搜索行高与网格间距在 layout 阶段读，飞行壳小子树读，
     * 逐帧不连带整页重组。写入只走 Screen 的 Animatable 收集器。
     */
    private val collapseProgressMutable = mutableFloatStateOf(
        initialSearchProgress?.coerceIn(0f, 1f)
            ?: if (initialSearchCollapsed) 1f else 0f,
    )
    val collapseProgressState: State<Float> = collapseProgressMutable
    var collapseProgress by collapseProgressMutable

    /** 点图标深处原地展开标记，下滑擦洗收回后清除。 */
    var manualSearchExpanded by mutableStateOf(false)
    var searchFocused by mutableStateOf(false)
    var pendingSearchFocus by mutableStateOf(false)

    /** 搜索收展意图（Issue #544），转移纯函数在 WardrobeModels。 */
    var searchIntent by mutableStateOf(WardrobeSearchIntent.NONE)

    /**
     * 甩动继承的弹簧初速度（进度/秒，Issue #544）：松手吸附时在
     * 目标变更前登记，Screen 动画收集器消费一次，不进组合状态。
     */
    var pendingSpringVelocity: Float = 0f

    private fun gestureState() = WardrobeSearchGestureState(
        targetProgress = searchTargetProgress,
        manualExpanded = manualSearchExpanded,
        intent = searchIntent,
    )

    private fun applyGestureState(state: WardrobeSearchGestureState) {
        searchTargetProgress = state.targetProgress
        manualSearchExpanded = state.manualExpanded
        searchIntent = state.intent
    }

    // 筛选抽屉草稿态（Issue #361）：打开复制已应用，应用一次提交，
    // 取消、点外、返回丢弃，重置只清草稿不清搜索词。
    var filterDrawerOpen by mutableStateOf(false)
    var filterDraft by mutableStateOf(WardrobeFilterDraft())

    /** 主动改搜索或筛选时展开搜索：清手动展开标记，目标回展开。 */
    fun expandSearch() {
        manualSearchExpanded = false
        searchIntent = WardrobeSearchIntent.NONE
        searchTargetProgress = 0f
    }

    /** 搜索框焦点变化：获得焦点立即保证展开，失焦后靠位置擦洗收。 */
    fun onSearchFocusChanged(focused: Boolean) {
        searchFocused = focused
        if (focused) expandSearch()
    }

    /** 收起态点放大镜原地展开：展开落稳后由 Screen 聚焦原词。 */
    fun onCollapsedSearchClicked() {
        manualSearchExpanded = true
        searchIntent = WardrobeSearchIntent.USER_EXPANDED
        pendingSearchFocus = true
        searchTargetProgress = 0f
    }

    /**
     * 离开内容态（加载/空/错误）取消待聚焦并复位收起，
     * 不留残留请求回内容态抢焦点，圆钮也不在无搜索态出现。
     */
    fun onLeaveContent() {
        pendingSearchFocus = false
        manualSearchExpanded = false
        searchIntent = WardrobeSearchIntent.NONE
        searchTargetProgress = 0f
    }

    /** 擦洗结果落状态：手动收起取消待到顶展开（Issue #544）。 */
    fun applyScrub(scrub: WardrobeSearchScrub) {
        applyGestureState(wardrobeSearchOnScrub(gestureState(), scrub))
    }

    /** 用户反向拖动取消待到顶展开（Issue #544）。 */
    fun onUserCollapseDrag() {
        applyGestureState(wardrobeSearchOnUserCollapseDrag(gestureState()))
    }

    /** 松手甩动落状态：朝顶快甩记待到顶展开（Issue #544）。 */
    fun onSearchFling(
        velocityYPxPerSec: Float,
        flingThresholdPxPerSec: Float,
        enabled: Boolean,
    ) {
        applyGestureState(
            wardrobeSearchOnFling(
                state = gestureState(),
                velocityYPxPerSec = velocityYPxPerSec,
                flingThresholdPxPerSec = flingThresholdPxPerSec,
                isFocused = searchFocused || pendingSearchFocus,
                enabled = enabled,
            ),
        )
    }

    /** 网格真实位置校正：回顶兑现待展开，深处收起（Issue #544）。 */
    fun onSearchPosition(atTop: Boolean, deep: Boolean) {
        applyGestureState(
            wardrobeSearchOnPosition(gestureState(), atTop, deep),
        )
    }

    /** 用户滚动停止吸附，半拖松手收齐（Issue #544）。 */
    fun onSearchScrollSettled(
        atTop: Boolean,
        userSession: Boolean,
        enabled: Boolean,
    ) {
        applyGestureState(
            wardrobeSearchOnScrollSettled(
                state = gestureState(),
                atTop = atTop,
                userSession = userSession,
                isFocused = searchFocused || pendingSearchFocus,
                enabled = enabled,
            ),
        )
    }

    /** 打开筛选抽屉：草稿复制已应用的品类、参数与排序。 */
    fun openFilterDrawer(
        activeFilter: WardrobeFilter,
        paramFilter: WardrobeParamFilter,
        sort: WardrobeSort,
    ) {
        filterDraft = WardrobeFilterDraft(activeFilter, paramFilter, sort)
        filterDrawerOpen = true
    }

    /** 关闭筛选抽屉丢弃草稿，已应用筛选与搜索词不动。 */
    fun dismissFilterDrawer() {
        filterDrawerOpen = false
    }

    /**
     * 应用抽屉草稿：先关抽屉，再把下一份保存态与排序交 Screen
     * 写回并回顶展开；搜索词保留，草稿本身不清空。
     */
    fun applyFilterDraft(query: String): WardrobeFilterCommit {
        val draft = filterDraft
        filterDrawerOpen = false
        return WardrobeFilterCommit(
            savedState = wardrobeSavedStateOf(
                query, draft.category, draft.paramFilter,
            ),
            sort = draft.sort,
        )
    }

    /**
     * 清空已应用筛选：品类、参数与排序回默认，搜索词保留；
     * Screen 写回后不回顶不展开，与拆分前一致。
     */
    fun clearAppliedFilters(query: String): WardrobeFilterCommit =
        WardrobeFilterCommit(
            savedState = wardrobeSavedStateOf(
                query, WardrobeFilter.ALL, WardrobeParamFilter(),
            ),
            sort = WardrobeSort.RECENT,
        )

    /**
     * 外部筛选请求（Issue #237 录入品类分布点跳）：只改分类，
     * 搜索与更多筛选保留。序号判断与已消费序号写回在 Screen 的
     * rememberSaveable 委托，先消费序号再走本方法，与拆分前一致。
     * 抽屉打开时同步草稿品类且不回顶不展开，取消也不会把外部
     * 入口的效果撤掉（Issue #361）；抽屉关时回顶展开，草稿不动。
     */
    fun onExternalFilterRequest(
        request: Pair<Long, WardrobeFilter>,
        savedState: WardrobeSavedState,
    ): WardrobeExternalFilterResult {
        val next = savedState.copy(
            category = request.second
                .takeIf { it != WardrobeFilter.ALL }?.name,
        )
        return if (filterDrawerOpen) {
            filterDraft = filterDraft.copy(category = request.second)
            WardrobeExternalFilterResult(
                savedState = next,
                scrollToTop = false,
                expand = false,
            )
        } else {
            WardrobeExternalFilterResult(
                savedState = next,
                scrollToTop = true,
                expand = true,
            )
        }
    }
}

/** 筛选提交结果：下一份保存态与排序，Screen 写回 saveable 委托。 */
data class WardrobeFilterCommit(
    val savedState: WardrobeSavedState,
    val sort: WardrobeSort,
)

/** 外部筛选请求处理结果，Screen 按 scrollToTop/expand 走原 updateSavedState。 */
data class WardrobeExternalFilterResult(
    val savedState: WardrobeSavedState,
    val scrollToTop: Boolean,
    val expand: Boolean,
)

/** 已选胶囊行移除单个参数字段，未知字段原样返回（Issue #361）。 */
internal fun clearFilterField(
    filter: WardrobeParamFilter,
    field: String,
): WardrobeParamFilter = when (field) {
    TagParamField.SEASONS -> filter.copy(seasons = emptySet())
    TagParamField.COLOR_FAMILY -> filter.copy(colorFamily = null)
    TagParamField.SUBCATEGORY -> filter.copy(subcategory = null)
    TagParamField.PATTERN -> filter.copy(pattern = null)
    TagParamField.LENGTH -> filter.copy(length = null)
    TagParamField.SILHOUETTE -> filter.copy(silhouette = null)
    TagParamField.WARMTH -> filter.copy(warmth = null)
    TagParamField.STYLE_TAGS -> filter.copy(styleTag = null)
    TagParamField.OCCASIONS -> filter.copy(occasion = null)
    TagParamField.FORMALITY -> filter.copy(formality = null)
    else -> filter
}
