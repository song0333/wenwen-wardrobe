package com.wenwen.wardrobe.ui.flowimport

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemStatus
import com.wenwen.wardrobe.domain.model.Season

/**
 * 16 录入过程 + 17 待确认表单的状态与纯逻辑（Issue #85）。
 *
 * 规则来源 docs/FLOW-DESIGN-SPEC.md 16/17 节与通用规则：
 * 高置信直入库、低置信进待确认；必填不超过 3（品类、季节、状态）；
 * 不确定处标出；跳过保留队列；部分失败分列成功与失败，不整批回滚，
 * 只重试失败件；照片复制失败/空间不足不显示已入库；
 * 录入未完成退出存草稿，再进恢复；直入库可从汇总查看并修改纠正。
 * 数据先模拟，接口形状按真服务预留。本文件不接导航、不碰数据层。
 */

/** 录入来源：连拍、相册导入、拍今日穿搭拆分。拆分后逐件走同一确认流程。 */
enum class CaptureSource { BURST, ALBUM, OUTFIT_SPLIT }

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
    /** 汇总直入库成功后对应的衣橱单品 id。 */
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
) {
    /** 还没拿到哈希时可凭来源引用重试复制；哈希已有就只凭哈希恢复。 */
    val retrySourceUri: String?
        get() = if (photoHash == null) sourceUri else null

    /** 高置信才直入库；识别中、失败、低置信都不算直入库。 */
    val isDirectImport: Boolean
        get() = status == ShotStatus.READY &&
            (confidence ?: 0f) >= FlowImportController.HIGH_CONFIDENCE
}

/** 结束汇总：直入库、待确认、失败三列分开，失败不拖成功件回滚。 */
data class IntakeSummary(
    val directImported: List<CapturedShot>,
    val pending: List<CapturedShot>,
    val failed: List<CapturedShot>,
) {
    val total: Int get() = directImported.size + pending.size + failed.size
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
            if (_shots[i].status == ShotStatus.FAILED) {
                _shots[i] = _shots[i].copy(status = ShotStatus.RECOGNIZING, failureReason = null)
                retried++
            }
        }
        return retried
    }

    /**
     * 拍完了进汇总：高置信直入库，低置信和识别中进待确认，失败单列。
     * 识别中不假装完成，先进待确认队列等结果，不丢件。
     */
    fun finish(): IntakeSummary = IntakeSummary(
        directImported = _shots.filter { it.isDirectImport },
        pending = _shots.filter {
            it.status == ShotStatus.RECOGNIZING ||
                (it.status == ShotStatus.READY && !it.isDirectImport)
        },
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

/** 待确认必填字段，固定三项，不许再加必填。 */
enum class PendingField { CATEGORY, SEASON, STATUS }

/**
 * 待确认一件。category/seasons/status 是当前表单选择，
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
    val status: ItemStatus? = null,
    val uncertainFields: Set<PendingField> = emptySet(),
    /** 照片三档内容哈希，确认入库时写进单品；为空不许入库。 */
    val photoHash: String? = null,
    /** 列表图档文件路径，17 页显示真实照片。 */
    val photoPath: String? = null,
    /** 低置信度进待确认的原因，界面明示，不只标颜色。 */
    val lowConfidenceReason: String? = null,
    /** 模拟识别结果带演示标签，真 AI 接线后为 false。 */
    val isDemoRecognition: Boolean = false,
    /** 直入库纠正时对应的已入库单品 id，确认时同 id 更新。 */
    val itemId: String? = null,
    val colorName: String? = null,
    val colorHex: String? = null,
    /** 可选标签，不进必填校验，最多 3 个。 */
    val tags: List<String> = emptyList(),
) {
    /** 必填三项齐了才许确认入库。更多标签可跳过，不进校验。 */
    val canConfirm: Boolean
        get() = category != null && seasons.isNotEmpty() && status != null

    val missingFields: List<PendingField>
        get() = buildList {
            if (category == null) add(PendingField.CATEGORY)
            if (seasons.isEmpty()) add(PendingField.SEASON)
            if (status == null) add(PendingField.STATUS)
        }
}

sealed interface PendingUiState {
    data object Loading : PendingUiState

    /** 队列空：没有待确认的件。 */
    data object Empty : PendingUiState

    /** 读取失败。已填的选择保留在控制器里，界面只提示重试。 */
    data class Error(val message: String) : PendingUiState

