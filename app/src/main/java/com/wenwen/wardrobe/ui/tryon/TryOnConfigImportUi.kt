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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.data.tryon.TryOnConfigCode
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
    onScan: () -> Unit,
    onShortCode: () -> Unit,
    onManual: () -> Unit,
    onRetest: () -> Unit,
    onClear: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    val configured = config.isConfigured
    Column(
        Modifier.fillMaxWidth()
            .background(colors.settingsCardSurface, WenwenTokens.Radius.cardSmall)
            .border(1.dp, colors.outlineSubtle, WenwenTokens.Radius.cardSmall)
            .padding(WenwenTokens.Spacing.contentGap),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "试穿队列",
                style = WenwenTokens.Typography.tryOnQueueConfigCardText,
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
        Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
        if (!configured) {
            Text(
                "尚未连接试穿队列，扫码导入、输入短码、导入配置或手动填写后即可开始使用。",
                style = WenwenTokens.Typography.captionNotice,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
            PrimaryButton("导入配置文件", enabled = !busy, onClick = onImport)
            Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
            SecondaryButton("扫码导入", enabled = !busy, onClick = onScan)
            Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
            SecondaryButton("输入短码", enabled = !busy, onClick = onShortCode)
            Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
            SecondaryButton("手动填写", enabled = !busy, onClick = onManual)
            Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
            Text(
                "说明：同意不会随配置文件导入。导入只包含队列地址与令牌信息，不含隐私授权。",
                style = WenwenTokens.Typography.bodyCompact,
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
                    Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
                    NoticeBox(
                        "试穿配置已过期，已暂停新建试穿上传。" +
                            "请导入新配置文件，或用手动转发；排队中的请求仍可查看和取消。",
                    )
                }
                TryOnConfigImport.ConfigFreshness.EXPIRING_SOON -> {
                    Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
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
                    style = WenwenTokens.Typography.labelLarge,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                HealthSteps(health)
            }
            Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onImport, enabled = !busy) {
                    Text("导入新配置文件", color = colors.accentStrong)
                }
                TextButton(onClick = onScan, enabled = !busy) {
                    Text("扫码导入", color = colors.accentStrong)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onShortCode, enabled = !busy) {
                    Text("输入短码", color = colors.accentStrong)
                }
                TextButton(onClick = onManual, enabled = !busy) {
                    Text("手动填写", color = colors.accentStrong)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onClear, enabled = !busy) {
                    Text("清空配置", color = colors.textSecondary)
                }
            }
            Text(
                "同意单独处理，不随配置文件导入。导入只包含队列地址与令牌信息。",
                style = WenwenTokens.Typography.bodyCompact,
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun StatusPill(text: String, active: Boolean) {
    val colors = LocalWenwenColors.current
    Row(
        Modifier.clip(WenwenTokens.Radius.smallSurface)
            .background(if (active) colors.surfaceMuted else colors.surface)
            .padding(horizontal = WenwenTokens.Spacing.looseGap, vertical = WenwenTokens.Spacing.tinyGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(WenwenTokens.TryOn.statusPillWidth).height(WenwenTokens.TryOn.statusPillHeight).clip(CircleShape)
                .background(if (active) colors.accent else colors.textSecondary),
        )
        Spacer(Modifier.width(WenwenTokens.Spacing.inlineGap))
        Text(
            text,
            style = WenwenTokens.Typography.labelLarge,
            color = colors.textPrimary,
        )
    }
}

@Composable
private fun ReadOnlyRow(label: String, value: String) {
    val colors = LocalWenwenColors.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = WenwenTokens.Spacing.badgeGap),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            label,
            style = WenwenTokens.Typography.readOnlyRowText,
            color = colors.textSecondary,
        )
        Spacer(Modifier.width(WenwenTokens.Spacing.cardGap))
        Text(
            value,
            style = WenwenTokens.Typography.readOnlyRowText,
            color = colors.textPrimary,
        )
    }
}

@Composable
private fun NoticeBox(text: String) {
    val colors = LocalWenwenColors.current
    Box(
        Modifier.fillMaxWidth()
            .background(colors.surfaceMuted, WenwenTokens.Radius.smallSurface)
            .padding(WenwenTokens.Spacing.cardGap),
    ) {
        Text(
            text,
            style = WenwenTokens.Typography.noticeBoxText,
            color = colors.textPrimary,
        )
    }
}

@Composable
private fun PrimaryButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    Box(
        Modifier.fillMaxWidth().heightIn(min = WenwenTokens.TryOn.primaryButtonMin)
            .clip(WenwenTokens.Radius.cardLarge)
            .then(if (enabled) Modifier.background(colors.primaryBrush()) else Modifier.background(colors.surface))
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = text },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = WenwenTokens.Typography.primaryButtonText,
            color = if (enabled) colors.onPrimaryButton else colors.textSecondary,
        )
    }
}

