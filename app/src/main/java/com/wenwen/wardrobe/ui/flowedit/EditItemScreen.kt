package com.wenwen.wardrobe.ui.flowedit

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.notice.ForwardTopNoticeAuto
import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.domain.model.PhotoKind
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.ui.components.PhotoVariant
import com.wenwen.wardrobe.ui.components.DemoBadge
import com.wenwen.wardrobe.ui.components.rememberItemPhoto
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.wenwen.wardrobe.ui.lazy.WenwenLazyContentType
import com.wenwen.wardrobe.ui.tagparams.CategorySubcategorySheet
import com.wenwen.wardrobe.ui.tagparams.TagParamsSection
import com.wenwen.wardrobe.ui.tagparams.categoryLabel
import com.wenwen.wardrobe.ui.flowimport.FlowChip
import com.wenwen.wardrobe.ui.flowimport.FlowMessageCard
import com.wenwen.wardrobe.ui.flowimport.FlowPrimaryButton
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens

/**
 * 20 编辑单品（Issue #87）。状态胶囊与身体信息已随减法删除（Issue #132），
 * 维护名称、品类拉框、季节胶囊与结构化标签参数（Issue #144，与 17 共用组件）。
 * 编辑即时生效可撤销，无保存钮，底部完成返回。头部 Issue #366：
 * 全宽照片轮播、名称季节在轮播下方、换/加照片双按钮平分，
 * 删除收进右上角更多菜单，确认后六秒撤销条加已删除态恢复。
 * 导航宿主接线见 WenwenApp。
 */
