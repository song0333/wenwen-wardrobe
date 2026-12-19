package com.wenwen.wardrobe.ui.update

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.update.UpdatePromptPolicy

/**
 * 应用内升级弹窗（Issue #157）：标题是版本号，正文是这个版本的升级详情。
 *
 * 现有风格最小改：卡面、文字、主按钮全用现有令牌，亮白暗暖黑，
 * 不加新颜色。升级详情再长也只在弹窗里滚动，不溢出屏幕；
 * 两个按钮触摸目标都不小于 44dp，标题和按钮 TalkBack 可读。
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
    AlertDialog(
        onDismissRequest = onLater,
        containerColor = colors.settingsCardSurface,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textPrimary,
        shape = WenwenTokens.Radius.cardLarge,
        title = {
            Text(
                UpdatePromptPolicy.title(versionName),
                style = WenwenTokens.Typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        },
        text = {
            Column {
                Text(
                    "有新版本啦 · $channelLabel，升级详情可上下滑动",
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                Text(
                    releaseNotes.trim().ifBlank {
                        "这次更新没有附说明，更新后可以在设置页查看。"
                    },
                    style = WenwenTokens.Typography.caption.copy(lineHeight = 20.sp),
                    color = colors.textPrimary,
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                )
                Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                Text(
                    "点稍后，这个版本不再自动弹出，可在设置里更新。",
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onUpdateNow,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primaryButton,
                    contentColor = colors.onPrimaryButton,
                ),
                shape = WenwenTokens.Radius.capsule,
                modifier = Modifier.heightIn(min = WenwenTokens.Spacing.minTouchTarget),
            ) {
                Text("立即更新", style = WenwenTokens.Typography.body)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onLater,
                modifier = Modifier.heightIn(min = WenwenTokens.Spacing.minTouchTarget),
            ) {
                Text(
                    "稍后",
                    style = WenwenTokens.Typography.body,
                    color = colors.textSecondary,
                )
            }
        },
    )
}
