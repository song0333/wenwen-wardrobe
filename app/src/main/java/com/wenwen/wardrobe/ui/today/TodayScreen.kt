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
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.semantics.selected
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
 * 今日穿搭标题和天气小字、右上换一套胶囊、真人试穿大图、
 * 本套搭配五件横条、就穿这套黑按钮、收藏入口，
 * 首屏全露、不被底栏遮挡。演示套大图和单品图是设计包演示素材
 * 并明示演示；真实套显示五件真实照片拼图，缺图占位不冒充
 * （Issue #169）。
 * 四种状态互斥：加载、空、失败、有内容，天气失败只显示日期。
 * 昨天穿什么在收藏入口下方，滚动可见。
 */
@Composable
fun TodayScreen(
    onNavigate: (WenwenRoute) -> Unit,
    /** 点单品进详情，带单品 id（Issue #126 线 A）。 */
    onOpenItem: (String) -> Unit = { onNavigate(WenwenRoute.ItemDetail) },
    modifier: Modifier = Modifier,
    initialState: TodayUiState = TodayUiState.Loading,
    dateLine: String = "12月17日 星期四",
    weatherAvailable: Boolean = true,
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
    val weatherLine = when (val state = uiState) {
        is TodayUiState.Content -> state.outfits.firstOrNull()?.weatherLine
        is TodayUiState.Error -> state.retainedOutfit?.weatherLine
        else -> null
    }
    val subtitle = todaySubtitle(if (weatherAvailable) weatherLine else null, dateLine)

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
                TodayHeader(subtitle = subtitle, swapEnabled = false, onSwapClick = null)
                Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                TodayLoadingCard()
            }
            is TodayUiState.Empty -> {
                TodayHeader(subtitle = subtitle, swapEnabled = false, onSwapClick = null)
                Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                TodayEmptyGuide(
                    state = state,
                    onImportClick = { onNavigate(WenwenRoute.Import) },
                )
            }
            is TodayUiState.Error -> {
                TodayHeader(subtitle = subtitle, swapEnabled = false, onSwapClick = null)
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
                    )
                }
            }
            is TodayUiState.Content -> TodayOutfitSection(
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
            )
        }
    }
}

