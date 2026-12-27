package com.wenwen.wardrobe.ui.match

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.Animatable
import com.wenwen.wardrobe.ui.theme.WenwenMotion
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.components.WenwenPrimaryHeader
import com.wenwen.wardrobe.ui.components.rememberStaggeredEntranceAlpha
import com.wenwen.wardrobe.ui.components.rememberItemPhoto
import com.wenwen.wardrobe.ui.components.WenwenChip
import com.wenwen.wardrobe.ui.components.WenwenPrimaryButton
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.tryon.TryOnEntryState
import com.wenwen.wardrobe.ui.theme.LocalContentFontScale
import com.wenwen.wardrobe.ui.notice.ForwardTopNotice
import com.wenwen.wardrobe.ui.notice.TopNoticeKind
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.LocalWenwenDarkTheme
import com.wenwen.wardrobe.ui.theme.scaledContent
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.today.drawGarment
import com.wenwen.wardrobe.ui.today.garmentColor
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** 抬起或取消判定（扇形手势跟踪用，框架同名扩展当前版本不可见）。 */
private fun PointerInputChange.changedToUpOrCanceled(): Boolean =
    previousPressed && !pressed

/**
 * 手势仲裁共享状态（Issue #599）：整页纵向仲裁、部位带长按
 * 扇形与卡片点按共用一个指针状态机口径。方向一旦锁定，
 * 长按等待立即中止；扇形接管后整页松手不再换套。
 */
private class MatchGestureHolder {
    var direction: MatchGestureDirection = MatchGestureDirection.UNDECIDED
    var fanTakenOver: Boolean = false
    /** 本次指针会话是否已取消点按（方向锁定或扇形接管）。 */
    var tapCancelled: Boolean = false
    fun reset() {
        direction = MatchGestureDirection.UNDECIDED
        fanTakenOver = false
        tapCancelled = false
    }
}

/**
 * 03 搭配页（Issue #520 A 方案、#598 四槽、#625 容器卡与
 * 强制一屏）：四槽白色容器卡纵向排列（外套、上衣、下装、
 * 鞋），标题进卡，中列洗色区单品完整显示、两侧露边容器内
 * 渐隐，末尾「不穿」虚线空位页；一屏不滚动，高度账见
 * DesignTokens.Match；长按单品
 * 420ms 扇形弹出锁定、围绕它、不穿三动作，滑选
 * 高亮加轻震，松手执行，滑回中心死区取消，顶部部位扇形朝下
 * 防出屏。顶栏只留 AI 补全图标（只填空位），无副标题常驻手势
 * 小字与首次轻提示；AI 理由有真实理由才显示一行、无理由整行
 * 隐藏；底部心动描边按钮加试穿主按钮，心动即保存收藏动作，
 * 试穿 label 随真实试穿状态变脸、未查看红点保留（#437/#438）。
 * 字号三档：标题 24、正文 15、说明 13（#524 全仓三档），顶栏走共享 Header。
 * 生产候选池只含 Room 未删除单品和真实照片（Issue #165），
 * 保存走宿主落库，成功回执才显示已保存，保存允许不满四件。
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
    /** 空槽点按入口：宿主提供时进 18 单品选择器（Issue #599）。 */
    onOpenSelector: ((MatchSlot) -> Unit)? = null,
    /** 已有单品点按进大图详情（Issue #599），宿主带 itemId 导航。 */
    onOpenItemDetail: ((String) -> Unit)? = null,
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
    /** 减少动效（Issue #348）：四带入场直接全显。 */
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
    // 扇形菜单展开态（Issue #520）：页面级持有，overlay 盖全屏。
    var fanState by remember { mutableStateOf<FanMenuState?>(null) }
    var rootSizePx by remember { mutableStateOf(IntSize.Zero) }

    fun onSaveClick() {
        val saveState = controller.saveState
        val request = controller.beginSave()
        when {
            request != null -> {
                viewModel.showNotice(null)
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
                    viewModel.showNotice(when (result) {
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
                    })
                    viewModel.bumpVersion()
                }
            }
            else -> viewModel.showNotice(saveNoRequestNotice(saveState))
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
            viewModel.showNotice(if (removed &&
                controller.clearSavedAfterUnfavorite(saved.outfitId)
            ) {
                "已取消收藏。"
            } else {
                "取消收藏没成功，这套还在收藏里，可以再试一次。"
            })
            viewModel.bumpVersion()
        }
    }

    // 搭配 notice 走顶部浮层统一通道（#547），不占布局。
    ForwardTopNotice(
        text = viewModel.notice,
        kind = if (viewModel.notice?.let {
                it.contains("失败") || it.contains("没成功")
            } == true
        ) {
            TopNoticeKind.ERROR
        } else {
            TopNoticeKind.INFO
        },
        key = viewModel.noticeSeq,
    )
    val builderVisible = state is MatchUiState.Content ||
        (state is MatchUiState.Error && controller.selectedCount > 0)
    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { rootSizePx = it.size },
    ) {
    Column(
        modifier = Modifier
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
            onAiCompleteClick = {
                if (viewModel.unfavoriting) {
                    viewModel.showNotice("正在收藏，稍等一下再补全。")
                } else {
                    viewModel.showNotice(completeNotice(controller.aiComplete()))
                }
                viewModel.bumpVersion()
            },
        )
        Spacer(Modifier.height(WenwenTokens.Match.headerContentGap))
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
                        busy = viewModel.unfavoriting,
                        favorited = controller.saveState is MatchSaveState.Saved,
                        onHeartClick = { onFavoriteClick() },
                        rootSizePx = rootSizePx,
                        onNotice = { viewModel.showNotice(it); viewModel.bumpVersion() },
                        onFanStateChange = { next ->
                            // 新按压覆盖旧收回动画：旧 session 的
                            // 迟到更新与清理不许盖掉新会话（#534）。
                            val current = fanState
                            if (next == null) {
                                fanState = null
                            } else if (current == null ||
                                fanSessionAccepts(
                                    current.sessionId, next.sessionId,
                                )
                            ) {
                                fanState = next
                            }
                        },
                        onFanClear = { sessionId ->
                            if (fanState?.sessionId == sessionId) {
                                fanState = null
                            }
                        },
                        photoFileFor = photoFileFor,
                        onOpenSelector = onOpenSelector,
                        onOpenItemDetail = onOpenItemDetail,
                        // 错误态禁用整页上下滑换套（Issue #599）。
                        pageGestureEnabled = false,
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
                    busy = viewModel.unfavoriting,
                    favorited = controller.saveState is MatchSaveState.Saved,
                    onHeartClick = { onFavoriteClick() },
                    rootSizePx = rootSizePx,
                    onNotice = { viewModel.showNotice(it); viewModel.bumpVersion() },
                    onFanStateChange = { next ->
                        // 新按压覆盖旧收回动画：旧 session 的
                        // 迟到更新与清理不许盖掉新会话（#534）。
                        val current = fanState
                        if (next == null) {
                            fanState = null
                        } else if (current == null ||
                            fanSessionAccepts(current.sessionId, next.sessionId)
                        ) {
                            fanState = next
                        }
                    },
                    onFanClear = { sessionId ->
                        if (fanState?.sessionId == sessionId) {
                            fanState = null
                        }
                    },
                    photoFileFor = photoFileFor,
                    onOpenSelector = onOpenSelector,
                    onOpenItemDetail = onOpenItemDetail,
                    // 内容带错误横幅同错误态禁用整页换套（#599）。
                    pageGestureEnabled = state.warning == null,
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
    fanState?.let { fan ->
        FanMenuOverlay(
            state = fan,
            locked = controller.isLocked(fan.slot),
            reduceMotion = reduceMotion,
            onPhaseSettled = { settled ->
                if (settled == FanPhase.Open &&
                    fanState?.sessionId == fan.sessionId &&
                    fanState?.phase == FanPhase.Opening
                ) {
                    fanState = fanState?.copy(phase = FanPhase.Open)
                }
            },
        )
    }
    }
}

