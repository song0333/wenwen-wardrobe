package com.wenwen.wardrobe.ui.notice

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.zIndex
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenMotion
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import kotlinx.coroutines.delay

/**
 * 顶部浮层通知统一通道（Issue #547，用户已确认 A 方案）。
 *
 * 规则：瞬时通知一律顶部 Overlay，不占布局、不预留槽、不推挤
 * 主元素与主按钮。机制学 fluxdo toast_service：单一服务持有
 * 当前条目加定时替换，宿主只负责在最上层绘制；本实现为
 * Compose 原生单通道队列，不抄其代码。
 *
 * 队列：错误优先于普通。错误到达抢占正在显示的普通（被抢占
 * 的普通不回队，避免旧句迟到）；普通在错误或带动作条显示期间
 * 排队，上限一条，新普通替换队内旧普通；错误在错误期间排队
 * 上限一条，新错误替换队内旧错误。同文案同级别重复触发只
 * 脉冲并重置时序，不重播入场。时序：错误 4 秒、普通 2.4 秒、
 * 带动作 5 秒。退场倒放入场（上滑加淡出）。
 *
 * z 序：页面内容 < 底栏 < 扇形/抽屉 < 顶部浮层 < 更新弹窗与
 * 系统对话框。宿主在 WenwenApp 内容层之后、更新弹窗之前挂载，
 * 弹窗走独立窗口恒在浮层之上。
 */
enum class TopNoticeKind { INFO, ERROR }

