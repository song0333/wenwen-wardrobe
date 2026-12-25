package com.wenwen.wardrobe.ui.flowimport

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Closure
import com.wenwen.wardrobe.domain.model.ColorFamily
import com.wenwen.wardrobe.domain.model.GarmentLength
import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.domain.model.markIdentityEdited
import com.wenwen.wardrobe.domain.model.LayerRole
import com.wenwen.wardrobe.domain.model.Lightness
import com.wenwen.wardrobe.domain.model.MaterialLook
import com.wenwen.wardrobe.domain.model.Occasion
import com.wenwen.wardrobe.domain.model.ParamSource
import com.wenwen.wardrobe.domain.model.PhotoKind
import com.wenwen.wardrobe.domain.model.Pattern
import com.wenwen.wardrobe.domain.model.PatternIntensity
import com.wenwen.wardrobe.domain.model.Saturation
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.Silhouette
import com.wenwen.wardrobe.domain.model.SleeveLength
import com.wenwen.wardrobe.domain.model.StyleTag
import com.wenwen.wardrobe.domain.model.Subcategory
import com.wenwen.wardrobe.domain.model.TagParamField
import com.wenwen.wardrobe.domain.model.TemperatureTone
import com.wenwen.wardrobe.domain.model.Texture
import com.wenwen.wardrobe.domain.model.Thickness

/**
 * 16 录入过程 + 17 待确认表单的状态与纯逻辑（Issue #85）。
 *
 * 规则来源 docs/FLOW-DESIGN-SPEC.md 16/17 节与通用规则：
 * 分流口径（Issue #300 登记，用户 2026-12-20 裁决）：识别结果
 * 一律进待确认总览，高置信也不直入库，在总览一键批量确认；
 * 中置信必填必核对，季节等必填缺失留队列。必填最多三项
 * （品类拉框、名称填框、季节胶囊，Issue #144）；
 * 不确定处标出；跳过保留队列；部分失败分列成功与失败，不整批回滚，
 * 只重试失败件；照片复制失败/空间不足不显示已入库；
 * 录入未完成退出存草稿，再进恢复。
 * 数据先模拟，接口形状按真服务预留。本文件不接导航、不碰数据层。
 */

/** 录入来源：连拍、相册导入、拍上身照片。每张上身照只按一件确认，不拆整套。 */
enum class CaptureSource { BURST, ALBUM, WORN_SINGLE }

enum class ShotStatus { RECOGNIZING, READY, FAILED }

/** 已拍一件。confidence 为 0..1，识别中或失败时为 null。 */
data class CapturedShot(
    val id: String,
    val label: String,
    val status: ShotStatus = ShotStatus.RECOGNIZING,
    val confidence: Float? = null,
    val failureReason: String? = null,
    /** 照片三档已复制进应用目录后的内容哈希；为空表示照片还没落盘。 */
    val photoHash: String? = null,
    /** 缩略图档文件路径，16 页缩略图显示真实照片。 */
    val thumbPath: String? = null,
    /** 历史直入库或纠正件对应的衣橱单品 id，只作对账与同 id 更新。 */
    val itemId: String? = null,
    /** 识别预填结果，汇总分流和待确认表单共用同一份。 */
    val recognition: PendingItem? = null,
    /**
     * 原图恢复引用：相机缓存文件或相册来源的 Uri 文本，照片复制进应用
     * 目录拿到哈希之前持久化在草稿里。相机缓存是应用自己的文件，复制
     * 失败后进程重启仍能重试同一张；相册 Uri 授权可能随重启失效，
     * 不是可靠恢复源，失效时明示移除后重新选图。哈希落盘确认或
     * 移除这一件落盘确认后才清理，不留全尺寸副本引用。
     */
    val sourceUri: String? = null,
    /** 质检软提示日常话（Issue #336）：过暗过亮或可能模糊，不阻塞识别，可继续或移除换图。 */
    val qualityWarning: String? = null,
    /** 质检硬拦截失败（Issue #336）：重试同一张必然再失败，只给移除换图，不进重试集合。 */
    val qualityHardFailure: Boolean = false,
    /** 近似图提示（Issue #337）：可能和已有照片同一件，可继续录入或移除这张，不自动合并。 */
    val nearDuplicateWarning: String? = null,
) {
    /** 还没拿到哈希时可凭来源引用重试复制；哈希已有就只凭哈希恢复。 */
    val retrySourceUri: String?
        get() = if (photoHash == null) sourceUri else null

    /**
     * 高置信（不低于 0.90）：必填齐时进总览即可一键批量确认，
     * 不直入库（Issue #300）。识别中、失败不算高置信。
     */
    val isHighConfidence: Boolean
        get() = status == ShotStatus.READY &&
            (confidence ?: 0f) >= FlowImportController.HIGH_CONFIDENCE
}

/**
 * 结束汇总：待确认与失败分列，失败不拖成功件回滚。
 * 高置信件也在待确认列，进总览一键确认，不直入库（Issue #300）。
 */
data class IntakeSummary(
    val pending: List<CapturedShot>,
    val failed: List<CapturedShot>,
) {
    val total: Int get() = pending.size + failed.size
    val hasPartialFailure: Boolean get() = failed.isNotEmpty() && total > failed.size
}

/** 录入草稿：未完成批次退出时保存，再进按原队列和原状态恢复。 */
data class FlowImportDraft(
    val source: CaptureSource,
    val shots: List<CapturedShot>,
)

sealed interface CaptureUiState {
    data object Loading : CaptureUiState

    /** 相机权限被拒：说明用途，改走相册导入，不堵死录入。 */
    data object CameraDenied : CaptureUiState

    data class Error(val message: String) : CaptureUiState

