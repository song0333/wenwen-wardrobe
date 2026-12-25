package com.wenwen.wardrobe.ui.flowimport

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.notice.ForwardTopNoticeAuto
import com.wenwen.wardrobe.data.photo.PhotoEditSpec
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.ui.components.PhotoVariant
import com.wenwen.wardrobe.ui.components.rememberAsyncPhotoByFile
import com.wenwen.wardrobe.ui.layout.wenwenScrollableContent
import com.wenwen.wardrobe.ui.lazy.WenwenLazyColumn
import com.wenwen.wardrobe.ui.lazy.WenwenLazyContentType
import com.wenwen.wardrobe.ui.museimport.MuseAttentionBadge
import com.wenwen.wardrobe.ui.museimport.MuseImportCounts
import com.wenwen.wardrobe.ui.museimport.MuseImportFilter
import com.wenwen.wardrobe.ui.museimport.MuseImportFilterBar
import com.wenwen.wardrobe.ui.museimport.MuseImportSummaryView
import com.wenwen.wardrobe.ui.tagparams.CategorySubcategorySheet
import com.wenwen.wardrobe.ui.tagparams.TagParamsSection
import com.wenwen.wardrobe.ui.tagparams.categoryLabel
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.components.WenwenSecondaryHeader

/**
 * 17 待确认表单。拿不准才确认，必填最多三项：品类拉框、名称填框、季节胶囊
 * （Issue #144）；自动标签胶囊点开拉框改，更多参数折叠，低置信标请核对；
 * 总览筛选加逐件表单、上一件下一件、删除可撤销、照片放大；
 * 确认前不参与推荐和洗牌。高置信件也在总览一键批量确认，不直入库（Issue #300）。
 *
 * 几何按 FLOW 元素契约（361x800）：照片 x20–150 y92–262、字段 y282 起、
 * 主按钮 y700。裁剪旋转真入口在逐件表单照片旁（Issue #338，抠图延后 #471）；
 * 衣物占位用共享集 dress 语义图标。
 * 照片大卡底跟随主题容器令牌（Issue #369），56dp 小图衬底保留奶油。
 * 品类行点按开底部拉框，先大品类再子品类，可搜索。
 * 导航接线见 WenwenApp（Issue #85 串行补齐）。
 */
