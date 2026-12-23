package com.wenwen.wardrobe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens

/**
 * 加号抽屉总入口的五项（Issue #291 方案 A）。只放真实入口：
 * 每一项都由宿主接现有录入流程，不造占位动作。
 * 录入页里的「拍上身照片」不在抽屉里，继续留在录入页。
 */
enum class AddEntry {
    Import,
    Muse,
    Burst,
    Album,
    Pending,
}

/** 抽屉一行文案，纯逻辑方便单测锁入口与件数口径。 */
data class AddEntryRow(
    val entry: AddEntry,
    val title: String,
    val subtitle: String,
)

/**
 * 抽屉行文案。待确认件数来自真实队列：大于零报件数，
 * 为零明说暂无，未知（队列读取失败）明说读取失败不报零。
 */
fun addEntryRows(pendingCount: Int?): List<AddEntryRow> = listOf(
    AddEntryRow(AddEntry.Import, "录入衣服", "拍照或相册选图"),
    AddEntryRow(AddEntry.Muse, "Muse 标签包", "导入后逐件核对"),
    AddEntryRow(AddEntry.Burst, "连拍录入", "一件一件拍"),
    AddEntryRow(AddEntry.Album, "相册批量", "一次选多张"),
    AddEntryRow(
        AddEntry.Pending,
        "待确认",
        when {
            pendingCount == null -> "待确认读取失败，点开看原因"
            pendingCount > 0 -> "${pendingCount} 件待核对"
            else -> "暂无待确认"
        },
    ),
)

private fun addEntryIconRes(entry: AddEntry): Int = when (entry) {
    AddEntry.Import -> R.drawable.ic_plus
    AddEntry.Muse -> R.drawable.ic_import
    AddEntry.Burst -> R.drawable.ic_camera
    AddEntry.Album -> R.drawable.ic_album
    AddEntry.Pending -> R.drawable.ic_check
}

/**
 * 添加总入口抽屉。模态底部抽屉：系统返回、向下拖动、点遮罩、
 * 点关闭都只关抽屉，不改导航栈，当前 Tab 选中态保持不变；
 * 焦点进抽屉并限制在模态区域，关闭后由脚手架把焦点还给加号。
 * 点某一项先关抽屉再交宿主进对应流程，返回落回打开抽屉的根页。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEntryDrawer(
    pendingCount: Int?,
    onEntrySelected: (AddEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.pageBackground,
        scrimColor = colors.drawerScrim,
        shape = WenwenTokens.Radius.sheetTop,
    ) {
        AddEntryDrawerContent(pendingCount, onEntrySelected, onDismiss)
    }
}

/**
 * 抽屉内容本体，与模态窗口分开：截图测试在同一根节点里
 * 渲染遮罩加抽屉（模态窗口是独立根，整屏截图截不到），
 * 生产走上面的 ModalBottomSheet 包同一份内容。
 */
@Composable
fun AddEntryDrawerContent(
    pendingCount: Int?,
    onEntrySelected: (AddEntry) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = modifier
            .clip(WenwenTokens.Radius.sheetTop)
            .background(colors.pageBackground)
            .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = WenwenTokens.Spacing.pageMargin)
                .padding(bottom = WenwenTokens.Spacing.contentGap)
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "添加",
                    style = WenwenTokens.Typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.textPrimary,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() },
                )
                Box(
                    modifier = Modifier
                        .heightIn(min = WenwenTokens.Spacing.minTouchTarget)
                        .clip(WenwenTokens.Radius.capsule)
                        .semantics { contentDescription = "关闭添加菜单" }
                        .clickable(role = Role.Button, onClick = onDismiss)
                        .padding(horizontal = WenwenTokens.Spacing.cardGap),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "关闭",
                        style = WenwenTokens.Typography.body,
                        color = colors.textSecondary,
                    )
                }
            }
            Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
            addEntryRows(pendingCount).forEach { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = WenwenTokens.Drawer.rowMinHeight)
                        .clip(WenwenTokens.Radius.cardSmall)
                        .background(colors.settingsSegmentTrack)
                        .semantics {
                            contentDescription = "${row.title}，${row.subtitle}"
                        }
                        .clickable(role = Role.Button) {
                            onEntrySelected(row.entry)
                        }
                        .padding(horizontal = WenwenTokens.Spacing.contentGap, vertical = WenwenTokens.Spacing.cardGap),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
                ) {
                    Box(
                        modifier = Modifier
                            .size(WenwenTokens.Drawer.iconHolderSize)
                            .clip(CircleShape)
                            .background(colors.accentPink.copy(alpha = WenwenTokens.Alpha.iconTintBackground)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painterResource(addEntryIconRes(row.entry)),
                            contentDescription = null,
                            tint = colors.textPrimary,
                            modifier = Modifier.size(WenwenTokens.Size.iconLarge),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            row.title,
                            style = WenwenTokens.Typography.body.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = colors.textPrimary,
                        )
                        Text(
                            row.subtitle,
                            style = WenwenTokens.Typography.caption,
                            color = colors.textSecondary,
                        )
                    }
                    Icon(
                        painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(WenwenTokens.Size.iconMedium),
                    )
                }
                Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
            }
        }
    }
