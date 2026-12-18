package com.wenwen.wardrobe.domain.unifiedspec

import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.rules.CollectionKind
import com.wenwen.wardrobe.domain.rules.EligibilityRules
import com.wenwen.wardrobe.domain.rules.SavedOutfitRef

/**
 * P1 统一规范纯逻辑（Issue #89 一片）。
 * 依据 docs/FLOW-DESIGN-SPEC.md 通用规则与 P1 清单。
 * 只放与界面无关的判定，页面接线在各自 PR 做，避免五 PR 并行改同一文件。
 * 数值口径未在设计包定死的（风格上限、身高体重范围）做成参数或标待裁决，不冒充定版。
 */

/** 搜索筛选状态。搜索与筛选分开清，互不误伤。 */
data class SearchFilterState(
    val query: String = "",
    val appliedFilters: Set<String> = emptySet(),
    val pendingFilters: Set<String> = emptySet(),
) {
    val isFiltering: Boolean get() = query.isNotBlank() || appliedFilters.isNotEmpty()
}

enum class SearchBackAction { CLEAR_QUERY, EXIT }

object SearchFilterRules {
    /** 查询归一：去首尾空白、内部连续空白压成一个空格，大小写不敏感匹配靠 lowercase。 */
    fun normalizeQuery(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ")

    fun submit(state: SearchFilterState, rawQuery: String): SearchFilterState =
        state.copy(query = normalizeQuery(rawQuery))

    /** 清空搜索只清查询，已应用筛选保留。 */
    fun clearQuery(state: SearchFilterState): SearchFilterState = state.copy(query = "")

    /** 返回行为一致：有查询先清查询，没有才退出页面。 */
    fun backAction(state: SearchFilterState): SearchBackAction =
        if (state.query.isNotBlank()) SearchBackAction.CLEAR_QUERY else SearchBackAction.EXIT

    /** 筛选先进待应用，点应用才生效，明示当前生效的是哪一套。 */
    fun togglePending(state: SearchFilterState, filter: String): SearchFilterState =
        state.copy(
            pendingFilters = if (filter in state.pendingFilters) {
                state.pendingFilters - filter
            } else {
                state.pendingFilters + filter
            },
        )

    fun applyFilters(state: SearchFilterState): SearchFilterState =
        state.copy(appliedFilters = state.pendingFilters)

    /** 重置同时清已应用与待应用，查询保留。 */
    fun resetFilters(state: SearchFilterState): SearchFilterState =
        state.copy(appliedFilters = emptySet(), pendingFilters = emptySet())

    /** 单品是否命中查询：名称、标签、颜色名任一包含即命中，空查询全命中。 */
    fun matches(item: WardrobeItem, query: String): Boolean {
        val q = normalizeQuery(query).lowercase()
        if (q.isEmpty()) return true
        val fields = listOf(item.name, item.colorName ?: "") + item.tags
        return fields.any { it.lowercase().contains(q) }
    }
}

/** 草稿与长列表位置恢复。 */
object DraftPositionRules {
    /**
     * 恢复滚动位置：优先按锚点 id 找新位置（列表增删后不跳错行），
     * 锚点不在了退回保存下标并夹到合法范围；空列表返回 0。
     */
    fun restoreIndex(anchorId: String?, ids: List<String>, savedIndex: Int): Int {
        if (ids.isEmpty()) return 0
        val anchorIndex = anchorId?.let { ids.indexOf(it) } ?: -1
        if (anchorIndex >= 0) return anchorIndex
        return savedIndex.coerceIn(0, ids.lastIndex)
    }

    /** 草稿恢复条件：有内容、未提交、未被用户主动丢弃。编辑页即时生效不存草稿，不走这里。 */
    fun shouldRestoreDraft(hasContent: Boolean, submitted: Boolean, discarded: Boolean): Boolean =
        hasContent && !submitted && !discarded
}

/** 分享出口长文案与失败保留。 */
object ShareCopyRules {
    /**
     * 长文案截断：超过上限保留前段加省略号，总长不超上限。
     * 上限由调用方按版式给，这里不写死产品数值。
     */
    /** 按码点截断，表情等代理对字符不切半。maxChars 按码点计。 */
    fun truncate(copy: String, maxChars: Int): String {
        require(maxChars >= 1) { "文案上限至少 1 字" }
        val trimmed = copy.trim()
        val codePoints = trimmed.codePointCount(0, trimmed.length)
        if (codePoints <= maxChars) return trimmed
        if (maxChars == 1) return "…"
        val end = trimmed.offsetByCodePoints(0, maxChars - 1)
        return trimmed.substring(0, end).trimEnd() + "…"
    }

