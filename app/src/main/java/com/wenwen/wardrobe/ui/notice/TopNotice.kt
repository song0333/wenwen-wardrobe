package com.wenwen.wardrobe.ui.notice

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenMotion
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 顶部浮层通知统一通道（Issue #547 A 方案，#631 改造）。
 *
 * 规则：瞬时通知一律顶部 Overlay，不占布局、不预留槽、不推挤
 * 主元素与主按钮。机制学 fluxdo toast_service：单一服务持有
 * 当前条目加定时替换，宿主只负责在最上层绘制；本实现为
 * Compose 原生单通道队列，不抄其代码。
 *
 * #631 形态：锚点贴顶（状态栏下 12dp）、白面胶囊（暗色取
 * surfaceRaised 暖棕卡面）加描边落影，左侧语义徽章分
 * 成功/错误/信息/进度四档，文案左对齐，动作药丸按钮。
 * 上滑划走：跟手上移同步淡出，超 40dp 或上甩速度达标关闭，
 * 否则弹回；进度条目常驻不可划走。进度态占主槽常驻，
 * 普通提示下移次槽让位，进度收尾原位变身为成功/错误
 * （同 seq 不重播入场，徽章回弹换档），不先收起再弹新。
 *
 * 队列：错误优先于普通。错误到达抢占正在显示的普通（被抢占
 * 的普通不回队，避免旧句迟到）；普通在错误或带动作条显示期间
 * 排队，上限一条，新普通替换队内旧普通；错误在错误期间排队
 * 上限一条，新错误替换队内旧错误。同文案同级别重复触发只
 * 脉冲并重置时序，不重播入场。时序：错误 5 秒、普通与成功
 * 3 秒、带动作 5 秒、进度常驻。退场倒放入场（上滑加淡出）。
 *
 * z 序：页面内容 < 底栏 < 扇形/抽屉 < 顶部浮层 < 更新弹窗与
 * 系统对话框。宿主在 WenwenApp 内容层之后、更新弹窗之前挂载，
 * 弹窗走独立窗口恒在浮层之上。
 */
enum class TopNoticeKind { INFO, SUCCESS, ERROR, PROGRESS }

data class TopNoticeItem(
    val seq: Int,
    val text: String,
    val kind: TopNoticeKind,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
    val actionContentDescription: String? = null,
) {
    val isProgress: Boolean get() = kind == TopNoticeKind.PROGRESS
    val durationMs: Long
        get() = when {
            isProgress -> Long.MAX_VALUE
            actionLabel != null -> WenwenTokens.Motion.topNoticeActionMs.toLong()
            kind == TopNoticeKind.ERROR -> WenwenTokens.Motion.topNoticeErrorMs.toLong()
            else -> WenwenTokens.Motion.topNoticeMs.toLong()
        }
    val priority: Int get() = if (kind == TopNoticeKind.ERROR || actionLabel != null) 1 else 0
}

/** 纯队列状态机，单测直接覆盖，不依赖组合。 */
class TopNoticeQueue {
    var current: TopNoticeItem? = null
        private set
    var queued: TopNoticeItem? = null
        private set
    /** 进度条目占主槽常驻，与瞬时条目分开持有，普通提示让位次槽。 */
    var progress: TopNoticeItem? = null
        private set
    /** 重复触发脉冲计数：宿主据此播缩放脉冲，不重播入场。 */
    var pulseSeq: Int = 0
        private set
    private var nextSeq = 1

    /** 返回 true 表示当前条目被替换或新显示，宿主需重置定时。 */
    fun show(
        text: String,
        kind: TopNoticeKind = TopNoticeKind.INFO,
        actionLabel: String? = null,
        actionContentDescription: String? = null,
        onAction: (() -> Unit)? = null,
    ): Boolean {
        if (text.isBlank() || kind == TopNoticeKind.PROGRESS) return false
        val cur = current
        if (cur != null && cur.text == text && cur.kind == kind &&
            cur.actionLabel == actionLabel
        ) {
            // 重复触发：只脉冲加重置时序，动作回调换最新一份。
            current = cur.copy(onAction = onAction ?: cur.onAction)
            pulseSeq++
            return true
        }
        val item = TopNoticeItem(nextSeq++, text, kind, actionLabel, onAction, actionContentDescription)
        return when {
            cur == null -> {
                current = item
                true
            }
            item.priority >= cur.priority -> {
                // 同级后到替换（fluxdo 定时替换），低级才排队。
                current = item
                true
            }
            else -> {
                queued = item
                false
            }
        }
    }

