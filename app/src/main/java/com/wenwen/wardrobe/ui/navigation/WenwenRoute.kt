package com.wenwen.wardrobe.ui.navigation

/**
 * 路由表。页面顺序和底栏规则以 design-spec.md 为准：
 * 今日、衣橱、搭配、设置是底部四 Tab（2026-12-20 用户方案 A
 * 裁决，Issue #291，替代三 Tab 封顶），衣橱与搭配之间是中间
 * 凸起加号总入口，加号不是 Tab、不是路由，点开录入抽屉。
 * 其余二级页（录入、洗牌、试穿、单品详情、收藏、我的风格、
 * 喜欢）和二级流程页（连拍录入、待确认 Issue #85；单品选择器、
 * 锁定抽屉 Issue #86；编辑、定版确认 Issue #87；设置二级七页
 * Issue #88）无底栏。四个根页带底栏，二级页一律无底栏。
 * 周计划、尺码建议、分享、穿着统计、失效搭配已随减法删除（Issue #132）。
 */
enum class WenwenRoute(
    val title: String,
    val isTab: Boolean,
    val showsBottomBar: Boolean,
) {
    Today("今日搭配", isTab = true, showsBottomBar = true),
    Wardrobe("我的衣橱", isTab = true, showsBottomBar = true),
    Match("搭配", isTab = true, showsBottomBar = true),
    TryOn("试穿", isTab = false, showsBottomBar = false),
    Shuffle("洗牌搭配", isTab = false, showsBottomBar = false),
    Import("录入衣服", isTab = false, showsBottomBar = false),
    ItemDetail("单品详情", isTab = false, showsBottomBar = false),
    // 衣橱类别二级页 A2（Issue #651）：衣橱类别行与瀑布流单品
    // 进入，无底栏；参数带类别 key 与定位单品 id，空类别也可进。
    WardrobeCategoryDetail("衣橱类别", isTab = false, showsBottomBar = false),
    Settings("设置", isTab = true, showsBottomBar = true),
    MyOutfits("心动搭配", isTab = false, showsBottomBar = false),
    // 旧双路由只作入口兼容别名（Issue #294）：navigate 时映射到
    // MyOutfits 对应分段，栈里不出现这两个路由，旧保存态解码同样映射。
    Favorites("收藏", isTab = false, showsBottomBar = false),
    Style("我的风格", isTab = false, showsBottomBar = false),
    Likes("喜欢", isTab = false, showsBottomBar = false),
    CaptureFlow("连拍录入", isTab = false, showsBottomBar = false),
    PendingConfirm("待确认", isTab = false, showsBottomBar = false),
    ItemSelector("单品选择器", isTab = false, showsBottomBar = false),
    EditItem("编辑单品", isTab = false, showsBottomBar = false),
    Finalize("定版确认", isTab = false, showsBottomBar = false),
    ReminderSettings("提醒", isTab = false, showsBottomBar = false),
    UpdateSettings("应用更新", isTab = false, showsBottomBar = false),
    // 更新日志二级页（Issue #400 方案 A）：从应用更新页进入，
    // 独立滚动、无底栏、无悬浮按钮，返回回应用更新页。
    UpdateChangelog("更新日志", isTab = false, showsBottomBar = false),
    AboutSettings("关于", isTab = false, showsBottomBar = false),
    BackupSettings("备份与存储", isTab = false, showsBottomBar = false),
    ThemeSettings("主题外观", isTab = false, showsBottomBar = false),
    NotificationSettings("通知", isTab = false, showsBottomBar = false),
    PrivacySettings("隐私与数据", isTab = false, showsBottomBar = false),
    // 试穿设置从隐私页拆出独立成页（Issue #675）：配置、同意、人物照。
    TryOnSettings("试穿设置", isTab = false, showsBottomBar = false),
    ;

    companion object {
        /**
         * 底部四 Tab，逻辑顺序固定：今日、衣橱、搭配、设置。
         * 视觉五槽位里中间槽位是加号，搭配和设置的槽位序号
         * 由 [bottomBarSlotIndex] 给出，不按本表下标直接排。
         */
        val tabs: List<WenwenRoute> = listOf(Today, Wardrobe, Match, Settings)

        /**
         * 设置二级页：从设置根页进入，返回逐层回设置根页。
         * UpdateChangelog 只从应用更新页压栈进入（返回回更新页）；
         * 列入本集只为归属设置栈与恢复口径，不作直达入口。
         */
        val settingsDetails: Set<WenwenRoute> = setOf(
            ReminderSettings, UpdateSettings, UpdateChangelog, AboutSettings,
            BackupSettings, ThemeSettings, NotificationSettings,
            PrivacySettings, TryOnSettings,
        )

        /**
         * Tab 在底栏五槽位中的序号（今日 0、衣橱 1、加号 2、
         * 搭配 3、设置 4）。非 Tab 返回 -1。
         */
        fun bottomBarSlotIndex(route: WenwenRoute): Int = when (route) {
            Today -> 0
            Wardrobe -> 1
            Match -> 3
            Settings -> 4
            else -> -1
        }
    }
}