    /** 生成失败保留原输入，用户改完可直接重试，不清空。 */
    fun onGenerateFailure(originalCopy: String): String = originalCopy
}

enum class StyleTagSource { MANUAL, INFERRED }

data class SelectedStyleTag(val tagId: String, val source: StyleTagSource)

object StyleTagRules {
    /**
     * 风格标签上限与手选/推断区分。上限数值设计包未定死，由调用方传入。
     * 手选优先：已满时新手选挤掉最早的推断标签；全是手选时拒绝并返回原集合。
     * 推断标签已满直接拒绝，绝不挤掉手选。
     */
    fun add(
        selected: List<SelectedStyleTag>,
        tagId: String,
        source: StyleTagSource,
        maxSelected: Int,
    ): List<SelectedStyleTag> {
        require(maxSelected >= 1) { "风格标签上限至少 1" }
        // 输入已超限时先收敛：从尾部先丢推断、再丢手选，结果不超上限。
        val normalized = normalize(selected, maxSelected)
        val existing = normalized.firstOrNull { it.tagId == tagId }
        if (existing != null) {
            // 同标签手选确认推断结果：升级为手选，位置不变。
            return if (existing.source == StyleTagSource.INFERRED && source == StyleTagSource.MANUAL) {
                normalized.map { if (it.tagId == tagId) it.copy(source = StyleTagSource.MANUAL) else it }
            } else {
                normalized
            }
        }
        if (normalized.size < maxSelected) return normalized + SelectedStyleTag(tagId, source)
        if (source == StyleTagSource.INFERRED) return normalized
        val firstInferred = normalized.indexOfFirst { it.source == StyleTagSource.INFERRED }
        if (firstInferred < 0) return normalized
        return normalized.filterIndexed { index, _ -> index != firstInferred } +
            SelectedStyleTag(tagId, source)
    }

    /** 收敛到上限：保留手选优先，超限从尾部先丢推断标签。 */
    fun normalize(selected: List<SelectedStyleTag>, maxSelected: Int): List<SelectedStyleTag> {
        require(maxSelected >= 1) { "风格标签上限至少 1" }
        if (selected.size <= maxSelected) return selected
        val manual = selected.filter { it.source == StyleTagSource.MANUAL }
        val inferred = selected.filter { it.source == StyleTagSource.INFERRED }
        return (manual + inferred).take(maxSelected)
            .sortedBy { selected.indexOf(it) }
    }

    fun remove(selected: List<SelectedStyleTag>, tagId: String): List<SelectedStyleTag> =
        selected.filterNot { it.tagId == tagId }
}

/** 收藏/喜欢失效卡去重与计数同步。收藏与喜欢不合并，各自去重计数。 */
object CollectionSyncRules {
    /** 同一搭配同一来源只留最近一次保存，重复记录不重复计数。 */
    fun dedupe(refs: List<SavedOutfitRef>): List<SavedOutfitRef> =
        refs.groupBy { it.kind to it.outfitId }
            .values
            .map { group -> group.maxBy { it.savedAt } }
            .sortedByDescending { it.savedAt }

    data class CollectionCounts(val total: Int, val usable: Int, val invalid: Int)

    /**
     * 计数先去重再分可用/失效，列表与角标共用这一份结果，不各算各的。
     * 搭配已删、缺件或有不可穿单品算失效卡，明示不静默删除。
     */
    fun counts(
        refs: List<SavedOutfitRef>,
        kind: CollectionKind,
        outfitsById: Map<String, Outfit>,
        itemsById: Map<String, WardrobeItem>,
    ): CollectionCounts {
        val mine = dedupe(refs).filter { it.kind == kind }
        val usable = mine.count { ref ->
            outfitsById[ref.outfitId]?.let { EligibilityRules.isOutfitUsable(it, itemsById) } == true
        }
        return CollectionCounts(total = mine.size, usable = usable, invalid = mine.size - usable)
    }
}

/** 尺码编辑弹层单位校验。只认 cm/kg，写错单位明示，不静默换算。 */
object BodySizeRules {
    // 待裁决：合理范围设计包未定死，不写死门槛；调用方定版后传 range 才拦范围。

    sealed interface ParseResult {
        data class Ok(val value: Double) : ParseResult
        data class Error(val message: String) : ParseResult
    }

    fun parseHeightCm(raw: String, range: ClosedFloatingPointRange<Double>? = null): ParseResult =
        parse(raw, "cm", range, "身高")

    fun parseWeightKg(raw: String, range: ClosedFloatingPointRange<Double>? = null): ParseResult =
        parse(raw, "kg", range, "体重")

    private fun parse(
        raw: String,
        unit: String,
        range: ClosedFloatingPointRange<Double>?,
        label: String,
    ): ParseResult {
        val text = raw.trim().lowercase()
        if (text.isEmpty()) return ParseResult.Error("${label}不能为空")
        val numberPart = text.removeSuffix(unit).trim()
        if (numberPart.any { it.isLetter() }) {
            return ParseResult.Error("${label}只支持 $unit，请检查单位")
        }
        val value = numberPart.toDoubleOrNull()
            ?: return ParseResult.Error("${label}请输入数字")
        if (value <= 0.0) return ParseResult.Error("${label}必须大于 0")
        if (range != null && value !in range) {
            return ParseResult.Error("${label}应在 ${range.start.toInt()} 到 ${range.endInclusive.toInt()} $unit 之间")
        }
        return ParseResult.Ok(value)
    }
}