    /** 开始或更新进度条目：同文案只脉冲，换文案原位更新不重播入场。 */
    fun showProgress(text: String): Boolean {
        if (text.isBlank()) return false
        val cur = progress
        progress = when {
            cur == null -> TopNoticeItem(nextSeq++, text, TopNoticeKind.PROGRESS)
            cur.text == text -> {
                pulseSeq++
                cur
            }
            else -> cur.copy(text = text)
        }
        return true
    }

    /**
     * 进度收尾原位变身：沿用进度条目 seq 换成成功/错误瞬时条，
     * 宿主不重播入场。无进度条目时退化为普通投递（完成事件只报
     * 一次，重复收尾不重复播报由调用方完成事件去重保证）。
     */
    fun finishProgress(
        text: String,
        kind: TopNoticeKind = TopNoticeKind.SUCCESS,
        actionLabel: String? = null,
        actionContentDescription: String? = null,
        onAction: (() -> Unit)? = null,
    ): Boolean {
        if (text.isBlank() || kind == TopNoticeKind.PROGRESS) return false
        val cur = progress ?: return show(text, kind, actionLabel, actionContentDescription, onAction)
        progress = null
        val morphed = cur.copy(
            text = text,
            kind = kind,
            actionLabel = actionLabel,
            onAction = onAction,
            actionContentDescription = actionContentDescription,
        )
        val showing = current
        if (showing != null && showing.priority >= morphed.priority) {
            // 次槽正显示错误或带动作通知：完成通知排队等它结束，
            // 不覆盖高优先级条目（codex 终审 P1，错误优先不变）。
            queued = morphed
        } else {
            current = morphed
        }
        return true
    }

    /** 取消进度条目（任务取消）：只收主槽，不播报。 */
    fun cancelProgress(): Boolean {
        if (progress == null) return false
        progress = null
        return true
    }

    /** 当前条目到时、被动作消费或上滑划走：队内下一条顶上。进度不可划走。 */
    fun dismiss(seq: Int): Boolean {
        if (current?.seq != seq) return false
        current = queued
        queued = null
        return true
    }

    fun clear() {
        current = null
        queued = null
        progress = null
    }
}

/** 组合层控制器：状态镜像队列，页面经 CompositionLocal 取用。 */
class TopNoticeController {
    private val queue = TopNoticeQueue()
    var current by mutableStateOf<TopNoticeItem?>(null)
        private set
    var progress by mutableStateOf<TopNoticeItem?>(null)
        private set
    var pulseSeq by mutableIntStateOf(0)
        private set
    /** 定时重置序号：重复触发或换条时递增，宿主 effect 以此为键。 */
    var timerSeq by mutableIntStateOf(0)
        private set

    private fun sync() {
        current = queue.current
        progress = queue.progress
        pulseSeq = queue.pulseSeq
        timerSeq++
    }

    fun show(
        text: String,
        kind: TopNoticeKind = TopNoticeKind.INFO,
        actionLabel: String? = null,
        actionContentDescription: String? = null,
        onAction: (() -> Unit)? = null,
    ) {
        if (queue.show(text, kind, actionLabel, actionContentDescription, onAction)) sync()
    }

    fun showError(text: String) = show(text, TopNoticeKind.ERROR)

    fun showSuccess(text: String) = show(text, TopNoticeKind.SUCCESS)

    fun showProgress(text: String) {
        if (queue.showProgress(text)) sync()
    }

    fun finishProgress(
        text: String,
        kind: TopNoticeKind = TopNoticeKind.SUCCESS,
        actionLabel: String? = null,
        actionContentDescription: String? = null,
        onAction: (() -> Unit)? = null,
    ) {
        if (queue.finishProgress(text, kind, actionLabel, actionContentDescription, onAction)) sync()
    }

    fun cancelProgress() {
        if (queue.cancelProgress()) sync()
    }

    fun dismiss(seq: Int) {
        if (queue.dismiss(seq)) sync()
    }