    /** 连拍进行中。shots 为空即空状态，先拍一件。 */
    data class Content(
        val shots: List<CapturedShot>,
        val source: CaptureSource = CaptureSource.BURST,
        val draftRestored: Boolean = false,
    ) : CaptureUiState
}

class FlowImportController(
    initialShots: List<CapturedShot> = emptyList(),
    val source: CaptureSource = CaptureSource.BURST,
) {
    private val _shots = initialShots.toMutableList()
    val shots: List<CapturedShot> get() = _shots.toList()

    val shotCount: Int get() = _shots.size
    val recognizingCount: Int get() = _shots.count { it.status == ShotStatus.RECOGNIZING }
    val failedShots: List<CapturedShot> get() = _shots.filter { it.status == ShotStatus.FAILED }
    val hasFailure: Boolean get() = failedShots.isNotEmpty()

    /** 还有未处理完的件，退出要存草稿；一件没拍不存。 */
    val needsDraftOnExit: Boolean get() = _shots.isNotEmpty()

    /** 点快门或相册选图后入队识别，不打断连拍。 */
    fun capture(shot: CapturedShot) {
        require(_shots.none { it.id == shot.id }) { "同一件不许重复入队" }
        _shots += shot.copy(status = ShotStatus.RECOGNIZING, confidence = null, failureReason = null)
    }

    /** 外部真数据模式同步宿主队列：宿主是真源，页面只镜像显示。 */
    fun syncExternal(shots: List<CapturedShot>) {
        _shots.clear()
        _shots += shots
    }

    fun recognitionSucceeded(id: String, confidence: Float) {
        require(confidence in 0f..1f) { "置信度必须在 0..1" }
        replace(id) { it.copy(status = ShotStatus.READY, confidence = confidence, failureReason = null) }
    }

    /** 识别失败、照片复制失败、空间不足都走这里，绝不显示已入库。 */
    fun recognitionFailed(id: String, reason: String) {
        replace(id) {
            it.copy(status = ShotStatus.FAILED, confidence = null, failureReason = reason)
        }
    }

    /** 缩略图移除。返回是否真的移除了。 */
    fun removeShot(id: String): Boolean = _shots.removeAll { it.id == id }

    /** 只重试失败件，成功件和原选择不动。返回重试件数。 */
    fun retryFailed(): Int {
        var retried = 0
        for (i in _shots.indices) {
            // 质检硬拦截件不重试（Issue #336）：同一张必然再失败，只移除换图。
            if (_shots[i].status == ShotStatus.FAILED && !_shots[i].qualityHardFailure) {
                _shots[i] = _shots[i].copy(status = ShotStatus.RECOGNIZING, failureReason = null)
                retried++
            }
        }
        return retried
    }

    /**
     * 拍完了进汇总：识别完成与识别中的一律进待确认总览，
     * 高置信也不直入库（Issue #300），失败单列。
     * 识别中不假装完成，先进待确认队列等结果，不丢件。
     */
    fun finish(): IntakeSummary = IntakeSummary(
        pending = _shots.filter { it.status != ShotStatus.FAILED },
        failed = failedShots,
    )

    fun toDraft(): FlowImportDraft = FlowImportDraft(source = source, shots = shots)

    private fun replace(id: String, transform: (CapturedShot) -> CapturedShot) {
        val index = _shots.indexOfFirst { it.id == id }
        if (index >= 0) _shots[index] = transform(_shots[index])
    }

    companion object {
        /** 高置信门槛。设计图 82% 进待确认，门槛取 90%。 */
        const val HIGH_CONFIDENCE = 0.90f

        fun fromDraft(draft: FlowImportDraft): FlowImportController =
            FlowImportController(initialShots = draft.shots, source = draft.source)
    }
}

/** 待确认一件的一张角度图（Issue #271）。恰好一张封面，photoHash 是封面缓存。 */
data class PendingPhoto(
    val hash: String,
    val sortOrder: Int = 0,
    val isCover: Boolean = false,
    val caption: String? = null,
    val kind: PhotoKind = PhotoKind.UNKNOWN,
)

/** 待确认必填字段，固定三项封顶（Issue #144），不许再加必填。品类行含子品类。 */
enum class PendingField { CATEGORY, NAME, SEASON }

/**
 * 自动预填层字段（Issue #296 三层参数）：请核对徽标只计必填层加
 * 这一层，折叠高级层拿不准不进徽标、不拦批量确认。
 */
val PREFILL_REVIEW_FIELDS: Set<String> = setOf(
    TagParamField.COLOR_FAMILY,
    TagParamField.PATTERN,
    TagParamField.SILHOUETTE,
    TagParamField.LENGTH,
    TagParamField.SLEEVE_LENGTH,
    TagParamField.BOTTOM_SHAPE,
    TagParamField.SHOE_SHAPE,
    TagParamField.BAG_SHAPE,
    TagParamField.STYLE_TAGS,
    TagParamField.WARMTH,
    TagParamField.OCCASIONS,
)

/** 预填层字段当前有没有预填值；低置信清掉的值不进徽标。 */
fun ItemTagParams.hasPrefilledValue(field: String): Boolean = when (field) {
    TagParamField.COLOR_FAMILY -> colorFamily != null
    TagParamField.PATTERN -> pattern != null
    TagParamField.SILHOUETTE -> silhouette != null
    TagParamField.LENGTH -> length != null
    TagParamField.SLEEVE_LENGTH -> sleeveLength != null
    TagParamField.BOTTOM_SHAPE -> bottomShape != null
    TagParamField.SHOE_SHAPE -> shoeShape != null
    TagParamField.BAG_SHAPE -> bagShape != null
    TagParamField.STYLE_TAGS -> styleTags.isNotEmpty()
    TagParamField.WARMTH -> warmth != null
    TagParamField.OCCASIONS -> occasions.isNotEmpty()
    else -> false
}