@Composable
fun PendingConfirmScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialState: PendingUiState = PendingUiState.Loading,
    onRetake: (PendingItem) -> Unit = {},
    /**
     * 裁剪旋转（Issue #338）：宿主变换封面照片生成新三档，成功回调
     * 新哈希、失败回调 null。本页只更新草稿，确认后才入库；失败
     * 留在编辑器保原图。为空或件无照片时不显示入口，不假装可用。
     */
    onCropRotateRequest: ((PendingItem, PhotoEditSpec, (CropRotateResult?) -> Unit) -> Unit)? = null,
    onConfirmed: (PendingItem) -> Unit = {},
    onRetryLoad: () -> Unit = {},
    /**
     * 真数据模式（Refs #57 线 C）：宿主先写 Room，成功回调 true 后本页才出队；
     * 失败回调 false，当前件和已填选择原样保留。为空保持演示行为。
     */
    onConfirmRequest: ((PendingItem, (Boolean) -> Unit) -> Unit)? = null,
    /**
     * 整批撤销确认（Issue #239）：宿主删 Room 行并恢复落盘队列，
     * 逐件报 restored/failed，本页只恢复成功的件，失败的保留撤销条重试。
     * 为空保持演示行为，本页本地恢复。
     */
    onUndoConfirmRequest: ((List<PendingItem>, Long, (BatchConfirmUndoResult) -> Unit) -> Unit)? = null,
    /** 队列编辑、跳过、确认后通知宿主落盘，重启不丢。 */
    onQueueChange: ((List<PendingItem>) -> Unit)? = null,
    /**
     * 重拍失败反馈：权限拒绝、相机启动失败、重拍照片没存上时宿主传入，
     * 本页明示并给恢复操作，不只改宿主内部状态。为空不显示。
     */
    retakeNotice: String? = null,
    /**
     * 质检软提示（Issue #336）：手动添加或换照片的照片有点暗或模糊时宿主传入，
     * 本页明示可继续填或从相册换图，不带相机权限按钮。为空不显示。
     */
    qualityNotice: String? = null,
    /** 质检提示绑定的待确认件 id，只在这一件详情显示，不跟随到下一件。 */
    qualityNoticeItemId: String? = null,
    /** 相册替代重拍：选一张替换当前件的照片，不另录一件。 */
    onRetakeAlbum: ((PendingItem) -> Unit)? = null,
    /**
     * 本次会话已删除件 id（Issue #234）：宿主合并落盘时据此不复活删除件，
     * 撤销时同步移出。为空保持演示行为，删除只在本页生效。
     */
    onDeletedIdsChange: ((Set<String>) -> Unit)? = null,
    /** 完成汇总与空态下一步去向，宿主接导航；为空不显示对应按钮，不假装到达。 */
    onGoWardrobe: (() -> Unit)? = null,
    onGoToday: (() -> Unit)? = null,
    onGoIntake: (() -> Unit)? = null,
    /**
     * 直达逐件一屏表单的件 id（Issue #299 手动添加）：拍或选
     * 一张后直接进这件的空表单，不先停总览。id 不在队列时
     * 回总览，不猜件。
     */
    initialDetailItemId: String? = null,
) {
    val colors = LocalWenwenColors.current
    var statusText by remember { mutableStateOf<String?>(null) }
    val controller = remember(initialState, initialDetailItemId) {
        when (initialState) {
            is PendingUiState.Content ->
                PendingConfirmController(initialState.items).also { c ->
                    if (initialDetailItemId != null) c.select(initialDetailItemId)
                }
            else -> PendingConfirmController()
        }
    }
    var version by remember { mutableStateOf(0) }
    var confirming by remember { mutableStateOf(false) }
    // 总览是入口（Issue #234）：先看全队列筛选计数，点件进逐件表单。
    // 重拍失败反馈在逐件表单里，带反馈进来直接进详情，不让总览挡住恢复操作。
    var inDetail by remember(initialDetailItemId) {
        mutableStateOf(
            retakeNotice != null ||
                (qualityNotice != null && qualityNoticeItemId != null) ||
                (initialDetailItemId != null &&
                    controller.queue.any { it.id == initialDetailItemId }),
        )
    }
    var filter by remember { mutableStateOf(PendingFilter.ALL) }
    var lastDeleted by remember { mutableStateOf<DeletedPending?>(null) }
    var deletedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var zoomItem by remember { mutableStateOf<PendingItem?>(null) }
    // 裁剪旋转编辑器（Issue #338）：绑定打开时的件与源图哈希，
    // 请求序号防旧回调覆盖新一轮编辑或已换掉的封面。
    var cropItem by remember { mutableStateOf<PendingItem?>(null) }
    var cropProcessing by remember { mutableStateOf(false) }
    var cropError by remember { mutableStateOf<String?>(null) }
    var cropRequestSeq by remember { mutableStateOf(0) }
    // 批量处理（Issue #239）：多选只在总览，默认关；批量删除可整组撤销。
    var batchMode by remember { mutableStateOf(false) }
    var batchSelected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var lastBatchDeleted by remember { mutableStateOf<List<DeletedPending>>(emptyList()) }
    // 批量确认整批撤销（Issue #239）：只记本批成功入库的件，失败件不进撤销条。
    var lastBatchConfirmed by remember {
        mutableStateOf<List<ConfirmedPending>>(emptyList())
    }
    var undoingBatchConfirm by remember { mutableStateOf(false) }
    // 本批确认起始时间：宿主据此只删本批新建行，纠正件原行保留。
    var lastBatchConfirmedAt by remember { mutableStateOf(0L) }
    // 批量确认结果（Issue #565）：四类件数常驻明示，跳过与失败件
    // 给「先核对这 N 件」入口逐件处理，不只闪一条顶部浮层。
    var lastBatchResult by remember { mutableStateOf<BatchConfirmResult?>(null) }
    var lastBatchCheckIds by remember { mutableStateOf<List<String>>(emptyList()) }
    // 批量改季节（Issue #239）：先选目标季节看预览，朋友改过的件跳过。
    var showBatchSeason by remember { mutableStateOf(false) }
    var batchSeasonTarget by remember { mutableStateOf<Set<Season>>(emptySet()) }
    fun refresh(message: String? = null) {
        version++
        if (message != null) statusText = message
    }
    fun queueChanged() {
        // 队列任何变化（逐件确认、编辑、删除、批量处理）都使上一批
        // 结果件数过期，清掉常驻行；本批结果在 queueChanged 之后再写。
        lastBatchResult = null
        lastBatchCheckIds = emptyList()
        onQueueChange?.invoke(controller.queue)
    }
    // 批量确认（Issue #297 C 总览第一行动）：只确认 ready 件，
    // 缺必填与中置信必填未核对的跳过留队列，预告与结果同口径。
    // 跳过件逐件核对入口（Issue #565）：跳到范围内第一件跳过件的
    // 逐件表单，筛选回全部，上一件下一件按全队列顺序走。
    fun openSkippedCheck(ids: List<String>) {
        val first = ids.firstOrNull { id -> controller.queue.any { it.id == id } }
            ?: return
        if (!confirming && controller.select(first)) {
            filter = PendingFilter.ALL
            batchMode = false
            batchSelected = emptySet()
            lastBatchResult = null
            lastBatchCheckIds = emptyList()
            inDetail = true
            refresh("逐件核对跳过的件，补齐必填或核对无误后就能入库")
        }
    }
    fun runBatchConfirm(ids: Set<String>) {
        val preview = controller.batchPreview(ids)
        val skippedIds = controller.batchSkippedIds(ids)
        val snapshots = controller.batchConfirmSnapshots(ids)
        val targets = snapshots.map { it.item }
        if (targets.isEmpty()) {
            refresh("没有可直接确认的件，缺必填先补齐，待核对的逐件核对")
            return
        }
        confirming = true
        lastBatchResult = null
        lastBatchCheckIds = emptyList()
        val batchStartedAt = System.currentTimeMillis()
        var done = 0
        var failed = 0
        val failedIds = mutableListOf<String>()
        val succeeded = mutableListOf<ConfirmedPending>()
        fun next(index: Int) {
            if (index >= targets.size) {
                confirming = false
                // 本批全失败也清旧撤销条，不让上一批的撤销入口残留误导。
                lastBatchConfirmed = succeeded.toList()
                if (succeeded.isNotEmpty()) {
                    lastBatchConfirmedAt = batchStartedAt
                }
                batchSelected = batchSelected -
                    controller.confirmed.map { it.id }.toSet()
                if (controller.current == null) batchMode = false
                // 结果四类常驻明示（Issue #565）：跳过与失败件仍在
                // 队列的，按队列顺序记下供「先核对这 N 件」逐件处理。
                val result = BatchConfirmResult(
                    confirmedCount = done,
                    skippedMissingCount = preview.missingCount,
                    skippedUnverifiedCount = preview.unverifiedCount,
                    failedCount = failed,
                )
                val checkIdSet = (skippedIds + failedIds).toSet()
                val checkIds = controller.queue
                    .filter { it.id in checkIdSet }.map { it.id }
                queueChanged()
                lastBatchResult = result
                lastBatchCheckIds = checkIds
                refresh(
                    result.noticeText() +
                        (if (done > 0) "，可以整批撤销" else ""),
                )
                return
            }
            val target = targets[index]
            fun after(ok: Boolean) {
                if (ok && controller.confirmById(target.id)) {
                    onConfirmed(target)
                    succeeded += snapshots[index]
                    done++
                } else {
                    failed++
                    failedIds += target.id
                }
                next(index + 1)
            }
            if (onConfirmRequest != null) {
                onConfirmRequest(target) { ok -> after(ok) }
            } else {
                after(true)
            }
        }
        next(0)
    }

    val remaining = if (version >= 0) controller.remaining else 0
    val counts = pendingCounts(controller.queue)
    val visibleItems = filterPendingItems(controller.queue, filter)
    val conflictIds = pendingConflictIds(controller.queue)
    // 总览批量确认预告：非批量模式看全队列，批量模式看已选件。
    val batchPreview = controller.batchPreview(
        if (batchMode) batchSelected else null,
    )
    val finished = initialState is PendingUiState.Content && controller.current == null &&
        (controller.confirmed.isNotEmpty() || controller.sessionDeletedCount > 0)
    val showBatchAction = !inDetail && !finished &&
        initialState is PendingUiState.Content && controller.current != null
    // 主按钮与逐件导航固定在底部：参数区再长也不把它们推出首屏。
    val showActions = inDetail && initialState !is PendingUiState.Loading &&
        !(initialState is PendingUiState.Error && controller.current == null) &&
        controller.current != null
    Column(
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            )
            .padding(horizontal = WenwenTokens.Spacing.pageMargin)
            // 键盘避让统一走共享 Modifier：收起为导航栏+12，与迁移前一致
            .wenwenScrollableContent(bottomOccupied = WenwenTokens.PendingConfirm.afterBottomOccupied),
    ) {
        WenwenSecondaryHeader(
            title = "待确认",
            subtitle = when {
                finished -> "都处理完了"
                inDetail && remaining > 0 -> "拿不准才要确认 · 还剩 $remaining 件"
                remaining > 0 -> "共 $remaining 件，点一件开始核对"
                else -> "拿不准才要确认"
            },
            onBack = {
                if (inDetail && !confirming) {
                    inDetail = false
                    refresh(null)
                } else {
                    onBack()
                }
            },
        )

        when {
            initialState is PendingUiState.Loading -> {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    FlowMessageCard("正在读取待确认的件…", null) {}
                }
            }
            initialState is PendingUiState.Error && controller.current == null -> {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    FlowMessageCard(initialState.message, "重新读取") {
                        onRetryLoad()
                        statusText = "正在重新读取，已填的选择保留"
                    }
                }
            }
            finished -> {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Spacer(Modifier.height(WenwenTokens.Spacing.sectionGap))
                    MuseImportSummaryView(
                        title = "都处理完了",
                        detail = buildString {
                            append("已入库 ${controller.confirmed.size} 件")
                            if (controller.sessionDeletedCount > 0) {
                                append("，已删除 ${controller.sessionDeletedCount} 件")
                            }
                            append("。")
                        },
                        primaryLabel = if (onGoWardrobe != null) "去衣橱看看" else null,
                        onPrimary = onGoWardrobe,
                        secondaryLabel = if (onGoToday != null) "回今日" else null,
                        onSecondary = onGoToday,
                    )
                    if (lastDeleted != null) {
                        Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                        FlowSecondaryButton("撤销删除${lastDeleted!!.item.name}", onClick = {
                            val deleted = lastDeleted!!
                            if (controller.undoDelete(deleted)) {
                                deletedIds = deletedIds - deleted.item.id
                                onDeletedIdsChange?.invoke(deletedIds)
                                lastDeleted = null
                                inDetail = true
                                queueChanged()
                                refresh("已恢复${deleted.item.name}")
                            }
                        })
                    }
                }
            }
            controller.current == null -> {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    FlowMessageCard(
                        "暂时没有待确认的单品，识别拿不准的件会出现在这里。",
                        null,
                    ) {}
                    Spacer(Modifier.height(WenwenTokens.Spacing.contentGap))
                    MuseImportSummaryView(
                        title = "下一步",
                        detail = "录入新衣服后，拿不准的件会进这里等你核对。",
                        primaryLabel = if (onGoIntake != null) "去录入" else null,
                        onPrimary = onGoIntake,
                        secondaryLabel = if (onGoToday != null) "回今日" else null,
                        onSecondary = onGoToday,
                    )
                }
            }
            !inDetail -> {
                MuseImportFilterBar(
                    counts = MuseImportCounts(
                        all = counts.all,
                        lowConfidence = counts.lowConfidence,
                        missingRequired = counts.missingRequired,
                        conflict = counts.conflict,
                    ),
                    selected = when (filter) {
                        PendingFilter.ALL -> MuseImportFilter.ALL
                        PendingFilter.LOW_CONFIDENCE -> MuseImportFilter.LOW_CONFIDENCE
                        PendingFilter.MISSING_REQUIRED -> MuseImportFilter.MISSING_REQUIRED
                        PendingFilter.CONFLICT -> MuseImportFilter.CONFLICT
                    },
                    onSelect = { picked ->
                        filter = when (picked) {
                            MuseImportFilter.ALL -> PendingFilter.ALL
                            MuseImportFilter.LOW_CONFIDENCE -> PendingFilter.LOW_CONFIDENCE
                            MuseImportFilter.MISSING_REQUIRED -> PendingFilter.MISSING_REQUIRED
                            MuseImportFilter.CONFLICT -> PendingFilter.CONFLICT
                        }
                        refresh(null)
                    },
                )
                Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!batchMode) {
                        PendingNavText("批量处理", enabled = !confirming && visibleItems.isNotEmpty()) {
                            batchMode = true
                            batchSelected = emptySet()
                            lastBatchResult = null
                            lastBatchCheckIds = emptyList()
                            refresh(null)
                        }
                        Text(
                            "可直接入库 ${batchPreview.readyCount} 件 · " +
                                "跳过 ${batchPreview.skipCount} 件",
                            style = WenwenTokens.Typography.caption,
                            color = colors.textSecondary,
                        )
                    } else {
                        PendingNavText("全选", enabled = !confirming) {
                            batchSelected = visibleItems.map { it.id }.toSet()
                            refresh(null)
                        }
                        Text(
                            "已选 ${batchSelected.size} 件",
                            style = WenwenTokens.Typography.caption,
                            color = colors.textSecondary,
                        )
                        PendingNavText("退出批量", enabled = !confirming) {
                            batchMode = false
                            batchSelected = emptySet()
                            lastBatchResult = null
                            lastBatchCheckIds = emptyList()
                            refresh(null)
                        }
                    }
                }
                if (batchMode) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PendingNavText(
                            "批量改季节",
                            enabled = !confirming && batchSelected.isNotEmpty(),
                        ) {
                            batchSeasonTarget = emptySet()
                            showBatchSeason = true
                            refresh(null)
                        }
                        PendingNavText(
                            "批量删除",
                            enabled = !confirming && batchSelected.isNotEmpty(),
                        ) {
                            val deleted = controller.batchDelete(batchSelected)
                            if (deleted.isNotEmpty()) {
                                lastBatchResult = null
                                lastBatchCheckIds = emptyList()
                                lastBatchDeleted = deleted
                                lastDeleted = null
                                deletedIds = deletedIds + deleted.map { it.item.id }
                                onDeletedIdsChange?.invoke(deletedIds)
                                batchSelected = emptySet()
                                if (controller.current == null) batchMode = false
                                queueChanged()
                                refresh("已删除 ${deleted.size} 件，可以撤销")
                            }
                        }
                    }
                }
                Spacer(Modifier.height(WenwenTokens.Spacing.tinyGap))
                if (visibleItems.isEmpty()) {
                    Column(Modifier.weight(1f)) {
                        FlowMessageCard("这个筛选下没有待确认的件。", "查看全部") {
                            filter = PendingFilter.ALL
                            refresh(null)
                        }
                    }
                } else {
                    WenwenLazyColumn(
                        items = visibleItems,
                        key = { "pending:${it.id}" },
                        contentType = { WenwenLazyContentType.PENDING_ROW },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = WenwenTokens.Spacing.cardGap),
                        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.looseGap),
                    ) { item ->
                        PendingOverviewRow(
                            item = item,
                            hasConflict = item.id in conflictIds,
                            batchSelected = if (batchMode) item.id in batchSelected else null,
                            onClick = {
                                if (batchMode) {
                                    if (!confirming) {
                                        batchSelected = if (item.id in batchSelected) {
                                            batchSelected - item.id
                                        } else {
                                            batchSelected + item.id
                                        }
                                        refresh(null)
                                    }
                                } else if (!confirming && controller.select(item.id)) {
                                    inDetail = true
                                    refresh(null)
                                }
                            },
                            onPhotoZoom = { zoomItem = item },
                        )
                    }
                }
            }
            else -> {
                val item = controller.current!!
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                ) {
                    if (qualityNotice != null && qualityNoticeItemId == item.id) {
                        FlowMessageCard(
                            qualityNotice,
                            if (onRetakeAlbum != null) "从相册选一张替换" else null,
                        ) {
                            if (!confirming) onRetakeAlbum?.invoke(item)
                            statusText = "从相册选一张替换${item.name}的照片，原来的选择保留"
                        }
                        Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                    }
                    if (retakeNotice != null) {
                        FlowMessageCard(
                            retakeNotice,
                            if (onRetakeAlbum != null) "从相册选一张替换" else null,
                        ) {
                            if (!confirming) onRetakeAlbum?.invoke(item)
                            statusText = "从相册选一张替换${item.name}的照片，原来的选择保留"
                        }
                        Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
                        FlowSecondaryButton("重新申请相机权限", onClick = {
                            if (!confirming) onRetake(item)
                            statusText = "正在申请相机权限，原来的照片和选择保留"
                        })
                        Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                    }
                    PendingForm(
                        item = item,
                        onRetake = {
                            if (!confirming) onRetake(item)
                            statusText = "重拍${item.name}，原来的选择保留"
                        },
                        onPhotoZoom = { zoomItem = item },
                        onCropRotate = if (onCropRotateRequest != null &&
                            item.photoHash != null
                        ) {
                            {
                                if (!confirming) {
                                    cropItem = item
                                    cropError = null
                                    cropProcessing = false
                                }
                            }
                        } else {
                            null
                        },
                        onCategoryPick = { category, subcategory ->
                            if (!confirming) {
                                val label = if (subcategory != null) {
                                    "${categoryLabel(category)} · ${subcategory.label}"
                                } else {
                                    categoryLabel(category)
                                }
                                controller.updateCategoryAndSubcategory(
                                    category, label, subcategory, System.currentTimeMillis(),
                                )
                                queueChanged()
                                refresh("品类已改成$label")
                            }
                        },
                        onNameChange = { name ->
                            if (!confirming) {
                                controller.updateName(name)
                                queueChanged()
                                refresh(null)
                            }
                        },
                        onTagParamsChange = { params ->
                            if (!confirming) {
                                controller.updateTagParams(params)
                                queueChanged()
                                refresh("标签已更新")
                            }
                        },
                        onSeason = { season ->
                            if (!confirming) {
                                controller.toggleSeason(season)
                                queueChanged()
                                refresh(null)
                            }
                        },
                        onSetCover = { hash ->
                            if (!confirming && controller.setCoverPhoto(hash)) {
                                queueChanged()
                                refresh("封面已换，衣橱里就显示这张")
                            }
                        },
                        onAcceptField = { field ->
                            if (!confirming && controller.acceptRequiredField(field)) {
                                queueChanged()
                                refresh("${field.label}已核对，就按现在的来")
                            }
                        },
                        onSkip = {
                            // 暂不确定先跳过（Issue #298 裁决）：移到队尾留队列，
                            // 不入库、不丢失，季节等必填缺失也走这条。
                            if (!confirming) {
                                if (controller.skipCurrent()) {
                                    queueChanged()
                                    refresh("已跳过这件，留在待确认，稍后再核对")
                                } else {
                                    refresh("只剩这一件了，留在待确认，补完必填再入库")
                                }
                            }
                        },
                    )
                }
            }
        }
        if (lastBatchConfirmed.isNotEmpty()) {
            Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
            PendingUndoBar(
                text = if (undoingBatchConfirm) {
                    "正在撤销入库…"
                } else {
                    "已批量入库 ${lastBatchConfirmed.size} 件"
                },
                actionDescription = "撤销批量入库",
            ) {
                if (!confirming && !undoingBatchConfirm) {
                    val snapshots = lastBatchConfirmed
                    fun applyResult(result: BatchConfirmUndoResult) {
                        undoingBatchConfirm = false
                        lastBatchResult = null
                        lastBatchCheckIds = emptyList()
                        val restoredIds = result.restoredIds.toSet()
                        controller.restoreConfirmedBatch(
                            snapshots.filter { it.item.id in restoredIds },
                        )
                        // 失败件保留撤销条原样重试，不假报整批撤销成功。
                        lastBatchConfirmed = snapshots.filter {
                            it.item.id in result.failedIds
                        }
                        if (result.restoredIds.isNotEmpty()) {
                            inDetail = false
                            queueChanged()
                        }
                        refresh(
                            when {
                                result.failedIds.isEmpty() ->
                                    "已撤销入库 ${result.restoredIds.size} 件，回到待确认"
                                result.restoredIds.isNotEmpty() ->
                                    "已撤销 ${result.restoredIds.size} 件，" +
                                        "${result.failedIds.size} 件没撤销成，" +
                                        "还在衣橱里，可以再试"
                                else ->
                                    "撤销没成功，${result.failedIds.size} 件还在衣橱里，可以再试"
                            },
                        )
                    }
                    if (onUndoConfirmRequest != null) {
                        undoingBatchConfirm = true
                        refresh("正在撤销入库，照片和已填的都保留")
                        onUndoConfirmRequest(snapshots.map { it.item }, lastBatchConfirmedAt) { result ->
                            applyResult(result)
                        }
                    } else {
                        applyResult(
                            BatchConfirmUndoResult(
                                restoredIds = snapshots.map { it.item.id },
                                failedIds = emptyList(),
                            ),
                        )
                    }
                }
            }
        }
        if (lastBatchDeleted.isNotEmpty()) {
            Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
            PendingUndoBar(
                text = "已批量删除 ${lastBatchDeleted.size} 件",
                actionDescription = "撤销批量删除",
            ) {
                if (!confirming) {
                    val restored = controller.undoBatchDelete(lastBatchDeleted)
                    deletedIds = deletedIds - lastBatchDeleted.map { it.item.id }.toSet()
                    onDeletedIdsChange?.invoke(deletedIds)
                    lastBatchDeleted = emptyList()
                    queueChanged()
                    refresh("已恢复 $restored 件")
                }
            }
        }
        if (lastDeleted != null && !finished) {
            Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
            PendingUndoBar(
                text = "已删除${lastDeleted!!.item.name}",
                actionDescription = "撤销删除",
            ) {
                val deleted = lastDeleted!!
                if (!confirming && controller.undoDelete(deleted)) {
                    deletedIds = deletedIds - deleted.item.id
                    onDeletedIdsChange?.invoke(deletedIds)
                    lastDeleted = null
                    inDetail = true
                    queueChanged()
                    refresh("已恢复${deleted.item.name}")
                }
            }
        }
        Spacer(Modifier.height(WenwenTokens.Spacing.tinyGap))
        ForwardTopNoticeAuto(statusText)
        if (showBatchAction) {
            Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
            // 按钮只承诺 ready 件（Issue #565）：文案明示确认的是
            // 可直接入库的 N 件，跳过件不混进这个数字。
            FlowPrimaryButton(
                text = when {
                    confirming -> "正在入库…"
                    batchMode && batchSelected.isEmpty() -> "先选要确认的件"
                    else -> "确认可直接入库的 ${batchPreview.readyCount} 件"
                },
                enabled = !confirming && batchPreview.readyCount > 0,
                onClick = {
                    runBatchConfirm(
                        if (batchMode) {
                            batchSelected
                        } else {
                            controller.queue.map { it.id }.toSet()
                        },
                    )
                },
            )
            val batchResult = lastBatchResult
            if (batchResult != null) {
                // 结果四类常驻明示（Issue #565），不随浮层消失。
                Spacer(Modifier.height(WenwenTokens.Spacing.inlineGap))
                Text(
                    batchResult.summaryText(),
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                        .semantics { contentDescription = "批量确认结果：${batchResult.summaryText()}" },
                )
                if (lastBatchCheckIds.isNotEmpty()) {
                    Spacer(Modifier.height(WenwenTokens.Spacing.inlineGap))
                    FlowSecondaryButton(
                        text = "先核对这 ${lastBatchCheckIds.size} 件",
                        onClick = { openSkippedCheck(lastBatchCheckIds) },
                    )
                }
            } else if (batchPreview.skipCount > 0) {
                // 跳过构成始终显示（终审 P2）：ready 为 0 时更要说清
                // 缺必填与待核对各几件，并给逐件核对入口（Issue #565）。
                Spacer(Modifier.height(WenwenTokens.Spacing.inlineGap))
                Text(
                    "跳过的 ${batchPreview.skipCount} 件留待确认：" +
                        "缺必填 ${batchPreview.missingCount} 件、" +
                        "待核对 ${batchPreview.unverifiedCount} 件",
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(WenwenTokens.Spacing.inlineGap))
                FlowSecondaryButton(
                    text = "先核对这 ${batchPreview.skipCount} 件",
                    onClick = {
                        openSkippedCheck(
                            controller.batchSkippedIds(
                                if (batchMode) batchSelected else null,
                            ),
                        )
                    },
                )
            }
        }
        if (showActions) {
            val item = controller.current!!
            val orderIds = visibleItems.map { it.id }
                .ifEmpty { controller.queue.map { it.id } }
            val position = orderIds.indexOf(item.id)
            Spacer(Modifier.height(WenwenTokens.Spacing.inlineGap))
            FlowPrimaryButton(
                text = when {
                    confirming -> "正在入库…"
                    remaining > 1 -> "确认入库，下一件"
                    else -> "确认入库"
                },
                enabled = item.canConfirm && !confirming,
                onClick = {
                    fun afterConfirm() {
                        if (controller.confirmById(item.id)) {
                            onConfirmed(item)
                            queueChanged()
                            if (controller.current == null) inDetail = false
                            refresh(
                                if (controller.current == null) {
                                    "都确认完了"
                                } else {
                                    "已入库，还剩 ${controller.remaining} 件"
                                },
                            )
                        }
                    }
                    if (onConfirmRequest != null) {
                        confirming = true
                        statusText = "正在入库，照片和已填的都保留"
                        onConfirmRequest(item) { ok ->
                            confirming = false
                            if (ok) {
                                afterConfirm()
                            } else {
                                refresh("入库没成功，这件和已填的都保留，再试一次")
                            }
                        }
                    } else {
                        afterConfirm()
                    }
                },
            )
            if (!item.canConfirm) {
                Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                Text(
                    "还差${item.missingFields.joinToString("、") { it.label }}，填完就能入库",
                    style = WenwenTokens.Typography.caption,
                    color = colors.accentCamel,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PendingNavText("上一件", enabled = !confirming && position > 0, horizontalPadding = WenwenTokens.PendingConfirm.afterConfirmHorizontalPadding) {
                    if (controller.moveIn(orderIds, -1)) refresh(null)
                }
                Text(
                    if (position >= 0) "第 ${position + 1} / ${orderIds.size} 件" else "还剩 $remaining 件",
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                    maxLines = 1,
                    softWrap = false,
                )
                PendingNavText(
                    "下一件",
                    enabled = !confirming && position >= 0 && position < orderIds.lastIndex,
                    horizontalPadding = WenwenTokens.PendingConfirm.afterConfirmHorizontalPadding,
                ) {
                    if (controller.moveIn(orderIds, 1)) refresh(null)
                }
                PendingNavText("回总览", enabled = !confirming, horizontalPadding = WenwenTokens.PendingConfirm.afterConfirmHorizontalPadding) {
                    inDetail = false
                    refresh(null)
                }
                PendingNavText("删除这件", enabled = !confirming, horizontalPadding = WenwenTokens.PendingConfirm.afterConfirmHorizontalPadding) {
                    val deleted = controller.deleteById(item.id, orderIds)
                    if (deleted != null) {
                        lastDeleted = deleted
                        deletedIds = deletedIds + deleted.item.id
                        onDeletedIdsChange?.invoke(deletedIds)
                        queueChanged()
                        if (controller.current == null) inDetail = false
                        refresh("已删除${deleted.item.name}，可以撤销")
                    }
                }
            }
        }
    }
    zoomItem?.let { item ->
        PendingPhotoZoom(item = item, onDismiss = { zoomItem = null })
    }
    cropItem?.let { item ->
        val sourceHash = item.photoHash
        if (sourceHash != null && onCropRotateRequest != null) {
            val bitmap = rememberAsyncPhotoByFile(
                photoHash = sourceHash,
                file = item.photoPath?.let { java.io.File(it) },
                variant = PhotoVariant.Main1600,
            )
            PhotoCropRotateDialog(
                itemName = item.name.ifBlank { "未命名" },
                editorKey = "${item.id}:$sourceHash",
                bitmap = bitmap,
                processing = cropProcessing,
                errorText = cropError,
                onCancel = {
                    // 取消使在途请求失效，不改草稿任何字段。
                    cropRequestSeq++
                    cropProcessing = false
                    cropError = null
                    cropItem = null
                },
                onConfirm = { spec ->
                    if (!cropProcessing && !confirming) {
                        val seq = ++cropRequestSeq
                        cropProcessing = true
                        cropError = null
                        onCropRotateRequest(item, spec) { result ->
                            if (seq != cropRequestSeq) return@onCropRotateRequest
                            cropProcessing = false
                            when {
                                result == null -> cropError =
                                    "这张照片没处理成，原来的照片和已填的都保留，" +
                                        "可以再试一次，或取消后重拍。"
                                result.unchanged -> {
                                    cropItem = null
                                    refresh("照片没变，还是原来这张")
                                }
                                controller.replaceCoverPhoto(
                                    itemId = item.id,
                                    expectedSourceHash = sourceHash,
                                    newHash = result.newHash,
                                    newPhotoPath = result.photoPath,
                                ) -> {
                                    cropItem = null
                                    queueChanged()
                                    refresh("照片已更新到草稿，确认入库后衣橱里就显示这张")
                                }
                                else -> {
                                    // 件已出队或封面已被重拍换掉，旧结果不写回。
                                    cropItem = null
                                    refresh("这件的照片已经换过了，刚才的裁剪没有保存")
                                }
                            }
                        }
                    }
                },
            )
        }
    }
    if (showBatchSeason) {
        val preview = if (batchSeasonTarget.isEmpty()) {
            null
        } else {
            buildBatchSeasonPreview(controller.queue, batchSelected, batchSeasonTarget)
        }
        BatchSeasonDialog(
            selectedCount = batchSelected.size,
            target = batchSeasonTarget,
            preview = preview,
            onToggleSeason = { season ->
                batchSeasonTarget = if (season in batchSeasonTarget) {
                    batchSeasonTarget - season
                } else {
                    batchSeasonTarget + season
                }
                refresh(null)
            },
            onDismiss = {
                showBatchSeason = false
                refresh(null)
            },
            onApply = {
                val current = preview
                if (current != null && current.changes.isNotEmpty() && !confirming) {
                    // 应用时按最新队列复核：预览后被改过或已出队的件跳过，
                    // 不拿旧预览覆盖朋友刚改的季节。
                    val rechecked = buildBatchSeasonPreview(
                        controller.queue, batchSelected, current.target,
                    )
                    var applied = 0
                    for (change in rechecked.changes) {
                        if (!controller.select(change.item.id)) continue
                        val now = controller.current ?: continue
                        if (now.id != change.item.id || now.seasonUserEdited()) continue
                        (now.seasons symmetricDifference current.target)
                            .forEach { controller.toggleSeason(it) }
                        applied++
                    }
                    showBatchSeason = false
                    if (applied > 0) {
                        queueChanged()
                        refresh(
                            "已把 $applied 件改成${seasonSetLabel(current.target)}" +
                                (if (rechecked.userEditedSkipCount > 0) {
                                    "，${rechecked.userEditedSkipCount} 件你改过季节已跳过"
                                } else {
                                    ""
                                }),
                        )
                    } else {
                        refresh("没有可改的件，你改过季节的件不会被覆盖")
                    }
                }
            },
        )
    }
}

