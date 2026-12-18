package com.wenwen.wardrobe.ui.settingsdetail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens

/**
 * 23–29 共用件。几何按 docs/FLOW-DESIGN-SPEC.md 元素契约与设计图实测：
 * 页边距 20，标题衬线 19sp 居中，副题 10.5sp，卡片行高 64 圆角 14、
 * 行距 76（间隔 12），行标题 13.5sp、说明 10.5sp，开关 44x24，
 * 主按钮 x20 w321 y700 h52 圆角 26（800 视口底距 48），脚注 10.5sp。
 * 颜色只引用 DesignTokens；字号以七档令牌为基底按契约 copy。
 * 与 16/17 的 FlowImportCommon 同口径但独立实现，不改共享组件。
 */


/**
 * 七页状态同步：本地变更即时经 onStateChange 保存；接线方异步结果
 * 通过新的 initialState 回填（检查/下载/备份完成、权限变化等），
 * 回填后控制器基于最新状态，不停留在旧快照的中间态。
 * 执行类回调返回 true 才表示已同步完成；返回 false（未接线、异步
 * 进行中或失败）界面不报成功，完成结果经 initialState 回填呈现。
 */
internal class SettingsDetailBinding(
    val controller: SettingsDetailController,
    val state: SettingsDetailState,
    val apply: (SettingsDetailState) -> Unit,
)

@Composable
internal fun rememberSettingsDetailBinding(
    initialState: SettingsDetailState,
    onStateChange: (SettingsDetailState) -> Unit,
): SettingsDetailBinding {
    var state by remember { mutableStateOf(initialState) }
    var lastExternal by remember { mutableStateOf(initialState) }
    LaunchedEffect(initialState) {
        if (initialState != lastExternal) {
            lastExternal = initialState
            state = initialState
        }
    }
    val controller = remember(state) { SettingsDetailController(state) }
    return SettingsDetailBinding(controller, state) { next ->
        state = next
        onStateChange(next)
    }
}