/**
 * 搭配顶栏（Issue #520 建、#598 收敛）：一级共享 Header 只留
 * 标题与 AI 补全图标，无副标题常驻手势小字；洗牌图标与收藏
 * 书签移除，心动保存移到底部描边按钮，洗牌能力保留待片3
 * 整页上下滑接替。图标视觉 24dp、热区 48x48dp。
 */
@Composable
private fun MatchHeader(
    isDemo: Boolean,
    onAiCompleteClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    WenwenPrimaryHeader(
        title = "搭配",
        isDemo = isDemo,
    ) {
        HeaderIconButton(
            iconRes = R.drawable.ic_ai_sparkle,
            description = "AI 补全，只填空位，不替换已选单品",
            tint = colors.textPrimary,
            onClick = onAiCompleteClick,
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

/**
 * 搭配构建区（Issue #520 建、#598 四槽、#625 容器卡强制
 * 一屏）：AI 理由一行（有真实理由才显示、无理由隐藏不留
 * 白，余量落卡按钮距）、四槽容器卡与底部心动描边加试穿
 * 主按钮。强制一屏不滚动：卡高按可用高弹性收缩保一屏，
 * 不裁字不缩热区；按钮视觉 40、热区 48 独立外扩不占布局
 * 高且只探进上下间距不抢卡片手势。无共几件摘要，缺口由
 * 空槽本身表达。
 */
@Composable
private fun MatchBuilderSection(
    controller: MatchController,
    isDemo: Boolean,
    busy: Boolean = false,
    favorited: Boolean,
    onHeartClick: () -> Unit,
    rootSizePx: IntSize,
    onNotice: (String?) -> Unit,
    onFanStateChange: (FanMenuState?) -> Unit,
    onFanClear: (Long) -> Unit = {},
    photoFileFor: (String) -> File?,
    onOpenSelector: ((MatchSlot) -> Unit)? = null,
    onOpenItemDetail: ((String) -> Unit)? = null,
    /** 整页上下滑换套开关：错误态禁用（Issue #599）。 */
    pageGestureEnabled: Boolean = true,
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
    val density = LocalDensity.current
    val gestureScope = rememberCoroutineScope()
    val gestureHolder = remember { MatchGestureHolder() }
    // 整页跟手预览位移（像素，Issue #599）：只平移带区，
    // 顶栏与底部按钮不动；半拖松手弹簧回弹不执行。
    var previewOffsetPx by remember { mutableStateOf(0f) }
    // 四带入场只在首次出现播（Issue #348）：返回页面不重播，
    // 标志随保存态保留；本次是否播在首帧锁存，不被标志翻转打断。
    var enteredOnce by rememberSaveable { mutableStateOf(false) }
    val animateEntrance = remember { !enteredOnce }
    LaunchedEffect(Unit) { enteredOnce = true }
    @Suppress("UNUSED_EXPRESSION")
    controller.revision
    // 取消收藏进行期间同样冻结改搭配入口，防状态机竞态（终审 P2）。
    val saving = busy || controller.saveState is MatchSaveState.Saving
    // 整页手势禁用（warning/错误/saving）时清空共享会话，
    // 防旧方向/取消态让后续点按双击长按持续失效（#599）。
    LaunchedEffect(pageGestureEnabled, saving) {
        if (!pageGestureEnabled || saving) gestureHolder.reset()
    }

    fun onFanAction(slot: MatchSlot, action: FanAction) {
        if (saving) {
            onNotice("正在收藏，稍等一下再改搭配。")
            return
        }
        val item = controller.itemOf(slot)
        onNotice(
            when (action) {
                // 扇形三项（Issue #599）：换一件移出扇形归横滑。
                // 扇形与角标共用统一锁命令（Issue #550）。
                FanAction.LOCK -> toggleMatchLockNotice(controller, slot)
                FanAction.AROUND -> when {
                    item == null -> "${slot.label}还没有单品，先选一件再围绕它搭。"
                    else -> {
                        val outcome = controller.aroundSlot(slot)
                        if (outcome.changed) {
                            "已围绕${item.name}补齐空位，它已锁定。"
                        } else if (outcome.missingSlots.isEmpty()) {
                            "已锁定${item.name}，其余部位都选好了。"
                        } else {
                            "已锁定${item.name}，" +
                                outcome.missingSlots.joinToString("、") { it.label } +
                                "还没有可补的单品。"
                        }
                    }
                }
                FanAction.SKIP -> if (controller.clearSlot(slot)) {
                    "${slot.label}已留空，不穿这一件。"
                } else {
                    "${slot.label}暂时留空不了，当前选择还在。"
                }
            },
        )
    }

    // 整页上下滑换一套（Issue #599）：未锁定全换，锁定与
    // 亲手留空不动，复用 shuffleUnlocked；无可换明说不静默。
    fun onPageShuffle() {
        if (saving) {
            onNotice("正在收藏，稍等一下再换。")
            return
        }
        val changed = controller.shuffleUnlocked()
        onNotice(
            if (changed > 0) {
                "已换一套，锁定的和留空的没动。"
            } else {
                "没有能换的，锁定的和留空的没动，其余没有备选。"
            },
        )
    }

    // 已有单品点按进大图详情（Issue #599）：收藏中只读放行，
    // 不改搭配；宿主未接详情时明说不假装跳转。
    fun onItemTap(item: MatchItem) {
        if (onOpenItemDetail != null) {
            onOpenItemDetail(item.id)
        } else {
            onNotice("${item.name}的详情还没接好，当前选择还在。")
        }
    }

    // 双击当前单品快速锁定/解锁（Issue #599）：与扇形、角标
    // 共用统一锁命令，收藏中拦截明说。
    fun onItemDoubleTap(slot: MatchSlot) {
        if (saving) {
            onNotice("正在收藏，稍等一下再改搭配。")
            return
        }
        onNotice(toggleMatchLockNotice(controller, slot))
    }

    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .weight(1f)
                .pointerInput(pageGestureEnabled, saving, reduceMotion) {
                    if (!pageGestureEnabled || saving) {
                        return@pointerInput
                    }
                    val triggerDp = WenwenTokens.Match.gestureShuffleTrigger.value
                    awaitPointerEventScope {
                        while (true) {
                            val down = awaitFirstDown(
                                pass = PointerEventPass.Initial,
                                requireUnconsumed = false,
                            )
                            gestureHolder.reset()
                            // 快甩速度采样（dp）：抬手前 100ms
                            // 窗口估算，不依赖平台 VelocityTracker。
                            val samples = mutableListOf(
                                down.uptimeMillis to 0f,
                            )
                            var direction = MatchGestureDirection.UNDECIDED
                            var scrollableAtLock: Boolean? = null
                            var cancelled = false
                            var lastDyPx = 0f
                            while (true) {
                                val event = awaitPointerEvent(
                                    PointerEventPass.Initial,
                                )
                                // 第二根手指落下取消整页手势，防误触。
                                if (event.changes.count { it.pressed } > 1) {
                                    cancelled = true
                                }
                                val change = event.changes.firstOrNull {
                                    it.id == down.id
                                } ?: continue
                                samples += change.uptimeMillis to
                                    with(density) {
                                        (change.position.y -
                                            down.position.y).toDp().value
                                    }
                                val dxPx = change.position.x - down.position.x
                                val dyPx = change.position.y - down.position.y
                                lastDyPx = dyPx
                                if (direction ==
                                    MatchGestureDirection.UNDECIDED
                                ) {
                                    direction = matchGestureDirection(
                                        dxDp = with(density) { dxPx.toDp().value },
                                        dyDp = with(density) { dyPx.toDp().value },
                                        lockDp = WenwenTokens.Match
                                            .gestureDirectionLock.value,
                                        verticalRatio = WenwenTokens.Match
                                            .gestureVerticalRatio,
                                    )
                                    gestureHolder.direction = direction
                                    if (direction !=
                                        MatchGestureDirection.UNDECIDED
                                    ) {
                                        gestureHolder.tapCancelled = true
                                        // 超高判定在方向锁定时锁存，
                                        // 同一手势不中途切换模式。
                                        // 强制一屏无滚动（#625）：
                                        // 纵向恒为换套候选。
                                        scrollableAtLock = false
                                    }
                                }
                                val scrollable = scrollableAtLock ?: false
                                if (direction ==
                                    MatchGestureDirection.VERTICAL &&
                                    !scrollable && !cancelled &&
                                    !gestureHolder.fanTakenOver
                                ) {
                                    // 纵向接管：消费移动阻止 Pager 与
                                    // 页面滚动，跟手预览阻尼平移；
                                    // reduce-motion 不平移只判定。
                                    if (change.positionChange() != Offset.Zero) {
                                        change.consume()
                                    }
                                    if (!reduceMotion) {
                                        val previewDp = matchPreviewOffsetDp(
                                            dragDp = with(density) {
                                                dyPx.toDp().value
                                            },
                                            damping = WenwenTokens.Match
                                                .gesturePreviewDamping,
                                            triggerDp = triggerDp,
                                        )
                                        // 同一手势协程内直接跟手，
                                        // 不逐事件启动协程防竞态抖动。
                                        previewOffsetPx = with(density) {
                                            previewDp.dp.toPx()
                                        }
                                    }
                                }
                                if (change.changedToUpOrCanceled()) {
                                    if (direction ==
                                        MatchGestureDirection.VERTICAL &&
                                        !cancelled &&
                                        !gestureHolder.fanTakenOver
                                    ) {
                                        val velocityDpPerSec =
                                            matchFlingVelocityDpPerSec(samples)
                                        val shouldShuffle = matchShouldShuffle(
                                            offsetDp = with(density) {
                                                lastDyPx.toDp().value
                                            },
                                            velocityDpPerSec = velocityDpPerSec,
                                            scrollable = scrollable,
                                            triggerDp = triggerDp,
                                            flingVelocityDpPerSec =
                                                WenwenTokens.Match
                                                    .gestureFlingVelocityDpPerSec,
                                            flingMinOffsetDp = WenwenTokens.Match
                                                .gestureFlingMinOffset.value,
                                        )
                                        // 快甩换套先消费抬起，阻止
                                        // 超高滚动同时启动惯性 fling；
                                        // 慢拖不消费放行滚动。
                                        if (shouldShuffle) {
                                            change.consume()
                                            onPageShuffle()
                                        } else if (!scrollable) {
                                            change.consume()
                                        }
                                    }
                                    // 半拖松手回弹；触发后新套从
                                    // 偏移处弹簧滑回原位。
                                    val reboundFrom = previewOffsetPx
                                    gestureScope.launch {
                                        if (reduceMotion || reboundFrom == 0f) {
                                            previewOffsetPx = 0f
                                        } else {
                                            Animatable(reboundFrom).animateTo(
                                                0f, WenwenMotion.matchReboundSpec(false),
                                            ) { previewOffsetPx = value }
                                        }
                                    }
                                    // 会话状态保留到下一次按下，
                                    // 单击等双击窗回调仍可读
                                    // 本次方向/取消结论（#599）。
                                    break
                                }
                            }
                        }
                    }
                },
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = previewOffsetPx },
        ) {
            // AI 理由一行（Issue #598）：有真实理由才显示胶囊行，
            // 无理由整行不组合不留空高，不造假。
            controller.aiReason?.let { reason ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(WenwenTokens.Match.aiStripHeight)
                        .clip(WenwenTokens.Radius.capsule)
                        .background(colors.aiStrip)
                        .padding(
                            horizontal = WenwenTokens.Spacing.contentGap,
                        )
                        .semantics {
                            contentDescription = "AI 理由，$reason"
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(
                        WenwenTokens.Spacing.inlineGap,
                    ),
                ) {
                    Icon(
                        painterResource(R.drawable.ic_ai_sparkle),
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(WenwenTokens.Size.iconSmall),
                    )
                    Text(
                        reason,
                        style = WenwenTokens.Typography.caption
                            .scaledContent(LocalContentFontScale.current),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(WenwenTokens.Match.aiStripGap))
            }
            // 四卡弹性区：可用高不足名义 560 时按比例收缩保
            // 一屏，多出余量落末卡下方（卡按钮距承接，按钮
            // 位置不变）。
            androidx.compose.foundation.layout.BoxWithConstraints(
                modifier = Modifier.weight(1f),
            ) {
            val nominalTotal = matchVisibleSlots.fold(0.dp) { acc, slot ->
                acc + containerCardHeightFor(slot)
            }
            val gapsTotal = WenwenTokens.Match.containerCardGap *
                (matchVisibleSlots.size - 1)
            val available = maxHeight - gapsTotal
            val shrink = if (available < nominalTotal) {
                available.value / nominalTotal.value
            } else {
                1f
            }
            Column(modifier = Modifier.fillMaxSize()) {
            matchVisibleSlots.forEachIndexed { index, slot ->
                SlotBand(
                    cardHeight = containerCardHeightFor(slot) * shrink,
                    entranceIndex = index,
                    animateEntrance = animateEntrance,
                    reduceMotion = reduceMotion,
                    slot = slot,
                    controller = controller,
                    isDemo = isDemo,
                    saving = saving,
                    rootSizePx = rootSizePx,
                    photoFileFor = photoFileFor,
                    onNotice = onNotice,
                    onFanStateChange = onFanStateChange,
                    onFanClear = onFanClear,
                    onFanAction = { action -> onFanAction(slot, action) },
                    gestureHolder = gestureHolder,
                    onItemTap = { item -> onItemTap(item) },
                    onItemDoubleTap = { onItemDoubleTap(slot) },
                    // 空槽点按仍进选择器（Issue #599）。
                    onCardClick = {
                        when {
                            saving -> onNotice("正在收藏，稍等一下再换。")
                            slot == MatchSlot.TOP && controller.dressSelected &&
                                controller.itemOf(slot) == null ->
                                onNotice("连衣裙已覆盖上衣，上衣不用再选。")
                            onOpenSelector != null -> onOpenSelector(slot)
                            else -> onNotice(
                                "横滑${slot.label}带就能换件，长按选动作。",
                            )
                        }
                    },
                )
                if (index < matchVisibleSlots.lastIndex) {
                    Spacer(
                        Modifier.height(
                            WenwenTokens.Match.containerCardGap,
                        ),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            }
            }
        }
        }
        val navigationBarBottom =
            WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val entryState = tryOnEntryFor(
            controller.currentTryOnOutfit()?.id,
            controller.selectedItemIds(),
        )
        // 试穿只带可见四槽，语义件数同口径不含历史附加件（#598）。
        val visibleSelectedCount = matchVisibleSlots.count {
            controller.itemOf(it) != null
        }
        val hasUnseenResult = tryOnUnseenFor(
            controller.currentTryOnOutfit()?.id,
            controller.selectedItemIds(),
        )
        Spacer(Modifier.height(WenwenTokens.Match.cardButtonGap))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    bottom = navigationBarBottom +
                        WenwenTokens.BottomBar.height +
                        WenwenTokens.Match.actionButtonBottomGap +
                        WenwenTokens.Spacing.compactGap,
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(WenwenTokens.Match.actionButtonHeight),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(
                    WenwenTokens.Spacing.cardGap,
                ),
            ) {
            // 心动描边按钮（Issue #598）：即现有保存收藏动作，
            // 已心动填充加实心心加已心动文字，不只靠颜色区分；
            // 再点取消心动，状态机与顶栏书签时期完全一致。
            Box(
                modifier = Modifier
                    .weight(1f)
                    .requiredHeight(
                        WenwenTokens.Match.actionButtonHitHeight,
                    )
                    .clickable { onHeartClick() }
                    .semantics {
                        role = Role.Button
                        selected = favorited
                        stateDescription = if (favorited) "已心动" else "未心动"
                        contentDescription = when {
                            saving -> "正在收藏，稍等一下"
                            favorited -> "取消心动"
                            else -> "心动本套搭配"
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(WenwenTokens.Match.actionButtonHeight)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(
                        if (favorited) colors.accent else colors.surface,
                    )
                    .then(
                        if (favorited) {
                            Modifier
                        } else {
                            Modifier.border(
                                WenwenTokens.Match.heartButtonBorderWidth,
                                colors.selectedBorder,
                                WenwenTokens.Radius.capsule,
                            )
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(
                        WenwenTokens.Spacing.inlineGap,
                    ),
                ) {
                    Icon(
                        painterResource(
                            if (favorited) {
                                R.drawable.ic_like_filled
                            } else {
                                R.drawable.ic_like
                            },
                        ),
                        contentDescription = null,
                        tint = if (favorited) {
                            colors.onPrimaryButton
                        } else {
                            colors.accent
                        },
                        modifier = Modifier.size(WenwenTokens.Size.iconMedium),
                    )
                    Text(
                        if (favorited) "已心动" else "心动",
                        style = WenwenTokens.Typography.bodyStrong
                            .scaledContent(LocalContentFontScale.current),
                        color = if (favorited) {
                            colors.onPrimaryButton
                        } else {
                            colors.textPrimary
                        },
                        maxLines = 1,
                    )
                }
            }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .requiredHeight(
                        WenwenTokens.Match.actionButtonHitHeight,
                    )
                    .clickable {
                        val outfit = controller.currentTryOnOutfit()
                        if (outfit == null) {
                            onNotice("先选至少一件，再看试穿。")
                        } else {
                            onOpenTryOnEntry(outfit, entryState)
                        }
                    }
                    .semantics {
                        role = Role.Button
                        contentDescription = if (hasUnseenResult) {
                            "试穿图好了，未查看。${entryState.label}，" +
                                "当前搭配共 $visibleSelectedCount 件"
                        } else {
                            "${entryState.label}，当前搭配共 " +
                                "$visibleSelectedCount 件"
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(WenwenTokens.Match.actionButtonHeight)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.primaryBrush()),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(
                        WenwenTokens.Spacing.inlineGap,
                    ),
                ) {
                    Icon(
                        painterResource(R.drawable.ic_expand),
                        contentDescription = null,
                        tint = colors.onPrimaryButton,
                        modifier = Modifier.size(WenwenTokens.Size.iconSmall),
                    )
                    Text(
                        entryState.label,
                        style = WenwenTokens.Typography.bodyStrong.scaledContent(LocalContentFontScale.current),
                        color = colors.onPrimaryButton,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            }
            }
            if (hasUnseenResult) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(WenwenTokens.Match.unseenDotSize)
                        .clip(WenwenTokens.Radius.capsule)
                        .background(colors.accent)
                        .clearAndSetSemantics {},
                )
            }
        }
    }
}

/**
 * 容器卡总高（Issue #625 高度账）：数值真源在
 * DesignTokens.Match 三档令牌，本函数只做槽位到令牌的
 * 映射，上衣下装最高、外套次之、鞋最低；配饰不进搭配
 * 页，防御映射取鞋档不渲染。弹性收缩在构建区按比例乘。
 */
/** 首尾哨兵页到真实页映射（Issue #634）：左哨兵映末件（空位页不作左哨兵），右哨兵映首件，单页不循环原样映射。 */
internal fun matchLogicalPageOf(pagerPage: Int, pageCount: Int): Int =
    if (pageCount <= 1) {
        pagerPage
    } else {
        when (pagerPage) {
            0 -> (pageCount - 2).coerceAtLeast(0)
            pageCount + 1 -> 0
            else -> pagerPage - 1
        }
    }

private fun containerCardHeightFor(slot: MatchSlot) = when (slot) {
    MatchSlot.OUTERWEAR ->
        WenwenTokens.Match.containerCardHeightOuter
    MatchSlot.TOP, MatchSlot.BOTTOM ->
        WenwenTokens.Match.containerCardHeightTopBottom
    MatchSlot.SHOES, MatchSlot.ACCESSORY ->
        WenwenTokens.Match.containerCardHeightShoes
}

/** 部位带页面键：稳定单品 id 或不穿空位，不拿页号当业务选中态。 */
private sealed interface BandPage {
    data class Item(val item: MatchItem) : BandPage
    data object Empty : BandPage
}

/**
 * 单槽白色容器卡（Issue #520 建、#625 容器化）：标题进卡
 * （图标 chip 加部位名加件数加当前件名截断、语义读全名），
 * 中列洗色区单品 contain、两侧露边容器内渐隐、分页点仅
 * 多页，锁定容器描边加右上锁徽标 48 热区。候选页加末尾
 * 不穿页；选中态与 Pager 按稳定
 * pageKey 双向同步，用户滑停才回写 controller，程序同步
 * （AI 补全、洗牌、选择器回写、扇形动作）只消费不回写，
 * 不产生回写循环。长按扇形手势在带容器上旁观：未越过
 * touch slop 前不消费事件，横滑与竖滑照常；长按 420ms
 * 成功后接管并消费后续移动与抬起，点按选择器不误触发。
 */
@Composable
private fun SlotBand(
    cardHeight: androidx.compose.ui.unit.Dp,
    entranceIndex: Int,
    animateEntrance: Boolean,
    reduceMotion: Boolean,
    slot: MatchSlot,
    controller: MatchController,
    isDemo: Boolean,
    saving: Boolean,
    rootSizePx: IntSize,
    photoFileFor: (String) -> File?,
    onNotice: (String?) -> Unit,
    onFanStateChange: (FanMenuState?) -> Unit,
    onFanClear: (Long) -> Unit = {},
    onFanAction: (FanAction) -> Unit,
    gestureHolder: MatchGestureHolder,
    onItemTap: (MatchItem) -> Unit,
    onItemDoubleTap: () -> Unit,
    onCardClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    @Suppress("UNUSED_EXPRESSION")
    controller.revision
    val item = controller.itemOf(slot)
    val locked = controller.isLocked(slot)
    val explicitEmpty = controller.isExplicitEmpty(slot)
    val notApplicable = slot == MatchSlot.TOP &&
        controller.dressSelected && item == null
    // 连衣裙互斥（Issue #520 终审 P1）：上衣已选时下装带不展示
    // 连衣裙候选页，横滑不到叠穿组合；controller.replace 另有守卫。
    val options = controller.optionsOf(slot).filterNot {
        slot == MatchSlot.BOTTOM &&
            it.category == com.wenwen.wardrobe.domain.model.Category.DRESS &&
            controller.itemOf(MatchSlot.TOP) != null
    }
    val displayOptions = options
    val pages: List<BandPage> = when {
        notApplicable -> listOf(BandPage.Empty)
        displayOptions.isEmpty() -> listOf(BandPage.Empty)
        else -> displayOptions.map { BandPage.Item(it) } + BandPage.Empty
    }
    val selectedIndex = when {
        item != null -> pages.indexOfFirst {
            it is BandPage.Item && it.item.id == item.id
        }.coerceAtLeast(0)
        else -> pages.lastIndex
    }
    // 首尾哨兵循环（Issue #634）：首项左侧也有末件露边（空位页不作左哨兵），
    // 末项右侧也有下一件；哨兵页与真实页同内容，滑停后
    // 无动画跳回真实页，分页点与语义只报真实页码。
    val loopPager = pages.size > 1
    val pagerOffset = if (loopPager) 1 else 0
    fun logicalPageOf(pagerPage: Int): Int =
        matchLogicalPageOf(pagerPage, pages.size)
    val pagerState = rememberPagerState(
        initialPage = selectedIndex + pagerOffset,
        pageCount = { pages.size + pagerOffset * 2 },
    )
    // 用户滑停回写与程序同步消费的区分（Issue #520 codex 方案）：
    // 程序滚动先登记目标页，用户滚动不登记；滑停时只有用户
    // 滚动才把 pageKey 写回 controller。
    var programmaticTarget by remember(slot) { mutableStateOf<Int?>(null) }
    var userScrolled by remember(slot) { mutableStateOf(false) }
    // 外部选中变化发生在用户滑动期间时（Issue #520 终审 P1）：
    // 滑停不回写旧页覆盖 AI/洗牌/选择器/候选池的新选择，
    // 改走程序同步到最新选中页。
    var externalChangeDuringScroll by remember(slot) { mutableStateOf(false) }
    var lastSelectedIndex by remember(slot) { mutableStateOf(selectedIndex) }
    LaunchedEffect(selectedIndex) {
        if (selectedIndex != lastSelectedIndex &&
            pagerState.isScrollInProgress && programmaticTarget == null
        ) {
            externalChangeDuringScroll = true
        }
        lastSelectedIndex = selectedIndex
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress }.collect { scrolling ->
            if (scrolling && programmaticTarget == null) {
                userScrolled = true
            }
        }
    }
    LaunchedEffect(selectedIndex, pages.size, pagerState.isScrollInProgress) {
        val targetPagerPage = selectedIndex + pagerOffset
        if (!pagerState.isScrollInProgress &&
            pagerState.currentPage != targetPagerPage
        ) {
            programmaticTarget = targetPagerPage
            try {
                pagerState.scrollToPage(targetPagerPage)
            } finally {
                programmaticTarget = null
            }
        }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { settled ->
            if (!userScrolled) return@collect
            userScrolled = false
            val logicalSettled = logicalPageOf(settled)
            if (loopPager && settled != logicalSettled + pagerOffset) {
                programmaticTarget = logicalSettled + pagerOffset
                try {
                    pagerState.scrollToPage(logicalSettled + pagerOffset)
                } finally {
                    programmaticTarget = null
                }
            }
            if (externalChangeDuringScroll) {
                externalChangeDuringScroll = false
                return@collect
            }
            if (saving || notApplicable) return@collect
            when (val page = pages.getOrNull(logicalSettled)) {
                is BandPage.Item -> {
                    if (controller.itemOf(slot)?.id != page.item.id &&
                        controller.replace(slot, page.item)
                    ) {
                        onNotice("${slot.label}已换成${page.item.name}。")
                    }
                }
                BandPage.Empty -> {
                    if (options.isNotEmpty() &&
                        !controller.isExplicitEmpty(slot) &&
                        controller.clearSlot(slot)
                    ) {
                        onNotice("${slot.label}已留空，不穿这一件。")
                    }
                }
                null -> Unit
            }
        }
    }
    val entranceAlpha = rememberStaggeredEntranceAlpha(
        index = entranceIndex,
        animate = animateEntrance,
        reduceMotion = reduceMotion,
    )
    var bandRootOffset by remember(slot) { mutableStateOf(Offset.Zero) }
    var bandWidthPx by remember(slot) { mutableStateOf(0f) }
    val fanEnabled = !saving && !notApplicable && item != null
    // 长按等待环形进度（Issue #534）：旁观期手指处画环，
    // 超 slop/抬手立即撤下放行横竖滑，不消费手势。
    val fanScope = rememberCoroutineScope()
    var pressRing by remember(slot) {
        mutableStateOf<Pair<Offset, Float>?>(null)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(cardHeight),
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .alpha(entranceAlpha)
            .clip(WenwenTokens.Radius.cardLarge)
            .background(colors.surface)
            .then(
                if (locked) {
                    Modifier.border(
                        WenwenTokens.Match.lockBorderWidth,
                        colors.selectedBorder,
                        WenwenTokens.Radius.cardLarge,
                    )
                } else {
                    Modifier
                },
            )
            .onGloballyPositioned {
                bandRootOffset = it.positionInRoot()
                bandWidthPx = it.size.width.toFloat()
            }
            .pointerInput(slot, fanEnabled, rootSizePx, reduceMotion) {
                if (!fanEnabled) return@pointerInput
                val radiusPx = WenwenTokens.Match.fanRadius.toPx()
                val itemHalfPx = WenwenTokens.Match.fanIndicatorSize.toPx() / 2f +
                    WenwenTokens.Spacing.tinyGap.toPx() / 2f
                val deadZonePx = WenwenTokens.Match.fanDeadZone.toPx()
                val topSafePx = (
                    WenwenTokens.Header.topInset +
                        WenwenTokens.Header.primaryContentHeight +
                        WenwenTokens.Spacing.compactGap
                    ).toPx()
                val bottomSafePx = (
                    WenwenTokens.BottomBar.height +
                        WenwenTokens.BottomBar.bottomMargin
                    ).toPx()
                val edgeMarginPx = WenwenTokens.Match.fanEdgeMargin.toPx()
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitFirstDown(
                            pass = PointerEventPass.Initial,
                            requireUnconsumed = false,
                        )
                        val downPosition = down.position
                        val sessionId = down.uptimeMillis
                        var aborted = false
                        // 旁观等待长按 420ms：环形进度反馈，移动
                        // 越过 slop 或抬起就放行，不消费事件，
                        // Pager 横滑与页面竖滑不受影响。
                        pressRing = downPosition to 0f
                        val ringTicker = fanScope.launch {
                            var waitedMs = 0
                            while (waitedMs <
                                WenwenTokens.Motion.fanLongPressMs
                            ) {
                                delay(16)
                                waitedMs += 16
                                pressRing = downPosition to
                                    (waitedMs.toFloat() /
                                        WenwenTokens.Motion.fanLongPressMs)
                                        .coerceIn(0f, 1f)
                            }
                        }
                        val waited = withTimeoutOrNull(
                            WenwenTokens.Motion.fanLongPressMs.toLong(),
                        ) {
                            while (true) {
                                val event = awaitPointerEvent(
                                    PointerEventPass.Initial,
                                )
                                val change = event.changes.firstOrNull {
                                    it.id == down.id
                                } ?: continue
                                if (change.changedToUpOrCanceled() ||
                                    // 方向已锁定横滑或整页纵向，
                                    // 长按扇形中止（Issue #599）。
                                    gestureHolder.direction !=
                                        MatchGestureDirection.UNDECIDED ||
                                    (change.position - downPosition)
                                        .getDistance() >
                                    viewConfiguration.touchSlop
                                ) {
                                    aborted = true
                                    break
                                }
                            }
                            true
                        }
                        ringTicker.cancel()
                        pressRing = null
                        if (aborted || waited != null) continue
                        // 长按成功：锚点贴当前卡上沿根坐标，顶部带
                        // 上方放不下改贴下沿朝下展开；锚点不挪，
                        // 贴边靠窗口旋转/收窄求解防出屏。
                        // 锚点贴中列洗色区上沿（#625 容器卡）：
                        // 卡顶加顶内距加标题行即横滑区上沿。
                        val cardTopY = bandRootOffset.y
                        val cardHeightPx = cardHeight.toPx()
                        val cardWidthPx =
                            WenwenTokens.Match.centerWashWidth.toPx()
                        val anchorX = bandRootOffset.x + bandWidthPx / 2f
                        val direction = FanGeometry.directionFor(
                            anchorY = cardTopY,
                            radiusPx = radiusPx,
                            buttonHalfPx = itemHalfPx,
                            topSafePx = topSafePx,
                            edgeMarginPx = edgeMarginPx,
                        )
                        val anchor = Offset(
                            anchorX,
                            if (direction == FanDirection.UP) {
                                cardTopY
                            } else {
                                cardTopY + cardHeightPx
                            },
                        )
                        val pressRect = Rect(
                            left = anchorX - cardWidthPx / 2f,
                            top = cardTopY,
                            right = anchorX + cardWidthPx / 2f,
                            bottom = cardTopY + cardHeightPx,
                        )
                        val window = if (rootSizePx.width > 0 &&
                            rootSizePx.height > 0
                        ) {
                            FanGeometry.solveWindow(
                                itemCount = FanAction.entries.size,
                                anchorX = anchor.x,
                                anchorY = anchor.y,
                                screenWidthPx = rootSizePx.width.toFloat(),
                                screenHeightPx = rootSizePx.height.toFloat(),
                                direction = direction,
                                baseRadiusPx = radiusPx,
                                itemHalfPx = itemHalfPx,
                                edgeMarginPx = edgeMarginPx,
                                minArcPerItemPx = WenwenTokens.Match
                                    .fanMinArcPerItem.toPx(),
                                maxRadiusPx = WenwenTokens.Match
                                    .fanMaxRadius.toPx(),
                                maxTilt = WenwenTokens.Match
                                    .fanMaxTilt.toDouble(),
                                safeTopPx = topSafePx,
                                safeBottomPx = bottomSafePx,
                            )
                        } else {
                            null
                        }
                        val inflatePx = WenwenTokens.Match
                            .fanPressAreaInflate.toPx()
                        // 扇形接管指针：整页仲裁松手不再换套，
                        // Pager 与滚动后续事件被消费（#599）。
                        gestureHolder.fanTakenOver = true
                        gestureHolder.tapCancelled = true
                        haptic.performHapticFeedback(
                            HapticFeedbackType.LongPress,
                        )
                        var highlighted: FanAction? = null
                        var phase = if (reduceMotion) {
                            FanPhase.Open
                        } else {
                            FanPhase.Opening
                        }
                        val openUptimeMs = down.uptimeMillis +
                            WenwenTokens.Motion.fanLongPressMs
                        fun publish() {
                            onFanStateChange(
                                FanMenuState(
                                    slot = slot,
                                    anchor = anchor,
                                    direction = direction,
                                    highlighted = highlighted,
                                    phase = phase,
                                    window = window,
                                    pressRect = pressRect,
                                    sessionId = sessionId,
                                ),
                            )
                        }
                        publish()
                        var executed: FanAction? = null
                        var finished = false
                        while (!finished) {
                            val event = awaitPointerEvent(
                                PointerEventPass.Initial,
                            )
                            val change = event.changes.firstOrNull {
                                it.id == down.id
                            } ?: continue
                            // 接管后消费移动与抬起：Pager 不再横滑，
                            // 松手不误触发卡片点按进选择器。
                            if (change.positionChange() != Offset.Zero ||
                                change.changedToUpOrCanceled()
                            ) {
                                change.consume()
                            }
                            phase = fanPhaseAt(
                                elapsedMs = change.uptimeMillis - openUptimeMs,
                                enterMs = WenwenTokens.Motion.fanEnterMs,
                                reduceMotion = reduceMotion,
                            )
                            val pointerRoot = bandRootOffset + change.position
                            val onPressArea = pointerRoot.x >=
                                pressRect.left - inflatePx &&
                                pointerRoot.x <= pressRect.right + inflatePx &&
                                pointerRoot.y >= pressRect.top - inflatePx &&
                                pointerRoot.y <= pressRect.bottom + inflatePx
                            val next = FanGeometry.sectorIndex(
                                offsetX = pointerRoot.x - anchor.x,
                                offsetY = pointerRoot.y - anchor.y,
                                direction = direction,
                                deadZonePx = deadZonePx,
                                sweepStart = window?.sweepStart
                                    ?: (-Math.PI / 3),
                                sweepEnd = window?.sweepEnd
                                    ?: (Math.PI / 3),
                                onPressArea = onPressArea,
                            )?.let { FanAction.entries[it] }
                            if (next != highlighted) {
                                highlighted = next
                                if (next != null) {
                                    haptic.performHapticFeedback(
                                        HapticFeedbackType.TextHandleMove,
                                    )
                                }
                                publish()
                            }
                            if (change.changedToUpOrCanceled()) {
                                // 展开中抬手取消；Open 态有高亮才执行，
                                // 死区松手取消不震。
                                executed = highlighted.takeIf {
                                    fanShouldExecute(phase, it)
                                }
                                finished = true
                            }
                        }
                        // Closing：先清高亮收回，收回中禁止执行；
                        // Executing 先清高亮再触发动作加震动。
                        phase = FanPhase.Closing
                        highlighted = null
                        publish()
                        if (!reduceMotion) {
                            // 受限手势作用域不能直接 delay，用超时
                            // 等待收回时长，期间事件不消费不执行。
                            withTimeoutOrNull(
                                WenwenTokens.Motion.fanExitMs.toLong(),
                            ) {
                                while (true) {
                                    awaitPointerEvent(
                                        PointerEventPass.Initial,
                                    )
                                }
                            }
                        }
                        if (executed != null) {
                            phase = FanPhase.Executing
                            publish()
                            haptic.performHapticFeedback(
                                HapticFeedbackType.LongPress,
                            )
                            onFanAction(executed)
                        }
                        onFanClear(sessionId)
                    }
                }
            },
    ) {
        // 标题浮层（Issue #634）：不占布局高，衣服撑满卡高；
        // 只占自身区域，不挡横滑与长按。
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .zIndex(1f)
                .padding(
                    start = WenwenTokens.Match.containerPaddingH,
                    top = WenwenTokens.Match.containerPaddingTop,
                )
                .clip(WenwenTokens.Radius.capsule)
                .background(
                    colors.surface.copy(
                        alpha = WenwenTokens.Alpha.badgeBackground,
                    ),
                )
                .padding(
                    horizontal = WenwenTokens.Spacing.compactGap,
                )
                .height(WenwenTokens.Match.containerTitleRowHeight),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(
                WenwenTokens.Spacing.compactGap,
            ),
        ) {
            // 部位图标 chip：共享集无部位图标，用既有单品形
            // 迷你绘制，不新造图标顶替。
            Box(
                modifier = Modifier
                    .size(WenwenTokens.Match.containerChipSize)
                    .clip(WenwenTokens.Radius.smallSurface)
                    .background(colors.surfaceMuted)
                    .clearAndSetSemantics {},
                contentAlignment = Alignment.Center,
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(WenwenTokens.Spacing.tinyGap),
                ) {
                    drawGarment(
                        when (slot) {
                            MatchSlot.OUTERWEAR ->
                                com.wenwen.wardrobe.ui.today
                                    .GarmentKind.COAT
                            MatchSlot.TOP ->
                                com.wenwen.wardrobe.ui.today
                                    .GarmentKind.TOP
                            MatchSlot.BOTTOM ->
                                com.wenwen.wardrobe.ui.today
                                    .GarmentKind.BOTTOM
                            MatchSlot.SHOES ->
                                com.wenwen.wardrobe.ui.today
                                    .GarmentKind.SHOES
                            MatchSlot.ACCESSORY ->
                                com.wenwen.wardrobe.ui.today
                                    .GarmentKind.BAG
                        },
                        garmentColor(item?.colorTier ?: 1),
                    )
                }
            }
            Text(
                slot.label,
                style = WenwenTokens.Typography.bodyStrong.scaledContent(LocalContentFontScale.current),
                color = colors.textPrimary,
                maxLines = 1,
            )
            Text(
                "${displayOptions.size}件",
                style = WenwenTokens.Typography.caption
                    .scaledContent(LocalContentFontScale.current),
                color = colors.textSecondary,
                maxLines = 1,
            )
            // 当前件名保留截断显示，语义读全名（#625 裁决）。
            val currentName = when {
                notApplicable -> "连衣裙已覆盖，不适用"
                item != null -> item.name
                displayOptions.isEmpty() -> "还没有${slot.label}"
                explicitEmpty -> "已留空 · 不穿"
                else -> "未选择"
            }
            Text(
                currentName,
                style = WenwenTokens.Typography.caption
                    .scaledContent(LocalContentFontScale.current),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .widthIn(max = WenwenTokens.Match.centerWashWidth)
                    .semantics {
                        contentDescription =
                            "${slot.label}，共 ${displayOptions.size} 件，$currentName"
                    },
            )
            // 锁定只留容器描边加右上徽标（Issue #550/#625），
            // 徽标可点解锁，锁态语义在徽标节点上。
        }
        BoxWithConstraintsBandPager(
            pagerState = pagerState,
            pages = pages,
            slot = slot,
            item = item,
            locked = locked,
            explicitEmpty = explicitEmpty,
            notApplicable = notApplicable,
            hasOptions = displayOptions.isNotEmpty(),
            isDemo = isDemo,
            saving = saving,
            photoFileFor = photoFileFor,
            gestureHolder = gestureHolder,
            onCardClick = onCardClick,
            onItemTap = onItemTap,
            onItemDoubleTap = onItemDoubleTap,
            onFanAction = onFanAction,
            onToggleLock = { onFanAction(FanAction.LOCK) },
            pagerHeight = cardHeight,
            logicalPageOf = ::logicalPageOf,
            pagerOffset = pagerOffset,
        )
    }
    if (locked) {
        // 锁徽标压容器右上角外沿（#625）：48 热区包 34 视觉，
        // 短按一步解锁不进选择器，亲手留空锁定同样给徽标。
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(
                    x = WenwenTokens.Spacing.compactGap,
                    y = -WenwenTokens.Spacing.compactGap,
                )
                .size(WenwenTokens.Size.touchLarge)
                .clickable { onFanAction(FanAction.LOCK) }
                .semantics {
                    role = Role.Button
                    contentDescription = if (explicitEmpty) {
                        "${slot.label}已锁定留空，点按解锁"
                    } else {
                        "${slot.label}已锁定，点按解锁"
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(WenwenTokens.Match.lockBadgeSize)
                    .clip(CircleShape)
                    .background(colors.accent)
                    .clearAndSetSemantics {},
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_lock),
                    contentDescription = null,
                    tint = WenwenTokens.IllustrationColors.ink,
                    modifier = Modifier.size(
                        WenwenTokens.Match.lockIconSize,
                    ),
                )
            }
        }
    }
    pressRing?.let { (position, ringProgress) ->
        val ringHalfPx = with(density) {
            WenwenTokens.Match.fanPressRingSize.toPx() / 2f
        }
        FanPressRing(
            progress = ringProgress,
            modifier = Modifier.offset {
                androidx.compose.ui.unit.IntOffset(
                    (position.x - ringHalfPx).toInt(),
                    (position.y - ringHalfPx).toInt(),
                )
            },
        )
    }
    }
}

