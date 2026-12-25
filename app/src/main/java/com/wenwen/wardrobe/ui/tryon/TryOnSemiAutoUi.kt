package com.wenwen.wardrobe.ui.tryon

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.data.tryon.TryOnSemiAuto
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens

/** 知情同意弹窗（Issue #264）：全文展示，明确同意才上传，拒绝退手动转发。 */
@Composable
fun TryOnConsentDialog(
    onAgree: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("上传照片前先确认") },
        text = { TryOnConsentContent() },
        confirmButton = {
            TextButton(onClick = onAgree) { Text("同意并发送") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("先不发") }
        },
    )
}

/** 同意文案全文，可滚动。弹窗与截图证据共用同一组件。 */
@Composable
fun TryOnConsentContent(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .heightIn(max = WenwenTokens.TryOn.tryOnConsentContentMax)
            .verticalScroll(rememberScrollState()),
    ) {
        Text(TryOnSemiAuto.CONSENT_TEXT, color = LocalWenwenColors.current.textPrimary)
    }
}

/** 同意弹窗整屏证据形态（361x800 截图用）：标题、全文、双按钮。 */
@Composable
fun TryOnConsentScreenshotContent(onAgree: () -> Unit = {}, onDismiss: () -> Unit = {}) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(WenwenTokens.Spacing.sectionGap),
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.contentGap),
    ) {
        Text("上传照片前先确认", color = LocalWenwenColors.current.textPrimary)
        TryOnConsentContent()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onDismiss) { Text("先不发") }
            TextButton(onClick = onAgree) { Text("同意并发送") }
        }
    }
}

/**
 * 队列地址与 App 令牌设置（Issue #264）。地址和令牌由用户填入，
 * 令牌加密存本机，不进源码。未填时半自动关闭，手动转发照常可用。
 */
@Composable
fun TryOnQueueConfigDialog(
    initialBaseUrl: String,
    hasToken: Boolean,
    onSave: (baseUrl: String, token: String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    var baseUrl by remember { mutableStateOf(initialBaseUrl) }
    var token by remember { mutableStateOf("") }
    val baseError = if (baseUrl.isBlank()) null else TryOnSemiAuto.validateBaseUrl(baseUrl)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("试穿队列设置") },
        text = {
            TryOnQueueConfigForm(
                baseUrl = baseUrl,
                onBaseUrlChange = { baseUrl = it },
                token = token,
                onTokenChange = { token = it },
                hasToken = hasToken,
                baseError = baseError,
            )
        },
        confirmButton = {
            TextButton(
                enabled = baseError == null && baseUrl.isNotBlank() &&
                    (token.isNotBlank() || hasToken),
                onClick = { onSave(baseUrl.trim(), token.trim()) },
            ) { Text("保存") }
        },
        dismissButton = {
            Column {
                TextButton(onClick = onDismiss) { Text("取消") }
                if (initialBaseUrl.isNotBlank() || hasToken) {
                    TextButton(onClick = onClear) { Text("清空配置") }
                }
            }
        },
    )
}

/** 队列配置表单（说明加双输入框），弹窗与整屏证据形态共用。 */
@Composable
fun TryOnQueueConfigForm(
    baseUrl: String,
    onBaseUrlChange: (String) -> Unit,
    token: String,
    onTokenChange: (String) -> Unit,
    hasToken: Boolean,
    baseError: String?,
) {
    Column {
        Text(
            "填队列服务的 https 地址和 App 令牌后，试穿照片才能上传排队。" +
                "不填就保持关闭，继续用手动转发。令牌只加密存在这台手机上。",
        )
        OutlinedTextField(
            value = baseUrl,
            onValueChange = onBaseUrlChange,
            label = { Text("队列地址（https）") },
            singleLine = true,
            isError = baseError != null,
            supportingText = { if (baseError != null) Text(baseError) },
        )
        OutlinedTextField(
            value = token,
            onValueChange = onTokenChange,
            label = {
                Text(if (hasToken) "App 令牌（已保存，留空不改）" else "App 令牌")
            },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
        )
    }
}

/** 队列配置整屏证据形态（361x800 截图与状态矩阵测试用）：标题、表单、按钮行。 */
@Composable
fun TryOnQueueConfigScreenshotContent(
    initialBaseUrl: String,
    hasToken: Boolean,
    onSave: (baseUrl: String, token: String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    var baseUrl by remember { mutableStateOf(initialBaseUrl) }
    var token by remember { mutableStateOf("") }
    val baseError = if (baseUrl.isBlank()) null else TryOnSemiAuto.validateBaseUrl(baseUrl)
    Column(
        modifier = Modifier.fillMaxWidth().padding(WenwenTokens.Spacing.sectionGap),
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.contentGap),
    ) {
        Text("试穿队列设置", color = LocalWenwenColors.current.textPrimary)
        TryOnQueueConfigForm(
            baseUrl = baseUrl,
            onBaseUrlChange = { baseUrl = it },
            token = token,
            onTokenChange = { token = it },
            hasToken = hasToken,
            baseError = baseError,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            if (initialBaseUrl.isNotBlank() || hasToken) {
                TextButton(onClick = onClear) { Text("清空配置") }
            }
            TextButton(onClick = onDismiss) { Text("取消") }
            TextButton(
                enabled = baseError == null && baseUrl.isNotBlank() &&
                    (token.isNotBlank() || hasToken),
                onClick = { onSave(baseUrl.trim(), token.trim()) },
            ) { Text("保存") }
        }
    }
}

/**
 * 完成通知权限说明（Issue #446）：首次点生成时出现一次，两个选项
 * 都继续生成，通知权限不阻塞试穿；拒绝或跳过后靠页内状态与
 * 入口红点，不反复弹窗。
 */
@Composable
fun TryOnNotificationAskDialog(
    onAllow: () -> Unit,
    onSkip: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onSkip,
        title = { Text("生成好后通知你") },
        text = {
            Text(
                "试穿图生成要一会儿。允许通知后，你可以离开这个页面" +
                    "去做别的事，好了会弹一条通知，点开直接看上身效果。" +
                    "不允许也不影响生成，回来在搭配入口看红点就行。",
                color = LocalWenwenColors.current.textPrimary,
            )
        },
        confirmButton = {
            TextButton(onClick = onAllow) { Text("允许通知并继续") }
        },
        dismissButton = {
            TextButton(onClick = onSkip) { Text("继续但不通知") }
        },
    )
}

/** 权限说明弹窗整屏证据形态（361x800 截图用）：标题、正文、双按钮。 */
@Composable
fun TryOnNotificationAskScreenshotContent(
    onAllow: () -> Unit = {},
    onSkip: () -> Unit = {},
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(WenwenTokens.Spacing.sectionGap),
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.contentGap),
    ) {
        Text("生成好后通知你", color = LocalWenwenColors.current.textPrimary)
        Text(
            "试穿图生成要一会儿。允许通知后，你可以离开这个页面" +
                "去做别的事，好了会弹一条通知，点开直接看上身效果。" +
                "不允许也不影响生成，回来在搭配入口看红点就行。",
            color = LocalWenwenColors.current.textPrimary,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onSkip) { Text("继续但不通知") }
            TextButton(onClick = onAllow) { Text("允许通知并继续") }
        }
    }
}