@Composable
private fun SecondaryButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    Box(
        Modifier.fillMaxWidth().heightIn(min = WenwenTokens.TryOn.primaryButtonMin)
            .clip(WenwenTokens.Radius.cardLarge)
            .border(1.dp, colors.outlineSubtle, WenwenTokens.Radius.cardLarge)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = text },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = WenwenTokens.Typography.body,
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
                    Modifier.width(WenwenTokens.TryOn.healthStepsWidth).height(WenwenTokens.TryOn.healthStepsHeight).clip(CircleShape)
                        .background(
                            if (passed) colors.accent else colors.surface,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (passed) "✓" else "!",
                        style = WenwenTokens.Typography.healthStepsText,
                        color = if (passed) colors.onAccent else colors.textSecondary,
                    )
                }
                Spacer(Modifier.width(WenwenTokens.Spacing.looseGap))
                Column {
                    Text(
                        title,
                        style = WenwenTokens.Typography.bodyStrong,
                        color = colors.textPrimary,
                    )
                    Text(
                        if (passed) subtitle else "这一步没有通过",
                        style = WenwenTokens.Typography.labelLarge,
                        color = colors.textSecondary,
                    )
                }
            }
            if (index < labels.lastIndex) Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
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
                Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
                ReadOnlyRow("签发方", staged.issuer)
                ReadOnlyRow("队列地址", staged.queueUrl)
                ReadOnlyRow("令牌尾号", "•••• ${staged.tokenTail}")
                ReadOnlyRow("过期日期", formatDate(staged.expiresAtMillis))
                if (oldHostLabel != null) {
                    ReadOnlyRow("当前队列", oldHostLabel)
                }
                Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                NoticeBox(
                    "这会替换当前配置。确认后会先自动测试连接，" +
                        "三步都通过才换成新配置；测试失败旧配置仍可用。",
                )
                if (busy) {
                    Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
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
                    style = WenwenTokens.Typography.primaryButtonText,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(WenwenTokens.Spacing.inlineGap))
                Text(failure.detail, color = colors.textSecondary)
                Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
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

/**
 * 输码弹窗（Issue #645 片 2）：8 位数字、4+4 分组显示、数字键盘，
 * 粘贴自动去空格。兑换与验签失败由调用方关本弹窗、统一弹文件
 * 导入失败弹窗（旧配置保留说明加手动填写出口，终审 P1）；点重试
 * 重开本弹窗时输入框下只留简短失败提示。兑换成功进现有确认
 * 导入弹窗，同意不随短码导入。
 */
@Composable
fun TryOnShortCodeDialog(
    busy: Boolean,
    failure: TryOnConfigImport.Failure?,
    onRedeem: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("输入短码") },
        text = {
            TryOnShortCodeForm(
                code = code,
                onCodeChange = { code = it },
                busy = busy,
                failure = failure,
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onRedeem(code) },
                enabled = !busy && TryOnConfigCode.isValidShortCode(code),
            ) {
                Text(if (busy) "兑换中…" else "兑换")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("取消") }
        },
    )
}

/** 输码表单（说明加输入框加简短失败提示），弹窗与整屏证据形态共用。 */
@Composable
fun TryOnShortCodeForm(
    code: String,
    onCodeChange: (String) -> Unit,
    busy: Boolean,
    failure: TryOnConfigImport.Failure?,
) {
    val colors = LocalWenwenColors.current
    Column {
        Text(
            "输入 Marley 发给你的 8 位短码。兑换后会先核对配置信息，" +
                "再自动测试连接，三步都通过才换成新配置。",
            style = WenwenTokens.Typography.captionNotice,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
        OutlinedTextField(
            value = code,
            onValueChange = { onCodeChange(TryOnConfigCode.normalizeShortCodeInput(it)) },
            label = { Text("8 位短码") },
            singleLine = true,
            enabled = !busy,
            isError = failure != null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            visualTransformation = ShortCodeVisualTransformation,
            supportingText = {
                Text(
                    when {
                        // 简短提示即可，完整失败说明、旧配置保留与
                        // 手动填写出口在共用失败弹窗里（终审 P1）。
                        failure != null -> failure.title + "。可核对后重试。"
                        code.isEmpty() -> "可以粘贴，空格会自动去掉。"
                        code.length < TryOnConfigCode.SHORT_CODE_LENGTH ->
                            "还差 ${TryOnConfigCode.SHORT_CODE_LENGTH - code.length} 位。"
                        else -> "核对无误后点兑换。"
                    },
                )
            },
            modifier = Modifier.fillMaxWidth()
                .semantics { contentDescription = "8 位短码输入框" },
        )
        Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
        Text(
            "同意单独处理，不随短码导入。兑换只包含队列地址与令牌信息。",
            style = WenwenTokens.Typography.bodyCompact,
            color = colors.textSecondary,
        )
    }
}

/**
 * 输码整屏证据形态（361x800 截图基准用假码）：标题、表单、按钮行，
 * 与弹窗同一表单、同一文案。基准假码只作排版证据，不是真码。
 */
@Composable
fun TryOnShortCodeScreenshotContent(
    initialCode: String,
    onRedeem: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    var code by remember { mutableStateOf(initialCode) }
    Column(
        modifier = Modifier.fillMaxWidth().padding(WenwenTokens.Spacing.sectionGap),
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.contentGap),
    ) {
        Text(
            "输入短码",
            style = WenwenTokens.Typography.titleLarge,
            color = colors.textPrimary,
        )
        TryOnShortCodeForm(
            code = code,
            onCodeChange = { code = it },
            busy = false,
            failure = null,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onDismiss) { Text("取消") }
            TextButton(
                enabled = TryOnConfigCode.isValidShortCode(code),
                onClick = { onRedeem(code) },
            ) { Text("兑换") }
        }
    }
}

