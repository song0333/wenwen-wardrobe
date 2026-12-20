package com.wenwen.wardrobe.ui.navigation

import androidx.compose.runtime.saveable.Saver

/**
 * 可保存的导航状态（Issue #183 治顺 1/12）。
 *
 * 三个 Tab 各自保留二级栈，互不影响。状态是不可变纯数据，
 * 编解码不依赖 Android Bundle，方便单元测试锁损坏恢复规则：
 * 未知 schema、未知路由、空栈、栈底不对一律安全回退，
 * 不根据残缺数据猜测用户停在哪一页。
 */
data class WenwenNavState(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val activeTab: WenwenRoute = WenwenRoute.Today,
    val tabStacks: Map<WenwenRoute, List<WenwenNavEntry>> = defaultStacks(),
) {
    init {
        require(schemaVersion == CURRENT_SCHEMA_VERSION) { "未知导航状态版本" }
        require(activeTab.isTab) { "activeTab 必须是 Tab 页" }
        require(tabStacks.keys == WenwenRoute.tabs.toSet()) { "三 Tab 栈必须齐全" }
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
     * （衣橱和搭配根页回今日）。只有今日根页为 false，交给系统退出。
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
            }
        }
        return fields.joinToString(separator = "") { "${it.length}:$it" }
    }

    companion object {
        const val CURRENT_SCHEMA_VERSION = 2

        /** 恢复数据上限，异常长串直接回默认，不消耗资源解析。 */
        private const val MAX_ENCODED_LENGTH = 100_000
        private const val MAX_STACK_SIZE = 200

        private fun defaultStacks(): Map<WenwenRoute, List<WenwenNavEntry>> =
            WenwenRoute.tabs.associateWith { listOf(WenwenNavEntry(it)) }

        /** 默认状态：今日 Tab，三栈都只有根页。 */
        fun default(): WenwenNavState = WenwenNavState()

        /**
         * 测试与预览的起始页构造三栈：Tab 页直接激活该 Tab；
         * 二级页压在今日栈上，返回回今日根页，与旧单栈口径一致。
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
            val stacks = defaultStacks().toMutableMap()
            stacks[WenwenRoute.Today] = listOf(
                WenwenNavEntry(WenwenRoute.Today),
                entry,
            )
            return WenwenNavState(activeTab = WenwenRoute.Today, tabStacks = stacks)
        }

        /**
         * 解码恢复。任何一处对不上都回默认状态，不猜：
         * 字段截断、schema 未知、activeTab 不是 Tab、栈数不对、
         * 路由未知、参数校验失败、栈底不对、栈里压 Tab 页。
         * 单个 Tab 栈损坏只重置该栈，其余栈与 activeTab 照常恢复；
         * activeTab 本身损坏才整体回今日根页。
         */
        fun decodeOrDefault(raw: String?): WenwenNavState {
            if (raw.isNullOrEmpty() || raw.length > MAX_ENCODED_LENGTH) return default()
            return try {
                val fields = decodeFields(raw) ?: return default()
                var index = 0
                fun next(): String? = fields.getOrNull(index++)
                val schema = next()?.toIntOrNull() ?: return default()
                // v1 旧保存态兼容（Issue #294）：条目无分段字段，
                // 旧收藏/喜欢路由映射到合并页对应分段。
                if (schema != 1 && schema != CURRENT_SCHEMA_VERSION) return default()
                val activeRoute = next()?.let { routeOrNull(it) } ?: return default()
                // activeTab 不是 Tab 只回今日，合法的栈保留不丢
                val activeTab = if (activeRoute.isTab) activeRoute else WenwenRoute.Today
                val stacks = mutableMapOf<WenwenRoute, List<WenwenNavEntry>>()
                for (tab in WenwenRoute.tabs) {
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
                        val segmentName = if (schema == CURRENT_SCHEMA_VERSION) next() else null
                        if (routeName == null || itemId == null || outfitId == null ||
                            (schema == CURRENT_SCHEMA_VERSION && segmentName == null)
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
                                )
                            } catch (e: IllegalArgumentException) {
                                stackValid = false
                            }
                        }
                    }
                    stacks[tab] = if (
                        stackValid &&
                        entries.firstOrNull() == WenwenNavEntry(tab) &&
                        entries.drop(1).none { it.route.isTab }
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
                WenwenNavState(activeTab = activeTab, tabStacks = stacks)
            } catch (e: Exception) {
                default()
            }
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
    )
    return fields.joinToString(separator = "|") { "${it.length}:$it" }
}

/** 导航状态 Saver：只存一个编码字符串，恢复走纯逻辑解码。 */
val WenwenNavStateSaver: Saver<WenwenNavState, String> = Saver(
    save = { it.encode() },
    restore = { WenwenNavState.decodeOrDefault(it) },
)
