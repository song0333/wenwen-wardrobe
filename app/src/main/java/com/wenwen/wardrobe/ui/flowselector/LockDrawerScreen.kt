package com.wenwen.wardrobe.ui.flowselector

import androidx.compose.animation.core.animate
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.components.PhotoVariant
import com.wenwen.wardrobe.ui.gesture.PointerVelocityState
import com.wenwen.wardrobe.ui.gesture.observePointerVelocity
import com.wenwen.wardrobe.ui.components.rememberItemPhoto
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenMotion
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.components.WenwenSecondaryHeader
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 19 锁定抽屉（Issue #86/#166）。由洗牌页锁定按钮进入（导航 LockDrawer）：
 * 洗牌背景加底部抽屉，应用、喜欢、撤销、关闭都经回调交给调用方。
 * 生产条目是当前真实搭配的单品 id 与照片，锁定整组应用回洗牌会话，
 * 喜欢经宿主落库成功才变状态；演示数据只由调用方显式注入并带演示标签，
 * 生产默认空数据、应用与喜欢默认不成功，不制造假成功。
 * initialState 是宿主当前状态，变化直接渲染；控制器只建一次，
 * 单品列表变化经 updateItems 同步，仍在列表里的勾选保留。
 * 几何（361x800 设计图实测）：预览卡 y92 高 378，抽屉 y530 高 270 顶圆角 24，
 * 行高 50，主按钮 y716 高 48。设计图第三行与主按钮重叠，
 * 实现改为行列表在抽屉内纵向滚动、主按钮固定，偏差在 PR 登记待裁决。
 * 拖拽只挂抽屉把手，行列表自己滚动，手势不冲突。把手下拉
 * 抽屉跟手位移（Issue #386）：位移达到 72dp 或向下轻扫
 * （800dp/s 加最小位移 12dp）松手关闭并播 160ms 移出动画，
 * 未达到 spring 回弹，取消只回弹不关闭，向上钳制原位；
 * 静止位移精确为零，截图基准不漂移。减少动效保留跟手，
 * 结算无动画直接归位或关闭。
 */