@Composable
internal fun SettingsDetailScaffold(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    primaryButtonText: String? = null,
    primaryButtonEnabled: Boolean = true,
    onPrimaryButton: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val colors = LocalWenwenColors.current
    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(
        Modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            ),
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = WenwenTokens.Spacing.pageMargin)
                .padding(
                    top = 26.dp,
                    bottom = navigationBarBottom +
                        if (primaryButtonText != null) 140.dp else 32.dp,
                ),
        ) {
            // 标题栏：返回热区 44，标题相对整页居中
            Box(Modifier.fillMaxWidth().heightIn(min = 42.dp)) {
                Box(
                    Modifier.align(Alignment.CenterStart)
                        .size(WenwenTokens.Spacing.minTouchTarget)
                        .clickable(role = Role.Button, onClickLabel = "返回", onClick = onBack)
                        .semantics { contentDescription = "返回" },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_left),
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Text(
                    title,
                    style = WenwenTokens.Typography.titleSmall.copy(
                        fontSize = 19.sp,
                        lineHeight = 24.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.Center).semantics { heading() },
                )
            }
            Text(
                subtitle,
                style = WenwenTokens.Typography.label.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(18.dp))
            content()
        }
        if (primaryButtonText != null) {
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .padding(
                        start = WenwenTokens.Spacing.pageMargin,
                        end = WenwenTokens.Spacing.pageMargin,
                        bottom = navigationBarBottom + 48.dp,
                    )
                    .height(52.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(
                        colors.primaryButton.copy(alpha = if (primaryButtonEnabled) 1f else 0.4f),
                    )
                    .clickable(
                        enabled = primaryButtonEnabled,
                        role = Role.Button,
                        onClick = onPrimaryButton,
                    )
                    .semantics { contentDescription = primaryButtonText },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    primaryButtonText,
                    style = WenwenTokens.Typography.body.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onPrimaryButton,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 卡片行：高 64 圆角 14 描边，左标题+说明，右开关/chevron/选中勾。 */
@Composable
internal fun SettingsCardRow(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    showChevron: Boolean = false,
    showCheck: Boolean = false,
    showDot: Boolean = false,
    switchChecked: Boolean? = null,
    onSwitchChange: ((Boolean) -> Unit)? = null,
    selected: Boolean? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = LocalWenwenColors.current
    val interaction = when {
        switchChecked != null && onSwitchChange != null -> Modifier.toggleable(
            value = switchChecked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = onSwitchChange,
        )
        selected != null && onClick != null -> Modifier.selectable(
            selected = selected,
            enabled = enabled,
            role = Role.RadioButton,
            onClick = onClick,
        )
        onClick != null -> Modifier.clickable(
            enabled = enabled,
            role = Role.Button,
            onClickLabel = title,
            onClick = onClick,
        )
        else -> Modifier
    }
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.settingsCardSurface)
            .border(1.dp, colors.bottomBarBorder, RoundedCornerShape(14.dp))
            .then(interaction)
            .semantics(mergeDescendants = true) {
                contentDescription = "$title，$description"
                if (selected != null) this.selected = selected
            }
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .alpha(if (enabled) 1f else 0.45f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = WenwenTokens.Typography.caption.copy(
                        fontSize = 13.5.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (showDot) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier.size(7.dp).clip(RoundedCornerShape(50))
                            .background(colors.accentPink)
                            .semantics { contentDescription = "有待处理提醒" },
                    )
                }
            }
            Text(
                description,
                style = WenwenTokens.Typography.label.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
                color = colors.textSecondary,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (switchChecked != null) {
            // 契约开关 44x24，蜜桃开、surface 底关，整行是触摸目标
            Box(
                Modifier.size(width = 44.dp, height = 24.dp)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(if (switchChecked) colors.accentPink else colors.settingsSegmentTrack)
                    .padding(2.dp),
            ) {
                Box(
                    Modifier.align(
                        if (switchChecked) Alignment.CenterEnd else Alignment.CenterStart,
                    ).size(20.dp).clip(WenwenTokens.Radius.capsule)
                        .background(colors.settingsSwitchThumb),
                )
            }
        } else if (showCheck) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = colors.accentCamel,
                modifier = Modifier.size(20.dp),
            )
        } else if (showChevron) {
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
internal fun SettingsRowGap() {
    Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
}

@Composable
internal fun SettingsFootnote(text: String) {
    Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
    Text(
        text,
        style = WenwenTokens.Typography.label.copy(fontSize = 10.5.sp, lineHeight = 15.sp),
        color = LocalWenwenColors.current.textSecondary,
    )
}

/** 状态提示行（失败/进度/完成），TalkBack 实时播报。 */
@Composable
internal fun SettingsStatusText(text: String) {
    Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
    Text(
        text,
        style = WenwenTokens.Typography.caption.copy(fontSize = 12.sp, lineHeight = 17.sp),
        color = LocalWenwenColors.current.textPrimary,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** 展开区小按钮：视觉胶囊高 32，触摸区补到 44。 */
@Composable
internal fun SettingsSmallButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    filled: Boolean = false,
) {
    val colors = LocalWenwenColors.current
    Box(
        Modifier.height(WenwenTokens.Spacing.minTouchTarget)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = text }
            .alpha(if (enabled) 1f else 0.45f),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.heightIn(min = 32.dp).clip(RoundedCornerShape(16.dp))
                .background(if (filled) colors.chipSelected else colors.surface)
                .border(
                    1.dp,
                    if (filled) colors.chipSelected else colors.bottomBarBorder,
                    RoundedCornerShape(16.dp),
                )
                .padding(horizontal = 14.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text,
                style = WenwenTokens.Typography.caption.copy(fontSize = 12.sp),
                color = if (filled) colors.onChipSelected else colors.textPrimary,
                maxLines = 1,
            )
        }
    }
}