@Composable
fun EditItemScreen(
    onBack: () -> Unit,
    initialState: EditUiState = EditUiState.Loading,
    /**
     * 换照片落盘（Issue #239）：宿主把选中的相册图复制压缩进应用目录，
     * 返回新照片哈希；失败抛带日常话文案的异常，原照片保留。
     * 缺省未接线时明示不能换，不假装选了。
     */
    onImportPhoto: suspend (Uri) -> String = {
        throw IllegalStateException("本地库还没接好，原照片保留。")
    },
    /** 真实照片文件解析，宿主按 LIST 档给（Issue #239）。 */
    photoFileFor: (String) -> File? = { null },
    onDone: () -> Unit = onBack,
    /** 每次即时改动（含撤销/删除）后回调，父层据此落本机存储。 */
    onItemChanged: (EditableItem, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
    /** 演示会话数据带演示徽标，真实单品不带。 */
    isDemo: Boolean = false,
    /** 宿主回写失败提示，覆盖页面状态文案，不假报已保存。 */
    externalMessage: String? = null,
) {
    Box(modifier) {
        when (val state = initialState) {
            EditUiState.Loading -> FlowEditScaffold(
                title = "编辑单品", subtitle = "改动即时生效，可撤销", onBack = onBack,
                bottom = {},
            ) {
                FlowMessageCard(message = "正在打开这件单品…", actionText = null, onAction = {})
            }
            EditUiState.Missing -> FlowEditScaffold(
                title = "编辑单品", subtitle = "改动即时生效，可撤销", onBack = onBack,
                bottom = {},
            ) {
                FlowMessageCard(
                    message = "这件单品已经不在衣橱里了，收藏里会提示移除，不会被删。",
                    actionText = "返回",
                    onAction = onBack,
                )
            }
            is EditUiState.Error -> FlowEditScaffold(
                title = "编辑单品", subtitle = "改动即时生效，可撤销", onBack = onBack,
                bottom = {},
            ) {
                FlowMessageCard(message = state.message, actionText = "返回", onAction = onBack)
            }
            is EditUiState.Content -> EditItemContent(
                state = state,
                onBack = onBack,
                onImportPhoto = onImportPhoto,
                photoFileFor = photoFileFor,
                onDone = onDone,
                onItemChanged = onItemChanged,
                externalMessage = externalMessage,
            )
        }
        if (isDemo) {
            DemoBadge(
                Modifier.align(Alignment.TopEnd).padding(top = WenwenTokens.EditItem.editItemScreenTop, end = WenwenTokens.Spacing.pageMargin),
            )
        }
    }
}

@Composable
private fun EditItemContent(
    state: EditUiState.Content,
    onBack: () -> Unit,
    onImportPhoto: suspend (Uri) -> String,
    photoFileFor: (String) -> File?,
    onDone: () -> Unit,
    onItemChanged: (EditableItem, Boolean) -> Unit,
    externalMessage: String? = null,
) {
    val colors = LocalWenwenColors.current
    val controller = remember(state.item.id) {
        EditItemController(state.item)
    }
    var version by remember { mutableStateOf(0) }
    fun refresh() {
        version++
        onItemChanged(controller.item, controller.deleted)
    }
    @Suppress("UNUSED_EXPRESSION") version

    var nameDraft by remember(state.item.id) { mutableStateOf(state.item.name) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showDeleteUndoBar by remember { mutableStateOf(false) }
    // 删除撤销条六秒窗口（Issue #366，5-8 秒定版取 6 秒）；
    // 到期收撤销条并关闭恢复入口，不真删照片文件。
    LaunchedEffect(controller.deleted, showDeleteUndoBar) {
        if (controller.deleted && showDeleteUndoBar) {
            delay(6_000)
            showDeleteUndoBar = false
        }
    }
    var showCategorySheet by remember { mutableStateOf(false) }
    // 换照片（Issue #239）：相册单选，选中后宿主落盘才换哈希；
    // 取消不动数据，失败明示原因，原照片保留。导入中不重复拉起选图。
    var importingPhoto by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) {
            controller.note("还没选新照片，原照片保留")
            refresh()
            return@rememberLauncherForActivityResult
        }
        importingPhoto = true
        controller.note("正在保存新照片…")
        refresh()
        scope.launch {
            try {
                val hash = onImportPhoto(uri)
                controller.replacePhoto(hash)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                controller.note(e.message ?: "新照片没存上，原照片保留，可以再试一次。")
            } finally {
                importingPhoto = false
            }
            refresh()
        }
    }
    // 加角度图（Issue #270）：相册多选一次补到 9 张，逐张落盘取哈希后
    // 整组加入不抢封面；单张失败不拖垮整批，失败张数明示可重试。
    val remainingSlots = (EditItemController.MAX_PHOTOS -
        controller.item.photos.size).coerceAtLeast(1)
    val multiPhotoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = remainingSlots),
    ) { uris ->
        if (uris.isEmpty()) {
            controller.note("还没选新照片，原照片保留")
            refresh()
            return@rememberLauncherForActivityResult
        }
        importingPhoto = true
        controller.note("正在保存新照片…")
        refresh()
        scope.launch {
            val hashes = mutableListOf<String>()
            var failures = 0
            var firstFailure: String? = null
            for (uri in uris) {
                try {
                    hashes += onImportPhoto(uri)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failures++
                    if (firstFailure == null) firstFailure = e.message
                }
            }
            val added = if (hashes.isEmpty()) 0 else controller.addPhotos(hashes)
            if (failures > 0) {
                controller.note(
                    if (added > 0) {
                        "已加 $added 张，$failures 张没存上，可以再试一次"
                    } else {
                        firstFailure ?: "新照片没存上，原照片保留，可以再试一次。"
                    },
                )
            }
            importingPhoto = false
            refresh()
        }
    }
    fun launchMultiPhotoPicker() {
        if (importingPhoto || controller.deleted) return
        if (controller.item.photos.size >= EditItemController.MAX_PHOTOS) {
            controller.note(
                "最多 ${EditItemController.MAX_PHOTOS} 张照片，先删一张再加",
            )
            refresh()
            return
        }
        try {
            multiPhotoPicker.launch(
                PickVisualMediaRequest(
                    ActivityResultContracts.PickVisualMedia.ImageOnly,
                ),
            )
        } catch (e: Exception) {
            controller.note("相册打不开，原照片保留，可以再试一次。")
            refresh()
        }
    }
    fun launchPhotoPicker() {
        if (importingPhoto || controller.deleted) return
        try {
            photoPicker.launch(
                PickVisualMediaRequest(
                    ActivityResultContracts.PickVisualMedia.ImageOnly,
                ),
            )
        } catch (e: Exception) {
            controller.note("相册打不开，原照片保留，可以再试一次。")
            refresh()
        }
    }

    // 名称草稿离开页面前先提交：点完成/返回不保证输入框先失焦，
    // 未提交草稿不能丢（编辑即时生效）。
    fun submitNameDraft() {
        if (nameDraft != controller.item.name) {
            controller.rename(nameDraft)
            nameDraft = controller.item.name
            refresh()
        }
    }

    Box(Modifier.fillMaxWidth()) {
    FlowEditScaffold(
        title = "编辑单品",
        subtitle = "改动即时生效，可撤销",
        onBack = { submitNameDraft(); onBack() },
        headerActions = {
            if (!controller.deleted) {
                Box {
                    Box(
                        Modifier.size(WenwenTokens.Spacing.minTouchTarget)
                            .clickable(role = Role.Button) { showMoreMenu = true }
                            .semantics { contentDescription = "更多" },
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_more),
                            contentDescription = null,
                            tint = colors.textPrimary,
                            modifier = Modifier.size(WenwenTokens.EditItem.iconSize22),
                        )
                    }
                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "删除单品",
                                    color = MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                showMoreMenu = false
                                confirmDelete = true
                            },
                            modifier = Modifier.semantics {
                                contentDescription = "删除单品"
                            },
                        )
                    }
                }
            }
        },
        bottom = {
            // 完成钮 y700 h52 与设计图一致；状态与撤销在内容区末尾。
            FlowPrimaryButton(
                text = "完成",
                onClick = { submitNameDraft(); onDone() },
            )
            Spacer(Modifier.height(WenwenTokens.EditItem.spacerHeight32))
        },
    ) {
        if (controller.deleted) {
            // 六秒撤销窗口内可恢复；到期只留返回，恢复走回收站，
            // 不保留常驻恢复入口（Issue #366 终审 P1）。
            FlowMessageCard(
                message = "「${controller.item.name}」已删除。已保存的搭配不会被删，" +
                    "收藏里会提示移除。",
                actionText = if (showDeleteUndoBar) "恢复这件" else "返回",
                onAction = {
                    if (showDeleteUndoBar) {
                        showDeleteUndoBar = false
                        controller.undo()
                        refresh()
                    } else {
                        onBack()
                    }
                },
            )
            return@FlowEditScaffold
        }

        // 头部（Issue #366）：全宽轮播固定 240dp，名称季节在轮播
        // 下方，换照片/加照片双按钮平分；删除在右上角更多菜单。
        EditPhotoCarousel(
            item = controller.item,
            photoFileFor = photoFileFor,
            onTapEmpty = { launchPhotoPicker() },
        )
        Spacer(Modifier.height(WenwenTokens.Spacing.contentGap))
        Text(
            controller.item.name,
            style = WenwenTokens.Typography.editTitleText,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(WenwenTokens.Spacing.tinyGap))
        Text(
            "${controller.item.categoryLabel} · ${headerSeasonLabel(controller.item)}",
            style = WenwenTokens.Typography.captionRelaxed,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
        ) {
            EditHeaderAction(
                label = if (importingPhoto) "保存中…" else "换照片",
                description = "换照片",
                filled = false,
                modifier = Modifier.weight(1f),
            ) { launchPhotoPicker() }
            EditHeaderAction(
                label = "加照片",
                description = "加照片",
                filled = true,
                modifier = Modifier.weight(1f),
            ) { launchMultiPhotoPicker() }
        }

        // 多图照片条（Issue #270）：单图不占位，版式与改前一致；
        // 多图显角度图条，长按设封面/改角度/排序/删除，点图看大图。
        if (controller.item.photos.size > 1) {
            Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
            EditPhotoStrip(
                photos = controller.item.photos,
                photoFileFor = photoFileFor,
                onAddPhoto = { launchMultiPhotoPicker() },
                onSetCover = { photo ->
                    controller.setCover(photo.id)
                    refresh()
                },
                onRemove = { photo ->
                    controller.removePhoto(photo.id)
                    refresh()
                },
                onMove = { photo, delta ->
                    controller.movePhoto(photo.id, delta)
                    refresh()
                },
                onUpdateCaption = { photo, caption, kind ->
                    controller.updateCaption(photo.id, caption, kind)
                    refresh()
                },
            )
        }

        Spacer(Modifier.height(WenwenTokens.Spacing.contentGap))
        FlowFieldLabel("名称")
        Spacer(Modifier.height(WenwenTokens.Spacing.inlineGap))
        // 名称字段行内编辑，失焦或键盘完成即时生效，空名保留原名。
        Box(
            Modifier.fillMaxWidth().height(WenwenTokens.EditItem.fieldHeight52)
                .clip(WenwenTokens.Radius.cardSmall)
                .background(colors.surface)
                .border(1.dp, colors.iconBackground, WenwenTokens.Radius.cardSmall)
                .padding(horizontal = WenwenTokens.Spacing.contentGap),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = nameDraft,
                onValueChange = { nameDraft = it },
                singleLine = true,
                textStyle = WenwenTokens.Typography.body.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                ),
                cursorBrush = SolidColor(colors.accentCamel),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    controller.rename(nameDraft)
                    nameDraft = controller.item.name
                    refresh()
                }),
                modifier = Modifier.fillMaxWidth()
                    .onFocusChanged { focus ->
                        if (!focus.isFocused && nameDraft != controller.item.name) {
                            controller.rename(nameDraft)
                            nameDraft = controller.item.name
                            refresh()
                        }
                    }
                    .semantics { contentDescription = "单品名称" },
            )
        }

        Spacer(Modifier.height(WenwenTokens.Spacing.contentGap))
        FlowFieldLabel("品类")
        Spacer(Modifier.height(WenwenTokens.Spacing.inlineGap))
        Row(
            Modifier.fillMaxWidth().height(WenwenTokens.EditItem.fieldHeight52)
                .clip(WenwenTokens.Radius.cardSmall)
                .background(colors.surface)
                .border(1.dp, colors.iconBackground, WenwenTokens.Radius.cardSmall)
                .clickable(role = Role.Button) { showCategorySheet = true }
                .semantics {
                    contentDescription = "品类，${controller.item.categoryLabel}，点开拉框更换"
                }
                .padding(horizontal = WenwenTokens.Spacing.contentGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                controller.item.categoryLabel,
                style = WenwenTokens.Typography.body.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(WenwenTokens.EditItem.iconSize18),
            )
        }

        Spacer(Modifier.height(WenwenTokens.Spacing.contentGap))
        FlowFieldLabel("季节")
        Spacer(Modifier.height(WenwenTokens.Spacing.inlineGap))
        Row(horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.looseGap)) {
            listOf(
                Season.SPRING to "春",
                Season.SUMMER to "夏",
                Season.AUTUMN to "秋",
                Season.WINTER to "冬",
            ).forEach { (season, label) ->
                FlowChip(
                    label = label,
                    selected = season in controller.item.seasons,
                    onClick = {
                        val next = if (season in controller.item.seasons) {
                            controller.item.seasons - season
                        } else {
                            controller.item.seasons + season
                        }
                        controller.toggleSeason(season, seasonSummaryLabel(next))
                        refresh()
                    },
                )
            }
        }

        Spacer(Modifier.height(WenwenTokens.Spacing.contentGap))
        TagParamsSection(
            params = controller.item.tagParams,
            category = controller.item.category,
            onChange = { params ->
                controller.updateTagParams(params)
                refresh()
            },
        )

        Spacer(Modifier.height(WenwenTokens.Spacing.contentGap))
        ForwardTopNoticeAuto(externalMessage ?: controller.message)
        if (controller.canUndo) {
            Box(
                Modifier.fillMaxWidth().height(WenwenTokens.Spacing.minTouchTarget)
                    .clickable(role = Role.Button) {
                        controller.undo()
                        nameDraft = controller.item.name
                        refresh()
                    }
                    .semantics { contentDescription = "撤销上一步改动" },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "撤销",
                    style = WenwenTokens.Typography.body.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.accentCamel,
                )
            }
        }
    }
    // 删除撤销条（Issue #366）：软删除后六秒可撤销，恢复参数、
    // 照片与顺序（控制器快照）；到期收条，恢复入口一并关闭。
    if (controller.deleted && showDeleteUndoBar) {
        Row(
            Modifier.align(Alignment.BottomCenter)
                .padding(horizontal = WenwenTokens.Spacing.pageMargin, vertical = WenwenTokens.EditItem.sheetVerticalPadding)
                .fillMaxWidth()
                .clip(WenwenTokens.Radius.cardSmall)
                .background(colors.chipSelected)
                .padding(start = WenwenTokens.Spacing.contentGap, end = WenwenTokens.Spacing.compactGap, top = WenwenTokens.Spacing.compactGap, bottom = WenwenTokens.Spacing.compactGap)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "已删除「${controller.item.name}」",
                style = WenwenTokens.Typography.captionRelaxed,
                color = colors.onChipSelected,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                "撤销",
                style = WenwenTokens.Typography.body.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.onChipSelected,
                modifier = Modifier
                    .clip(WenwenTokens.Radius.capsule)
                    .clickable(role = Role.Button) {
                        showDeleteUndoBar = false
                        controller.undo()
                        nameDraft = controller.item.name
                        refresh()
                    }
                    .padding(horizontal = WenwenTokens.Spacing.contentGap, vertical = WenwenTokens.Spacing.looseGap)
                    .semantics { contentDescription = "撤销删除" },
            )
        }
    }
    }

    if (showCategorySheet) {
        CategorySubcategorySheet(
            currentCategory = controller.item.category,
            currentSubcategory = controller.item.tagParams?.subcategory,
            onPick = { category, subcategory ->
                showCategorySheet = false
                val label = if (subcategory != null) {
                    "${categoryLabel(category)} · ${subcategory.label}"
                } else {
                    categoryLabel(category)
                }
                controller.updateCategory(category, label, subcategory)
                refresh()
            },
            onDismiss = { showCategorySheet = false },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除「${controller.item.name}」？") },
            text = {
                val photoCount = controller.item.photos.size.takeIf { it > 0 }
                    ?: if (controller.item.photoHash.isNullOrBlank()) 0 else 1
                Text(
                    "将删除这件单品" +
                        (if (photoCount > 0) "和它的 $photoCount 张照片" else "") +
                        "。已保存的搭配不会被删，收藏里会提示移除。" +
                        "删除后六秒内可撤销，撤销会恢复参数、照片和顺序。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    controller.confirmDelete()
                    showDeleteUndoBar = true
                    refresh()
                }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            },
        )
    }
}

