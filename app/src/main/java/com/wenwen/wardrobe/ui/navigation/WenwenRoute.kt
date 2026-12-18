package com.wenwen.wardrobe.ui.navigation

/**
 * 十五页路由表。页面顺序和底栏规则以 design-spec.md 为准：
 * 今日、衣橱、搭配是底部三 Tab；其余二级页（录入、周计划、洗牌、试穿、
 * 单品详情、设置、收藏、尺码建议、分享、我的风格、穿着统计、喜欢）和二级流程页
 * （连拍录入、待确认 Issue #85；单品选择器、锁定抽屉 Issue #86；
 * 编辑、定版确认、失效搭配 Issue #87；设置二级七页 Issue #88）无底栏。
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
    WeekPlan("本周计划", isTab = false, showsBottomBar = false),
    ItemDetail("单品详情", isTab = false, showsBottomBar = false),
    Settings("设置", isTab = false, showsBottomBar = false),
    Favorites("收藏", isTab = false, showsBottomBar = false),
    SizeAdvice("尺码建议", isTab = false, showsBottomBar = false),
    Share("分享", isTab = false, showsBottomBar = false),
    Style("我的风格", isTab = false, showsBottomBar = false),
    Stats("穿着统计", isTab = false, showsBottomBar = false),
    Likes("喜欢", isTab = false, showsBottomBar = false),
    CaptureFlow("连拍录入", isTab = false, showsBottomBar = false),
    PendingConfirm("待确认", isTab = false, showsBottomBar = false),
    ItemSelector("单品选择器", isTab = false, showsBottomBar = false),
    LockDrawer("锁定单品", isTab = false, showsBottomBar = false),
    EditItem("编辑单品", isTab = false, showsBottomBar = false),
    Finalize("定版确认", isTab = false, showsBottomBar = false),
    InvalidOutfit("搭配需要调整", isTab = false, showsBottomBar = false),
    ReminderSettings("提醒", isTab = false, showsBottomBar = false),
    UpdateSettings("应用更新", isTab = false, showsBottomBar = false),
    AboutSettings("关于", isTab = false, showsBottomBar = false),
    BackupSettings("备份与存储", isTab = false, showsBottomBar = false),
    ThemeSettings("主题外观", isTab = false, showsBottomBar = false),
    NotificationSettings("通知", isTab = false, showsBottomBar = false),
    PrivacySettings("隐私与数据", isTab = false, showsBottomBar = false),
    ;

    companion object {
        /** 底部三 Tab 封顶，顺序固定：今日、衣橱、搭配。 */
        val tabs: List<WenwenRoute> = listOf(Today, Wardrobe, Match)
    }
}

/**
 * 一次导航的路由与参数（Issue #126 线 A）。单品页（详情、编辑）带 itemId，
 * 定版页带 outfitId，其余页面不带参数。参数种类对不上直接拒绝构造，
 * 不产生不可解析的页面；参数缺失时宿主显示缺失或空状态，不造演示数据冒充。
 */
data class WenwenNavEntry(
    val route: WenwenRoute,
    val itemId: String? = null,
    val outfitId: String? = null,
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
    }
}

/**
 * 返回栈。纯逻辑，不依赖界面，方便单元测试。
 * 规则：点 Tab 回到该 Tab 根页并清空二级页；二级页压栈；
 * 返回先退二级页，根页返回交给系统退出；栈顶同路由同参数不重复压栈，
 * 同路由不同单品或搭配视为新页压栈。
 */
class WenwenNavigator(start: WenwenNavEntry = WenwenNavEntry(WenwenRoute.Today)) {
    private val stack = mutableListOf(start)

    val currentEntry: WenwenNavEntry get() = stack.last()
    val current: WenwenRoute get() = currentEntry.route
    val canGoBack: Boolean get() = stack.size > 1

    /** 当前所在的 Tab 根页，底栏选中态用它判断。 */
    val currentTab: WenwenRoute get() = stack.first().route

    /** 栈的只读副本，测试与审计用。 */
    val entries: List<WenwenNavEntry> get() = stack.toList()

    fun navigate(route: WenwenRoute, itemId: String? = null, outfitId: String? = null) {
        if (route.isTab) {
            selectTab(route)
            return
        }
        val entry = WenwenNavEntry(route, itemId, outfitId)
        if (entry != currentEntry) stack.add(entry)
    }

    fun selectTab(route: WenwenRoute) {
        require(route.isTab) { "selectTab 只接受 Tab 页" }
        stack.clear()
        stack.add(WenwenNavEntry(route))
    }

    /** 返回 true 表示已退回上一页；false 表示已在根页，交给系统处理。 */
    fun goBack(): Boolean {
        if (!canGoBack) return false
        stack.removeAt(stack.lastIndex)
        return true
    }
}
