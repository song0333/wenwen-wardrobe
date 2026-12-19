package com.wenwen.wardrobe.ui.imports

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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme

/**
 * 06 录入页。无底栏。居中衬线标题、常穿进度卡、四宫格入口、开始连拍主按钮。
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
    /** 压缩包批量导入（Issue #144）：宿主拉起文件选择并逐张解压去重。 */
    onZipImport: (() -> Unit)? = null,
    /** Muse 标签包导入（Issue #222）：宿主选 .wenwen-muse 包整包校验进待确认。 */
    onMuseImport: (() -> Unit)? = null,
    /** Muse 包导入进行中：行内显示进度与取消。 */
    museImporting: Boolean = false,
    onCancelMuseImport: (() -> Unit)? = null,
    /** 宿主导入汇总或失败提示，显示在底部状态行。 */
    notice: String? = null,
) {
    val colors = LocalWenwenColors.current
    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var statusText by remember { mutableStateOf<String?>(null) }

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
            ImportUiState.CameraDenied -> MessageCard(
                "相机用来拍衣服录入，不开相机也能从相册批量导入。",
                "从相册批量导入",
            ) {
                if (onAlbumImport != null) {
                    onAlbumImport()
                    statusText = "从相册选多张，一次导入多件"
                } else {
                    statusText = "已切换到相册批量"
                }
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
                ProgressCard(controller)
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
                Spacer(Modifier.height(22.dp))
                EntryGrid(
                    pendingCount = controller.pendingCount,
                    onEntry = { entry ->
                        // 二级流程接线（Issue #85）：连拍/相册/拍今日穿搭进 16，
                        // 待确认进 17。真数据模式宿主按入口设来源并拉起相机/相册。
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
                Spacer(Modifier.height(12.dp))
                ZipImportRow(
                    onClick = {
                        if (onZipImport != null) {
                            onZipImport()
                        } else {
                            statusText = "选一个 zip，里面的照片一次导入"
                        }
                    },
                )
                Spacer(Modifier.height(18.dp))
                PrimaryAction(
                    text = if (controller.isComplete) "去看今日搭配" else "开始连拍",
                    onClick = {
                        if (onPrimaryAction != null && !controller.isComplete) {
                            onPrimaryAction()
                        } else if (controller.isComplete) {
                            onNavigate(WenwenRoute.Today)
                        } else {
                            onNavigate(WenwenRoute.CaptureFlow)
                        }
                    },
                )
                Spacer(Modifier.height(12.dp))
                MuseImportRow(
                    importing = museImporting,
                    onClick = {
                        if (museImporting) {
                            onCancelMuseImport?.invoke()
                        } else if (onMuseImport != null) {
                            onMuseImport()
                        } else {
                            statusText = "选 Muse 打好标签的包，导入后逐件核对"
                        }
                    },
                )
                Spacer(Modifier.height(12.dp))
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
                        statusText ?: "智能抠图 · 自动识别颜色与品类",
                        style = WenwenTokens.Typography.caption.copy(lineHeight = 16.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProgressCard(controller: ImportController) {
    val colors = LocalWenwenColors.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().height(134.dp).clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.bottomBarBorder, shape)
            .padding(horizontal = 15.dp)
            .padding(top = 21.dp, bottom = 13.dp)
            .semantics {
                contentDescription =
                    "常穿 ${controller.importedCount} / ${controller.targetCount} 件，" +
                        "已录入 ${controller.percent}%"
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
                    "常穿${controller.importedCount}/${controller.targetCount}件",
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
                        "已录入 ${controller.importedCount} 件常用单品"
                    },
                    style = WenwenTokens.Typography.caption.copy(lineHeight = 18.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "${controller.percent}%",
                    style = WenwenTokens.Typography.titleSmall.copy(
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 22.sp,
                    ),
                    color = colors.textPrimary,
                )
                Text(
                    if (controller.isComplete) "已经够用" else "继续完善",
                    style = WenwenTokens.Typography.caption.copy(lineHeight = 18.sp),
                    color = colors.textSecondary,
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        Box(
            Modifier.fillMaxWidth().height(4.dp).clip(WenwenTokens.Radius.capsule)
                .background(colors.iconBackground),
        ) {
            Box(
                Modifier.fillMaxWidth(controller.percent / 100f).fillMaxHeight()
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.accentCamel),
            )
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().height(16.dp)) {
            Text(
                if (controller.isComplete) {
                    "常穿已经录够，去看今日搭配"
                } else {
                    "建议至少录入30件，搭配更准确"
                },
                style = WenwenTokens.Typography.caption.copy(lineHeight = 16.sp),
                color = colors.textSecondary,
                maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            Text(
                "共 ${controller.importedCount} 件",
                style = WenwenTokens.Typography.caption.copy(lineHeight = 16.sp),
                color = colors.textSecondary,
            )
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

/** 压缩包导入行：与入口卡同表面样式，重复和坏图自动跳过先说清。 */
@Composable
private fun ZipImportRow(onClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().height(64.dp).clip(shape)
            .background(colors.settingsCardSurface)
            .border(1.dp, colors.bottomBarBorder, shape)
            .clickable(role = Role.Button, onClickLabel = "压缩包导入", onClick = onClick)
            .padding(horizontal = 16.dp)
            .semantics {
                contentDescription = "压缩包导入，zip 照片一次导入，重复和坏图自动跳过"
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(WenwenTokens.Radius.capsule)
                .background(colors.iconBackground),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_layers),
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "压缩包导入",
                style = WenwenTokens.Typography.titleSmall.copy(
                    fontSize = 16.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.textPrimary,
                maxLines = 1,
            )
            Text(
                "zip 照片一次导入，坏图自动跳过",
                style = WenwenTokens.Typography.caption.copy(lineHeight = 17.sp),
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Muse 标签包导入行：整包校验进待确认，低置信逐件核对先说清。 */
@Composable
private fun MuseImportRow(importing: Boolean, onClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().height(64.dp).clip(shape)
            .background(colors.settingsCardSurface)
            .border(1.dp, colors.bottomBarBorder, shape)
            .clickable(
                role = Role.Button,
                onClickLabel = if (importing) "取消导入" else "Muse 标签包导入",
                onClick = onClick,
            )
            .padding(horizontal = 16.dp)
            .semantics {
                contentDescription = if (importing) {
                    "正在导入 Muse 标签包，点按取消，已导入的留在待确认"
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
            Text(
                if (importing) "正在校验导入…点按取消" else "打好标签的包，导入后逐件核对",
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
