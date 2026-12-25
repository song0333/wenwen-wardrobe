package com.wenwen.wardrobe.coordination

/**
 * B3 跨页意图路由器（Issue #563，契约一与契约二）。
 *
 * 决策仍在 [AppReducer]，本类只把 reducer 产出的 effect 按顺序
 * 分发给宿主命令：导航、打开待确认队列、拉起选包或相册、设录入
 * 来源进连拍。外部路由已在上一轴由宿主直接执行 reducer effect，
 * 其命令分发随 NavigationAdapter 轴统一。launcher 与导航
 * 状态的实际执行留在 Compose 宿主，路由器不持有任何状态，
 * 每次调用都由宿主传入当前快照，避免双状态源。
 */
class CrossPageIntentRouter(
    private val handlers: Handlers,
) {
    /**
     * 宿主命令集合。路由与入口用枚举名传递，宿主负责映射回
     * WenwenRoute、AddEntry 与 CaptureSource，协调层不依赖 ui 包。
     */
    class Handlers(
        /** 直接导航到指定路由（枚举名）。 */
        val navigate: (String) -> Unit,
        /** 刷新待确认队列会话后进待确认页。 */
        val openPendingQueue: () -> Unit,
        /** 拉起 Muse 标签包选包。 */
        val launchMusePicker: () -> Unit,
        /** 拉起相册批量选图。 */
        val launchAlbumPicker: () -> Unit,
        /** 设录入来源（枚举名）后进连拍页。 */
        val openCaptureFlow: (String) -> Unit,
    )

    /**
     * 普通路由意图：待确认页在真实录入模式先刷新队列会话，
     * 其余直接导航（契约二）。
     */
    fun navigateRoute(routeName: String, intakeReal: Boolean) {
        dispatch(
            AppReducer.reduce(
                AppState(),
                AppEvent.NavigateRequested(routeName, intakeReal),
            ).effects,
        )
    }

    /** 加号抽屉五入口分流，顺序与契约二一致。 */
    fun addEntry(entryName: String, intakeReal: Boolean) {
        dispatch(
            AppReducer.reduce(
                AppState(),
                AppEvent.AddEntrySelected(entryName, intakeReal),
            ).effects,
        )
    }

    /**
     * 按顺序分发 effect。不属于跨页意图的 effect（返回、清选择器
     * 上下文、清试穿选定套）不在本路由器执行，留给对应协调轴，
     * 避免一个路由器吞掉全部副作用变成大管理器换名。
     */
    fun dispatch(effects: List<AppEffect>) {
        effects.forEach { effect ->
            when (effect) {
                is AppEffect.Navigate -> handlers.navigate(effect.routeName)
                AppEffect.OpenPendingQueue -> handlers.openPendingQueue()
                AppEffect.LaunchMusePicker -> handlers.launchMusePicker()
                AppEffect.LaunchAlbumPicker -> handlers.launchAlbumPicker()
                is AppEffect.OpenCaptureFlow ->
                    handlers.openCaptureFlow(effect.sourceName)
                // 外部路由、返回与试穿清理 effect 由各自协调轴执行。
                AppEffect.OpenUpdateSettings,
                is AppEffect.RegisterPendingTryOn,
                AppEffect.ClearSelectorContext,
                AppEffect.GoBack,
                AppEffect.ClearTryOnSelection,
                -> Unit
            }
        }
    }
}
