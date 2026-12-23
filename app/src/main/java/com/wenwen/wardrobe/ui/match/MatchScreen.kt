package com.wenwen.wardrobe.ui.match

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.wenwen.wardrobe.R
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.ui.components.WenwenPrimaryHeader
import com.wenwen.wardrobe.ui.components.rememberExpressivePulseScale
import com.wenwen.wardrobe.ui.components.rememberStaggeredEntranceAlpha
import com.wenwen.wardrobe.ui.components.rememberItemPhoto
import com.wenwen.wardrobe.ui.components.WenwenChip
import com.wenwen.wardrobe.ui.components.WenwenPrimaryButton
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.tryon.TryOnEntryState
import com.wenwen.wardrobe.ui.theme.LocalContentFontScale
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.scaledContent
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.today.drawGarment
import com.wenwen.wardrobe.ui.today.garmentColor
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 单品图框底色：亮色用纯白页面底和灰卡面拉开，暗色用暖黑产品卡容器（Issue #369）。 */
@Composable
private fun garmentBoxColor() =
    if (LocalWenwenColors.current.surface == WenwenTokens.darkColors.surface) {
        LocalWenwenColors.current.productCardBackground
    } else {
        LocalWenwenColors.current.pageBackground
    }

/**
 * 03 搭配页（Issue #364 评论后定版优先于正文）：根页顶栏无返回箭头、
 * 标题左置，右上收藏书签在前、洗牌在后双图标（视觉 24dp、热区 48dp、
 * 间距 8dp，更多按钮暂时移除，次级入口超过 2 个才出现更多）；
 * 收藏书签填充表示本套已收藏，点按收藏本套或取消收藏；
 * 洗牌进洗牌页重搭整套，TalkBack 明说锁定的单品不动，
 * 保留 05 洗牌与 19 锁定抽屉的用户路径（正文验收与评论语义冲突，
 * 本 PR 按保留真实入口取舍并在 PR 说明）。
 * 取消搭配收藏整行，省约 56dp 给五行。预览卡全宽横向铺满，
 * 图下共几件与空位一句旁是试穿入口主按钮（Issue #437），
 * 整卡与入口进同一试穿页、TalkBack 不重复。五行紧凑约 64dp，
 * 配饰空位 58dp，品类小字在名称上方，锁图标单独表达锁定。
 * 随机换一件胶囊在选择单品标题行右侧，只换已选未锁定一件。
 * AI 说明小字在双按钮上方，双按钮等宽平分。
 * 生产候选池只含 Room 未删除单品和真实照片（Issue #165），
 * 保存走宿主落库，成功回执才显示已保存，保存允许不满五件。
 */
