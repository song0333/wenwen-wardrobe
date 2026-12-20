package com.wenwen.wardrobe.ui.imports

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
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.flowimport.FlowMessageCard
import com.wenwen.wardrobe.ui.flowimport.FlowPrimaryButton
import com.wenwen.wardrobe.ui.flowimport.FlowSecondaryButton
import com.wenwen.wardrobe.ui.flowimport.MuseImportProgress
import com.wenwen.wardrobe.ui.flowimport.MuseImportStage
import com.wenwen.wardrobe.ui.flowimport.MuseImportState
import com.wenwen.wardrobe.ui.flowimport.MuseImportSummary
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.wardrobe.WardrobeFilter

/**
 * 06 录入页。无底栏。居中衬线标题、品类分布卡、标签包高亮行、四宫格入口、开始连拍主按钮。
 * 几何按设计包 v20261217 06 图实测（361x800），颜色只引用令牌。
 * 缺素材登记：设计图连拍扫描框、拍今日穿搭人像相机、待确认剪贴板不在
 * assets/icons 共享集，暂用共享集语义图标 camera/dress/check，形状差待确认后补齐，
 * 不自创图标。相册批量用 album（本次按 SVG 机械转换新增 drawable）。
 */
@Composable
fun ImportScreen(
    onBack: () -> Unit,
    onNavigate: (WenwenRoute) -> Unit = {},
    modifier: Modifier = Modifier,
    initialState: ImportUiState = ImportUiState.Loading,
    /**
     * 真数据模式（Refs #57 线 C）：宿主按入口分流来源并启动相机/相册，
     * 件数由宿主传 Room 真实值。为空保持演示导航行为，截图基准不变。
     */
    onEntrySelected: ((ImportEntry) -> Unit)? = null,
    onPrimaryAction: (() -> Unit)? = null,
    onAlbumImport: (() -> Unit)? = null,
    /** 品类分布点跳衣橱筛选（Issue #237）：宿主带筛选请求跳衣橱页。 */
    onCategorySelected: ((WardrobeFilter) -> Unit)? = null,
    /** Muse 标签包导入（Issue #222）：宿主选 .wenwen-muse 包整包校验进待确认。 */
    onMuseImport: (() -> Unit)? = null,
    /** Muse 包导入进行中：行内显示进度与取消。 */
    museImporting: Boolean = false,
    onCancelMuseImport: (() -> Unit)? = null,
    /** 标签包导入进度三阶段件数（Issue #239），为空时行内只报正在导入。 */
    museProgress: MuseImportProgress? = null,
    /** 标签包导入摘要：包详情与失败详情弹窗，宿主持有，关闭走回调。 */
    museSummary: MuseImportSummary? = null,
    onDismissMuseSummary: (() -> Unit)? = null,
    /** 摘要弹窗去待确认：宿主已刷新队列，这里只通知跳转。 */
    onMuseSummaryGoPending: (() -> Unit)? = null,
    /** 宿主导入汇总或失败提示，显示在底部状态行。 */
    notice: String? = null,
    /**
     * B 手动添加次级入口（Issue #299）：拍一张或从相册选一张，
     * 不识别直接进一屏空表单。必须有照片，不做无照片件。
     * 为空保持演示状态文案，不假装已打开相机或相册。
     */
    onManualCamera: (() -> Unit)? = null,
    onManualAlbum: (() -> Unit)? = null,
    /** 相机被拒只降级拍照入口（Issue #312），不整屏替换录入页。 */
    cameraDenied: Boolean = false,
    cameraPermanentlyDenied: Boolean = false,
    cameraUnavailable: Boolean = false,
    onRetryOpenCamera: (() -> Unit)? = null,
    onOpenCameraSettings: (() -> Unit)? = null,
) {
    val colors = LocalWenwenColors.current
    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var statusText by remember { mutableStateOf<String?>(null) }
    // 中断确认（Issue #239）：导入中点取消先确认，不直接中断。
    var showMuseInterruptConfirm by remember { mutableStateOf(false) }
    // 导入自行结束时清掉中断确认，不带进下一轮导入误弹（终审 P2）。
    LaunchedEffect(museImporting) {
        if (!museImporting) showMuseInterruptConfirm = false
    }

    Column(
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp)
            .padding(bottom = navigationBarBottom + 16.dp),
    ) {
        Spacer(Modifier.height(26.dp))
        // 顶部栏：返回、居中标题、更多
        Box(Modifier.fillMaxWidth().height(36.dp)) {
            Box(
                Modifier.align(Alignment.CenterStart)
                    .size(WenwenTokens.Spacing.minTouchTarget)
                    .semantics { contentDescription = "返回" }
                    .clickable(role = Role.Button, onClickLabel = "返回", onClick = onBack),
                contentAlignment = Alignment.CenterStart,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_left),
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                "录入衣服",
                style = WenwenTokens.Typography.titleSmall.copy(
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.textPrimary,
                modifier = Modifier.align(Alignment.Center).semantics { heading() },
            )
            Box(
                Modifier.align(Alignment.CenterEnd)
                    .size(WenwenTokens.Spacing.minTouchTarget)
                    .clickable(role = Role.Button, onClickLabel = "更多") {
                        statusText = "更多操作稍后补齐"
                    },
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_more),
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Text(
            "添加更多单品 · 建立你的衣橱",
            style = WenwenTokens.Typography.caption.copy(lineHeight = 16.sp),
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().height(16.dp),
        )
        Spacer(Modifier.height(20.dp))

        when (val state = initialState) {
            ImportUiState.Loading -> MessageCard("正在读取衣橱…", null) {}
            is ImportUiState.Error -> MessageCard(state.message, "重新读取") {
                statusText = "正在重新读取"
            }
            else -> {
                val content = when (state) {
                    ImportUiState.Empty -> ImportUiState.Content(0, 0)
                    is ImportUiState.Content -> state
                    else -> ImportUiState.Content(0, 0)
                }
                val controller = remember(content) {
                    ImportController(content.importedCount, content.pendingCount)
                }
                // 被拒横幅非阻断（Issue #312）：品类、标签包、四宫格、
                // 待确认主按钮照常可达，只提示拍照入口降级。
                if (cameraDenied || cameraUnavailable ||
                    state is ImportUiState.CameraDenied
                ) {
                    FlowMessageCard(
                        when {
                            cameraUnavailable ->
                                "相机打不开，不影响相册导入和待确认核对。"
                            cameraPermanentlyDenied ->
                                "相机权限已关闭，不影响相册导入和待确认核对；" +
                                    "想拍照录入，去设置里开启相机。"
                            else ->
                                "相机用来拍衣服录入，不开相机也能从相册批量导入，" +
                                    "待确认照常核对。"
                        },
                        "从相册批量导入",
                    ) {
                        if (onAlbumImport != null) {
                            onAlbumImport()
                            statusText = "从相册选多张，一次导入多件"
                        } else {
                            statusText = "已切换到相册批量"
                        }
                    }
                    if (!cameraUnavailable &&
                        (cameraPermanentlyDenied && onOpenCameraSettings != null ||
                            !cameraPermanentlyDenied && onRetryOpenCamera != null)
                    ) {
                        Spacer(Modifier.height(10.dp))
                        if (cameraPermanentlyDenied) {
                            FlowSecondaryButton("去设置开启相机", onClick = {
                                onOpenCameraSettings?.invoke()
                                statusText = "在设置里开启相机后回来"
                            })
                        } else {
                            FlowSecondaryButton("重新申请相机权限", onClick = {
                                onRetryOpenCamera?.invoke()
                                statusText = "正在申请相机权限"
                            })
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                CategoryCard(
                    controller = controller,
                    categoryCounts = content.categoryCounts,
                    onCategorySelected = { filter ->
                        if (onCategorySelected != null) {
                            onCategorySelected(filter)
                        } else {
                            statusText = "去衣橱看${filter.label}"
                        }
                    },
                )
                if (notice != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        notice,
                        style = WenwenTokens.Typography.caption.copy(lineHeight = 18.sp),
                        color = colors.accentCamel,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                Spacer(Modifier.height(12.dp))
                MuseImportRow(
                    importing = museImporting,
                    progress = museProgress,
                    onClick = {
                        if (museImporting) {
                            showMuseInterruptConfirm = true
                        } else if (onMuseImport != null) {
                            onMuseImport()
                        } else {
                            statusText = "选 Muse 打好标签的包，导入后逐件核对"
                        }
                    },
                )
                Spacer(Modifier.height(12.dp))
                EntryGrid(
                    pendingCount = controller.pendingCount,
                    onEntry = { entry ->
                        if (onEntrySelected != null) {
                            onEntrySelected(entry)
                        } else when (entry) {
                            ImportEntry.BURST, ImportEntry.ALBUM,
                            ImportEntry.OUTFIT_PHOTO ->
                                onNavigate(WenwenRoute.CaptureFlow)
                            ImportEntry.PENDING ->
                                onNavigate(WenwenRoute.PendingConfirm)
                        }
                    },
                )
                Spacer(Modifier.height(18.dp))
                // 待确认队列非空升第一行动（Issue #297）：先核对存量，
                // 再录新的；队列空才恢复开始连拍主按钮。
                PrimaryAction(
                    text = when {
                        controller.pendingCount > 0 ->
                            "先核对待确认 ${controller.pendingCount} 件"
                        controller.isComplete -> "去看今日搭配"
                        else -> "开始连拍"
                    },
                    onClick = {
                        when {
                            controller.pendingCount > 0 ->
                                onNavigate(WenwenRoute.PendingConfirm)
                            onPrimaryAction != null && !controller.isComplete ->
                                onPrimaryAction()
                            controller.isComplete ->
                                onNavigate(WenwenRoute.Today)
                            else -> onNavigate(WenwenRoute.CaptureFlow)
                        }
                    },
                )
                Spacer(Modifier.height(12.dp))
                // B 手动添加次级入口（Issue #299）：不抢主按钮，
                // 拍或选一张进空表单自己填，不走识别。
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FlowSecondaryButton(
                        text = "手动添加 · 拍一张",
                        onClick = {
                            if (onManualCamera != null) {
                                onManualCamera()
                            } else {
                                statusText = "拍一张，自己填品类、名称、季节"
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    FlowSecondaryButton(
                        text = "手动添加 · 选一张",
                        onClick = {
                            if (onManualAlbum != null) {
                                onManualAlbum()
                            } else {
                                statusText = "从相册选一张，自己填品类、名称、季节"
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth().height(16.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (statusText == null) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ai_sparkle),
                            contentDescription = null,
                            tint = colors.accentPink,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        statusText ?: "照片进待确认，逐件核对标签",
                        style = WenwenTokens.Typography.caption.copy(lineHeight = 16.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
    if (showMuseInterruptConfirm && museImporting) {
        MuseInterruptConfirmDialog(
            progress = museProgress,
            onContinue = { showMuseInterruptConfirm = false },
            onInterrupt = {
                showMuseInterruptConfirm = false
                onCancelMuseImport?.invoke()
            },
        )
    }
    museSummary?.let { summary ->
        MuseSummaryDialog(
            summary = summary,
            onDismiss = { onDismissMuseSummary?.invoke() },
            onGoPending = if (onMuseSummaryGoPending != null &&
                (summary.queued > 0 || summary.alreadyImported)
            ) {
                {
                    onDismissMuseSummary?.invoke()
                    onMuseSummaryGoPending.invoke()
                }
            } else {
                null
            },
            onReselect = if (onMuseImport != null &&
                (summary.failures.isNotEmpty() ||
                    summary.state == MuseImportState.REJECTED)
            ) {
                {
                    onDismissMuseSummary?.invoke()
                    onMuseImport.invoke()
                }
            } else {
                null
            },
        )
    }
}

@Composable
private fun CategoryCard(
    controller: ImportController,
    categoryCounts: Map<WardrobeFilter, Int>,
    onCategorySelected: (WardrobeFilter) -> Unit,
) {
    val colors = LocalWenwenColors.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().height(134.dp).clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.bottomBarBorder, shape)
            .padding(horizontal = 15.dp)
            .padding(top = 16.dp, bottom = 12.dp)
            .semantics {
                contentDescription = "衣橱共 ${controller.importedCount} 件，点品类去衣橱看"
            },
    ) {
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(WenwenTokens.Radius.capsule)
                    .background(colors.iconBackground),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_wardrobe),
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    "衣橱共${controller.importedCount}件",
                    style = WenwenTokens.Typography.titleSmall.copy(
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 22.sp,
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                )
                Text(
                    if (controller.importedCount == 0) {
                        "先录常穿的，不用一次录完"
                    } else {
                        "点品类去衣橱看这一类"
                    },
                    style = WenwenTokens.Typography.caption.copy(lineHeight = 18.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.weight(1f))
            if (controller.pendingCount > 0) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "${controller.pendingCount}",
                        style = WenwenTokens.Typography.titleSmall.copy(
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 22.sp,
                        ),
                        color = colors.textPrimary,
                    )
                    Text(
                        "件待确认",
                        style = WenwenTokens.Typography.caption.copy(lineHeight = 18.sp),
                        color = colors.textSecondary,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            WardrobeFilter.entries.filter { it != WardrobeFilter.ALL }.forEach { filter ->
                val count = categoryCounts[filter] ?: 0
                Box(
                    Modifier.weight(1f).height(44.dp)
                        .clip(WenwenTokens.Radius.capsule)
                        .background(colors.iconBackground)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "去衣橱看${filter.label}",
                        ) { onCategorySelected(filter) }
                        .semantics {
                            contentDescription = "${filter.label} $count 件，去衣橱看${filter.label}"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "${filter.label} $count",
                        style = WenwenTokens.Typography.caption.copy(
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 16.sp,
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun EntryGrid(pendingCount: Int, onEntry: (ImportEntry) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ImportEntry.entries.chunked(2).forEach { rowEntries ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                rowEntries.forEach { entry ->
                    EntryCard(
                        entry = entry,
                        badgeCount = if (entry == ImportEntry.PENDING) pendingCount else 0,
                        onClick = { onEntry(entry) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun EntryCard(
    entry: ImportEntry,
    badgeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    val shape = RoundedCornerShape(16.dp)
    val iconRes = when (entry) {
        ImportEntry.BURST -> R.drawable.ic_camera
        ImportEntry.ALBUM -> R.drawable.ic_album
        ImportEntry.OUTFIT_PHOTO -> R.drawable.ic_dress
        ImportEntry.PENDING -> R.drawable.ic_check
    }
    Box(
        modifier.height(199.dp).clip(shape)
            .background(colors.settingsCardSurface)
            .border(1.dp, colors.bottomBarBorder, shape)
            .clickable(role = Role.Button, onClickLabel = entry.title, onClick = onClick)
            .semantics {
                contentDescription = "${entry.title}，${entry.line1}，${entry.line2}" +
                    if (badgeCount > 0) "，$badgeCount 件待确认" else ""
            },
    ) {
        Column(
            Modifier.fillMaxWidth().padding(top = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(58.dp).clip(WenwenTokens.Radius.capsule)
                    .background(colors.iconBackground),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                entry.title,
                style = WenwenTokens.Typography.titleSmall.copy(
                    fontSize = 19.sp,
                    lineHeight = 24.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.textPrimary,
                maxLines = 1,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                entry.line1,
                style = WenwenTokens.Typography.caption.copy(lineHeight = 19.sp),
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Text(
                entry.line2,
                style = WenwenTokens.Typography.caption.copy(lineHeight = 19.sp),
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
        if (badgeCount > 0) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(10.dp)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.accentPink)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    "$badgeCount",
                    style = WenwenTokens.Typography.label.copy(lineHeight = 14.sp),
                    color = colors.textPrimary,
                )
            }
        }
        Icon(
            painter = painterResource(R.drawable.ic_arrow_right),
            contentDescription = null,
            tint = colors.accentCamel,
            modifier = Modifier.align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = 14.dp).size(16.dp),
        )
    }
}

@Composable
private fun PrimaryAction(text: String, onClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    Row(
        Modifier.fillMaxWidth().height(WenwenTokens.Size.primaryButtonHeight)
            .clip(WenwenTokens.Radius.capsule)
            .background(colors.primaryButton)
            .clickable(role = Role.Button, onClickLabel = text, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = WenwenTokens.Typography.body.copy(
                fontWeight = FontWeight.SemiBold,
                lineHeight = 20.sp,
            ),
            color = colors.onPrimaryButton,
        )
        Spacer(Modifier.width(10.dp))
        Icon(
            painter = painterResource(R.drawable.ic_arrow_right),
            contentDescription = null,
            tint = colors.onPrimaryButton,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun MessageCard(message: String, action: String?, onAction: () -> Unit) {
    val colors = LocalWenwenColors.current
    Column(
        Modifier.fillMaxWidth().clip(WenwenTokens.Radius.cardLarge)
            .background(colors.surface)
            .padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            message,
            style = WenwenTokens.Typography.body.copy(lineHeight = 22.sp),
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
        )
        if (action != null) {
            Spacer(Modifier.height(18.dp))
            PrimaryAction(action, onAction)
        }
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun ImportLightPreview() {
    WenwenWardrobeTheme(darkTheme = false) { ImportScreen(onBack = {}, initialState = demoImportState) }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun ImportDarkPreview() {
    WenwenWardrobeTheme(darkTheme = true) { ImportScreen(onBack = {}, initialState = demoImportState) }
}

/** Muse 标签包导入行（Issue #237 上移高亮）：蜜桃粉描边加推荐徽标，整包校验进待确认。 */
@Composable
private fun MuseImportRow(
    importing: Boolean,
    progress: MuseImportProgress?,
    onClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().height(72.dp).clip(shape)
            .background(colors.settingsCardSurface)
            .border(1.5.dp, colors.accentPink, shape)
            .clickable(
                role = Role.Button,
                onClickLabel = if (importing) "取消导入" else "Muse 标签包导入",
                onClick = onClick,
            )
            .padding(horizontal = 16.dp)
            .semantics {
                contentDescription = if (importing) {
                    museProgressLabel(progress) + "，点按取消，已导入的留在待确认"
                } else {
                    "Muse 标签包导入，整包校验后进待确认，低置信逐件核对"
                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(WenwenTokens.Radius.capsule)
                .background(colors.iconBackground),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_import),
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Muse 标签包导入",
                    style = WenwenTokens.Typography.titleSmall.copy(
                        fontSize = 16.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.clip(WenwenTokens.Radius.capsule)
                        .background(colors.accentPink)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        "推荐",
                        style = WenwenTokens.Typography.label.copy(lineHeight = 14.sp),
                        color = colors.textPrimary,
                    )
                }
            }
            Text(
                if (importing) {
                    museProgressLabel(progress)
                } else {
                    "打好标签的包，导入后逐件核对"
                },
                style = WenwenTokens.Typography.caption.copy(lineHeight = 17.sp),
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
        if (importing) {
            Text(
                "取消",
                style = WenwenTokens.Typography.body.copy(fontWeight = FontWeight.SemiBold),
                color = colors.accentCamel,
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** 进度文案：只报阶段和件数，不报百分比（Issue #239）。 */
internal fun museProgressLabel(progress: MuseImportProgress?): String = when {
    progress == null -> "正在导入标签包…点按取消"
    progress.stage == MuseImportStage.VALIDATING -> "正在校验标签包，整包通过才导入…"
    progress.stage == MuseImportStage.FINISHING ->
        "正在保存导入结果，已处理 ${progress.processed} 件…"
    progress.total > 0 ->
        "正在导入，已处理 ${progress.processed} / 共 ${progress.total} 件，点按取消"
    else -> "正在导入标签包…点按取消"
}

/** 中断确认（Issue #239）：说明已导入保留、重选同包可续上，再让朋友决定。 */
@Composable
private fun MuseInterruptConfirmDialog(
    progress: MuseImportProgress?,
    onContinue: () -> Unit,
    onInterrupt: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Dialog(
        onDismissRequest = onContinue,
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
                    onClick = onContinue,
                )
                .semantics { contentDescription = "关闭中断导入确认弹窗" },
            contentAlignment = Alignment.Center,
        ) {
        Column(
            Modifier.fillMaxWidth()
                .padding(horizontal = WenwenTokens.Spacing.pageMargin)
                .pointerInput(Unit) { detectTapGestures { } }
                .clip(RoundedCornerShape(18.dp))
                .background(colors.pageBackground)
                .semantics { contentDescription = "中断导入确认弹窗" }
                .padding(20.dp),
        ) {
            Text(
                "中断这次导入？",
                style = WenwenTokens.Typography.titleSmall,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                museProgressLabel(progress) +
                    "。已导入的衣服会留在待确认，下次重新选择同一个标签包可以接着导入，不会重复。",
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(18.dp))
            FlowPrimaryButton(text = "继续导入", onClick = onContinue)
            Spacer(Modifier.height(8.dp))
            FlowSecondaryButton(text = "中断导入", onClick = onInterrupt)
        }
        }
    }
}

/**
 * 导入摘要弹窗（Issue #239）：包详情只报件数不报百分比，失败逐件列名和
 * 原因并给重新选择入口，成功给去待确认入口，不自动跳转打断朋友。
 */
@Composable
private fun MuseSummaryDialog(
    summary: MuseImportSummary,
    onDismiss: () -> Unit,
    onGoPending: (() -> Unit)?,
    onReselect: (() -> Unit)?,
) {
    val colors = LocalWenwenColors.current
    val title = when {
        summary.state == MuseImportState.REJECTED -> "这个标签包没有导入"
        summary.alreadyImported -> "这个标签包已经导入过了"
        summary.failed > 0 && summary.queued > 0 -> "部分导入成功"
        summary.failed > 0 -> "这次没有导入成功"
        summary.queued > 0 -> "导入完成"
        summary.skippedDuplicates > 0 -> "这些衣服已经有了"
        else -> "标签包里没有可导入的衣服"
    }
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
                .semantics { contentDescription = "关闭标签包导入摘要弹窗" },
            contentAlignment = Alignment.Center,
        ) {
        Column(
            Modifier.fillMaxWidth()
                .padding(horizontal = WenwenTokens.Spacing.pageMargin)
                .pointerInput(Unit) { detectTapGestures { } }
                .clip(RoundedCornerShape(18.dp))
                .background(colors.pageBackground)
                .semantics { contentDescription = "标签包导入摘要弹窗" }
                .padding(20.dp),
        ) {
            Text(
                title,
                style = WenwenTokens.Typography.titleSmall,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(6.dp))
            if (summary.totalItems > 0) {
                Text(
                    "这个包共 ${summary.totalItems} 件：进待确认 ${summary.queued} 件，" +
                        "重复跳过 ${summary.skippedDuplicates} 件，没存上 ${summary.failed} 件。",
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                )
            }
            summary.message?.let { message ->
                Spacer(Modifier.height(6.dp))
                Text(
                    message,
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                )
            }
            if (summary.failures.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "没存上的衣服",
                    style = WenwenTokens.Typography.body.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Column(
                    Modifier.heightIn(max = 180.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    summary.failures.forEach { failure ->
                        Text(
                            "${failure.itemName}：${failure.reason}",
                            style = WenwenTokens.Typography.caption,
                            color = colors.textSecondary,
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            if (onGoPending != null) {
                FlowPrimaryButton(text = "去待确认核对", onClick = onGoPending)
                Spacer(Modifier.height(8.dp))
            }
            if (onReselect != null) {
                if (onGoPending == null) {
                    FlowPrimaryButton(text = "重新选择标签包", onClick = onReselect)
                } else {
                    FlowSecondaryButton(text = "重新选择标签包", onClick = onReselect)
                }
                Spacer(Modifier.height(8.dp))
            }
            FlowSecondaryButton(text = "知道了", onClick = onDismiss)
        }
        }
    }
}
