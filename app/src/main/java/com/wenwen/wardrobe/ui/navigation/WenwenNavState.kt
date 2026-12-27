package com.wenwen.wardrobe.ui.navigation

import androidx.compose.runtime.saveable.Saver

/**
 * 可保存的导航状态（Issue #183 治顺 1/12，Issue #291 扩四栈）。
 *
 * 四个 Tab 各自保留二级栈，互不影响。状态是不可变纯数据，
 * 编解码不依赖 Android Bundle，方便单元测试锁损坏恢复规则：
 * 未知 schema、未知路由、空栈、栈底不对一律安全回退，
 * 不根据残缺数据猜测用户停在哪一页。
 *
 * schema v3 是四栈（今日、衣橱、搭配、设置）加分段字段。旧版 v1/v2 是三栈
 * （今日、衣橱、搭配），设置是压在某个栈里的二级页。解码 v1
 * 时迁移：三栈保留并补设置根栈，旧栈里的设置段（设置页及其
 * 后续页面）移入设置栈，原栈保留设置之前的页面；多个旧栈都
 * 含设置段时优先保留当前栈的那段，其余栈截去设置段，避免同一
 * 设置栈出现多份冲突状态。升级前正停在设置段里时，恢复后
 * 激活设置 Tab 并落在对应页面。
 */
