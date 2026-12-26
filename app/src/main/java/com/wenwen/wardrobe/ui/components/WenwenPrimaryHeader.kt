package com.wenwen.wardrobe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens

/**
 * 一级共享 Header（Issue #401 方案 C 分层混合）：四根页共用。
 * 顶距 8、边距 16、标题 24sp 衬线 SemiBold 左对齐、副标题一行（可无）、
 * 右侧动作槽，总高 64（顶距 8 加内容 56）。几何与字号只引用
 * WenwenTokens.Header 与 Typography Header 档位，页面不手写数值。
 * 内容区边距保留各页契约；调用方给 Header 加
 * Header.sideMargin 水平边距（今日/搭配页边距已是 16，衣橱与
 * 设置只给 Header 行加 16，内容仍 13/12）。140% 系统字号下
 * 内容行用最小高随文字长高
 * 推内容，不遮挡；标题副标题单行省略，动作槽垂直居中。
 */
@Composable
fun WenwenPrimaryHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    isDemo: Boolean = false,
    /** 今日页日期行粉点，保留既有标识；其余根页不传。 */
    subtitleLeadingDot: Boolean = false,
    actions: @Composable () -> Unit = {},
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = WenwenTokens.Header.topInset)
            .heightIn(min = WenwenTokens.Header.primaryContentHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
            ) {
                Text(
                    title,
                    style = WenwenTokens.Typography.headerPrimaryTitle,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .semantics { heading() },
                )
                if (isDemo) DemoBadge()
            }
            // 无副标题整行不组合不留空高（Issue #598 搭配页去常驻
            // 手势小字）；其余根页传副标题口径不变。
            if (!subtitle.isNullOrBlank()) Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.badgeGap),
            ) {
                if (subtitleLeadingDot) {
                    Box(
                        Modifier
                            .size(WenwenTokens.Header.subtitleDotSize)
                            .clip(CircleShape)
                            .background(colors.accentPink),
                    )
                }
                Text(
                    subtitle,
                    style = WenwenTokens.Typography.headerPrimarySubtitle,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        actions()
    }
}