/**
 * 待确认一件。category/seasons 是当前表单选择，
 * uncertainFields 是 AI 拿不准、界面要标出的字段，用户改过后清除标记。
 */
data class PendingItem(
    val id: String,
    val name: String,
    val aiLine: String,
    val confidencePercent: Int,
    val categoryLabel: String,
    val category: Category? = null,
    val seasons: Set<Season> = emptySet(),
    val uncertainFields: Set<PendingField> = emptySet(),
    /** 照片三档内容哈希，确认入库时写进单品；为空不许入库。 */
    val photoHash: String? = null,
    /** 列表图档文件路径，17 页显示真实照片。 */
    val photoPath: String? = null,
    /** 低置信度进待确认的原因，界面明示，不只标颜色。 */
    val lowConfidenceReason: String? = null,
    /** 模拟识别结果带演示标签，真 AI 接线后为 false。 */
    val isDemoRecognition: Boolean = false,
    /** 纠正已入库件时对应的单品 id，确认时同 id 更新。 */
    val itemId: String? = null,
    val colorName: String? = null,
    val colorHex: String? = null,
    /** 可选标签，不进必填校验，最多 3 个。 */
    val tags: List<String> = emptyList(),
    /** 结构化标签参数（Issue #144），自动标签胶囊与更多参数共用。 */
    val tagParams: ItemTagParams? = null,
    /** 全部角度图按 sortOrder 排序（Issue #271）。旧队列与单图录入为空，photoHash 即封面。 */
    val photos: List<PendingPhoto> = emptyList(),
    /** 封面选择来源（Issue #271）：朋友改过记 USER，重导与旧快照不许覆盖。 */
    val coverSource: ParamSource? = null,
    /** 封面选择时间（Issue #271）：两份 USER 快照以较新者为准，旧快照不覆盖新选择。 */
    val coverEditedAt: Long = 0L,
    /**
     * 克隆来源单品 id（Issue #339）：详情「复制一件」进草稿时记原品，
     * 只用来区分有意同照片克隆与重复录入冲突，不作确认目标；
     * 确认入库仍按新件派生独立 id，绝不写回原品。普通录入为空。
     */
    val cloneOfItemId: String? = null,
    /** 备注（Issue #339 克隆承载）：确认入库写回单品，普通录入为空。 */
    val note: String? = null,
    /**
     * 抠图哈希（Issue #339 克隆承载）：照片不变时随克隆带入，
     * 换封面照片时清空，避免抠图与新照片不匹配。
     */
    val cutoutHash: String? = null,
) {
    /** 封面图。photos 为空时由 photoHash 兜底成单图。 */
    val coverPhoto: PendingPhoto?
        get() = photos.firstOrNull { it.isCover }
            ?: photoHash?.let { PendingPhoto(hash = it, isCover = true) }

    val photoCount: Int get() = maxOf(photos.size, if (photoHash != null) 1 else 0)

    /**
     * 中置信必填还没明确核对的字段（Issue #296 裁决）：必填三项
     * 品类（含子品类）/名称/季节预填了但标着请核对、朋友还没改过
     * 也没点接受原值。值缺失的算缺必填，不算未核对，季节缺失
     * 暂不确定就留队列逐件补。来源已记 USER 的视为已核对，
     * 旧记录标记没清干净也不误拦。
     */
    val unverifiedRequiredFields: List<PendingField>
        get() {
            val params = tagParams
            fun userEdited(key: String) = params?.isUserEdited(key) == true
            fun flagged(field: PendingField, key: String) =
                field in uncertainFields || key in (params?.uncertainFields ?: emptySet())
            return buildList {
                val subcategoryUnverified = params?.subcategory != null &&
                    TagParamField.SUBCATEGORY in (params.uncertainFields) &&
                    !userEdited(TagParamField.SUBCATEGORY)
                if (category != null &&
                    ((flagged(PendingField.CATEGORY, TagParamField.CATEGORY) &&
                        !userEdited(TagParamField.CATEGORY)) ||
                        subcategoryUnverified)
                ) {
                    add(PendingField.CATEGORY)
                }
                if (name.isNotBlank() && !userEdited(TagParamField.NAME) &&
                    flagged(PendingField.NAME, TagParamField.NAME)
                ) {
                    add(PendingField.NAME)
                }
                if (seasons.isNotEmpty() && !userEdited(TagParamField.SEASONS) &&
                    flagged(PendingField.SEASON, TagParamField.SEASONS)
                ) {
                    add(PendingField.SEASON)
                }
            }
        }

    /**
     * 请核对徽标计数（Issue #297）：只计必填层与自动预填层里
     * 已预填、还没核对的字段，折叠高级层拿不准不进徽标，
     * 缺必填由缺必填徽标单报不重复计。子品类与品类分开计，
     * 身份层在参数里的重复标记不双计。
     */
    val reviewBadgeCount: Int
        get() {
            val params = tagParams ?: return unverifiedRequiredFields.size
            var count = unverifiedRequiredFields.size
            if (params.subcategory != null &&
                TagParamField.SUBCATEGORY in params.uncertainFields &&
                !params.isUserEdited(TagParamField.SUBCATEGORY) &&
                PendingField.CATEGORY in unverifiedRequiredFields
            ) {
                // 品类行含子品类：大品类与子品类都拿不准时是两项，
                // 只有子品类拿不准时 unverified 已计品类行一项，不双计。
                val categoryFlagged = (PendingField.CATEGORY in uncertainFields ||
                    TagParamField.CATEGORY in params.uncertainFields) &&
                    !params.isUserEdited(TagParamField.CATEGORY)
                if (categoryFlagged) count++
            }
            count += PREFILL_REVIEW_FIELDS.count { field ->
                field in params.uncertainFields &&
                    !params.isUserEdited(field) &&
                    params.hasPrefilledValue(field)
            }
            return count
        }

    /**
     * 低把握：必填或预填层还有拿不准的没核对。朋友改过或接受
     * 原值后标记清除，这件就退出低把握筛选，不看置信百分比
     * （Issue #234 去百分比，#297 徽标口径）。
     */
    val lowConfidenceCount: Int get() = reviewBadgeCount

    val isLowConfidence: Boolean get() = lowConfidenceCount > 0

    /**
     * 批量确认 ready gate（Issue #296）：必填三项齐，且中置信
     * 必填都已明确核对（改过或接受原值）。预填层与高级层
     * 拿不准可跳过，不拦批量；缺必填与未核对必填跳过留队列。
     */
    val isReadyForBatch: Boolean
        get() = canConfirm && unverifiedRequiredFields.isEmpty()

    /** 总览行速览（Issue #297）：季节、色系、风格一眼看清，没填的不编。 */
    val overviewGlance: String
        get() {
            val seasonLabel = listOf(
                Season.SPRING to "春", Season.SUMMER to "夏",
                Season.AUTUMN to "秋", Season.WINTER to "冬",
            ).filter { it.first in seasons }.joinToString("") { it.second }
            val parts = buildList {
                add(if (seasonLabel.isEmpty()) "季节待定" else seasonLabel)
                tagParams?.colorFamily?.label?.let { add(it) }
                val styles = tagParams?.styleTags.orEmpty().take(2)
                    .joinToString("/") { it.label }
                if (styles.isNotEmpty()) add(styles)
            }
            return parts.joinToString(" · ")
        }

    /** 必填三项齐了才许确认入库：品类、名称、季节。参数可跳过，不进校验。 */
    val canConfirm: Boolean
        get() = category != null && name.isNotBlank() && seasons.isNotEmpty()

    val missingFields: List<PendingField>
        get() = buildList {
            if (category == null) add(PendingField.CATEGORY)
            if (name.isBlank()) add(PendingField.NAME)
            if (seasons.isEmpty()) add(PendingField.SEASON)
        }
}