/** 两个季节集的对称差：批量应用逐个切换到目标集。 */
private infix fun Set<Season>.symmetricDifference(other: Set<Season>): Set<Season> =
    (this - other) + (other - this)

/**
 * 批量改季节预览弹窗（Issue #239）：先选目标季节，再看逐件预览，
 * 朋友改过季节的件明示跳过，确认才应用，取消不改任何件。
 */
@Composable
private fun BatchSeasonDialog(
    selectedCount: Int,
    target: Set<Season>,
    preview: BatchSeasonPreview?,
    onToggleSeason: (Season) -> Unit,
    onDismiss: () -> Unit,
    onApply: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier.fillMaxSize()
                .background(colors.imageBadgeBackground)
                .clickable(
                    interactionSource = androidx.compose.runtime.remember {
                        MutableInteractionSource()
                    },
                    indication = null,
                    role = Role.Button,
                    onClick = onDismiss,
                )
                .semantics { contentDescription = "关闭批量改季节弹窗" },
            contentAlignment = Alignment.Center,
        ) {
        Column(
            Modifier.fillMaxWidth()
                .padding(horizontal = WenwenTokens.Spacing.pageMargin)
                .pointerInput(Unit) { detectTapGestures { } }
                .clip(RoundedCornerShape(WenwenTokens.PendingConfirm.batchSeasonDialogCornerRadius))
                .background(colors.pageBackground)
                .semantics { contentDescription = "批量改季节弹窗" }
                .padding(WenwenTokens.Spacing.pageMargin),
        ) {
            Text(
                "批量改季节",
                style = WenwenTokens.Typography.titleSmall,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(WenwenTokens.Spacing.inlineGap))
            Text(
                "已选 $selectedCount 件，统一改成下面选的季节。你自己改过季节的件会跳过，不覆盖。",
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
            Row(horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap)) {
                listOf(
                    Season.SPRING to "春",
                    Season.SUMMER to "夏",
                    Season.AUTUMN to "秋",
                    Season.WINTER to "冬",
                ).forEach { (season, label) ->
                    val picked = season in target
                    Box(
                        Modifier.height(WenwenTokens.Spacing.minTouchTarget)
                            .clip(WenwenTokens.Radius.capsule)
                            .background(if (picked) colors.chipSelected else colors.surface)
                            .clickable(role = Role.Button) { onToggleSeason(season) }
                            .semantics {
                                contentDescription = "目标季节$label" +
                                    if (picked) "，已选" else ""
                            }
                            .padding(horizontal = WenwenTokens.PendingConfirm.batchSeasonDialogHorizontal),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            style = WenwenTokens.Typography.body,
                            color = if (picked) {
                                colors.onChipSelected
                            } else {
                                colors.textPrimary
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
            if (preview == null) {
                Text(
                    "先选目标季节，再看每件怎么改。",
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                )
            } else {
                Text(
                    "可改 ${preview.changes.size} 件，跳过 ${preview.skips.size} 件" +
                        (if (preview.userEditedSkipCount > 0) {
                            "（你改过季节 ${preview.userEditedSkipCount} 件）"
                        } else {
                            ""
                        }) +
                        (if (preview.alreadyTargetCount > 0) {
                            "（已是${seasonSetLabel(preview.target)} ${preview.alreadyTargetCount} 件）"
                        } else {
                            ""
                        }),
                    style = WenwenTokens.Typography.caption,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                Column(
                    Modifier.heightIn(max = WenwenTokens.PendingConfirm.batchSeasonDialogMax)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.inlineGap),
                ) {
                    preview.changes.forEach { change ->
                        Text(
                            "${change.item.name}：${seasonSetLabel(change.from)} 改成 " +
                                seasonSetLabel(change.to),
                            style = WenwenTokens.Typography.caption,
                            color = colors.textSecondary,
                        )
                    }
                    preview.skips.forEach { skip ->
                        Text(
                            "${skip.item.name}：跳过，" + when (skip.reason) {
                                BatchSeasonSkipReason.USER_EDITED -> "你改过季节"
                                BatchSeasonSkipReason.ALREADY_TARGET ->
                                    "已是${seasonSetLabel(preview.target)}"
                            },
                            style = WenwenTokens.Typography.caption,
                            color = colors.textSecondary,
                        )
                    }
                }
            }
            Spacer(Modifier.height(WenwenTokens.PendingConfirm.batchSeasonDialogHeight))
            FlowPrimaryButton(
                text = if (preview != null && preview.changes.isNotEmpty()) {
                    "改 ${preview.changes.size} 件"
                } else {
                    "没有可改的件"
                },
                enabled = preview != null && preview.changes.isNotEmpty(),
                onClick = onApply,
            )
            Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
            FlowSecondaryButton(text = "取消", onClick = onDismiss)
        }
        }
    }
}

/** 撤销条：批量入库、批量删除、单件删除共用同一几何与触摸目标。 */
@Composable
private fun PendingUndoBar(text: String, actionDescription: String, onUndo: () -> Unit) {
    val colors = LocalWenwenColors.current
    Row(
        Modifier.fillMaxWidth()
            .clip(WenwenTokens.Radius.smallSurface)
            .background(colors.surface)
            .padding(horizontal = WenwenTokens.Spacing.contentGap, vertical = WenwenTokens.Spacing.inlineGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = WenwenTokens.Typography.caption,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        Box(
            Modifier.height(WenwenTokens.Spacing.minTouchTarget)
                .clickable(role = Role.Button) { onUndo() }
                .semantics { contentDescription = actionDescription }
                .padding(horizontal = WenwenTokens.Spacing.cardGap),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "撤销",
                style = WenwenTokens.Typography.body.copy(fontWeight = FontWeight.SemiBold),
                color = colors.accentCamel,
            )
        }
    }
}

@Composable
private fun PendingNavText(
    label: String,
    enabled: Boolean,
    horizontalPadding: Dp = WenwenTokens.PendingConfirm.pendingNavTextDp,
    onClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Box(
        Modifier.height(WenwenTokens.Spacing.minTouchTarget)
            .clickable(enabled = enabled, role = Role.Button) { onClick() }
            .semantics { contentDescription = label }
            .padding(horizontal = horizontalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = WenwenTokens.Typography.caption,
            color = if (enabled) colors.accentCamel else colors.textSecondary,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** 总览一行：缩略图点按放大，整行点按进逐件表单，徽标标请核对。 */
@Composable
private fun PendingOverviewRow(
    item: PendingItem,
    hasConflict: Boolean,
    onClick: () -> Unit,
    onPhotoZoom: () -> Unit,
    batchSelected: Boolean? = null,
) {
    val colors = LocalWenwenColors.current
    Row(
        Modifier.fillMaxWidth()
            .clip(WenwenTokens.Radius.cardSmall)
            .background(colors.surface)
            .border(1.dp, colors.iconBackground, WenwenTokens.Radius.cardSmall)
            .clickable(role = Role.Button) { onClick() }
            .semantics {
                contentDescription = when (batchSelected) {
                    null -> "${item.name.ifBlank { "未命名" }}，${item.categoryLabel}，" +
                        "${item.overviewGlance}，点开核对"
                    true -> "${item.name.ifBlank { "未命名" }}，已选中"
                    false -> "${item.name.ifBlank { "未命名" }}，未选中，点按选中"
                }
            }
            .padding(WenwenTokens.Spacing.cardGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(WenwenTokens.PendingConfirm.pendingOverviewRowSize)
                .clip(RoundedCornerShape(WenwenTokens.PendingConfirm.pendingOverviewRowCornerRadius))
                .background(colors.photoBackdrop)
                .clickable(role = Role.Button) { onPhotoZoom() }
                .semantics { contentDescription = "${item.name}的照片，点按放大" },
            contentAlignment = Alignment.Center,
        ) {
            val bitmap = rememberAsyncPhotoByFile(
                photoHash = item.photoHash,
                file = item.photoPath?.let { java.io.File(it) },
                variant = PhotoVariant.Thumbnail200,
            )
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_dress),
                    contentDescription = null,
                    tint = colors.accentCamel,
                    modifier = Modifier.size(WenwenTokens.PendingConfirm.pendingOverviewRowSize28),
                )
            }
            if (item.photoCount > 1) {
                Text(
                    "${item.photoCount} 张",
                    style = WenwenTokens.Typography.nano,
                    color = colors.onImageBadge,
                    modifier = Modifier.align(Alignment.BottomEnd)
                        .background(colors.imageBadgeBackground)
                        .padding(horizontal = WenwenTokens.Spacing.tinyGap),
                )
            }
        }
        Spacer(Modifier.width(WenwenTokens.Spacing.cardGap))
        Column(Modifier.weight(1f)) {
            Text(
                item.name.ifBlank { "未命名" },
                style = WenwenTokens.Typography.body.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(WenwenTokens.Spacing.microGap))
            Text(
                item.categoryLabel,
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(WenwenTokens.Spacing.microGap))
            // 速览行（Issue #297）：季节、色系、风格，不用点开逐件看。
            Text(
                item.overviewGlance,
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.isLowConfidence || item.missingFields.isNotEmpty() || hasConflict) {
                Spacer(Modifier.height(WenwenTokens.Spacing.inlineGap))
                MuseAttentionBadge(
                    lowConfidenceCount = item.lowConfidenceCount,
                    missingRequiredCount = item.missingFields.size,
                    hasConflict = hasConflict,
                )
            }
        }
        if (batchSelected != null) {
            Box(
                Modifier.size(WenwenTokens.PendingConfirm.pendingOverviewRowSize24)
                    .clip(RoundedCornerShape(WenwenTokens.PendingConfirm.pendingOverviewRowCornerRadius7))
                    .background(if (batchSelected) colors.accentPink else colors.surface)
                    .border(1.dp, colors.iconBackground, RoundedCornerShape(WenwenTokens.PendingConfirm.pendingOverviewRowCornerRadius7)),
                contentAlignment = Alignment.Center,
            ) {
                if (batchSelected) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        tint = colors.onChipSelected,
                        modifier = Modifier.size(WenwenTokens.Size.iconSmall),
                    )
                }
            }
        } else Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(WenwenTokens.PendingConfirm.pendingOverviewRowSize18),
        )
    }
}

