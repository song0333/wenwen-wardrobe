package com.wenwen.wardrobe.ui.detail

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.components.DemoBadge
import com.wenwen.wardrobe.ui.components.PhotoVariant
import com.wenwen.wardrobe.ui.components.rememberItemPhoto
import java.io.File
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme

/**
 * 08 单品详情页。无底栏。顶栏、大图卡（真实照片按哈希显示，Issue #239）、
 * 常搭组合（已保存搭配真数据）、
 * 用它搭一套（默认锁定本件）、编辑信息/记录穿着。
 * 四格数据与状态胶囊已随减法删除（Issue #132），空缺由常搭组合上移收拢。
 * 几何按设计包 v20261217 08 图实测（361x800），颜色只引用令牌。
 * 记录穿着图标设计为日历加号，共享集无此形，暂用 plus 并登记形状差。
 */
@Composable
fun ItemDetailScreen(
    onBack: () -> Unit = {},
    onNavigate: (WenwenRoute) -> Unit = {},
    modifier: Modifier = Modifier,
    initialState: ItemDetailUiState = ItemDetailUiState.Loading,
    /** 编辑信息进 20，带当前单品快照，宿主按 id 解析真实或演示数据。 */
    onEdit: (ItemDetailData) -> Unit = { onNavigate(WenwenRoute.EditItem) },
    /** 喜欢后回调，宿主回写本地库或演示会话。 */
    onDataChanged: (ItemDetailData) -> Unit = {},
    /** 记录穿着后回调，宿主写穿着记录或演示会话。 */
    onRecordWear: (ItemDetailData) -> Unit = onDataChanged,
    /** 更多菜单删除后回调，宿主回写删除标记。 */
    onDeleted: () -> Unit = {},
    /** 演示会话数据带演示徽标，真实单品不带。 */
    isDemo: Boolean = false,
    /** 宿主回写失败提示，覆盖页面状态文案，不假报已保存。 */
    externalMessage: String? = null,
    /** 真实照片文件解析，宿主按 LIST 档给、详情采样 MAIN 档（Issue #239）。 */
    photoFileFor: (String) -> File? = { null },
    /** 点常搭卡：宿主按收藏/喜欢标记进对应列表；演示卡回搭配页。 */
    onOpenCombo: (ComboSuggestion) -> Unit = { onNavigate(WenwenRoute.Match) },
) {
    val colors = LocalWenwenColors.current
    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var statusText by remember { mutableStateOf<String?>(null) }
    var showMore by remember { mutableStateOf(false) }
    var deleted by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            ),
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = WenwenTokens.Spacing.pageMargin)
                .padding(bottom = navigationBarBottom + 8.dp),
        ) {
            Spacer(Modifier.height(6.dp))
            // 顶栏
            Box(Modifier.fillMaxWidth().height(WenwenTokens.Spacing.minTouchTarget)) {
                IconButton(R.drawable.ic_chevron_left, "返回", Modifier.align(Alignment.CenterStart)) {
                    onBack()
                }
                Text(
                    "单品详情",
                    style = WenwenTokens.Typography.titleSmall.copy(
                        fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.textPrimary,
                    modifier = Modifier.align(Alignment.Center).semantics { heading() },
                )
                Row(Modifier.align(Alignment.CenterEnd)) {
                    IconButton(R.drawable.ic_more, "更多") { showMore = !showMore }
                }
            }
            when (val state = initialState) {
                ItemDetailUiState.Loading -> MessageCard("正在读取单品…")
                is ItemDetailUiState.Error -> MessageCard(state.message)
                is ItemDetailUiState.Content -> {
                    val controller = remember(state) { ItemDetailController(state.data) }
                    var version by remember { mutableIntStateOf(0) }
                    @Suppress("UNUSED_EXPRESSION")
                    version
                    val data = controller.data
                    if (deleted || controller.deleted) {
                        MessageCard("这件已经删除")
                        Spacer(Modifier.height(16.dp))
                        PrimaryButton("返回衣橱") { onBack() }
                    } else {
                        // 大图卡
                        Box(
                            Modifier.fillMaxWidth().height(282.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(colors.productCardBackground),
                        ) {
                            // 大图真显示（Issue #239）：真实单品按哈希解码
                            // 本机照片（MAIN 档采样），演示单品显演示图；
                            // 没照片或文件暂不可用诚实占位，不拿演示图顶替。
                            val photoBitmap = rememberItemPhoto(
                                data.photoHash, photoFileFor, PhotoVariant.Main1600,
                            )
                            when {
                                photoBitmap != null -> Image(
                                    bitmap = photoBitmap,
                                    contentDescription = data.name,
                                    // 用户裁决 2026-12-18：大图完整显示，不裁下摆
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                data.imageRes != null -> Image(
                                    painter = painterResource(data.imageRes),
                                    contentDescription = data.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                else -> Column(
                                    Modifier.align(Alignment.Center),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_dress),
                                        contentDescription = "${data.name}照片暂不可用",
                                        tint = colors.accentCamel,
                                        modifier = Modifier.size(40.dp),
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        if (data.photoHash == null) {
                                            "还没有照片，去编辑里换一张"
                                        } else {
                                            "照片暂不可用"
                                        },
                                        style = WenwenTokens.Typography.caption,
                                        color = colors.textSecondary,
                                    )
                                }
                            }
                            if (isDemo) {
                                DemoBadge(
                                    Modifier.align(Alignment.TopStart)
                                        .padding(start = 12.dp, top = 12.dp),
                                )
                            }
                            Box(
                                Modifier.align(Alignment.TopEnd).padding(8.dp)
                                    .size(WenwenTokens.Spacing.minTouchTarget)
                                    .toggleable(value = data.liked, role = Role.Switch) {
                                        statusText = if (controller.toggleLiked()) {
                                            version++; onDataChanged(controller.data); "已喜欢"
                                        } else {
                                            version++; onDataChanged(controller.data); "已取消喜欢"
                                        }
                                    }
                                    .semantics {
                                        contentDescription = if (data.liked) "已喜欢" else "喜欢"
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    Modifier.size(36.dp).clip(WenwenTokens.Radius.capsule)
                                        .background(colors.pageBackground.copy(alpha = 0.95f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(
                                            if (data.liked) R.drawable.ic_like_filled
                                            else R.drawable.ic_like,
                                        ),
                                        contentDescription = null,
                                        tint = colors.accentPink,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            data.name,
                            style = WenwenTokens.Typography.titleLarge.copy(
                                fontSize = 26.sp, lineHeight = 32.sp,
                            ),
                            color = colors.textPrimary,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            data.meta,
                            style = WenwenTokens.Typography.caption.copy(lineHeight = 18.sp),
                            color = colors.textSecondary,
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "常搭组合",
                            style = WenwenTokens.Typography.titleSmall.copy(
                                fontSize = 17.sp, lineHeight = 23.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = colors.textPrimary,
                        )
                        Spacer(Modifier.height(4.dp))
                        if (data.combos.isEmpty()) {
                            Text(
                                "还没有保存过含这件的搭配，去搭配页保存一套后会出现在这里。",
                                style = WenwenTokens.Typography.caption.copy(lineHeight = 18.sp),
                                color = colors.textSecondary,
                            )
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                data.combos.forEach { combo ->
                                    Column(
                                        Modifier.weight(1f)
                                            .clickable(role = Role.Button) {
                                                onOpenCombo(combo)
                                            }
                                            .semantics { contentDescription = combo.label },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth().height(110.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(colors.productCardBackground),
                                        ) {
                                            ComboPhoto(
                                                photoHash = combo.photoHashA,
                                                imageRes = combo.imageResA,
                                                photoFileFor = photoFileFor,
                                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                            )
                                            ComboPhoto(
                                                photoHash = combo.photoHashB,
                                                imageRes = combo.imageResB,
                                                photoFileFor = photoFileFor,
                                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            combo.label,
                                            style = WenwenTokens.Typography.caption.copy(
                                                lineHeight = 17.sp,
                                            ),
                                            color = colors.textPrimary,
                                        )
                                    }
                                }
                                if (data.combos.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        PrimaryButton("用它搭一套") {
                            onNavigate(WenwenRoute.Match)
                        }
                        Row(Modifier.fillMaxWidth()) {
                            SecondaryAction(
                                R.drawable.ic_edit, "编辑信息", Modifier.weight(1f),
                            ) { onEdit(controller.data) }
                            SecondaryAction(
                                R.drawable.ic_plus, "记录穿着", Modifier.weight(1f),
                            ) {
                                statusText = controller.recordWear()
                                onRecordWear(controller.data)
                                version++
                            }
                        }
                    }
                }
            }
        }
        (externalMessage ?: statusText)?.let { text ->
            Text(
                text,
                style = WenwenTokens.Typography.caption.copy(lineHeight = 16.sp),
                color = colors.onChipSelected,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = navigationBarBottom + 100.dp)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.chipSelected)
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (showMore) {
            Column(
                Modifier.align(Alignment.TopEnd)
                    .padding(top = 52.dp, end = WenwenTokens.Spacing.pageMargin)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.settingsCardSurface)
                    .border(1.dp, colors.bottomBarBorder, RoundedCornerShape(16.dp))
                    .padding(vertical = 6.dp),
            ) {
                Text(
                    "删除单品",
                    style = WenwenTokens.Typography.body.copy(lineHeight = 20.sp),
                    color = colors.textPrimary,
                    modifier = Modifier.clickable(role = Role.Button) {
                        showMore = false
                        deleted = true
                        onDeleted()
                    }.padding(horizontal = 20.dp, vertical = 12.dp)
                        .semantics { contentDescription = "删除单品" },
                )
            }
        }
    }
}

/** 常搭卡半幅图：真实照片按哈希解码，演示图只在演示卡用，缺图占位图标。 */
@Composable
private fun ComboPhoto(
    photoHash: String?,
    imageRes: Int?,
    photoFileFor: (String) -> File?,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    val photoBitmap = rememberItemPhoto(photoHash, photoFileFor)
    Box(modifier.background(colors.productCardBackground), contentAlignment = Alignment.Center) {
        when {
            photoBitmap != null -> Image(
                bitmap = photoBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            imageRes != null -> Image(
                painter = painterResource(imageRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            else -> Icon(
                painter = painterResource(R.drawable.ic_dress),
                contentDescription = null,
                tint = colors.accentCamel,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

@Composable
private fun IconButton(
    iconRes: Int,
    description: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier.size(WenwenTokens.Spacing.minTouchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun PrimaryButton(label: String, onClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    Row(
        Modifier.fillMaxWidth().height(WenwenTokens.Size.primaryButtonHeight)
            .clip(WenwenTokens.Radius.capsule)
            .background(colors.primaryButton)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = WenwenTokens.Typography.body.copy(
                fontWeight = FontWeight.SemiBold, lineHeight = 20.sp,
            ),
            color = colors.onPrimaryButton,
        )
        Spacer(Modifier.width(10.dp))
        Icon(
            painter = painterResource(R.drawable.ic_arrow_right),
            contentDescription = null,
            tint = colors.onPrimaryButton,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun SecondaryAction(
    iconRes: Int,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier.height(WenwenTokens.Spacing.minTouchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            style = WenwenTokens.Typography.caption.copy(lineHeight = 17.sp),
            color = colors.textPrimary,
        )
    }
}

@Composable
private fun MessageCard(message: String) {
    val colors = LocalWenwenColors.current
    Box(
        Modifier.fillMaxWidth().clip(WenwenTokens.Radius.cardLarge)
            .background(colors.surface).padding(horizontal = 20.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            message,
            style = WenwenTokens.Typography.body.copy(lineHeight = 22.sp),
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
        )
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun ItemDetailLightPreview() {
    WenwenWardrobeTheme(darkTheme = false) {
        ItemDetailScreen(initialState = ItemDetailUiState.Content(ItemDetailData()), isDemo = true)
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun ItemDetailDarkPreview() {
    WenwenWardrobeTheme(darkTheme = true) {
        ItemDetailScreen(initialState = ItemDetailUiState.Content(ItemDetailData()), isDemo = true)
    }
}