@Composable
fun LockDrawerScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialState: LockUiState = LockUiState.Content(emptyList()),
    initialLockedIds: Set<String> = emptySet(),
    outfitName: String = "",
    canCombine: (lockedIds: Set<String>) -> Boolean = { false },
    /** 整组应用锁定集合，返回是否成功。失败保留勾选，不部分保存。 */
    applyLocks: (lockedIds: Set<String>) -> Boolean = { false },
    onApplied: (lockedIds: Set<String>) -> Unit = {},
    onDismiss: () -> Unit = onBack,
    /** 喜欢状态与洗牌会话同一份：初始值由调用方给，变化经回调同步。 */
    initialLiked: Boolean = false,
    /**
     * 喜欢或撤销喜欢经宿主落库，返回是否成功。成功才变界面状态，
     * 失败保留原状态并提示；默认不成功，不制造假成功。
     */
    onLikeChange: suspend (liked: Boolean) -> Boolean = { false },
    /** 撤销喜欢回原卡由调用方完成导航，本屏只撤销喜欢状态并回调。 */
    onUndoLike: () -> Unit = {},
    isDemo: Boolean = false,
    /**
     * 重试只触发宿主真重订 Room，结果以宿主新状态为准，
     * 不把点击当加载成功；默认空实现不制造假成功。
     */
    onRetry: () -> Unit = {},
    /** 真实照片文件解析，宿主按 LIST 档给；缺省无照片走占位。 */
    photoFileFor: (String) -> java.io.File? = { null },
    /** 减少动效：保留跟手，松手结算不播动画（Issue #386）。 */
    reduceMotion: Boolean = false,
) {
    val colors = LocalWenwenColors.current
    val scope = rememberCoroutineScope()
    // 抽屉跟手位移与结算（Issue #386）：offset 只作用绘制变换，
    // 不改布局几何；关闭动画视为已提交，防重复拖动与重复退出。
    val density = LocalDensity.current
    val drawerHeightPx = with(density) { WenwenTokens.Selector.lockDrawerScreenSize.toPx() }
    val dismissThresholdPx =
        with(density) { DRAWER_DISMISS_DISTANCE_DP.dp.toPx() }
    val dismissVelocityPxPerSec =
        with(density) { DRAWER_DISMISS_VELOCITY_DP_PER_SEC.dp.toPx() }
    val flingMinDistancePx =
        with(density) { DRAWER_FLING_MIN_DISTANCE_DP.dp.toPx() }
    var drawerOffsetPx by remember { mutableFloatStateOf(0f) }
    var drawerClosing by remember { mutableStateOf(false) }
    var drawerJob by remember { mutableStateOf<Job?>(null) }
    val velocityState = remember { PointerVelocityState() }
    fun settleDrawer(dismiss: Boolean, velocityYPxPerSec: Float) {
        if (drawerClosing) return
        drawerJob?.cancel()
        if (reduceMotion) {
            if (dismiss) {
                drawerClosing = true
                onDismiss()
            } else {
                drawerOffsetPx = 0f
            }
            return
        }
        if (dismiss) {
            drawerClosing = true
            drawerJob = scope.launch {
                animate(
                    drawerOffsetPx,
                    drawerHeightPx,
                    animationSpec = WenwenMotion.drawerDismissSpec(),
                ) { v, _ -> drawerOffsetPx = v }
                // 移出完成才退出，offset 保持终点不复位，
                // 避免关闭前闪回；取消动画不走这里。
                onDismiss()
            }
        } else {
            drawerJob = scope.launch {
                animate(
                    drawerOffsetPx,
                    0f,
                    animationSpec = WenwenMotion.drawerReboundSpec(),
                    initialVelocity = velocityYPxPerSec,
                ) { v, _ ->
                    drawerOffsetPx = v.coerceIn(0f, drawerHeightPx)
                }
                drawerOffsetPx = 0f
            }
        }
    }
    fun dismissDrawerOnce() {
        if (drawerClosing) return
        drawerClosing = true
        drawerJob?.cancel()
        onDismiss()
    }
    val state = initialState
    val contentItems = (state as? LockUiState.Content)?.items
    // 控制器只建一次：单品列表变化走 updateItems 保留勾选，
    // 不因 Room 发射换一套就清掉用户已勾的锁定。
    val controller = remember {
        LockDrawerController(
            items = contentItems ?: emptyList(),
            initialLockedIds = initialLockedIds,
            canCombine = canCombine,
            initialLiked = initialLiked,
        )
    }
    var syncedItems by remember { mutableStateOf<List<LockItem>?>(null) }
    if (contentItems != null && contentItems != syncedItems) {
        controller.updateItems(contentItems)
        syncedItems = contentItems
    }
    // 外部锁定/喜欢变化（reconcile、Room 发射）同步进控制器，
    // 用户在抽屉内的勾选不触发这里，因为宿主入参没变。
    var syncedExternal by remember {
        mutableStateOf(initialLockedIds to initialLiked)
    }
    if ((initialLockedIds to initialLiked) != syncedExternal) {
        controller.syncExternalState(initialLockedIds, initialLiked)
        syncedExternal = initialLockedIds to initialLiked
    }
    // 控制器是纯逻辑，界面用快照状态镜像锁定/喜欢/提示，
    // 快照变化作为参数下传，子内容不会被 Compose 跳过
    var snapshot by remember {
        mutableStateOf(Triple(controller.lockedIds, controller.liked, controller.statusMessage))
    }
    // 未应用勾选草稿（Issue #187）：基线仍与宿主锁定一致才恢复，
    // 基线变了宿主最新值胜出，旧草稿不覆盖新洗牌会话。
    var drawerDraft by rememberSaveable(stateSaver = LockDrawerSavedStateSaver) {
        mutableStateOf(LockDrawerSavedState())
    }
    var draftChecked by remember { mutableStateOf(false) }
    if (!draftChecked && contentItems != null) {
        // 空勾选也是有效草稿（全部取消锁定），基线非空时照样恢复
        if (drawerDraft.baselineIds == initialLockedIds &&
            (drawerDraft.draftIds.isNotEmpty() || drawerDraft.baselineIds.isNotEmpty())
        ) {
            controller.syncExternalState(
                drawerDraft.draftIds.intersect(contentItems.map { it.id }.toSet()),
                initialLiked,
            )
            snapshot = Triple(
                controller.lockedIds, controller.liked, controller.statusMessage,
            )
        } else if (drawerDraft.baselineIds != initialLockedIds) {
            // 基线失配丢弃旧草稿，旧基线再出现也不复活旧勾选
            drawerDraft = LockDrawerSavedState()
        }
        draftChecked = true
    }
    fun bump() {
        snapshot = Triple(controller.lockedIds, controller.liked, controller.statusMessage)
        drawerDraft = LockDrawerSavedState(
            baselineIds = initialLockedIds,
            draftIds = controller.lockedIds,
        )
    }
    val (lockedSnapshot, _, statusSnapshot) = snapshot
    // 喜欢状态界面直接持有保证点击立刻重组，初始值与洗牌会话一致，
    // 落库成功后同步控制器，不另起一份业务状态。
    var likedSnapshot by remember { mutableStateOf(initialLiked) }
    var syncedLiked by remember { mutableStateOf(initialLiked) }
    if (initialLiked != syncedLiked) {
        likedSnapshot = initialLiked
        syncedLiked = initialLiked
    }
    var likeError by remember { mutableStateOf<String?>(null) }
    var likeBusy by remember { mutableStateOf(false) }
    fun changeLike(target: Boolean, afterUndo: Boolean = false) {
        if (likeBusy) return
        likeBusy = true
        scope.launch {
            val ok = try {
                onLikeChange(target)
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                false
            }
            likeBusy = false
            if (ok) {
                likeError = null
                if (target) { controller.like(); controller.clearStatus() } else controller.undoLike()
                likedSnapshot = target
                if (afterUndo) onUndoLike()
            } else {
                likeError = if (target) {
                    "喜欢没存上，这套还在，再试一次"
                } else {
                    "撤销没成功，这套还喜欢着，再试一次"
                }
            }
            bump()
        }
    }

    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(modifier = modifier.fillMaxSize().background(colors.pageBackground)) {
        Column(
            Modifier.fillMaxSize()
            // 沉浸铺满后标题避开状态栏和挖孔，底色照常铺到顶（与今日/搭配页同口径，Issue #142）
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                ),
            )
                .padding(horizontal = WenwenTokens.Spacing.pageMargin),
        ) {
            WenwenSecondaryHeader(title = "洗牌", subtitle = "左右滑换一套", onBack = onBack, isDemo = isDemo)
            Box(
                Modifier.fillMaxWidth().height(WenwenTokens.Selector.changeLikeHeight)
                    .clip(WenwenTokens.Radius.cardSmall)
                    .background(colors.productCardBackground),
            ) {
                // 真拼图（Issue #233）：本套真实单品照片分格，缺图占位，
                // 不再拿假预览占半屏；一件没有才显示占位图标。
                val previewItems = contentItems.orEmpty()
                if (previewItems.isEmpty()) {
                    GarmentPlaceholder(Modifier.size(WenwenTokens.Selector.changeLikeSize).align(Alignment.Center))
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(WenwenTokens.Spacing.compactGap),
                        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.tinyGap),
                    ) {
                        previewItems.chunked(2).forEach { rowItems ->
                            Row(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.tinyGap),
                            ) {
                                rowItems.forEach { item ->
                                    val bitmap = rememberItemPhoto(
                                        item.photoHash, photoFileFor,
                                    )
                                    Box(
                                        modifier = Modifier.weight(1f).fillMaxSize(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (bitmap != null) {
                                            Image(
                                                bitmap = bitmap,
                                                contentDescription = item.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                                    .clip(RoundedCornerShape(WenwenTokens.Selector.changeLikeCornerRadius)),
                                            )
                                        } else if (isDemo && item.imageRes != null) {
                                            Image(
                                                painter = painterResource(item.imageRes),
                                                contentDescription = item.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                                    .clip(RoundedCornerShape(WenwenTokens.Selector.changeLikeCornerRadius)),
                                            )
                                        } else {
                                            GarmentPlaceholder(Modifier.size(WenwenTokens.Selector.changeLikeSize48))
                                        }
                                    }
                                }
                                if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
                Text(
                    if (previewItems.isEmpty()) {
                        "整套预览"
                    } else {
                        "整套预览 · 共 ${previewItems.size} 件"
                    },
                    style = WenwenTokens.Typography.micro,
                    color = colors.textSecondary,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = WenwenTokens.Spacing.inlineGap),
                )
                Box(Modifier.align(Alignment.TopEnd).padding(WenwenTokens.Spacing.compactGap)) {
                    SelectorChip(
                        label = if (likedSnapshot) "已喜欢" else "喜欢",
                        selected = likedSnapshot,
                        onClick = {
                            // 落库成功才变状态，失败保留原状态并提示
                            if (likedSnapshot) {
                                changeLike(false, afterUndo = true)
                            } else {
                                changeLike(true)
                            }
                        },
                        contentDescription = if (likedSnapshot) "撤销喜欢" else "喜欢这套",
                    )
                }
                if (likedSnapshot) {
                    Row(
                        Modifier.align(Alignment.BottomStart).padding(start = WenwenTokens.Spacing.cardGap),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "已喜欢这套",
                            style = WenwenTokens.Typography.labelLarge,
                            color = colors.textSecondary,
                        )
                        Box(
                            Modifier.height(WenwenTokens.Spacing.minTouchTarget)
                                .clickable(role = Role.Button) { changeLike(false, afterUndo = true) }
                                .padding(horizontal = WenwenTokens.Spacing.compactGap)
                                .semantics { contentDescription = "撤销喜欢，回到原卡" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "撤销",
                                style = WenwenTokens.Typography.changeLikeText,
                                color = colors.accentCamel,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(WenwenTokens.Spacing.contentGap))
            Text(
                outfitName,
                style = WenwenTokens.Typography.changeLikeText13p5,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }

        // 底部抽屉：y530 起高 270，贴底，顶圆角 24；
        // 跟手位移只走绘制变换，静止为零不改几何。
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(WenwenTokens.Selector.changeLikeHeight270)
                .graphicsLayer { translationY = drawerOffsetPx }
                .clip(RoundedCornerShape(topStart = WenwenTokens.Selector.changeLikeTopCornerRadius, topEnd = WenwenTokens.Selector.changeLikeTopCornerRadius))
                .background(colors.pageBackground)
                .border(
                    1.dp,
                    colors.iconBackground,
                    RoundedCornerShape(topStart = WenwenTokens.Selector.changeLikeTopCornerRadius, topEnd = WenwenTokens.Selector.changeLikeTopCornerRadius),
                )
                .padding(horizontal = WenwenTokens.Spacing.pageMargin),
        ) {
            // 视觉把手 4dp 在 20dp 区内居中；拖拽/关闭热区扩到 44dp 覆盖标题上方空白，
            // 几何不变。TalkBack 可直接执行关闭，不只靠拖拽。
            // 用 detectVerticalDragGestures 而非 draggable：取消与
            // 正常松手可确定性区分（draggable 无 onDragCancel，
            // 靠交互流区分有竞态），速度由只读观察器采样。
            Box(
                Modifier.fillMaxWidth().height(WenwenTokens.Selector.changeLikeHeight44)
                    .observePointerVelocity(velocityState)
                    .pointerInput(dismissThresholdPx, reduceMotion) {
                        detectVerticalDragGestures(
                            onDragStart = {
                                // 回弹中接住抽屉：先取消回弹动画，
                                // 基于当前 offset 继续跟手。
                                if (!drawerClosing) drawerJob?.cancel()
                            },
                            onDragEnd = {
                                if (!drawerClosing) {
                                    settleDrawer(
                                        dismiss = lockDrawerDismissDecision(
                                            offsetPx = drawerOffsetPx,
                                            velocityPxPerSec =
                                                velocityState.velocity.y,
                                            thresholdPx = dismissThresholdPx,
                                            flingVelocityThresholdPxPerSec =
                                                dismissVelocityPxPerSec,
                                            minFlingDistancePx =
                                                flingMinDistancePx,
                                        ),
                                        velocityYPxPerSec =
                                            velocityState.velocity.y,
                                    )
                                }
                            },
                            onDragCancel = {
                                // 取消永不关闭，只回弹。
                                if (!drawerClosing) settleDrawer(false, 0f)
                            },
                        ) { change, dragAmount ->
                            change.consume()
                            if (!drawerClosing) {
                                drawerOffsetPx = (drawerOffsetPx + dragAmount)
                                    .coerceIn(0f, drawerHeightPx)
                            }
                        }
                    }
                    .semantics {
                        contentDescription = "抽屉把手，下滑关闭"
                        onClick(label = "关闭抽屉") { dismissDrawerOnce(); true }
                    },
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(
                    Modifier.padding(top = WenwenTokens.Spacing.compactGap).size(width = WenwenTokens.Selector.changeLikeWidth, height = WenwenTokens.Spacing.tinyGap)
                        .clip(RoundedCornerShape(WenwenTokens.Selector.changeLikeCornerRadius2))
                        .background(colors.textSecondary),
                )
            }
            Spacer(Modifier.height(WenwenTokens.Selector.changeLikeHeightNeg24))
            Text(
                "锁定喜欢的单品",
                style = WenwenTokens.Typography.headerSecondaryTitle,
                color = colors.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                "锁定后洗牌只换其他部位，可多件",
                style = WenwenTokens.Typography.rowDescription,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(WenwenTokens.Spacing.microGap))
            when (val s = state) {
                LockUiState.Loading -> {
                    SelectorMessageCard(message = "正在打开锁定抽屉…", actionText = null, onAction = {})
                    Spacer(Modifier.weight(1f))
                }
                is LockUiState.Error -> {
                    SelectorMessageCard(
                        message = s.message,
                        actionText = "重试",
                        onAction = {
                            // 只触发宿主真重订，结果以宿主新状态为准
                            onRetry()
                        },
                    )
                    Spacer(Modifier.weight(1f))
                }
                is LockUiState.Content -> {
                    if (s.items.isEmpty()) {
                        SelectorMessageCard(
                            message = "这套还没有单品，先去搭配选几件",
                            actionText = null,
                            onAction = {},
                        )
                        Spacer(Modifier.weight(1f))
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(0.dp),
                        ) {
                            items(
                                s.items,
                                key = { it.id },
                                contentType = { "lock-drawer:item-row" },
                            ) { item ->
                                LockRow(
                                    item = item,
                                    locked = item.id in lockedSnapshot,
                                    isDemo = isDemo,
                                    photoFileFor = photoFileFor,
                                    onToggle = { controller.toggle(item.id); bump() },
                                )
                            }
                        }
                    }
                }
            }
            val statusText = likeError ?: controller.noCombinationHint ?: statusSnapshot
            if (statusText != null) {
                SelectorStatusText(statusText)
            } else {
                Spacer(Modifier.height(WenwenTokens.Spacing.tinyGap))
            }
            SelectorPrimaryButton(
                text = "按锁定继续洗牌",
                heightDp = 48,
                // 喜欢落库期间不应用锁定推进，等写入结果
                enabled = !likeBusy && controller.combinable &&
                    (state as? LockUiState.Content)?.items?.isNotEmpty() == true,
                onClick = {
                    if (controller.apply(applyLocks)) {
                        onApplied(controller.appliedLockedIds)
                    }
                    bump()
                },
            )
            // 抽屉高固定 270dp 顶边不动；底部留白至少导航栏高加 12dp，手势条不压按钮
            Spacer(Modifier.height(maxOf(WenwenTokens.Selector.changeLikeMaxOf, navigationBarBottom + WenwenTokens.Selector.changeLikeSize12)))
        }
    }
}

/** 抽屉行高 50：缩略图、名称、部位、锁定胶囊。整行可点，热区够 44。 */
@Composable
private fun LockRow(
    item: LockItem,
    locked: Boolean,
    isDemo: Boolean,
    photoFileFor: (String) -> java.io.File?,
    onToggle: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier.fillMaxWidth().height(WenwenTokens.Selector.changeLikeHeight50)
            .semantics(mergeDescendants = true) {
                selected = locked
                contentDescription = if (locked) {
                    "${item.name}，${item.slotLabel}，已锁定，点按解除"
                } else {
                    "${item.name}，${item.slotLabel}，未锁定，点按锁定"
                }
            }
            .clickable(role = Role.Button, onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(WenwenTokens.Selector.lockRowSize)
                .clip(RoundedCornerShape(WenwenTokens.Selector.lockRowCornerRadius))
                .background(colors.productCardBackground),
            contentAlignment = Alignment.Center,
        ) {
            // 真实照片优先，演示图只在显式演示态用，缺图占位不顶替。
            val photoBitmap = rememberItemPhoto(item.photoHash, photoFileFor, PhotoVariant.Thumbnail200)
            when {
                photoBitmap != null -> Image(
                    bitmap = photoBitmap,
                    contentDescription = "${item.name}的照片",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                isDemo && item.imageRes != null -> Image(
                    painter = painterResource(item.imageRes),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                else -> GarmentPlaceholder(Modifier.size(WenwenTokens.Selector.lockRowSize26))
            }
            if (item.imageFailed) {
                Text(
                    "图丢了",
                    style = WenwenTokens.Typography.nano,
                    color = colors.textSecondary,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
        Spacer(Modifier.size(WenwenTokens.Selector.lockRowSize12))
        Column(Modifier.weight(1f)) {
            Text(
                item.name,
                style = WenwenTokens.Typography.lockRowText,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                item.slotLabel,
                style = WenwenTokens.Typography.lockRowText10p5,
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(
                    if (locked) R.drawable.ic_lock else R.drawable.ic_lock_open,
                ),
                contentDescription = null,
                tint = colors.accentCamel,
                modifier = Modifier.size(WenwenTokens.Selector.lockRowSize16),
            )
            Spacer(Modifier.size(WenwenTokens.Selector.lockRowSize6))
            // 胶囊只作视觉，整行是唯一可切换控件，避免嵌套可点击重复触发
            Box(
                Modifier.height(WenwenTokens.Selector.lockRowHeight)
                    .clip(WenwenTokens.Radius.cardSmall)
                    .background(if (locked) colors.chipSelected else colors.surface)
                    .border(
                        1.dp,
                        if (locked) colors.chipSelected else colors.iconBackground,
                        WenwenTokens.Radius.cardSmall,
                    )
                    .padding(horizontal = WenwenTokens.Spacing.contentGap),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (locked) "已锁定" else "锁定",
                    style = WenwenTokens.Typography.labelLarge.copy(fontWeight = if (locked) FontWeight.SemiBold else FontWeight.Normal),
                    color = if (locked) colors.onChipSelected else colors.textPrimary,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Preview 显式演示：演示单品加演示徽标，生产不走这里。 */
@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun LockDrawerLightPreview() {
    WenwenWardrobeTheme(darkTheme = false) {
        LockDrawerScreen(
            onBack = {},
            initialState = LockUiState.Content(demoLockItems()),
            initialLockedIds = DemoLockedIds,
            outfitName = "驼色大衣 + 米白针织 + 直筒牛仔裤",
            canCombine = { true },
            applyLocks = { true },
            onLikeChange = { true },
            isDemo = true,
        )
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun LockDrawerDarkPreview() {
    WenwenWardrobeTheme(darkTheme = true) {
        LockDrawerScreen(
            onBack = {},
            initialState = LockUiState.Content(demoLockItems()),
            initialLockedIds = DemoLockedIds,
            outfitName = "驼色大衣 + 米白针织 + 直筒牛仔裤",
            canCombine = { true },
            applyLocks = { true },
            onLikeChange = { true },
            isDemo = true,
        )
    }
}
