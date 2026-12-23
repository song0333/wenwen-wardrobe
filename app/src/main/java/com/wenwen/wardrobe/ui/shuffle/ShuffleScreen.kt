package com.wenwen.wardrobe.ui.shuffle

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.components.DemoBadge
import com.wenwen.wardrobe.ui.components.rememberExpressivePulseScale
import com.wenwen.wardrobe.ui.components.WenwenPrimaryButton
import com.wenwen.wardrobe.ui.components.rememberItemPhoto
import com.wenwen.wardrobe.ui.components.WenwenSecondaryButton
import com.wenwen.wardrobe.ui.gesture.CARD_COMMIT_DISTANCE_DP
import com.wenwen.wardrobe.ui.gesture.CARD_FLICK_MIN_DISTANCE_DP
import com.wenwen.wardrobe.ui.gesture.CARD_FLICK_VELOCITY_DP_PER_SEC
import com.wenwen.wardrobe.ui.gesture.PointerVelocityState
import com.wenwen.wardrobe.ui.gesture.observePointerVelocity
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalContentFontScale
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.scaledContent
import com.wenwen.wardrobe.ui.theme.WenwenMotion
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.today.TodayItem
import com.wenwen.wardrobe.ui.today.TodayOutfit
import com.wenwen.wardrobe.ui.today.drawGarment
import com.wenwen.wardrobe.ui.today.garmentColor
import com.wenwen.wardrobe.ui.components.WenwenPrimaryHeader
import com.wenwen.wardrobe.ui.components.WenwenSecondaryHeader
import com.wenwen.wardrobe.ui.today.openWeatherApp
import com.wenwen.wardrobe.ui.today.todayDateLine
import kotlinx.coroutines.launch

/**
 * 05 洗牌页。对齐 visual-baseline/v0.1.0 洗牌页亮暗基准图：
 * 居中标题、真人卡含卡内下方单品条、跳过喜欢锁定三个圆形按钮。设计图无底栏，
 * 三圆、标签和滑动提示首屏全露，不被底栏遮挡。
 * 左滑跳过、右滑喜欢，跟手旋转不超 5 度，位移 72dp 或轻扫
 * （1000dp/s 加最小位移 24dp）确认，与今日同手感（Issue #386），
 * 强反向松手回弹，下一张在下方预加载露出。
 * 锁定单品在后续洗牌里保留，其余继续换。生产牌组只含 Room 真实单品
 * 与真实照片，成套门槛与今日页一致（上装加下装或连衣裙，Issue #307），
 * 少于 5 件照常洗，hero 按实际件数拼真实照片；凑不齐一套诚实空状态
 * 引导录入，不回退演示牌组；
 * 喜欢经宿主落库成功才报已存到喜欢，失败停在当前卡可重试。
 * 演示牌组只在显式演示会话、Preview、截图和测试注入并带演示徽标，
 * 第一套演示搭配的生成素材只在演示模式显示。
 * 减少动效时保留滑动入口与跟手，不旋转、不播自动结算动画，
 * 喜欢仍落库成功才切卡。所有滑动都有按钮替代。
 */
