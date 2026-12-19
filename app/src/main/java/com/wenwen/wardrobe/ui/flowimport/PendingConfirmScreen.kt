package com.wenwen.wardrobe.ui.flowimport

import androidx.compose.foundation.Image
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.ui.components.PhotoVariant
import com.wenwen.wardrobe.ui.components.rememberAsyncPhotoByFile
import com.wenwen.wardrobe.ui.tagparams.CategorySubcategorySheet
import com.wenwen.wardrobe.ui.tagparams.TagParamsSection
import com.wenwen.wardrobe.ui.tagparams.categoryLabel
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme

/**
 * 17 待确认表单。拿不准才确认，必填最多三项：品类拉框、名称填框、季节胶囊
 * （Issue #144）；自动标签胶囊点开拉框改，更多参数折叠，低置信标请核对；
 * 重拍、裁剪旋转入口；跳过保留队列；
 * 确认前不参与推荐和洗牌；直入库汇总给查看并修改入口纠正。
 *
 * 几何按 FLOW 元素契约（361x800）：照片 x20–150 y92–262、字段 y282 起、
 * 主按钮 y700。缺素材登记：裁剪旋转图标不在 assets/icons 共享集，
 * 用文字胶囊入口，不拿别的图标顶替；衣物占位用共享集 dress 语义图标。
 * 照片卡亮暗都保持浅米底，固定引用 darkColors.productCardBackground 令牌。
 * 品类行点按开底部拉框，先大品类再子品类，可搜索。
 * 导航接线见 WenwenApp（Issue #85 串行补齐）。
 */