    data class Content(val items: List<PendingItem>) : PendingUiState

    /**
     * 入库结果汇总：直入库件给查看并修改入口纠正，
     * 待确认和失败分列，不整批回滚。
     */
    data class Summary(
        val directImported: List<PendingItem>,
        val pendingLeft: Int,
        val failed: List<CapturedShot> = emptyList(),
    ) : PendingUiState
}

class PendingConfirmController(initialItems: List<PendingItem> = emptyList()) {
    private val _queue = initialItems.toMutableList()
    private val _confirmed = mutableListOf<PendingItem>()

    val queue: List<PendingItem> get() = _queue.toList()
    val confirmed: List<PendingItem> get() = _confirmed.toList()
    val current: PendingItem? get() = _queue.firstOrNull()
    val remaining: Int get() = _queue.size

    fun updateCategory(category: Category, label: String) = updateCurrent {
        it.copy(
            category = category,
            categoryLabel = label,
            uncertainFields = it.uncertainFields - PendingField.CATEGORY,
        )
    }

    /** 季节多选切换。改过季节就清掉季节的不确定标记。 */
    fun toggleSeason(season: Season) = updateCurrent {
        val next = if (season in it.seasons) it.seasons - season else it.seasons + season
        it.copy(seasons = next, uncertainFields = it.uncertainFields - PendingField.SEASON)
    }

    fun updateStatus(status: ItemStatus) = updateCurrent {
        it.copy(status = status, uncertainFields = it.uncertainFields - PendingField.STATUS)
    }

    /**
     * 确认入库，下一件。必填没齐返回 false，当前件留在队列，
     * 确认前不参与推荐、洗牌和计划。
     */
    /** 按提交件 id 出队：确认期间队列顺序变化也不能移除另一件。 */
    fun confirmById(id: String): Boolean {
        val index = _queue.indexOfFirst { it.id == id }
        if (index < 0) return false
        _confirmed += _queue.removeAt(index)
        return true
    }

    fun confirmCurrent(): Boolean {
        val item = current ?: return false
        if (!item.canConfirm) return false
        _queue.removeAt(0)
        _confirmed += item
        return true
    }

    /** 跳过这件，稍后再确认：移到队尾保留，不入库、不丢失。 */
    fun skipCurrent(): Boolean {
        if (_queue.size <= 1) return false
        _queue += _queue.removeAt(0)
        return true
    }

    /**
     * 直入库纠正：把已直入库的件放回队首重新确认，
     * 汇总里的查看并修改入口走这里。
     */
    fun correctDirectImported(item: PendingItem) {
        _confirmed.removeAll { it.id == item.id }
        _queue.removeAll { it.id == item.id }
        _queue.add(0, item)
    }

    private fun updateCurrent(transform: (PendingItem) -> PendingItem) {
        if (_queue.isNotEmpty()) _queue[0] = transform(_queue[0])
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

/** 设计图 17 演示数据：米白针织开衫，置信度 82%，还剩 3 件，季节不确定。 */
val demoPendingState = PendingUiState.Content(
    items = listOf(
        PendingItem(
            id = "pending-1",
            name = "米白针织开衫",
            aiLine = "米白针织开衫，春秋可穿",
            confidencePercent = 82,
            categoryLabel = "上衣 · 针织衫",
            category = Category.TOP,
            seasons = setOf(Season.SPRING, Season.AUTUMN),
            status = ItemStatus.WEARABLE,
            uncertainFields = setOf(PendingField.SEASON),
        ),
        PendingItem(
            id = "pending-2",
            name = "黑色直筒裤",
            aiLine = "黑色直筒裤，四季可穿",
            confidencePercent = 78,
            categoryLabel = "下装 · 长裤",
            category = Category.BOTTOM,
            seasons = setOf(Season.SPRING, Season.AUTUMN),
            status = ItemStatus.WEARABLE,
            uncertainFields = setOf(PendingField.CATEGORY),
        ),
        PendingItem(
            id = "pending-3",
            name = "碎花连衣裙",
            aiLine = "碎花连衣裙，夏季可穿",
            confidencePercent = 85,
            categoryLabel = "连衣裙",
            category = Category.DRESS,
            seasons = setOf(Season.SUMMER),
            status = ItemStatus.WEARABLE,
        ),
    ),
)