@Composable
fun MatchScreen(
    onNavigate: (WenwenRoute) -> Unit,
    modifier: Modifier = Modifier,
    state: MatchUiState,
    controller: MatchController,
    isDemo: Boolean,
    /** 读取失败重试：宿主真重订 Room，不在本地切成有内容。 */
    onRetry: () -> Unit = {},
    /** 保存落库：宿主写 RoomOutfitRepository 并标收藏，成功才报已保存。 */
    onSaveOutfit: suspend (SaveOutfitRequest) -> SaveOutfitResult = {
        SaveOutfitResult.Failure("本地库还没接好，这套还没保存，当前选择还在。")
    },
    /** 取消收藏：宿主按已保存搭配 id 清收藏标记，成功才回未收藏态。 */
    onUnfavoriteOutfit: suspend (String) -> Boolean = { false },
    /** 真实照片文件解析，宿主按 LIST 档给；缺省无照片走占位。 */
    photoFileFor: (String) -> File? = { null },
    /** 部位行换件入口：宿主提供时进 18 单品选择器，不再用内联选择。 */
    onOpenSelector: ((MatchSlot) -> Unit)? = null,
    /** 预览进试穿带当前套（Issue #233），宿主存所选套再导航。 */
    onOpenTryOn: (com.wenwen.wardrobe.ui.today.TodayOutfit) -> Unit = {
        onNavigate(WenwenRoute.TryOn)
    },
    /** 入口状态按当前所选单品集合查真实结果/请求（Issue #437）。 */
    tryOnEntryFor: (String?, List<String>) -> TryOnEntryState = { _, _ ->
        TryOnEntryState.TRY_THIS
    },
    /** 本套有未查看的试穿图时入口亮红点（Issue #438）。 */
    tryOnUnseenFor: (String?, List<String>) -> Boolean = { _, _ -> false },
    /** 带入口状态进试穿，落地 tab 与 label 一致（Issue #437）。 */
    onOpenTryOnEntry: (
        com.wenwen.wardrobe.ui.today.TodayOutfit, TryOnEntryState,
    ) -> Unit = { outfit, _ -> onOpenTryOn(outfit) },
    /** 减少动效（Issue #348）：锁定不轻弹、五行入场直接全显。 */
    reduceMotion: Boolean = false,
) {
    val colors = LocalWenwenColors.current
    val scope = rememberCoroutineScope()
    // 页面瞬时状态迁 MatchViewModel（Issue #344）：无 key remember，
    // 生命周期与拆分前逐一对应，离页丢弃、配置变更重建。
    val viewModel = remember { MatchViewModel() }
    @Suppress("UNUSED_EXPRESSION")
    viewModel.version
    @Suppress("UNUSED_EXPRESSION")
    controller.revision

    fun onSaveClick() {
        val saveState = controller.saveState
        val request = controller.beginSave()
        when {
            request != null -> {
                viewModel.notice = null
                viewModel.bumpVersion()
                scope.launch {
                    val result = try {
                        onSaveOutfit(request)
                    } catch (error: CancellationException) {
                        controller.cancelSave(request)
                        throw error
                    } catch (error: Exception) {
                        SaveOutfitResult.Failure(
                            "保存失败，当前选择还在，可以再试一次。",
                        )
                    }
                    viewModel.notice = when (result) {
                        is SaveOutfitResult.Success ->
                            when (controller.completeSave(request)) {
                                MatchSaveCompletion.MATCHED ->
                                    "已收藏，可在收藏里查看。"
                                MatchSaveCompletion.CHANGED ->
                                    "上一套已收藏，当前选择还没收藏。"
                                MatchSaveCompletion.STALE -> viewModel.notice
                            }
                        is SaveOutfitResult.Failure ->
                            if (controller.failSave(request, result.message)) {
                                result.message
                            } else {
                                viewModel.notice
                            }
                    }
                    viewModel.bumpVersion()
                }
            }
            else -> viewModel.notice = saveNoRequestNotice(saveState)
        }
        viewModel.bumpVersion()
    }

    fun onFavoriteClick() {
        if (viewModel.unfavoriting) return
        val saved = controller.saveState as? MatchSaveState.Saved
        if (saved == null) {
            onSaveClick()
            return
        }
        viewModel.unfavoriting = true
        scope.launch {
            val removed = try {
                onUnfavoriteOutfit(saved.outfitId)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                false
            }
            viewModel.unfavoriting = false
            viewModel.notice = if (removed &&
                controller.clearSavedAfterUnfavorite(saved.outfitId)
            ) {
                "已取消收藏。"
            } else {
                "取消收藏没成功，这套还在收藏里，可以再试一次。"
            }
            viewModel.bumpVersion()
        }
    }

    val builderVisible = state is MatchUiState.Content ||
        (state is MatchUiState.Error && controller.selectedCount > 0)
    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.pageBackground)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                ),
            )
            .padding(horizontal = WenwenTokens.Header.sideMargin),
    ) {
        MatchHeader(
            isDemo = isDemo,
            favorited = controller.saveState is MatchSaveState.Saved,
            onFavoriteClick = { onFavoriteClick() },
            onShuffleClick = { onNavigate(WenwenRoute.Shuffle) },
        )
        if (!builderVisible && viewModel.notice != null) {
            Text(
                viewModel.notice.orEmpty(),
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = WenwenTokens.Spacing.tinyGap)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
        when (state) {
            MatchUiState.Loading -> Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(
                        bottom = navigationBarBottom +
                            WenwenTokens.BottomBar.contentBottomPadding,
                    ),
            ) { MatchLoadingCard() }
            MatchUiState.EmptyWardrobe -> Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(
                        bottom = navigationBarBottom +
                            WenwenTokens.BottomBar.contentBottomPadding,
                    ),
            ) {
                MatchEmptyWardrobeGuide(
                    onImportClick = { onNavigate(WenwenRoute.Import) },
                )
            }
            is MatchUiState.Error -> {
                MatchErrorBanner(
                    title = "衣橱没读出来",
                    message = state.message,
                    retryLabel = "重新读取",
                    onRetry = onRetry,
                )
                if (controller.selectedCount > 0) {
                    Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
                    MatchBuilderSection(
                        controller = controller,
                        isDemo = isDemo,
                        notice = viewModel.notice,
                        busy = viewModel.unfavoriting,
                        onNotice = { viewModel.notice = it; viewModel.bumpVersion() },
                        onSaveClick = { onSaveClick() },
                        photoFileFor = photoFileFor,
                        onOpenSelector = onOpenSelector,
                        onOpenTryOn = onOpenTryOn,
                        tryOnEntryFor = tryOnEntryFor,
                        tryOnUnseenFor = tryOnUnseenFor,
                        onOpenTryOnEntry = onOpenTryOnEntry,
                        reduceMotion = reduceMotion,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
            }
            is MatchUiState.Content -> {
                if (state.warning != null) {
                    MatchErrorBanner(
                        title = "没能更新",
                        message = state.warning,
                        retryLabel = "重新读取",
                        onRetry = onRetry,
                    )
                    Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
                }
                MatchBuilderSection(
                    controller = controller,
                    isDemo = isDemo,
                    notice = viewModel.notice,
                    onNotice = { viewModel.notice = it; viewModel.bumpVersion() },
                    onSaveClick = { onSaveClick() },
                    photoFileFor = photoFileFor,
                    onOpenSelector = onOpenSelector,
                    onOpenTryOn = onOpenTryOn,
                    tryOnEntryFor = tryOnEntryFor,
                    tryOnUnseenFor = tryOnUnseenFor,
                    onOpenTryOnEntry = onOpenTryOnEntry,
                    reduceMotion = reduceMotion,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * 搭配顶栏（Issue #401 方案 C）：一级共享 Header，标题 24sp、
 * 副标题「锁定部位，随机补齐」；右上收藏书签在前、洗牌在后，
 * 图标视觉 24dp、热区 48x48dp、间距 8dp，收藏填充表示已收藏
 * （Issue #364 口径不变）。
 */
@Composable
private fun MatchHeader(
    isDemo: Boolean,
    favorited: Boolean,
    onFavoriteClick: () -> Unit,
    onShuffleClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    WenwenPrimaryHeader(
        title = "搭配",
        subtitle = "锁定部位，随机补齐",
        isDemo = isDemo,
    ) {
        HeaderIconButton(
            iconRes = if (favorited) {
                R.drawable.ic_bookmark_filled
            } else {
                R.drawable.ic_bookmark
            },
            description = if (favorited) "取消收藏" else "收藏本套搭配",
            tint = if (favorited) colors.accentPink else colors.textPrimary,
            onClick = onFavoriteClick,
        )
        Spacer(Modifier.width(WenwenTokens.Spacing.compactGap))
        HeaderIconButton(
            iconRes = R.drawable.ic_replace,
            description = "洗牌并刷新搭配，重搭整套，锁定的单品不动",
            tint = colors.textPrimary,
            onClick = onShuffleClick,
        )
    }
}

@Composable
private fun HeaderIconButton(
    iconRes: Int,
    description: String,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(WenwenTokens.Size.touchLarge)
            .clickable { onClick() }
            .semantics { role = Role.Button; contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(iconRes),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(WenwenTokens.Match.headerIconSize),
        )
    }
}

@Composable
private fun MatchBuilderSection(
    controller: MatchController,
    isDemo: Boolean,
    notice: String?,
    busy: Boolean = false,
    onNotice: (String?) -> Unit,
    onSaveClick: () -> Unit,
    photoFileFor: (String) -> File?,
    onOpenSelector: ((MatchSlot) -> Unit)? = null,
    onOpenTryOn: (com.wenwen.wardrobe.ui.today.TodayOutfit) -> Unit,
    tryOnEntryFor: (String?, List<String>) -> TryOnEntryState = { _, _ ->
        TryOnEntryState.TRY_THIS
    },
    tryOnUnseenFor: (String?, List<String>) -> Boolean = { _, _ -> false },
    onOpenTryOnEntry: (
        com.wenwen.wardrobe.ui.today.TodayOutfit, TryOnEntryState,
    ) -> Unit = { outfit, _ -> onOpenTryOn(outfit) },
    reduceMotion: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    // 构建区状态迁 MatchBuilderViewModel（Issue #344）：仍在构建区内
    // 无 key remember，构建区隐藏时独立重置，不提升到页面级。
    val builderViewModel = remember { MatchBuilderViewModel() }
    // 五行入场只在首次出现播（Issue #348）：返回页面不重播，
    // 标志随保存态保留；本次是否播在首帧锁存，不被标志翻转打断。
    var enteredOnce by rememberSaveable { mutableStateOf(false) }
    val animateEntrance = remember { !enteredOnce }
    LaunchedEffect(Unit) { enteredOnce = true }
    val scope = rememberCoroutineScope()
    @Suppress("UNUSED_EXPRESSION")
    controller.revision
    // 取消收藏进行期间同样冻结改搭配入口，防状态机竞态（终审 P2）。
    val saving = busy || controller.saveState is MatchSaveState.Saving

    fun onCompleteClick() {
        builderViewModel.completing = true
        scope.launch {
            delay(WenwenTokens.Motion.durationSwap.toLong())
            val outcome = controller.aiComplete()
            builderViewModel.completing = false
            onNotice(completeNotice(outcome))
        }
    }

    Column(modifier = modifier) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = WenwenTokens.Spacing.compactGap),
        ) {
            PreviewCard(
                controller = controller,
                isDemo = isDemo,
                photoFileFor = photoFileFor,
                entryState = tryOnEntryFor(
                    controller.currentTryOnOutfit()?.id,
                    controller.selectedItemIds(),
                ),
                hasUnseenResult = tryOnUnseenFor(
                    controller.currentTryOnOutfit()?.id,
                    controller.selectedItemIds(),
                ),
                onPreviewClick = { entry ->
                    val outfit = controller.currentTryOnOutfit()
                    if (outfit == null) {
                        onNotice("先选至少一件，再看试穿。")
                    } else {
                        onOpenTryOnEntry(outfit, entry)
                    }
                },
            )
            Spacer(Modifier.height(WenwenTokens.Spacing.inlineGap))
            Row(
                modifier = Modifier.fillMaxWidth().height(WenwenTokens.Size.touchLarge),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "选择单品",
                    style = WenwenTokens.Typography.bodyLine.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                // 随机换一件真入口（Issue #364）：只文字无洗牌图标，
                // 只换已选未锁定一件；全锁定或无候选置灰并说明原因。
                val canRandom = controller.canRandomReplace
                Box(
                    modifier = Modifier
                        .height(WenwenTokens.Size.touchLarge)
                        .clickable {
                            onNotice(randomReplaceNotice(controller, saving))
                        }
                        .semantics {
                            role = Role.Button
                            contentDescription = if (canRandom) {
                                "随机换一件，只换已选未锁定的单品"
                            } else {
                                "随机换一件，暂不可用，都锁定或没有备选"
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .height(WenwenTokens.Size.capsuleHeight)
                            .clip(WenwenTokens.Radius.capsule)
                            .background(
                                if (canRandom) {
                                    colors.iconBackground
                                } else {
                                    colors.surface
                                },
                            )
                            .padding(horizontal = WenwenTokens.Spacing.contentGap)
                            .alpha(if (canRandom) 1f else WenwenTokens.Alpha.disabled),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "随机换一件",
                            style = WenwenTokens.Typography.bodyTight,
                            color = colors.textPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }
            MatchSlot.entries.forEachIndexed { index, slot ->
                val notApplicable = slot == MatchSlot.TOP &&
                    controller.dressSelected &&
                    controller.itemOf(slot) == null
                SlotRow(
                    entranceIndex = index,
                    animateEntrance = animateEntrance,
                    reduceMotion = reduceMotion,
                    slot = slot,
                    item = controller.itemOf(slot),
                    locked = controller.isLocked(slot),
                    explicitEmpty = controller.isExplicitEmpty(slot),
                    notApplicable = notApplicable,
                    isDemo = isDemo,
                    photoFileFor = photoFileFor,
                    onRowClick = {
                        when {
                            saving -> onNotice("正在收藏，稍等一下再换。")
                            notApplicable ->
                                onNotice("连衣裙已覆盖上衣，上衣不用再选。")
                            // 锁定只防自动改（Issue #441）：亲手点行进选择页
                            // 换件/留空/AI 挑都放行，锁态保持。
                            onOpenSelector != null -> onOpenSelector(slot)
                            else -> builderViewModel.togglePicker(slot)
                        }
                    },
                    onLockClick = {
                        // 返回 null 表示切换失败，保持原提示不改（Issue #344）。
                        toggleLockNotice(controller, slot, saving)
                            ?.let(onNotice)
                    },
                )
                if (builderViewModel.pickerSlot == slot) {
                    Spacer(Modifier.height(WenwenTokens.Spacing.tinyGap))
                    SlotPicker(
                        slot = slot,
                        options = controller.optionsOf(slot),
                        currentId = controller.itemOf(slot)?.id,
                        isDemo = isDemo,
                        photoFileFor = photoFileFor,
                        onPick = { item ->
                            if (controller.replace(slot, item)) {
                                onNotice("${slot.label}已换成${item.name}。")
                                builderViewModel.pickerSlot = null
                            } else if (saving) {
                                onNotice("正在收藏，稍等一下再换。")
                            }
                        },
                    )
                }
                if (index < MatchSlot.entries.lastIndex) {
                    Spacer(Modifier.height(WenwenTokens.Spacing.tinyGap))
                }
            }
        }
        if (notice != null) {
            Text(
                notice,
                style = WenwenTokens.Typography.captionNotice,
                color = colors.textSecondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = WenwenTokens.Spacing.inlineGap)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        // AI 说明小字在双按钮上方（Issue #364）：13.5sp 次级色，
        // 亮色 #6E6E6E 对白底、暗色 #A89C8D 对暖黑底对比度均过 4.5:1，
        // 140% 字体允许换行，不截断不遮挡按钮。
        Text(
            "AI 补全只填空位，不替换已选单品",
            style = WenwenTokens.Typography.captionNote
                .scaledContent(LocalContentFontScale.current),
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = WenwenTokens.Spacing.inlineGap),
        )
        val navigationBarBottom =
            WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = WenwenTokens.Spacing.inlineGap,
                    bottom = navigationBarBottom +
                        WenwenTokens.BottomBar.height +
                        WenwenTokens.BottomBar.bottomMargin +
                        WenwenTokens.Spacing.compactGap,
                ),
            horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AiCompleteButton(
                completing = builderViewModel.completing || saving,
                onClick = {
                    if (!builderViewModel.completing && !saving) {
                        onCompleteClick()
                    }
                },
                modifier = Modifier.weight(1f),
            )
            SaveOutfitButton(
                saveState = controller.saveState,
                onClick = onSaveClick,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 保存搭配常驻按钮：描边次级形态，与 AI 补全等宽平分（Issue #364）。 */
@Composable
private fun SaveOutfitButton(
    saveState: MatchSaveState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = modifier
            .height(WenwenTokens.Size.secondaryButtonHeight)
            .clip(WenwenTokens.Radius.capsule)
            .background(colors.surface)
            .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule)
            .clickable { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = when (saveState) {
                    is MatchSaveState.Saved -> "搭配已保存"
                    MatchSaveState.Saving -> "正在保存这套搭配"
                    else -> "保存这套搭配"
                }
            },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(
                if (saveState is MatchSaveState.Saved) {
                    R.drawable.ic_bookmark_filled
                } else {
                    R.drawable.ic_bookmark
                },
            ),
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(WenwenTokens.Match.saveIconSize),
        )
        Spacer(Modifier.width(WenwenTokens.Spacing.inlineGap))
        Text(
            when (saveState) {
                is MatchSaveState.Saved -> "已保存"
                MatchSaveState.Saving -> "保存中…"
                else -> "保存搭配"
            },
            style = WenwenTokens.Typography.bodyTight,
            color = colors.textPrimary,
            maxLines = 1,
        )
    }
}

/**
 * 全宽预览卡（Issue #364/#437）：拼图横向铺满；试穿入口移到
 * 预览条下方整宽按钮，不再压住单品图，label 随真实状态变脸
 * （试穿这套/生成中·看进度/看上身效果），整卡与按钮同一入口。
 */
@Composable
private fun PreviewCard(
    controller: MatchController,
    isDemo: Boolean,
    photoFileFor: (String) -> File?,
    entryState: TryOnEntryState = TryOnEntryState.TRY_THIS,
    hasUnseenResult: Boolean = false,
    onPreviewClick: (TryOnEntryState) -> Unit,
) {
    val colors = LocalWenwenColors.current
    val missing = controller.emptySlots.filterNot {
        controller.isExplicitEmpty(it) ||
            (it == MatchSlot.TOP && controller.dressSelected)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(WenwenTokens.Radius.cardLarge)
            .background(colors.surface)
            .clickable { onPreviewClick(entryState) }
            .semantics {
                role = Role.Button
                contentDescription = if (hasUnseenResult) {
                    "试穿图好了，未查看。${entryState.label}，" +
                        "当前搭配共 ${controller.selectedCount} 件"
                } else {
                    "${entryState.label}，当前搭配共 ${controller.selectedCount} 件"
                }
            }
            .padding(WenwenTokens.Spacing.looseGap),
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(WenwenTokens.Match.previewHeight)) {
            FlatLayPreview(
                controller = controller,
                isDemo = isDemo,
                photoFileFor = photoFileFor,
            )
        }
        Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "当前搭配共 ${controller.selectedCount} 件",
                    style = WenwenTokens.Typography.bodyTight,
                    color = colors.textPrimary,
                    maxLines = 1,
                )
                Text(
                    if (missing.isEmpty()) {
                        "都选好了，不满五件也能保存"
                    } else {
                        "还空着" + missing.joinToString("、") { it.label } +
                            "，不满五件也能保存"
                    },
                    style = WenwenTokens.Typography.captionRelaxed,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(WenwenTokens.Spacing.compactGap))
            // 试穿入口（Issue #437）：预览条下方主按钮，热区 48dp，
            // 不压单品图，label 随真实状态变脸；未查看结果亮红点
            // （Issue #438），不改变按钮几何。
            Box {
            Box(
                modifier = Modifier
                    .height(WenwenTokens.Size.secondaryButtonHeight)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.primaryButton)
                    .clickable { onPreviewClick(entryState) }
                    .clearAndSetSemantics {}
                    .padding(horizontal = WenwenTokens.Spacing.contentGap),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.inlineGap),
                ) {
                    Icon(
                        painterResource(R.drawable.ic_expand),
                        contentDescription = null,
                        tint = colors.onPrimaryButton,
                        modifier = Modifier.size(WenwenTokens.Size.iconSmall),
                    )
                    Text(
                        entryState.label,
                        style = WenwenTokens.Typography.bodyLine.copy(
                            fontWeight = FontWeight.SemiBold,
                        ).scaledContent(LocalContentFontScale.current),
                        color = colors.onPrimaryButton,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (hasUnseenResult) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(WenwenTokens.Match.unseenDotSize)
                        .clip(WenwenTokens.Radius.capsule)
                        .background(colors.accentPink),
                )
            }
            }
        }
    }
}