    fun clear() {
        queue.clear()
        sync()
    }
}

/** 为空表示无宿主注入（单页预览/测试）：转发组件自带宿主兜底。 */
val LocalTopNotice = staticCompositionLocalOf<TopNoticeController?> { null }

/**
 * 页面已有 notice 状态转发到统一通道：状态非空即投递。
 * key 含序号时同文案重复触发也能再次投递并脉冲。
 */
@Composable
fun ForwardTopNotice(
    text: String?,
    kind: TopNoticeKind = TopNoticeKind.INFO,
    key: Any? = text,
) {
    val provided = LocalTopNotice.current
    val fallback = remember { TopNoticeController() }
    val controller = provided ?: fallback
    LaunchedEffect(key) {
        if (!text.isNullOrBlank()) controller.show(text, kind)
    }
    if (provided == null) {
        FallbackTopNoticeHost(fallback)
    }
}

/**
 * 无宿主注入时的兜底：只在有条目时建 Popup，窗口高度只含
 * 胶囊区，不挡下方触摸。
 */
@Composable
fun FallbackTopNoticeHost(controller: TopNoticeController) {
    if (controller.current == null && controller.progress == null) return
    androidx.compose.ui.window.Popup(
        alignment = Alignment.TopCenter,
        properties = androidx.compose.ui.window.PopupProperties(
            focusable = false,
        ),
    ) {
        TopNoticeHost(controller)
    }
}

/** 按文案分级转发：失败句走错误档，其余普通档。 */
@Composable
fun ForwardTopNoticeAuto(text: String?, key: Any? = text) {
    ForwardTopNotice(
        text = text,
        kind = if (text?.let {
                it.contains("失败") || it.contains("没成功") ||
                    it.contains("打不开") || it.contains("无法")
            } == true
        ) {
            TopNoticeKind.ERROR
        } else {
            TopNoticeKind.INFO
        },
        key = key,
    )
}

@Composable
fun TopNoticeHost(
    controller: TopNoticeController,
    reduceMotion: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val item = controller.current
    LaunchedEffect(controller.timerSeq) {
        val showing = controller.current ?: return@LaunchedEffect
        delay(showing.durationMs)
        controller.dismiss(showing.seq)
    }
    // 脉冲：重复触发时轻微放大回落，不重播入场位移。
    var pulseScale by remember { mutableStateOf(1f) }
    LaunchedEffect(controller.pulseSeq) {
        if (controller.pulseSeq == 0 || reduceMotion) return@LaunchedEffect
        pulseScale = WenwenTokens.Motion.topNoticePulseScale
        delay(WenwenTokens.Motion.topNoticePulseMs.toLong())
        pulseScale = 1f
    }
    // 退场保留帧：宿主实例级持有上一条（codex 评审 #631 附带项）。
    var lastPrimary by remember { mutableStateOf<TopNoticeItem?>(null) }
    var lastSecondary by remember { mutableStateOf<TopNoticeItem?>(null) }
    val primary = controller.progress ?: item
    val secondary = if (controller.progress != null) item else null
    if (primary != null) lastPrimary = primary
    if (secondary != null) lastSecondary = secondary
    // 只占胶囊自身高度，绝不铺满全屏拦截下方触摸，不挤压布局。
    Box(
        modifier = modifier
            .fillMaxWidth()
            .zIndex(WenwenTokens.TopNotice.zIndex),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(
                    top = WenwenTokens.TopNotice.anchorTop,
                    start = WenwenTokens.TopNotice.sideMargin,
                    end = WenwenTokens.TopNotice.sideMargin,
                ),
        ) {
            NoticeSlot(
                visible = primary != null,
                item = primary ?: lastPrimary,
                pulseScale = pulseScale,
                reduceMotion = reduceMotion,
                onDismiss = { seq -> controller.dismiss(seq) },
            )
            if (secondary != null || lastSecondary != null) {
                Spacer(Modifier.height(WenwenTokens.TopNotice.secondaryGap))
                NoticeSlot(
                    visible = secondary != null,
                    item = secondary ?: lastSecondary,
                    pulseScale = 1f,
                    reduceMotion = reduceMotion,
                    onDismiss = { seq -> controller.dismiss(seq) },
                )
            }
        }
    }
}

