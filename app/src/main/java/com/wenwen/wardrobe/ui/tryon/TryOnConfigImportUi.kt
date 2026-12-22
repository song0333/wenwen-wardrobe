package com.wenwen.wardrobe.ui.tryon

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.data.tryon.TryOnConfigImport
import com.wenwen.wardrobe.data.tryon.TryOnSemiAuto
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 试穿队列配置卡与导入弹窗（Issue #402 四屏定版）：
 * 未配置、确认导入、已配置加连通性三步、导入失败。
 * 入口只在隐私与数据页；令牌只显尾号；同意单独处理不随导入。
 */
@Composable
fun TryOnQueueConfigCard(
    config: TryOnSemiAuto.Config,
    freshness: TryOnConfigImport.ConfigFreshness,
    health: TryOnConfigImport.HealthResult?,
    busy: Boolean,
    onImport: () -> Unit,
    onManual: () -> Unit,
    onRetest: () -> Unit,
    onClear: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    val configured = config.isConfigured
    Column(
        Modifier.fillMaxWidth()
            .background(colors.settingsCardSurface, RoundedCornerShape(16.dp))
            .border(1.dp, colors.bottomBarBorder, RoundedCornerShape(16.dp))
            .padding(16.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "试穿队列",
                style = WenwenTokens.Typography.titleSmall.copy(
                    fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                ),
                color = colors.textPrimary,
            )
            StatusPill(
                text = when {
                    !configured -> "未配置"
                    freshness == TryOnConfigImport.ConfigFreshness.EXPIRED -> "已过期"
                    else -> "已配置"
                },
                active = configured &&
                    freshness != TryOnConfigImport.ConfigFreshness.EXPIRED,
            )
        }
        Spacer(Modifier.height(10.dp))
        if (!configured) {
            Text(
                "尚未连接试穿队列，导入或手动填写后即可开始使用。",
                style = WenwenTokens.Typography.body.copy(fontSize = 13.sp, lineHeight = 19.sp),
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
            PrimaryButton("导入配置文件", enabled = !busy, onClick = onImport)
            Spacer(Modifier.height(10.dp))
            SecondaryButton("手动填写", enabled = !busy, onClick = onManual)
            Spacer(Modifier.height(12.dp))
            Text(
                "说明：同意不会随配置文件导入。导入只包含队列地址与令牌信息，不含隐私授权。",
                style = WenwenTokens.Typography.caption.copy(fontSize = 12.sp, lineHeight = 17.sp),
                color = colors.textSecondary,
            )
        } else {
            ReadOnlyRow("队列地址", config.baseUrl)
            ReadOnlyRow("令牌尾号", "•••• ${config.tokenTail}")
            config.issuer?.let { ReadOnlyRow("签发方", it) }
            config.expiresAtMillis?.let { expiresAt ->
                ReadOnlyRow("过期日期", formatDate(expiresAt))
            }
            when (freshness) {
                TryOnConfigImport.ConfigFreshness.EXPIRED -> {
                    Spacer(Modifier.height(10.dp))
                    NoticeBox(
                        "试穿配置已过期，已暂停新建试穿上传。" +
                            "请导入新配置文件，或用手动转发；排队中的请求仍可查看和取消。",
                    )
                }
                TryOnConfigImport.ConfigFreshness.EXPIRING_SOON -> {
                    Spacer(Modifier.height(10.dp))
                    NoticeBox(
                        "试穿配置将在 7 天内过期，请尽快导入新配置文件。" +
                            "提醒期间仍可正常使用。",
                    )
                }
                else -> Unit
            }
            Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
            SecondaryButton(
                if (busy) "测试中…" else "重新测试",
                enabled = !busy,
                onClick = onRetest,
            )
            if (health != null) {
                Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                Text(
                    "最近一次连接测试",
                    style = WenwenTokens.Typography.caption.copy(fontSize = 12.sp),
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(8.dp))
                HealthSteps(health)
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onImport, enabled = !busy) {
                    Text("导入新配置文件", color = colors.accentCamel)
                }
                TextButton(onClick = onManual, enabled = !busy) {
                    Text("手动填写", color = colors.accentCamel)
                }
                TextButton(onClick = onClear, enabled = !busy) {
                    Text("清空配置", color = colors.textSecondary)
                }
            }
            Text(
                "同意单独处理，不随配置文件导入。导入只包含队列地址与令牌信息。",
                style = WenwenTokens.Typography.caption.copy(fontSize = 12.sp, lineHeight = 17.sp),
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun StatusPill(text: String, active: Boolean) {
    val colors = LocalWenwenColors.current
    Row(
        Modifier.clip(RoundedCornerShape(12.dp))
            .background(if (active) colors.iconBackground else colors.surface)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(7.dp).height(7.dp).clip(CircleShape)
                .background(if (active) colors.accentCamel else colors.textSecondary),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text,
            style = WenwenTokens.Typography.caption.copy(fontSize = 12.sp),
            color = colors.textPrimary,
        )
    }
}

@Composable
private fun ReadOnlyRow(label: String, value: String) {
    val colors = LocalWenwenColors.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            label,
            style = WenwenTokens.Typography.caption.copy(fontSize = 12.5.sp),
            color = colors.textSecondary,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            style = WenwenTokens.Typography.caption.copy(fontSize = 12.5.sp),
            color = colors.textPrimary,
        )
    }
}

