package com.wenwen.wardrobe.ui.size

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.components.DemoBadge
import com.wenwen.wardrobe.ui.components.WenwenChip
import com.wenwen.wardrobe.ui.flowedit.BodyInfo
import com.wenwen.wardrobe.ui.flowedit.BodyInfoValidation
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme

private data class SizeItem(val img: Int, val name: String, val meta: String, val tag: String, val note: String)
private val items = listOf(
    SizeItem(R.drawable.demo_item_coat, "羊绒大衣", "驼色 · M", "偏大", "版型宽松，内搭厚毛衣也够"),
    SizeItem(R.drawable.demo_item_top, "针织打底", "奶白 · M", "合身", "贴身不紧，袖长刚好"),
    SizeItem(R.drawable.demo_item_trousers, "直筒西裤", "浅灰 · M", "偏大", "腰头略松，建议系腰带"),
    SizeItem(R.drawable.demo_item_loafers, "乐福鞋", "黑色 · 37", "偏小", "鞋头略紧，厚袜子会挤脚"),
    SizeItem(R.drawable.demo_item_tote, "小号托特包", "燕麦棕", "合身", "肩带到腰侧，拿取方便"),
)

/**
 * 11 尺码建议。身高体重一行显示、点按编辑、只存本地
 * （design-spec 11 节；Issue #126 线C 接通原空点击）。
 * 生产初值由宿主从 [BodyInfoStore] 读入，默认空表示未填写，
 * 不预置演示身高体重；演示值只由 Preview 与截图测试显式注入。
 * 没有完整身高体重时先引导填写，填完再出逐件建议（当前逐件列表
 * 仍是演示数据，带演示标签，真数据接线后替换）。
 */