/** 标题行：今日穿搭加天气小字，右上换一套胶囊。无内容状态胶囊停用。 */
@Composable
private fun TodayHeader(
    subtitle: String,
    swapEnabled: Boolean,
    onSwapClick: (() -> Unit)?,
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
            Row(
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
) {
    val colors = LocalWenwenColors.current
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
    val scope = rememberCoroutineScope()
    @Suppress("UNUSED_EXPRESSION")
    version
    val outfit = controller.current
    val swapEnabled = controller.canSwap && !swapping
    // 左右滑收集喜好（Issue #137）：记录成功才回调宿主持久化，
    // 已确认或刷完不重复记录。换一套按钮与左滑同义。
    val recordSwipe: (Boolean) -> Unit = { liked ->
        controller.swipePreference(liked)?.let { swiped ->
            onPreference(swiped, liked)
            persistSavedState()
        }
        version++
    }
    val onSwap: () -> Unit = {
        if (swapEnabled) {
            swapping = true
            scope.launch {
                delay(WenwenTokens.Motion.durationSwap.toLong())
                recordSwipe(false)
                swapping = false
                version++
            }
        }
    }

    Column {
        if (showHeader) {
            TodayHeader(subtitle = subtitle, swapEnabled = swapEnabled, onSwapClick = onSwap)
            Spacer(Modifier.height(6.dp))
        }
        TryOnHero(
            outfit = outfit,
            pageLabel = controller.pageLabel,
            liked = controller.liked,
            swapping = swapping,
            isDemo = isDemo,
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
            onFullscreenClick = { onNavigate(WenwenRoute.TryOn) },
            onLikeClick = {
                // 爱心保留原有喜欢切换，不换卡、不记滑动喜好（评审 P1）；
                // 喜好收集只走左右滑与换一套，收藏走下方收藏入口。
                // 回写 Room 成功才翻状态，失败明示可重试（Issue #169）。
                if (!toggleBusy) {
                    toggleBusy = true
                    val target = !controller.liked
                    val current = controller.current
                    scope.launch {
                        val error = onToggleLike(current, target)
                        if (error == null) {
                            controller.setLikedFor(current.id, target)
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
        Spacer(Modifier.height(8.dp))
        // 底部不喜欢/喜欢按钮与左右滑等价（Issue #150），手势不方便时也能收集喜好。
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
                onClick = { if (swapEnabled) recordSwipe(false) },
            )
            Spacer(Modifier.width(28.dp))
            PreferenceButton(
                iconRes = R.drawable.ic_like_filled,
                label = "喜欢",
                description = "喜欢这套，右滑同义",
                enabled = swapEnabled,
                tintPink = true,
                onClick = { if (swapEnabled) recordSwipe(true) },
            )
        }
        Spacer(Modifier.height(6.dp))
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
                    .clickable { onNavigate(WenwenRoute.TryOn) }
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
        Spacer(Modifier.height(8.dp))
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
                .clickable(enabled = !controller.confirmed && !swapping) {
                    controller.confirm()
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
        Spacer(Modifier.height(6.dp))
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
        val notice = toggleError ?: when {
            controller.confirmed -> "已记录今天穿这套，明天再给你搭新的。"
            controller.finished ->
                "今天 ${controller.outfitCount} 套看完了，喜欢了 ${controller.likedCount} 套。"
            controller.lastSwipeLiked == true ->
                "已记下喜欢，共喜欢 ${controller.likedCount} 套，继续滑。"
            controller.lastSwipeLiked == false -> "已记下不喜欢，继续滑。"
            else -> null
        }
        if (notice != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                notice,
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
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
            label = if (favorited) "已收藏" else "收藏",
            description = if (favorited) "已收藏，点按取消收藏" else "收藏这套搭配",
            onClick = onFavoriteClick,
            tintPink = favorited,
            modifier = Modifier.width(88.dp),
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
    liked: Boolean,
    swapping: Boolean,
    isDemo: Boolean,
    photoFileFor: (String) -> File? = { null },
    tryOnPhotoFileFor: (String) -> File? = photoFileFor,
    onSwipe: (TodaySwipe) -> Unit,
    onFullscreenClick: () -> Unit,
    onLikeClick: () -> Unit,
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
                .pointerInput(swipeThresholdPx, outfit.id) {
                    detectHorizontalDragGestures(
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
                        CustomAccessibilityAction("跳过这套") {
                            onSwipe(TodaySwipe.SKIP)
                            true
                        },
                        CustomAccessibilityAction("喜欢这套") {
                            onSwipe(TodaySwipe.LIKE)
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
            Column(
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp),
            ) {
                HeroCircleButton(
                    iconRes = R.drawable.ic_expand,
                    description = "全屏看试穿效果",
                    dark = dark,
                    onClick = onFullscreenClick,
                )
                HeroCircleButton(
                    iconRes = if (liked) R.drawable.ic_like_filled else R.drawable.ic_like,
                    description = if (liked) "已喜欢，点按取消喜欢" else "喜欢这套搭配",
                    dark = dark,
                    tintPink = liked,
                    filled = liked,
                    onClick = onLikeClick,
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
 * 真实套大卡拼图（Issue #169）：外套占左半大格，其余四件右半
 * 两列两行，容器尺寸与演示大图一致不改几何。缺图走占位。
 */
@Composable
private fun TodayRealPhotoCollage(
    items: List<TodayItem>,
    photoFileFor: (String) -> File?,
) {
    Row(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(modifier = Modifier.weight(1.15f).fillMaxSize()) {
            TodayItemPhoto(items.getOrNull(0), photoFileFor)
        }
        Column(
            modifier = Modifier.weight(1f).fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    TodayItemPhoto(items.getOrNull(1), photoFileFor)
                }
                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    TodayItemPhoto(items.getOrNull(2), photoFileFor)
                }
            }
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    TodayItemPhoto(items.getOrNull(3), photoFileFor)
                }
                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    TodayItemPhoto(items.getOrNull(4), photoFileFor)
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

/** 大图右上圆钮：视觉直径 34，可点区域补到 44。 */
@Composable
private fun HeroCircleButton(
    iconRes: Int,
    description: String,
    dark: Boolean,
    onClick: () -> Unit,
    tintPink: Boolean = false,
    filled: Boolean = false,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = Modifier
            .size(WenwenTokens.Spacing.minTouchTarget)
            .clickable { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = description
                if (filled) selected = true
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(WenwenTokens.Radius.capsule)
                .background(
                    if (dark) colors.iconBackground.copy(alpha = 0.92f)
                    else colors.pageBackground.copy(alpha = 0.92f),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(iconRes),
                contentDescription = null,
                tint = if (tintPink) colors.accentPink else colors.textPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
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
            "天气和搭配一起准备，马上就好。",
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun TodayEmptyGuide(state: TodayUiState.Empty, onImportClick: () -> Unit) {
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
            "先录常穿的衣服",
            style = WenwenTokens.Typography.titleSmall,
            color = colors.textPrimary,
        )
        Text(
            "常穿的录满 ${state.targetCount} 件，就能开始给你搭了。" +
                "现在已录 ${state.commonCount} 件。",
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(WenwenTokens.Radius.capsule)
                .background(colors.iconBackground)
                .semantics {
                    contentDescription =
                        "常穿已录 ${state.commonCount} 件，共需 ${state.targetCount} 件"
                },
        ) {
            val fraction = (state.commonCount.toFloat() / state.targetCount).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(8.dp)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.accentCamel),
            )
        }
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
        TodayScreen(onNavigate = {}, initialState = TodayUiState.Empty(commonCount = 12))
    }
}