@Composable
private fun NoticeBox(text: String) {
    val colors = LocalWenwenColors.current
    Box(
        Modifier.fillMaxWidth()
            .background(colors.iconBackground, RoundedCornerShape(12.dp))
            .padding(12.dp),
    ) {
        Text(
            text,
            style = WenwenTokens.Typography.caption.copy(fontSize = 12.5.sp, lineHeight = 18.sp),
            color = colors.textPrimary,
        )
    }
}

@Composable
private fun PrimaryButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(if (enabled) colors.primaryButton else colors.surface)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = text },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = WenwenTokens.Typography.body.copy(
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            ),
            color = if (enabled) colors.onPrimaryButton else colors.textSecondary,
        )
    }
}

@Composable
private fun SecondaryButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .border(1.dp, colors.bottomBarBorder, RoundedCornerShape(24.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = text },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = WenwenTokens.Typography.body.copy(fontSize = 15.sp),
            color = if (enabled) colors.textPrimary else colors.textSecondary,
        )
    }
}

/** 连通性三步逐项展示：地址可达、令牌有效、队列健康。 */
@Composable
fun TryOnHealthSteps(health: TryOnConfigImport.HealthResult) {
    HealthSteps(health)
}

@Composable
private fun HealthSteps(health: TryOnConfigImport.HealthResult) {
    val colors = LocalWenwenColors.current
    val labels = listOf(
        "地址可达" to "已连接到队列服务",
        "令牌有效" to "令牌校验通过",
        "队列健康" to "服务状态正常",
    )
    Column {
        labels.forEachIndexed { index, (title, subtitle) ->
            val passed = health.stepStates.getOrElse(index) { false }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.width(22.dp).height(22.dp).clip(CircleShape)
                        .background(
                            if (passed) colors.accentCamel else colors.surface,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (passed) "✓" else "!",
                        style = WenwenTokens.Typography.caption.copy(
                            fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        ),
                        color = if (passed) colors.onPrimaryButton else colors.textSecondary,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        title,
                        style = WenwenTokens.Typography.body.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = colors.textPrimary,
                    )
                    Text(
                        if (passed) subtitle else "这一步没有通过",
                        style = WenwenTokens.Typography.caption.copy(fontSize = 12.sp),
                        color = colors.textSecondary,
                    )
                }
            }
            if (index < labels.lastIndex) Spacer(Modifier.height(10.dp))
        }
    }
}

/**
 * 确认导入弹窗：核对签发方、队列地址、令牌尾号、过期日期与签名
 * 验证通过标识，明示这会替换当前配置；取消不写入、不动旧配置。
 */
@Composable
fun TryOnImportConfirmDialog(
    staged: TryOnConfigImport.StagedConfig,
    oldHostLabel: String?,
    busy: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("确认导入") },
        text = {
            Column {
                Text(
                    "请核对以下信息，签名验证已通过。",
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(10.dp))
                ReadOnlyRow("签发方", staged.issuer)
                ReadOnlyRow("队列地址", staged.queueUrl)
                ReadOnlyRow("令牌尾号", "•••• ${staged.tokenTail}")
                ReadOnlyRow("过期日期", formatDate(staged.expiresAtMillis))
                if (oldHostLabel != null) {
                    ReadOnlyRow("当前队列", oldHostLabel)
                }
                Spacer(Modifier.height(12.dp))
                NoticeBox(
                    "这会替换当前配置。确认后会先自动测试连接，" +
                        "三步都通过才换成新配置；测试失败旧配置仍可用。",
                )
                if (busy) {
                    Spacer(Modifier.height(10.dp))
                    Text("正在测试连接…", color = colors.textSecondary)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !busy) {
                Text(if (busy) "测试中…" else "确认导入")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("取消") }
        },
    )
}

/**
 * 导入失败弹窗：分开写清失败原因、明示当前配置没有被替换，
 * 给重试与改用手动填写两个出口。
 */
@Composable
fun TryOnImportFailureDialog(
    failure: TryOnConfigImport.Failure,
    hadConfig: Boolean,
    onRetry: () -> Unit,
    onManual: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("导入失败") },
        text = {
            Column {
                Text(
                    failure.title,
                    style = WenwenTokens.Typography.body.copy(
                        fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Text(failure.detail, color = colors.textSecondary)
                Spacer(Modifier.height(12.dp))
                NoticeBox(TryOnConfigImport.preservedNote(hadConfig))
            }
        },
        confirmButton = {
            TextButton(onClick = onRetry) { Text("重试") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onManual) { Text("改用手动填写") }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}

private fun formatDate(millis: Long): String =
    DateTimeFormatter.ofPattern("yyyy-MM-dd")
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(millis))