/**
 * 换封面照片（重拍、相册替换、裁剪旋转共用同一口径，Issue #338）：
 * 只换照片字段，已填品类、名称、季节和标签原样保留。照片组封面行
 * 同步新哈希，与新哈希重复的非封面行滤掉；封面来源记朋友修改并
 * 更新时间，队列合并时新封面胜出；抠图与参数照片哈希同步新图，
 * 不带旧图信息入库。确认前只是草稿更新，不新增单品。
 */
fun PendingItem.withCoverPhoto(
    newHash: String,
    newPhotoPath: String?,
    editedAt: Long,
): PendingItem = copy(
    photoHash = newHash,
    photoPath = newPhotoPath,
    photos = photos.map { photo ->
        if (photo.isCover) photo.copy(hash = newHash) else photo
    }.filter { it.isCover || it.hash != newHash },
    coverSource = ParamSource.USER,
    coverEditedAt = editedAt,
    cutoutHash = null,
    tagParams = tagParams?.copy(photoHash = newHash),
)

/**
 * 裁剪旋转宿主处理结果（Issue #338）：成功给新封面哈希与列表图路径；
 * 恒等变换（整图不旋转）[unchanged] 为真，哈希仍是原图，不生成新照片。
 * 失败宿主回调 null，表单原图和已填选择保留。
 */
data class CropRotateResult(
    val newHash: String,
    val photoPath: String?,
    val unchanged: Boolean = false,
)

sealed interface PendingUiState {
    data object Loading : PendingUiState

    /** 队列空：没有待确认的件。 */
    data object Empty : PendingUiState

    /** 读取失败。已填的选择保留在控制器里，界面只提示重试。 */
    data class Error(val message: String) : PendingUiState

    data class Content(val items: List<PendingItem>) : PendingUiState
}

/** 待确认总览筛选（Issue #234）：全部、低把握、缺必填、冲突，可重叠计数。 */
enum class PendingFilter { ALL, LOW_CONFIDENCE, MISSING_REQUIRED, CONFLICT }

data class PendingCounts(
    val all: Int,
    val lowConfidence: Int,
    val missingRequired: Int,
    val conflict: Int,
)

/**
 * 冲突派生口径：同一张照片（内容哈希相同）在队列里出现两次以上，
 * 可能重复录了同一件。不存布尔标记，删掉重复件后自动消除。
 */
fun pendingConflictIds(items: List<PendingItem>): Set<String> {
    val conflicts = mutableSetOf<String>()
    items.filter { it.photoHash != null }
        .groupBy { it.photoHash }
        .values
        .filter { it.size > 1 }
        .forEach { group ->
            // 同一件复制出的多份草稿（Issue #339）有意共用原照片，
            // 不算重复录入冲突；混入普通录入或不同来源仍按冲突提示。
            val sameCloneSource = group.all { it.cloneOfItemId != null } &&
                group.map { it.cloneOfItemId }.distinct().size == 1
            if (!sameCloneSource) conflicts += group.map { it.id }
        }
    return conflicts
}

fun pendingCounts(items: List<PendingItem>): PendingCounts {
    val conflicts = pendingConflictIds(items)
    return PendingCounts(
        all = items.size,
        lowConfidence = items.count { it.isLowConfidence },
        missingRequired = items.count { it.missingFields.isNotEmpty() },
        conflict = conflicts.size,
    )
}

