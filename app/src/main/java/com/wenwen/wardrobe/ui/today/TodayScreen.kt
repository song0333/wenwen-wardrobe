package com.wenwen.wardrobe.ui.today

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.requestFocus
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.components.WenwenPrimaryHeader
import com.wenwen.wardrobe.ui.components.rememberExpressivePulseScale
import com.wenwen.wardrobe.ui.components.WenwenChip
import com.wenwen.wardrobe.ui.components.rememberItemPhoto
import java.io.File
import com.wenwen.wardrobe.ui.components.WenwenPrimaryButton
import com.wenwen.wardrobe.ui.gesture.CARD_COMMIT_DISTANCE_DP
import com.wenwen.wardrobe.ui.gesture.CARD_FLICK_MIN_DISTANCE_DP
import com.wenwen.wardrobe.ui.gesture.CARD_FLICK_VELOCITY_DP_PER_SEC
import com.wenwen.wardrobe.ui.gesture.PointerVelocityState
import com.wenwen.wardrobe.ui.gesture.cardRotationDegrees
import com.wenwen.wardrobe.ui.gesture.observePointerVelocity
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalContentFontScale
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.scaledContent
import com.wenwen.wardrobe.ui.theme.WenwenMotion
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 01 今日页。按设计包 v20261217 的 01 今日亮暗图实现：
 * 今日穿搭标题和真实日期、右上查看天气胶囊、
 * 真人试穿大图、本套单品横条（标题行右侧书签收藏）、
 * 换一套与就穿这套双按钮并排、固定反馈槽位（Issue #363），
 * 首屏全露、不被底栏遮挡。演示套大图和单品图是设计包演示素材
 * 并明示演示；真实套按实际件数拼真实照片，缺图占位不冒充
 * （Issue #169/#232）。不显示写死的假温度。
 * 四种状态互斥：加载、缺部位、失败、有内容。
 * 昨天穿什么在收藏入口下方，滚动可见。
 */
@Composable
fun TodayScreen(
    onNavigate: (WenwenRoute) -> Unit,
    /** 点单品进详情，带单品 id（Issue #126 线 A）。 */
    onOpenItem: (String) -> Unit = { onNavigate(WenwenRoute.ItemDetail) },
    modifier: Modifier = Modifier,
    initialState: TodayUiState = TodayUiState.Loading,
    /** 日期行；为空按当天真实日期生成（Issue #232），截图测试显式传固定值。 */
    dateLine: String? = null,
    /** 查看天气跳转；为空走本地天气应用，返回 false 时明说没找到。 */
    onOpenWeather: (() -> Boolean)? = null,
    isDemo: Boolean = false,
    /** 左右滑喜好回调：左滑跳过 liked=false，右滑喜欢 liked=true，宿主持久化。 */
    onPreference: (TodayOutfit, Boolean) -> Unit = { _, _ -> },
    /** 真实照片按哈希解析文件，宿主传 PhotoStore 口径（Issue #169）。 */
    photoFileFor: (String) -> File? = { null },
    /** 试穿照片按主图档解析（终审 P2），缺省同单品照片口径。 */
    tryOnPhotoFileFor: (String) -> File? = photoFileFor,
    /** 失败重试重新读真实数据，宿主重订 Room，不塞演示套（Issue #169）。 */
    onRetry: () -> Unit = {},
    /** 收藏/喜欢回写 Room：成功返回 null，失败返回提示且不翻状态。 */
    onToggleFavorite: suspend (TodayOutfit, Boolean) -> String? = { _, _ -> null },
    onToggleLike: suspend (TodayOutfit, Boolean) -> String? = { _, _ -> null },
    /** 进试穿带当前滑到的套（Issue #233），宿主存所选套再导航。 */
    onOpenTryOn: (TodayOutfit) -> Unit = { onNavigate(WenwenRoute.TryOn) },
    /** 减少动效（Issue #239）：大卡不拖动位移、不飞出，按钮直接切换。 */
    reduceMotion: Boolean = false,
) {
    val colors = LocalWenwenColors.current
    var uiState by remember(initialState) { mutableStateOf(initialState) }
    // 今日状态可保存（Issue #185）：保存态与滚动锚点放在稳定组合
    // 位置，内容/加载/失败分支切换不丢；宿主 SaveableStateHolder
    // 由 Issue #183 接入后切 Tab 与杀进程都从这里恢复，本页不碰导航。
    // 滚动偏移单独保存，采样写入不连带业务保存态触发全屏重组。
    var savedState by rememberSaveable(stateSaver = TodaySavedStateSaver) {
        mutableStateOf(TodaySavedState())
    }
    var scrollAnchor by rememberSaveable { mutableIntStateOf(0) }
    // 滚动只用本页锚点恢复，不叠 rememberScrollState 的内置恢复，
    // 两个恢复来源不互相覆盖（同衣橱页 Issue #186 口径）。
    val scrollState = remember { ScrollState(0) }
    // 首次真实内容到达才恢复滚动：加载与失败态不消费锚点，临时
    // 短内容不把待恢复位置钳掉；恢复落位后才开采样，采样不把
    // 恢复前的旧位置写回锚点。非内容态不采样，不覆盖锚点。
    var scrollRestoreConsumed by remember { mutableStateOf(false) }
    val isContent = uiState is TodayUiState.Content
    LaunchedEffect(isContent) {
        if (isContent && !scrollRestoreConsumed) {
            if (scrollAnchor > 0) scrollState.scrollTo(scrollAnchor)
            scrollRestoreConsumed = true
        }
    }
    val latestIsContent by rememberUpdatedState(isContent)
    LaunchedEffect(scrollState, scrollRestoreConsumed) {
        if (!scrollRestoreConsumed) return@LaunchedEffect
        snapshotFlow { scrollState.value }.collect { offset ->
            if (latestIsContent) scrollAnchor = offset
        }
    }
    val subtitle = dateLine ?: todayDateLine(java.time.LocalDate.now())
    val context = LocalContext.current
    var weatherNotice by remember { mutableStateOf<String?>(null) }
    val onWeatherClick: () -> Unit = {
        val opened = onOpenWeather?.invoke() ?: openWeatherApp(context)
        weatherNotice = if (opened) null else "这台手机没找到天气应用，看不了天气。"
    }

    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.pageBackground)
            // 沉浸铺满后标题避开状态栏和挖孔，底色照常铺到顶
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                ),
            )
            .verticalScroll(scrollState)
            // Issue #363：今日页左右边距 16dp，内容宽 361-32=329dp，
            // 双按钮平分与天气/书签距边都按此口径量测。
            .padding(horizontal = WenwenTokens.Header.sideMargin)
            .padding(
                bottom = navigationBarBottom + WenwenTokens.BottomBar.contentBottomPadding,
            ),
    ) {
        when (val state = uiState) {
            TodayUiState.Loading -> {
                TodayHeader(subtitle = subtitle, onWeatherClick = onWeatherClick, weatherNotice = weatherNotice)
                Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                TodayLoadingCard()
            }
            is TodayUiState.Empty -> {
                TodayHeader(subtitle = subtitle, onWeatherClick = onWeatherClick, weatherNotice = weatherNotice)
                Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                TodayEmptyGuide(
                    state = state,
                    onImportClick = { onNavigate(WenwenRoute.Import) },
                )
            }
            is TodayUiState.Error -> {
                TodayHeader(subtitle = subtitle, onWeatherClick = onWeatherClick, weatherNotice = weatherNotice)
                Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                TodayErrorBanner(
                    message = state.message,
                    onRetry = onRetry,
                )
                if (state.retainedOutfit != null) {
                    Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                    TodayOutfitSection(
                        outfits = listOf(state.retainedOutfit),
                        subtitle = subtitle,
                        isDemo = isDemo,
                        showHeader = false,
                        onNavigate = onNavigate,
                        onOpenItem = onOpenItem,
                        onPreference = onPreference,
                        photoFileFor = photoFileFor,
                        tryOnPhotoFileFor = tryOnPhotoFileFor,
                        onToggleFavorite = onToggleFavorite,
                        onToggleLike = onToggleLike,
                        onWeatherClick = onWeatherClick,
                        weatherNotice = weatherNotice,
                        onOpenTryOn = onOpenTryOn,
                        reduceMotion = reduceMotion,
                    )
                }
            }
            is TodayUiState.Content -> if (state.outfits.isEmpty()) {
                // 宿主旧路径传空套时也不崩：按缺部位引导录入（Issue #232）
                TodayHeader(subtitle = subtitle, onWeatherClick = onWeatherClick, weatherNotice = weatherNotice)
                Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                TodayEmptyGuide(
                    state = TodayUiState.Empty(),
                    onImportClick = { onNavigate(WenwenRoute.Import) },
                )
            } else TodayOutfitSection(
                outfits = state.outfits,
                subtitle = subtitle,
                isDemo = isDemo,
                showHeader = true,
                savedState = savedState,
                // 业务事件写保存态时以当前滚动锚点为准镜像偏移，
                // 不用组合期捕获的旧值，滚动后滑动/确认不写回旧位置。
                onSavedStateChange = {
                    savedState = it.copy(scrollOffset = scrollAnchor)
                },
                onNavigate = onNavigate,
                onOpenItem = onOpenItem,
                onPreference = onPreference,
                photoFileFor = photoFileFor,
                tryOnPhotoFileFor = tryOnPhotoFileFor,
                onToggleFavorite = onToggleFavorite,
                onToggleLike = onToggleLike,
                onWeatherClick = onWeatherClick,
                weatherNotice = weatherNotice,
                onOpenTryOn = onOpenTryOn,
                reduceMotion = reduceMotion,
            )
        }
    }
}

