package com.wenwen.wardrobe.ui.today

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wenwen.wardrobe.ui.shuffle.ShuffleController
import com.wenwen.wardrobe.ui.shuffle.demoShuffleOutfits

/**
 * 今日页状态持有类（Issue #343）。
 *
 * 口径与已落地 #344/#346 一致：普通状态持有类加 mutableStateOf，
 * 不继承 AndroidX ViewModel、不引入 StateFlow/viewModelScope，
 * 仍由宿主无 key remember 持有，离页不丢、配置变更重建、初值
 * 只认创建时 itemRepository 是否为空，与拆分前完全一致。
 * 推荐管线、Room 收集与跨页共享状态仍在宿主，只把结果转发到
 * 这里；洗牌牌组瞬时状态已在 ShuffleViewModel（#344），不动。
 */
class TodayViewModel(hasItemRepository: Boolean) {

    /**
     * 今日推荐状态。生产首帧未到显示加载，不先闪演示套冒充
     * 真实推荐（Issue #169）；无仓储（演示/预览）才用演示套。
     */
    var state by mutableStateOf<TodayUiState>(
        if (hasItemRepository) {
            TodayUiState.Loading
        } else {
            TodayUiState.Content(demoDailyOutfits)
        },
    )
        private set

    /** 当前今日套是否演示数据。独立字段，不从 state 推导。 */
    var isDemo by mutableStateOf(!hasItemRepository)
        private set

    /**
     * 今日错误态恢复序号（Issue #169 终审 P1）：重试重读成功但
     * 单品列表与旧列表相等时推荐协程不会重启，成功发射时递增
     * 此序号显式触发今日重算，仍作推荐 LaunchedEffect 的 key。
     */
    var reloadKey by mutableIntStateOf(0)
        private set

    /**
     * 回到今日 Tab 时重建牌组的序号（Issue #521 终审）：滑动当下
     * 不重洗当前牌组，离开再回来才按新喜好分重排，控制器
     * reconcile 保游标/锁定/喜欢。
     */
    var shuffleDeckEpoch by mutableIntStateOf(0)
        private set

    /** 上一次导航是否在今日页，回今日判定历史，不对外暴露。 */
    private var wasOnToday = true

    /** 演示洗牌控制器，演示会话专用，与真实控制器独立实例。 */
    val demoShuffleController = ShuffleController(demoShuffleOutfits)

    /** 真实洗牌控制器，真实牌组首次产出后由宿主 effect 建。 */
    var realShuffleController by mutableStateOf<ShuffleController?>(null)

    /** 当前洗牌控制器：演示会话用演示牌组，生产用真实牌组。 */
    fun activeShuffleController(demoSession: Boolean): ShuffleController? =
        if (demoSession) demoShuffleController else realShuffleController

    /** 推荐管线产出写入，状态与演示标记同批更新。 */
    fun applyRecommendation(uiState: TodayUiState, isDemo: Boolean) {
        state = uiState
        this.isDemo = isDemo
    }

    /**
     * 全量搭配首次读取失败：今日进错误态可重试，不永久加载；
     * 已是错误态不覆盖先到的失败原因。
     */
    fun applyOutfitLoadFailure() {
        if (state !is TodayUiState.Error) {
            state = TodayUiState.Error(
                message = "本地搭配没读出来，点重试重新读取。",
                retainedOutfit = null,
            )
            isDemo = false
        }
    }

    /**
     * 衣橱读取失败：明示并保留上一套真实套，演示套不冒充
     * 真实套保留；演示标记不改，恢复后由推荐管线重写。
     */
    fun applyWardrobeLoadFailure() {
        val retained = (state as? TodayUiState.Content)
            ?.outfits?.firstOrNull()?.takeIf { !isDemo }
        state = TodayUiState.Error(
            message = "衣橱读不出来了，刚才那套还在，重新读取试试。",
            retainedOutfit = retained,
        )
    }

    /** 单品重读成功：只在错误态递增序号触发推荐重算。 */
    fun onItemsCollected() {
        if (state is TodayUiState.Error) reloadKey++
    }

    /**
     * 导航转发：离开后重新进入今日才递增牌组序号，留在今日
     * 与离开都不递增，初始就在今日不递增，与拆分前一致。
     */
    fun onRouteChanged(onToday: Boolean) {
        if (onToday && !wasOnToday) shuffleDeckEpoch++
        wasOnToday = onToday
    }

    /** 试穿回退套：没有所选套时读今日 Content，其余状态为空。 */
    val tryOnFallbackOutfits: List<TodayOutfit>
        get() = (state as? TodayUiState.Content)?.outfits.orEmpty()
}