/**
 * 总览顺序：缺必填置顶，其次低把握，其余保持队列顺序，排序稳定不跳动。
 * 筛选只决定显示哪些件，顺序口径四种筛选一致。
 */
fun filterPendingItems(
    items: List<PendingItem>,
    filter: PendingFilter,
): List<PendingItem> {
    val conflicts = pendingConflictIds(items)
    val filtered = when (filter) {
        PendingFilter.ALL -> items
        PendingFilter.LOW_CONFIDENCE -> items.filter { it.isLowConfidence }
        PendingFilter.MISSING_REQUIRED -> items.filter { it.missingFields.isNotEmpty() }
        PendingFilter.CONFLICT -> items.filter { it.id in conflicts }
    }
    return filtered.sortedWith(
        compareByDescending<PendingItem> { it.missingFields.isNotEmpty() }
            .thenByDescending { it.isLowConfidence },
    )
}

/** 删除撤销快照：原相邻件 id 定位，期间队列变化也不插错位。 */
data class DeletedPending(
    val item: PendingItem,
    val index: Int,
    val previousId: String?,
    val nextId: String?,
)

/** 批量确认预告（Issue #297）：底部主按钮明示可直接入库 N 件、跳过 M 件。 */
data class BatchConfirmPreview(
    val readyCount: Int,
    val skipCount: Int,
    val missingCount: Int,
    val unverifiedCount: Int,
) {
    val totalCount: Int get() = readyCount + skipCount
}

/**
 * 批量确认结果（Issue #565）：四类件数常驻明示，不只闪一条浮层。
 * 已入库、跳过缺必填、跳过待核对、入库失败分开报，零也写明，
 * 免得跳过件留在队列时看似重复确认。门槛不变，只收 ready 件。
 */
data class BatchConfirmResult(
    val confirmedCount: Int,
    val skippedMissingCount: Int,
    val skippedUnverifiedCount: Int,
    val failedCount: Int,
) {
    val skippedCount: Int get() = skippedMissingCount + skippedUnverifiedCount

    /** 还留在队列、需要逐件处理的件数：跳过件加入库失败件。 */
    val remainingCheckCount: Int get() = skippedCount + failedCount

    fun summaryText(): String =
        "已入库 $confirmedCount 件，跳过缺必填 $skippedMissingCount 件、" +
            "待核对 $skippedUnverifiedCount 件，失败 $failedCount 件"

    /**
     * 顶部浮层文案：失败为零时不写失败段，免得「失败 0 件」被
     * 浮层误判成错误通知堵住后续提示；常驻结果仍四类齐全。
     */
    fun noticeText(): String =
        if (failedCount == 0) {
            "已入库 $confirmedCount 件，跳过缺必填 $skippedMissingCount 件、" +
                "待核对 $skippedUnverifiedCount 件"
        } else {
            summaryText()
        }
}

/** 批量确认撤销快照（Issue #239）：确认前的位置，整批撤销时插回原处。 */
data class ConfirmedPending(
    val item: PendingItem,
    val index: Int,
    val previousId: String?,
    val nextId: String?,
)

class PendingConfirmController(initialItems: List<PendingItem> = emptyList()) {
    private val _queue = initialItems.toMutableList()
    private val _confirmed = mutableListOf<PendingItem>()
    private var selectedId: String? = initialItems.firstOrNull()?.id
    private var deletedCount = 0

    val queue: List<PendingItem> get() = _queue.toList()
    val confirmed: List<PendingItem> get() = _confirmed.toList()

    /** 当前件是总览点选的那件，没选或已出队时回队首。 */
    val current: PendingItem?
        get() = _queue.firstOrNull { it.id == selectedId } ?: _queue.firstOrNull()
    val remaining: Int get() = _queue.size

    /** 本次会话成功删除件数，撤销后减回，完成汇总用。 */
    val sessionDeletedCount: Int get() = deletedCount

    fun select(id: String): Boolean {
        if (_queue.none { it.id == id }) return false
        selectedId = id
        return true
    }

    /**
     * 按给定浏览顺序上一件、下一件（总览筛选后的顺序）。
     * 当前件不在顺序里时从头选，不越界循环。
     */
    fun moveIn(orderIds: List<String>, delta: Int): Boolean {
        val visible = orderIds.filter { id -> _queue.any { it.id == id } }
        if (visible.isEmpty()) return false
        val index = visible.indexOf(current?.id)
        val next = when {
            index < 0 -> 0
            else -> (index + delta).coerceIn(0, visible.lastIndex)
        }
        if (visible[next] == current?.id) return false
        selectedId = visible[next]
        return true
    }

    /** 删除单件，返回撤销快照；删后选中浏览顺序里的下一件，没有选上一件。 */
    fun deleteById(id: String, orderIds: List<String>): DeletedPending? {
        val index = _queue.indexOfFirst { it.id == id }
        if (index < 0) return null
        val visible = orderIds.filter { oid -> _queue.any { it.id == oid } }
        val visibleIndex = visible.indexOf(id)
        val removed = _queue.removeAt(index)
        deletedCount++
        selectedId = when {
            _queue.isEmpty() -> null
            visibleIndex >= 0 && visibleIndex < visible.lastIndex ->
                visible[visibleIndex + 1]
            visibleIndex > 0 -> visible[visibleIndex - 1]
            else -> _queue[minOf(index, _queue.lastIndex)].id
        }
        return DeletedPending(
            item = removed,
            index = index,
            previousId = _queue.getOrNull(index - 1)?.id,
            nextId = _queue.getOrNull(index)?.id,
        )
    }