/**
 * 今日顶栏（Issue #401 方案 C）：一级共享 Header，标题 24sp 左对齐，
 * 副标题真实日期带粉点；天气入口第三组定版图标胶囊，去文字只放
 * 24dp 生成图标，胶囊视觉高 40、热区高 48，底浅粉亮暗同值、
 * 驼棕线两版一致，粉点不 tint。不显示假温度（Issue #232）；
 * 没找到天气应用时在顶栏下明说。TalkBack 播报查看天气。
 */
@Composable
private fun TodayHeader(
    subtitle: String,
    onWeatherClick: () -> Unit = {},
    weatherNotice: String? = null,
) {
    val colors = LocalWenwenColors.current
    Column {
        WenwenPrimaryHeader(
            title = "今日穿搭",
            subtitle = subtitle,
            subtitleLeadingDot = true,
        ) {
            Box(
                modifier = Modifier
                    .height(WenwenTokens.Header.weatherTouchHeight)
                    .clickable { onWeatherClick() }
                    .semantics {
                        role = Role.Button
                        contentDescription = "查看天气，打开本地天气应用"
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .height(WenwenTokens.Header.weatherCapsuleHeight)
                        .clip(WenwenTokens.Radius.capsule)
                        .background(colors.weatherCapsuleBackground)
                        .padding(horizontal = WenwenTokens.Spacing.looseGap),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_weather_capsule),
                        contentDescription = null,
                        modifier = Modifier.size(WenwenTokens.Header.weatherIconSize),
                    )
                }
            }
        }
        if (weatherNotice != null) {
            Text(
                weatherNotice,
                style = WenwenTokens.Typography.labelLine,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun TodayOutfitSection(
    outfits: List<TodayOutfit>,
    subtitle: String,
    isDemo: Boolean,
    showHeader: Boolean,
    /**
     * 内容态传入可保存状态（Issue #185）；失败保留单套段传 null，
     * 不读不写保存态，单套不覆盖完整牌组的索引与确认锚点。
     */
    savedState: TodaySavedState? = null,
    onSavedStateChange: (TodaySavedState) -> Unit = {},
    onNavigate: (WenwenRoute) -> Unit,
    onOpenItem: (String) -> Unit,
    onPreference: (TodayOutfit, Boolean) -> Unit = { _, _ -> },
    photoFileFor: (String) -> File? = { null },
    tryOnPhotoFileFor: (String) -> File? = photoFileFor,
    onToggleFavorite: suspend (TodayOutfit, Boolean) -> String? = { _, _ -> null },
    onToggleLike: suspend (TodayOutfit, Boolean) -> String? = { _, _ -> null },
    onWeatherClick: () -> Unit = {},
    weatherNotice: String? = null,
    onOpenTryOn: (TodayOutfit) -> Unit = { onNavigate(WenwenRoute.TryOn) },
    reduceMotion: Boolean = false,
) {
    val colors = LocalWenwenColors.current
    val context = LocalContext.current
    // 控制器不按 outfits 对象身份重建（Issue #185）：宿主每次发射
    // 都新建列表，按身份重建会丢索引与确认。内容态每轮按保存态
    // 对齐牌组，换批或锚点失效在控制器内解析合法落点；失败保留
    // 单套段维持原有按列表重建的临时控制器，不碰保存态。
    val controller = if (savedState != null) {
        remember { TodayController(outfits) }.also { controller ->
            controller.reconcileOutfits(
                outfits,
                todayDeckKey(outfits, isDemo),
                savedState,
            )
        }
    } else {
        remember(outfits) { TodayController(outfits) }
    }
    // 索引、确认、昨日确认变化后同步写保存态；收藏/喜欢以 Room
    // 为准不进保存态。滚动偏移镜像取保存态现值，真实锚点单独保存。
    fun persistSavedState() {
        if (savedState != null) {
            onSavedStateChange(
                todaySavedStateOf(
                    controller,
                    todayDeckKey(outfits, isDemo),
                    savedState.scrollOffset,
                ),
            )
        }
    }
    // 收藏/喜欢回写失败提示：状态不翻，当前套保留可重试（Issue #169）。
    // 临时状态不按 outfits 重置，宿主发射不打断回写中的提示与忙碌态。
    var toggleError by remember { mutableStateOf<String?>(null) }
    var toggleBusy by remember { mutableStateOf(false) }
    var version by remember { mutableIntStateOf(0) }
    var swapping by remember { mutableStateOf(false) }
    // 最近一次滑动的撤销凭据（Issue #232）：喜好分只反转这次操作，
    // 右滑喜欢落库的标记撤销时一并取消，滑动前已喜欢则不动。
    var pendingUndo by remember { mutableStateOf<PendingTodayUndo?>(null) }
    var swapNotice by remember { mutableStateOf<String?>(null) }
    // 收藏成功提示进固定反馈槽位（Issue #363），与喜欢提示分开说。
    var favoriteNotice by remember { mutableStateOf<String?>(null) }
    // 滑动提示前 3 次曝光后淡出，首次成功滑动也淡出（Issue #363
    // 评论定版，先发生者）；页码常留。曝光计数持久化在本机偏好。
    val hintShownCount = remember {
        TodayPreferenceStore.loadSwipeHintShownCount(context)
    }
    var hintDismissed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (hintShownCount < 3) {
            TodayPreferenceStore.recordSwipeHintShown(context)
        }
    }
    val showSwipeHint = hintShownCount < 3 && !hintDismissed
    // 撤回 5 秒单步（Issue #363）：只保留最后一次已提交滑动，
    // 再次滑动替换凭据并重新计时；TalkBack 焦点在撤回上时暂停。
    var undoFocused by remember { mutableStateOf(false) }
    var undoAccessibilityFocused by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    @Suppress("UNUSED_EXPRESSION")
    version
    val outfit = controller.current
    // 收藏/喜欢/撤销落库期间锁住滑动与换套（终审 P2）：
    // 撤销等待取消喜欢时继续滑会替换撤销记录，回调后撤销错套。
    val swapEnabled = controller.canSwap && !swapping && !toggleBusy
    // 左右滑收集喜好（Issue #137）：记录成功才回调宿主持久化，
    // 已确认或刷完不重复记录。滑动前捕获撤销凭据（Issue #232）。
    val recordSwipe: (Boolean) -> Unit = { liked ->
        val before = controller.current
        val wasRoomLiked = controller.liked
        val preferenceUndo = if (isDemo) {
            null
        } else {
            captureTodayPreferenceUndo(
                TodayPreferenceStore.load(context), before, liked,
            )
        }
        controller.swipePreference(liked)?.let { swiped ->
            pendingUndo = PendingTodayUndo(
                outfit = swiped,
                liked = liked,
                preferenceUndo = preferenceUndo,
                wasRoomLiked = wasRoomLiked,
            )
            swapNotice = null
            favoriteNotice = null
            hintDismissed = true
            onPreference(swiped, liked)
            persistSavedState()
        }
        version++
    }
    // 换一套只换不记态度（Issue #232）：中性推进，不回调喜好，
    // 最后一套不循环并明说。
    val onSwap: () -> Unit = {
        if (swapEnabled) {
            swapping = true
            scope.launch {
                delay(WenwenTokens.Motion.durationSwap.toLong())
                pendingUndo = null
                favoriteNotice = null
                swapNotice = if (controller.swap()) {
                    "已换一套，没记喜欢或不喜欢。"
                } else {
                    "已经是最后一套了。"
                }
                persistSavedState()
                swapping = false
                version++
            }
        }
    }
    // 撤销最近一次滑动（Issue #232）：先取消右滑落库的喜欢标记，
    // 失败明说且不假装撤销成功；成功再恢复卡片与喜好分。
    val onUndoSwipe: () -> Unit = {
        val pending = pendingUndo
        // 换套动画中禁止撤销（增量终审 P2）：换套协程会清
        // pendingUndo，撤销回调若后到只取消落库喜欢却恢复不了
        // 喜好分与控制器状态。等换套结束撤销入口随凭据一并消失。
        if (pending != null && controller.canUndoSwipe && !toggleBusy && !swapping) {
            toggleBusy = true
            scope.launch {
                val error = if (pending.liked && !pending.wasRoomLiked && !isDemo) {
                    onToggleLike(pending.outfit, false)
                } else {
                    null
                }
                if (error != null) {
                    toggleError = error
                } else if (pendingUndo == pending && controller.undoSwipe() != null) {
                    pending.preferenceUndo?.let {
                        TodayPreferenceStore.undo(context, it)
                    }
                    if (pending.liked && !pending.wasRoomLiked) {
                        controller.setLikedFor(pending.outfit.id, false)
                    }
                    pendingUndo = null
                    toggleError = null
                    swapNotice = "已撤回，回到刚才那套。"
                    persistSavedState()
                }
                toggleBusy = false
                version++
            }
        }
    }

    // 撤回倒计时按剩余时间走（终审 P1）：焦点在撤回上或撤回
    // 落库中暂停，离开焦点不重新给满 5 秒；到期竞态不抢清凭据。
    LaunchedEffect(pendingUndo) {
        val pending = pendingUndo ?: return@LaunchedEffect
        var remainingMs = 5_000L
        var pausedMs = 0L
        undoAccessibilityFocused = false
        while (remainingMs > 0) {
            delay(100)
            if (!undoFocused && !undoAccessibilityFocused && !toggleBusy) {
                remainingMs -= 100
            } else if (!toggleBusy) {
                // 焦点暂停有上限（终审 P1）：无障碍焦点离开无回调，
                // 暂停累计 30 秒后到期释放，不无限挂住撤回入口。
                pausedMs += 100
                if (pausedMs >= 30_000L) break
            }
        }
        if (pendingUndo == pending && !toggleBusy) {
            // 到期只清撤回入口，不回滚已提交的喜欢/不喜欢信号。
            pendingUndo = null
            version++
        }
    }

    Column {
        if (showHeader) {
            TodayHeader(
                subtitle = subtitle,
                onWeatherClick = onWeatherClick,
                weatherNotice = weatherNotice,
            )
            Spacer(Modifier.height(WenwenTokens.Spacing.microGap))
        }
        TryOnHero(
            outfit = outfit,
            swapping = swapping,
            isDemo = isDemo,
            reduceMotion = reduceMotion,
            photoFileFor = photoFileFor,
            tryOnPhotoFileFor = tryOnPhotoFileFor,
            // 大卡左右滑收集喜好（Issue #137/#363）：左滑不喜欢、
            // 右滑喜欢，都进下一套；可见喜欢按钮已删，TalkBack
            // 自定义动作保留。已确认、刷完或换套动画中停用。
            onSwipe = { swipe ->
                if (swapEnabled) {
                    when (swipe) {
                        TodaySwipe.SKIP -> recordSwipe(false)
                        TodaySwipe.LIKE -> recordSwipe(true)
                        TodaySwipe.NONE -> Unit
                    }
                }
            },
        )
        Spacer(Modifier.height(WenwenTokens.Spacing.microGap))
        // 本套单品标题行（Issue #363）：收藏书签在右侧，热区
        // 48x48dp、本体距右 16dp（页边距），图标 24dp；标题与
        // 件数截断不挤压热区。收藏用书签不用爱心，与喜欢区分。
        Row(
            modifier = Modifier.fillMaxWidth().height(WenwenTokens.Size.touchLarge),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "本套单品",
                style = WenwenTokens.Typography.caption.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "  ${outfit.items.size} 件",
                style = WenwenTokens.Typography.label,
                color = colors.textSecondary,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Row(
                modifier = Modifier
                    .height(WenwenTokens.Spacing.minTouchTarget)
                    .clickable {
                        onOpenTryOn(
                            controller.current.copy(
                                isFavorite = controller.favorited,
                                isLiked = controller.liked,
                            ),
                        )
                    }
                    .semantics {
                        role = Role.Button
                        contentDescription = "查看搭配详情"
                    }
                    .padding(horizontal = WenwenTokens.Spacing.tinyGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "查看详情",
                    style = WenwenTokens.Typography.label,
                    color = colors.textSecondary,
                    maxLines = 1,
                )
                Icon(
                    painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(WenwenTokens.Size.iconSmall),
                )
            }
            FavoriteBookmarkButton(
                favorited = controller.favorited,
                reduceMotion = reduceMotion,
                onClick = {
                    if (!toggleBusy) {
                        toggleBusy = true
                        val target = !controller.favorited
                        val current = controller.current
                        scope.launch {
                            val error = onToggleFavorite(current, target)
                            if (error == null) {
                                controller.setFavoritedFor(current.id, target)
                                toggleError = null
                                favoriteNotice = if (target) {
                                    "已收藏，保存以后穿。"
                                } else {
                                    "已取消收藏。"
                                }
                            } else {
                                toggleError = error
                            }
                            toggleBusy = false
                            version++
                        }
                    }
                },
            )
        }
        TodayItemStrip(
            items = outfit.items,
            isDemo = isDemo,
            photoFileFor = photoFileFor,
            onItemClick = { item -> onOpenItem(item.id) },
        )
        Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
        // 双按钮一行平分（Issue #363）：内容宽 329dp、间距 12dp，
        // 各 (329-12)/2=158.5dp（361dp 下约 158+159），高 48dp，
        // 等宽不随文字撑开；换一套描边次操作，就穿这套实心主操作。
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(WenwenTokens.Size.secondaryButtonHeight)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.surface.copy(alpha = if (swapEnabled) 1f else WenwenTokens.Alpha.disabled))
                    .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule)
                    .clickable(enabled = swapEnabled) { onSwap() }
                    .semantics {
                        role = Role.Button
                        contentDescription = "换一套搭配"
                    },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.inlineGap),
                ) {
                    Icon(
                        painterResource(R.drawable.ic_replace),
                        contentDescription = null,
                        tint = if (swapEnabled) colors.textPrimary else colors.textSecondary,
                        modifier = Modifier.size(WenwenTokens.Size.iconMedium),
                    )
                    Text(
                        "换一套",
                        style = WenwenTokens.Typography.body.copy(fontWeight = FontWeight.SemiBold),
                        color = if (swapEnabled) colors.textPrimary else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val confirmScale = rememberExpressivePulseScale(
                active = controller.confirmed,
                peak = WenwenTokens.Motion.expressivePeakButton,
                reduceMotion = reduceMotion,
                pulseOnActivateOnly = true,
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(WenwenTokens.Size.secondaryButtonHeight)
                    .graphicsLayer {
                        scaleX = confirmScale
                        scaleY = confirmScale
                    }
                    .clip(WenwenTokens.Radius.capsule)
                    .background(
                        colors.primaryButton.copy(
                            alpha = if (!controller.confirmed && !swapping) 1f else WenwenTokens.Alpha.disabled,
                        ),
                    )
                    .clickable(enabled = !controller.confirmed && !swapping && !toggleBusy) {
                        controller.confirm()
                        pendingUndo = null
                        swapNotice = null
                        favoriteNotice = null
                        persistSavedState()
                        version++
                    }
                    .semantics {
                        role = Role.Button
                        contentDescription =
                            if (controller.confirmed) "已确认，今天就穿这套" else "就穿这套"
                    },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.inlineGap),
                ) {
                    Text(
                        if (controller.confirmed) "已确认，今天就穿这套" else "就穿这套",
                        style = WenwenTokens.Typography.body.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.onPrimaryButton,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!controller.confirmed) {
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
        // 固定反馈槽位 44dp 不跳动（Issue #363 评论定版 40-48dp）：
        // 常态左滑动提示、右页码；滑动/收藏/换套后原位结果加撤回，
        // 不用 Toast。提示单行省略，140% 字体不换行不遮挡。
        val notice = toggleError ?: favoriteNotice ?: swapNotice ?: when {
            controller.confirmed -> "已确认今天穿这套，明天再给你搭新的。"
            controller.finished ->
                "今天 ${controller.outfitCount} 套看完了，喜欢了 ${controller.likedCount} 套。"
            controller.lastSwipeLiked == true ->
                "已标记喜欢，会多推类似的。共喜欢 ${controller.likedCount} 套。"
            controller.lastSwipeLiked == false ->
                "已标记不喜欢，会少推类似的。"
            else -> null
        }
        // Issue #389 第二试点：提示淡入走令牌层映射函数，
        // 240ms 与原默认曲线不变，减少动效静态切换。
        val hintAlpha by animateFloatAsState(
            targetValue = if (notice == null && showSwipeHint) 1f else 0f,
            animationSpec = WenwenMotion.noticeFadeSpec(
                WenwenMotion.currentScheme(),
                reduceMotion,
            ),
            label = "todaySwipeHintAlpha",
        )
        Row(
            modifier = Modifier.fillMaxWidth().height(WenwenTokens.Spacing.minTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (notice != null) {
                Text(
                    notice,
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            } else {
                Text(
                    "左滑不喜欢 · 右滑喜欢",
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer { alpha = hintAlpha }
                        .then(
                            // 提示淡出后不留在读屏语义里（终审 P2），
                            // 套数按实际牌组说，不固定写十套。
                            if (showSwipeHint) {
                                Modifier.semantics {
                                    contentDescription =
                                        "左滑不喜欢，右滑喜欢，共 ${controller.outfitCount} 套"
                                }
                            } else {
                                Modifier.semantics { contentDescription = "" }
                            },
                        ),
                )
            }
            if (pendingUndo != null && controller.canUndoSwipe) {
                Box(
                    modifier = Modifier
                        .height(WenwenTokens.Spacing.minTouchTarget)
                        .onFocusChanged { undoFocused = it.isFocused }
                        .semantics {
                            role = Role.Button
                            contentDescription = "撤回刚才的滑动"
                            // 无障碍焦点请求落到撤回时暂停倒计时
                            // （终审 P1），不只靠 Compose 输入焦点。
                            requestFocus {
                                undoAccessibilityFocused = true
                                true
                            }
                        }
                        .clickable(enabled = !swapping && !toggleBusy) { onUndoSwipe() }
                        .padding(horizontal = WenwenTokens.Spacing.looseGap),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "撤回",
                        style = WenwenTokens.Typography.caption.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                    )
                }
            }
            // 页码常留（Issue #363）：提示淡出后页码仍在反馈槽右侧。
            Text(
                controller.pageLabel,
                style = WenwenTokens.Typography.label,
                color = colors.textSecondary,
                maxLines = 1,
                modifier = Modifier.padding(start = WenwenTokens.Spacing.compactGap),
            )
        }
        Spacer(Modifier.height(WenwenTokens.Spacing.tinyGap))
        YesterdayCard(
            wore = controller.yesterdayWore,
            onConfirm = {
                controller.confirmYesterday(it)
                persistSavedState()
                version++
            },
        )
    }
}

// 组件特定时长已迁入令牌层语义令牌（Issue #389）：书签脉冲
// 两段各 80ms、叠卡结算 180ms，spec 经 WenwenMotion 取用，
// 数值曲线不变；登记见 docs/issue-385-audit.md 与 SPEC-CHANGELOG。

/**
 * 收藏书签按钮（Issue #363）：仓内共享集书签图标（亮暗同尺寸，
 * assets/icons/bookmark.svg 与 bookmark-filled.svg），不用爱心。
 * 热区 48x48dp、图标 24dp；状态落库成功后两段各 80ms 轻缩放动画（名义总时长 160ms），
 * 减少动效时不缩放；TalkBack 读收藏/取消收藏本套搭配。
 */
@Composable
private fun FavoriteBookmarkButton(
    favorited: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    val scale = remember { Animatable(1f) }
    var firstComposition by remember { mutableStateOf(true) }
    LaunchedEffect(favorited) {
        if (firstComposition) {
            firstComposition = false
        } else if (!reduceMotion) {
            scale.animateTo(1.25f, animationSpec = WenwenMotion.bookmarkPulseSpec())
            scale.animateTo(1f, animationSpec = WenwenMotion.bookmarkPulseSpec())
        }
    }
    Box(
        modifier = Modifier
            .size(WenwenTokens.Size.touchLarge)
            .clickable { onClick() }
            .semantics {
                role = Role.Button
                contentDescription =
                    if (favorited) "取消收藏本套搭配" else "收藏本套搭配"
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(
                if (favorited) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark,
            ),
            contentDescription = null,
            tint = if (favorited) colors.accentPink else colors.textPrimary,
            modifier = Modifier
                .size(WenwenTokens.Size.iconGrid)
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                },
        )
    }
}

@Composable
private fun YesterdayCard(wore: Boolean?, onConfirm: (Boolean) -> Unit) {
    val colors = LocalWenwenColors.current
    // 昨日卡紧凑化 88dp（Issue #363 定版 80-96dp）：次级信息，
    // 内容底部留白 92dp 令牌不变，滚到底完整露出不被底栏压。
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(WenwenTokens.Today.yesterdayCardHeight)
            .clip(WenwenTokens.Radius.cardSmall)
            .background(colors.pageBackground)
            .border(1.dp, colors.iconBackground, WenwenTokens.Radius.cardSmall)
            .padding(horizontal = WenwenTokens.Spacing.contentGap, vertical = WenwenTokens.Spacing.compactGap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "昨天穿什么？",
                style = WenwenTokens.Typography.caption.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                maxLines = 1,
            )
            Text(
                "昨天的通勤搭配，穿了吗？",
                style = WenwenTokens.Typography.label,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (wore == null) {
            WenwenChip(label = "穿了", selected = false, onClick = { onConfirm(true) })
            WenwenChip(label = "没穿", selected = false, onClick = { onConfirm(false) })
        } else {
            Icon(
                painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(WenwenTokens.Size.iconMedium),
            )
            Text(
                if (wore) "已记录：昨天穿了" else "已记录：昨天没穿",
                style = WenwenTokens.Typography.caption,
                color = colors.textPrimary,
                maxLines = 1,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

/**
 * 真人试穿大图，叠卡左右滑（Issue #150，用户确认参考类似产品后按现有风格落地）：
 * 背后两层卡片露边，前面卡片跟手移动并轻微倾斜；
 * 左滑渐显驼棕「不喜欢」标记，右滑渐显蜜桃粉「喜欢」标记；
 * 松手未过阈值回弹，过阈值飞出并收集喜好。静止时标记不挡图。
 * 演示素材照片不随暗色变暗，亮暗共用同一张。
 * 外框高 280，前面卡片高 268（Issue #363 主卡预算 264-280dp），
 * 背层在底部露边；滑动阈值水平 72dp 防与纵滚冲突（历史 56dp
 * 已被 #363 取代，Issue #386 统一登记）。轻扫同向速度达到
 * 1000dp/s 且位移达到 24dp 也提交，强反向松手回弹不提交；
 * 旋转按卡宽比例钳制正负 5 度，不再在阈值处饱和。
 */
@Composable
private fun TryOnHero(
    outfit: TodayOutfit,
    swapping: Boolean,
    isDemo: Boolean,
    reduceMotion: Boolean = false,
    photoFileFor: (String) -> File? = { null },
    tryOnPhotoFileFor: (String) -> File? = photoFileFor,
    onSwipe: (TodaySwipe) -> Unit,
) {
    val colors = LocalWenwenColors.current
    val dark = colors.pageBackground == WenwenTokens.darkColors.pageBackground
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { CARD_COMMIT_DISTANCE_DP.dp.toPx() }
    val flickVelocityPxPerSec =
        with(density) { CARD_FLICK_VELOCITY_DP_PER_SEC.dp.toPx() }
    val flickMinDistancePx =
        with(density) { CARD_FLICK_MIN_DISTANCE_DP.dp.toPx() }
    val flyOutPx = with(density) { WenwenTokens.Today.flyOutDistance.toPx() }
    val scope = rememberCoroutineScope()
    var cardWidthPx by remember(outfit.id) { mutableIntStateOf(0) }
    // 速度采样只读观察（Issue #386）：Initial pass 记录
    // down/move/up，结束判定读 up 快照，停顿松手不误触发。
    val velocityState = remember(outfit.id) { PointerVelocityState() }
    var dragOffsetPx by remember(outfit.id) { mutableFloatStateOf(0f) }
    var flying by remember(outfit.id) { mutableStateOf(false) }
    // 回弹/飞出动画任务：新手势开始先取消，避免旧动画覆盖新拖动位移（评审 P2）
    var offsetJob by remember(outfit.id) { mutableStateOf<Job?>(null) }
    val progress = (dragOffsetPx / swipeThresholdPx).coerceIn(-1f, 1f)
    // TalkBack 自定义动作统一飞出（Issue #232/#363）：可见喜欢
    // 按钮已删，无障碍动作保留；动画完成才提交滑动。
    fun requestFly(liked: Boolean) {
        if (reduceMotion) {
            // 减少动效：不飞出，直接提交滑动，按钮与无障碍动作同义。
            onSwipe(if (liked) TodaySwipe.LIKE else TodaySwipe.SKIP)
            return
        }
        if (flying) return
        offsetJob?.cancel()
        flying = true
        offsetJob = scope.launch {
            animate(
                dragOffsetPx,
                if (liked) flyOutPx else -flyOutPx,
                animationSpec = WenwenMotion.todayCardSettleSpec(),
            ) { v, _ -> dragOffsetPx = v }
            onSwipe(if (liked) TodaySwipe.LIKE else TodaySwipe.SKIP)
            dragOffsetPx = 0f
            flying = false
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(WenwenTokens.Today.heroHeight),
    ) {
        // 叠卡背层：两层露边，颜色只用现有令牌，不加新点缀色。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = WenwenTokens.Spacing.contentGap, end = WenwenTokens.Spacing.contentGap, top = WenwenTokens.Spacing.cardGap)
                .graphicsLayer { rotationZ = 2f }
                .clip(WenwenTokens.Radius.cardSmall)
                .background(colors.iconBackground.copy(alpha = WenwenTokens.Alpha.stackBackLayer)),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = WenwenTokens.Spacing.compactGap, end = WenwenTokens.Spacing.compactGap, top = WenwenTokens.Spacing.inlineGap)
                .graphicsLayer { rotationZ = -1.5f }
                .clip(WenwenTokens.Radius.cardSmall)
                .background(colors.productCardBackground)
                .border(1.dp, colors.iconBackground, WenwenTokens.Radius.cardSmall),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(WenwenTokens.Today.heroCardHeight)
                .onSizeChanged { cardWidthPx = it.width }
                .graphicsLayer {
                    translationX = dragOffsetPx
                    rotationZ = cardRotationDegrees(
                        dragOffsetPx,
                        cardWidthPx.toFloat(),
                    )
                }
                .clip(WenwenTokens.Radius.cardSmall)
                .background(colors.productCardBackground)
                // 速度只读观察在拖拽识别外层，不消费事件，
                // 不与纵向滚动竞争（Issue #386）。
                .observePointerVelocity(velocityState)
                // 跟手水平拖拽，竖滑仍归页面滚动；判定纯逻辑在
                // todaySwipeDecision，单测覆盖。松手回弹或飞出。
                .pointerInput(swipeThresholdPx, outfit.id, reduceMotion) {
                    // 减少动效不位移不飞出，但左右滑入口保留（终审
                    // P1：可见喜欢按钮已删，关动效未开 TalkBack 的
                    // 用户仍能滑记喜好）；位移只累计判定不画出来。
                    var reduceDragPx = 0f
                    detectHorizontalDragGestures(
                        onDragStart = {
                                if (!flying) {
                                    offsetJob?.cancel()
                                    dragOffsetPx = 0f
                                    reduceDragPx = 0f
                                }
                            },
                        onDragEnd = {
                            if (reduceMotion) {
                                val decision = todaySwipeDecision(
                                    reduceDragPx,
                                    swipeThresholdPx,
                                    velocityState.velocity.x,
                                    flickVelocityPxPerSec,
                                    flickMinDistancePx,
                                )
                                if (decision != TodaySwipe.NONE) onSwipe(decision)
                                reduceDragPx = 0f
                            } else if (!flying) {
                                val decision = todaySwipeDecision(
                                    dragOffsetPx,
                                    swipeThresholdPx,
                                    velocityState.velocity.x,
                                    flickVelocityPxPerSec,
                                    flickMinDistancePx,
                                )
                                val from = dragOffsetPx
                                offsetJob = scope.launch {
                                    if (decision == TodaySwipe.NONE) {
                                        animate(from, 0f, animationSpec = WenwenMotion.todayCardSettleSpec()) { v, _ ->
                                            dragOffsetPx = v
                                        }
                                    } else {
                                        flying = true
                                        val target =
                                            if (decision == TodaySwipe.LIKE) flyOutPx else -flyOutPx
                                        animate(from, target, animationSpec = WenwenMotion.todayCardSettleSpec()) { v, _ ->
                                            dragOffsetPx = v
                                        }
                                        onSwipe(decision)
                                        dragOffsetPx = 0f
                                        flying = false
                                    }
                                }
                            }
                        },
                        onDragCancel = {
                            reduceDragPx = 0f
                            if (!reduceMotion && !flying) {
                                val from = dragOffsetPx
                                offsetJob = scope.launch {
                                    animate(from, 0f, animationSpec = WenwenMotion.todayCardSettleSpec()) { v, _ ->
                                        dragOffsetPx = v
                                    }
                                }
                            }
                        },
                    ) { change, dragAmount ->
                        if (reduceMotion) {
                            reduceDragPx += dragAmount
                        } else if (!flying) {
                            dragOffsetPx += dragAmount
                        }
                        change.consume()
                    }
                }
                .semantics {
                    contentDescription = if (isDemo) {
                        "演示素材，试穿效果，共 ${outfit.items.size} 件单品"
                    } else {
                        "本套单品真实照片，共 ${outfit.items.size} 件单品"
                    }
                    // TalkBack 自定义动作与左右滑同义，收集喜好（Issue #137）
                    customActions = listOf(
                        CustomAccessibilityAction("不喜欢，等同向左滑") {
                            requestFly(liked = false)
                            true
                        },
                        CustomAccessibilityAction("喜欢，等同向右滑") {
                            requestFly(liked = true)
                            true
                        },
                    )
                },
        ) {
            // 角标按试穿图实际解码状态写（Issue #169 终审 P2）：
            // 文件缺失解码失败回退拼图时写「本套单品」不冒充试穿。
            val tryOnBitmap = if (isDemo) {
                null
            } else {
                rememberItemPhoto(outfit.tryOnPhotoHash, tryOnPhotoFileFor)
            }
            if (isDemo) {
                Image(
                    painterResource(R.drawable.today_hero_demo),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    // 大图框比原图宽，裁切偏向保留下半身和鞋，不切脚
                    alignment = BiasAlignment(0f, 0.35f),
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                // 真实套不拿演示模特图冒充试穿（Issue #169）：有真人
                // 试穿照片显示它，没有就拼五件真实单品照片，缺图占位。
                if (tryOnBitmap != null) {
                    Image(
                        bitmap = tryOnBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    TodayRealPhotoCollage(outfit.items, photoFileFor)
                }
            }
            // 拖动标记：左滑不喜欢、右滑喜欢，随位移渐显，静止不显示。
            if (progress < -0.02f) {
                SwipeMarker(
                    iconRes = R.drawable.ic_skip,
                    label = "不喜欢",
                    alpha = -progress,
                    rotation = -8f,
                    background = colors.accentCamel,
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = WenwenTokens.Today.markerTopOffset, end = WenwenTokens.Spacing.cardGap),
                )
            }
            if (progress > 0.02f) {
                SwipeMarker(
                    iconRes = R.drawable.ic_like_filled,
                    label = "喜欢",
                    alpha = progress,
                    rotation = 8f,
                    background = colors.accentPink,
                    modifier = Modifier.align(Alignment.TopStart).padding(top = WenwenTokens.Today.markerTopOffset, start = WenwenTokens.Spacing.cardGap),
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(WenwenTokens.Spacing.cardGap)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(
                        if (dark) colors.iconBackground.copy(alpha = WenwenTokens.Alpha.badgeBackground)
                        else colors.pageBackground.copy(alpha = WenwenTokens.Alpha.badgeBackground),
                    )
                    .padding(horizontal = WenwenTokens.Spacing.looseGap, vertical = WenwenTokens.Spacing.badgeGap),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.badgeGap),
            ) {
                Icon(
                    painterResource(R.drawable.ic_ai_sparkle),
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(WenwenTokens.Today.badgeIconSize),
                )
                Text(
                    // 演示套可见标注（Issue #137 评审 P1）：不只写无障碍文案，
                    // 普通界面也明示演示，不冒充真实推荐。
                    if (isDemo) {
                        "试穿效果 · 演示"
                    } else if (tryOnBitmap != null) {
                        "试穿效果"
                    } else {
                        "单品照片"
                    },
                    style = WenwenTokens.Typography.label,
                    color = colors.textPrimary,
                    maxLines = 1,
                )
            }
            if (swapping) {
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(WenwenTokens.Radius.capsule)
                        .background(colors.surface.copy(alpha = WenwenTokens.Alpha.overlayBackground))
                        .padding(horizontal = WenwenTokens.Spacing.contentGap, vertical = WenwenTokens.Spacing.looseGap)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
                ) {
                    CircularProgressIndicator(
                        color = colors.textPrimary,
                        modifier = Modifier.size(WenwenTokens.Size.iconMedium),
                    )
                    Text(
                        "正在换一套…",
                        style = WenwenTokens.Typography.caption,
                        color = colors.textPrimary,
                    )
                }
            }
        }
    }
}

/**
 * 真实套大卡拼图（Issue #169/#232）：按实际件数拼，不留空格
 * 冒充缺件。1 件全幅、2 件并排、3 件左大右二、4 件四宫格、
 * 5 件左大右四。缺图走占位，容器尺寸不变不改几何。
 */
@Composable
private fun TodayRealPhotoCollage(
    items: List<TodayItem>,
    photoFileFor: (String) -> File?,
) {
    @Composable
    fun cell(index: Int, modifier: Modifier) {
        Box(modifier = modifier) {
            TodayItemPhoto(items.getOrNull(index), photoFileFor)
        }
    }
    when (items.size) {
        0, 1 -> Box(Modifier.fillMaxSize().padding(WenwenTokens.Spacing.compactGap)) {
            TodayItemPhoto(items.firstOrNull(), photoFileFor)
        }
        2 -> Row(
            modifier = Modifier.fillMaxSize().padding(WenwenTokens.Spacing.compactGap),
            horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
        ) {
            cell(0, Modifier.weight(1f).fillMaxSize())
            cell(1, Modifier.weight(1f).fillMaxSize())
        }
        3 -> Row(
            modifier = Modifier.fillMaxSize().padding(WenwenTokens.Spacing.compactGap),
            horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
        ) {
            cell(0, Modifier.weight(1.15f).fillMaxSize())
            Column(
                modifier = Modifier.weight(1f).fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
            ) {
                cell(1, Modifier.weight(1f).fillMaxWidth())
                cell(2, Modifier.weight(1f).fillMaxWidth())
            }
        }
        4 -> Column(
            modifier = Modifier.fillMaxSize().padding(WenwenTokens.Spacing.compactGap),
            verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
        ) {
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
            ) {
                cell(0, Modifier.weight(1f).fillMaxSize())
                cell(1, Modifier.weight(1f).fillMaxSize())
            }
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
            ) {
                cell(2, Modifier.weight(1f).fillMaxSize())
                cell(3, Modifier.weight(1f).fillMaxSize())
            }
        }
        else -> Row(
            modifier = Modifier.fillMaxSize().padding(WenwenTokens.Spacing.compactGap),
            horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
        ) {
            cell(0, Modifier.weight(1.15f).fillMaxSize())
            Column(
                modifier = Modifier.weight(1f).fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
            ) {
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
                ) {
                    cell(1, Modifier.weight(1f).fillMaxSize())
                    cell(2, Modifier.weight(1f).fillMaxSize())
                }
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
                ) {
                    cell(3, Modifier.weight(1f).fillMaxSize())
                    cell(4, Modifier.weight(1f).fillMaxSize())
                }
            }
        }
    }
}