/** 照片放大：整图查看，点按任意处关闭。列表图档放大显示，不造高清假象。 */
@Composable
private fun PendingPhotoZoom(item: PendingItem, onDismiss: () -> Unit) {
    val colors = LocalWenwenColors.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(WenwenTokens.PendingConfirm.pendingPhotoZoomCornerRadius))
                .background(colors.pageBackground)
                .clickable(role = Role.Button) { onDismiss() }
                .semantics { contentDescription = "${item.name}的放大照片，点按关闭" }
                .padding(WenwenTokens.Spacing.contentGap),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.fillMaxWidth().height(WenwenTokens.PendingConfirm.pendingPhotoZoomHeight)
                    .clip(WenwenTokens.Radius.cardSmall)
                    .background(colors.productCardBackground),
                contentAlignment = Alignment.Center,
            ) {
                val bitmap = rememberAsyncPhotoByFile(
                    photoHash = item.photoHash,
                    file = item.photoPath?.let { java.io.File(it) },
                    variant = PhotoVariant.List600,
                )
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = "${item.name}的照片",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_dress),
                        contentDescription = null,
                        tint = colors.accentCamel,
                        modifier = Modifier.size(WenwenTokens.PendingConfirm.pendingPhotoZoomSize),
                    )
                }
            }
            Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
            Text(
                "${item.name.ifBlank { "未命名" }} · 点按关闭",
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
            )
        }
    }
}

