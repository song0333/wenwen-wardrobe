package com.wenwen.wardrobe.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens

/**
 * 二级共享 Header（Issue #401 方案 C）：原 FlowHeader、SelectorHeader、
 * SettingsDetailScaffold 内嵌栏三套合并为一套。顶距 8、边距 16、
 * 标题 15sp 衬线 SemiBold（#524 三档正文档） 相对整页居中、标题行 44、顶栏总高 52，
 * 副题 13sp 居中不计入 52，副题到内容统一 14（组件内含）。
 * 内容区边距保留各页契约 20，登记为有意差异：调用方外层水平
 * 边距为 pageMargin 20，本组件向两侧各扩 4 使 Header 边距为 16，
 * 返回箭头与内容左缘差 4。140% 系统字号标题行最小高随内容长高。
 * TalkBack 顺序：返回、标题、副题、右侧动作。
 */
@Composable
fun WenwenSecondaryHeader(
    title: String,
    subtitle: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    isDemo: Boolean = false,
    /** 调用方外层水平边距，组件据此扩缩使 Header 边距恒为 16。 */
    parentMargin: Dp = WenwenTokens.Spacing.pageMargin,
    /** 右上角操作（如编辑单品更多菜单 Issue #366），缺省不占位。 */
    actions: @Composable () -> Unit = {},
) {
    val colors = LocalWenwenColors.current
    val expand = parentMargin - WenwenTokens.Header.sideMargin
    Column(
        modifier = modifier
            .layout { measurable, constraints ->
                val extra = expand.roundToPx() * 2
                val placeable = measurable.measure(
                    constraints.copy(
                        minWidth = constraints.maxWidth + extra,
                        maxWidth = constraints.maxWidth + extra,
                    ),
                )
                layout(constraints.maxWidth, placeable.height) {
                    placeable.place(-expand.roundToPx(), 0)
                }
            }
            .fillMaxWidth()
            // 扩宽后左缘即 Header 边距 16，不再叠加水平内边距
            .padding(top = WenwenTokens.Header.topInset),
    ) {
        Box(
            Modifier.fillMaxWidth()
                .heightIn(min = WenwenTokens.Header.secondaryTitleRowHeight),
        ) {
            Box(
                Modifier.align(Alignment.CenterStart)
                    .size(WenwenTokens.Header.backTouchSize)
                    .clickable(role = Role.Button, onClickLabel = "返回", onClick = onBack)
                    .semantics { contentDescription = "返回"; traversalIndex = 0f },
                contentAlignment = Alignment.CenterStart,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_left),
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(WenwenTokens.Header.backIconSize),
                )
            }
            Text(
                title,
                style = WenwenTokens.Typography.headerSecondaryTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center)
                    .padding(horizontal = WenwenTokens.Header.backTouchSize)
                    .semantics { heading(); traversalIndex = 1f },
            )
            Box(Modifier.align(Alignment.CenterEnd).semantics { traversalIndex = 3f }) {
                if (isDemo) DemoBadge() else actions()
            }
        }
        if (subtitle != null) Text(
            subtitle,
            style = WenwenTokens.Typography.headerSecondarySubtitle,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().semantics { traversalIndex = 2f },
        )
        if (subtitle != null) Spacer(Modifier.height(WenwenTokens.Header.secondarySubtitleGap))
    }
}