/** 4+4 分组显示变换：存储只留 8 位数字，显示在第 4 位后加空格。 */
internal object ShortCodeVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val digits = TryOnConfigCode.normalizeShortCodeInput(text.text)
        return TransformedText(
            AnnotatedString(TryOnConfigCode.formatShortCode(digits)),
            ShortCodeOffsetMapping(digits.length),
        )
    }
}

internal class ShortCodeOffsetMapping(private val digitCount: Int) : OffsetMapping {
    override fun originalToTransformed(offset: Int): Int =
        if (offset <= 4) offset else offset + 1

    override fun transformedToOriginal(offset: Int): Int =
        (if (offset <= 4) offset else offset - 1).coerceIn(0, digitCount)
}

/**
 * 扫码导入弹窗（Issue #645 片 3）：第一版不做实时预览，相册选图
 * 是主路径（二维码多半经微信到同一台手机），系统拍照覆盖二维码
 * 在另一台设备屏幕上的情况。解码在本机完成、不上传原图；扫到
 * 合法载荷自动兑换，兑换与验签失败走共用失败弹窗。解码失败
 * （没找到二维码、不是配置二维码）留在本弹窗明说，并保留相册、
 * 输入短码、导入配置文件三个出口；相机拒绝后相册仍可用。
 */
@Composable
fun TryOnQrScanDialog(
    busy: Boolean,
    failure: TryOnConfigImport.Failure?,
    cameraNotice: String?,
    onPickAlbum: () -> Unit,
    onTakePhoto: () -> Unit,
    onShortCode: () -> Unit,
    onImportFile: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("扫码导入") },
        text = {
            TryOnQrScanForm(
                busy = busy,
                failure = failure,
                cameraNotice = cameraNotice,
                onPickAlbum = onPickAlbum,
                onTakePhoto = onTakePhoto,
                onShortCode = onShortCode,
                onImportFile = onImportFile,
            )
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("取消") }
        },
    )
}

/** 扫码表单（说明加相册/拍照入口加失败提示与出口），弹窗与整屏证据形态共用。 */
@Composable
fun TryOnQrScanForm(
    busy: Boolean,
    failure: TryOnConfigImport.Failure?,
    cameraNotice: String?,
    onPickAlbum: () -> Unit,
    onTakePhoto: () -> Unit,
    onShortCode: () -> Unit,
    onImportFile: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Column {
        Text(
            "选一张 Marley 发的配置二维码图片，或拍一张二维码照片。" +
                "识别在本机完成，图片不会上传；识别成功会自动兑换，" +
                "再核对配置信息并测试连接。",
            style = WenwenTokens.Typography.captionNotice,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
        PrimaryButton(
            if (busy) "识别中…" else "从相册选二维码图片",
            enabled = !busy,
            onClick = onPickAlbum,
        )
        Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
        SecondaryButton("拍照扫码", enabled = !busy, onClick = onTakePhoto)
        if (cameraNotice != null) {
            Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
            NoticeBox(cameraNotice)
        }
        if (failure != null) {
            Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
            Text(
                failure.title,
                style = WenwenTokens.Typography.bodyStrong,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(WenwenTokens.Spacing.inlineGap))
            Text(
                failure.detail,
                style = WenwenTokens.Typography.captionNotice,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(onClick = onShortCode, enabled = !busy) {
                    Text("输入短码", color = colors.accentStrong)
                }
                TextButton(onClick = onImportFile, enabled = !busy) {
                    Text("导入配置文件", color = colors.accentStrong)
                }
            }
        }
        Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
        Text(
            "同意单独处理，不随扫码导入。兑换只包含队列地址与令牌信息。",
            style = WenwenTokens.Typography.bodyCompact,
            color = colors.textSecondary,
        )
    }
}

/**
 * 扫码整屏证据形态（361x800 截图基准）：标题、表单、取消行，
 * 与弹窗同一表单、同一文案。基准不放真二维码图，只作排版证据。
 */
@Composable
fun TryOnQrScanScreenshotContent(
    failure: TryOnConfigImport.Failure?,
    onDismiss: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = Modifier.fillMaxWidth().padding(WenwenTokens.Spacing.sectionGap),
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.contentGap),
    ) {
        Text(
            "扫码导入",
            style = WenwenTokens.Typography.titleLarge,
            color = colors.textPrimary,
        )
        TryOnQrScanForm(
            busy = false,
            failure = failure,
            cameraNotice = null,
            onPickAlbum = {},
            onTakePhoto = {},
            onShortCode = {},
            onImportFile = {},
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    }
}

private fun formatDate(millis: Long): String =
    DateTimeFormatter.ofPattern("yyyy-MM-dd")
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(millis))
