package com.wenwen.wardrobe.ui.navigation

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.saveable.SaveableStateHolder
import com.wenwen.wardrobe.coordination.NavigationAdapter
import kotlinx.coroutines.CancellationException

/**
 * B3 导航适配接线（Issue #563，契约三与契约六）：系统返回
 * 处理与 saveable holder 延迟清理从 WenwenApp 宿主抽出，
 * 判定走 coordination.NavigationAdapter，宿主只剩组装。
 * 导航状态仍由宿主单份持有，这里不另存副本。
 */

/**
 * 系统返回接线：预测性返回（SDK 34 起）与普通返回互斥启用
 * 不双触发；手势取消只恢复预览进度，不改栈、不丢状态。
 * 只有今日根页不拦截交给系统退出，由 enabled 决定。
 */
@Composable
internal fun WenwenBackHandler(
    enabled: Boolean,
    onProgress: (Float) -> Unit,
    onBack: () -> Unit,
) {
    if (Build.VERSION.SDK_INT >= 34) {
        PredictiveBackHandler(enabled = enabled) { progress ->
            try {
                progress.collect { event ->
                    onProgress(event.progress.coerceIn(0f, 1f))
                }
                onBack()
            } catch (_: CancellationException) {
                // 手势取消：只恢复预览，不改栈、状态不丢。
                onProgress(0f)
            }
        }
    } else {
        BackHandler(enabled = enabled) {
            onBack()
        }
    }
}

/**
 * holder 状态延迟清理：等转场结束、新页面组合完成后再
 * removeState。共享转场期间退出帧仍在组合，它的
 * SaveableStateProvider 还活着，此时删会被重新保存回来。
 */
@Composable
internal fun WenwenHolderCleanupEffect(
    transitionRunning: Boolean,
    pendingRemoval: Set<String>,
    currentKeys: Set<String>,
    holder: SaveableStateHolder,
    onPendingChange: (Set<String>) -> Unit,
) {
    SideEffect {
        if (pendingRemoval.isNotEmpty()) {
            NavigationAdapter.removableKeys(
                pendingRemoval,
                currentKeys,
                transitionRunning,
            ).forEach { holder.removeState(it) }
            onPendingChange(
                NavigationAdapter.pendingAfterCleanup(
                    pendingRemoval,
                    transitionRunning,
                ),
            )
        }
    }
}