/**
 * 一次导航的路由与参数（Issue #126 线 A）。单品页（详情、编辑）带 itemId，
 * 定版页带 outfitId，其余页面不带参数。参数种类对不上直接拒绝构造，
 * 不产生不可解析的页面；参数缺失时宿主显示缺失或空状态，不造演示数据冒充。
 */
/** 我的搭配页双分段（Issue #294）：顺序固定收藏在前、喜欢在后。 */
enum class SavedOutfitSegment { Favorites, Likes }

data class WenwenNavEntry(
    val route: WenwenRoute,
    val itemId: String? = null,
    val outfitId: String? = null,
    /** 只对 MyOutfits 有意义：进入时落在哪个分段。 */
    val segment: SavedOutfitSegment = SavedOutfitSegment.Favorites,
    /** 只对类别二级页有意义：A2 类别枚举名（Issue #651）。 */
    val categoryKey: String? = null,
    /** 只对类别二级页有意义：进入时定位的单品 id，可为空（点类别进）。 */
    val focusItemId: String? = null,
) {
    init {
        require(itemId == null || route == WenwenRoute.ItemDetail || route == WenwenRoute.EditItem) {
            "只有单品详情和编辑单品带 itemId"
        }
        require(outfitId == null || route == WenwenRoute.Finalize) {
            "只有定版确认带 outfitId"
        }
        require(itemId == null || itemId.isNotBlank()) { "itemId 不能为空" }
        require(outfitId == null || outfitId.isNotBlank()) { "outfitId 不能为空" }
        require(segment == SavedOutfitSegment.Favorites || route == WenwenRoute.MyOutfits) {
            "只有我的搭配带分段参数"
        }
        require(
            (categoryKey == null && focusItemId == null) ||
                route == WenwenRoute.WardrobeCategoryDetail,
        ) {
            "只有衣橱类别页带类别参数"
        }
        require(categoryKey == null || categoryKey.isNotBlank()) {
            "categoryKey 不能为空"
        }
        require(focusItemId == null || focusItemId.isNotBlank()) {
            "focusItemId 不能为空"
        }
    }
}

/**
 * 返回栈（Issue #183 治顺 1/12，Issue #291 扩四栈）。纯逻辑，
 * 不依赖界面，方便单元测试。四个 Tab 各自保留二级栈：切 Tab
 * 只换 activeTab，不清任何栈；再点当前 Tab 只回本 Tab 根页，
 * 其他 Tab 栈原样保留。返回先退本 Tab 二级页，衣橱、搭配、
 * 设置根页返回回今日（今日栈原样保留，停在详情就回详情），
 * 只有今日根页返回才交给系统退出
 * （Issue #145 真机反馈：手势返回退出桌面）。
 * 加号抽屉不进导航栈：抽屉入口压在打开抽屉的根页所在栈上，
 * 从抽屉进的二级页返回落回该根页，抽屉保持关闭。
 * 栈顶同路由同参数不重复压栈，同路由不同单品或搭配视为新页压栈。
 * 系统手势返回与页面返回按钮共用 goBack 同一口径。
 * 状态变化经 onChanged 回写宿主的可保存状态，进程被杀可恢复。
 */