/** 单件真实照片：有照片显示照片，缺图浅米占位加共享图标，不画演示衣服。 */
@Composable
private fun TodayItemPhoto(item: TodayItem?, photoFileFor: (String) -> File?) {
    val colors = LocalWenwenColors.current
    val bitmap = rememberItemPhoto(item?.photoHash, photoFileFor)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(WenwenTokens.Radius.smallSurface)
            .background(colors.productCardBackground),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = item?.let { "${it.name}的照片" },
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    painterResource(R.drawable.ic_dress),
                    contentDescription = item?.let { "${it.name}照片暂不可用" },
                    tint = colors.accentCamel,
                    modifier = Modifier.size(WenwenTokens.Today.placeholderIconSize),
                )
                Text(
                    "暂无照片",
                    style = WenwenTokens.Typography.label,
                    color = colors.textSecondary,
                )
            }
        }
    }
}

/** 拖动时的喜好标记：胶囊加现有图标，颜色只用驼棕和蜜桃粉令牌。 */
@Composable
private fun SwipeMarker(
    iconRes: Int,
    label: String,
    alpha: Float,
    rotation: Float,
    background: Color,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = modifier
            .graphicsLayer {
                this.alpha = alpha.coerceIn(0f, 1f)
                rotationZ = rotation
            }
            .clip(WenwenTokens.Radius.capsule)
            .background(background)
            .padding(horizontal = WenwenTokens.Spacing.cardGap, vertical = WenwenTokens.Spacing.inlineGap)
            .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.badgeGap),
    ) {
        Icon(
            painterResource(iconRes),
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(WenwenTokens.Size.iconSmall),
        )
        Text(
            label,
            style = WenwenTokens.Typography.caption.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary,
            maxLines = 1,
        )
    }
}

