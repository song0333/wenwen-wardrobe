package com.wenwen.wardrobe.ui.flowedit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.components.DemoBadge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import com.wenwen.wardrobe.ui.flowimport.FlowChip
import com.wenwen.wardrobe.ui.flowimport.FlowMessageCard
import com.wenwen.wardrobe.ui.flowimport.FlowPrimaryButton
import com.wenwen.wardrobe.ui.flowimport.FlowSecondaryButton
import com.wenwen.wardrobe.ui.flowimport.FlowStatusText
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens

/**
 * 21 定版确认（Issue #87）。设计图 design-package/v20261218-flow/
 * 21-定版确认 亮暗 361x800。几何实测：预览 x55 y92 w251 h408，
 * AI 理由 y521，部位清单 y551 起行距 28，双钮 y676 h52
 * （主钮 w180、次钮 w129），说明 y747。
 * 试穿只定版一套，AI 理由一句话，部位清单逐件核对；
 * 生成 30 秒提示、60 秒超时，失败保留平铺重试；
 * 定版成功与试穿失败分开展示，误确认可纠正。导航宿主注入真实写入回调：
 * 回调返回 true（穿着记录已写入/已撤销）后界面才切换定版状态，
 * 写入失败保留清单提示重试，不假报已记入。
 */
@Composable
fun FinalizeScreen(
    onBack: () -> Unit,
    initialState: FinalizeUiState = FinalizeUiState.Loading,
    onReshuffle: () -> Unit = onBack,
    /** 确认回调：宿主写入穿着记录，成功返回 true。 */
    onConfirmed: suspend () -> Boolean,
    /** 误确认纠正回调：宿主撤销已写入的穿着记录，成功返回 true，与 onConfirmed 成对。 */
    onConfirmationCorrected: suspend () -> Boolean,
    /**
     * 试穿生成服务。返回 true 生成成功、false 失败；
     * 未接服务时为 null，生成只走计时，60 秒超时保留平铺。
     */
    tryOnGenerator: (suspend () -> Boolean)? = null,
    modifier: Modifier = Modifier,
    /** 演示会话搭配带演示徽标，真实搭配不带。 */
    isDemo: Boolean = false,
) {
    Box(modifier) {
        when (val state = initialState) {
            FinalizeUiState.Loading -> FlowEditScaffold(
                title = "定版确认", subtitle = "试穿只看这一套", onBack = onBack, bottom = {},
            ) {
                FlowMessageCard(message = "正在准备这一套…", actionText = null, onAction = {})
            }
            FinalizeUiState.Empty -> FlowEditScaffold(
                title = "定版确认", subtitle = "试穿只看这一套", onBack = onBack, bottom = {},
            ) {
                FlowMessageCard(
                    message = "还没有可定版的搭配，先回搭配页选一套。",
                    actionText = "回搭配",
                    onAction = onReshuffle,
                )
            }
            is FinalizeUiState.Error -> FlowEditScaffold(
                title = "定版确认", subtitle = "试穿只看这一套", onBack = onBack, bottom = {},
            ) {
                FlowMessageCard(message = state.message, actionText = "返回", onAction = onBack)
            }
            is FinalizeUiState.Content -> FinalizeContent(
                state = state,
                onBack = onBack,
                onReshuffle = onReshuffle,
                onConfirmed = onConfirmed,
                onConfirmationCorrected = onConfirmationCorrected,
                tryOnGenerator = tryOnGenerator,
            )
        }
        if (isDemo) {
            DemoBadge(
                Modifier.align(Alignment.TopEnd).padding(top = 24.dp, end = 20.dp),
            )
        }
    }
}

