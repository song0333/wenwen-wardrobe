package com.wenwen.wardrobe.coordination

import com.wenwen.wardrobe.data.settings.NotificationOpenRoute

/**
 * B3 宿主跨页协调纯逻辑（Issue #563，契约 docs/B3-HOST-BEHAVIOR-CONTRACT.md）。
 *
 * 只收跨页决策：该去哪、等待什么、失败落哪、是否去重。页面内部状态、
 * MatchController 锁态、Room 与 launcher 执行都留在原 owner，reducer
 * 不另存导航栈或锁态副本，避免双状态源。宿主持有状态真源，每次事件
 * 把当前快照喂给 [AppReducer.reduce]，再按返回的 effect 顺序执行副作用。
 */

/** 跨页协调最小状态：只放去重与待解析登记，不放页面状态。 */
data class AppState(
    /** 已消费的通知直达序号，宿主可保存持有，旋转或恢复不重放。 */
    val consumedExternalRequestId: Long = 0L,
    /** 待解析的试穿通知深链请求序号；为空表示没有待解析请求。 */
    val pendingTryOnRequestId: Long? = null,
)

/** 跨页事件：宿主把外部输入与页面意图翻译成事件喂给 reducer。 */
sealed interface AppEvent {
    /** 通知直达请求到达；route 为 NotificationOpenRoute 的字符串值。 */
    data class ExternalRouteReceived(
        val requestId: Long,
        val route: String,
    ) : AppEvent

    /** 试穿深链数据已齐、宿主已开始解析，登记清除待解析标记。 */
    data object TryOnDeepLinkResolutionStarted : AppEvent

    /** 普通路由意图：routeName 为 WenwenRoute 枚举名，宿主负责映射。 */
    data class NavigateRequested(
        val routeName: String,
        val intakeReal: Boolean,
    ) : AppEvent

    /** 加号抽屉入口意图：entryName 为 AddEntry 枚举名。 */
    data class AddEntrySelected(
        val entryName: String,
        val intakeReal: Boolean,
    ) : AppEvent

    /** 系统返回意图：当前路由名与闸门是否放行由宿主快照传入。 */
    data class BackRequested(
        val currentRouteName: String,
        val guardAccepted: Boolean,
    ) : AppEvent

    /** 路由变化通知：判定是否清掉选定试穿套。 */
    data class RouteChanged(val routeName: String) : AppEvent
}

/** 跨页副作用：reducer 只产出命令，宿主按顺序执行。 */
sealed interface AppEffect {
    /** 打开设置详情栈的应用更新页。 */
    data object OpenUpdateSettings : AppEffect

    /** 登记待解析试穿深链，等 Room 数据到达再解析。 */
    data class RegisterPendingTryOn(val requestId: Long) : AppEffect

    /** 直接导航到指定路由（枚举名）。 */
    data class Navigate(val routeName: String) : AppEffect

    /** 刷新待确认队列会话后进待确认页。 */
    data object OpenPendingQueue : AppEffect

    /** 拉起 Muse 标签包选包。 */
    data object LaunchMusePicker : AppEffect

    /** 拉起相册批量选图。 */
    data object LaunchAlbumPicker : AppEffect

    /** 设录入来源后进连拍页；sourceName 为 CaptureSource 枚举名。 */
    data class OpenCaptureFlow(val sourceName: String) : AppEffect

    /** 清选择器上下文（返回离开选择器时）。 */
    data object ClearSelectorContext : AppEffect

    /** 执行导航返回（退栈或回今日，由导航状态决定）。 */
    data object GoBack : AppEffect

    /** 清掉选定试穿套（离开试穿相关四页）。 */
    data object ClearTryOnSelection : AppEffect
}

/** reducer 一次归约的结果：新状态加按顺序执行的副作用。 */
data class AppReduction(
    val state: AppState,
    val effects: List<AppEffect> = emptyList(),
)

/**
 * 纯 reducer：同输入同输出，不访问 Android、Room、协程或 Compose。
 * 行为口径与契约一至三、契约四回页清理一致，拆分只搬运不改行为。
 */
object AppReducer {

    /** 待确认页路由名：真实录入进页前先刷新队列会话。 */
    const val PENDING_CONFIRM_ROUTE: String = "PendingConfirm"

