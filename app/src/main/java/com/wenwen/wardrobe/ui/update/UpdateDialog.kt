package com.wenwen.wardrobe.ui.update

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.update.UpdatePromptPolicy

/**
 * 应用内升级弹窗（Issue #157）：标题是版本号，正文是这个版本的升级详情。
 *
 * 现有风格最小改：卡面、文字、主按钮全用现有令牌，亮白暗暖黑，
 * 不加新颜色。升级详情再长也只在弹窗里滚动，不溢出屏幕；
 * 两个按钮触摸目标都不小于 44dp，标题和按钮 TalkBack 可读。
 * 卡片单独成组件，361x800 亮暗截图基准直接截卡片整屏。
 */
@Composable
fun UpdateDialog(
    versionName: String,
    releaseNotes: String,
    channelLabel: String,
    onUpdateNow: () -> Unit,
    onLater: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    // 全屏窗口加自绘遮罩：遮罩、卡片宽度和窗口层级都是真实弹窗，
    // 361x800 截图基准截的就是这个窗口；点遮罩与点稍后同义。
    Dialog(
        onDismissRequest = onLater,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(colors.imageBadgeBackground)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onLater,
                )
                .semantics { contentDescription = "关闭升级弹窗" },
            contentAlignment = Alignment.Center,
        ) {
            UpdateDialogCard(
                versionName = versionName,
                releaseNotes = releaseNotes,
                channelLabel = channelLabel,
                onUpdateNow = onUpdateNow,
                onLater = onLater,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = WenwenTokens.Spacing.pageMargin)
                    // 卡片内点按只消费不穿透到遮罩关闭；滚动与按钮不受影响。
                    .pointerInput(Unit) { detectTapGestures { } },
            )
        }
    }
}

@Composable
fun UpdateDialogCard(
    versionName: String,
    releaseNotes: String,
    channelLabel: String,
    onUpdateNow: () -> Unit,
    onLater: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Surface(
        modifier = modifier,
        shape = WenwenTokens.Radius.cardLarge,
        color = colors.settingsCardSurface,
        contentColor = colors.textPrimary,
    ) {
        Column(Modifier.padding(WenwenTokens.Spacing.sectionGap)) {
            Text(
                UpdatePromptPolicy.title(versionName),
                style = WenwenTokens.Typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
            Text(
                "有新版本啦 · $channelLabel，升级详情可上下滑动",
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
            // Issue #230：正文独立滚动容器，限高 320dp 内可滑到底看全文，
            // 容器带语义说明可滚动；短日志不撑高。
            Column(
                Modifier
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState())
                    .semantics { contentDescription = "升级详情，可上下滑动看全文" },
            ) {
                // 逐行渲染：长日志每行独立节点，滚动到底末行可达可读。
                releaseNotes.trim()
                    .ifBlank { "这次更新没有附说明，更新后可以在设置页查看。" }
                    .lines()
                    .forEach { line ->
                        Text(
                            line,
                            style = WenwenTokens.Typography.caption
                                .copy(lineHeight = 20.sp),
                            color = colors.textPrimary,
                        )
                    }
            }
            Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
            Text(
                "点稍后，这个版本不再自动弹出，可在设置里更新。",
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(WenwenTokens.Spacing.sectionGap))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = onLater,
                    modifier = Modifier.heightIn(
                        min = WenwenTokens.Spacing.minTouchTarget,
                    ),
                ) {
                    Text(
                        "稍后",
                        style = WenwenTokens.Typography.body,
                        color = colors.textSecondary,
                    )
                }
                Spacer(Modifier.width(WenwenTokens.Spacing.cardGap))
                Button(
                    onClick = onUpdateNow,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryButton,
                        contentColor = colors.onPrimaryButton,
                    ),
                    shape = WenwenTokens.Radius.capsule,
                    modifier = Modifier.heightIn(
                        min = WenwenTokens.Spacing.minTouchTarget,
                    ),
                ) {
                    Text("立即更新", style = WenwenTokens.Typography.body)
                }
            }
        }
    }
}
