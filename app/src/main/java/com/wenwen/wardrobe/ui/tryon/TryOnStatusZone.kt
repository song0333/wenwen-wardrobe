package com.wenwen.wardrobe.ui.tryon

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.data.tryon.TryOnPageStates
import com.wenwen.wardrobe.ui.theme.LocalContentFontScale
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.LocalWenwenDarkTheme
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.scaledContent
import kotlinx.coroutines.delay

/**
 * 单一动态状态与动作区（Issue #438）：状态一行、主按钮、次动作
 * 与临时提示全部收在一处，替代旧状态行加三步细线加底部日志。
 * 文案与动作只认 tryOnStatusZoneModel 映射表，不暴露后端。
 */
@Composable
internal fun TryOnStatusZone(
    model: TryOnStatusZoneModel,
    transientNotice: String? = null,
    onPrimary: () -> Unit,
    onCancel: (() -> Unit)? = null,
    onRefresh: (() -> Unit)? = null,
    onManualSend: (() -> Unit)? = null,
    /** 生产宿主开走字；预览与截图摆拍关，避免虚拟时钟无限推进。 */
    elapsedTickEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    // 生成中蒙版态（Issue #654）：状态只在蒙版中央说一遍，底部
    // 只留取消主按钮唯一可点；不可取消的忙碌态不渲染假按钮。
    if (model.busyMaskLabel != null) {
        Column(modifier = modifier.fillMaxWidth()) {
            if (model.showCancel && onCancel != null) {
                TryOnPrimaryButton(
                    action = TryOnPrimaryAction("取消", "", true),
                    onClick = onCancel,
                )
            }
            if (transientNotice != null) {
                Spacer(modifier = Modifier.height(WenwenTokens.Spacing.tinyGap))
                Text(
                    transientNotice,
                    style = WenwenTokens.Typography.labelLine
                        .scaledContent(LocalContentFontScale.current),
                    color = colors.textSecondary,
                    modifier = Modifier.semantics {
                        liveRegion = LiveRegionMode.Polite
                    },
                )
            }
        }
        return
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = WenwenTokens.Spacing.minTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(WenwenTokens.TryOn.statusDotSize)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(
                        if (model.activeDot) {
                            colors.accent
                        } else {
                            colors.accent
                        },
                    ),
            )
            Spacer(modifier = Modifier.width(WenwenTokens.Spacing.compactGap))
            Box(modifier = Modifier.weight(1f)) {
                if (model.waitingStartMillis != null) {
                    ElapsedStatusText(
                        statusText = model.statusText,
                        startMillis = model.waitingStartMillis,
                        tickEnabled = elapsedTickEnabled,
                    )
                } else {
                    Text(
                        model.statusText,
                        style = WenwenTokens.Typography.body
                            .copy(lineHeight = WenwenTokens.TryOn.statusTextLineHeight)
                            .scaledContent(LocalContentFontScale.current),
                        color = colors.textPrimary,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics {
                            liveRegion = LiveRegionMode.Polite
                        },
                    )
                }
            }
            if (model.showRefresh && onRefresh != null) {
                Box(
                    modifier = Modifier
                        .size(WenwenTokens.Spacing.minTouchTarget)
                        .clip(WenwenTokens.Radius.capsule)
                        .clickable { onRefresh() }
                        .semantics {
                            role = Role.Button
                            contentDescription = "刷新试穿状态"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_update),
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(WenwenTokens.TryOn.statusIconSize),
                    )
                }
            }
            if (model.showCancel && onCancel != null) {
                Box(
                    modifier = Modifier
                        .height(WenwenTokens.Spacing.minTouchTarget)
                        .clip(WenwenTokens.Radius.capsule)
                        .clickable { onCancel() }
                        .semantics {
                            role = Role.Button
                            contentDescription = "取消这次生成"
                        }
                        .padding(horizontal = WenwenTokens.Spacing.compactGap),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "取消",
                        style = WenwenTokens.Typography.styleTagChipText,
                        color = colors.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(WenwenTokens.Spacing.compactGap))
        TryOnPrimaryButton(action = model.primary, onClick = onPrimary)
        if (model.showManualSend && onManualSend != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(WenwenTokens.Spacing.minTouchTarget)
                    .clip(WenwenTokens.Radius.capsule)
                    .clickable { onManualSend() }
                    .semantics {
                        role = Role.Button
                        contentDescription = "手动发给 Marley"
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "手动发给 Marley",
                    style = WenwenTokens.Typography.labelLine
                        .scaledContent(LocalContentFontScale.current),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (transientNotice != null) {
            Spacer(modifier = Modifier.height(WenwenTokens.Spacing.tinyGap))
            Text(
                transientNotice,
                style = WenwenTokens.Typography.labelLine
                    .scaledContent(LocalContentFontScale.current),
                color = colors.textSecondary,
                modifier = Modifier.semantics {
                    liveRegion = LiveRegionMode.Polite
                },
            )
        }
    }
}

/**
 * 已等待走字隔离子组合（Issue #438）：只在分钟边界更新这一段
 * 文字，不重组整页；无活动单时不启动计时器。
 */
@Composable
private fun ElapsedStatusText(
    statusText: String,
    startMillis: Long,
    tickEnabled: Boolean,
) {
    val colors = LocalWenwenColors.current
    var nowMillis by remember(startMillis) {
        mutableLongStateOf(System.currentTimeMillis())
    }
    LaunchedEffect(startMillis, tickEnabled) {
        if (!tickEnabled) return@LaunchedEffect
        while (true) {
            val elapsed = System.currentTimeMillis() - startMillis
            val toNextMinute = 60_000L - (elapsed % 60_000L)
            delay(toNextMinute.coerceIn(1_000L, 60_000L))
            nowMillis = System.currentTimeMillis()
        }
    }
    Text(
        statusText + " · " +
            TryOnPageStates.elapsedLabel(startMillis, nowMillis),
        style = WenwenTokens.Typography.styleTagChipText
            .scaledContent(LocalContentFontScale.current),
        color = colors.textPrimary,
        maxLines = 4,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** 全宽主按钮：标题加副文案，禁用态同几何占位不跳布局。 */
@Composable
internal fun TryOnPrimaryButton(
    action: TryOnPrimaryAction,
    onClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(WenwenTokens.Size.primaryButtonHeight)
            .clip(WenwenTokens.Radius.capsule)
            .then(
                // 暗色旧底是 accent 平涂（驼），与 primaryGradient
                // 奶油不同；片4 暗换色前暗走平涂保零变化，亮走渐变。
                if (LocalWenwenDarkTheme.current) {
                    Modifier.background(
                        if (action.enabled) {
                            colors.accent
                        } else {
                            colors.accent.copy(
                                alpha = WenwenTokens.Alpha.tryOnPrimaryButtonAlpha,
                            )
                        },
                    )
                } else {
                    Modifier.background(
                        colors.primaryBrush(
                            alpha = if (action.enabled) {
                                1f
                            } else {
                                WenwenTokens.Alpha.tryOnPrimaryButtonAlpha
                            },
                        ),
                    )
                },
            )
            .clickable(enabled = action.enabled) { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = action.label
                if (!action.enabled) selected = false
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                action.label,
                style = WenwenTokens.Typography.tryOnPrimaryButtonText.scaledContent(LocalContentFontScale.current),
                color = WenwenTokens.lightColors.onPrimaryButton,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (action.subtitle.isNotBlank()) Text(
                action.subtitle,
                style = WenwenTokens.Typography.labelLine
                    .scaledContent(LocalContentFontScale.current),
                color = WenwenTokens.lightColors.onPrimaryButton.copy(alpha = WenwenTokens.Alpha.tryOnPrimaryButtonTextAlpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