    /** 撤销删除：插回原相邻件之间，相邻件已出队时按原位置钳制插入。 */
    fun undoDelete(deleted: DeletedPending): Boolean {
        if (!insertAtSnapshot(deleted.item, deleted.index, deleted.previousId, deleted.nextId)) {
            return false
        }
        if (deletedCount > 0) deletedCount--
        return true
    }

    /** 按快照位置插回队列；已在队列返回 false，不重复插（撤销幂等）。 */
    private fun insertAtSnapshot(
        item: PendingItem,
        index: Int,
        previousId: String?,
        nextId: String?,
    ): Boolean {
        if (_queue.any { it.id == item.id }) return false
        val afterPrevious = previousId?.let { pid ->
            _queue.indexOfFirst { it.id == pid }
        }?.takeIf { it >= 0 }?.plus(1)
        val beforeNext = nextId?.let { nid ->
            _queue.indexOfFirst { it.id == nid }
        }?.takeIf { it >= 0 }
        val insertAt = afterPrevious ?: beforeNext ?: index.coerceIn(0, _queue.size)
        _queue.add(insertAt, item)
        selectedId = item.id
        return true
    }

    fun updateCategory(category: Category, label: String) = updateCurrent {
        it.copy(
            category = category,
            categoryLabel = label,
            tagParams = it.tagParams.markIdentityEdited(
                TagParamField.CATEGORY, System.currentTimeMillis(),
            ),
            uncertainFields = it.uncertainFields - PendingField.CATEGORY,
        )
    }

    /**
     * 接受原值（Issue #296）：中置信必填核对无误、不改值，明确
     * 记已核对。复用现有存储不加字段：清不确定标记、来源记
     * USER，队列落盘与参数 JSON 本来就存这两处，重启与重导
     * 都不回退，不需要 Room 迁移。品类行含子品类，一并核对。
     * 字段不在未核对名单（已核对、缺值、高置信）返回 false。
     */
    fun acceptRequiredField(
        field: PendingField,
        editedAt: Long = System.currentTimeMillis(),
    ): Boolean {
        val item = current ?: return false
        if (field !in item.unverifiedRequiredFields) return false
        val key = when (field) {
            PendingField.CATEGORY -> TagParamField.CATEGORY
            PendingField.NAME -> TagParamField.NAME
            PendingField.SEASON -> TagParamField.SEASONS
        }
        updateCurrent {
            var params = it.tagParams.markIdentityEdited(key, editedAt)
            if (field == PendingField.CATEGORY &&
                TagParamField.SUBCATEGORY in params.uncertainFields
            ) {
                params = params.withUserEdit(TagParamField.SUBCATEGORY, editedAt) { p -> p }
            }
            it.copy(
                tagParams = params,
                uncertainFields = it.uncertainFields - field,
            )
        }
        return true
    }

    /** 品类拉框选定：大品类加可选子品类，子品类来源记朋友修改。 */
    fun updateCategoryAndSubcategory(
        category: Category,
        label: String,
        subcategory: Subcategory?,
        editedAt: Long,
    ) = updateCurrent { item ->
        val params = (item.tagParams ?: ItemTagParams()).withUserEdit(
            TagParamField.SUBCATEGORY, editedAt,
        ) { it.copy(subcategory = subcategory) }
            .withIdentityEdit(TagParamField.CATEGORY, editedAt)
        item.copy(
            category = category,
            categoryLabel = label,
            tagParams = params,
            uncertainFields = item.uncertainFields - PendingField.CATEGORY,
        )
    }

    /** 名称填框修改。清空保留空名，确认按钮按必填拦住并就近提示。 */
    fun updateName(name: String) = updateCurrent {
        it.copy(
            name = name.take(30),
            tagParams = it.tagParams.markIdentityEdited(
                TagParamField.NAME, System.currentTimeMillis(),
            ),
            uncertainFields = it.uncertainFields - PendingField.NAME,
        )
    }

    /** 自动标签胶囊或更多参数改一项，来源记朋友修改。 */
    fun updateTagParams(params: ItemTagParams) = updateCurrent {
        it.copy(tagParams = params)
    }

    /**
     * 待确认里点选角度图设封面（Issue #271）：封面标记、photoHash 缓存
     * 与 USER 来源同改，落盘后重导同包不覆盖朋友的选择。
     * 哈希不在本件照片组里返回 false，不猜。
     */
    fun setCoverPhoto(hash: String, editedAt: Long = System.currentTimeMillis()): Boolean {
        val item = current ?: return false
        if (item.photos.none { it.hash == hash }) return false
        updateCurrent {
            it.copy(
                photos = it.photos.map { photo ->
                    photo.copy(isCover = photo.hash == hash)
                },
                photoHash = hash,
                coverSource = ParamSource.USER,
                coverEditedAt = editedAt,
                // 换封面后原抠图与新封面不匹配（Issue #339），清空不带错图入库。
                cutoutHash = if (hash == it.photoHash) it.cutoutHash else null,
            )
        }
        return true
    }

    /**
     * 裁剪旋转成功后把新照片写回草稿（Issue #338）：按 id 找队列当前件，
     * 只更新封面字段，期间改过的品类、名称、季节不丢。件已出队、或
     * 封面已不是编辑器打开时的源图（重拍或另一轮裁剪先完成）时返回
     * false，旧回调不覆盖新状态。失败路径不调用本函数，原图保留。
     */
    fun replaceCoverPhoto(
        itemId: String,
        expectedSourceHash: String,
        newHash: String,
        newPhotoPath: String?,
        editedAt: Long = System.currentTimeMillis(),
    ): Boolean {
        val index = _queue.indexOfFirst { it.id == itemId }
        if (index < 0) return false
        if (_queue[index].photoHash != expectedSourceHash) return false
        // 时间戳单调递增：与上一次换封面同毫秒时队列合并也不会把新封面判旧。
        val monotonicEditedAt = maxOf(editedAt, _queue[index].coverEditedAt + 1)
        _queue[index] =
            _queue[index].withCoverPhoto(newHash, newPhotoPath, monotonicEditedAt)
        return true
    }

