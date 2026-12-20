package com.wenwen.wardrobe.ui.flowimport

import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.TagParamField

/**
 * 批量改季节（Issue #239）：多选后统一替换为目标季节，应用前先预览。
 * 朋友自己改过季节的件（tagParams 来源记 USER）一律跳过不覆盖；
 * 已经是目标季节的件单列，不算修改。纯计算，不碰队列与落盘，
 * 应用由待确认页走控制器现有入口逐件改，再整队通知宿主落盘。
 */

enum class BatchSeasonSkipReason { USER_EDITED, ALREADY_TARGET }

data class BatchSeasonChange(
    val item: PendingItem,
    val from: Set<Season>,
    val to: Set<Season>,
)

data class BatchSeasonSkip(
    val item: PendingItem,
    val reason: BatchSeasonSkipReason,
)

data class BatchSeasonPreview(
    val target: Set<Season>,
    val changes: List<BatchSeasonChange>,
    val skips: List<BatchSeasonSkip>,
) {
    val selectedCount: Int get() = changes.size + skips.size
    val userEditedSkipCount: Int
        get() = skips.count { it.reason == BatchSeasonSkipReason.USER_EDITED }
    val alreadyTargetCount: Int
        get() = skips.count { it.reason == BatchSeasonSkipReason.ALREADY_TARGET }
}

/** 朋友改过季节：身份层来源记 USER，批量处理不许覆盖。 */
fun PendingItem.seasonUserEdited(): Boolean =
    tagParams?.isUserEdited(TagParamField.SEASONS) == true

/**
 * 按队列顺序预览：只看选中件；USER 改过的先跳过（哪怕已是目标季节也
 * 按 USER 口径报，不误报成无需修改），其余已是目标季节的单列。
 * 目标为空不许预览，季节是必填，批量不许把件改成无季节。
 */
fun buildBatchSeasonPreview(
    queue: List<PendingItem>,
    selectedIds: Set<String>,
    target: Set<Season>,
): BatchSeasonPreview {
    require(target.isNotEmpty()) { "目标季节至少选一个" }
    val changes = mutableListOf<BatchSeasonChange>()
    val skips = mutableListOf<BatchSeasonSkip>()
    for (item in queue) {
        if (item.id !in selectedIds) continue
        when {
            item.seasonUserEdited() ->
                skips += BatchSeasonSkip(item, BatchSeasonSkipReason.USER_EDITED)
            item.seasons == target ->
                skips += BatchSeasonSkip(item, BatchSeasonSkipReason.ALREADY_TARGET)
            else -> changes += BatchSeasonChange(item, item.seasons, target)
        }
    }
    return BatchSeasonPreview(target = target, changes = changes, skips = skips)
}

/** 季节中文短名，固定春夏秋冬顺序，空集明示未填。 */
fun seasonSetLabel(seasons: Set<Season>): String {
    val ordered = listOf(
        Season.SPRING to "春",
        Season.SUMMER to "夏",
        Season.AUTUMN to "秋",
        Season.WINTER to "冬",
    ).filter { it.first in seasons }.joinToString("") { it.second }
    return ordered.ifEmpty { "未填" }
}
