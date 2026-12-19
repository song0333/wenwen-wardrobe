package com.wenwen.wardrobe.ui.museimport

/**
 * Muse 结果包导入待确认 UI 模型（Issue #221）。
 *
 * 数据接入在 #220，本包只定义界面需要的形状：字段带置信度与来源，
 * 用户改过的字段标 [MuseFieldSource.USER]，批量处理跳过这类字段，
 * 重新导入不覆盖。置信门槛用户 2026-12-19 裁决：0.9 以上收起警告，
 * 0.7 到 0.9 建议核对，0.7 以下置顶请核对。
 */
enum class MuseFieldSource { MUSE, USER }

enum class MuseConfidenceBand { HIGH, CHECK, LOW }

fun confidenceBand(confidence: Float): MuseConfidenceBand {
    val safe = if (confidence.isFinite()) confidence.coerceIn(0f, 1f) else 0f
    return when {
        safe >= 0.9f -> MuseConfidenceBand.HIGH
        safe >= 0.7f -> MuseConfidenceBand.CHECK
        else -> MuseConfidenceBand.LOW
    }
}

/** 季节定版四类，用户裁决四季通用用四选表达，不设第五类。 */
val MUSE_SEASONS = listOf("春", "夏", "秋", "冬")

fun isValidMuseSeasonValue(value: String): Boolean {
    val parts = value.split("/", "、", " ").map { it.trim() }.filter { it.isNotEmpty() }
    return parts.isNotEmpty() && parts.all { it in MUSE_SEASONS } && parts.distinct().size == parts.size
}

data class MuseImportField(
    val key: String,
    val label: String,
    val value: String,
    val confidence: Float,
    val source: MuseFieldSource = MuseFieldSource.MUSE,
    val required: Boolean = false,
) {
    val safeConfidence: Float
        get() = if (confidence.isFinite()) confidence.coerceIn(0f, 1f) else 0f
    val band: MuseConfidenceBand get() = confidenceBand(confidence)
    val invalidSeason: Boolean
        get() = key == "season" && value.isNotBlank() && !isValidMuseSeasonValue(value)
    val missingRequired: Boolean get() = required && value.isBlank()
}

data class MuseImportItem(
    val id: String,
    val name: String,
    val fields: List<MuseImportField>,
    val hasConflict: Boolean = false,
    val selected: Boolean = false,
) {
    val lowConfidenceCount: Int get() = fields.count { it.band != MuseConfidenceBand.HIGH && it.source != MuseFieldSource.USER }
    val checkCount: Int get() = fields.count { it.band == MuseConfidenceBand.CHECK }
    val missingRequiredCount: Int get() = fields.count { it.missingRequired }
    val needsAttention: Boolean
        get() = lowConfidenceCount > 0 || missingRequiredCount > 0 || hasConflict
}

enum class MuseImportFilter(val label: String) {
    ALL("全部"),
    LOW_CONFIDENCE("低置信"),
    MISSING_REQUIRED("缺必填"),
    CONFLICT("冲突"),
}

data class MuseImportCounts(
    val all: Int,
    val lowConfidence: Int,
    val missingRequired: Int,
    val conflict: Int,
)

fun museImportCounts(items: List<MuseImportItem>): MuseImportCounts = MuseImportCounts(
    all = items.size,
    lowConfidence = items.count { it.lowConfidenceCount > 0 },
    missingRequired = items.count { it.missingRequiredCount > 0 },
    conflict = items.count { it.hasConflict },
)

/** 低置信置顶，其余保持导入顺序，排序稳定不跳动。 */
fun filterMuseImportItems(
    items: List<MuseImportItem>,
    filter: MuseImportFilter,
): List<MuseImportItem> {
    val filtered = when (filter) {
        MuseImportFilter.ALL -> items
        MuseImportFilter.LOW_CONFIDENCE -> items.filter { it.lowConfidenceCount > 0 }
        MuseImportFilter.MISSING_REQUIRED -> items.filter { it.missingRequiredCount > 0 }
        MuseImportFilter.CONFLICT -> items.filter { it.hasConflict }
    }
    return filtered.sortedByDescending { it.lowConfidenceCount > 0 }
}

enum class MuseConflictChoice { KEEP_EXISTING, USE_IMPORT, SKIP }

data class MuseBatchPreview(
    val itemCount: Int,
    val fieldCount: Int,
    val skippedUserFieldCount: Int,
)

/** 批量预览：只算会改的件数与字段数，用户改过的字段跳过并单独计数。 */
fun museBatchPreview(
    items: List<MuseImportItem>,
    fieldKeys: Set<String>,
): MuseBatchPreview {
    val selected = items.filter { it.selected }
    var fields = 0
    var skipped = 0
    var touched = 0
    for (item in selected) {
        var itemTouched = false
        for (field in item.fields) {
            if (field.key !in fieldKeys) continue
            if (field.source == MuseFieldSource.USER) skipped++ else {
                fields++
                itemTouched = true
            }
        }
        if (itemTouched) touched++
    }
    return MuseBatchPreview(touched, fields, skipped)
}

/** 批量应用返回新列表与撤销快照，撤销恢复应用前原样。 */
data class MuseBatchResult(
    val items: List<MuseImportItem>,
    val undoSnapshot: List<MuseImportItem>,
)

fun applyMuseBatch(
    items: List<MuseImportItem>,
    fieldKeys: Set<String>,
    newValue: String,
): MuseBatchResult {
    val updated = items.map { item ->
        if (!item.selected) item else item.copy(
            fields = item.fields.map { field ->
                if (field.key in fieldKeys && field.source != MuseFieldSource.USER) {
                    field.copy(value = newValue, source = MuseFieldSource.USER, confidence = 1f)
                } else field
            },
        )
    }
    return MuseBatchResult(updated, items)
}

enum class MuseImportSummaryKind {
    SUCCESS, PARTIAL, ALL_DUPLICATE, EMPTY, CORRUPT, UNSUPPORTED_VERSION,
}

data class MuseImportSummary(
    val kind: MuseImportSummaryKind,
    val importedCount: Int = 0,
    val duplicateCount: Int = 0,
    val failedCount: Int = 0,
) {
    val title: String get() = when (kind) {
        MuseImportSummaryKind.SUCCESS -> "导入完成"
        MuseImportSummaryKind.PARTIAL -> "部分导入成功"
        MuseImportSummaryKind.ALL_DUPLICATE -> "这些衣服已经导入过了"
        MuseImportSummaryKind.EMPTY -> "这个包里没有可导入的衣服"
        MuseImportSummaryKind.CORRUPT -> "这个包已损坏，整包未导入"
        MuseImportSummaryKind.UNSUPPORTED_VERSION -> "这个包的版本暂不支持"
    }
    val detail: String get() = when (kind) {
        MuseImportSummaryKind.SUCCESS -> "共 $importedCount 件，已进待确认，核对后确认入库。"
        MuseImportSummaryKind.PARTIAL ->
            "成功 $importedCount 件，重复 $duplicateCount 件，失败 $failedCount 件。失败的可以单独重试。"
        MuseImportSummaryKind.ALL_DUPLICATE -> "共 $duplicateCount 件重复，没有新增。"
        MuseImportSummaryKind.EMPTY -> "换一个结果包再试。"
        MuseImportSummaryKind.CORRUPT -> "校验没通过，为避免标签对错衣服，整包拒绝，原有衣服不受影响。"
        MuseImportSummaryKind.UNSUPPORTED_VERSION -> "请用新版重新生成结果包再导入。"
    }
}