data class TopNoticeItem(
    val seq: Int,
    val text: String,
    val kind: TopNoticeKind,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
    val actionContentDescription: String? = null,
) {
    val durationMs: Long
        get() = when {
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
        if (text.isBlank()) return false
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

    /** 当前条目到时或被动作消费：队内下一条顶上。 */
    fun dismiss(seq: Int): Boolean {
        if (current?.seq != seq) return false
        current = queued
        queued = null
        return true
    }

    fun clear() {
        current = null
        queued = null
    }
}

/** 组合层控制器：状态镜像队列，页面经 CompositionLocal 取用。 */
class TopNoticeController {
    private val queue = TopNoticeQueue()
    var current by mutableStateOf<TopNoticeItem?>(null)
        private set
    var pulseSeq by mutableIntStateOf(0)
        private set
    /** 定时重置序号：重复触发或换条时递增，宿主 effect 以此为键。 */
    var timerSeq by mutableIntStateOf(0)
        private set

    fun show(
        text: String,
        kind: TopNoticeKind = TopNoticeKind.INFO,
        actionLabel: String? = null,
        actionContentDescription: String? = null,
        onAction: (() -> Unit)? = null,
    ) {
        if (queue.show(text, kind, actionLabel, actionContentDescription, onAction)) {
            current = queue.current
            pulseSeq = queue.pulseSeq
            timerSeq++
        }
    }

    fun showError(text: String) = show(text, TopNoticeKind.ERROR)

    fun dismiss(seq: Int) {
        if (queue.dismiss(seq)) {
            current = queue.current
            timerSeq++
        }
    }

    fun clear() {
        queue.clear()
        current = null
        timerSeq++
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
    val fallback = androidx.compose.runtime.remember { TopNoticeController() }
    val controller = provided ?: fallback
    LaunchedEffect(key) {
        if (!text.isNullOrBlank()) controller.show(text, kind)
    }
    if (provided == null) {
        FallbackTopNoticeHost(fallback)
    }
}


/**
 * 无宿主注入时的兜底：零尺寸占位不进布局，按自身在根中的
 * 位置反向偏移，把胶囊锚回屏幕顶部；不建 Popup 第二根，
 * 截图与触摸都不受影响。
 */
@Composable
fun FallbackTopNoticeHost(controller: TopNoticeController) {
    var rootY by androidx.compose.runtime.remember { mutableStateOf(0f) }
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val density = LocalDensity.current
    val widthPx = with(density) { screenWidth.roundToPx() }
    Box(
        modifier = Modifier
            .onGloballyPositioned { rootY = it.positionInRoot().y }
            .layout { measurable, _ ->
                val placeable = measurable.measure(
                    Constraints(maxWidth = widthPx, maxHeight = Constraints.Infinity),
                )
                // 占位零高不进布局，胶囊按根坐标锚回屏幕顶部。
                layout(0, 0) {
                    placeable.placeRelative(0, -rootY.toInt())
                }
            }
    ) {
        Box(modifier = Modifier.requiredWidth(screenWidth)) {
            TopNoticeHost(controller)
        }
    }
}

/** 按文案分级转发：失败句走错误档 4 秒，其余普通档。 */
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
    val colors = LocalWenwenColors.current
    val item = controller.current
    LaunchedEffect(controller.timerSeq) {
        val showing = controller.current ?: return@LaunchedEffect
        delay(showing.durationMs)
        controller.dismiss(showing.seq)
    }
    // 脉冲：重复触发时轻微放大回落，不重播入场位移。
    var pulseScale by androidx.compose.runtime.remember { mutableStateOf(1f) }
    LaunchedEffect(controller.pulseSeq) {
        if (controller.pulseSeq == 0 || reduceMotion) return@LaunchedEffect
        pulseScale = WenwenTokens.Motion.topNoticePulseScale
        delay(WenwenTokens.Motion.topNoticePulseMs.toLong())
        pulseScale = 1f
    }
    // 只占胶囊自身高度，绝不铺满全屏拦截下方触摸。
    Box(
        modifier = modifier
            .fillMaxWidth()
            .zIndex(WenwenTokens.TopNotice.zIndex),
        contentAlignment = Alignment.TopCenter,
    ) {
        AnimatedVisibility(
            visible = item != null,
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
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(
                    top = WenwenTokens.TopNotice.anchorTop,
                    start = WenwenTokens.TopNotice.sideMargin,
                    end = WenwenTokens.TopNotice.sideMargin,
                ),
        ) {
            // 退场动画期间保留最后一帧文案，避免空白胶囊滑出。
            val showing = item ?: lastItem
            if (showing != null) {
                lastItem = showing
                Row(
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = pulseScale
                            scaleY = pulseScale
                        }
                        .shadow(
                            elevation = WenwenTokens.TopNotice.shadowElevation,
                            shape = WenwenTokens.Radius.capsule,
                            ambientColor = colors.accentCamel.copy(
                                alpha = WenwenTokens.Alpha.cardShadow,
                            ),
                            spotColor = colors.accentCamel.copy(
                                alpha = WenwenTokens.Alpha.cardShadow,
                            ),
                        )
                        .clip(WenwenTokens.Radius.capsule)
                        .background(
                            if (showing.kind == TopNoticeKind.ERROR) {
                                colors.accentPink
                            } else {
                                colors.primaryButton
                            },
                        )
                        .heightIn(min = WenwenTokens.Spacing.minTouchTarget)
                        .padding(
                            horizontal = WenwenTokens.TopNotice.paddingH,
                            vertical = WenwenTokens.TopNotice.paddingV,
                        )
                        .semantics {
                            liveRegion = if (showing.kind == TopNoticeKind.ERROR) {
                                LiveRegionMode.Assertive
                            } else {
                                LiveRegionMode.Polite
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        showing.text,
                        style = WenwenTokens.Typography.labelLine,
                        color = if (showing.kind == TopNoticeKind.ERROR) {
                            colors.textPrimary
                        } else {
                            colors.onPrimaryButton
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (showing.actionLabel != null) {
                        Spacer(Modifier.width(WenwenTokens.Spacing.cardGap))
                        Box(
                            modifier = Modifier
                                .heightIn(min = WenwenTokens.Spacing.minTouchTarget)
                                .clip(WenwenTokens.Radius.capsule)
                                .clickable {
                                    showing.onAction?.invoke()
                                    controller.dismiss(showing.seq)
                                }
                                .semantics {
                                    contentDescription =
                                        showing.actionContentDescription
                                            ?: showing.actionLabel.orEmpty()
                                }
                                .padding(
                                    horizontal = WenwenTokens.Spacing.cardGap,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                showing.actionLabel,
                                style = WenwenTokens.Typography.labelLine,
                                color = colors.accentPink,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

// 退场保留帧：进程内单宿主，静态持有上一条即可。
private var lastItem: TopNoticeItem? = null