    /** 季节多选切换。改过季节就清掉季节的不确定标记。 */
    fun toggleSeason(season: Season) = updateCurrent {
        val next = if (season in it.seasons) it.seasons - season else it.seasons + season
        it.copy(
            seasons = next,
            tagParams = it.tagParams.markIdentityEdited(
                TagParamField.SEASONS, System.currentTimeMillis(),
            ),
            uncertainFields = it.uncertainFields - PendingField.SEASON,
        )
    }

    /**
     * 确认入库，下一件。必填没齐返回 false，当前件留在队列，
     * 确认前不参与推荐和洗牌。
     */
    /** 按提交件 id 出队：确认期间队列顺序变化也不能移除另一件。 */
    fun confirmById(id: String): Boolean {
        val index = _queue.indexOfFirst { it.id == id }
        if (index < 0) return false
        _confirmed += _queue.removeAt(index)
        if (selectedId == id) {
            selectedId = _queue.getOrNull(minOf(index, _queue.lastIndex))?.id
        }
        return true
    }

    /**
     * 批量确认只收 ready 件（Issue #296 ready gate）：必填齐且
     * 中置信必填已明确核对。缺必填、未核对必填跳过留在队列。
     */
    fun batchConfirmable(ids: Set<String>): List<PendingItem> =
        _queue.filter { it.id in ids && it.isReadyForBatch }

    /** 批量确认预告：确认 N 件、跳过 M 件，跳过分缺必填与待核对。 */
    fun batchPreview(ids: Set<String>? = null): BatchConfirmPreview {
        val scope = if (ids == null) _queue else _queue.filter { it.id in ids }
        val ready = scope.count { it.isReadyForBatch }
        val missing = scope.count { it.missingFields.isNotEmpty() }
        return BatchConfirmPreview(
            readyCount = ready,
            skipCount = scope.size - ready,
            missingCount = missing,
            unverifiedCount = scope.size - ready - missing,
        )
    }

    /**
     * 批量确认跳过件 id（Issue #565）：范围内没过 ready gate 的件，
     * 按队列顺序返回，「先核对这 N 件」从第一件逐件处理。
     * ids 为空集时范围为空；为 null 时看全队列。
     */
    fun batchSkippedIds(ids: Set<String>? = null): List<String> =
        _queue.filter { (ids == null || it.id in ids) && !it.isReadyForBatch }
            .map { it.id }

    /** 批量删除：按队列顺序逐件删，返回撤销快照组；不存在的 id 忽略。 */
    fun batchDelete(ids: Set<String>): List<DeletedPending> {
        val order = _queue.map { it.id }
        return order.filter { it in ids }.mapNotNull { deleteById(it, order) }
    }

    /** 撤销批量删除：逆序恢复到原相邻位置，已在队列的件不重复插。 */
    fun undoBatchDelete(deleted: List<DeletedPending>): Int =
        deleted.asReversed().count { undoDelete(it) }

    /** 批量确认前拍位置快照，只收 ready 件（#239 整批撤销，#296 gate）。 */
    fun batchConfirmSnapshots(ids: Set<String>): List<ConfirmedPending> =
        _queue.withIndex()
            .filter { (_, item) -> item.id in ids && item.isReadyForBatch }
            .map { (index, item) ->
                ConfirmedPending(
                    item = item,
                    index = index,
                    previousId = _queue.getOrNull(index - 1)?.id,
                    nextId = _queue.getOrNull(index + 1)?.id,
                )
            }

    /**
     * 整批撤销确认：把已入库件插回原位置并移出已确认名单。
     * 已在队列的件不重复插（重复撤销幂等），返回实际恢复件数。
     */
    fun restoreConfirmedBatch(snapshots: List<ConfirmedPending>): Int =
        snapshots.asReversed().count { snapshot ->
            val restored = insertAtSnapshot(
                snapshot.item, snapshot.index, snapshot.previousId, snapshot.nextId,
            )
            if (restored) _confirmed.removeAll { it.id == snapshot.item.id }
            restored
        }

    fun confirmCurrent(): Boolean {
        val item = current ?: return false
        if (!item.canConfirm) return false
        return confirmById(item.id)
    }

    /** 跳过这件，稍后再确认：移到队尾保留，不入库、不丢失。 */
    fun skipCurrent(): Boolean {
        val item = current ?: return false
        if (_queue.size <= 1) return false
        _queue.removeAll { it.id == item.id }
        _queue += item
        selectedId = _queue.firstOrNull()?.id
        return true
    }

    /**
     * 纠正已入库件：放回队首重新确认，确认时同 id 更新。
     * 分流不再直入库（Issue #300），本入口只服务纠正通道。
     */
    fun requeueForCorrection(item: PendingItem) {
        _confirmed.removeAll { it.id == item.id }
        _queue.removeAll { it.id == item.id }
        _queue.add(0, item)
        selectedId = item.id
    }

    private fun updateCurrent(transform: (PendingItem) -> PendingItem) {
        val item = current ?: return
        val index = _queue.indexOfFirst { it.id == item.id }
        if (index >= 0) _queue[index] = transform(_queue[index])
    }
}