    /** 单品选择器路由名：返回离开时先清上下文。 */
    const val ITEM_SELECTOR_ROUTE: String = "ItemSelector"

    /** 保留选定试穿套的四页，之外流转清掉选定套。 */
    val TRYON_SELECTION_KEEP_ROUTES: Set<String> = setOf(
        "TryOn", "MyOutfits", "Finalize", "ItemDetail",
    )

    fun reduce(state: AppState, event: AppEvent): AppReduction =
        when (event) {
            is AppEvent.ExternalRouteReceived -> externalRoute(state, event)
            AppEvent.TryOnDeepLinkResolutionStarted -> AppReduction(
                state.copy(pendingTryOnRequestId = null),
            )
            is AppEvent.NavigateRequested -> navigate(state, event)
            is AppEvent.AddEntrySelected -> addEntry(state, event)
            is AppEvent.BackRequested -> back(state, event)
            is AppEvent.RouteChanged -> routeChanged(state, event)
        }

    private fun externalRoute(
        state: AppState,
        event: AppEvent.ExternalRouteReceived,
    ): AppReduction {
        // 序号不大于已消费值整条忽略：重组重投与恢复重放都不导航。
        if (event.requestId <= state.consumedExternalRequestId) {
            return AppReduction(state)
        }
        // 先推进已消费序号再分流；未知路由同样消费，不造假落点。
        val consumed = state.copy(
            consumedExternalRequestId = event.requestId,
        )
        return when (event.route) {
            NotificationOpenRoute.UPDATE -> AppReduction(
                consumed,
                listOf(AppEffect.OpenUpdateSettings),
            )
            NotificationOpenRoute.TRYON -> AppReduction(
                consumed.copy(pendingTryOnRequestId = event.requestId),
                listOf(AppEffect.RegisterPendingTryOn(event.requestId)),
            )
            else -> AppReduction(consumed)
        }
    }

    private fun navigate(
        state: AppState,
        event: AppEvent.NavigateRequested,
    ): AppReduction =
        if (event.routeName == PENDING_CONFIRM_ROUTE && event.intakeReal) {
            AppReduction(state, listOf(AppEffect.OpenPendingQueue))
        } else {
            AppReduction(state, listOf(AppEffect.Navigate(event.routeName)))
        }

    private fun addEntry(
        state: AppState,
        event: AppEvent.AddEntrySelected,
    ): AppReduction = when (event.entryName) {
        "Import" -> AppReduction(
            state,
            listOf(AppEffect.Navigate("Import")),
        )
        "Muse" -> AppReduction(
            state,
            buildList {
                add(AppEffect.Navigate("Import"))
                if (event.intakeReal) add(AppEffect.LaunchMusePicker)
            },
        )
        "Burst" -> AppReduction(
            state,
            listOf(AppEffect.OpenCaptureFlow("BURST")),
        )
        "Album" -> AppReduction(
            state,
            buildList {
                add(AppEffect.OpenCaptureFlow("ALBUM"))
                if (event.intakeReal) add(AppEffect.LaunchAlbumPicker)
            },
        )
        "Pending" -> AppReduction(
            state,
            listOf(AppEffect.OpenPendingQueue),
        )
        // 未知入口不导航、不抛错，与未知外部路由同口径。
        else -> AppReduction(state)
    }

    private fun back(
        state: AppState,
        event: AppEvent.BackRequested,
    ): AppReduction {
        // 闸门拒绝（快速连退）不导航、不清上下文。
        if (!event.guardAccepted) return AppReduction(state)
        return AppReduction(
            state,
            buildList {
                if (event.currentRouteName == ITEM_SELECTOR_ROUTE) {
                    add(AppEffect.ClearSelectorContext)
                }
                add(AppEffect.GoBack)
            },
        )
    }

    private fun routeChanged(
        state: AppState,
        event: AppEvent.RouteChanged,
    ): AppReduction =
        if (event.routeName in TRYON_SELECTION_KEEP_ROUTES) {
            AppReduction(state)
        } else {
            AppReduction(state, listOf(AppEffect.ClearTryOnSelection))
        }
}
