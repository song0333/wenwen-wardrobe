package com.wenwen.wardrobe.ui.flowselector

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens

/**
 * 19 锁定抽屉（Issue #86）。独立屏，未接导航：
 * 洗牌背景加底部抽屉，应用、喜欢、撤销、关闭都经回调交给调用方。
 * 几何（361x800 设计图实测）：预览卡 y92 高 378，抽屉 y530 高 270 顶圆角 24，
 * 行高 50，主按钮 y716 高 48。设计图第三行与主按钮重叠，
 * 实现改为行列表在抽屉内纵向滚动、主按钮固定，偏差在 PR 登记。
 * 拖拽只挂抽屉把手，行列表自己滚动，手势不冲突。
 */
@Composable
fun LockDrawerScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialState: LockUiState = LockUiState.Content(demoLockItems()),
    initialLockedIds: Set<String> = DemoLockedIds,
    outfitName: String = "驼色大衣 + 米白针织 + 直筒裤",
    canCombine: (lockedIds: Set<String>) -> Boolean = { locked -> locked.size < 3 },
    /** 整组应用锁定集合，返回是否成功。失败保留勾选，不部分保存。 */
    applyLocks: (lockedIds: Set<String>) -> Boolean = { true },
    onApplied: (lockedIds: Set<String>) -> Unit = {},
    onDismiss: () -> Unit = onBack,
    /** 撤销喜欢回原卡由调用方完成导航，本屏只撤销喜欢状态并回调。 */
    onUndoLike: () -> Unit = {},
    /** 重试结果由调用方给出，不把回调触发当加载成功。 */
    onRetry: () -> LockUiState = { LockUiState.Content(demoLockItems()) },
) {
    val colors = LocalWenwenColors.current
    // initialState 与 initialLockedIds 是一次性初始值，参数变化重建内部状态
    var state by remember(initialState) { mutableStateOf(initialState) }
    val controller = remember(initialState, initialLockedIds) {
        LockDrawerController(
            items = (initialState as? LockUiState.Content)?.items ?: emptyList(),
            initialLockedIds = initialLockedIds,
            canCombine = canCombine,
        )
    }
    // 控制器是纯逻辑，界面用快照状态镜像锁定/喜欢/提示，
    // 快照变化作为参数下传，子内容不会被 Compose 跳过
    var snapshot by remember(initialState, initialLockedIds) {
        mutableStateOf(Triple(controller.lockedIds, controller.liked, controller.statusMessage))
    }
    fun bump() {
        snapshot = Triple(controller.lockedIds, controller.liked, controller.statusMessage)
    }
    val (lockedSnapshot, likedSnapshot, statusSnapshot) = snapshot

    Box(modifier = modifier.fillMaxSize().background(colors.pageBackground)) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = WenwenTokens.Spacing.pageMargin),
        ) {
            Spacer(Modifier.height(20.dp))
            SelectorHeader(title = "洗牌", subtitle = "左右滑换一套", onBack = onBack)
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier.fillMaxWidth().height(378.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.productCardBackground),
            ) {
                GarmentPlaceholder(Modifier.size(72.dp).align(Alignment.Center))
                Text(
                    "整套预览",
                    style = WenwenTokens.Typography.micro,
                    color = colors.textSecondary,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp),
                )
                Box(
                    Modifier.align(Alignment.TopEnd).padding(8.dp)
                        .height(WenwenTokens.Spacing.minTouchTarget)
                        .semantics(mergeDescendants = true) {
                            contentDescription = if (likedSnapshot) "撤销喜欢" else "喜欢这套"
                            selected = likedSnapshot
                        }
                        .clickable(role = Role.Button) {
                            if (likedSnapshot) { controller.undoLike(); onUndoLike() } else controller.like()
                            bump()
                        }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(
                                if (likedSnapshot) R.drawable.ic_like_filled else R.drawable.ic_like,
                            ),
                            contentDescription = null,
                            tint = if (likedSnapshot) colors.accentPink else colors.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.size(4.dp))
                        Text(
                            if (likedSnapshot) "已喜欢" else "喜欢",
                            style = WenwenTokens.Typography.caption.copy(fontSize = 12.sp),
                            color = colors.textSecondary,
                        )
                    }
                }
                            if (likedSnapshot) { controller.undoLike(); onUndoLike() } else controller.like()
                            bump()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(
                            if (likedSnapshot) R.drawable.ic_like_filled else R.drawable.ic_like,
                        ),
                        contentDescription = null,
                        tint = if (likedSnapshot) colors.accentPink else colors.textSecondary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                if (likedSnapshot) {
                    Row(
                        Modifier.align(Alignment.BottomStart).padding(start = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "已喜欢这套",
                            style = WenwenTokens.Typography.caption.copy(fontSize = 12.sp),
                            color = colors.textSecondary,
                        )
                        Box(
                            Modifier.height(WenwenTokens.Spacing.minTouchTarget)
                                .clickable(role = Role.Button) { controller.undoLike(); onUndoLike(); bump() }
                                .padding(horizontal = 8.dp)
                                .semantics { contentDescription = "撤销喜欢，回到原卡" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "撤销",
                                style = WenwenTokens.Typography.caption.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = colors.accentCamel,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                outfitName,
                style = WenwenTokens.Typography.caption.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }

        // 底部抽屉：y530 起高 270，贴底，顶圆角 24
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(270.dp)
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(colors.pageBackground)
                .border(
                    1.dp,
                    colors.iconBackground,
                    RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                )
                .padding(horizontal = WenwenTokens.Spacing.pageMargin),
        ) {
            var dragTotal by remember { mutableStateOf(0f) }
            Box(
                Modifier.fillMaxWidth().height(20.dp)
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { delta -> dragTotal += delta },
                        onDragStopped = {
                            if (dragTotal > 60f) onDismiss()
                            dragTotal = 0f
                        },
                    )
                    .semantics { contentDescription = "抽屉把手，下滑关闭" },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(width = 36.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.textSecondary),
                )
            }
            Text(
                "锁定喜欢的单品",
                style = WenwenTokens.Typography.titleSmall.copy(
                    fontSize = 17.sp,
                    lineHeight = 22.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                "锁定后洗牌只换其他部位，可多件",
                style = WenwenTokens.Typography.label.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(2.dp))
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
                            val next = onRetry()
                            if (next is LockUiState.Content) controller.updateItems(next.items)
                            state = next
                            bump()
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
                            items(s.items, key = { it.id }) { item ->
                                                    LockRow(
                                    item = item,
                                    locked = item.id in lockedSnapshot,
                                    onToggle = { controller.toggle(item.id); bump() },
                                )
                            }
                        }
                    }
                }
            }
            val statusText = controller.noCombinationHint ?: statusSnapshot
            if (statusText != null) {
                SelectorStatusText(statusText)
            } else {
                Spacer(Modifier.height(4.dp))
            }
            SelectorPrimaryButton(
                text = "按锁定继续洗牌",
                heightDp = 48,
                enabled = controller.combinable &&
                    (state as? LockUiState.Content)?.items?.isNotEmpty() == true,
                onClick = {
                    if (controller.apply(applyLocks)) {
                        onApplied(controller.appliedLockedIds)
                    }
                    bump()
                },
            )
            Spacer(Modifier.height(36.dp))
        }
    }
}