@Composable
fun PendingConfirmScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialState: PendingUiState = PendingUiState.Loading,
    onRetake: (PendingItem) -> Unit = {},
    onCropRotate: (PendingItem) -> Unit = {},
    onConfirmed: (PendingItem) -> Unit = {},
    onRetryLoad: () -> Unit = {},
    /**
     * 真数据模式（Refs #57 线 C）：宿主先写 Room，成功回调 true 后本页才出队；
     * 失败回调 false，当前件和已填选择原样保留。为空保持演示行为。
     */
    onConfirmRequest: ((PendingItem, (Boolean) -> Unit) -> Unit)? = null,
    /** 队列编辑、跳过、确认后通知宿主落盘，重启不丢。 */
    onQueueChange: ((List<PendingItem>) -> Unit)? = null,
    /**
     * 重拍失败反馈：权限拒绝、相机启动失败、重拍照片没存上时宿主传入，
     * 本页明示并给恢复操作，不只改宿主内部状态。为空不显示。
     */
    retakeNotice: String? = null,
    /** 相册替代重拍：选一张替换当前件的照片，不另录一件。 */
    onRetakeAlbum: ((PendingItem) -> Unit)? = null,
) {
    val colors = LocalWenwenColors.current
    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var statusText by remember { mutableStateOf<String?>(null) }
    val controller = remember(initialState) {
        when (initialState) {
            is PendingUiState.Content -> PendingConfirmController(initialState.items)
            is PendingUiState.Summary -> PendingConfirmController()
            else -> PendingConfirmController()
        }
    }
    var version by remember { mutableStateOf(0) }
    var showSummary by remember {
        mutableStateOf(initialState is PendingUiState.Summary)
    }
    var confirming by remember { mutableStateOf(false) }
    fun refresh(message: String? = null) {
        version++
        if (message != null) statusText = message
    }
    fun queueChanged() {
        onQueueChange?.invoke(controller.queue)
    }

    val remaining = if (version >= 0) controller.remaining else 0
    // 主按钮与跳过行固定在底部：参数区再长也不把跳过推出首屏。
    val showActions = initialState !is PendingUiState.Loading &&
        !(initialState is PendingUiState.Error && controller.current == null) &&
        !(showSummary && initialState is PendingUiState.Summary) &&
        controller.current != null
    Column(
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            )
            .padding(horizontal = WenwenTokens.Spacing.pageMargin)
            .padding(bottom = navigationBarBottom + 12.dp),
    ) {
        Spacer(Modifier.height(20.dp))
        FlowHeader(
            title = "待确认",
            subtitle = when {
                showSummary -> "入库结果，错了可以改"
                remaining > 0 -> "拿不准才要确认 · 还剩 $remaining 件"
                else -> "拿不准才要确认"
            },
            onBack = onBack,
        )
        Spacer(Modifier.height(14.dp))

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
        ) {
        when {
            initialState is PendingUiState.Loading -> {
                FlowMessageCard("正在读取待确认的件…", null) {}
            }
            initialState is PendingUiState.Error && controller.current == null -> {
                FlowMessageCard(initialState.message, "重新读取") {
                    onRetryLoad()
                    statusText = "正在重新读取，已填的选择保留"
                }
            }
            showSummary && initialState is PendingUiState.Summary -> {
                SummaryContent(
                    summary = initialState,
                    onCorrect = { item ->
                        controller.correctDirectImported(item)
                        showSummary = false
                        refresh("已把${item.name}放回待确认，改完再确认入库")
                    },
                )
            }
            controller.current == null -> {
                FlowMessageCard(
                    if (controller.confirmed.isEmpty()) {
                        "暂时没有待确认的单品，识别拿不准的件会出现在这里。"
                    } else {
                        "都确认完了，已入库 ${controller.confirmed.size} 件。"
                    },
                    null,
                ) {}
            }
            else -> {
                val item = controller.current!!
                if (retakeNotice != null) {
                    FlowMessageCard(
                        retakeNotice,
                        if (onRetakeAlbum != null) "从相册选一张替换" else null,
                    ) {
                        if (!confirming) onRetakeAlbum?.invoke(item)
                        statusText = "从相册选一张替换${item.name}的照片，原来的选择保留"
                    }
                    Spacer(Modifier.height(10.dp))
                    FlowSecondaryButton("重新申请相机权限", onClick = {
                        if (!confirming) onRetake(item)
                        statusText = "正在申请相机权限，原来的照片和选择保留"
                    })
                    Spacer(Modifier.height(14.dp))
                }
                PendingForm(
                    item = item,
                    onRetake = {
                        if (!confirming) onRetake(item)
                        statusText = "重拍${item.name}，原来的选择保留"
                    },
                    onCropRotate = {
                        if (!confirming) onCropRotate(item)
                        statusText = "裁剪旋转${item.name}，原来的选择保留"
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
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        FlowStatusText(statusText)
        }
        if (showActions) {
            val item = controller.current!!
            Spacer(Modifier.height(12.dp))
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
                Spacer(Modifier.height(8.dp))
                Text(
                    "还差${item.missingFields.joinToString("、") { it.label }}，填完就能入库",
                    style = WenwenTokens.Typography.caption,
                    color = colors.accentCamel,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Box(
                Modifier.fillMaxWidth()
                    .height(WenwenTokens.Spacing.minTouchTarget)
                    .clickable(enabled = remaining > 1 && !confirming, role = Role.Button) {
                        if (controller.skipCurrent()) {
                            queueChanged()
                            refresh("已跳过，稍后再确认，还剩 ${controller.remaining} 件")
                        }
                    }
                    .semantics {
                        contentDescription = if (remaining > 1) {
                            "跳过这件，稍后再确认"
                        } else {
                            "只剩这一件，不能跳过，确认完就结束"
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (remaining > 1) "跳过这件 · 稍后再确认" else "只剩这一件，确认完就结束",
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                )
            }
        }
    }
}

private val PendingField.label: String
    get() = when (this) {
        PendingField.CATEGORY -> "品类"
        PendingField.NAME -> "名称"
        PendingField.SEASON -> "季节"
    }

@Composable
private fun PendingForm(
    item: PendingItem,
    onRetake: () -> Unit,
    onCropRotate: () -> Unit,
    onCategoryPick: (Category, com.wenwen.wardrobe.domain.model.Subcategory?) -> Unit,
    onNameChange: (String) -> Unit,
    onTagParamsChange: (com.wenwen.wardrobe.domain.model.ItemTagParams) -> Unit,
    onSeason: (Season) -> Unit,
) {
    val colors = LocalWenwenColors.current
    var showCategorySheet by remember(item.id) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth()) {
        Box(
            Modifier.width(130.dp).height(170.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(WenwenTokens.darkColors.productCardBackground)
                .semantics { contentDescription = "${item.name}的照片" },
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
                        modifier = Modifier.size(56.dp),
                    )
                    Spacer(Modifier.height(36.dp))
                    Text(
                        item.name,
                        style = WenwenTokens.Typography.micro,
                        color = WenwenTokens.lightColors.textSecondary,
                    )
                }
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "AI 识别",
                style = WenwenTokens.Typography.caption
                    .copy(fontWeight = FontWeight.SemiBold),
                color = colors.accentCamel,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                item.aiLine,
                style = WenwenTokens.Typography.body
                    .copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(18.dp))
            Text(
                "置信度 ${item.confidencePercent}% · 不确定处已标出" +
                    if (item.isDemoRecognition) " · 演示识别" else "",
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
            )
            if (item.lowConfidenceReason != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    item.lowConfidenceReason,
                    style = WenwenTokens.Typography.caption,
                    color = colors.accentCamel,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowChip(label = "重拍", selected = false, onClick = onRetake)
                FlowChip(label = "裁剪旋转", selected = false, onClick = onCropRotate)
            }
        }
    }
    Spacer(Modifier.height(20.dp))
    FieldLabel("品类（必填）", uncertain = PendingField.CATEGORY in item.uncertainFields)
    Row(
        Modifier.fillMaxWidth().height(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(1.dp, colors.iconBackground, RoundedCornerShape(14.dp))
            .clickable(role = Role.Button) { showCategorySheet = true }
            .semantics { contentDescription = "品类，${item.categoryLabel}，点开拉框更换" }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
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
            modifier = Modifier.size(18.dp),
        )
    }
    Spacer(Modifier.height(12.dp))
    FieldLabel("名称（必填）", uncertain = PendingField.NAME in item.uncertainFields)
    Spacer(Modifier.height(6.dp))
    Box(
        Modifier.fillMaxWidth().height(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(1.dp, colors.iconBackground, RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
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
    if (item.name.isBlank()) {
        Spacer(Modifier.height(6.dp))
        Text(
            "名称还没填，填完就能入库",
            style = WenwenTokens.Typography.caption,
            color = colors.accentCamel,
        )
    }
    Spacer(Modifier.height(12.dp))
    FieldLabel("季节（必填）", uncertain = PendingField.SEASON in item.uncertainFields)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
    }
    Spacer(Modifier.height(16.dp))
    TagParamsSection(
        params = item.tagParams,
        category = item.category,
        onChange = onTagParamsChange,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        "标签参数可跳过，不必填",
        style = WenwenTokens.Typography.caption,
        color = colors.textSecondary,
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

@Composable
private fun FieldLabel(text: String, uncertain: Boolean) {
    val colors = LocalWenwenColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text,
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
        )
        if (uncertain) {
            Spacer(Modifier.width(6.dp))
            Text(
                "· 不确定，请核对",
                style = WenwenTokens.Typography.caption
                    .copy(fontWeight = FontWeight.SemiBold),
                color = colors.accentCamel,
                modifier = Modifier.semantics {
                    contentDescription = "$text，不确定，请核对"
                },
            )
        }
    }
}

@Composable
private fun SummaryContent(
    summary: PendingUiState.Summary,
    onCorrect: (PendingItem) -> Unit,
) {
    val colors = LocalWenwenColors.current
    Column(Modifier.fillMaxWidth()) {
        FlowMessageCard(
            "直入库 ${summary.directImported.size} 件，待确认还剩 ${summary.pendingLeft} 件，" +
                "失败 ${summary.failed.size} 件。成功件已保留，不整批回滚。",
            null,
        ) {}
        Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
        summary.directImported.forEach { item ->
            Row(
                Modifier.fillMaxWidth().height(64.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.iconBackground, RoundedCornerShape(14.dp))
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        item.name,
                        style = WenwenTokens.Typography.body
                            .copy(fontWeight = FontWeight.Medium),
                        color = colors.textPrimary,
                    )
                    Text(
                        "已直入库 · 置信度 ${item.confidencePercent}%",
                        style = WenwenTokens.Typography.caption,
                        color = colors.textSecondary,
                    )
                }
                FlowChip(
                    label = "查看并修改",
                    selected = false,
                    onClick = { onCorrect(item) },
                )
            }
            Spacer(Modifier.height(10.dp))
        }
        summary.failed.forEach { shot ->
            Text(
                "${shot.label}：${shot.failureReason ?: "识别失败"}，没有入库",
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}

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
