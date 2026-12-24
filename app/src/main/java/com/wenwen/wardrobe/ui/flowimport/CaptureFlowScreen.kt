package com.wenwen.wardrobe.ui.flowimport

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.notice.ForwardTopNoticeAuto
import com.wenwen.wardrobe.ui.components.PhotoVariant
import com.wenwen.wardrobe.ui.components.rememberAsyncPhotoByFile
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.components.WenwenSecondaryHeader

/**
 * 16 录入过程。最近一张大图预览可删除重拍，连拍计数，已拍缩略图可移除，
 * 快门 56dp，相册/重拍次级。结束进汇总，退出存草稿，权限拒绝改相册导入，
 * 部分失败汇总保留成功件。
 *
 * 几何按 FLOW 元素契约（361x800）：取景框 y92–470、缩略图 y512–592、
 * 快门 y620–676、主按钮 y700。标注版写快门 72dp 与契约 56dp 冲突，
 * 本实现按契约 56dp，冲突在 PR 里登记待裁决。
 * 缺素材登记：设计图衣架/上衣线稿不在 assets/icons 共享集，
 * 衣物占位用共享集 dress 语义图标，形状差待补齐，不冒充。
 * 预览区亮暗都保持深色，照片卡容器跟随主题令牌（Issue #369 暗色暖黑），照片不随暗色变暗，不写死色值。
 * 导航接线见 WenwenApp（Issue #85 串行补齐）。
 */
