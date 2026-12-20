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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.components.WenwenChip
import com.wenwen.wardrobe.ui.components.rememberItemPhoto
import java.io.File
import com.wenwen.wardrobe.ui.components.WenwenPrimaryButton
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 01 今日页。按设计包 v20261217 的 01 今日亮暗图实现：
 * 今日穿搭标题和真实日期、查看天气入口、右上换一套胶囊、
 * 真人试穿大图、本套搭配横条、就穿这套黑按钮、收藏入口，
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
            .padding(horizontal = WenwenTokens.Spacing.pageMargin)
            .padding(
                top = 6.dp,
                bottom = navigationBarBottom + WenwenTokens.BottomBar.contentBottomPadding,
            ),
    ) {
        when (val state = uiState) {
            TodayUiState.Loading -> {
                TodayHeader(subtitle = subtitle, swapEnabled = false, onSwapClick = null, onWeatherClick = onWeatherClick, weatherNotice = weatherNotice)
                Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                TodayLoadingCard()
            }
            is TodayUiState.Empty -> {
                TodayHeader(subtitle = subtitle, swapEnabled = false, onSwapClick = null, onWeatherClick = onWeatherClick, weatherNotice = weatherNotice)
                Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                TodayEmptyGuide(
                    state = state,
                    onImportClick = { onNavigate(WenwenRoute.Import) },
                )
            }
            is TodayUiState.Error -> {
                TodayHeader(subtitle = subtitle, swapEnabled = false, onSwapClick = null, onWeatherClick = onWeatherClick, weatherNotice = weatherNotice)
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
                TodayHeader(subtitle = subtitle, swapEnabled = false, onSwapClick = null, onWeatherClick = onWeatherClick, weatherNotice = weatherNotice)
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
 * 标题行：今日穿搭加真实日期与查看天气入口，右上换一套胶囊。
 * 不显示假温度（Issue #232）；无内容状态换一套胶囊停用，
 * 查看天气始终可点，没找到天气应用时在日期下明说。
 */
@Composable
private fun TodayHeader(
    subtitle: String,
    swapEnabled: Boolean,
    onSwapClick: (() -> Unit)?,
    onWeatherClick: () -> Unit = {},
    weatherNotice: String? = null,
) {
    val colors = LocalWenwenColors.current
    val dark = colors.pageBackground == WenwenTokens.darkColors.pageBackground
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "今日穿搭",
                style = WenwenTokens.Typography.titleLarge.copy(lineHeight = 32.sp),
                color = colors.textPrimary,
                maxLines = 1,
            )
            // 行高固定 20：查看天气可点区高 44 但不撑高标题行，
            // 否则整页下推约 30dp，收藏入口被底栏遮挡（终审 P2）。
            Row(
                modifier = Modifier.height(20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    Modifier
                        .size(5.dp)
                        .clip(WenwenTokens.Radius.capsule)
                        .background(colors.accentPink),
                )
                Text(
                    subtitle,
                    style = WenwenTokens.Typography.label.copy(lineHeight = 14.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // 热区真 44 高（增量终审 P2）：父行固定 20 会把
                // height(44) 压回 20。requiredHeight 不受父约束，
                // 整体上移 22 让热区底边停在大卡上方不被大卡抢触摸，
                // 文字贴底留 5，视觉位置与日期行对齐不变。
                Box(
                    modifier = Modifier
                        .offset(y = (-22).dp)
                        .requiredHeight(WenwenTokens.Spacing.minTouchTarget)
                        .clickable { onWeatherClick() }
                        .semantics {
                            role = Role.Button
                            contentDescription = "查看天气，打开本地天气应用"
                        }
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Row(
                        modifier = Modifier.padding(bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "查看天气",
                            style = WenwenTokens.Typography.label.copy(
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                        )
                        Icon(
                            painterResource(R.drawable.ic_chevron_right),
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }
            if (weatherNotice != null) {
                Text(
                    weatherNotice,
                    style = WenwenTokens.Typography.label.copy(lineHeight = 14.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        // 换一套胶囊：视觉高 36，可点区补到 44。亮色蜜桃粉底，暗色暖棕底。
        Box(
            modifier = Modifier
                .height(WenwenTokens.Spacing.minTouchTarget)
                .clickable(enabled = swapEnabled && onSwapClick != null) { onSwapClick?.invoke() }
                .semantics {
                    role = Role.Button
                    contentDescription = "换一套搭配"
                },
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier
                    .height(WenwenTokens.Size.capsuleHeight)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(
                        if (dark) colors.iconBackground
                        else colors.accentPink.copy(alpha = 0.38f),
                    )
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    painterResource(R.drawable.ic_replace),
                    contentDescription = null,
                    tint = if (swapEnabled) colors.textPrimary else colors.textSecondary,
                    modifier = Modifier.size(17.dp),
                )
                Text(
                    "换一套",
                    style = WenwenTokens.Typography.caption,
                    color = if (swapEnabled) colors.textPrimary else colors.textSecondary,
                    maxLines = 1,
                )
            }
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
    // 底部按钮飞出请求：方向加序号，大卡统一走飞出动画后提交滑动。
    var flyRequest by remember { mutableStateOf<Pair<Boolean, Int>?>(null) }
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
                    swapNotice = "已撤销，回到刚才那套。"
                    persistSavedState()
                }
                toggleBusy = false
                version++
            }
        }
    }

    Column {
        if (showHeader) {
            TodayHeader(
                subtitle = subtitle,
                swapEnabled = swapEnabled,
                onSwapClick = onSwap,
                onWeatherClick = onWeatherClick,
                weatherNotice = weatherNotice,
            )
            // 段内间距收紧共 16dp（终审 P2）：整屏含状态栏时
            // 收藏这套文案也要完整露在底栏上方，不被玻璃栏遮挡。
            Spacer(Modifier.height(2.dp))
        }
        TryOnHero(
            outfit = outfit,
            pageLabel = controller.pageLabel,
            swapping = swapping,
            isDemo = isDemo,
            flyRequest = flyRequest,
            reduceMotion = reduceMotion,
            photoFileFor = photoFileFor,
            tryOnPhotoFileFor = tryOnPhotoFileFor,
            // 大卡左右滑收集喜好（Issue #137）：左滑跳过、右滑喜欢，
            // 都进下一套；已确认、刷完或换套动画中停用。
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
        Spacer(Modifier.height(4.dp))
        // 底部不喜欢/喜欢按钮与左右滑等价（Issue #150/#232）：
        // 点按同样飞出大卡并渐显标记，动画后才提交喜好。
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
        ) {
            PreferenceButton(
                iconRes = R.drawable.ic_skip,
                label = "不喜欢",
                description = "不喜欢这套，左滑同义",
                enabled = swapEnabled,
                tintPink = false,
                onClick = {
                    if (swapEnabled) {
                        flyRequest = false to ((flyRequest?.second ?: 0) + 1)
                    }
                },
            )
            Spacer(Modifier.width(28.dp))
            PreferenceButton(
                iconRes = R.drawable.ic_like_filled,
                label = "喜欢",
                description = "喜欢这套，右滑同义",
                enabled = swapEnabled,
                tintPink = true,
                onClick = {
                    if (swapEnabled) {
                        flyRequest = true to ((flyRequest?.second ?: 0) + 1)
                    }
                },
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth().height(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "本套搭配",
                style = WenwenTokens.Typography.caption.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
            )
            Text(
                "  ${outfit.items.size} 件",
                style = WenwenTokens.Typography.label,
                color = colors.textSecondary,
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
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "查看详情",
                    style = WenwenTokens.Typography.label,
                    color = colors.textSecondary,
                )
                Icon(
                    painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        TodayItemStrip(
            items = outfit.items,
            isDemo = isDemo,
            photoFileFor = photoFileFor,
            onItemClick = { item -> onOpenItem(item.id) },
        )
        Spacer(Modifier.height(4.dp))
        // 就穿这套：整宽黑按钮（暗色奶油），高 48，设计图约 38，
        // 触摸目标不小于 44，取 48 保首屏四入口全露。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(WenwenTokens.Size.secondaryButtonHeight)
                .clip(WenwenTokens.Radius.capsule)
                .background(
                    colors.primaryButton.copy(
                        alpha = if (!controller.confirmed && !swapping) 1f else 0.45f,
                    ),
                )
                .clickable(enabled = !controller.confirmed && !swapping && !toggleBusy) {
                    controller.confirm()
                    pendingUndo = null
                    swapNotice = null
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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    if (controller.confirmed) "已确认，今天就穿这套" else "就穿这套",
                    style = WenwenTokens.Typography.body.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onPrimaryButton,
                    maxLines = 1,
                )
                if (!controller.confirmed) {
                    Icon(
                        painterResource(R.drawable.ic_arrow_right),
                        contentDescription = null,
                        tint = colors.onPrimaryButton,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        SecondaryEntries(
            favorited = controller.favorited,
            onFavoriteClick = {
                if (!toggleBusy) {
                    toggleBusy = true
                    val target = !controller.favorited
                    val current = controller.current
                    scope.launch {
                        val error = onToggleFavorite(current, target)
                        if (error == null) {
                            controller.setFavoritedFor(current.id, target)
                            toggleError = null
                        } else {
                            toggleError = error
                        }
                        toggleBusy = false
                        version++
                    }
                }
            },
        )
        // 三意图分开说（Issue #232）：喜欢多推类似、收藏存进收藏、
        // 就穿这套是今天穿它；确认不谎称已写穿着记录。
        val notice = toggleError ?: swapNotice ?: when {
            controller.confirmed -> "已确认今天穿这套，明天再给你搭新的。"
            controller.finished ->
                "今天 ${controller.outfitCount} 套看完了，喜欢了 ${controller.likedCount} 套。"
            controller.lastSwipeLiked == true ->
                "已记下喜欢，会多推类似的。共喜欢 ${controller.likedCount} 套，继续滑。"
            controller.lastSwipeLiked == false ->
                "已记下不喜欢，会少推类似的。继续滑。"
            else -> null
        }
        if (notice != null) {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    notice,
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
                if (pendingUndo != null && controller.canUndoSwipe) {
                    Box(
                        modifier = Modifier
                            .height(WenwenTokens.Spacing.minTouchTarget)
                            .clickable(enabled = !swapping && !toggleBusy) { onUndoSwipe() }
                            .semantics {
                                role = Role.Button
                                contentDescription = "撤销刚才的滑动"
                            }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "撤销",
                            style = WenwenTokens.Typography.caption.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = colors.textPrimary,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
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

/** 今日喜好按钮：胶囊形，高 44 满足触摸目标，与左右滑等价。 */
@Composable
private fun PreferenceButton(
    iconRes: Int,
    label: String,
    description: String,
    enabled: Boolean,
    tintPink: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier
            .width(104.dp)
            .height(WenwenTokens.Spacing.minTouchTarget)
            .clip(WenwenTokens.Radius.capsule)
            .background(colors.surface.copy(alpha = if (enabled) 1f else 0.45f))
            .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule)
            .clickable(enabled = enabled) { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = description
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            painterResource(iconRes),
            contentDescription = null,
            tint = if (tintPink) colors.accentPink else colors.accentCamel,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            style = WenwenTokens.Typography.caption.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary,
            maxLines = 1,
        )
    }
}

/** 次级入口行：只留收藏（周计划、尺码、分享已随减法删除，Issue #132），居中收拢。 */
@Composable
private fun SecondaryEntries(
    favorited: Boolean,
    onFavoriteClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
    ) {
        SecondaryEntry(
            iconRes = if (favorited) R.drawable.ic_like_filled else R.drawable.ic_like,
            label = if (favorited) "已收藏" else "收藏这套",
            description = if (favorited) "已收藏，点按取消收藏" else "收藏这套搭配，存进收藏",
            onClick = onFavoriteClick,
            tintPink = favorited,
            modifier = Modifier.width(104.dp),
        )
    }
}

@Composable
private fun SecondaryEntry(
    iconRes: Int,
    label: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tintPink: Boolean = false,
) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = modifier
            .height(44.dp)
            .clickable { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = description
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painterResource(iconRes),
            contentDescription = null,
            tint = if (tintPink) colors.accentPink else colors.textPrimary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            style = WenwenTokens.Typography.label.copy(lineHeight = 13.sp),
            color = colors.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun YesterdayCard(wore: Boolean?, onConfirm: (Boolean) -> Unit) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(WenwenTokens.Radius.cardSmall)
            .background(colors.pageBackground)
            .border(1.dp, colors.iconBackground, WenwenTokens.Radius.cardSmall)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                modifier = Modifier.size(18.dp),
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
 * 外框高 356，前面卡片高 344，背层在底部露边；
 * 设计图约 422，整屏占用下压到 356 保首屏入口全露，差值登记超差。
 */
@Composable
private fun TryOnHero(
    outfit: TodayOutfit,
    pageLabel: String,
    swapping: Boolean,
    isDemo: Boolean,
    /** 底部按钮飞出请求（方向加序号，Issue #232），与手势同一飞出流程。 */
    flyRequest: Pair<Boolean, Int>? = null,
    reduceMotion: Boolean = false,
    photoFileFor: (String) -> File? = { null },
    tryOnPhotoFileFor: (String) -> File? = photoFileFor,
    onSwipe: (TodaySwipe) -> Unit,
) {
    val colors = LocalWenwenColors.current
    val dark = colors.pageBackground == WenwenTokens.darkColors.pageBackground
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 56.dp.toPx() }
    val flyOutPx = with(density) { 420.dp.toPx() }
    val scope = rememberCoroutineScope()
    var dragOffsetPx by remember(outfit.id) { mutableFloatStateOf(0f) }
    var flying by remember(outfit.id) { mutableStateOf(false) }
    // 回弹/飞出动画任务：新手势开始先取消，避免旧动画覆盖新拖动位移（评审 P2）
    var offsetJob by remember(outfit.id) { mutableStateOf<Job?>(null) }
    val progress = (dragOffsetPx / swipeThresholdPx).coerceIn(-1f, 1f)
    // 按钮与无障碍动作统一飞出（Issue #232）：标记随位移渐显，
    // 动画完成才提交滑动，与手势过阈值飞出口径一致。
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
                animationSpec = tween(180),
            ) { v, _ -> dragOffsetPx = v }
            onSwipe(if (liked) TodaySwipe.LIKE else TodaySwipe.SKIP)
            dragOffsetPx = 0f
            flying = false
        }
    }
    LaunchedEffect(flyRequest?.second) {
        flyRequest?.let { (liked, _) -> requestFly(liked) }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(356.dp),
    ) {
        // 叠卡背层：两层露边，颜色只用现有令牌，不加新点缀色。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp)
                .graphicsLayer { rotationZ = 2f }
                .clip(WenwenTokens.Radius.cardSmall)
                .background(colors.iconBackground.copy(alpha = 0.55f)),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 8.dp, end = 8.dp, top = 6.dp)
                .graphicsLayer { rotationZ = -1.5f }
                .clip(WenwenTokens.Radius.cardSmall)
                .background(colors.productCardBackground)
                .border(1.dp, colors.iconBackground, WenwenTokens.Radius.cardSmall),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(344.dp)
                .graphicsLayer {
                    translationX = dragOffsetPx
                    rotationZ = (progress * 5f).coerceIn(-8f, 8f)
                }
                .clip(WenwenTokens.Radius.cardSmall)
                .background(colors.productCardBackground)
                // 跟手水平拖拽，竖滑仍归页面滚动；判定纯逻辑在
                // todaySwipeDecision，单测覆盖。松手回弹或飞出。
                .pointerInput(swipeThresholdPx, outfit.id, reduceMotion) {
                    if (!reduceMotion) detectHorizontalDragGestures(
                        onDragStart = {
                                if (!flying) {
                                    offsetJob?.cancel()
                                    dragOffsetPx = 0f
                                }
                            },
                        onDragEnd = {
                            if (!flying) {
                                val decision =
                                    todaySwipeDecision(dragOffsetPx, swipeThresholdPx)
                                val from = dragOffsetPx
                                offsetJob = scope.launch {
                                    if (decision == TodaySwipe.NONE) {
                                        animate(from, 0f, animationSpec = tween(180)) { v, _ ->
                                            dragOffsetPx = v
                                        }
                                    } else {
                                        flying = true
                                        val target =
                                            if (decision == TodaySwipe.LIKE) flyOutPx else -flyOutPx
                                        animate(from, target, animationSpec = tween(180)) { v, _ ->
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
                            if (!flying) {
                                val from = dragOffsetPx
                                offsetJob = scope.launch {
                                    animate(from, 0f, animationSpec = tween(180)) { v, _ ->
                                        dragOffsetPx = v
                                    }
                                }
                            }
                        },
                    ) { change, dragAmount ->
                        if (!flying) dragOffsetPx += dragAmount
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
                        CustomAccessibilityAction("不喜欢这套") {
                            requestFly(liked = false)
                            true
                        },
                        CustomAccessibilityAction("喜欢这套") {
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
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 52.dp, end = 14.dp),
                )
            }
            if (progress > 0.02f) {
                SwipeMarker(
                    iconRes = R.drawable.ic_like_filled,
                    label = "喜欢",
                    alpha = progress,
                    rotation = 8f,
                    background = colors.accentPink,
                    modifier = Modifier.align(Alignment.TopStart).padding(top = 52.dp, start = 14.dp),
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(
                        if (dark) colors.iconBackground.copy(alpha = 0.88f)
                        else colors.pageBackground.copy(alpha = 0.88f),
                    )
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    painterResource(R.drawable.ic_ai_sparkle),
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    // 演示套可见标注（Issue #137 评审 P1）：不只写无障碍文案，
                    // 普通界面也明示演示，不冒充真实推荐。
                    if (isDemo) {
                        "试穿效果 · 演示"
                    } else if (tryOnBitmap != null) {
                        "试穿效果"
                    } else {
                        "本套单品"
                    },
                    style = WenwenTokens.Typography.label,
                    color = colors.textPrimary,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, bottom = 8.dp)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.imageBadgeBackground)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .semantics {
                        contentDescription = "左滑不喜欢，右滑喜欢，每天推荐十套"
                    },
            ) {
                Text(
                    "左滑不喜欢 · 右滑喜欢",
                    style = WenwenTokens.Typography.label,
                    color = colors.onImageBadge,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = 8.dp)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.imageBadgeBackground)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    pageLabel,
                    style = WenwenTokens.Typography.label,
                    color = colors.onImageBadge,
                    maxLines = 1,
                )
            }
            if (swapping) {
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(WenwenTokens.Radius.capsule)
                        .background(colors.surface.copy(alpha = 0.94f))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(
                        color = colors.textPrimary,
                        modifier = Modifier.size(18.dp),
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
        0, 1 -> Box(Modifier.fillMaxSize().padding(8.dp)) {
            TodayItemPhoto(items.firstOrNull(), photoFileFor)
        }
        2 -> Row(
            modifier = Modifier.fillMaxSize().padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            cell(0, Modifier.weight(1f).fillMaxSize())
            cell(1, Modifier.weight(1f).fillMaxSize())
        }
        3 -> Row(
            modifier = Modifier.fillMaxSize().padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            cell(0, Modifier.weight(1.15f).fillMaxSize())
            Column(
                modifier = Modifier.weight(1f).fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                cell(1, Modifier.weight(1f).fillMaxWidth())
                cell(2, Modifier.weight(1f).fillMaxWidth())
            }
        }
        4 -> Column(
            modifier = Modifier.fillMaxSize().padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                cell(0, Modifier.weight(1f).fillMaxSize())
                cell(1, Modifier.weight(1f).fillMaxSize())
            }
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                cell(2, Modifier.weight(1f).fillMaxSize())
                cell(3, Modifier.weight(1f).fillMaxSize())
            }
        }
        else -> Row(
            modifier = Modifier.fillMaxSize().padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            cell(0, Modifier.weight(1.15f).fillMaxSize())
            Column(
                modifier = Modifier.weight(1f).fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    cell(1, Modifier.weight(1f).fillMaxSize())
                    cell(2, Modifier.weight(1f).fillMaxSize())
                }
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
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
            .clip(RoundedCornerShape(12.dp))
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
                    modifier = Modifier.size(28.dp),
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
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            painterResource(iconRes),
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(16.dp),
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
        horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                        .height(60.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.productCardBackground)
                        .then(
                            if (index == 0) {
                                Modifier.border(
                                    1.dp,
                                    colors.textPrimary,
                                    RoundedCornerShape(12.dp),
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
                                .padding(4.dp)
                                .size(15.dp)
                                .clip(WenwenTokens.Radius.capsule)
                                .background(colors.accentPink),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_check),
                                contentDescription = null,
                                tint = WenwenTokens.lightColors.textPrimary,
                                modifier = Modifier.size(10.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    item.name,
                    style = WenwenTokens.Typography.label.copy(
                        fontWeight = FontWeight.Medium,
                        lineHeight = 13.sp,
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Text(
                    item.detail,
                    style = WenwenTokens.Typography.label.copy(lineHeight = 13.sp),
                    color = colors.textSecondary,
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
                .size(48.dp)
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
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painterResource(R.drawable.ic_info),
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(20.dp),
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