/**
 * 容器卡横滑区（#625）：中列洗色区 134dp 居中、单品
 * contain 完整显示，相邻露边在容器内渐隐到容器底不被
 * 屏边切断；分页点仅多页显示。居中内距按容器宽推导，
 * 露边宽随屏宽自适应不写死。保存中与不适用禁止横滑；
 * 当前件点按进详情，TalkBack 自定义动作与扇形三动作
 * 同口径，不依赖长按手势才能操作。
 */
@Composable
private fun BoxWithConstraintsBandPager(
    pagerState: PagerState,
    pages: List<BandPage>,
    slot: MatchSlot,
    item: MatchItem?,
    locked: Boolean,
    explicitEmpty: Boolean,
    notApplicable: Boolean,
    hasOptions: Boolean,
    isDemo: Boolean,
    saving: Boolean,
    photoFileFor: (String) -> File?,
    gestureHolder: MatchGestureHolder,
    onCardClick: () -> Unit,
    onItemTap: (MatchItem) -> Unit,
    onItemDoubleTap: () -> Unit,
    onFanAction: (FanAction) -> Unit,
    onToggleLock: () -> Unit,
    pagerHeight: androidx.compose.ui.unit.Dp,
    logicalPageOf: (Int) -> Int,
    pagerOffset: Int,
) {
    val colors = LocalWenwenColors.current
    val showDots = pages.size > 1
    val logicalCurrentPage = logicalPageOf(pagerState.currentPage)
    Box(modifier = Modifier.fillMaxWidth().height(pagerHeight)) {
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = Modifier.fillMaxWidth(),
    ) {
        val sidePadding =
            ((maxWidth - WenwenTokens.Match.centerWashWidth) / 2)
                .coerceAtLeast(WenwenTokens.Spacing.compactGap)
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .height(pagerHeight),
            contentPadding = PaddingValues(horizontal = sidePadding),
            pageSpacing = WenwenTokens.Match.containerPageSpacing,
            userScrollEnabled = !saving && !notApplicable && pages.size > 1,
            key = { page ->
                when (val bandPage = pages[logicalPageOf(page)]) {
                    is BandPage.Item -> "$page-${bandPage.item.id}"
                    BandPage.Empty -> "$page-empty-${slot.name}"
                }
            },
        ) { page ->
            val offset = abs(pagerState.getOffsetDistanceInPages(page))
                .coerceIn(0f, 1f)
            val pageAlpha = 1f - offset *
                (1f - WenwenTokens.Alpha.fanPeekCard)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .then(
                        if (pagerOffset > 0 &&
                            (page == 0 || page == pages.size + 1)
                        ) {
                            Modifier.clearAndSetSemantics {}
                        } else {
                            Modifier
                        },
                    )
                    .graphicsLayer { alpha = pageAlpha },
            ) {
                when (val bandPage = pages[logicalPageOf(page)]) {
                    is BandPage.Item -> BandItemCard(
                        slot = slot,
                        item = bandPage.item,
                        isCurrent = bandPage.item.id == item?.id,
                        locked = locked && bandPage.item.id == item?.id,
                        isDemo = isDemo,
                        photoFileFor = photoFileFor,
                        gestureHolder = gestureHolder,
                        onItemTap = { onItemTap(bandPage.item) },
                        onItemDoubleTap = onItemDoubleTap,
                        onFanAction = onFanAction,
                        onToggleLock = onToggleLock,
                    )
                    BandPage.Empty -> BandEmptyCard(
                        slot = slot,
                        explicitEmpty = explicitEmpty,
                        notApplicable = notApplicable,
                        hasOptions = hasOptions,
                        locked = locked && explicitEmpty,
                        onCardClick = onCardClick,
                        onToggleLock = onToggleLock,
                    )
                }
            }
        }
        // 两侧露边渐隐到容器底（#625）：只画不接手势，
        // 横滑与点按照常穿透到 Pager。
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(WenwenTokens.Match.containerFadeWidth)
                .height(pagerHeight)
                .background(
                    androidx.compose.ui.graphics.Brush
                        .horizontalGradient(
                            listOf(
                                colors.surface,
                                colors.surface.copy(alpha = WenwenTokens.Alpha.transparentContainer),
                            ),
                        ),
                )
                .clearAndSetSemantics {},
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(WenwenTokens.Match.containerFadeWidth)
                .height(pagerHeight)
                .background(
                    androidx.compose.ui.graphics.Brush
                        .horizontalGradient(
                            listOf(
                                colors.surface.copy(alpha = WenwenTokens.Alpha.transparentContainer),
                                colors.surface,
                            ),
                        ),
                )
                .clearAndSetSemantics {},
        )
    }
    if (showDots) {
        // 分页点仅多页（#625）：当前粉色长点，点数封顶 7，
        // 超出以当前页为中心窗口滑动，语义报页码。
        val dotCount = minOf(pages.size, 7)
        val dotStart = (logicalCurrentPage - dotCount / 2)
            .coerceIn(0, pages.size - dotCount)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .height(WenwenTokens.Match.containerDotsHeight)
                .clip(WenwenTokens.Radius.capsule)
                .background(
                    colors.surface.copy(
                        alpha = WenwenTokens.Alpha.badgeBackground,
                    ),
                )
                .padding(horizontal = WenwenTokens.Spacing.compactGap)
                .semantics {
                    contentDescription =
                        "${slot.label}第 ${logicalCurrentPage + 1} 页，共 ${pages.size} 页"
                },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(dotCount) { index ->
                val pageIndex = dotStart + index
                val active = pageIndex == logicalCurrentPage
                Box(
                    modifier = Modifier
                        .padding(horizontal = WenwenTokens.Spacing.microGap)
                        .size(
                            width = if (active) {
                                WenwenTokens.ItemDetail.pagerDotActiveSize * 2
                            } else {
                                WenwenTokens.ItemDetail.pagerDotInactiveSize
                            },
                            height = WenwenTokens.ItemDetail.pagerDotInactiveSize,
                        )
                        .clip(WenwenTokens.Radius.capsule)
                        .background(
                            if (active) {
                                colors.accent
                            } else {
                                colors.outlineStrong
                            },
                        )
                        .clearAndSetSemantics {},
                )
            }
        }
    }
    }
}