/** 抽屉行高 50：缩略图、名称、部位、锁定胶囊。整行可点，热区够 44。 */
@Composable
private fun LockRow(item: LockItem, locked: Boolean, onToggle: () -> Unit) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier.fillMaxWidth().height(50.dp)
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
            Modifier.size(40.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.productCardBackground),
            contentAlignment = Alignment.Center,
        ) {
            GarmentPlaceholder(Modifier.size(26.dp))
            if (item.imageFailed) {
                Text(
                    "图丢了",
                    style = WenwenTokens.Typography.nano,
                    color = colors.textSecondary,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.name,
                style = WenwenTokens.Typography.caption.copy(
                    fontSize = 13.5.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                item.slotLabel,
                style = WenwenTokens.Typography.label.copy(fontSize = 10.5.sp, lineHeight = 13.sp),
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
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.size(6.dp))
            // 胶囊只作视觉，整行是唯一可切换控件，避免嵌套可点击重复触发
            Box(
                Modifier.height(32.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (locked) colors.chipSelected else colors.surface)
                    .border(
                        1.dp,
                        if (locked) colors.chipSelected else colors.iconBackground,
                        RoundedCornerShape(16.dp),
                    )
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (locked) "已锁定" else "锁定",
                    style = WenwenTokens.Typography.caption.copy(
                        fontSize = 12.sp,
                        fontWeight = if (locked) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                    color = if (locked) colors.onChipSelected else colors.textPrimary,
                    maxLines = 1,
                )
            }
        }
    }
}