@Composable
fun CaptureFlowScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialState: CaptureUiState = CaptureUiState.Loading,
    onAlbumImport: () -> Unit = {},
    onFinish: (IntakeSummary) -> Unit = {},
    onSaveDraft: (FlowImportDraft) -> Unit = {},
    onRetryOpenCamera: () -> Unit = {},
    onShotCaptured: (CapturedShot) -> Unit = {},
    onGoPending: (IntakeSummary) -> Unit = {},
    /**
     * 真数据模式（Refs #57 线 C）：宿主持有队列真源并启动系统相机/相册，
     * 页面镜像显示。为空时保持演示行为，截图基准不变。
     */
    externalShots: List<CapturedShot>? = null,
    cameraDenied: Boolean? = null,
    onShutterRequest: (() -> Unit)? = null,
    onRemoveShot: ((CapturedShot) -> Unit)? = null,
    onRetryFailedExternal: (() -> Unit)? = null,
    /** 汇总提交：宿主写 Room/入队后回结果汇总，传 null 表示提交失败保留本页。 */
    onFinishRequest: ((IntakeSummary, (IntakeSummary?) -> Unit) -> Unit)? = null,
    showRetryCamera: Boolean = false,
    /**
     * 识别失败手动出口（Issue #299）：失败件不重试识别，
     * 用这张照片进一屏空表单自己填。为空不显示，不假装可填。
     */
    onManualFillFailed: ((CapturedShot) -> Unit)? = null,
    /** 永久拒绝（Issue #312）：不再弹权限框，横幅给去设置开启出口。 */
    cameraPermanentlyDenied: Boolean = false,
    /** 相机打不开（无相机应用等），与权限被拒分开提示，不冒充权限问题。 */
    cameraUnavailable: Boolean = false,
    onOpenCameraSettings: () -> Unit = {},
    /** 宿主导入汇总（压缩包导入），跳页后仍可见。 */
    notice: String? = null,
) {
    val colors = LocalWenwenColors.current
    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var statusText by remember { mutableStateOf<String?>(null) }
    var summary by remember { mutableStateOf<IntakeSummary?>(null) }
    // 重拍目标（Issue #237）：新照片到达才删旧的，取消/失败保留原图。
    var retakeTargetId by remember { mutableStateOf<String?>(null) }
    var retakeKnownIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var permissionDenied by remember {
        mutableStateOf(initialState is CaptureUiState.CameraDenied)
    }
    val controller = remember(initialState) {
        when (initialState) {
            is CaptureUiState.Content ->
                FlowImportController(initialState.shots, initialState.source)
            else -> FlowImportController()
        }
    }
    // 控制器是普通类，界面靠版本号刷新。
    var version by remember { mutableStateOf(0) }
    var committing by remember { mutableStateOf(false) }
    LaunchedEffect(externalShots) {
        if (externalShots != null) {
            controller.syncExternal(externalShots)
            version++
            val target = retakeTargetId
            if (target != null &&
                externalShots.any { it.id != target && it.id !in retakeKnownIds }
            ) {
                externalShots.firstOrNull { it.id == target }?.let { old ->
                    onRemoveShot?.invoke(old)
                    controller.removeShot(old.id)
                }
                retakeTargetId = null
                statusText = "已重拍，旧的已删除"
                version++
            }
        }
    }
    LaunchedEffect(cameraDenied) {
        if (cameraDenied != null) permissionDenied = cameraDenied
    }
    fun refresh(message: String? = null) {
        version++
        if (message != null) statusText = message
    }

    Column(
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = WenwenTokens.Spacing.pageMargin)
            .padding(bottom = navigationBarBottom + WenwenTokens.Capture.contentBottomPadding),
    ) {
        WenwenSecondaryHeader(
            title = "连拍录入",
            subtitle = "拍一件，点快门；可连拍多件",
            onBack = {
                if (summary == null && controller.needsDraftOnExit) {
                    onSaveDraft(controller.toDraft())
                    statusText = "已存草稿，下次进来接着拍"
                }
                onBack()
            },
        )

        when {
            initialState is CaptureUiState.Loading -> {
                FlowMessageCard("正在打开相机…", null) {}
            }
            initialState is CaptureUiState.Error -> {
                FlowMessageCard(initialState.message, "重新打开") {
                    onRetryOpenCamera()
                    statusText = "正在重新打开相机，已拍的保留"
                }
            }
            summary != null -> {
                CaptureSummary(
                    summary = summary!!,
                    onRetryFailed = {
                        summary = null
                        if (onRetryFailedExternal != null) {
                            onRetryFailedExternal()
                            refresh("只重试失败件，成功件保留")
                        } else {
                            val retried = controller.retryFailed()
                            refresh("只重试失败的 $retried 件，成功件保留")
                        }
                    },
                    onGoPending = { onGoPending(summary!!) },
                    onManualFillFailed = onManualFillFailed?.let { manual ->
                        { shot: CapturedShot ->
                            // 先清汇总快照：手动填成功后这一件离开草稿，
                            // 返回本页不再看到旧失败行；没成功草稿还在。
                            summary = null
                            manual(shot)
                        }
                    },
                )
            }
            else -> {
                // version 参与读取，控制器变化后重组。
                val shots = if (version >= 0) controller.shots else emptyList()
                // 相机被拒只降级快门（Issue #312）：横幅非阻断，
                // 已拍预览、移除、失败重试和确认按钮照常可用。
                if (permissionDenied || cameraUnavailable) {
                    FlowMessageCard(
                        when {
                            cameraUnavailable ->
                                "相机打不开，已拍的 ${shots.size} 件保留。" +
                                    "可以从相册批量导入，或先确认已拍的。"
                            cameraPermanentlyDenied ->
                                "相机权限已关闭，已拍的 ${shots.size} 件保留。" +
                                    "可以从相册批量导入，或先确认已拍的；" +
                                    "想继续拍，去设置里开启相机。"
                            else ->
                                "相机用来拍衣服录入，已拍的 ${shots.size} 件保留。" +
                                    "不开相机也能从相册批量导入，或先确认已拍的。"
                        },
                        "从相册批量导入",
                    ) {
                        if (committing) {
                            statusText = "正在入库，等这一批处理完再选照片"
                        } else {
                            retakeTargetId = null
                            onAlbumImport()
                            statusText = "已切换到相册批量导入，已拍的保留"
                        }
                    }
                    if (!committing && permissionDenied && !cameraUnavailable) {
                        Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
                        if (cameraPermanentlyDenied) {
                            FlowSecondaryButton("去设置开启相机", onClick = {
                                onOpenCameraSettings()
                                statusText = "在设置里开启相机后回来，已拍的保留"
                            })
                        } else if (showRetryCamera) {
                            FlowSecondaryButton("重新申请相机权限", onClick = {
                                onRetryOpenCamera()
                                statusText = "正在申请相机权限，已拍的保留"
                            })
                        }
                    }
                    Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                }
                if ((initialState as? CaptureUiState.Content)?.draftRestored == true) {
                    ForwardTopNoticeAuto("草稿已恢复，接着上次的拍")
                }
                LatestShotPreview(
                    shot = shots.lastOrNull(),
                    onDeleteLatest = {
                        val latest = shots.lastOrNull()
                        if (!committing && latest != null) {
                            onRemoveShot?.invoke(latest)
                            if (controller.removeShot(latest.id)) {
                                refresh("已删除${latest.label}")
                            }
                        }
                    },
                )
                Spacer(Modifier.height(WenwenTokens.Capture.spacerHeight13))
                Text(
                    if (shots.isEmpty()) {
                        "还没拍，先拍一件常穿的"
                    } else {
                        "已拍 ${shots.size} 件 · 识别中 ${controller.recognizingCount} 件"
                    },
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(WenwenTokens.Capture.spacerHeight9))
                ThumbnailRow(
                    shots = shots,
                    onRemove = { shot ->
                        if (!committing) {
                            onRemoveShot?.invoke(shot)
                            if (controller.removeShot(shot.id)) {
                                refresh("已移除${shot.label}")
                            }
                        }
                    },
                    onAdd = {
                        retakeTargetId = null
                        if (!committing) {
                            onAlbumImport()
                            statusText = "从相册选多张，一次导入多件"
                        }
                    },
                )
                // 质检软提示（Issue #336）：不阻塞识别，逐件明示，
                // 可以继续确认，也可以移除这一件换图。
                shots.filter { it.qualityWarning != null }.forEach { shot ->
                    Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
                    QualityNoticeCard("${shot.label}：${shot.qualityWarning}")
                }
                // 近似图提示（Issue #337）：可能和已有照片同一件，
                // 不自动合并覆盖，朋友选继续录入或移除这张。
                var dismissedNearDuplicate by remember {
                    mutableStateOf<Set<String>>(emptySet())
                }
                shots.filter {
                    it.nearDuplicateWarning != null &&
                        it.id !in dismissedNearDuplicate
                }.forEach { shot ->
                    Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
                    QualityNoticeCard(
                        "${shot.label}：${shot.nearDuplicateWarning}",
                    )
                    Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.looseGap),
                    ) {
                        Box(Modifier.weight(1f)) {
                            FlowSecondaryButton(
                                text = "继续录入",
                                onClick = {
                                    dismissedNearDuplicate =
                                        dismissedNearDuplicate + shot.id
                                },
                            )
                        }
                        Box(Modifier.weight(1f)) {
                            FlowSecondaryButton(
                                text = "移除这张",
                                onClick = {
                                    if (!committing) {
                                        onRemoveShot?.invoke(shot)
                                        if (controller.removeShot(shot.id)) {
                                            refresh("已移除${shot.label}")
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
                // 质检硬拦截：识别前挡下，原因明示，只能移除换图，不给重试。
                shots.filter { it.qualityHardFailure }.forEach { shot ->
                    Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
                    QualityNoticeCard(
                        "${shot.label}：${shot.failureReason ?: "这张照片用不了"}" +
                            "移除这一件后换一张。",
                    )
                }
                if (controller.hasFailure && onManualFillFailed != null) {
                    Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
                    controller.failedShots.filterNot { it.qualityHardFailure }
                        .forEach { shot ->
                        FlowSecondaryButton(
                            text = "${shot.label}识别失败，手动填这一件",
                            onClick = { onManualFillFailed(shot) },
                        )
                        Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                    }
                }
                if (controller.failedShots.any { !it.qualityHardFailure }) {
                    Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
                    FlowMessageCard(
                        "${controller.failedShots.count { !it.qualityHardFailure }} 件没识别成功，成功件已保留，只重试失败件。",
                        "只重试失败件",
                    ) {
                        if (onRetryFailedExternal != null) {
                            onRetryFailedExternal()
                            refresh("只重试失败件，成功件保留")
                        } else {
                            val retried = controller.retryFailed()
                            refresh("只重试失败的 $retried 件，成功件保留")
                        }
                    }
                }
                Spacer(Modifier.height(WenwenTokens.Capture.spacerHeight28))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextAction("相册", Modifier.weight(1f)) {
                        retakeTargetId = null
                        if (!committing) {
                            onAlbumImport()
                            statusText = "从相册选多张，一次导入多件"
                        }
                    }
                    ShutterButton(enabled = !committing) {
                        // 普通拍摄先清重拍目标：重拍取消后残留目标会误删原图。
                        retakeTargetId = null
                        if (cameraUnavailable) {
                            statusText = "相机打不开，从相册批量导入，或先确认已拍的"
                        } else if (permissionDenied) {
                            // 被拒后快门不反复弹权限框（codex 终审 P1）：
                            // 重新申请只走横幅按钮，永久拒绝去设置。
                            statusText = if (cameraPermanentlyDenied) {
                                "相机权限已关闭，点上面去设置开启，或从相册导入"
                            } else {
                                "相机权限没开，点上面重新申请，或从相册导入"
                            }
                        } else if (onShutterRequest != null) {
                            onShutterRequest()
                            statusText = "正在打开相机，拍完自动接着录"
                        } else {
                            val next = controller.shotCount + 1
                            val shot = CapturedShot(
                                id = "shot-new-$next-${version}",
                                label = "第${next}件",
                            )
                            controller.capture(shot)
                            onShotCaptured(shot)
                            refresh("已拍第 $next 件，识别中")
                        }
                    }
                    TextAction(
                        "重拍",
                        Modifier.weight(1f),
                    ) {
                        val latest = controller.shots.lastOrNull()
                        if (committing) {
                            // 入库中不重拍。
                        } else if (latest == null) {
                            statusText = "还没拍，先点快门拍一件"
                        } else if (cameraUnavailable) {
                            statusText = "相机打不开，原图保留，可以从相册添加后再移除这张"
                        } else if (permissionDenied) {
                            statusText = if (cameraPermanentlyDenied) {
                                "相机权限已关闭，原图保留，去设置开启后再重拍"
                            } else {
                                "相机权限没开，原图保留，点上面重新申请后再重拍"
                            }
                        } else if (onShutterRequest != null) {
                            retakeTargetId = latest.id
                            retakeKnownIds = controller.shots.map { it.id }.toSet()
                            onShutterRequest()
                            statusText = "重拍${latest.label}，拍到新的才删旧的，取消保留原图"
                        } else {
                            val next = controller.shotCount + 1
                            val shot = CapturedShot(
                                id = "shot-new-$next-${version}",
                                label = latest.label,
                            )
                            controller.removeShot(latest.id)
                            controller.capture(shot)
                            onShotCaptured(shot)
                            refresh("已重拍${latest.label}")
                        }
                    }
                }
                Spacer(Modifier.height(WenwenTokens.Spacing.sectionGap))
                FlowPrimaryButton(
                    text = if (committing) {
                        "正在进待确认…"
                    } else {
                        "拍完了，去确认（${shots.size}）"
                    },
                    enabled = shots.isNotEmpty() && !committing &&
                        (externalShots == null || controller.recognizingCount == 0),
                    onClick = {
                        val result = controller.finish()
                        if (onFinishRequest != null) {
                            committing = true
                            statusText = "正在进待确认：高置信到总览一键确认"
                            onFinishRequest(result) { committed ->
                                committing = false
                                if (committed == null) {
                                    statusText = "进待确认没成功，照片和已拍的都保留，再试一次"
                                } else {
                                    summary = committed
                                    onFinish(committed)
                                    statusText = "待确认 ${committed.pending.size} 件，" +
                                        "失败 ${committed.failed.size} 件"
                                }
                            }
                        } else {
                            summary = result
                            onFinish(result)
                            statusText = "待确认 ${result.pending.size} 件，" +
                                "失败 ${result.failed.size} 件"
                        }
                    },
                )
                if (externalShots != null && controller.recognizingCount > 0) {
                    Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                    Text(
                        "还有 ${controller.recognizingCount} 件在处理，处理完就能确认",
                        style = WenwenTokens.Typography.caption,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
        ForwardTopNoticeAuto(notice ?: statusText)
    }
}

/**
 * 最近一张预览（Issue #237）：真照片大图显示，无照片诚实空态，
 * 不假装实时取景。删除只删最近一张，重拍在快门行。
 */
@Composable
private fun LatestShotPreview(shot: CapturedShot?, onDeleteLatest: () -> Unit) {
    val colors = LocalWenwenColors.current
    Box(
        Modifier.fillMaxWidth().height(WenwenTokens.Capture.latestShotPreviewHeight)
            .clip(WenwenTokens.Radius.cardLarge)
            .background(WenwenTokens.darkColors.surface)
            .semantics {
                contentDescription = if (shot == null) {
                    "还没拍，点快门打开系统相机"
                } else {
                    "最近一张预览，${shot.label}"
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (shot == null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    painter = painterResource(R.drawable.ic_camera),
                    contentDescription = null,
                    tint = colors.accentCamel,
                    modifier = Modifier.size(WenwenTokens.Capture.latestShotPreviewSize),
                )
                Spacer(Modifier.height(WenwenTokens.Spacing.contentGap))
                Text(
                    "还没拍，点快门打开系统相机",
                    style = WenwenTokens.Typography.caption,
                    color = WenwenTokens.darkColors.textSecondary,
                )
            }
        } else {
            val bitmap = rememberAsyncPhotoByFile(
                photoHash = shot.photoHash,
                file = shot.thumbPath?.let { java.io.File(it) },
                variant = PhotoVariant.Thumbnail200,
            )
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "${shot.label}的照片",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        painter = painterResource(R.drawable.ic_dress),
                        contentDescription = null,
                        tint = colors.accentCamel,
                        modifier = Modifier.size(WenwenTokens.Capture.latestShotPreviewSize),
                    )
                    Spacer(Modifier.height(WenwenTokens.Spacing.contentGap))
                    Text(
                        when (shot.status) {
                            ShotStatus.RECOGNIZING -> "最近一张 ${shot.label}，处理中"
                            ShotStatus.FAILED -> "最近一张 ${shot.label}，没处理成功"
                            ShotStatus.READY -> "最近一张 ${shot.label}"
                        },
                        style = WenwenTokens.Typography.caption,
                        color = WenwenTokens.darkColors.textSecondary,
                    )
                }
            }
            Box(
                Modifier.align(Alignment.TopEnd)
                    .size(WenwenTokens.Spacing.minTouchTarget)
                    .clickable(role = Role.Button, onClick = onDeleteLatest)
                    .semantics { contentDescription = "删除最近一张" },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "删除",
                    style = WenwenTokens.Typography.caption
                        .copy(fontWeight = FontWeight.SemiBold),
                    color = WenwenTokens.darkColors.textPrimary,
                )
            }
        }
    }
}

/**
 * 质检提示紧凑卡（Issue #336）：caption 字号、上下内距 10，
 * 尽量不把快门行和主按钮推离首屏；页面可滚动，主按钮仍可达。
 */
@Composable
private fun QualityNoticeCard(message: String) {
    val colors = LocalWenwenColors.current
    Box(
        Modifier.fillMaxWidth()
            .clip(WenwenTokens.Radius.cardSmall)
            .background(colors.surface)
            .border(1.dp, colors.iconBackground, WenwenTokens.Radius.cardSmall)
            .padding(horizontal = WenwenTokens.Spacing.pageMargin, vertical = WenwenTokens.Spacing.looseGap),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            message,
            style = WenwenTokens.Typography.caption,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ThumbnailRow(
    shots: List<CapturedShot>,
    onRemove: (CapturedShot) -> Unit,
    onAdd: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.looseGap),
    ) {
        shots.takeLast(3).forEach { shot ->
            Box(
                Modifier.weight(1f).height(WenwenTokens.Capture.thumbnailRowHeight)
                    .clip(WenwenTokens.Radius.smallSurface)
                    .background(colors.productCardBackground),
            ) {
                Column(
                    Modifier.fillMaxSize().padding(top = WenwenTokens.Spacing.looseGap, bottom = WenwenTokens.Spacing.inlineGap),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    when (shot.status) {
                        ShotStatus.RECOGNIZING -> CircularProgressIndicator(
                            color = colors.accentCamel,
                            modifier = Modifier.size(WenwenTokens.Capture.thumbnailRowSize),
                        )
                        ShotStatus.FAILED -> Text(
                            "失败",
                            style = WenwenTokens.Typography.caption
                                .copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary,
                        )
                        ShotStatus.READY -> {
                            val bitmap = rememberAsyncPhotoByFile(
                                photoHash = shot.photoHash,
                                file = shot.thumbPath?.let { java.io.File(it) },
                                variant = PhotoVariant.Thumbnail200,
                            )
                            if (bitmap != null) {
                                Image(
                                    bitmap = bitmap,
                                    contentDescription = "${shot.label}的照片",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(WenwenTokens.Capture.thumbnailRowSize48)
                                        .clip(RoundedCornerShape(WenwenTokens.Capture.thumbnailRowCornerRadius)),
                                )
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.ic_dress),
                                    contentDescription = null,
                                    tint = colors.accentCamel,
                                    modifier = Modifier.size(WenwenTokens.Capture.thumbnailRowSize40),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (shot.status == ShotStatus.RECOGNIZING) "识别中" else shot.label,
                        style = WenwenTokens.Typography.micro,
                        color = colors.textSecondary,
                    )
                }
                // 移除热区 44，视觉只占右上角小字。
                Box(
                    Modifier.align(Alignment.TopEnd)
                        .size(WenwenTokens.Spacing.minTouchTarget)
                        .clickable(role = Role.Button) { onRemove(shot) }
                        .semantics { contentDescription = "移除${shot.label}" },
                    contentAlignment = Alignment.TopEnd,
                ) {
                    Text(
                        "×",
                        style = WenwenTokens.Typography.body,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(end = WenwenTokens.Spacing.inlineGap, top = WenwenTokens.Spacing.microGap),
                    )
                }
            }
        }
        Box(
            Modifier.weight(1f).height(WenwenTokens.Capture.thumbnailRowHeight)
                .clip(WenwenTokens.Radius.smallSurface)
                .background(colors.surface)
                .border(1.dp, colors.iconBackground, WenwenTokens.Radius.smallSurface)
                .clickable(role = Role.Button, onClick = onAdd)
                .semantics { contentDescription = "从相册添加" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_plus),
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(WenwenTokens.Size.iconGrid),
            )
        }
    }
}

@Composable
private fun ShutterButton(enabled: Boolean, onClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    Box(
        Modifier.size(WenwenTokens.Capture.shutterButtonSize)
            .clip(CircleShape)
            .border(WenwenTokens.Capture.shutterButtonBorder, colors.textPrimary, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "快门，拍一件" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(WenwenTokens.Capture.shutterButtonSize40).clip(CircleShape).background(colors.accentPink),
        )
    }
}

@Composable
private fun TextAction(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier.height(WenwenTokens.Spacing.minTouchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = text
                this.selected = selected
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = WenwenTokens.Typography.body
                .copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
            color = colors.textPrimary,
        )
    }
}

@Composable
private fun CaptureSummary(
    summary: IntakeSummary,
    onRetryFailed: () -> Unit,
    onGoPending: () -> Unit,
    onManualFillFailed: ((CapturedShot) -> Unit)? = null,
) {
    val colors = LocalWenwenColors.current
    Column(Modifier.fillMaxWidth()) {
        FlowMessageCard(
            "拍完了：待确认 ${summary.pending.size} 件，" +
                "失败 ${summary.failed.size} 件。高置信的到总览一键确认。" +
                if (summary.hasPartialFailure) "成功件已保留，不整批回滚。" else "",
            null,
        ) {}
        Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
        if (summary.failed.isNotEmpty()) {
            summary.failed.forEach { shot ->
                Text(
                    "${shot.label}：${shot.failureReason ?: "识别失败"}，没有入库",
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(WenwenTokens.Spacing.tinyGap))
            }
            if (onManualFillFailed != null) {
                summary.failed.filterNot { it.qualityHardFailure }.forEach { shot ->
                    FlowSecondaryButton(
                        text = "${shot.label}手动填这一件",
                        onClick = { onManualFillFailed(shot) },
                    )
                    Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                }
            }
            if (summary.failed.any { !it.qualityHardFailure }) {
                FlowSecondaryButton("只重试失败件", onRetryFailed)
            }
        }
        if (summary.pending.isNotEmpty()) {
            Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
            FlowPrimaryButton(
                text = "去总览确认 ${summary.pending.size} 件",
                onClick = onGoPending,
            )
        }
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun CaptureFlowLightPreview() {
    WenwenWardrobeTheme(darkTheme = false) { CaptureFlowScreen(onBack = {}, initialState = demoCaptureState) }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun CaptureFlowDarkPreview() {
    WenwenWardrobeTheme(darkTheme = true) { CaptureFlowScreen(onBack = {}, initialState = demoCaptureState) }
}
