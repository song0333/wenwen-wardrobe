package com.wenwen.wardrobe.ui.shuffle

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** 抬起或取消判定（与扇形 #534 同口径，foundation 内部扩展不可见）。 */
private fun PointerInputChange.changedToUpOrCanceled(): Boolean =
    !pressed && previousPressed

/**
 * 05 洗牌页。真人卡含卡内下方单品条，底部玻璃浮岛三按钮
 * （跳过/喜欢 52 圆钮加试穿 170x64 主色胶囊，Issue #536
 * 用户定版 C1+C3）：单品条点击选中、长按 520ms 一步锁定或
 * 解锁，200ms 起环形进度，横移超 8dp 取消转卡片横滑；
 * 状态反馈走浮岛上方短暂浮层，错误反馈停留更久不丢。
 * 设计图无底栏，浮岛首屏全露，不被底栏遮挡。
 * 左滑跳过、右滑喜欢，跟手旋转不超 5 度，位移 72dp 或轻扫
 * （1000dp/s 加最小位移 24dp）确认，与今日同手感（Issue #386），
 * 强反向松手回弹，下一张在下方预加载露出。
 * 锁定单品在后续洗牌里静止保槽位，其余继续换。生产牌组只含 Room 真实单品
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
    /** 宿主上提的洗牌会话：切页再回来牌组、锁定、喜欢不重置。 */
    initialController: ShuffleController? = null,
    /** 状态浮层初值：截图固定浮层态，生产为空走真实反馈。 */
    initialNotice: String? = null,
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
     * 四宫格拼图、卡内单品条与玻璃浮岛（Issue #536），底栏由
     * 宿主 WenwenShell 叠加不动。根页无返回箭头，标题今日穿搭
     * 加真实日期与查看天气入口，hero 收窄让浮岛首屏全露不被
     * 底栏压。二级洗牌路由同浮岛同长按锁定。
     */
    embeddedInToday: Boolean = false,
    /** 今日根页日期行覆盖：截图固定，生产为空走真实日期。 */
    dateLine: String? = null,
    /** 查看天气跳转；为空走本地天气应用，返回 false 时明说没找到。 */
    onOpenWeather: (() -> Boolean)? = null,
    /** 试穿带当前套（Issue #521/#536 浮岛主胶囊）：为空浮岛只剩跳过/喜欢。 */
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
            // 纵向预算 361x800：今日根页一级头64+间距8+主卡约489
            // （hero 宽309/0.85 约363）+间距16+浮岛80，内容底约657，
            // 底栏顶边724，浮岛首屏全露不被压（Issue #521/#536）。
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
                initialNotice = initialNotice,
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
    initialNotice: String? = null,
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
            // 活跃会话不覆盖。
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
    val viewModel = remember(initialFinished) {
        ShuffleViewModel().also { it.notice = initialNotice }
    }
    // 浮岛爱心跳触发计数（Issue #536）：点喜欢即跳，不等落库。
    var heartJumpSeq by remember(initialFinished) { mutableIntStateOf(0) }
    // 状态浮层短暂停留后自动消失（Issue #536）：错误停留更久，
    // 序号守卫防旧定时误删新提示；截图初值序号为 0 不自动清。
    LaunchedEffect(viewModel.noticeSeq) {
        val seq = viewModel.noticeSeq
        if (seq > 0 && viewModel.notice != null) {
            delay(
                if (viewModel.noticeIsError) {
                    WenwenTokens.Motion.shuffleNoticeErrorMs.toLong()
                } else {
                    WenwenTokens.Motion.shuffleNoticeMs.toLong()
                },
            )
            viewModel.clearNotice(seq)
        }
    }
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
    // 每次会话变更后回写快照；外部改动也同步一次。
    LaunchedEffect(viewModel.version, controller) {
        savedState = controller.snapshot()
    }

    fun applyDecision(decision: SwipeDecision) {
        when (decision) {
            SwipeDecision.SKIP -> {
                onPreference(controller.current, false)
                controller.skip()
                viewModel.showNotice(shuffleSkipNotice(controller.showLockHint))
                viewModel.bumpVersion()
            }
            SwipeDecision.LIKE -> {
                val persist = onToggleLikeOutfit
                if (persist == null) {
                    // 显式演示会话内存喜欢，不报落库成功
                    onPreference(controller.current, true)
                    controller.like()
                    viewModel.showNotice("演示喜欢已记下，共 ${controller.likedOutfits.size} 套。")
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
                            viewModel.showNotice("已存到喜欢，共 ${controller.likedOutfits.size} 套。")
                        } else {
                            viewModel.showNotice("喜欢没存上，这套还在，可以再试一次。", isError = true)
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
                viewModel.showNotice(null)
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
                    onItemLongPress = { slot ->
                        // 落库期间不改锁定，等写入结果（与原锁定钮同口径）
                        if (!viewModel.likeBusy && !viewModel.animating) {
                            val item = controller.current.items[slot]
                            val locked = controller.toggleLockSlot(slot)
                            viewModel.showNotice(
                                shuffleLockNotice(locked, item.name),
                            )
                            viewModel.bumpVersion()
                            locked
                        } else {
                            null
                        }
                    },
                    liked = controller.currentLiked,
                    reduceMotion = reducedMotion,
                    onLikeClick = {
                        val persist = onToggleLikeOutfit
                        val target = !controller.currentLiked
                        if (persist == null) {
                            val saved = controller.toggleSaveCurrent()
                            viewModel.showNotice(
                                if (saved) {
                                    "演示喜欢已记下，共 ${controller.likedOutfits.size} 套。"
                                } else {
                                    "已从演示喜欢里拿掉这一套。"
                                },
                            )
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
                                    viewModel.showNotice(
                                        if (saved) {
                                            "已存到喜欢，共 ${controller.likedOutfits.size} 套。"
                                        } else {
                                            "已从喜欢里拿掉这一套。"
                                        },
                                    )
                                } else {
                                    viewModel.showNotice(
                                        if (target) {
                                            "喜欢没存上，这套还在，可以再试一次。"
                                        } else {
                                            "撤销没成功，这套还喜欢着，可以再试一次。"
                                        },
                                        isError = true,
                                    )
                                }
                                viewModel.bumpVersion()
                            }
                        }
                    },
                )
            }
        }
        // 玻璃浮岛三按钮加状态浮层（Issue #536 C1+C3）：删锁定
        // 圆钮与左右滑小字不补提示，锁定改单品条长按，状态
        // 反馈挪浮岛上方短暂浮层，错误反馈停留更久不丢。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(
                    WenwenTokens.Shuffle.islandTryOnHeight +
                        WenwenTokens.Shuffle.islandPaddingV * 2 +
                        WenwenTokens.Shuffle.noticeBottomGap +
                        WenwenTokens.Shuffle.noticeHeight,
                ),
        ) {
            ShuffleGlassIsland(
                modifier = Modifier.align(Alignment.BottomCenter),
                showTryOn = onOpenTryOn != null,
                heartJumpSeq = heartJumpSeq,
                reduceMotion = reducedMotion,
                onSkip = { advance(SwipeDecision.SKIP) },
                onLike = {
                    heartJumpSeq++
                    advance(SwipeDecision.LIKE)
                },
                onTryOn = { onOpenTryOn?.invoke(controller.current) },
            )
            androidx.compose.animation.AnimatedVisibility(
                visible = viewModel.notice != null,
                enter = fadeIn(
                    WenwenMotion.noticeFadeSpec(
                        WenwenMotion.standardScheme(),
                        reducedMotion,
                    ),
                ),
                exit = fadeOut(
                    WenwenMotion.noticeFadeSpec(
                        WenwenMotion.standardScheme(),
                        reducedMotion,
                    ),
                ),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Box(
                    modifier = Modifier
                        .shadow(
                            elevation = WenwenTokens.Shuffle.islandShadowElevation,
                            shape = WenwenTokens.Radius.capsule,
                            ambientColor = colors.accentCamel.copy(
                                alpha = WenwenTokens.Alpha.cardShadow,
                            ),
                            spotColor = colors.accentCamel.copy(
                                alpha = WenwenTokens.Alpha.cardShadow,
                            ),
                        )
                        .clip(WenwenTokens.Radius.capsule)
                        .background(colors.primaryButton)
                        .padding(
                            horizontal = WenwenTokens.Shuffle.noticePaddingH,
                            vertical = WenwenTokens.Shuffle.noticePaddingV,
                        )
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        viewModel.notice.orEmpty(),
                        style = WenwenTokens.Typography.labelLine,
                        color = colors.onPrimaryButton,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * 玻璃浮岛（Issue #536 C1）：近不透明材质加描边，不上
 * Backdrop 模糊；跳过/喜欢 52 玻璃圆钮，中间试穿 170x64
 * 主色胶囊，一个主按钮。微动效只 transform（C3）：圆钮
 * 按压缩 0.96、胶囊按压缩 0.98、弹簧回弹、爱心跳 220ms；
 * reduce-motion 直切不播。无试穿入口时岛只剩两圆钮居中。
 */
@Composable
private fun ShuffleGlassIsland(
    modifier: Modifier = Modifier,
    showTryOn: Boolean,
    heartJumpSeq: Int,
    reduceMotion: Boolean,
    onSkip: () -> Unit,
    onLike: () -> Unit,
    onTryOn: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = modifier
            .shadow(
                elevation = WenwenTokens.Shuffle.islandShadowElevation,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(
                    WenwenTokens.Shuffle.islandCornerRadius,
                ),
                ambientColor = colors.accentCamel.copy(
                    alpha = WenwenTokens.Alpha.cardShadow,
                ),
                spotColor = colors.accentCamel.copy(
                    alpha = WenwenTokens.Alpha.cardShadow,
                ),
            )
            .clip(
                androidx.compose.foundation.shape.RoundedCornerShape(
                    WenwenTokens.Shuffle.islandCornerRadius,
                ),
            )
            .background(
                colors.surface.copy(
                    alpha = WenwenTokens.Alpha.shuffleIslandBackground,
                ),
            )
            .border(
                1.dp,
                colors.iconBackground,
                androidx.compose.foundation.shape.RoundedCornerShape(
                    WenwenTokens.Shuffle.islandCornerRadius,
                ),
            )
            .padding(
                horizontal = WenwenTokens.Shuffle.islandPaddingH,
                vertical = WenwenTokens.Shuffle.islandPaddingV,
            ),
        horizontalArrangement = Arrangement.spacedBy(
            WenwenTokens.Shuffle.islandGap,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShuffleIslandCircleButton(
            description = "跳过这套",
            container = colors.surface.copy(
                alpha = WenwenTokens.Alpha.shuffleIslandBackground,
            ),
            reduceMotion = reduceMotion,
            onClick = onSkip,
        ) {
            Icon(
                painterResource(R.drawable.ic_skip),
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(WenwenTokens.Shuffle.actionIconSize),
            )
        }
        if (showTryOn) {
            ShuffleIslandTryOnCapsule(
                reduceMotion = reduceMotion,
                onClick = onTryOn,
            )
        }
        ShuffleIslandCircleButton(
            description = "喜欢这套搭配，存下来并看下一套",
            container = colors.surface.copy(
                alpha = WenwenTokens.Alpha.shuffleIslandBackground,
            ),
            reduceMotion = reduceMotion,
            onClick = onLike,
        ) {
            val heartScale = remember { Animatable(1f) }
            LaunchedEffect(heartJumpSeq) {
                if (heartJumpSeq > 0 && !reduceMotion) {
                    heartScale.snapTo(1f)
                    heartScale.animateTo(
                        targetValue = 1f,
                        animationSpec = WenwenMotion.shuffleHeartJumpSpec(),
                    )
                }
            }
            Icon(
                painterResource(R.drawable.ic_like_filled),
                contentDescription = null,
                tint = colors.accentPink,
                modifier = Modifier
                    .size(WenwenTokens.Shuffle.actionIconSize)
                    .graphicsLayer {
                        scaleX = heartScale.value
                        scaleY = heartScale.value
                    },
            )
        }
    }
}

@Composable
private fun ShuffleIslandCircleButton(
    description: String,
    container: Color,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    val colors = LocalWenwenColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) {
            WenwenTokens.Motion.shufflePressScaleCircle
        } else {
            1f
        },
        animationSpec = WenwenMotion.shufflePressSpec(reduceMotion),
        label = "shuffleIslandCirclePress",
    )
    Box(
        modifier = Modifier
            .size(WenwenTokens.Shuffle.islandButtonSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(WenwenTokens.Radius.capsule)
            .background(container)
            .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule)
            .clickable(interactionSource = interaction, indication = null) {
                onClick()
            }
            .semantics {
                role = Role.Button
                contentDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        icon()
    }
}

@Composable
private fun ShuffleIslandTryOnCapsule(
    reduceMotion: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) {
            WenwenTokens.Motion.shufflePressScaleCapsule
        } else {
            1f
        },
        animationSpec = WenwenMotion.shufflePressSpec(reduceMotion),
        label = "shuffleIslandTryOnPress",
    )
    Box(
        modifier = Modifier
            .size(
                width = WenwenTokens.Shuffle.islandTryOnWidth,
                height = WenwenTokens.Shuffle.islandTryOnHeight,
            )
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(WenwenTokens.Radius.capsule)
            .background(colors.primaryButton)
            .clickable(interactionSource = interaction, indication = null) {
                onClick()
            }
            .semantics {
                role = Role.Button
                contentDescription = "试穿这套，带当前搭配进试穿"
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "试穿这套",
            style = WenwenTokens.Typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
            ),
            color = colors.onPrimaryButton,
            maxLines = 1,
        )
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
    onItemLongPress: (Int) -> Boolean?,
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
            onItemLongPress = onItemLongPress,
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

/**
 * 单品条（Issue #536）：点击选中（主色描边加名称加粗），
 * 长按 520ms 一步锁定/解锁，200ms 起环形进度压图居中，
 * 横移超 8dp 取消转卡片横滑、竖移超 8dp 取消转页面竖滑，
 * 提前松手取消；触发震动锁定重（LongPress）、解锁轻
 * （TextHandleMove）。锁角标常驻只显示不可点，与选中描边
 * 分工可同时存在。手势旁观等待不消费事件（与扇形 #534
 * 同模式），触发后消费移动与抬起防卡片横滑和误点选中。
 */
@Composable
private fun ShuffleItemStrip(
    items: List<TodayItem>,
    isDemo: Boolean,
    photoFileFor: (String) -> java.io.File? = { null },
    photoHashForItem: (String) -> String? = { null },
    selectedSlot: Int,
    lockedSlots: Set<Int>,
    onItemClick: (Int) -> Unit,
    onItemLongPress: (Int) -> Boolean?,
) {
    val colors = LocalWenwenColors.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    // 正在长按的槽位与环形进度；-1 表示无长按进行中。
    var pressSlot by remember { mutableIntStateOf(-1) }
    var ringProgress by remember { mutableStateOf(0f) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.inlineGap),
    ) {
        items.forEachIndexed { slot, item ->
            val locked = slot in lockedSlots
            Column(
                modifier = Modifier
                    .weight(1f)
                    .pointerInput(slot, item.id) {
                        awaitPointerEventScope {
                            while (true) {
                                val down = awaitFirstDown(
                                    pass = PointerEventPass.Initial,
                                    requireUnconsumed = false,
                                )
                                val downPosition = down.position
                                var aborted = false
                                pressSlot = slot
                                ringProgress = 0f
                                val ringTicker = scope.launch {
                                    var waitedMs = 0L
                                    while (waitedMs <
                                        WenwenTokens.Motion.shuffleLongPressMs
                                    ) {
                                        delay(16)
                                        waitedMs += 16
                                        ringProgress = shuffleRingProgress(
                                            elapsedMs = waitedMs,
                                            longPressMs = WenwenTokens.Motion
                                                .shuffleLongPressMs.toLong(),
                                            ringDelayMs = WenwenTokens.Motion
                                                .shuffleRingDelayMs.toLong(),
                                        )
                                    }
                                }
                                val waited = withTimeoutOrNull(
                                    WenwenTokens.Motion.shuffleLongPressMs
                                        .toLong(),
                                ) {
                                    while (true) {
                                        val event = awaitPointerEvent(
                                            PointerEventPass.Initial,
                                        )
                                        val change = event.changes
                                            .firstOrNull { it.id == down.id }
                                            ?: continue
                                        val delta = change.position -
                                            downPosition
                                        val state = shuffleLongPressState(
                                            elapsedMs = change.uptimeMillis -
                                                down.uptimeMillis,
                                            deltaXDp = with(density) {
                                                delta.x.toDp().value
                                            },
                                            deltaYDp = with(density) {
                                                delta.y.toDp().value
                                            },
                                            released = change
                                                .changedToUpOrCanceled(),
                                            longPressMs = WenwenTokens.Motion
                                                .shuffleLongPressMs.toLong(),
                                            ringDelayMs = WenwenTokens.Motion
                                                .shuffleRingDelayMs.toLong(),
                                            cancelDistanceDp = WenwenTokens
                                                .Shuffle.longPressCancelDistance
                                                .value,
                                        )
                                        if (state ==
                                            ShuffleLongPressState.CANCELLED
                                        ) {
                                            aborted = true
                                            break
                                        }
                                    }
                                    true
                                }
                                ringTicker.cancel()
                                if (pressSlot == slot) {
                                    pressSlot = -1
                                    ringProgress = 0f
                                }
                                if (aborted || waited != null) continue
                                // 长按触发：一步切换锁定，震动锁定重
                                // 解锁轻；随后消费移动与抬起，卡片
                                // 不横滑、松手不误触发点击选中。
                                val nowLocked = onItemLongPress(slot)
                                if (nowLocked != null) {
                                    haptic.performHapticFeedback(
                                        if (nowLocked) {
                                            HapticFeedbackType.LongPress
                                        } else {
                                            HapticFeedbackType.TextHandleMove
                                        },
                                    )
                                }
                                var finished = false
                                while (!finished) {
                                    val event = awaitPointerEvent(
                                        PointerEventPass.Initial,
                                    )
                                    val change = event.changes
                                        .firstOrNull { it.id == down.id }
                                        ?: continue
                                    if (change.positionChange() !=
                                        Offset.Zero ||
                                        change.changedToUpOrCanceled()
                                    ) {
                                        change.consume()
                                    }
                                    if (change.changedToUpOrCanceled()) {
                                        finished = true
                                    }
                                }
                            }
                        }
                    }
                    .clickable { onItemClick(slot) }
                    .semantics {
                        role = Role.Button
                        selected = slot == selectedSlot
                        contentDescription = buildString {
                            append("${item.name}，${item.detail}")
                            if (locked) append("，已锁定")
                            if (slot == selectedSlot) append("，已选中")
                            append(
                                if (locked) {
                                    "，长按取消锁定"
                                } else {
                                    "，长按锁定"
                                },
                            )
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
                        .then(
                            if (slot == selectedSlot) {
                                Modifier.border(
                                    WenwenTokens.Shuffle.selectedBorderWidth,
                                    colors.accentPink,
                                    WenwenTokens.Radius.smallSurface,
                                )
                            } else {
                                Modifier
                            },
                        ),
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
                    if (pressSlot == slot && ringProgress > 0f) {
                        ShufflePressRing(
                            progress = ringProgress,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                }
                Text(
                    item.name,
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
                    item.detail,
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

/** 长按环形进度（Issue #536）：200ms 起环，520ms 走满触发。 */
@Composable
private fun ShufflePressRing(progress: Float, modifier: Modifier = Modifier) {
    val colors = LocalWenwenColors.current
    val strokePx = with(LocalDensity.current) {
        WenwenTokens.Shuffle.pressRingStroke.toPx()
    }
    Canvas(
        modifier = modifier
            .size(WenwenTokens.Shuffle.pressRingSize)
            .semantics { contentDescription = "长按锁定进度" },
    ) {
        val inset = strokePx / 2f
        drawArc(
            color = colors.iconBackground,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(size.width - strokePx, size.height - strokePx),
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
        drawArc(
            color = colors.accentPink,
            startAngle = -90f,
            sweepAngle = 360f * progress.coerceIn(0f, 1f),
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(size.width - strokePx, size.height - strokePx),
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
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
