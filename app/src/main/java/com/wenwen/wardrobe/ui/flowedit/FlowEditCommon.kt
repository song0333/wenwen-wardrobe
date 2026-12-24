package com.wenwen.wardrobe.ui.flowedit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.layout.wenwenScrollableContent
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.components.WenwenSecondaryHeader

/**
 * 20/21/22 二级流程共用件（Issue #87）。几何按 docs/FLOW-DESIGN-SPEC.md
 * 元素契约与设计图实测：页边距 20，标题衬线 15sp 居中，副题 13sp（#524 三档），
 * 主按钮高 52 圆角 26，胶囊视觉高 32 圆角 16，卡片圆角 14。
 * 标题栏、主按钮、胶囊、状态提示复用 flowimport 包 internal 共用件，
 * 本文件只补三页特有的页壳、字段行与照片占位。颜色只引用 DesignTokens。
 * 本包导航入口接线见 WenwenApp（Issue #87 集成）。
 */

/**
 * 页壳：顶部安全区 + 标题栏 + 可滚动内容 + 底部固定区。
 * 内容区可滚动保证字体放大时不截断主按钮；361x800 正常字号下
 * 内容不滚动，几何与设计图一致。底部留白避开导航栏安全区。
 */
@Composable
internal fun FlowEditScaffold(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    bottom: @Composable () -> Unit,
    /** 标题栏右上角操作（Issue #366 更多菜单），缺省不占位。 */
    headerActions: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = Modifier.fillMaxSize()
            .background(colors.pageBackground)
            .padding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                ).asPaddingValues(),
            )
            .padding(horizontal = WenwenTokens.Spacing.pageMargin)
            // 键盘避让统一走共享 Modifier：收起为导航栏+16，与迁移前一致
            .wenwenScrollableContent(bottomOccupied = WenwenTokens.FlowEdit.scaffoldBottomOccupied),
    ) {
        WenwenSecondaryHeader(
            title = title, subtitle = subtitle, onBack = onBack,
            actions = headerActions,
        )
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            content()
        }
        bottom()
    }
}

/** 字段标签。设计图 12sp 次文字。 */
@Composable
internal fun FlowFieldLabel(text: String, modifier: Modifier = Modifier) {
    val colors = LocalWenwenColors.current
    Text(
        text,
        style = WenwenTokens.Typography.imageBadgeLine,
        color = colors.textSecondary,
        modifier = modifier,
    )
}

/**
 * 字段行：surface 底描边圆角 14，高 52，右侧 chevron。
 * 可点区整行，热区不小于 44dp。
 */
@Composable
internal fun FlowFieldRow(
    text: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = modifier.fillMaxWidth().height(WenwenTokens.FlowEdit.fieldRowHeight)
            .clip(WenwenTokens.Radius.cardSmall)
            .background(colors.surface)
            .border(1.dp, colors.iconBackground, WenwenTokens.Radius.cardSmall)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription }
            .padding(horizontal = WenwenTokens.Spacing.contentGap),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text,
            style = WenwenTokens.Typography.body.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary,
            maxLines = 1,
        )
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.align(Alignment.CenterEnd).size(WenwenTokens.FlowEdit.fieldRowIconSize),
        )
    }
}

/**
 * 照片占位：商品图卡底 + 共享集裙子图标驼色描边。
 * 设计图衣服为占位图形，正式接线后换真实单品照片，布局不变。
 * 照片不随暗色模式变暗，底色走 productCardBackground 令牌。
 */
@Composable
internal fun FlowPhotoPlaceholder(
    label: String?,
    modifier: Modifier = Modifier,
    iconSize: Int = 56,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = modifier
            .clip(WenwenTokens.Radius.smallSurface)
            .background(colors.productCardBackground)
            .semantics { contentDescription = label ?: "单品照片" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_dress),
            contentDescription = null,
            tint = colors.accentCamel,
            modifier = Modifier.size(iconSize.dp),
        )
        if (!label.isNullOrBlank()) {
            Text(
                label,
                style = WenwenTokens.Typography.micro,
                color = colors.textSecondary,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = WenwenTokens.Spacing.inlineGap),
                maxLines = 1,
            )
        }
    }
}
