package com.wenwen.wardrobe.ui.update

import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.wenwen.wardrobe.ui.components.WenwenCard
import com.wenwen.wardrobe.ui.components.WenwenChip
import com.wenwen.wardrobe.ui.components.WenwenPrimaryButton
import com.wenwen.wardrobe.ui.components.WenwenSecondaryButton
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.update.UpdateChannel
import com.wenwen.wardrobe.update.UpdateClient
import com.wenwen.wardrobe.update.UpdateInstaller
import com.wenwen.wardrobe.update.CachedUpdateNotes
import com.wenwen.wardrobe.update.UpdateManifest
import com.wenwen.wardrobe.update.UpdateNotes
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val manifest: UpdateManifest) : UpdateState
    data class Available(val manifest: UpdateManifest) : UpdateState
    data class Downloading(val manifest: UpdateManifest, val progress: Float) : UpdateState
    data class Ready(val manifest: UpdateManifest, val apk: File) : UpdateState
    data class Failed(val message: String, val cached: CachedUpdateNotes?) : UpdateState
}

/** 设置页应用内更新。检查和下载在 App 内完成，最后一步由系统确认安装。 */
@Composable
fun UpdateCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val colors = LocalWenwenColors.current
    val scope = rememberCoroutineScope()
    val preferences = remember {
        context.getSharedPreferences("update-channel", Context.MODE_PRIVATE)
    }
    var channel by remember {
        mutableStateOf(UpdateChannel.fromId(preferences.getString("channel", "stable") ?: "stable"))
    }
    var state by remember { mutableStateOf<UpdateState>(UpdateState.Idle) }
    val currentVersion = remember { UpdateInstaller.currentVersion(context) }

    fun check() {
        if (state is UpdateState.Checking || state is UpdateState.Downloading) return
        state = UpdateState.Checking
        scope.launch {
            state = runCatching {
                val manifest = withContext(Dispatchers.IO) {
                    UpdateClient().fetchManifest(channel, Build.VERSION.SDK_INT)
                }
                preferences.edit()
                    .putString("notes-${channel.id}", CachedUpdateNotes.fromManifest(manifest).encode())
                    .apply()
                if (manifest.isNewerThan(currentVersion.second)) {
                    UpdateState.Available(manifest)
                } else {
                    UpdateState.UpToDate(manifest)
                }
            }.getOrElse {
                UpdateState.Failed(
                    it.message ?: "检查更新失败",
                    CachedUpdateNotes.decode(
                        preferences.getString("notes-${channel.id}", null),
                        channel,
                    ),
                )
            }
        }
    }

    fun download(manifest: UpdateManifest) {
        state = UpdateState.Downloading(manifest, 0f)
        scope.launch {
            state = runCatching {
                val destination = File(
                    File(context.cacheDir, "updates"),
                    "wenwen-wardrobe-v${manifest.versionName}.apk",
                )
                val apk = withContext(Dispatchers.IO) {
                    UpdateClient().downloadApk(manifest, destination) { downloaded, total ->
                        scope.launch {
                            val current = state
                            if (current is UpdateState.Downloading) {
                                state = current.copy(
                                    progress = if (total > 0) downloaded.toFloat() / total else 0f,
                                )
                            }
                        }
                    }.also { UpdateInstaller.verifyArchive(context, it, manifest) }
                }
                UpdateState.Ready(manifest, apk)
            }.getOrElse {
                UpdateState.Failed(
                    it.message ?: "下载更新失败",
                    CachedUpdateNotes.fromManifest(manifest),
                )
            }
        }
    }

    LaunchedEffect(channel) { check() }

    WenwenCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap)) {
            Text(
                "应用更新",
                style = WenwenTokens.Typography.titleSmall,
                color = colors.textPrimary,
            )
            Text(
                "当前版本 ${currentVersion.first}",
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.gridColumnGap)) {
                UpdateChannel.entries.forEach { item ->
                    WenwenChip(
                        label = item.label,
                        selected = channel == item,
                        onClick = {
                            channel = item
                            preferences.edit().putString("channel", item.id).apply()
                            state = UpdateState.Idle
                        },
                    )
                }
            }
            when (val current = state) {
                UpdateState.Idle -> Text(
                    "正在准备检查更新",
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                )
                UpdateState.Checking -> Text(
                    "正在检查更新…",
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                )
                is UpdateState.UpToDate -> {
                    Text(
                        "已经是最新版本",
                        style = WenwenTokens.Typography.caption,
                        color = colors.textSecondary,
                    )
                    ReleaseNotesSection(
                        versionName = current.manifest.versionName,
                        notes = current.manifest.releaseNotes,
                    )
                }
                is UpdateState.Available -> {
                    Text(
                        "发现新版 ${current.manifest.versionName}",
                        style = WenwenTokens.Typography.body,
                        color = colors.textPrimary,
                    )
                    ReleaseNotesSection(
                        versionName = current.manifest.versionName,
                        notes = current.manifest.releaseNotes,
                    )
                    WenwenPrimaryButton(
                        text = "下载并更新",
                        onClick = { download(current.manifest) },
                    )
                }
                is UpdateState.Downloading -> {
                    Text(
                        "正在下载 ${current.manifest.versionName}…",
                        style = WenwenTokens.Typography.caption,
                        color = colors.textSecondary,
                    )
                    LinearProgressIndicator(progress = { current.progress })
                }
                is UpdateState.Ready -> {
                    Text(
                        "${current.manifest.versionName} 已下载并校验完成",
                        style = WenwenTokens.Typography.caption,
                        color = colors.textSecondary,
                    )
                    WenwenPrimaryButton(
                        text = "立即安装",
                        onClick = { UpdateInstaller.launchInstall(context, current.apk) },
                    )
                }
                is UpdateState.Failed -> {
                    Text(
                        current.message,
                        style = WenwenTokens.Typography.caption,
                        color = colors.textSecondary,
                    )
                    if (current.cached != null) {
                        Text(
                            "先显示上次看到的更新日志",
                            style = WenwenTokens.Typography.caption,
                            color = colors.textSecondary,
                        )
                        ReleaseNotesSection(
                            versionName = current.cached.versionName,
                            notes = current.cached.releaseNotes,
                        )
                    } else {
                        Text(
                            "更新日志暂时为空，联网后点重新检查",
                            style = WenwenTokens.Typography.caption,
                            color = colors.textSecondary,
                        )
                    }
                }
            }
            if (state !is UpdateState.Available &&
                state !is UpdateState.Downloading &&
                state !is UpdateState.Ready
            ) {
                WenwenSecondaryButton(
                    text = "重新检查",
                    onClick = ::check,
                    enabled = state !is UpdateState.Checking,
                )
            }
        }
    }
}

@Composable
private fun ReleaseNotesSection(versionName: String, notes: String) {
    val colors = LocalWenwenColors.current
    var expanded by remember(versionName, notes) { mutableStateOf(false) }
    Text(
        "更新日志 · $versionName",
        style = WenwenTokens.Typography.body,
        color = colors.textPrimary,
    )
    if (notes.isBlank()) {
        Text(
            "这一版没有写更新说明",
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
        )
        return
    }
    Text(
        if (expanded) notes.trim() else UpdateNotes.summary(notes),
        style = WenwenTokens.Typography.caption,
        color = colors.textSecondary,
    )
    if (UpdateNotes.hasMore(notes)) {
        WenwenChip(
            label = if (expanded) "收起" else "展开全部",
            selected = expanded,
            onClick = { expanded = !expanded },
        )
    }
}