private val PendingField.label: String
    get() = when (this) {
        PendingField.CATEGORY -> "品类"
        PendingField.NAME -> "名称"
        PendingField.SEASON -> "季节"
    }

/**
 * 待确认角度图条（Issue #271）：多图才显示，点一张设为封面，
 * 封面带蜜桃粉描边与「封面」小标，角度说明写在图下。
 * 缩略图文件按封面路径同目录的哈希命名派生，与照片三档落盘口径一致。
 */
@Composable
private fun PendingPhotoStrip(item: PendingItem, onSetCover: (String) -> Unit) {
    val colors = LocalWenwenColors.current
    Text(
        "角度图 ${item.photos.size} 张，点一张设为封面",
        style = WenwenTokens.Typography.caption,
        color = colors.textSecondary,
    )
    Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
    ) {
        item.photos.sortedBy { it.sortOrder }.forEach { photo ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(WenwenTokens.PendingConfirm.pendingPhotoStripSize)
                        .clip(RoundedCornerShape(WenwenTokens.PendingConfirm.pendingPhotoStripCornerRadius))
                        .background(colors.photoBackdrop)
                        .border(
                            width = if (photo.isCover) WenwenTokens.PendingConfirm.pendingPhotoStripSize2 else 1.dp,
                            color = if (photo.isCover) {
                                colors.accentPink
                            } else {
                                colors.iconBackground
                            },
                            shape = RoundedCornerShape(WenwenTokens.PendingConfirm.pendingPhotoStripCornerRadius),
                        )
                        .clickable(role = Role.Button) { onSetCover(photo.hash) }
                        .semantics {
                            contentDescription = buildString {
                                append(photo.caption ?: "角度图")
                                append(if (photo.isCover) "，当前封面" else "，点按设为封面")
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val thumbFile = item.photoPath?.let { path ->
                        java.io.File(path).parentFile?.let { dir ->
                            java.io.File(dir, "${photo.hash}-thumb.webp")
                        }
                    }
                    val bitmap = rememberAsyncPhotoByFile(
                        photoHash = photo.hash,
                        file = thumbFile,
                        variant = PhotoVariant.Thumbnail200,
                    )
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_dress),
                            contentDescription = null,
                            tint = colors.accentCamel,
                            modifier = Modifier.size(WenwenTokens.PendingConfirm.pendingPhotoStripSize24),
                        )
                    }
                    if (photo.isCover) {
                        Text(
                            "封面",
                            style = WenwenTokens.Typography.nano,
                            color = colors.textPrimary,
                            modifier = Modifier.align(Alignment.BottomCenter)
                                .background(colors.accentPink)
                                .padding(horizontal = WenwenTokens.Spacing.tinyGap),
                        )
                    }
                }
                Spacer(Modifier.height(WenwenTokens.Spacing.tinyGap))
                Text(
                    photo.caption ?: "",
                    style = WenwenTokens.Typography.nano,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(WenwenTokens.PendingConfirm.pendingPhotoStripWidth),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun PendingForm(
    item: PendingItem,
    onRetake: () -> Unit,
    onPhotoZoom: () -> Unit,
    onCropRotate: (() -> Unit)? = null,
    onCategoryPick: (Category, com.wenwen.wardrobe.domain.model.Subcategory?) -> Unit,
    onNameChange: (String) -> Unit,
    onTagParamsChange: (com.wenwen.wardrobe.domain.model.ItemTagParams) -> Unit,
    onSeason: (Season) -> Unit,
    onSetCover: (String) -> Unit = {},
    onAcceptField: (PendingField) -> Unit = {},
    onSkip: () -> Unit = {},
) {
    val colors = LocalWenwenColors.current
    var showCategorySheet by remember(item.id) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth()) {
        Box(
            Modifier.width(WenwenTokens.PendingConfirm.pendingFormWidth).height(WenwenTokens.PendingConfirm.pendingFormHeight)
                .clip(WenwenTokens.Radius.smallSurface)
                .background(colors.productCardBackground)
                .clickable(role = Role.Button) { onPhotoZoom() }
                .semantics { contentDescription = "${item.name}的照片，点按放大" },
            contentAlignment = Alignment.Center,
        ) {
            val bitmap = rememberAsyncPhotoByFile(
                photoHash = item.photoHash,
                file = item.photoPath?.let { java.io.File(it) },
                variant = PhotoVariant.List600,
            )
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "${item.name}的照片",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        painter = painterResource(R.drawable.ic_dress),
                        contentDescription = null,
                        tint = colors.accentCamel,
                        modifier = Modifier.size(WenwenTokens.PendingConfirm.pendingFormSize),
                    )
                    Spacer(Modifier.height(WenwenTokens.Spacing.pageMargin))
                    Text(
                        item.name,
                        style = WenwenTokens.Typography.micro,
                        color = colors.textSecondary,
                    )
                }
            }
        }
        Spacer(Modifier.width(WenwenTokens.Spacing.contentGap))
        Column(Modifier.weight(1f)) {
            // 识别行允许两行：上身照识别行在 361dp 下单行会截断末字（Issue #311）。
            Text(
                item.aiLine,
                style = WenwenTokens.Typography.body
                    .copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                maxLines = 2,
            )
            Spacer(Modifier.height(WenwenTokens.Spacing.tinyGap))
            // 去置信百分比（Issue #234）：只说请核对，不给数字。
            Text(
                (when {
                        item.aiLine.startsWith("手动添加") -> "没走识别，填完三项就能入库"
                        item.cloneOfItemId != null -> "信息已照原品填好，改完确认入库"
                        item.isLowConfidence -> "有拿不准的地方，已标请核对"
                        else -> "识别结果请核对"
                    }) +
                    if (item.isDemoRecognition) " · 演示识别" else "",
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
            )
            if (item.lowConfidenceReason != null) {
                Spacer(Modifier.height(WenwenTokens.Spacing.inlineGap))
                Text(
                    item.lowConfidenceReason,
                    style = WenwenTokens.Typography.caption,
                    color = colors.accentCamel,
                )
            }
            // 裁剪旋转真入口（Issue #338）：宿主接了变换且本件有照片才显示，
            // 四个 chip 在 361dp 下换行，不挤压照片与字段。
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                FlowChip(label = "重拍", selected = false, onClick = onRetake)
                if (onCropRotate != null) {
                    FlowChip(label = "裁剪旋转", selected = false, onClick = onCropRotate)
                }
                FlowChip(label = "放大", selected = false, onClick = onPhotoZoom)
                FlowChip(label = "跳过这件", selected = false, onClick = onSkip)
            }
        }
    }
    if (item.photos.size > 1) {
        Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
        PendingPhotoStrip(item = item, onSetCover = onSetCover)
    }
    Spacer(Modifier.height(WenwenTokens.Spacing.inlineGap))
    Row(
        Modifier.fillMaxWidth().height(WenwenTokens.PendingConfirm.pendingFormHeight48)
            .clip(WenwenTokens.Radius.cardSmall)
            .background(colors.surface)
            .border(1.dp, colors.iconBackground, WenwenTokens.Radius.cardSmall)
            .clickable(role = Role.Button) { showCategorySheet = true }
            .semantics { contentDescription = "品类，${item.categoryLabel}，点开拉框更换" }
            .padding(horizontal = WenwenTokens.Spacing.contentGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RequiredLabel(
            "品类（必填）",
            uncertain = PendingField.CATEGORY in item.unverifiedRequiredFields,
        )
        Spacer(Modifier.width(WenwenTokens.Spacing.looseGap))
        Text(
            item.categoryLabel,
            style = WenwenTokens.Typography.body
                .copy(fontWeight = FontWeight.Medium),
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(WenwenTokens.PendingConfirm.pendingFormSize18),
        )
        if (PendingField.CATEGORY in item.unverifiedRequiredFields) {
            AcceptChip("品类（必填）") { onAcceptField(PendingField.CATEGORY) }
        }
    }
    if (item.category == null) {
        Spacer(Modifier.height(WenwenTokens.Spacing.tinyGap))
        Text(
            "品类还没选，选完就能入库；暂不确定可以先跳过这件",
            style = WenwenTokens.Typography.caption,
            color = colors.accentCamel,
        )
    }
    Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
    Row(
        Modifier.fillMaxWidth().height(WenwenTokens.PendingConfirm.pendingFormHeight48)
            .clip(WenwenTokens.Radius.cardSmall)
            .background(colors.surface)
            .border(1.dp, colors.iconBackground, WenwenTokens.Radius.cardSmall)
            .padding(horizontal = WenwenTokens.Spacing.contentGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RequiredLabel(
            "名称（必填）",
            uncertain = PendingField.NAME in item.unverifiedRequiredFields,
        )
        Spacer(Modifier.width(WenwenTokens.Spacing.looseGap))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (item.name.isEmpty()) {
                Text(
                    "给这件起个名字",
                    style = WenwenTokens.Typography.body,
                    color = colors.textSecondary,
                )
            }
            BasicTextField(
                value = item.name,
                onValueChange = onNameChange,
                singleLine = true,
                textStyle = WenwenTokens.Typography.body.copy(
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                ),
                cursorBrush = SolidColor(colors.accentCamel),
                modifier = Modifier.fillMaxWidth()
                    .semantics { contentDescription = "名称，必填，最长 30 字" },
            )
        }
        if (PendingField.NAME in item.unverifiedRequiredFields) {
            AcceptChip("名称（必填）") { onAcceptField(PendingField.NAME) }
        }
    }
    if (item.name.isBlank()) {
        Spacer(Modifier.height(WenwenTokens.Spacing.inlineGap))
        Text(
            "名称还没填，填完就能入库；暂不确定可以先跳过这件",
            style = WenwenTokens.Typography.caption,
            color = colors.accentCamel,
        )
    }
    Spacer(Modifier.height(WenwenTokens.Spacing.tinyGap))
    Row(
        horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.miniGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RequiredLabel(
            "季节（必填）",
            uncertain = PendingField.SEASON in item.unverifiedRequiredFields,
            stacked = PendingField.SEASON in item.unverifiedRequiredFields,
        )
        listOf(
            Season.SPRING to "春",
            Season.SUMMER to "夏",
            Season.AUTUMN to "秋",
            Season.WINTER to "冬",
        ).forEach { (season, label) ->
            FlowChip(
                label = label,
                selected = season in item.seasons,
                onClick = { onSeason(season) },
            )
        }
        if (PendingField.SEASON in item.unverifiedRequiredFields) {
            AcceptChip("季节（必填）") { onAcceptField(PendingField.SEASON) }
        }
    }
    if (item.seasons.isEmpty()) {
        Text(
            "季节还没选，选完就能入库；暂不确定可以先跳过这件，留在待确认",
            style = WenwenTokens.Typography.caption,
            color = colors.accentCamel,
        )
    }
    Spacer(Modifier.height(WenwenTokens.Spacing.tinyGap))
    TagParamsSection(
        params = item.tagParams,
        category = item.category,
        onChange = onTagParamsChange,
    )
    if (showCategorySheet) {
        CategorySubcategorySheet(
            currentCategory = item.category,
            currentSubcategory = item.tagParams?.subcategory,
            onPick = { category, subcategory ->
                showCategorySheet = false
                onCategoryPick(category, subcategory)
            },
            onDismiss = { showCategorySheet = false },
        )
    }
}