@Composable
private fun FinalizeContent(
    state: FinalizeUiState.Content,
    onBack: () -> Unit,
    onReshuffle: () -> Unit,
    onConfirmed: suspend () -> Boolean,
    onConfirmationCorrected: suspend () -> Boolean,
    tryOnGenerator: (suspend () -> Boolean)?,
) {
    val colors = LocalWenwenColors.current
    val controller = remember(state.slots, state.aiReason) {
        FinalizeController(state.slots, state.aiReason, state.tryOn)
    }
    var version by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun refresh() { version++ }
    @Suppress("UNUSED_EXPRESSION") version

    // 生成计时：每秒推进，30 秒慢提示、60 秒超时（控制器判定）；
    // 服务回调与计时并发，服务不返回也由 60 秒超时收口，
    // 迟到结果由控制器忽略。离开页面取消计时与等待。
    val generating = controller.tryOn is TryOnState.Generating
    LaunchedEffect(generating) {
        if (!generating) return@LaunchedEffect
        coroutineScope {
            val ticker = launch {
                var elapsed = 0
                while (controller.tryOn is TryOnState.Generating) {
                    delay(1000)
                    elapsed++
                    controller.tickTryOn(elapsed)
                    refresh()
                }
            }
            if (tryOnGenerator != null) {
                val ok = withTimeoutOrNull(
                    TryOnState.TIMEOUT_SEC * 1000L,
                ) {
                    try {
                        tryOnGenerator()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        false
                    }
                }
                when (ok) {
                    true -> controller.tryOnReady()
                    false -> controller.tryOnFailed("生成服务无响应")
                    null -> controller.tickTryOn(TryOnState.TIMEOUT_SEC)
                }
                refresh()
            }
            ticker.join()
        }
    }

    FlowEditScaffold(
        title = "定版确认",
        subtitle = "试穿只看这一套",
        onBack = onBack,
        bottom = {
            // 双钮 y676 h52 与设计图一致；状态与纠正在内容区末尾。
            Row(Modifier.fillMaxWidth()) {
                FlowPrimaryButton(
                    text = if (controller.confirmed) "已记入记录" else "就穿这套",
                    enabled = !controller.confirmed && !busy,
                    modifier = Modifier.weight(180f),
                    onClick = {
                        if (!controller.allChecked) {
                            // 未核对完由控制器给出提示，不触发外部写入。
                            controller.confirm()
                            refresh()
                        } else if (!busy) {
                            busy = true
                            scope.launch {
                                val ok = try {
                                    onConfirmed()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    false
                                }
                                if (ok) {
                                    controller.confirm()
                                } else {
                                    controller.note("记入穿着记录失败，已保留这套，可重试")
                                }
                                busy = false
                                refresh()
                            }
                        }
                    },
                )
                Spacer(Modifier.width(12.dp))
                FlowSecondaryButton(
                    text = "再换一套",
                    modifier = Modifier.weight(129f),
                    onClick = onReshuffle,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "确认后记入穿着记录，可在今日页纠正",
                style = WenwenTokens.Typography.caption.copy(fontSize = 12.sp),
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().height(20.dp),
            )
            Spacer(Modifier.height(26.dp))
        },
    ) {
        // 预览 x55 w251 h408 居中。生成失败/超时保留平铺，预览区内重试。
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FlowPhotoPlaceholder(
                    label = when (val tryOn = controller.tryOn) {
                        TryOnState.FlatLay -> "平铺预览"
                        is TryOnState.Generating ->
                            if (tryOn.showSlowHint) "生成有点慢，再等一会儿" else "上身预览生成中"
                        TryOnState.Ready -> "上身预览"
                        is TryOnState.Failed -> "预览没生成出来，先看平铺"
                        TryOnState.Timeout -> "生成超时，先看平铺"
                    },
                    modifier = Modifier.width(251.dp).height(408.dp),
                    iconSize = 72,
                )
                when (controller.tryOn) {
                    is TryOnState.Failed, TryOnState.Timeout -> {
                        Spacer(Modifier.height(8.dp))
                        FlowChip(
                            label = "重试生成",
                            selected = false,
                            onClick = {
                                controller.startTryOn()
                                refresh()
                            },
                        )
                    }
                    TryOnState.FlatLay -> {
                        Spacer(Modifier.height(8.dp))
                        FlowChip(
                            label = "生成上身预览",
                            selected = false,
                            onClick = {
                                controller.startTryOn()
                                refresh()
                            },
                        )
                    }
                    else -> Unit
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        // AI 理由只给一句话。
        Text(
            controller.aiReason,
            style = WenwenTokens.Typography.body.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = colors.textPrimary,
            modifier = Modifier.padding(start = 46.dp),
        )
        Spacer(Modifier.height(7.dp))
        // 部位清单逐件核对，画面行高 28 与设计图一致。每行可点击热区
        // 以行中心计 44dp 上下溢出，相邻行以行间中线分区命中（行距 28
        // 时中间行有效带宽 28、首尾行向相邻空白各溢出 8dp），TalkBack
        // 语义节点仍为 28dp 行高互不重叠。用户 2026-12-18 已裁决批准
        // 现状（登记见 docs/SPEC-CHANGELOG.md 同日条目）。
        // 首行上溢出热区条：占原间距 15dp 中的 8dp，几何不变、无语义节点。
        if (controller.slots.isNotEmpty()) {
            Box(
                Modifier.fillMaxWidth().height(8.dp)
                    .pointerInput(controller.confirmed) {
                        if (!controller.confirmed) {
                            detectTapGestures {
                                controller.toggleSlot(0)
                                refresh()
                            }
                        }
                    },
            )
        }
        controller.slots.forEachIndexed { index, slot ->
            Row(
                modifier = Modifier.fillMaxWidth().height(28.dp)
                    .clickable(role = Role.Checkbox, enabled = !controller.confirmed) {
                        controller.toggleSlot(index)
                        refresh()
                    }
                    .semantics {
                        selected = slot.checked
                        contentDescription =
                            "${slot.partLabel} ${slot.itemName}，" +
                                if (slot.checked) "已核对" else "未核对"
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    slot.partLabel,
                    style = WenwenTokens.Typography.caption.copy(fontSize = 12.sp),
                    color = colors.textSecondary,
                    modifier = Modifier.width(46.dp),
                )
                Text(
                    slot.itemName,
                    style = WenwenTokens.Typography.body.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
                Box(
                    modifier = Modifier.width(WenwenTokens.Spacing.minTouchTarget)
                        .height(28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (slot.checked) {
                        Icon(
                            painter = painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            tint = colors.accentCamel,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        // 末行下溢出热区条：占原间距 8dp，几何不变、无语义节点。
        if (controller.slots.isNotEmpty()) {
            val lastIndex = controller.slots.lastIndex
            Box(
                Modifier.fillMaxWidth().height(8.dp)
                    .pointerInput(controller.confirmed, lastIndex) {
                        if (!controller.confirmed) {
                            detectTapGestures {
                                controller.toggleSlot(lastIndex)
                                refresh()
                            }
                        }
                    },
            )
        } else {
            Spacer(Modifier.height(8.dp))
        }
        FlowStatusText(text = controller.message)
        if (controller.confirmed) {
            Box(
                Modifier.fillMaxWidth().height(WenwenTokens.Spacing.minTouchTarget)
                    .clickable(role = Role.Button, enabled = !busy) {
                        if (!busy) {
                            busy = true
                            scope.launch {
                                val ok = try {
                                    onConfirmationCorrected()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    false
                                }
                                if (ok) {
                                    controller.correctConfirmation()
                                } else {
                                    controller.note("撤销记录失败，本次记录还在，可重试纠正")
                                }
                                busy = false
                                refresh()
                            }
                        }
                    }
                    .semantics { contentDescription = "误确认纠正，撤销本次记录" },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "误确认纠正",
                    style = WenwenTokens.Typography.caption.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.accentCamel,
                )
            }
        }
    }
}