/** 头部季节摘要：有季节集合按集合生成，存量只有标签时兼容旧标签。 */
private fun headerSeasonLabel(item: EditableItem): String = when {
    item.seasons.isNotEmpty() -> seasonSummaryLabel(item.seasons)
    item.seasonLabel.isBlank() || item.seasonLabel == "未标注" -> "未设置"
    item.seasonLabel == "四季" -> "四季皆宜"
    else -> item.seasonLabel
}

/** 换照片/加照片双按钮（Issue #366）：平分等宽，高 48dp。 */
@Composable
private fun EditHeaderAction(
    label: String,
    description: String,
    filled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier.height(WenwenTokens.EditItem.editHeaderActionHeight)
            .clip(WenwenTokens.Radius.capsule)
            .background(if (filled) colors.primaryButton else colors.surface)
            .border(
                1.dp,
                if (filled) colors.primaryButton else colors.iconBackground,
                WenwenTokens.Radius.capsule,
            )
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = WenwenTokens.Typography.body.copy(
                fontWeight = FontWeight.SemiBold,
            ),
            color = if (filled) colors.onPrimaryButton else colors.textPrimary,
            maxLines = 1,
        )
    }
}

/**
 * 编辑头部全宽轮播（Issue #366）：容器固定 240dp（定版 220-260，
 * 上限 280），单图、多图、无图同高不跳；contain 不裁主体，
 * 与详情共用照片列表顺序，封面第一页，页码与指示点在底部，
 * 裁切占位与失败态复用详情口径。横滑只在轮播内消费。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EditPhotoCarousel(
    item: EditableItem,
    photoFileFor: (String) -> File?,
    onTapEmpty: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    val photos = remember(item.photos, item.photoHash) {
        val group = item.photos.sortedBy { it.sortOrder }
            .sortedByDescending { it.isCover }
        group.ifEmpty {
            item.photoHash?.takeIf { it.isNotBlank() }?.let { hash ->
                listOf(
                    ItemPhoto(
                        id = "edit-cover", itemId = item.id,
                        photoHash = hash, sortOrder = 1000, isCover = true,
                    ),
                )
            } ?: emptyList()
        }
    }
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { photos.size.coerceAtLeast(1) })
    val currentIndex = if (photos.isEmpty()) {
        0
    } else {
        pagerState.currentPage.coerceIn(0, photos.lastIndex)
    }
    val current = photos.getOrNull(currentIndex)
    Box(
        Modifier.fillMaxWidth().height(WenwenTokens.EditItem.editPhotoCarouselHeight)
            .clip(WenwenTokens.Radius.cardMedium)
            .background(colors.productCardBackground)
            .semantics {
                contentDescription = when {
                    photos.isEmpty() -> "还没有照片，点换照片添加"
                    photos.size == 1 -> "单品照片，封面"
                    else -> "照片轮播，第 ${currentIndex + 1} 张，共 ${photos.size} 张" +
                        (current?.caption?.takeIf { it.isNotBlank() }
                            ?.let { "，$it" } ?: "") +
                        if (current?.isCover == true) "，封面" else ""
                }
                if (photos.size > 1) {
                    customActions = buildList {
                        if (currentIndex > 0) {
                            add(CustomAccessibilityAction("上一张") {
                                scope.launch {
                                    pagerState.animateScrollToPage(currentIndex - 1)
                                }
                                true
                            })
                        }
                        if (currentIndex < photos.lastIndex) {
                            add(CustomAccessibilityAction("下一张") {
                                scope.launch {
                                    pagerState.animateScrollToPage(currentIndex + 1)
                                }
                                true
                            })
                        }
                    }
                }
            },
    ) {
        if (photos.isEmpty()) {
            Box(
                Modifier.fillMaxWidth().height(WenwenTokens.EditItem.editPhotoCarouselHeight)
                    .clickable(role = Role.Button, onClick = onTapEmpty)
                    .semantics { contentDescription = "还没有照片，点开换照片" },
                contentAlignment = Alignment.Center,
            ) {
                FlowPhotoPlaceholder(
                    label = "还没有照片",
                    modifier = Modifier.fillMaxWidth().height(WenwenTokens.EditItem.editPhotoCarouselHeight),
                    iconSize = 64,
                )
            }
        } else {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth().height(WenwenTokens.EditItem.editPhotoCarouselHeight),
            ) { page ->
                val photo = photos[page.coerceIn(0, photos.lastIndex)]
                val bitmap = rememberItemPhoto(
                    photo.photoHash, photoFileFor, PhotoVariant.Main1600,
                )
                Box(
                    Modifier.fillMaxWidth().height(WenwenTokens.EditItem.editPhotoCarouselHeight),
                    contentAlignment = Alignment.Center,
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().height(WenwenTokens.EditItem.editPhotoCarouselHeight),
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                painter = painterResource(R.drawable.ic_dress),
                                contentDescription = null,
                                tint = colors.accentCamel,
                                modifier = Modifier.size(WenwenTokens.EditItem.editPhotoCarouselSize),
                            )
                            Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                            Text(
                                "这张照片暂不可用",
                                style = WenwenTokens.Typography.caption,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }
            }
            if (photos.size > 1 && current?.isCover == true) {
                Text(
                    "封面",
                    style = WenwenTokens.Typography.labelLine,
                    color = colors.onImageBadge,
                    modifier = Modifier.align(Alignment.TopStart)
                        .padding(WenwenTokens.Spacing.cardGap)
                        .clip(WenwenTokens.Radius.capsule)
                        .background(colors.imageBadgeBackground)
                        .padding(horizontal = WenwenTokens.Spacing.compactGap, vertical = WenwenTokens.Spacing.miniGap),
                )
            }
            if (photos.size > 1) {
                Row(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .padding(horizontal = WenwenTokens.Spacing.cardGap, vertical = WenwenTokens.Spacing.looseGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val caption = current?.caption?.takeIf { it.isNotBlank() }
                    if (caption != null) {
                        Text(
                            caption,
                            style = WenwenTokens.Typography.imageBadgeLine,
                            color = colors.onImageBadge,
                            maxLines = 1,
                            modifier = Modifier.clip(WenwenTokens.Radius.capsule)
                                .background(colors.imageBadgeBackground)
                                .padding(horizontal = WenwenTokens.Spacing.looseGap, vertical = WenwenTokens.Spacing.tinyGap),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.inlineGap)) {
                        photos.forEachIndexed { index, _ ->
                            Box(
                                Modifier.size(if (index == currentIndex) WenwenTokens.EditItem.editPhotoCarouselSize8 else WenwenTokens.EditItem.editPhotoCarouselSize6)
                                    .clip(WenwenTokens.Radius.capsule)
                                    .background(
                                        if (index == currentIndex) {
                                            colors.accentPink
                                        } else {
                                            colors.onImageBadge.copy(alpha = WenwenTokens.Alpha.editPhotoCarouselAlpha)
                                        },
                                    ),
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${currentIndex + 1}/${photos.size}",
                        style = WenwenTokens.Typography.imageBadgeLine,
                        color = colors.onImageBadge,
                        modifier = Modifier.clip(WenwenTokens.Radius.capsule)
                            .background(colors.imageBadgeBackground)
                            .padding(horizontal = WenwenTokens.Spacing.looseGap, vertical = WenwenTokens.Spacing.tinyGap)
                            .semantics {
                                contentDescription =
                                    "第 ${currentIndex + 1} 张，共 ${photos.size} 张"
                            },
                    )
                }
            }
        }
    }
}

/**
 * 编辑多图照片条（Issue #270）：56dp 方图 8dp 间距，封面蜜桃粉描边加
 * 「封面」标，末尾加照片格；点图看大图，长按菜单设封面、改角度说明、
 * 左移、右移、删除这张。排序用左右移兜底无障碍，不依赖拖动。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EditPhotoStrip(
    photos: List<ItemPhoto>,
    photoFileFor: (String) -> File?,
    onAddPhoto: () -> Unit,
    onSetCover: (ItemPhoto) -> Unit,
    onRemove: (ItemPhoto) -> Unit,
    onMove: (ItemPhoto, Int) -> Unit,
    onUpdateCaption: (ItemPhoto, String?, PhotoKind) -> Unit,
) {
    val colors = LocalWenwenColors.current
    var preview by remember { mutableStateOf<ItemPhoto?>(null) }
    var captionTarget by remember { mutableStateOf<ItemPhoto?>(null) }
    var removeTarget by remember { mutableStateOf<ItemPhoto?>(null) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        FlowFieldLabel("角度图")
        Spacer(Modifier.width(WenwenTokens.Spacing.compactGap))
        Text(
            "${photos.size}/${EditItemController.MAX_PHOTOS} 张，长按照片可设封面",
            style = WenwenTokens.Typography.labelLarge,
            color = colors.textSecondary,
        )
    }
    Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap)) {
        itemsIndexed(
            photos,
            key = { _, photo -> "photo:${photo.id}" },
            contentType = { _, _ -> WenwenLazyContentType.PHOTO_CELL },
        ) { index, photo ->
            var menuOpen by remember(photo.id) { mutableStateOf(false) }
            Box(
                Modifier.size(WenwenTokens.EditItem.editPhotoStripSize)
                    .clip(WenwenTokens.Radius.cardSmall)
                    .combinedClickable(
                        onClick = { preview = photo },
                        onLongClick = { menuOpen = true },
                    )
                    .semantics {
                        role = Role.Button
                        contentDescription = "第 ${index + 1} 张照片" +
                            (photo.caption?.takeIf { it.isNotBlank() }
                                ?.let { "，$it" } ?: "") +
                            (if (photo.isCover) "，封面" else "") +
                            "，点开看大图，长按设封面、改角度、排序或删除"
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(WenwenTokens.EditItem.editPhotoStripSize56).clip(WenwenTokens.Radius.smallSurface)
                        .background(colors.productCardBackground)
                        .border(
                            width = WenwenTokens.EditItem.editPhotoStripWidth,
                            color = if (photo.isCover) {
                                colors.accentPink
                            } else {
                                colors.productCardBackground
                            },
                            shape = WenwenTokens.Radius.smallSurface,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    val thumb = rememberItemPhoto(
                        photo.photoHash, photoFileFor, PhotoVariant.Thumbnail200,
                    )
                    if (thumb != null) {
                        Image(
                            bitmap = thumb,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(WenwenTokens.EditItem.editPhotoStripHeight),
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_dress),
                            contentDescription = null,
                            tint = colors.accentCamel,
                            modifier = Modifier.size(WenwenTokens.EditItem.editPhotoStripSize24),
                        )
                    }
                    if (photo.isCover) {
                        Text(
                            "封面",
                            style = WenwenTokens.Typography.coverBadgeLabel,
                            color = colors.onImageBadge,
                            modifier = Modifier.align(Alignment.TopStart)
                                .padding(WenwenTokens.Spacing.tinyGap)
                                .clip(WenwenTokens.Radius.capsule)
                                .background(colors.imageBadgeBackground)
                                .padding(horizontal = WenwenTokens.Spacing.inlineGap, vertical = WenwenTokens.Spacing.microGap),
                        )
                    }
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(if (photo.isCover) "已是封面" else "设为封面") },
                        enabled = !photo.isCover,
                        onClick = {
                            menuOpen = false
                            onSetCover(photo)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("改角度说明") },
                        onClick = {
                            menuOpen = false
                            captionTarget = photo
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("左移") },
                        enabled = index > 0,
                        onClick = {
                            menuOpen = false
                            onMove(photo, -1)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("右移") },
                        enabled = index < photos.lastIndex,
                        onClick = {
                            menuOpen = false
                            onMove(photo, 1)
                        },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                "删除这张照片",
                                color = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = {
                            menuOpen = false
                            removeTarget = photo
                        },
                    )
                }
            }
        }
        item(key = "add-photo", contentType = "edit-item:add-photo-cell") {
            Box(
                Modifier.size(WenwenTokens.EditItem.editPhotoStripSize)
                    .clip(WenwenTokens.Radius.cardSmall)
                    .clickable(role = Role.Button) { onAddPhoto() }
                    .semantics { contentDescription = "加照片" },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier.size(WenwenTokens.EditItem.editPhotoStripSize56).clip(WenwenTokens.Radius.smallSurface)
                        .border(1.dp, colors.iconBackground, WenwenTokens.Radius.smallSurface),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_plus),
                        contentDescription = null,
                        tint = colors.accentCamel,
                        modifier = Modifier.size(WenwenTokens.EditItem.editPhotoStripSize20),
                    )
                    Text(
                        "加照片",
                        style = WenwenTokens.Typography.labelLine,
                        color = colors.textSecondary,
                    )
                }
            }
        }
    }
    preview?.let { photo ->
        AlertDialog(
            onDismissRequest = { preview = null },
            title = {
                Text(photo.caption?.takeIf { it.isNotBlank() } ?: "角度图")
            },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val bitmap = rememberItemPhoto(
                        photo.photoHash, photoFileFor, PhotoVariant.Main1600,
                    )
                    Box(
                        Modifier.fillMaxWidth().height(WenwenTokens.EditItem.editPhotoStripHeight300)
                            .clip(WenwenTokens.Radius.cardSmall)
                            .background(colors.productCardBackground),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap,
                                contentDescription = photo.caption ?: "角度图大图",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxWidth().height(WenwenTokens.EditItem.editPhotoStripHeight300),
                            )
                        } else {
                            Text(
                                "这张照片暂不可用",
                                style = WenwenTokens.Typography.caption,
                                color = colors.textSecondary,
                            )
                        }
                    }
                    Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                    Text(
                        buildString {
                            append(photo.kind.label())
                            if (photo.isCover) append(" · 封面")
                        },
                        style = WenwenTokens.Typography.caption,
                        color = colors.textSecondary,
                    )
                }
            },
            confirmButton = {
                if (!photo.isCover) {
                    TextButton(onClick = {
                        preview = null
                        onSetCover(photo)
                    }) { Text("设为封面") }
                }
            },
            dismissButton = {
                TextButton(onClick = { preview = null }) { Text("关闭") }
            },
        )
    }
    // 删单张照片与删单品区分（Issue #366）：先确认只删这张，
    // 封面被删时下一张自动成为封面并由状态文案轻提示。
    removeTarget?.let { photo ->
        AlertDialog(
            onDismissRequest = { removeTarget = null },
            title = { Text("删除这张照片？") },
            text = {
                Text(
                    if (photo.isCover) {
                        "只删这张照片，不删单品。这是封面，删后下一张会自动成为封面，可撤销。"
                    } else {
                        "只删这张照片，不删单品，可撤销。"
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    removeTarget = null
                    onRemove(photo)
                }) {
                    Text("删除这张", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { removeTarget = null }) { Text("取消") }
            },
        )
    }
    captionTarget?.let { photo ->
        EditCaptionDialog(
            photo = photo,
            onDismiss = { captionTarget = null },
            onSave = { caption, kind ->
                captionTarget = null
                onUpdateCaption(photo, caption, kind)
            },
        )
    }

}

/** 改角度说明对话框（Issue #270）：说明输入加种类四选，保存才落库。 */
@Composable
internal fun EditCaptionDialog(
    photo: ItemPhoto,
    onDismiss: () -> Unit,
    onSave: (String?, PhotoKind) -> Unit,
) {
    val colors = LocalWenwenColors.current
    var draft by remember(photo.id) { mutableStateOf(photo.caption.orEmpty()) }
    var kind by remember(photo.id) { mutableStateOf(photo.kind) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("改角度说明") },
        text = {
            Column {
                Box(
                    Modifier.fillMaxWidth().height(WenwenTokens.EditItem.editCaptionDialogHeight)
                        .clip(WenwenTokens.Radius.cardSmall)
                        .background(colors.surface)
                        .border(1.dp, colors.iconBackground, WenwenTokens.Radius.cardSmall)
                        .padding(horizontal = WenwenTokens.Spacing.contentGap),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BasicTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        singleLine = true,
                        textStyle = WenwenTokens.Typography.body.copy(
                            color = colors.textPrimary,
                        ),
                        cursorBrush = SolidColor(colors.accentCamel),
                        modifier = Modifier.fillMaxWidth()
                            .semantics { contentDescription = "角度说明" },
                    )
                }
                Spacer(Modifier.height(WenwenTokens.Spacing.inlineGap))
                Text(
                    "例如侧面、鞋底、平铺正面，最多 " +
                        "${EditItemController.MAX_CAPTION_LENGTH} 字",
                    style = WenwenTokens.Typography.labelLarge,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                Row(horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap)) {
                    listOf(
                        PhotoKind.FLAT, PhotoKind.WORN,
                        PhotoKind.DETAIL, PhotoKind.UNKNOWN,
                    ).forEach { option ->
                        FlowChip(
                            label = option.label(),
                            selected = kind == option,
                            onClick = { kind = option },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(draft, kind) }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