/** 设计图 16 演示数据：已拍 3 件，识别中 1 件。 */
val demoCaptureState = CaptureUiState.Content(
    shots = listOf(
        CapturedShot(id = "shot-1", label = "第1件", status = ShotStatus.READY, confidence = 0.96f),
        CapturedShot(id = "shot-2", label = "第2件", status = ShotStatus.READY, confidence = 0.82f),
        CapturedShot(id = "shot-3", label = "第3件", status = ShotStatus.RECOGNIZING),
    ),
)

/** 质检软提示演示数据（Issue #336）：第2件过暗提示，可继续或移除换图。 */
val demoCaptureQualityWarningState = CaptureUiState.Content(
    shots = listOf(
        CapturedShot(id = "shot-1", label = "第1件", status = ShotStatus.READY, confidence = 0.96f),
        CapturedShot(
            id = "shot-2", label = "第2件", status = ShotStatus.READY, confidence = 0.82f,
            qualityWarning = "这张照片有点暗，可能看不清颜色和细节，可以继续，也可以换一张亮一点的",
        ),
        CapturedShot(id = "shot-3", label = "第3件", status = ShotStatus.RECOGNIZING),
    ),
)

/** 近似图提示演示数据（Issue #337）：第2件可能和已有同一件，可继续或移除。 */
val demoCaptureNearDuplicateState = CaptureUiState.Content(
    shots = listOf(
        CapturedShot(id = "shot-1", label = "第1件", status = ShotStatus.READY, confidence = 0.96f),
        CapturedShot(
            id = "shot-2", label = "第2件", status = ShotStatus.READY, confidence = 0.82f,
            nearDuplicateWarning =
                "可能和衣橱里的「羊绒大衣」是同一件，继续录入会新建一件，不会覆盖它",
        ),
        CapturedShot(id = "shot-3", label = "第3件", status = ShotStatus.RECOGNIZING),
    ),
)

/** 设计图 17 演示数据：米白针织开衫，置信度 82%，还剩 3 件，季节不确定。 */
val demoPendingState = PendingUiState.Content(
    items = listOf(
        PendingItem(
            id = "pending-1",
            name = "米白针织开衫",
            aiLine = "米白针织开衫，适合春秋",
            confidencePercent = 82,
            categoryLabel = "上衣 · 针织衫",
            category = Category.TOP,
            seasons = setOf(Season.SPRING, Season.AUTUMN),
            uncertainFields = setOf(PendingField.SEASON),
            colorName = "米白",
            colorHex = "#E8DFD2",
            tagParams = demoPendingParams(),
        ),
        PendingItem(
            id = "pending-2",
            name = "黑色直筒裤",
            aiLine = "黑色直筒裤，四季都行",
            confidencePercent = 78,
            categoryLabel = "下装 · 长裤",
            category = Category.BOTTOM,
            seasons = setOf(Season.SPRING, Season.AUTUMN),
            uncertainFields = setOf(PendingField.CATEGORY),
        ),
        PendingItem(
            id = "pending-3",
            name = "碎花连衣裙",
            aiLine = "碎花连衣裙，适合夏季",
            confidencePercent = 85,
            categoryLabel = "连衣裙",
            category = Category.DRESS,
            seasons = setOf(Season.SUMMER),
        ),
    ),
)


/** 设计图 17 演示参数：自动标签胶囊与更多参数折叠的展示数据。 */
fun demoPendingParams(): ItemTagParams = ItemTagParams(
    subcategory = Subcategory.CARDIGAN,
    colorFamily = ColorFamily.BEIGE_BROWN,
    lightness = Lightness.LIGHT,
    temperature = TemperatureTone.WARM,
    saturation = Saturation.LOW,
    pattern = Pattern.SOLID,
    patternIntensity = PatternIntensity.NONE,
    silhouette = Silhouette.FITTED,
    length = GarmentLength.REGULAR,
    sleeveLength = SleeveLength.LONG_SLEEVE,
    closure = Closure.OPEN_FRONT,
    materialLook = MaterialLook.KNIT,
    texture = listOf(
        Texture.SOFT,
        Texture.MATTE,
    ),
    thickness = Thickness.MEDIUM,
    warmth = 2,
    styleTags = listOf(
        StyleTag.GENTLE,
        StyleTag.CASUAL,
    ),
    occasions = listOf(
        Occasion.DAILY,
        Occasion.WORK,
    ),
    formality = 2,
    layerRoles = listOf(
        LayerRole.MID,
        LayerRole.OUTER,
    ),
    canLayerOuter = true,
    confidence = mapOf(TagParamField.WARMTH to 0.62),
    uncertainFields = setOf(TagParamField.WARMTH),
    source = mapOf(TagParamField.WARMTH to ParamSource.MODEL),
)

/** 设计图 17 多图演示（Issue #271）：一件三张角度图，封面已标。 */
val demoPendingMultiState = PendingUiState.Content(
    items = listOf(
        PendingItem(
            id = "pending-multi-1",
            name = "黑色皮鞋",
            aiLine = "Muse 标签包：黑色皮鞋",
            confidencePercent = 92,
            categoryLabel = "鞋子",
            category = Category.SHOES,
            seasons = setOf(Season.SPRING, Season.AUTUMN),
            photoHash = "demo-cover-hash",
            photos = listOf(
                PendingPhoto(
                    hash = "demo-cover-hash", sortOrder = 0, isCover = true,
                    caption = "俯视平放", kind = PhotoKind.FLAT,
                ),
                PendingPhoto(
                    hash = "demo-side-hash", sortOrder = 1,
                    caption = "侧面", kind = PhotoKind.FLAT,
                ),
                PendingPhoto(
                    hash = "demo-worn-hash", sortOrder = 2,
                    caption = "上身图", kind = PhotoKind.WORN,
                ),
            ),
            coverSource = ParamSource.MODEL,
        ),
    ),
)