@Composable
fun ShuffleScreen(
    onBack: () -> Unit,
    onNavigate: (WenwenRoute) -> Unit,
    modifier: Modifier = Modifier,
    initialState: ShuffleUiState = ShuffleUiState.Empty(availableCount = 0),
    isDemo: Boolean = false,
    initialFinished: Boolean = false,
    /** 宿主上提的洗牌会话：进 19 抽屉再回来牌组、锁定、喜欢不重置。 */
    initialController: ShuffleController? = null,
    /** 锁定按钮入口：宿主提供时进 19 锁定抽屉多件锁定。 */
    onOpenLockDrawer: (() -> Unit)? = null,
    /** 读取失败重试只触发宿主真重订，结果以宿主新状态为准。 */
    onRetry: () -> Unit = {},
    /** 真实照片文件解析，宿主按 LIST 档给；缺省无照片走占位。 */
    photoFileFor: (String) -> java.io.File? = { null },
    /** 按真实单品 id 查照片哈希，宿主从 Room 单品给；演示条目为空。 */
    photoHashForItem: (String) -> String? = { null },
    /**
     * 喜欢或取消喜欢经宿主落库，返回是否成功。生产宿主必给；
     * 为空只用于显式演示会话的内存喜欢，不报落库成功。
     */
    onToggleLikeOutfit: (suspend (outfit: TodayOutfit, liked: Boolean) -> Boolean)? = null,
    /** 应用内减少动效开关（Issue #239），与系统动画缩放任一开启即关自动结算动画，滑动入口保留。 */
    reduceMotion: Boolean = false,
    /**
     * 今日根页宿主模式（Issue #521）：今日只洗牌，根页复用本页
     * 四宫格拼图、卡内单品条与跳过/喜欢/锁定三圆，底栏由宿主
     * WenwenShell 叠加不动。根页无返回箭头，标题今日穿搭加真实
     * 日期与查看天气入口，hero 收窄让三圆首屏全露不被底栏压。
     * 二级洗牌路由保持原样。
     */
    embeddedInToday: Boolean = false,
    /** 今日根页日期行覆盖：截图固定，生产为空走真实日期。 */
    dateLine: String? = null,
    /** 查看天气跳转；为空走本地天气应用，返回 false 时明说没找到。 */
    onOpenWeather: (() -> Boolean)? = null,
    /** 试穿带当前套（Issue #521）：为空不显示试穿次入口。 */
    onOpenTryOn: ((TodayOutfit) -> Unit)? = null,
    /** 左右滑喜好信号（Issue #521）：跳过 liked=false、喜欢 liked=true，宿主记喜好分。 */
    onPreference: (TodayOutfit, Boolean) -> Unit = { _, _ -> },
) {
    val colors = LocalWenwenColors.current
    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.pageBackground)
            // 沉浸铺满后标题避开状态栏和挖孔，底色照常铺到顶（与今日/搭配页同口径，Issue #142）
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                ),
            )
            .verticalScroll(rememberScrollState())
            // 本页边距按设计图量测取 16，单品卡宽才够 57；其余页仍用 20 令牌
            .padding(horizontal = WenwenTokens.Shuffle.pageMargin)
            // 纵向预算 361x800 二级页约765，三圆标签提示全露。
            // 今日根页：一级头64+间距8+主卡约489（hero 宽309/0.85 约363）
            // +间距16+三圆67+间距16+提示试穿行44，内容底约704，
            // 底栏顶边724，三圆与试穿行首屏全露不被压（Issue #521）。
            .padding(
                bottom = navigationBarBottom + if (embeddedInToday) {
                    WenwenTokens.BottomBar.contentBottomPadding
                } else {
                    WenwenTokens.Spacing.cardGap
                },
            ),
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
    ) {
        if (embeddedInToday) {
            TodayShuffleHeader(
                subtitle = dateLine ?: todayDateLine(java.time.LocalDate.now()),
                isDemo = isDemo,
                onOpenWeather = onOpenWeather,
            )
        } else {
            WenwenSecondaryHeader(title = "洗牌搭配", subtitle = "滑动发现新组合", onBack = onBack, isDemo = isDemo, parentMargin = WenwenTokens.Shuffle.pageMargin)
        }
        when (val state = initialState) {
            ShuffleUiState.Loading -> ShuffleLoadingCard()
            is ShuffleUiState.Empty -> ShuffleEmptyCard(
                availableCount = state.availableCount,
                onImportClick = { onNavigate(WenwenRoute.Import) },
                onWardrobeClick = { onNavigate(WenwenRoute.Wardrobe) },
            )
            is ShuffleUiState.Error -> ShuffleErrorCard(
                message = state.message,
                onRetryClick = onRetry,
                onWardrobeClick = { onNavigate(WenwenRoute.Wardrobe) },
            )
            is ShuffleUiState.Content -> ShuffleDeck(
                outfits = state.outfits,
                warning = state.warning,
                initialFinished = initialFinished,
                isDemo = isDemo,
                onNavigate = onNavigate,
                initialController = initialController,
                onOpenLockDrawer = onOpenLockDrawer,
                photoFileFor = photoFileFor,
                photoHashForItem = photoHashForItem,
                onToggleLikeOutfit = onToggleLikeOutfit,
                reduceMotion = reduceMotion,
                embeddedInToday = embeddedInToday,
                onOpenTryOn = onOpenTryOn,
                onPreference = onPreference,
            )
        }
    }
}

/**
 * 今日根页头（Issue #521）：一级共享 Header，标题今日穿搭、
 * 副标题真实日期带粉点、右侧查看天气胶囊，与原今日页同口径；
 * 没找到天气应用时在顶栏下明说。不显示写死的假温度。
 */