private fun itemImageRes(kind: GarmentKind): Int = when (kind) {
    GarmentKind.COAT -> R.drawable.today_item_coat_demo
    GarmentKind.TOP -> R.drawable.today_item_top_demo
    GarmentKind.BOTTOM -> R.drawable.today_item_bottom_demo
    GarmentKind.SHOES -> R.drawable.today_item_shoes_demo
    GarmentKind.BAG -> R.drawable.today_item_bag_demo
    GarmentKind.DRESS -> R.drawable.today_item_bottom_demo
}

@Composable
private fun TodayItemStrip(
    items: List<TodayItem>,
    isDemo: Boolean = false,
    photoFileFor: (String) -> File? = { null },
    onItemClick: (TodayItem) -> Unit,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
    ) {
        items.forEachIndexed { index, item ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onItemClick(item) }
                    .semantics {
                        role = Role.Button
                        contentDescription = "${item.name}，${item.detail}"
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(WenwenTokens.Today.stripThumbHeight)
                        .clip(WenwenTokens.Radius.smallSurface)
                        .background(colors.productCardBackground)
                        .then(
                            if (index == 0) {
                                Modifier.border(
                                    1.dp,
                                    colors.textPrimary,
                                    WenwenTokens.Radius.smallSurface,
                                )
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    if (isDemo) {
                        Image(
                            painterResource(itemImageRes(item.kind)),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        // 真实单品显示真实照片，缺图占位不冒充（Issue #169）
                        TodayItemPhoto(item, photoFileFor)
                    }
                    if (index == 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(WenwenTokens.Spacing.tinyGap)
                                .size(WenwenTokens.Today.checkBadgeSize)
                                .clip(WenwenTokens.Radius.capsule)
                                .background(colors.accentPink),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_check),
                                contentDescription = null,
                                tint = WenwenTokens.lightColors.textPrimary,
                                modifier = Modifier.size(WenwenTokens.Size.iconMicro),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(WenwenTokens.Spacing.tinyGap))
                // 单品短名一行（Issue #363）：4-6 字，超长省略，
                // 不再叠详情第二行改卡高；详情进单品页与读屏文案。
                Text(
                    todayShortItemName(item.name),
                    style = WenwenTokens.Typography.labelCompact.copy(
                        fontWeight = FontWeight.Medium,
                    ).scaledContent(LocalContentFontScale.current),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun TodayLoadingCard() {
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
            "正在为你搭配今天的衣服…",
            style = WenwenTokens.Typography.titleSmall,
            color = colors.textPrimary,
        )
        Text(
            "正在按你的衣橱搭配，马上就好。",
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun TodayEmptyGuide(state: TodayUiState.Empty, onImportClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    val missing = state.missingLabels.joinToString("、").ifBlank { "上装、下装" }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(WenwenTokens.Radius.cardLarge)
            .background(colors.surface)
            .padding(WenwenTokens.Spacing.pageMargin),
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        Text(
            "还差${missing}就能搭一套",
            style = WenwenTokens.Typography.titleSmall,
            color = colors.textPrimary,
        )
        Text(
            if (state.wardrobeCount > 0) {
                "衣橱里已有 ${state.wardrobeCount} 件衣服。" +
                    "一套需要上装加下装，或者一件连衣裙；" +
                    "录入缺的部位后，就能用你的衣服搭了。"
            } else {
                "一套需要上装加下装，或者一件连衣裙；" +
                    "录入后就能用你的衣服搭了。"
            },
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
        )
        WenwenPrimaryButton(text = "去录入衣服", onClick = onImportClick)
    }
}

@Composable
private fun TodayErrorBanner(message: String, onRetry: () -> Unit) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(WenwenTokens.Radius.cardSmall)
            .background(colors.surface)
            .padding(horizontal = WenwenTokens.Spacing.contentGap, vertical = WenwenTokens.Spacing.compactGap),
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
                "推荐没更新成功",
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
        WenwenChip(label = "重试", selected = false, onClick = onRetry)
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun TodayLightPreview() {
    WenwenWardrobeTheme(darkTheme = false) {
        TodayScreen(onNavigate = {}, initialState = TodayUiState.Content(demoDailyOutfits), isDemo = true)
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun TodayDarkPreview() {
    WenwenWardrobeTheme(darkTheme = true) {
        TodayScreen(onNavigate = {}, initialState = TodayUiState.Content(demoDailyOutfits), isDemo = true)
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun TodayEmptyPreview() {
    WenwenWardrobeTheme(darkTheme = false) {
        TodayScreen(onNavigate = {}, initialState = TodayUiState.Empty(missingLabels = listOf("下装"), wardrobeCount = 12))
    }
}

/** 最近一次滑动的撤销凭据（Issue #232），只活在今日页会话内。 */
private data class PendingTodayUndo(
    val outfit: TodayOutfit,
    val liked: Boolean,
    val preferenceUndo: TodayPreferenceUndo?,
    val wasRoomLiked: Boolean,
)