@Composable
private fun NoticeSlot(
    visible: Boolean,
    item: TopNoticeItem?,
    pulseScale: Float,
    reduceMotion: Boolean,
    onDismiss: (Int) -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = if (reduceMotion) {
            fadeIn(WenwenMotion.noticeFadeSpec(WenwenMotion.standardScheme(), true))
        } else {
            slideInVertically(
                WenwenMotion.noticeSlideSpec(WenwenMotion.standardScheme()),
            ) { -it } + fadeIn(
                WenwenMotion.noticeFadeSpec(WenwenMotion.standardScheme(), false),
            )
        },
        exit = if (reduceMotion) {
            fadeOut(WenwenMotion.noticeFadeSpec(WenwenMotion.standardScheme(), true))
        } else {
            // 退场倒放入场：原路滑回顶部加淡出。
            slideOutVertically(
                WenwenMotion.noticeSlideSpec(WenwenMotion.standardScheme()),
            ) { -it } + fadeOut(
                WenwenMotion.noticeFadeSpec(WenwenMotion.standardScheme(), false),
            )
        },
    ) {
        if (item != null) {
            NoticeCapsule(item, pulseScale, reduceMotion, onDismiss)
        }
    }
}

@Composable
private fun NoticeCapsule(
    item: TopNoticeItem,
    pulseScale: Float,
    reduceMotion: Boolean,
    onDismiss: (Int) -> Unit,
) {
    val colors = LocalWenwenColors.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    // 上滑划走：只允许上移跟手，松手超阈值或上甩达标关闭，否则弹回。
    val dragOffsetY = remember(item.seq) { Animatable(0f) }
    val dismissThresholdPx = with(density) {
        WenwenTokens.TopNotice.swipeDismissThreshold.toPx()
    }
    val dismissVelocityPx = with(density) {
        WenwenTokens.TopNotice.swipeDismissVelocity.toPx()
    }
    LaunchedEffect(item.kind) {
        // 原位变身或换档后拖动偏移归零，不带旧手势位置。
        dragOffsetY.snapTo(0f)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .offset { IntOffset(0, dragOffsetY.value.roundToInt()) }
            .graphicsLayer {
                scaleX = pulseScale
                scaleY = pulseScale
                alpha = dragAlpha(dragOffsetY.value, dismissThresholdPx)
            }
            .shadow(
                elevation = WenwenTokens.TopNotice.shadowElevation,
                shape = WenwenTokens.Radius.capsule,
                ambientColor = colors.shadowAccent.copy(
                    alpha = WenwenTokens.Alpha.cardShadow,
                ),
                spotColor = colors.shadowAccent.copy(
                    alpha = WenwenTokens.Alpha.cardShadow,
                ),
            )
            .clip(WenwenTokens.Radius.capsule)
            .background(colors.surfaceRaised)
            .border(
                WenwenTokens.TopNotice.borderWidth,
                colors.outlineSubtle,
                WenwenTokens.Radius.capsule,
            )
            .then(
                if (item.isProgress) {
                    Modifier
                } else {
                    Modifier.pointerInput(item.seq) {
                        val tracker = VelocityTracker()
                        detectVerticalDragGestures(
                            onDragStart = { tracker.resetTracking() },
                            onDragEnd = {
                                val velocity = tracker.calculateVelocity().y
                                if (-dragOffsetY.value >= dismissThresholdPx ||
                                    velocity <= -dismissVelocityPx
                                ) {
                                    onDismiss(item.seq)
                                } else {
                                    scope.launch {
                                        if (reduceMotion) {
                                            dragOffsetY.snapTo(0f)
                                        } else {
                                            dragOffsetY.animateTo(0f, WenwenMotion.noticeSpringSpec())
                                        }
                                    }
                                }
                            },
                            onDragCancel = {
                                scope.launch { dragOffsetY.animateTo(0f, WenwenMotion.noticeSpringSpec()) }
                            },
                        ) { change, dragAmount ->
                            change.consume()
                            tracker.addPosition(change.uptimeMillis, change.position)
                            scope.launch {
                                dragOffsetY.snapTo(
                                    (dragOffsetY.value + dragAmount).coerceAtMost(0f),
                                )
                            }
                        }
                    }
                },
            )
            .heightIn(min = WenwenTokens.TopNotice.capsuleMinHeight)
            .padding(
                horizontal = WenwenTokens.TopNotice.paddingH,
                vertical = WenwenTokens.TopNotice.paddingV,
            )
            .semantics {
                liveRegion = if (item.kind == TopNoticeKind.ERROR) {
                    LiveRegionMode.Assertive
                } else {
                    LiveRegionMode.Polite
                }
                if (!item.isProgress) {
                    customActions = listOf(
                        CustomAccessibilityAction("关闭通知") {
                            onDismiss(item.seq)
                            true
                        },
                    )
                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NoticeBadge(item.kind, reduceMotion)
        Spacer(Modifier.width(WenwenTokens.Spacing.cardGap))
        Text(
            item.text,
            style = WenwenTokens.Typography.bodyStrong,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (item.actionLabel != null) {
            Spacer(Modifier.width(WenwenTokens.Spacing.cardGap))
            Box(
                modifier = Modifier
                    .heightIn(min = WenwenTokens.Spacing.minTouchTarget)
                    .clip(WenwenTokens.Radius.capsule)
                    .clickable {
                        item.onAction?.invoke()
                        onDismiss(item.seq)
                    }
                    .semantics {
                        contentDescription =
                            item.actionContentDescription ?: item.actionLabel.orEmpty()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .height(WenwenTokens.TopNotice.actionPillHeight)
                        .clip(WenwenTokens.Radius.capsule)
                        .background(colors.accentSoft)
                        .padding(horizontal = WenwenTokens.TopNotice.actionPaddingH),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        item.actionLabel,
                        style = WenwenTokens.Typography.captionStrong,
                        color = colors.accentStrong,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** 语义徽章：成功对勾、错误警告、信息 i、进度环，图标走共享集。 */
/** 上滑拖动淡出：拖满阈值淡出 swipeFadeFactor 比例。 */
private fun dragAlpha(offsetY: Float, thresholdPx: Float): Float =
    1f - (-offsetY / thresholdPx).coerceIn(0f, 1f) *
        WenwenTokens.TopNotice.swipeFadeFactor

@Composable
private fun NoticeBadge(kind: TopNoticeKind, reduceMotion: Boolean) {
    val colors = LocalWenwenColors.current
    // 换档回弹：原位变身时徽章缩放弹簧落位，减少动效直切。
    val badgeScale = remember { Animatable(1f) }
    LaunchedEffect(kind) {
        if (reduceMotion) return@LaunchedEffect
        badgeScale.snapTo(WenwenTokens.TopNotice.badgeMorphFromScale)
        badgeScale.animateTo(1f, WenwenMotion.noticeSpringSpec())
    }
    val (badgeBackground, badgeForeground) = when (kind) {
        TopNoticeKind.SUCCESS -> colors.accentSoft to colors.accentStrong
        TopNoticeKind.ERROR -> colors.dangerContainer to colors.danger
        TopNoticeKind.INFO -> colors.surfaceMuted to colors.textSecondary
        TopNoticeKind.PROGRESS -> colors.accentSoft to colors.accentStrong
    }
    Box(
        modifier = Modifier
            .size(WenwenTokens.TopNotice.badgeSize)
            .graphicsLayer {
                scaleX = badgeScale.value
                scaleY = badgeScale.value
            }
            .clip(CircleShape)
            .background(badgeBackground),
        contentAlignment = Alignment.Center,
    ) {
        key(kind) {
            when (kind) {
                TopNoticeKind.PROGRESS -> CircularProgressIndicator(
                    modifier = Modifier.size(WenwenTokens.TopNotice.badgeIconSize),
                    color = badgeForeground,
                    trackColor = colors.surfaceRaised,
                    strokeWidth = WenwenTokens.TopNotice.progressStrokeWidth,
                )
                else -> Icon(
                    painter = painterResource(
                        when (kind) {
                            TopNoticeKind.SUCCESS -> R.drawable.ic_check
                            TopNoticeKind.ERROR -> R.drawable.ic_warning
                            else -> R.drawable.ic_info
                        },
                    ),
                    contentDescription = null,
                    tint = badgeForeground,
                    modifier = Modifier.size(WenwenTokens.TopNotice.badgeIconSize),
                )
            }
        }
    }
}