@Composable
private fun TodayShuffleHeader(
    subtitle: String,
    isDemo: Boolean,
    onOpenWeather: (() -> Boolean)?,
) {
    val colors = LocalWenwenColors.current
    val context = LocalContext.current
    var weatherNotice by remember { mutableStateOf<String?>(null) }
    Column {
        WenwenPrimaryHeader(
            title = "今日穿搭",
            subtitle = subtitle,
            isDemo = isDemo,
            subtitleLeadingDot = true,
        ) {
            Box(
                modifier = Modifier
                    .height(WenwenTokens.Header.weatherTouchHeight)
                    .clickable {
                        val opened = onOpenWeather?.invoke() ?: openWeatherApp(context)
                        weatherNotice = if (opened) {
                            null
                        } else {
                            "这台手机没找到天气应用，看不了天气。"
                        }
                    }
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
        weatherNotice?.let { notice ->
            Text(
                notice,
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun ShuffleDeck(
    outfits: List<TodayOutfit>,
    warning: String? = null,
    initialFinished: Boolean,
    isDemo: Boolean,
    onNavigate: (WenwenRoute) -> Unit,
    initialController: ShuffleController? = null,
    onOpenLockDrawer: (() -> Unit)? = null,
    photoFileFor: (String) -> java.io.File? = { null },
    photoHashForItem: (String) -> String? = { null },
    onToggleLikeOutfit: (suspend (outfit: TodayOutfit, liked: Boolean) -> Boolean)? = null,
    reduceMotion: Boolean = false,
    embeddedInToday: Boolean = false,
    onOpenTryOn: ((TodayOutfit) -> Unit)? = null,
    onPreference: (TodayOutfit, Boolean) -> Unit = { _, _ -> },
) {
    val colors = LocalWenwenColors.current
    // Issue #188：游标、锁定、喜欢/跳过计数进程被杀后恢复。
    // 宿主上提会话优先；无上提时从保存快照恢复，initialFinished 兼容旧入口。
    var savedState by rememberSaveable(stateSaver = ShuffleSavedStateSaver) {
        mutableStateOf(ShuffleSavedState())
    }
    val controller = remember(outfits, initialFinished, initialController) {
        (initialController ?: ShuffleController(outfits)).also { deck ->
            // 宿主 controller 进程重建后是全新会话，同样要吃快照；
            // 进抽屉回来的活跃会话不覆盖。
            when {
                initialFinished && deck.isFreshSession ->
                    while (!deck.finished) deck.skip()
                !savedState.isDefault && deck.isFreshSession ->
                    deck.restoreSavedState(savedState)
            }
        }
    }
    // 宿主 effect 里 reconcile 换牌组后靠序号触发重组（#521 终审），
    // 不留旧卡画面与控制器新牌组错位。
    val deckRevision = controller.deckRevision
    // 牌组页面状态迁 ShuffleViewModel（Issue #344）：仍以
    // initialFinished 为 key 持有，整组重置时机与拆分前一致；
    // 卡宽测量仍留组合函数。
    val viewModel = remember(initialFinished) { ShuffleViewModel() }
    var cardWidthPx by remember { mutableIntStateOf(0) }
    val offsetX = remember(initialFinished) { Animatable(0f) }
    val density = LocalDensity.current
    val commitThresholdPx = with(density) { CARD_COMMIT_DISTANCE_DP.dp.toPx() }
    val flickVelocityPxPerSec =
        with(density) { CARD_FLICK_VELOCITY_DP_PER_SEC.dp.toPx() }
    val flickMinDistancePx =
        with(density) { CARD_FLICK_MIN_DISTANCE_DP.dp.toPx() }
    // 速度只读观察与手势资格锁存（Issue #386）：down 时忙碌
    // 开始的手势整次无提交资格，中途忙碌结束也不补交。
    val velocityState = remember(initialFinished) { PointerVelocityState() }
    // 手势资格锁存随 viewModel 以 initialFinished 为 key 重置。
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val reducedMotion = reduceMotion || remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
    @Suppress("UNUSED_EXPRESSION")
    viewModel.version
    // 每次会话变更后回写快照；进抽屉回来外部改动也同步一次。
    LaunchedEffect(viewModel.version, controller) {
        savedState = controller.snapshot()
    }

    fun applyDecision(decision: SwipeDecision) {
        when (decision) {
            SwipeDecision.SKIP -> {
                onPreference(controller.current, false)
                controller.skip()
                viewModel.notice = shuffleSkipNotice(controller.showLockHint)
                viewModel.bumpVersion()
            }
            SwipeDecision.LIKE -> {
                val persist = onToggleLikeOutfit
                if (persist == null) {
                    // 显式演示会话内存喜欢，不报落库成功
                    onPreference(controller.current, true)
                    controller.like()
                    viewModel.notice = "演示喜欢已记下，共 ${controller.likedOutfits.size} 套。"
                    viewModel.bumpVersion()
                } else if (!viewModel.likeBusy) {
                    // 落库成功才进下一套并报已存到喜欢；
                    // 失败停在当前卡，当前选择保留可重试。
                    viewModel.likeBusy = true
                    val outfitToLike = controller.current
                    scope.launch {
                        val ok = try {
                            persist(outfitToLike, true)
                        } catch (error: kotlinx.coroutines.CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            false
                        }
                        viewModel.likeBusy = false
                        if (ok) {
                            onPreference(outfitToLike, true)
                            controller.likeOutfit(outfitToLike)
                            viewModel.notice = "已存到喜欢，共 ${controller.likedOutfits.size} 套。"
                        } else {
                            viewModel.notice = "喜欢没存上，这套还在，可以再试一次。"
                        }
                        viewModel.bumpVersion()
                    }
                }
            }
            SwipeDecision.NONE -> Unit
        }
    }

    fun advance(decision: SwipeDecision) {
        // 喜欢落库期间不切卡：跳过/再喜欢都等写入结果，
        // 避免回调作用到错误的搭配。
        if (viewModel.likeBusy || viewModel.animating || controller.finished ||
            decision == SwipeDecision.NONE
        ) return
        if (reducedMotion || cardWidthPx <= 0) {
            applyDecision(decision)
            return
        }
        viewModel.animating = true
        scope.launch {
            val target = if (decision == SwipeDecision.LIKE) {
                cardWidthPx * 1.2f
            } else {
                -cardWidthPx * 1.2f
            }
            offsetX.animateTo(
                targetValue = target,
                animationSpec = WenwenMotion.shuffleCardSettleSpec(),
            )
            applyDecision(decision)
            offsetX.snapTo(0f)
            viewModel.animating = false
        }
    }

    if (controller.finished) {
        ShuffleFinishedCard(
            likedCount = controller.likedOutfits.size,
            skippedCount = controller.skippedCount,
            onRestart = {
                controller.restart()
                viewModel.notice = null
                viewModel.bumpVersion()
            },
            onLikesClick = { onNavigate(WenwenRoute.Likes) },
        )
        return
    }

    val outfit = controller.current
    Column(verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.contentGap)) {
        if (warning != null) {
            Text(
                warning,
                style = WenwenTokens.Typography.labelLarge,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Box(modifier = Modifier.fillMaxWidth()) {
            if (controller.next != null) {
                // 下一张预加载露出下沿，滑走当前张时从下方补上
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .offset(y = WenwenTokens.Shuffle.backCardOffset)
                        .alpha(WenwenTokens.Alpha.stackBackLayer)
                        .clip(WenwenTokens.Radius.cardLarge)
                        .background(colors.surface),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { cardWidthPx = it.width }
                    .graphicsLayer {
                        // 减少动效无位移无旋转（Issue #348，与今日
                        // 入口对齐）：位移只累计判定不画出来，
                        // 滑动入口与按钮替代都保留。
                        translationX = if (reducedMotion) 0f else offsetX.value
                        rotationZ = if (reducedMotion) {
                            0f
                        } else {
                            swipeRotationDegrees(offsetX.value, cardWidthPx.toFloat())
                        }
                    }
                    // 速度只读观察在拖拽识别外层；down 时锁存
                    // 本次手势资格，忙碌开始整次不提交。
                    .observePointerVelocity(velocityState) {
                        viewModel.gestureEligible =
                            !viewModel.animating && !viewModel.likeBusy && !controller.finished
                    }
                    .pointerInput(
                        reducedMotion,
                        controller.currentIndex,
                        commitThresholdPx,
                    ) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (viewModel.gestureEligible) {
                                    val decision = swipeDecision(
                                        offsetX.value,
                                        velocityState.velocity.x,
                                        commitThresholdPx,
                                        flickVelocityPxPerSec,
                                        flickMinDistancePx,
                                    )
                                    when {
                                        // 中途失效（忙碌/动画中）撤销
                                        // 提交资格，回弹不补交。
                                        decision == SwipeDecision.NONE ||
                                            viewModel.animating || viewModel.likeBusy ->
                                            scope.launch {
                                                if (reducedMotion) {
                                                    offsetX.snapTo(0f)
                                                } else {
                                                    offsetX.animateTo(
                                                        targetValue = 0f,
                                                        animationSpec = WenwenMotion
                                                            .shuffleCardSettleSpec(),
                                                    )
                                                }
                                            }
                                        reducedMotion -> scope.launch {
                                            // 无飞出动画：先归位再进
                                            // 业务流程，喜欢仍落库
                                            // 成功才切卡。
                                            offsetX.snapTo(0f)
                                            advance(decision)
                                        }
                                        else -> advance(decision)
                                    }
                                }
                                viewModel.gestureEligible = false
                            },
                            onDragCancel = {
                                // 取消永不提交，只回弹或直接归位；
                                // 无资格手势不打断业务动画。
                                if (viewModel.gestureEligible) {
                                    scope.launch {
                                        if (reducedMotion) {
                                            offsetX.snapTo(0f)
                                        } else {
                                            offsetX.animateTo(
                                                targetValue = 0f,
                                                animationSpec = WenwenMotion
                                                    .shuffleCardSettleSpec(),
                                            )
                                        }
                                    }
                                }
                                viewModel.gestureEligible = false
                            },
                        ) { change, dragAmount ->
                            change.consume()
                            if (viewModel.gestureEligible) {
                                scope.launch {
                                    offsetX.snapTo(offsetX.value + dragAmount)
                                }
                            }
                        }
                    },
            ) {
                ShuffleCard(
                    outfit = outfit,
                    isDemo = isDemo,
                    embeddedInToday = embeddedInToday,
                    photoFileFor = photoFileFor,
                    photoHashForItem = photoHashForItem,
                    selectedSlot = controller.selectedSlot,
                    lockedSlots = controller.lockedSlots,
                    onItemClick = { slot ->
                        controller.selectSlot(slot)
                        viewModel.bumpVersion()
                    },
                    liked = controller.currentLiked,
                    reduceMotion = reducedMotion,
                    onLikeClick = {
                        val persist = onToggleLikeOutfit
                        val target = !controller.currentLiked
                        if (persist == null) {
                            val saved = controller.toggleSaveCurrent()
                            viewModel.notice = if (saved) {
                                "演示喜欢已记下，共 ${controller.likedOutfits.size} 套。"
                            } else {
                                "已从演示喜欢里拿掉这一套。"
                            }
                            viewModel.bumpVersion()
                        } else if (!viewModel.likeBusy) {
                            viewModel.likeBusy = true
                            val outfitToToggle = controller.current
                            scope.launch {
                                val ok = try {
                                    persist(outfitToToggle, target)
                                } catch (error: kotlinx.coroutines.CancellationException) {
                                    throw error
                                } catch (error: Exception) {
                                    false
                                }
                                viewModel.likeBusy = false
                                if (ok) {
                                    val saved = controller.setLiked(outfitToToggle, target)
                                    viewModel.notice = if (saved) {
                                        "已存到喜欢，共 ${controller.likedOutfits.size} 套。"
                                    } else {
                                        "已从喜欢里拿掉这一套。"
                                    }
                                } else {
                                    viewModel.notice = if (target) {
                                        "喜欢没存上，这套还在，可以再试一次。"
                                    } else {
                                        "撤销没成功，这套还喜欢着，可以再试一次。"
                                    }
                                }
                                viewModel.bumpVersion()
                            }
                        }
                    },
                )
            }
        }
        val selectedItem = outfit.items[controller.selectedSlot]
        val selectedLocked = controller.isLocked(controller.selectedSlot)
        Row(
            // 内缩后三圆中心对齐设计图 98/180/261
            modifier = Modifier.fillMaxWidth().padding(horizontal = WenwenTokens.Shuffle.actionRowHorizontalPadding),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Top,
        ) {
            ShuffleActionButton(
                icon = { tint ->
                    Icon(painterResource(R.drawable.ic_skip), null, tint = tint,
                        modifier = Modifier.size(WenwenTokens.Shuffle.actionIconSize))
                },
                label = "跳过",
                description = "跳过这套",
                diameter = WenwenTokens.Shuffle.actionButtonSize,
                container = colors.iconBackground,
                content = colors.textPrimary,
                onClick = { advance(SwipeDecision.SKIP) },
            )
            ShuffleActionButton(
                icon = { tint ->
                    Icon(painterResource(R.drawable.ic_like_filled), null, tint = tint,
                        modifier = Modifier.size(WenwenTokens.Shuffle.actionIconSize))
                },
                label = "喜欢",
                description = "喜欢这套搭配，存下来并看下一套",
                diameter = WenwenTokens.Size.touchLarge,
                container = colors.primaryButton,
                content = colors.accentPink,
                onClick = { advance(SwipeDecision.LIKE) },
            )
            ShuffleActionButton(
                icon = { tint ->
                    Icon(
                        painterResource(
                            if (selectedLocked) R.drawable.ic_lock else R.drawable.ic_lock_open,
                        ),
                        null, tint = tint,
                        modifier = Modifier.size(WenwenTokens.Shuffle.actionIconSize),
                    )
                },
                label = if (selectedLocked) "已锁定" else "锁定单品",
                description = if (selectedLocked) {
                    "已锁定${selectedItem.name}，点按取消"
                } else {
                    "锁定这件单品：${selectedItem.name}"
                },
                diameter = WenwenTokens.Shuffle.actionButtonSize,
                container = if (selectedLocked) colors.primaryButton else colors.pageBackground,
                content = if (selectedLocked) colors.onPrimaryButton else colors.textPrimary,
                bordered = !selectedLocked,
                selected = selectedLocked,
                onClick = {
                    if (viewModel.likeBusy) {
                        // 落库期间不进抽屉不改锁定，等写入结果
                    } else if (onOpenLockDrawer != null) {
                        onOpenLockDrawer()
                    } else {
                        val locked = controller.toggleLockSelected()
                        viewModel.notice =
                            shuffleLockNotice(locked, selectedItem.name)
                        viewModel.bumpVersion()
                    }
                },
            )
        }
        if (onOpenTryOn != null) {
            // 今日根页试穿次入口（Issue #521）：与滑动提示同一行，
            // 不加第四个圆、不做第二个主按钮；试穿只带当前选定一套。
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    viewModel.notice ?: "左滑跳过 · 右滑喜欢",
                    style = WenwenTokens.Typography.labelLine,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
                Box(
                    modifier = Modifier
                        .height(WenwenTokens.Spacing.minTouchTarget)
                        .clickable { onOpenTryOn(controller.current) }
                        .semantics {
                            role = Role.Button
                            contentDescription = "试穿这套，带当前搭配进试穿"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .height(WenwenTokens.Shuffle.tryOnPillHeight)
                            .clip(WenwenTokens.Radius.capsule)
                            .background(colors.iconBackground)
                            .padding(horizontal = WenwenTokens.Spacing.contentGap),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "试穿这套",
                            style = WenwenTokens.Typography.labelLarge,
                            color = colors.textPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }
        } else {
            Text(
                viewModel.notice ?: "左滑跳过 · 右滑喜欢",
                style = WenwenTokens.Typography.labelLine,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

/**
 * 洗牌主卡，对齐基准图 05：真人照片内嵌卡片上部，
 * 单品在卡内下方成行，名称和颜色在图下。
 * 第一套演示搭配显示生成素材，其余套保留图示占位。
 */
@Composable
private fun ShuffleCard(
    outfit: TodayOutfit,
    isDemo: Boolean,
    embeddedInToday: Boolean = false,
    photoFileFor: (String) -> java.io.File? = { null },
    photoHashForItem: (String) -> String? = { null },
    selectedSlot: Int,
    lockedSlots: Set<Int>,
    onItemClick: (Int) -> Unit,
    liked: Boolean,
    reduceMotion: Boolean = false,
    onLikeClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = WenwenTokens.Shuffle.cardShadowElevation,
                shape = WenwenTokens.Radius.cardLarge,
                ambientColor = colors.accentCamel.copy(alpha = WenwenTokens.Alpha.cardShadow),
                spotColor = colors.accentCamel.copy(alpha = WenwenTokens.Alpha.cardShadow),
            )
            .clip(WenwenTokens.Radius.cardLarge)
            // 卡面照基准图：亮色纯白靠阴影分层，暗色用暖黑表面托住照片
            .background(
                if (colors == WenwenTokens.darkColors) {
                    colors.surface
                } else {
                    colors.pageBackground
                },
            )
            .border(
                1.dp,
                colors.iconBackground.copy(alpha = WenwenTokens.Alpha.cardBorder),
                WenwenTokens.Radius.cardLarge,
            )
            .padding(
                start = WenwenTokens.Spacing.looseGap,
                end = WenwenTokens.Spacing.looseGap,
                top = WenwenTokens.Spacing.looseGap,
                bottom = WenwenTokens.Spacing.cardGap,
            ),
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.tinyGap),
    ) {
        ShuffleHeroPhoto(
            outfit = outfit,
            isDemo = isDemo,
            embeddedInToday = embeddedInToday,
            photoFileFor = photoFileFor,
            photoHashForItem = photoHashForItem,
            liked = liked,
            reduceMotion = reduceMotion,
            onLikeClick = onLikeClick,
        )
        ShuffleItemStrip(
            items = outfit.items,
            isDemo = isDemo,
            photoFileFor = photoFileFor,
            photoHashForItem = photoHashForItem,
            selectedSlot = selectedSlot,
            lockedSlots = lockedSlots,
            onItemClick = onItemClick,
        )
    }
}

@Composable
private fun ShuffleHeroPhoto(
    outfit: TodayOutfit,
    isDemo: Boolean,
    embeddedInToday: Boolean = false,
    photoFileFor: (String) -> java.io.File? = { null },
    photoHashForItem: (String) -> String? = { null },
    liked: Boolean,
    reduceMotion: Boolean = false,
    onLikeClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    // 演示素材只对应第一套的五件单品组合，锁定换件后不再冒充整套效果
    val demoHero = if (isDemo && outfit.items == demoShuffleOutfits.first().items) {
        R.drawable.demo_shuffle_hero
    } else {
        null
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(
                if (embeddedInToday) {
                    WenwenTokens.Shuffle.heroAspectRoot
                } else {
                    WenwenTokens.Shuffle.heroAspect
                },
            )
            .clip(WenwenTokens.Radius.cardLarge)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        colors.productCardBackground,
                        colors.productCardBackground,
                        colors.iconBackground,
                    ),
                ),
            )
            .semantics {
                contentDescription = when {
                    demoHero != null ->
                        "AI 试穿效果演示图，共 ${outfit.items.size} 件单品"
                    isDemo -> "演示单品拼图，共 ${outfit.items.size} 件单品"
                    // 生产没有生成试穿图时只说搭配预览，不冒充 AI 试穿
                    else -> "本套单品照片拼图，共 ${outfit.items.size} 件单品"
                }
            },
    ) {
        if (demoHero != null) {
            // 照片不随暗色模式变暗，亮暗共用同一张演示图
            Image(
                painter = painterResource(demoHero),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            ShuffleRealPhotoCollage(
                items = outfit.items,
                isDemo = isDemo,
                photoFileFor = photoFileFor,
                photoHashForItem = photoHashForItem,
            )
        }
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(WenwenTokens.Spacing.badgeGap)
                .clip(WenwenTokens.Radius.capsule)
                .background(colors.surface.copy(alpha = WenwenTokens.Alpha.heroBadgeBackground))
                .padding(
                        horizontal = WenwenTokens.Spacing.badgeGap,
                        vertical = WenwenTokens.Spacing.microGap,
                    ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.microGap),
        ) {
            Icon(
                painterResource(R.drawable.ic_ai_sparkle),
                contentDescription = null,
                tint = Color.Unspecified,
                modifier = Modifier.size(WenwenTokens.Shuffle.heroBadgeIconSize),
            )
            Text(
                if (isDemo) "AI 试穿效果" else "本套单品",
                style = WenwenTokens.Typography.labelLine,
                color = colors.textPrimary,
                maxLines = 1,
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(
                        x = WenwenTokens.Shuffle.likeButtonOffsetX,
                        y = WenwenTokens.Shuffle.likeButtonOffsetY,
                    )
                .size(WenwenTokens.Size.touchLarge)
                .clickable { onLikeClick() }
                .semantics {
                    role = Role.Button
                    selected = liked
                    contentDescription = if (liked) {
                        "已喜欢，点按取消喜欢"
                    } else {
                        "喜欢这套搭配"
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            // 收藏圆形托底对齐设计图，亮色白托、暗色深托
            val likeScale = rememberExpressivePulseScale(
                active = liked,
                peak = WenwenTokens.Motion.expressivePeakIcon,
                reduceMotion = reduceMotion,
                pulseOnActivateOnly = true,
            )
            Box(
                modifier = Modifier
                    .size(WenwenTokens.Shuffle.likeCircleSize)
                    .graphicsLayer {
                        scaleX = likeScale
                        scaleY = likeScale
                    }
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.surface.copy(alpha = WenwenTokens.Alpha.shuffleLikeButtonBackground))
                    .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_like_filled),
                    contentDescription = null,
                    tint = colors.accentPink,
                    modifier = Modifier.size(WenwenTokens.Size.iconSmall),
                )
            }
        }
    }
}

/**
 * 演示单品图映射。只认演示数据里的五件单品名，
 * 同名单品在后续演示套里出现时显示同一张图，保持单品身份一致。
 * 非演示模式不显示，避免真数据同名衣服误用演示照片。
 */
private fun demoItemImage(itemName: String): Int? = when (itemName) {
    "奶油开衫" -> R.drawable.demo_shuffle_item_cardigan
    "白衬衫" -> R.drawable.demo_shuffle_item_shirt
    "百褶长裙" -> R.drawable.demo_shuffle_item_skirt
    "乐福鞋" -> R.drawable.demo_shuffle_item_loafers
    "托特包" -> R.drawable.demo_shuffle_item_tote
    else -> null
}

/**
 * 洗牌 hero 真实拼图（Issue #307）：按实际件数拼真实单品照片，
 * 口径与今日页拼图一致，1 件全幅、2 件并排、3 件左大右二、
 * 4 件四宫格、5 件左大右四，不留空格冒充缺件。
 * 缺图走单品图示占位；演示态用演示单品图并保持演示标注。
 */
@Composable
private fun ShuffleRealPhotoCollage(
    items: List<TodayItem>,
    isDemo: Boolean,
    photoFileFor: (String) -> java.io.File?,
    photoHashForItem: (String) -> String?,
) {
    @Composable
    fun cell(index: Int, modifier: Modifier) {
        Box(modifier = modifier.clip(WenwenTokens.Radius.smallSurface)) {
            ShuffleCollageCell(items.getOrNull(index), isDemo, photoFileFor, photoHashForItem)
        }
    }
    when (items.size) {
        0, 1 -> Box(Modifier.fillMaxSize().padding(WenwenTokens.Spacing.compactGap)) {
            cell(0, Modifier.fillMaxSize())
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

/** 拼图单格：真实照片优先，演示图只在演示态用，缺图单品图示占位。 */
@Composable
private fun ShuffleCollageCell(
    item: TodayItem?,
    isDemo: Boolean,
    photoFileFor: (String) -> java.io.File?,
    photoHashForItem: (String) -> String?,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        colors.productCardBackground,
                        colors.iconBackground,
                    ),
                ),
            ),
    ) {
        if (item == null) return@Box
        val photoBitmap = rememberItemPhoto(
            photoHashForItem(item.id) ?: item.photoHash,
            photoFileFor,
        )
        val demoImage = if (isDemo) demoItemImage(item.name) else null
        when {
            photoBitmap != null -> Image(
                bitmap = photoBitmap,
                contentDescription = "${item.name}的照片",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            demoImage != null -> Image(
                painter = painterResource(demoImage),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            else -> Canvas(modifier = Modifier.fillMaxSize()) {
                drawOval(
                    WenwenTokens.lightColors.textPrimary.copy(alpha = WenwenTokens.Alpha.garmentShadow),
                    topLeft = Offset(size.width * 0.22f, size.height * 0.86f),
                    size = Size(size.width * 0.56f, size.height * 0.07f),
                )
                drawGarment(item.kind, garmentColor(item.colorTier).copy(alpha = WenwenTokens.Alpha.garmentIllustration))
            }
        }
    }
}

@Composable
private fun ShuffleItemStrip(
    items: List<TodayItem>,
    isDemo: Boolean,
    photoFileFor: (String) -> java.io.File? = { null },
    photoHashForItem: (String) -> String? = { null },
    selectedSlot: Int,
    lockedSlots: Set<Int>,
    onItemClick: (Int) -> Unit,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.inlineGap),
    ) {
        items.forEachIndexed { slot, item ->
            val locked = slot in lockedSlots
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onItemClick(slot) }
                    .semantics {
                        role = Role.Button
                        selected = slot == selectedSlot
                        contentDescription = buildString {
                            append("${item.name}，${item.detail}")
                            if (locked) append("，已锁定")
                            if (slot == selectedSlot) append("，已选中")
                        }
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(WenwenTokens.Shuffle.itemTextGap),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(WenwenTokens.Shuffle.itemThumbHeight)
                        .shadow(
                            elevation = WenwenTokens.Shuffle.itemShadowElevation,
                            shape = WenwenTokens.Radius.smallSurface,
                            ambientColor = colors.accentCamel.copy(alpha = WenwenTokens.Alpha.itemShadow),
                            spotColor = colors.accentCamel.copy(alpha = WenwenTokens.Alpha.itemShadow),
                        )
                        .clip(WenwenTokens.Radius.smallSurface)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    colors.productCardBackground,
                                    colors.iconBackground,
                                ),
                            ),
                        )
                        // 设计图单品无选中边框，选中靠名称加粗和读屏状态
                ) {
                    // 真实照片优先，演示图只在显式演示态用，缺图走图示占位
                    val photoBitmap = rememberItemPhoto(photoHashForItem(item.id), photoFileFor)
                    val demoImage = if (isDemo) demoItemImage(item.name) else null
                    if (photoBitmap != null) {
                        Image(
                            bitmap = photoBitmap,
                            contentDescription = "${item.name}的照片",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else if (demoImage != null) {
                        // 演示商品图浅灰底，暗色下不压暗，和设计图一致
                        Image(
                            painter = painterResource(demoImage),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            // 单品下方柔和投影，图卡不再是平贴色块
                            drawOval(
                                WenwenTokens.lightColors.textPrimary.copy(alpha = WenwenTokens.Alpha.garmentShadow),
                                topLeft = Offset(size.width * 0.22f, size.height * 0.86f),
                                size = Size(size.width * 0.56f, size.height * 0.07f),
                            )
                            drawGarment(
                                item.kind,
                                garmentColor(item.colorTier).copy(alpha = WenwenTokens.Alpha.garmentIllustration),
                            )
                        }
                    }
                    if (locked) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(WenwenTokens.Spacing.tinyGap)
                                .size(WenwenTokens.Shuffle.lockBadgeSize)
                                .clip(WenwenTokens.Radius.capsule)
                                .background(colors.primaryButton),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_lock),
                                contentDescription = null,
                                tint = colors.onPrimaryButton,
                                modifier = Modifier.size(WenwenTokens.Shuffle.lockBadgeIconSize),
                            )
                        }
                    }
                }
                Text(
                    item.name,
                    // 设计图单品名字形高约 8.5，取 11 档，行高 14
                    style = WenwenTokens.Typography.labelLine.copy(
                        fontWeight = if (slot == selectedSlot) {
                            FontWeight.SemiBold
                        } else {
                            FontWeight.Normal
                        },
                    ).scaledContent(LocalContentFontScale.current),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Text(
                    if (locked) "已锁定" else item.detail,
                    style = WenwenTokens.Typography.labelCompact.scaledContent(LocalContentFontScale.current),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * 操作圆钮。视觉直径按设计图量测：跳过和锁定 42、喜欢 48，
 * 图标 22。跳过和锁定的可点区用透明外框补到 48，
 * 三个圆底边对齐，标签在同一行高上，和设计图一致。
 */
@Composable
private fun ShuffleActionButton(
    icon: @Composable (Color) -> Unit,
    label: String,
    description: String,
    diameter: Dp,
    container: Color,
    content: Color,
    onClick: () -> Unit,
    bordered: Boolean = false,
    selected: Boolean = false,
) {
    val colors = LocalWenwenColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Shuffle.actionLabelGap),
    ) {
        Box(
            modifier = Modifier.height(WenwenTokens.Size.touchLarge),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier = Modifier
                    .size(WenwenTokens.Size.touchLarge)
                    .clickable { onClick() }
                    .semantics {
                        role = Role.Button
                        this.selected = selected
                        contentDescription = description
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(diameter)
                        .clip(WenwenTokens.Radius.capsule)
                        .background(container)
                        .then(
                            if (bordered) {
                                Modifier.border(
                                    1.dp,
                                    colors.iconBackground,
                                    WenwenTokens.Radius.capsule,
                                )
                            } else {
                                Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    icon(content)
                }
            }
        }
        Text(
            label,
            // 设计图标签字形高约 9，取 11 档，行高 14
            style = WenwenTokens.Typography.labelLine.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = colors.textPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun ShuffleLoadingCard() {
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
        CircularProgressIndicator(
            color = colors.textPrimary,
            modifier = Modifier.size(WenwenTokens.Size.iconGrid),
        )
        Text(
            "正在洗牌…",
            style = WenwenTokens.Typography.titleSmall,
            color = colors.textPrimary,
        )
        Text(
            "下一张已经在准备了，马上就好。",
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun ShuffleEmptyCard(
    availableCount: Int,
    onImportClick: () -> Unit,
    onWardrobeClick: () -> Unit,
) {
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
            "衣服还不够凑一套",
            style = WenwenTokens.Typography.titleSmall,
            color = colors.textPrimary,
        )
        Text(
            "现在有 $availableCount 件，还凑不齐一套：需要上装加下装，" +
                "或者一件连衣裙。先录几件常穿的，就能开始洗牌。",
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
        )
        WenwenPrimaryButton(text = "去录入衣服", onClick = onImportClick)
        WenwenSecondaryButton(text = "去衣橱看看", onClick = onWardrobeClick)
    }
}

@Composable
private fun ShuffleErrorCard(
    message: String,
    onRetryClick: () -> Unit,
    onWardrobeClick: () -> Unit,
) {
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
            "洗牌没读出来",
            style = WenwenTokens.Typography.titleSmall,
            color = colors.textPrimary,
        )
        Text(
            message,
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
        )
        WenwenPrimaryButton(text = "重新读取", onClick = onRetryClick)
        WenwenSecondaryButton(text = "去衣橱看看", onClick = onWardrobeClick)
    }
}

@Composable
private fun ShuffleFinishedCard(
    likedCount: Int,
    skippedCount: Int,
    onRestart: () -> Unit,
    onLikesClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(WenwenTokens.Radius.cardLarge)
            .background(colors.surface)
            .padding(WenwenTokens.Spacing.pageMargin),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        Box(
            modifier = Modifier
                .size(WenwenTokens.Shuffle.finishedIconHolderSize)
                .clip(WenwenTokens.Radius.capsule)
                .background(colors.iconBackground),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.ic_ai_sparkle),
                contentDescription = null,
                tint = Color.Unspecified,
                modifier = Modifier.size(WenwenTokens.Shuffle.finishedIconSize),
            )
        }
        Text(
            "这一轮看完了",
            style = WenwenTokens.Typography.titleSmall,
            color = colors.textPrimary,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Text(
            if (likedCount > 0) {
                "喜欢了 $likedCount 套，跳过了 $skippedCount 套。喜欢的都存好了。"
            } else {
                "跳过了 $skippedCount 套。可以锁定一件再洗，组合会不一样。"
            },
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        WenwenPrimaryButton(text = "重新洗牌", onClick = onRestart)
        WenwenSecondaryButton(text = "看看喜欢的", onClick = onLikesClick)
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun ShuffleLightPreview() {
    WenwenWardrobeTheme(darkTheme = false) {
        ShuffleScreen(
            onBack = {},
            onNavigate = {},
            initialState = ShuffleUiState.Content(demoShuffleOutfits),
            isDemo = true,
        )
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun ShuffleDarkPreview() {
    WenwenWardrobeTheme(darkTheme = true) {
        ShuffleScreen(
            onBack = {},
            onNavigate = {},
            initialState = ShuffleUiState.Content(demoShuffleOutfits),
            isDemo = true,
        )
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun ShuffleFinishedPreview() {
    WenwenWardrobeTheme(darkTheme = false) {
        ShuffleScreen(
            onBack = {},
            onNavigate = {},
            initialState = ShuffleUiState.Content(demoShuffleOutfits),
            isDemo = true,
            initialFinished = true,
        )
    }
}