@Composable
fun SizeAdviceScreen(
    onBack: () -> Unit,
    onNavigate: (WenwenRoute) -> Unit,
    modifier: Modifier = Modifier,
    initialBodyInfo: BodyInfo = BodyInfo(),
    onBodyInfoChange: (BodyInfo) -> Unit = {},
) {
    val colors = LocalWenwenColors.current
    var bodyInfo by remember(initialBodyInfo) { mutableStateOf(initialBodyInfo) }
    var editing by remember { mutableStateOf(false) }
    var heightDraft by remember { mutableStateOf("") }
    var weightDraft by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }

    fun startEditing() {
        heightDraft = bodyInfo.heightCm?.toString() ?: ""
        weightDraft = bodyInfo.weightKg?.toString() ?: ""
        feedback = ""
        editing = true
    }

    fun applyBodyInfo(next: BodyInfo, message: String) {
        bodyInfo = next
        onBodyInfoChange(next)
        feedback = message
        editing = false
    }

    fun saveDraft() {
        val parsed = BodyInfoValidation.parse(heightDraft, weightDraft)
        val next = parsed.getOrElse {
            feedback = it.message ?: "身体信息不合规，已保留原值"
            return
        }
        when {
            next.isEmpty && bodyInfo.isEmpty ->
                feedback = "先填身高和体重，再保存"
            next.isEmpty -> confirmClear = true
            else -> applyBodyInfo(next, "已保存，只存本机")
        }
    }

    Column(
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = WenwenTokens.Spacing.pageMargin)
            .padding(top = 8.dp, bottom = WenwenTokens.Spacing.sectionGap),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_chevron_left), "返回", tint = colors.textPrimary,
                modifier = Modifier.size(44.dp).clickable { onBack() }.padding(10.dp))
            Text("尺码建议", style = WenwenTokens.Typography.titleLarge.copy(fontSize = 28.sp), color = colors.textPrimary)
        }
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(20.dp))
                .background(colors.surface)
                .clickable(role = Role.Button) { if (editing) editing = false else startEditing() }
                .semantics {
                    contentDescription = if (bodyInfo.sizeAdviceEnabled) {
                        "身高 ${bodyInfo.heightCm}cm 体重 ${bodyInfo.weightKg}kg，点按编辑"
                    } else {
                        "身高体重未填写完整，点按填写"
                    }
                },
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_dress), null, tint = colors.textSecondary, modifier = Modifier.size(22.dp))
            if (bodyInfo.sizeAdviceEnabled) {
                Text(" 身高 ", style = WenwenTokens.Typography.body, color = colors.textSecondary)
                Text("${bodyInfo.heightCm}cm", style = WenwenTokens.Typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
                Text(" · 体重 ", style = WenwenTokens.Typography.body, color = colors.textSecondary)
                Text("${bodyInfo.weightKg}kg", style = WenwenTokens.Typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
            } else {
                Text(
                    if (bodyInfo.isEmpty) " 点按填写身高体重" else " 已填 ${bodyInfo.displayText()}，点按补全",
                    style = WenwenTokens.Typography.body,
                    color = colors.textSecondary,
                )
            }
        }
        if (editing) {
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth()) {
                BodyNumberField(
                    label = "身高 cm",
                    value = heightDraft,
                    onValueChange = { heightDraft = it },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.size(12.dp))
                BodyNumberField(
                    label = "体重 kg",
                    value = weightDraft,
                    onValueChange = { weightDraft = it },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WenwenChip(label = "保存", selected = true, onClick = { saveDraft() })
                WenwenChip(label = "取消", selected = false, onClick = { editing = false; feedback = "" })
                if (!bodyInfo.isEmpty) {
                    WenwenChip(label = "清空", selected = false, onClick = { confirmClear = true })
                }
            }
            Text(
                "只存本机，不上传；清空后尺码建议停用",
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        if (feedback.isNotEmpty()) {
            Text(
                feedback,
                style = WenwenTokens.Typography.caption,
                color = colors.accentCamel,
                modifier = Modifier.padding(top = 12.dp)
                    .semantics { contentDescription = feedback },
            )
        }
        Spacer(Modifier.height(22.dp))
        if (!bodyInfo.sizeAdviceEnabled) {
            Text(
                "填好身高体重后，这里会逐件看这套衣服合不合身。",
                style = WenwenTokens.Typography.body,
                color = colors.textSecondary,
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("本套搭配", style = WenwenTokens.Typography.titleSmall.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold), color = colors.textPrimary)
                Text(" · 共 5 件 ", style = WenwenTokens.Typography.caption, color = colors.textSecondary)
                DemoBadge()
            }
            Spacer(Modifier.height(12.dp))
            items.forEach { item ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .border(1.dp, colors.iconBackground, RoundedCornerShape(18.dp))
                        .background(colors.pageBackground).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(painterResource(item.img), item.name, contentScale = ContentScale.Crop,
                        modifier = Modifier.size(width = 72.dp, height = 84.dp)
                            .clip(RoundedCornerShape(12.dp)).background(colors.productCardBackground))
                    Column(Modifier.padding(start = 14.dp).weight(1f)) {
                        Text(item.name, style = WenwenTokens.Typography.titleSmall, color = colors.textPrimary)
                        Text(item.meta, style = WenwenTokens.Typography.caption, color = colors.textSecondary,
                            modifier = Modifier.padding(top = 4.dp))
                        Text(item.note, style = WenwenTokens.Typography.caption, color = colors.textSecondary,
                            modifier = Modifier.padding(top = 6.dp))
                    }
                    val fit = item.tag == "合身"
                    Box(
                        Modifier.clip(WenwenTokens.Radius.capsule)
                            .background(if (fit) colors.accentPink.copy(alpha = 0.55f) else colors.pageBackground)
                            .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .semantics { contentDescription = "${item.name}${item.tag}" },
                    ) {
                        Text(item.tag, style = WenwenTokens.Typography.caption, color = colors.textPrimary)
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(WenwenTokens.Radius.capsule).background(colors.accentPink))
                Text(" 只参考你已有的衣服，不卖货", style = WenwenTokens.Typography.caption, color = colors.textSecondary)
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空身体信息？") },
            text = { Text("身高体重只存本机，清空后尺码建议停用。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    applyBodyInfo(BodyInfo(), "已清空，尺码建议停用")
                }) { Text("清空") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("取消") }
            },
        )
    }
}

/** 身高体重数字输入框，样式与 20 编辑页 BodyNumberField 一致。 */
@Composable
private fun BodyNumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Column(modifier) {
        Text(label, style = WenwenTokens.Typography.caption, color = colors.textSecondary)
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier.fillMaxWidth().height(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surface)
                .border(1.dp, colors.iconBackground, RoundedCornerShape(14.dp))
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = WenwenTokens.Typography.body.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                ),
                cursorBrush = SolidColor(colors.accentCamel),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
                modifier = Modifier.fillMaxWidth()
                    .semantics { contentDescription = label },
            )
        }
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable private fun SizeLightPreview() {
    WenwenWardrobeTheme(false) { SizeAdviceScreen({}, {}, initialBodyInfo = BodyInfo(165, 48)) }
}
@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable private fun SizeDarkPreview() {
    WenwenWardrobeTheme(true) { SizeAdviceScreen({}, {}, initialBodyInfo = BodyInfo(165, 48)) }
}