/**
 * 必填行内标签（Issue #298 一屏）：请核对就近标在行内，不另占一行。
 * 季节行还要放四季胶囊与核对无误按钮，361dp 内单行标签会把按钮
 * 挤出右缘；不确定时标签改两行叠排（行高仍由 44dp 胶囊决定，
 * 不增高），按钮完整显示、触摸目标不缩。
 */
@Composable
private fun RequiredLabel(text: String, uncertain: Boolean, stacked: Boolean = false) {
    val colors = LocalWenwenColors.current
    if (stacked) {
        Column(
            modifier = Modifier.semantics {
                contentDescription = "$text，不确定，请核对"
            },
        ) {
            Text(
                text.substringBefore("（"),
                style = WenwenTokens.Typography.caption
                    .copy(fontWeight = FontWeight.SemiBold),
                color = colors.accentCamel,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                "请核对",
                style = WenwenTokens.Typography.caption
                    .copy(fontWeight = FontWeight.SemiBold),
                color = colors.accentCamel,
                maxLines = 1,
                softWrap = false,
            )
        }
        return
    }
    Text(
        text.substringBefore("（") + if (uncertain) " · 请核对" else " · 必填",
        style = WenwenTokens.Typography.caption.copy(
            fontWeight = if (uncertain) FontWeight.SemiBold else FontWeight.Normal,
        ),
        color = if (uncertain) colors.accentCamel else colors.textSecondary,
        maxLines = 1,
        modifier = Modifier.semantics {
            contentDescription = if (uncertain) "$text，不确定，请核对" else text
        },
    )
}

/**
 * 接受原值（Issue #296）：核对无误不改值，点按记已核对，
 * 这件才进批量确认 ready；也可以直接改值或跳过这件。触摸不小于 44dp。
 */
@Composable
private fun AcceptChip(text: String, onAccept: () -> Unit) {
    val colors = LocalWenwenColors.current
    Box(
        Modifier.height(WenwenTokens.Spacing.minTouchTarget)
            .clip(WenwenTokens.Radius.capsule)
            .background(colors.surface)
            .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule)
            .clickable(role = Role.Button) { onAccept() }
            .semantics { contentDescription = "$text 核对无误，接受原值" }
            .padding(horizontal = WenwenTokens.Spacing.compactGap),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "核对无误",
            style = WenwenTokens.Typography.caption
                .copy(fontWeight = FontWeight.SemiBold),
            color = colors.accentCamel,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun PendingConfirmLightPreview() {
    WenwenWardrobeTheme(darkTheme = false) { PendingConfirmScreen(onBack = {}, initialState = demoPendingState) }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun PendingConfirmDarkPreview() {
    WenwenWardrobeTheme(darkTheme = true) { PendingConfirmScreen(onBack = {}, initialState = demoPendingState) }
}