/** 容器卡单品页（#625）：当前件中列洗色底，单品 contain
 * 完整显示不裁切；锁定徽标在容器右上角，页内不重复。 */
@Composable
private fun BandItemCard(
    slot: MatchSlot,
    item: MatchItem,
    isCurrent: Boolean,
    locked: Boolean,
    isDemo: Boolean,
    photoFileFor: (String) -> File?,
    gestureHolder: MatchGestureHolder,
    onItemTap: () -> Unit,
    onItemDoubleTap: () -> Unit,
    onFanAction: (FanAction) -> Unit,
    onToggleLock: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    // 单击等双击判定窗约 220ms（Issue #599）：只收窄本卡
    // 子树的 doubleTapTimeout，横滑/长按/取消由手势检测
    // 自行取消单击任务；备选件双击无动作不锁槽位。
    val baseViewConfiguration = LocalViewConfiguration.current
    val tapViewConfiguration = remember(baseViewConfiguration) {
        object : ViewConfiguration by baseViewConfiguration {
            override val doubleTapTimeoutMillis: Long =
                WenwenTokens.Match.gestureDoubleTapWindowMs.toLong()
        }
    }
    CompositionLocalProvider(
        LocalViewConfiguration provides tapViewConfiguration,
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(WenwenTokens.Radius.cardSmall)
            .background(
                if (isCurrent) colors.selectedWash else colors.surface,
            )
            .pointerInput(isCurrent) {
                detectTapGestures(
                    onTap = {
                        // 共享会话结论：方向锁定或扇形接管
                        // 已取消点按，不进详情（#599）。
                        if (!gestureHolder.tapCancelled &&
                            !gestureHolder.fanTakenOver &&
                            gestureHolder.direction ==
                            MatchGestureDirection.UNDECIDED
                        ) {
                            onItemTap()
                        }
                    },
                    onDoubleTap = {
                        // 备选件双击无动作：不进详情、不锁槽位；
                        // 单击备选件仍进该件详情。
                        if (isCurrent &&
                            !gestureHolder.tapCancelled &&
                            !gestureHolder.fanTakenOver
                        ) {
                            onItemDoubleTap()
                        }
                    },
                )
            }
            .semantics {
                role = Role.Button
                selected = isCurrent
                onClick { onItemTap(); true }
                contentDescription = when {
                    isCurrent && locked ->
                        "${slot.label}，${item.name}，已锁定，点按看详情，双击解锁，横滑换件，长按选动作"
                    isCurrent ->
                        "${slot.label}，${item.name}，未锁定，点按看详情，双击锁定，横滑换件，长按选动作"
                    else -> "${slot.label}备选，${item.name}"
                }
                if (isCurrent) {
                    customActions = FanAction.entries.map { action ->
                        CustomAccessibilityAction(
                            action.displayLabel(locked),
                        ) {
                            onFanAction(action)
                            true
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val photoBitmap = rememberItemPhoto(item.photoHash, photoFileFor)
        when {
            photoBitmap != null -> Image(
                bitmap = photoBitmap,
                contentDescription = if (isCurrent) {
                    "${item.name}的照片"
                } else {
                    null
                },
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            isDemo && item.imageRes != null -> Image(
                painterResource(item.imageRes),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            else -> Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(WenwenTokens.Spacing.compactGap),
            ) {
                drawGarment(item.kind, garmentColor(item.colorTier))
            }
        }
    }
    }
}

/**
 * 部位带空位卡：不穿、亲手留空、部位无单品、连衣裙不适用
 * 四种空态同为虚线框，文案区分，不出现两个都像空的页面。
 */
@Composable
private fun BandEmptyCard(
    slot: MatchSlot,
    explicitEmpty: Boolean,
    notApplicable: Boolean,
    hasOptions: Boolean,
    locked: Boolean = false,
    onCardClick: () -> Unit,
    onToggleLock: () -> Unit = {},
) {
    val colors = LocalWenwenColors.current
    val title = when {
        notApplicable -> "不适用"
        !hasOptions -> "还没有${slot.label}"
        explicitEmpty -> "已留空 · 不穿"
        else -> "不穿"
    }
    val caption = when {
        notApplicable -> "连衣裙已覆盖上衣"
        !hasOptions -> "点按去挑选"
        explicitEmpty && locked -> "已锁定留空，AI 补全不会填"
        explicitEmpty -> "AI 补全不会填这里"
        else -> "滑到这里留空这一部位"
    }
    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(WenwenTokens.Radius.cardSmall)
            .background(colors.selectedWash)
            .dashedBorder(colors.textSecondary)
            .clickable { onCardClick() }
            .semantics {
                role = Role.Button
                contentDescription = "${slot.label}，$title，$caption"
            }
            .padding(WenwenTokens.Spacing.compactGap),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painterResource(
                if (notApplicable) R.drawable.ic_dress else R.drawable.ic_plus,
            ),
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(WenwenTokens.Size.iconLarge),
        )
        Spacer(Modifier.height(WenwenTokens.Spacing.tinyGap))
        Text(
            title,
            style = WenwenTokens.Typography.bodyStrong.scaledContent(LocalContentFontScale.current),
            color = colors.textPrimary,
            maxLines = 1,
        )
        Text(
            caption,
            style = WenwenTokens.Typography.caption
                .scaledContent(LocalContentFontScale.current),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    }
}

/** 空位虚线框（Issue #364 口径沿用）。 */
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
                .background(colors.surfaceMuted),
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
                style = WenwenTokens.Typography.bodyStrong,
                color = colors.textPrimary,
                maxLines = 1,
            )
            Text(
                message,
                style = WenwenTokens.Typography.caption,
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
    com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme(darkTheme = false) {
        MatchDemoPreview()
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun MatchDarkPreview() {
    com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme(darkTheme = true) {
        MatchDemoPreview()
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun MatchEmptySlotPreview() {
    com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme(darkTheme = false) {
        MatchDemoPreview(emptySlot = MatchSlot.SHOES)
    }
}