/**
 * 平铺预览全宽五格横排：演示初始五件用真人演示图，
 * 真实单品平铺真实照片，缺图走图示占位，空位加号虚线框。
 */
@Composable
private fun FlatLayPreview(
    controller: MatchController,
    isDemo: Boolean,
    photoFileFor: (String) -> File?,
) {
    val colors = LocalWenwenColors.current
    val initialIds = setOf(
        "top-knit", "bottom-trousers", "outer-coat", "shoes-loafers", "bag-tote",
    )
    val selectedIds = MatchSlot.entries.mapNotNull {
        controller.itemOf(it)?.id
    }.toSet()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(WenwenTokens.Radius.cardSmall)
            .background(garmentBoxColor())
            .clearAndSetSemantics {},
    ) {
        if (isDemo && selectedIds == initialIds) {
            Image(
                painter = painterResource(R.drawable.demo_match_hero),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Row(
                modifier = Modifier.fillMaxSize().padding(WenwenTokens.Spacing.inlineGap),
                horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.inlineGap),
            ) {
                MatchSlot.entries.forEach { slot ->
                    val item = controller.itemOf(slot)
                    val notApplicable = slot == MatchSlot.TOP &&
                        controller.dressSelected && item == null
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(WenwenTokens.Match.flatLayShape)
                            .background(garmentBoxColor())
                            .then(
                                if (item == null) {
                                    Modifier.dashedBorder(colors.textSecondary)
                                } else {
                                    Modifier
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        val photoBitmap =
                            rememberItemPhoto(item?.photoHash, photoFileFor)
                        when {
                            photoBitmap != null && item != null -> Image(
                                bitmap = photoBitmap,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            isDemo && item?.imageRes != null -> Image(
                                painterResource(item.imageRes),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            item != null -> Canvas(
                                modifier = Modifier.fillMaxSize().padding(WenwenTokens.Spacing.inlineGap),
                            ) {
                                drawGarment(
                                    item.kind,
                                    garmentColor(item.colorTier),
                                )
                            }
                            notApplicable -> Text(
                                "不适用",
                                style = WenwenTokens.Typography.label,
                                color = colors.textSecondary,
                                maxLines = 1,
                            )
                            else -> Icon(
                                painterResource(R.drawable.ic_plus),
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(WenwenTokens.Size.iconLarge),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 空位虚线框（Issue #364 配饰空位与预览空格同口径）。 */
private fun Modifier.dashedBorder(
    color: androidx.compose.ui.graphics.Color,
): Modifier = drawBehind {
    drawRoundRect(
        color = color.copy(alpha = WenwenTokens.Alpha.dashedBorder),
        cornerRadius = CornerRadius(
            WenwenTokens.Match.flatLayCornerRadius.toPx(),
            WenwenTokens.Match.flatLayCornerRadius.toPx(),
        ),
        style = Stroke(
            width = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(
                floatArrayOf(
                    WenwenTokens.Match.dashOnLength.toPx(),
                    WenwenTokens.Match.dashOffLength.toPx(),
                ),
            ),
        ),
    )
}

/**
 * 五行紧凑行（Issue #364）：标准行约 64dp，配饰空位 58dp；
 * 品类小字在名称上方，删左侧品类列；锁图标单独表达锁定，
 * 未锁描边、锁定粉色填充加边框，删已锁定文字；
 * 锁视觉 22dp、热区 48dp，箭头保留不单独朗读。
 * TalkBack 品类、名称、状态合并朗读。
 */
@Composable
private fun SlotRow(
    entranceIndex: Int = 0,
    animateEntrance: Boolean = false,
    reduceMotion: Boolean = false,
    slot: MatchSlot,
    item: MatchItem?,
    locked: Boolean,
    explicitEmpty: Boolean = false,
    notApplicable: Boolean,
    isDemo: Boolean,
    photoFileFor: (String) -> File?,
    onRowClick: () -> Unit,
    onLockClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    val rowHeight = when {
        notApplicable -> WenwenTokens.Match.slotRowCompactHeight
        slot == MatchSlot.ACCESSORY && item == null ->
            WenwenTokens.Match.slotRowCompactHeight
        else -> WenwenTokens.Match.slotRowHeight
    }
    val entranceAlpha = rememberStaggeredEntranceAlpha(
        index = entranceIndex,
        animate = animateEntrance,
        reduceMotion = reduceMotion,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeight)
            .alpha(entranceAlpha)
            .clip(WenwenTokens.Radius.cardSmall)
            .background(colors.surface)
            .then(
                if (locked) {
                    Modifier.border(1.dp, colors.accentPink, WenwenTokens.Radius.cardSmall)
                } else {
                    Modifier
                },
            )
            .clickable { onRowClick() }
            .padding(
                    start = WenwenTokens.Spacing.looseGap,
                    end = WenwenTokens.Spacing.inlineGap,
                )
            .semantics {
                role = Role.Button
                contentDescription = when {
                    notApplicable -> "上衣，连衣裙已覆盖，不适用"
                    item == null && explicitEmpty -> "${slot.label}，已留空不穿，点按可改"
                    item == null -> "${slot.label}，未选择，点按去挑选"
                    locked -> "${slot.label}，${item.name}，已锁定"
                    else -> "${slot.label}，${item.name}，未锁定，点按替换"
                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(
                    if (rowHeight == WenwenTokens.Match.slotRowCompactHeight) {
                        WenwenTokens.Match.slotThumbCompactSize
                    } else {
                        WenwenTokens.Match.slotThumbSize
                    },
                )
                .clip(WenwenTokens.Radius.smallSurface)
                .background(garmentBoxColor())
                .then(
                    if (item == null) {
                        Modifier.dashedBorder(colors.textSecondary)
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            val photoBitmap = rememberItemPhoto(item?.photoHash, photoFileFor)
            when {
                photoBitmap != null && item != null -> Image(
                    bitmap = photoBitmap,
                    contentDescription = "${item.name}的照片",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                isDemo && item?.imageRes != null -> Image(
                    painterResource(item.imageRes),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                item != null -> Canvas(
                    modifier = Modifier.fillMaxSize().padding(WenwenTokens.Spacing.inlineGap),
                ) {
                    drawGarment(item.kind, garmentColor(item.colorTier))
                }
                else -> Icon(
                    painterResource(R.drawable.ic_plus),
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(WenwenTokens.Size.iconLarge),
                )
            }
        }
        Spacer(Modifier.width(WenwenTokens.Spacing.looseGap))
        Column(
            modifier = Modifier.weight(1f),
        ) {
            Text(
                slot.label,
                style = WenwenTokens.Typography.slotLabel
                    .scaledContent(LocalContentFontScale.current),
                color = colors.textSecondary,
                maxLines = 1,
            )
            Text(
                when {
                    notApplicable -> "连衣裙已覆盖，不适用"
                    item == null && explicitEmpty -> "已留空 · 不穿"
                    item == null -> "未选择"
                    else -> item.name
                },
                style = WenwenTokens.Typography.bodyTight
                    .scaledContent(LocalContentFontScale.current),
                color = if (item == null) {
                    colors.textSecondary
                } else {
                    colors.textPrimary
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (item != null) {
            Box(
                modifier = Modifier
                    .size(WenwenTokens.Size.touchLarge)
                    .clickable { onLockClick() }
                    .semantics {
                        role = Role.Button
                        selected = locked
                        contentDescription = if (locked) {
                            "${slot.label}已锁定，双击解锁"
                        } else {
                            "${slot.label}未锁定，双击锁定"
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                val lockScale = rememberExpressivePulseScale(
                    active = locked,
                    peak = WenwenTokens.Motion.expressivePeakIcon,
                    reduceMotion = reduceMotion,
                )
                Box(
                    modifier = Modifier
                        .size(WenwenTokens.Match.lockButtonSize)
                        .graphicsLayer {
                            scaleX = lockScale
                            scaleY = lockScale
                        }
                        .clip(WenwenTokens.Radius.capsule)
                        .background(
                            if (locked) colors.accentPink else colors.pageBackground,
                        )
                        .border(
                            if (locked) WenwenTokens.Match.lockBorderWidth else 1.dp,
                            if (locked) colors.accentCamel else colors.iconBackground,
                            WenwenTokens.Radius.capsule,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(
                            if (locked) R.drawable.ic_lock else R.drawable.ic_lock_open,
                        ),
                        contentDescription = null,
                        tint = if (locked) {
                            WenwenTokens.lightColors.textPrimary
                        } else {
                            colors.textPrimary
                        },
                        modifier = Modifier.size(WenwenTokens.Match.lockIconSize),
                    )
                }
            }
        }
        if (!notApplicable) {
            Icon(
                painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(WenwenTokens.Size.iconMedium),
            )
        }
    }
}

/** 部位选择列表，当前件带已选标记。 */
@Composable
private fun SlotPicker(
    slot: MatchSlot,
    options: List<MatchItem>,
    currentId: String?,
    isDemo: Boolean,
    photoFileFor: (String) -> File?,
    onPick: (MatchItem) -> Unit,
) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(WenwenTokens.Radius.cardSmall)
            .background(colors.surface)
            .padding(WenwenTokens.Spacing.cardGap),
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
    ) {
        Text(
            "选${slot.label}",
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap)) {
            options.forEach { option ->
                val isCurrent = option.id == currentId
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onPick(option) }
                        .semantics {
                            role = Role.Button
                            selected = isCurrent
                            contentDescription = "${option.name}，${option.detail}" +
                                if (isCurrent) "，当前已选" else ""
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.tinyGap),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(WenwenTokens.Match.pickerThumbHeight)
                            .clip(WenwenTokens.Radius.cardSmall)
                            .background(garmentBoxColor())
                            .then(
                                if (isCurrent) {
                                    Modifier.border(
                                        1.dp,
                                        colors.textPrimary,
                                        WenwenTokens.Radius.cardSmall,
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        val photoBitmap = rememberItemPhoto(option.photoHash, photoFileFor)
                        if (photoBitmap != null) {
                            Image(bitmap = photoBitmap, contentDescription = "${option.name}的照片", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        } else if (isDemo && option.imageRes != null) {
                            Image(painterResource(option.imageRes), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        } else {
                            Canvas(modifier = Modifier.fillMaxSize().padding(WenwenTokens.Spacing.inlineGap)) {
                                drawGarment(option.kind, garmentColor(option.colorTier))
                            }
                        }
                        if (isCurrent) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(WenwenTokens.Spacing.tinyGap)
                                    .size(WenwenTokens.Match.pickerCheckSize)
                                    .clip(WenwenTokens.Radius.capsule)
                                    .background(colors.primaryButton),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painterResource(R.drawable.ic_check),
                                    contentDescription = null,
                                    tint = colors.onPrimaryButton,
                                    modifier = Modifier.size(WenwenTokens.Match.pickerCheckIconSize),
                                )
                            }
                        }
                    }
                    Text(
                        option.name,
                        style = WenwenTokens.Typography.caption.scaledContent(LocalContentFontScale.current),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun AiCompleteButton(
    completing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = modifier
            .height(WenwenTokens.Size.secondaryButtonHeight)
            .clip(WenwenTokens.Radius.capsule)
            .background(colors.primaryButton.copy(
                    alpha = if (completing) {
                        WenwenTokens.Alpha.disabledContainer
                    } else {
                        1f
                    },
                ))
            .clickable(enabled = !completing) { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = if (completing) "AI 补全，正在处理" else "AI 补全"
            },
        contentAlignment = Alignment.Center,
    ) {
        if (completing) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
            ) {
                CircularProgressIndicator(
                    color = colors.onPrimaryButton,
                    modifier = Modifier.size(WenwenTokens.Size.iconMedium),
                )
                Text(
                    "正在补全…",
                    style = WenwenTokens.Typography.body.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onPrimaryButton,
                )
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
            ) {
                Icon(
                    painterResource(R.drawable.ic_ai_sparkle),
                    contentDescription = null,
                    tint = colors.onPrimaryButton,
                    modifier = Modifier.size(WenwenTokens.Size.iconLarge),
                )
                Text(
                    "AI 补全",
                    style = WenwenTokens.Typography.aiCompleteLabel,
                    color = colors.onPrimaryButton,
                )
                Icon(
                    painterResource(R.drawable.ic_arrow_right),
                    contentDescription = null,
                    tint = colors.onPrimaryButton,
                    modifier = Modifier.size(WenwenTokens.Size.iconMedium),
                )
            }
        }
    }
}

@Composable
private fun MatchLoadingCard() {
    val colors = LocalWenwenColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(WenwenTokens.Radius.cardLarge)
            .background(colors.surface)
            .padding(WenwenTokens.Spacing.sectionGap),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        Box(
            modifier = Modifier
                .size(WenwenTokens.Size.touchLarge)
                .clip(WenwenTokens.Radius.capsule)
                .background(colors.iconBackground),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.ic_ai_sparkle),
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(WenwenTokens.Size.iconGrid),
            )
        }
        Text(
            "正在准备你的衣橱…",
            style = WenwenTokens.Typography.titleSmall,
            color = colors.textPrimary,
        )
        Text(
            "单品马上列好。",
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun MatchEmptyWardrobeGuide(onImportClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(WenwenTokens.Radius.cardLarge)
            .background(colors.surface)
            .padding(WenwenTokens.Spacing.pageMargin),
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        Text(
            "还没有单品",
            style = WenwenTokens.Typography.titleSmall,
            color = colors.textPrimary,
        )
        Text(
            "先录入几件常穿的，就能开始搭配。",
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
        )
        WenwenPrimaryButton(text = "去录入衣服", onClick = onImportClick)
    }
}

@Composable
private fun MatchErrorBanner(
    title: String,
    message: String,
    retryLabel: String,
    onRetry: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(WenwenTokens.Radius.cardSmall)
            .background(colors.surface)
            .padding(
                horizontal = WenwenTokens.Spacing.contentGap,
                vertical = WenwenTokens.Spacing.compactGap,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
    ) {
        Icon(
            painterResource(R.drawable.ic_info),
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(WenwenTokens.Size.iconLarge),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = WenwenTokens.Typography.caption.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                maxLines = 1,
            )
            Text(
                message,
                style = WenwenTokens.Typography.label,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        WenwenChip(label = retryLabel, selected = false, onClick = onRetry)
    }
}

/** Preview 显式演示：演示池加演示徽标，保存明示演示不能落库。 */
@Composable
private fun MatchDemoPreview(emptySlot: MatchSlot? = null) {
    MatchScreen(
        onNavigate = {},
        state = MatchUiState.Content(),
        controller = remember { demoMatchController(emptySlot = emptySlot) },
        isDemo = true,
        onSaveOutfit = {
            SaveOutfitResult.Failure("演示数据不能保存，录入真实衣服后就能保存。")
        },
    )
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun MatchLightPreview() {
    WenwenWardrobeTheme(darkTheme = false) { MatchDemoPreview() }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun MatchDarkPreview() {
    WenwenWardrobeTheme(darkTheme = true) { MatchDemoPreview() }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun MatchEmptySlotPreview() {
    WenwenWardrobeTheme(darkTheme = false) {
        MatchDemoPreview(emptySlot = MatchSlot.ACCESSORY)
    }
}