class WenwenNavigator(
    initial: WenwenNavState,
    private val onChanged: (WenwenNavState) -> Unit,
) {
    constructor(start: WenwenNavEntry = WenwenNavEntry(WenwenRoute.Today)) :
        this(WenwenNavState.fromInitialEntry(start), {})

    var state: WenwenNavState = initial
        private set

    val currentEntry: WenwenNavEntry get() = state.currentEntry
    val current: WenwenRoute get() = currentEntry.route

    /** 当前 Tab 栈里还有上一页可退。只表示栈深大于 1，不表示系统返回可用。 */
    val canGoBack: Boolean get() = state.canGoBack

    /**
     * 系统返回是否由 App 拦截：有上一页可退，或当前不在今日根页
     * （衣橱、搭配、设置根页回今日）。只有今日根页为 false，
     * 交给系统退出。
     */
    val canHandleSystemBack: Boolean get() = state.canHandleSystemBack

    /** 当前所在的 Tab，底栏选中态用它判断。 */
    val currentTab: WenwenRoute get() = state.activeTab

    /** 当前 Tab 栈的只读副本，测试与审计用。 */
    val entries: List<WenwenNavEntry> get() = state.tabStacks.getValue(state.activeTab)

    fun snapshot(): WenwenNavState = state

    private fun update(next: WenwenNavState) {
        if (next == state) return
        state = next
        onChanged(next)
    }

    fun navigate(
        route: WenwenRoute,
        itemId: String? = null,
        outfitId: String? = null,
        segment: SavedOutfitSegment = SavedOutfitSegment.Favorites,
        categoryKey: String? = null,
        focusItemId: String? = null,
    ) {
        // 旧收藏/喜欢入口映射到合并页对应分段（Issue #294）。
        val targetRoute: WenwenRoute
        val targetSegment: SavedOutfitSegment
        when (route) {
            WenwenRoute.Favorites -> {
                targetRoute = WenwenRoute.MyOutfits
                targetSegment = SavedOutfitSegment.Favorites
            }
            WenwenRoute.Likes -> {
                targetRoute = WenwenRoute.MyOutfits
                targetSegment = SavedOutfitSegment.Likes
            }
            else -> {
                targetRoute = route
                targetSegment = segment
            }
        }
        if (targetRoute.isTab) {
            // 程序化跳 Tab（去衣橱、重新搭配）落该 Tab 根页，
            // 与旧口径一致；底栏点 Tab 走 selectTab 保留各栈。
            val stacks = state.tabStacks.toMutableMap()
            stacks[targetRoute] = listOf(WenwenNavEntry(targetRoute))
            update(state.copy(activeTab = targetRoute, tabStacks = stacks))
            return
        }
        val entry = WenwenNavEntry(
            targetRoute, itemId, outfitId, targetSegment,
            categoryKey = categoryKey, focusItemId = focusItemId,
        )
        if (entry == currentEntry) return
        val stacks = state.tabStacks.toMutableMap()
        // 同栈已存在相同页面时退回该层，不重复压栈：页面实例唯一，holder key 不串用。
        // 我的搭配同页不同分段视为同一页：退回该层并换分段，不在双分段间压栈。
        val existing = if (targetRoute == WenwenRoute.MyOutfits) {
            entries.indexOfFirst { it.route == WenwenRoute.MyOutfits }
        } else {
            entries.indexOf(entry)
        }
        stacks[state.activeTab] =
            if (existing >= 0) entries.take(existing) + entry else entries + entry
        update(state.copy(tabStacks = stacks))
    }

    /**
     * 原地替换栈顶条目（Issue #651）：编辑改了类别后，来源类别页
     * 换成新类别页并定位该件，不形成旧类别页叠新类别页的重复栈。
     * 只许替换二级页，根页不动；新条目与栈中已有条目相同时退回
     * 已有层，与 navigate 同口径保证页面实例唯一。
     */
    fun replaceCurrent(entry: WenwenNavEntry) {
        if (entries.size <= 1 || entry.route.isTab) return
        if (entry == currentEntry) return
        val stacks = state.tabStacks.toMutableMap()
        val below = entries.dropLast(1)
        val existing = below.indexOf(entry)
        stacks[state.activeTab] =
            if (existing >= 0) below.take(existing) + entry else below + entry
        update(state.copy(tabStacks = stacks))
    }

    /** 页内切分段只换当前条目分段，不压栈，返回仍回来源页（Issue #294）。 */
    fun setSavedOutfitSegment(segment: SavedOutfitSegment) {
        if (currentEntry.route != WenwenRoute.MyOutfits) return
        if (currentEntry.segment == segment) return
        val stacks = state.tabStacks.toMutableMap()
        stacks[state.activeTab] = entries.dropLast(1) + currentEntry.copy(segment = segment)
        update(state.copy(tabStacks = stacks))
    }

    /**
     * 程序化打开设置二级页（更新通知直达、更新弹窗）：切到设置
     * Tab 并保留其栈，再压二级页，返回逐层回设置根页，
     * 不把设置二级页压到当前 Tab 栈上（Issue #291）。
     */
    fun openSettingsDetail(route: WenwenRoute) {
        require(route in WenwenRoute.settingsDetails) {
            "openSettingsDetail 只接受设置二级页"
        }
        if (state.activeTab != WenwenRoute.Settings) {
            update(state.copy(activeTab = WenwenRoute.Settings))
        }
        navigate(route)
    }

    fun selectTab(route: WenwenRoute) {
        require(route.isTab) { "selectTab 只接受 Tab 页" }
        if (route == state.activeTab) {
            // 再点当前 Tab 只回本 Tab 根页，其他 Tab 栈保留
            if (!canGoBack) return
            val stacks = state.tabStacks.toMutableMap()
            stacks[route] = listOf(WenwenNavEntry(route))
            update(state.copy(tabStacks = stacks))
        } else {
            update(state.copy(activeTab = route))
        }
    }

    /**
     * 返回 true 表示已退回上一页或回今日；
     * false 只发生在今日根页，交给系统退出。
     */
    fun goBack(): Boolean {
        if (canGoBack) {
            val stacks = state.tabStacks.toMutableMap()
            stacks[state.activeTab] = entries.dropLast(1)
            update(state.copy(tabStacks = stacks))
            return true
        }
        if (state.activeTab != WenwenRoute.Today) {
            update(state.copy(activeTab = WenwenRoute.Today))
            return true
        }
        return false
    }
}