data class WenwenNavState(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val activeTab: WenwenRoute = WenwenRoute.Today,
    val tabStacks: Map<WenwenRoute, List<WenwenNavEntry>> = defaultStacks(),
) {
    init {
        require(schemaVersion == CURRENT_SCHEMA_VERSION) { "未知导航状态版本" }
        require(activeTab.isTab) { "activeTab 必须是 Tab 页" }
        require(tabStacks.keys == WenwenRoute.tabs.toSet()) { "四 Tab 栈必须齐全" }
        WenwenRoute.tabs.forEach { tab ->
            val stack = tabStacks.getValue(tab)
            require(stack.isNotEmpty()) { "$tab 栈不能为空" }
            require(stack.first() == WenwenNavEntry(tab)) { "$tab 栈底必须是该 Tab 根页" }
            require(stack.drop(1).none { it.route.isTab }) { "$tab 栈里不能再压 Tab 页" }
            require(stack.distinct().size == stack.size) { "$tab 栈里不能有重复页面" }
        }
    }

    /** 当前 Tab 栈顶，宿主按它分发页面。 */
    val currentEntry: WenwenNavEntry get() = tabStacks.getValue(activeTab).last()

    /** 当前 Tab 栈深大于 1，还有二级页可退。 */
    val canGoBack: Boolean get() = tabStacks.getValue(activeTab).size > 1

    /**
     * 系统返回是否由 App 拦截：有二级页可退，或当前不在今日根页
     * （衣橱、搭配、设置根页回今日）。只有今日根页为 false，
     * 交给系统退出。
     */
    val canHandleSystemBack: Boolean
        get() = canGoBack || activeTab != WenwenRoute.Today

    /** 编码成单个字符串给 Saver 保存，字段全部长度前缀，不怕分隔符撞车。 */
    fun encode(): String {
        val fields = mutableListOf(schemaVersion.toString(), activeTab.name)
        WenwenRoute.tabs.forEach { tab ->
            val stack = tabStacks.getValue(tab)
            fields += stack.size.toString()
            stack.forEach { entry ->
                fields += entry.route.name
                fields += entry.itemId.orEmpty()
                fields += entry.outfitId.orEmpty()
                fields += entry.segment.name
                fields += entry.categoryKey.orEmpty()
                fields += entry.focusItemId.orEmpty()
            }
        }
        return fields.joinToString(separator = "") { "${it.length}:$it" }
    }

    companion object {
        const val CURRENT_SCHEMA_VERSION = 4

        /** 旧版三栈 schema（v1 无分段字段，v2 有），解码迁移四栈。 */
        private const val LEGACY_SCHEMA_VERSION = 1
        private val legacyTabs = listOf(
            WenwenRoute.Today, WenwenRoute.Wardrobe, WenwenRoute.Match,
        )

        /** 恢复数据上限，异常长串直接回默认，不消耗资源解析。 */
        private const val MAX_ENCODED_LENGTH = 100_000
        private const val MAX_STACK_SIZE = 200

        private fun defaultStacks(): Map<WenwenRoute, List<WenwenNavEntry>> =
            WenwenRoute.tabs.associateWith { listOf(WenwenNavEntry(it)) }

        /** 默认状态：今日 Tab，四栈都只有根页。 */
        fun default(): WenwenNavState = WenwenNavState()

        /**
         * 测试与预览的起始页构造四栈：Tab 页直接激活该 Tab；
         * 设置二级页压在设置栈上，返回回设置根页；其余二级页
         * 压在今日栈上，返回回今日根页，与旧单栈口径一致。
         */
        fun fromInitialEntry(rawEntry: WenwenNavEntry): WenwenNavState {
            // 旧收藏/喜欢起始页映射到合并页对应分段（Issue #294）
            val entry = when (rawEntry.route) {
                WenwenRoute.Favorites -> WenwenNavEntry(
                    WenwenRoute.MyOutfits,
                    segment = SavedOutfitSegment.Favorites,
                )
                WenwenRoute.Likes -> WenwenNavEntry(
                    WenwenRoute.MyOutfits,
                    segment = SavedOutfitSegment.Likes,
                )
                else -> rawEntry
            }
            if (entry.route.isTab) return WenwenNavState(activeTab = entry.route)
            val owner = if (entry.route in WenwenRoute.settingsDetails) {
                WenwenRoute.Settings
            } else {
                WenwenRoute.Today
            }
            val stacks = defaultStacks().toMutableMap()
            stacks[owner] = listOf(WenwenNavEntry(owner), entry)
            return WenwenNavState(activeTab = owner, tabStacks = stacks)
        }

        /**
         * 解码恢复。任何一处对不上都回默认状态，不猜：
         * 字段截断、schema 未知、activeTab 不是 Tab、栈数不对、
         * 路由未知、参数校验失败、栈底不对、栈里压 Tab 页。
         * 单个 Tab 栈损坏只重置该栈，其余栈与 activeTab 照常恢复；
         * activeTab 本身损坏才整体回今日根页。
         * v1 三栈先按旧口径解析，再迁移设置段到设置栈。
         */
        fun decodeOrDefault(raw: String?): WenwenNavState {
            if (raw.isNullOrEmpty() || raw.length > MAX_ENCODED_LENGTH) return default()
            return try {
                val fields = decodeFields(raw) ?: return default()
                var index = 0
                fun next(): String? = fields.getOrNull(index++)
                val schema = next()?.toIntOrNull() ?: return default()
                if (schema !in 1..CURRENT_SCHEMA_VERSION) return default()
                val tabs = if (schema >= 3) {
                    WenwenRoute.tabs
                } else {
                    legacyTabs
                }
                val activeRoute = next()?.let { routeOrNull(it) } ?: return default()
                // activeTab 不是 Tab 只回今日，合法的栈保留不丢；
                // v1 里设置还不是 Tab，写成 activeTab 时按设置 Tab 迁移。
                val activeTab = when {
                    activeRoute.isTab -> activeRoute
                    schema < 3 &&
                        activeRoute == WenwenRoute.Settings -> WenwenRoute.Settings
                    else -> WenwenRoute.Today
                }
                val stacks = mutableMapOf<WenwenRoute, List<WenwenNavEntry>>()
                for (tab in tabs) {
                    val size = next()?.toIntOrNull() ?: return default()
                    if (size < 0 || size > MAX_STACK_SIZE) return default()
                    if (size == 0) {
                        // 空栈可定位：只重置本栈，其余栈继续解析保留
                        stacks[tab] = listOf(WenwenNavEntry(tab))
                        continue
                    }
                    val entries = mutableListOf<WenwenNavEntry>()
                    var stackValid = true
                    repeat(size) {
                        val routeName = next()
                        val itemId = next()
                        val outfitId = next()
                        val segmentName = if (schema >= 2) next() else null
                        val categoryKey = if (schema >= 4) next() else null
                        val focusItemId = if (schema >= 4) next() else null
                        if (routeName == null || itemId == null || outfitId == null ||
                            (schema >= 2 && segmentName == null) ||
                            (schema >= 4 && (categoryKey == null || focusItemId == null))
                        ) {
                            return default()
                        }
                        val rawRoute = routeOrNull(routeName)
                        if (rawRoute == null) {
                            stackValid = false
                        } else if (stackValid) {
                            try {
                                val segment = when (rawRoute) {
                                    WenwenRoute.Favorites -> SavedOutfitSegment.Favorites
                                    WenwenRoute.Likes -> SavedOutfitSegment.Likes
                                    else -> segmentName?.let { name ->
                                        SavedOutfitSegment.entries
                                            .firstOrNull { it.name == name }
                                    } ?: SavedOutfitSegment.Favorites
                                }
                                val route = when (rawRoute) {
                                    WenwenRoute.Favorites, WenwenRoute.Likes ->
                                        WenwenRoute.MyOutfits
                                    else -> rawRoute
                                }
                                entries += WenwenNavEntry(
                                    route = route,
                                    itemId = itemId.ifEmpty { null },
                                    outfitId = outfitId.ifEmpty { null },
                                    segment = segment,
                                    categoryKey = categoryKey?.ifEmpty { null },
                                    focusItemId = focusItemId?.ifEmpty { null },
                                )
                            } catch (e: IllegalArgumentException) {
                                stackValid = false
                            }
                        }
                    }
                    // v1 栈里设置是合法二级页，校验时按旧 Tab 集判；
                    // v2 栈里压任何 Tab 页（含设置）都判该栈损坏。
                    val tabRoutes = tabs.toSet()
                    stacks[tab] = if (
                        stackValid &&
                        entries.firstOrNull() == WenwenNavEntry(tab) &&
                        entries.drop(1).none { it.route in tabRoutes }
                    ) {
                        // 重复同页截断到首次出现，与 navigate 退回已有层同口径，
                        // 保证恢复后同栈页面实例唯一、holder key 不串用
                        entries.fold(mutableListOf()) { acc, entry ->
                            val existing = if (entry.route == WenwenRoute.MyOutfits) {
                                acc.indexOfFirst { it.route == WenwenRoute.MyOutfits }
                            } else {
                                acc.indexOf(entry)
                            }
                            if (existing >= 0) {
                                while (acc.size > existing + 1) acc.removeAt(acc.lastIndex)
                                // 合并页保留最新分段（旧双页同栈时以靠上的一页为准）
                                if (entry.route == WenwenRoute.MyOutfits) {
                                    acc[existing] = entry
                                }
                            } else {
                                acc += entry
                            }
                            acc
                        }
                    } else {
                        listOf(WenwenNavEntry(tab))
                    }
                }
                if (index != fields.size) return default()
                if (schema < 3) {
                    migrateLegacy(activeTab, stacks)
                } else {
                    WenwenNavState(activeTab = activeTab, tabStacks = stacks)
                }
            } catch (e: Exception) {
                default()
            }
        }

        /**
         * v1 三栈迁移四栈：设置段移入设置栈。
         * 优先保留当前栈的设置段，其余栈截去设置及其后续页面；
         * 设置段里再出现 Tab 页或重复页时在该处截断，
         * 无法确定归属的后续页面不猜、不保留。
         */
        private fun migrateLegacy(
            activeTab: WenwenRoute,
            legacyStacks: Map<WenwenRoute, List<WenwenNavEntry>>,
        ): WenwenNavState {
            val settingsEntry = WenwenNavEntry(WenwenRoute.Settings)
            val owner = when {
                activeTab in legacyTabs &&
                    settingsEntry in legacyStacks.getValue(activeTab) -> activeTab
                else -> legacyTabs.firstOrNull {
                    settingsEntry in legacyStacks.getValue(it)
                }
            }
            val stacks = mutableMapOf<WenwenRoute, List<WenwenNavEntry>>()
            legacyTabs.forEach { tab ->
                val stack = legacyStacks.getValue(tab)
                val cut = stack.indexOf(settingsEntry)
                stacks[tab] = if (cut >= 0) stack.take(cut) else stack
            }
            stacks[WenwenRoute.Settings] = if (owner == null) {
                listOf(settingsEntry)
            } else {
                val segment = legacyStacks.getValue(owner)
                    .dropWhile { it != settingsEntry }
                // 段内首个 Tab 页（再次出现的设置或根页）之后归属不明，截断
                val tail = segment.drop(1)
                    .takeWhile { !it.route.isTab }
                dedupeTruncate(listOf(settingsEntry) + tail)
            }
            // 升级前停在设置段里（当前栈含设置段）恢复到设置 Tab；
            // activeTab 已是设置时同理。其余情况保留原当前 Tab。
            val migratedActive = if (
                activeTab == WenwenRoute.Settings || owner == activeTab
            ) {
                WenwenRoute.Settings
            } else {
                activeTab
            }
            return WenwenNavState(activeTab = migratedActive, tabStacks = stacks)
        }

        /** 重复同页截断到首次出现，保证同栈页面实例唯一。 */
        private fun dedupeTruncate(
            entries: List<WenwenNavEntry>,
        ): List<WenwenNavEntry> =
            entries.fold(mutableListOf()) { acc, entry ->
                val existing = acc.indexOf(entry)
                if (existing >= 0) {
                    while (acc.size > existing + 1) acc.removeAt(acc.lastIndex)
                } else {
                    acc += entry
                }
                acc
            }

        private fun routeOrNull(name: String): WenwenRoute? =
            WenwenRoute.entries.firstOrNull { it.name == name }

        /** 长度前缀字段解码，截断或长度非法返回 null。 */
        private fun decodeFields(raw: String): List<String>? {
            val fields = mutableListOf<String>()
            var index = 0
            while (index < raw.length) {
                val colon = raw.indexOf(':', index)
                if (colon < 0) return null
                val length = raw.substring(index, colon).toIntOrNull() ?: return null
                if (length < 0) return null
                val start = colon + 1
                val end = start + length
                if (end > raw.length) return null
                fields += raw.substring(start, end)
                index = end
            }
            return fields
        }
    }
}

/**
 * SaveableStateHolder 的 key：Tab 加路由加参数，字段长度前缀编码，
 * 单品 id 里带分隔符也不碰撞，不用栈下标（下标会随压栈出栈串位）。
 */
fun wenwenSaveableStateKey(tab: WenwenRoute, entry: WenwenNavEntry): String {
    val fields = listOf(
        "v${WenwenNavState.CURRENT_SCHEMA_VERSION}",
        tab.name,
        entry.route.name,
        entry.itemId.orEmpty(),
        entry.outfitId.orEmpty(),
        entry.categoryKey.orEmpty(),
        entry.focusItemId.orEmpty(),
    )
    return fields.joinToString(separator = "|") { "${it.length}:$it" }
}

/** 导航状态 Saver：只存一个编码字符串，恢复走纯逻辑解码。 */
val WenwenNavStateSaver: Saver<WenwenNavState, String> = Saver(
    save = { it.encode() },
    restore = { WenwenNavState.decodeOrDefault(it) },
)
