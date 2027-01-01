package com.wenwen.wardrobe.ui.tryon

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.theme.LocalContentFontScale
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.LocalWenwenDarkTheme
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.scaledContent

/**
 * 试穿主动作区（Issue #438 映射表，#684 删状态文字行）：
 * 状态全归主按钮与生成蒙版——平时「开始试穿」，生成中蒙版
 * 中央状态词加已等待计时、底部只留取消（Layout A），失败
 * 主按钮「再试一次」副文案带人话原因，无衣服主按钮置灰。
 * 刷新、取消、手动发送是条件次动作，只在对应状态出现一行；
 * 持续结果提示保留内联在按钮下，不占常驻行。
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
    /** 全空槽时置灰主按钮（Issue #684），与状态映射的可用态取与。 */
    primaryEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    // 生成中蒙版态（Issue #654）：状态与计时只在蒙版中央说
    // 一遍，底部只留取消主按钮唯一可点；不可取消的忙碌态
    // 不渲染假按钮。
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
        TryOnPrimaryButton(
            action = model.primary.copy(
                enabled = model.primary.enabled && primaryEnabled,
            ),
            onClick = onPrimary,
        )
        val showManual = model.showManualSend && onManualSend != null
        val showRefresh = model.showRefresh && onRefresh != null
        val showCancel = model.showCancel && onCancel != null
        if (showManual || showRefresh || showCancel) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showManual) {
                    Box(
                        modifier = Modifier
                            .height(WenwenTokens.Spacing.minTouchTarget)
                            .clip(WenwenTokens.Radius.capsule)
                            .clickable(enabled = primaryEnabled) {
                                onManualSend()
                            }
                            .semantics {
                                role = Role.Button
                                contentDescription = "手动发给 Marley"
                            }
                            .padding(
                                horizontal = WenwenTokens.Spacing.compactGap,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "手动发给 Marley",
                            style = WenwenTokens.Typography.labelLine
                                .scaledContent(LocalContentFontScale.current),
                            color = if (primaryEnabled) {
                                colors.textSecondary
                            } else {
                                colors.textSecondary.copy(
                                    alpha = WenwenTokens.Alpha.disabled,
                                )
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (showRefresh) {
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
                            modifier = Modifier
                                .size(WenwenTokens.TryOn.statusIconSize),
                        )
                    }
                }
                if (showCancel) {
                    Box(
                        modifier = Modifier
                            .height(WenwenTokens.Spacing.minTouchTarget)
                            .clip(WenwenTokens.Radius.capsule)
                            .clickable { onCancel() }
                            .semantics {
                                role = Role.Button
                                contentDescription = "取消这次生成"
                            }
                            .padding(
                                horizontal = WenwenTokens.Spacing.compactGap,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "取消",
                            style = WenwenTokens.Typography.labelLine
                                .scaledContent(LocalContentFontScale.current),
                            color = colors.textSecondary,
                            maxLines = 1,
                        )
                    }
                }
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
