package com.wenwen.wardrobe.ui.match

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.R
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.ui.components.DemoBadge
import com.wenwen.wardrobe.ui.components.rememberItemPhoto
import com.wenwen.wardrobe.ui.components.WenwenChip
import com.wenwen.wardrobe.ui.components.WenwenPrimaryButton
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.today.drawGarment
import com.wenwen.wardrobe.ui.today.garmentColor
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 单品图框底色：亮色用纯白页面底和灰卡面拉开，暗色保留浅米商品图卡底。 */
@Composable
private fun garmentBoxColor() =
    if (LocalWenwenColors.current.surface == WenwenTokens.darkColors.surface) {
        LocalWenwenColors.current.productCardBackground
    } else {
        LocalWenwenColors.current.pageBackground
    }

/**
 * 03 搭配页。对齐设计包 v20261217 03 搭配亮暗设计图（361x800）：
 * 顶部栏、当前搭配预览卡、上衣下装外套鞋配饰五行滚动可见，
 * AI 补全与保存搭配常驻悬浮底栏上方（Issue #235），不被五行和
 * 底栏挤到屏外；随机换一件、查看预览在滚动区五行之后。
 * 生产候选池只含 Room 未删除单品和真实照片（Issue #165），空衣橱诚实
 * 空状态；演示数据只由显式演示会话、Preview、截图和测试注入并带徽标，
 * 本页不自带演示默认值。保存走宿主落库，成功回执才显示已保存，
 * 失败保留选择可重试。保存允许不满五件。AI 补全只填空位，
 * 已选不换；随机换一件只换未锁定。锁定实心粉加「已锁定」标签
 * 强区分，未锁定用开锁图标。
 * 日常换单品先用平铺预览，真人试穿只在定版时生成。
 */
@Composable
fun MatchScreen(
    onNavigate: (WenwenRoute) -> Unit,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = { onNavigate(WenwenRoute.Today) },
    state: MatchUiState,
    controller: MatchController,
    isDemo: Boolean,
    /** 读取失败重试：宿主真重订 Room，不在本地切成有内容。 */
    onRetry: () -> Unit = {},
    /** 保存落库：宿主写 RoomOutfitRepository 并标收藏，成功才报已保存。 */
    onSaveOutfit: suspend (SaveOutfitRequest) -> SaveOutfitResult = {
        SaveOutfitResult.Failure("本地库还没接好，这套还没保存，当前选择还在。")
    },
    /** 真实照片文件解析，宿主按 LIST 档给；缺省无照片走占位。 */
    photoFileFor: (String) -> File? = { null },
    /** 部位行换件入口：宿主提供时进 18 单品选择器，不再用内联选择。 */
    onOpenSelector: ((MatchSlot) -> Unit)? = null,
    /** 更多菜单展开态：宿主提供时进搭配保存态，缺省本页可保存持有。 */
    menuExpanded: Boolean? = null,
    onMenuExpandedChange: (Boolean) -> Unit = {},
    /** 预览进试穿带当前套（Issue #233），宿主存所选套再导航。 */
    onOpenTryOn: (com.wenwen.wardrobe.ui.today.TodayOutfit) -> Unit = {
        onNavigate(WenwenRoute.TryOn)
    },
) {
    // 无宿主状态时（Preview/独立测试）的本地菜单态，不进保存态，生产单一来源在宿主
    var localMenuExpanded by remember { mutableStateOf(false) }
    val moreExpanded = menuExpanded ?: localMenuExpanded
    val colors = LocalWenwenColors.current

    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.pageBackground)
            // 沉浸铺满后标题避开状态栏和挖孔，底色照常铺到顶（与今日/衣橱页同口径）
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                ),
            )
            .padding(horizontal = 17.dp)
            .padding(top = 3.dp),
    ) {
        MatchHeader(
            isDemo = isDemo,
            onBack = onBack,
            onShuffleClick = { onNavigate(WenwenRoute.Shuffle) },
            moreExpanded = moreExpanded,
            onMoreExpandedChange = { expanded ->
                localMenuExpanded = expanded
                onMenuExpandedChange(expanded)
            },
        )
        Spacer(Modifier.height(12.dp))
        // 收藏/喜欢入口显形（Issue #239）：两页此前只有彼此互跳、
        // 用户路径不可达。入口常驻搭配页页头下（保存即收藏就在本页），
        // 不加第四个 Tab，双列表不合并，各进各的真数据页。
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SavedOutfitEntry(
                iconRes = R.drawable.ic_bookmark,
                label = "收藏",
                description = "打开收藏",
                modifier = Modifier.weight(1f),
            ) { onNavigate(WenwenRoute.Favorites) }
            SavedOutfitEntry(
                iconRes = R.drawable.ic_like,
                label = "喜欢",
                description = "打开喜欢",
                modifier = Modifier.weight(1f),
            ) { onNavigate(WenwenRoute.Likes) }
        }
        Spacer(Modifier.height(12.dp))
        when (state) {
            MatchUiState.Loading -> Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(
                        bottom = navigationBarBottom +
                            WenwenTokens.BottomBar.contentBottomPadding,
                    ),
            ) { MatchLoadingCard() }
            MatchUiState.EmptyWardrobe -> Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(
                        bottom = navigationBarBottom +
                            WenwenTokens.BottomBar.contentBottomPadding,
                    ),
            ) {
                MatchEmptyWardrobeGuide(
                    onImportClick = { onNavigate(WenwenRoute.Import) },
                )
            }
            is MatchUiState.Error -> {
                MatchErrorBanner(
                    title = "衣橱没读出来",
                    message = state.message,
                    retryLabel = "重新读取",
                    onRetry = onRetry,
                )
                // 有已选才保留搭配区，读失败不吞掉用户已经选好的单品；
                // 一件都没选时不摆五行空部位冒充能搭。
                if (controller.selectedCount > 0) {
                    Spacer(Modifier.height(10.dp))
                    MatchBuilderSection(
                        controller = controller,
                        isDemo = isDemo,
                        onNavigate = onNavigate,
                        onSaveOutfit = onSaveOutfit,
                        photoFileFor = photoFileFor,
                        onOpenSelector = onOpenSelector,
                        onOpenTryOn = onOpenTryOn,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
            }
            is MatchUiState.Content -> {
                if (state.warning != null) {
                    MatchErrorBanner(
                        title = "没能更新",
                        message = state.warning,
                        retryLabel = "重新读取",
                        onRetry = onRetry,
                    )
                    Spacer(Modifier.height(10.dp))
                }
                MatchBuilderSection(
                    controller = controller,
                    isDemo = isDemo,
                    onNavigate = onNavigate,
                    onSaveOutfit = onSaveOutfit,
                    photoFileFor = photoFileFor,
                    onOpenSelector = onOpenSelector,
                    onOpenTryOn = onOpenTryOn,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** 收藏/喜欢入口卡：44dp 触摸高，图标加文字一眼可达（Issue #239）。 */
@Composable
private fun SavedOutfitEntry(
    iconRes: Int,
    label: String,
    description: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = modifier
            .height(WenwenTokens.Spacing.minTouchTarget)
            .clip(WenwenTokens.Radius.cardSmall)
            .background(colors.surface)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp)
            .semantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            painterResource(iconRes),
            contentDescription = null,
            tint = colors.accentPink,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            style = WenwenTokens.Typography.body.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary,
        )
    }
}

@Composable
private fun MatchHeader(
    isDemo: Boolean,
    onBack: () -> Unit,
    onShuffleClick: () -> Unit,
    moreExpanded: Boolean,
    onMoreExpandedChange: (Boolean) -> Unit,
) {
    val colors = LocalWenwenColors.current
    Column {
        Box(
            modifier = Modifier.fillMaxWidth().height(44.dp),
        ) {
            HeaderIconButton(
                iconRes = R.drawable.ic_chevron_left,
                description = "返回",
                onClick = onBack,
                modifier = Modifier.align(Alignment.CenterStart).offset(x = (-12).dp),
            )
            Row(
                modifier = Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "搭配",
                    style = WenwenTokens.Typography.titleLarge.copy(fontSize = 14.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                    maxLines = 1,
                )
                if (isDemo) DemoBadge()
            }
            Row(modifier = Modifier.align(Alignment.CenterEnd)) {
                HeaderIconButton(
                    iconSize = 19.dp,
                    iconRes = R.drawable.ic_more,
                    description = "更多操作",
                    onClick = { onMoreExpandedChange(!moreExpanded) },
                    modifier = Modifier.offset(x = 8.dp),
                )
            }
        }
        if (moreExpanded) {
            // 洗牌页的真实入口：首屏版式与设计图一致，展开后才出现，
            // 保证 05 洗牌和 19 锁定抽屉能从用户路径到达。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(WenwenTokens.Radius.cardSmall)
                    .background(colors.surface)
                    .clickable { onShuffleClick() }
                    .padding(horizontal = 14.dp)
                    .semantics {
                        role = Role.Button
                        contentDescription = "洗牌搭配，滑动发现新组合"
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "洗牌搭配",
                    style = WenwenTokens.Typography.body,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun HeaderIconButton(iconRes: Int, description: String, onClick: () -> Unit, iconSize: androidx.compose.ui.unit.Dp = 22.dp, modifier: Modifier = Modifier) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = modifier.size(44.dp).clickable { onClick() }
            .semantics { role = Role.Button; contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(iconRes), contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(iconSize))
    }
}


@Composable
private fun MatchBuilderSection(
    controller: MatchController,
    isDemo: Boolean,
    onNavigate: (WenwenRoute) -> Unit,
    onSaveOutfit: suspend (SaveOutfitRequest) -> SaveOutfitResult,
    photoFileFor: (String) -> File?,
    onOpenSelector: ((MatchSlot) -> Unit)? = null,
    onOpenTryOn: (com.wenwen.wardrobe.ui.today.TodayOutfit) -> Unit = {
        onNavigate(WenwenRoute.TryOn)
    },
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    var version by remember { mutableIntStateOf(0) }
    var notice by remember { mutableStateOf<String?>(null) }
    var completing by remember { mutableStateOf(false) }
    var pickerSlot by remember { mutableStateOf<MatchSlot?>(null) }
    val scope = rememberCoroutineScope()
    @Suppress("UNUSED_EXPRESSION")
    version

    val saving = controller.saveState is MatchSaveState.Saving
    // 订阅控制器修订计数：候选池删已选、选择器回写换件后界面跟上，
    // 控制器对象不变时也不显旧选择（Issue #165）。
    @Suppress("UNUSED_EXPRESSION")
    controller.revision

    fun onCompleteClick() {
        completing = true
        scope.launch {
            delay(WenwenTokens.Motion.durationSwap.toLong())
            val outcome = controller.aiComplete()
            completing = false
            notice = when {
                outcome.changed && outcome.missingSlots.isEmpty() ->
                    "已补全空位，已选的单品没动。"
                outcome.changed ->
                    "补上了能补的空位，" +
                        outcome.missingSlots.joinToString("、") { it.label } +
                        "还没有可补的单品。"
                outcome.missingSlots.isEmpty() ->
                    "已经选齐了，想换一件用随机换一件。"
                else ->
                    outcome.missingSlots.joinToString("、") { it.label } +
                        "还没有可补的单品，先录入或手动挑选。"
            }
            version++
        }
    }

    fun onSaveClick() {
        val saveState = controller.saveState
        val request = controller.beginSave()
        when {
            request != null -> {
                notice = null
                version++
                scope.launch {
                    val result = try {
                        onSaveOutfit(request)
                    } catch (error: CancellationException) {
                        // 离开页面取消保存协程时先结束尝试，
                        // 宿主持有的控制器不卡在保存中（终审 P1）。
                        controller.cancelSave(request)
                        throw error
                    } catch (error: Exception) {
                        SaveOutfitResult.Failure(
                            "保存失败，当前选择还在，可以再试一次。",
                        )
                    }
                    notice = when (result) {
                        is SaveOutfitResult.Success ->
                            when (controller.completeSave(request)) {
                                MatchSaveCompletion.MATCHED ->
                                    "已保存，可在收藏里查看。"
                                MatchSaveCompletion.CHANGED ->
                                    "上一套已保存，当前选择还没保存。"
                                MatchSaveCompletion.STALE -> notice
                            }
                        is SaveOutfitResult.Failure ->
                            if (controller.failSave(request, result.message)) {
                                result.message
                            } else {
                                notice
                            }
                    }
                    version++
                }
            }
            saveState is MatchSaveState.Saved ->
                notice = "已保存，可在收藏里查看。"
            saveState is MatchSaveState.Saving ->
                notice = "正在保存，稍等一下。"
            else ->
                notice = "先选一件单品，再保存搭配。"
        }
        version++
    }

    Column(modifier = modifier) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 12.dp),
        ) {
            PreviewCard(
                controller = controller,
                isDemo = isDemo,
                photoFileFor = photoFileFor,
                onPreviewClick = {
                    // 带当前套进试穿（Issue #233）；一件没选明示，不进错套。
                    val outfit = controller.currentTryOnOutfit()
                    if (outfit == null) {
                        notice = "先选至少一件，再看试穿。"
                        version++
                    } else {
                        onOpenTryOn(outfit)
                    }
                },
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "选择单品",
                    style = WenwenTokens.Typography.titleSmall.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${MatchSlot.entries.size} 个部位",
                    style = WenwenTokens.Typography.label,
                    color = colors.textSecondary,
                )
                Icon(
                    painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(15.dp),
                )
            }
            Spacer(Modifier.height(2.dp))
            MatchSlot.entries.forEachIndexed { index, slot ->
                SlotRow(
                    slot = slot,
                    item = controller.itemOf(slot),
                    locked = controller.isLocked(slot),
                    isDemo = isDemo,
                    photoFileFor = photoFileFor,
                    onRowClick = {
                        if (saving) {
                            notice = "正在保存，稍等一下再换。"
                        } else if (controller.isLocked(slot)) {
                            notice = "${slot.label}已锁定，先取消锁定再换。"
                        } else if (onOpenSelector != null) {
                            onOpenSelector(slot)
                        } else {
                            pickerSlot = if (pickerSlot == slot) null else slot
                        }
                    },
                    onLockClick = {
                        if (saving) {
                            notice = "正在保存，稍等一下再改锁定。"
                        } else if (controller.toggleLock(slot)) {
                            notice = if (controller.isLocked(slot)) {
                                "已锁定${slot.label}，随机换一件不会动它，补全只填空位。"
                            } else {
                                "已取消锁定${slot.label}。"
                            }
                            version++
                        }
                    },
                )
                if (pickerSlot == slot) {
                    Spacer(Modifier.height(4.dp))
                    SlotPicker(
                        slot = slot,
                        options = controller.optionsOf(slot),
                        currentId = controller.itemOf(slot)?.id,
                        isDemo = isDemo,
                        photoFileFor = photoFileFor,
                        onPick = { item ->
                            if (controller.replace(slot, item)) {
                                notice = "${slot.label}已换成${item.name}。"
                                pickerSlot = null
                                version++
                            } else if (saving) {
                                notice = "正在保存，稍等一下再换。"
                            }
                        },
                    )
                }
                if (index < MatchSlot.entries.lastIndex) {
                    Spacer(Modifier.height(4.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "AI 补全只填空位，已选的不会被换掉",
                style = WenwenTokens.Typography.label,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(2.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                SecondaryEntry(
                    iconRes = R.drawable.ic_replace,
                    label = "随机换一件",
                    description = "随机换一件未锁定的单品",
                    onClick = {
                        notice = if (saving) {
                            "正在保存，稍等一下再换。"
                        } else if (controller.randomReplaceOne()) {
                            "已随机换一件，锁定的没动。"
                        } else {
                            "没有可换的单品，先取消一件的锁定。"
                        }
                        version++
                    },
                    modifier = Modifier.weight(1f),
                )
                SecondaryEntry(
                    iconRes = R.drawable.ic_layers,
                    label = "查看预览",
                    description = "查看试穿预览",
                    onClick = {
                        val outfit = controller.currentTryOnOutfit()
                        if (outfit == null) {
                            notice = "先选至少一件，再看试穿。"
                            version++
                        } else {
                            onOpenTryOn(outfit)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        // 提示固定在常驻操作条上方：点保存/补全的结果不用滚到底才看得见。
        if (notice != null) {
            Text(
                notice.orEmpty(),
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        // 高频操作常驻底栏上方（Issue #235）：五行再高也挤不走，
        // 底 padding 叠加导航栏与悬浮底栏总占用 76dp 再加 8dp 间距，
        // 两颗按钮整颗露在底栏之上，拇指区直接可点。
        val navigationBarBottom =
            WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = 8.dp,
                    bottom = navigationBarBottom +
                        WenwenTokens.BottomBar.height +
                        WenwenTokens.BottomBar.bottomMargin + 8.dp,
                ),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AiCompleteButton(
                completing = completing || saving,
                onClick = { if (!completing && !saving) onCompleteClick() },
                modifier = Modifier.weight(1f),
            )
            val saveState = controller.saveState
            SaveOutfitButton(
                saveState = saveState,
                onClick = { onSaveClick() },
                modifier = Modifier.width(132.dp),
            )
        }
    }
}

/** 保存搭配常驻按钮：描边次级形态，一屏仍只有一个 AI 补全主按钮。 */
@Composable
private fun SaveOutfitButton(
    saveState: MatchSaveState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(WenwenTokens.Radius.capsule)
            .background(colors.surface)
            .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule)
            .clickable { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = when (saveState) {
                    is MatchSaveState.Saved -> "搭配已保存"
                    MatchSaveState.Saving -> "正在保存这套搭配"
                    else -> "保存这套搭配"
                }
            },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(
                if (saveState is MatchSaveState.Saved) {
                    R.drawable.ic_bookmark_filled
                } else {
                    R.drawable.ic_bookmark
                },
            ),
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(17.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            when (saveState) {
                is MatchSaveState.Saved -> "已保存"
                MatchSaveState.Saving -> "保存中…"
                else -> "保存搭配"
            },
            style = WenwenTokens.Typography.body.copy(
                fontSize = 14.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = colors.textPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun PreviewCard(
    controller: MatchController,
    isDemo: Boolean,
    photoFileFor: (String) -> File?,
    onPreviewClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(186.dp)
            .clip(WenwenTokens.Radius.cardLarge)
            .background(colors.surface)
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        FlatLayPreview(controller = controller, isDemo = isDemo, photoFileFor = photoFileFor)
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight(),
        ) {
            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "当前搭配",
                    style = WenwenTokens.Typography.titleSmall.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
                    color = colors.textPrimary,
                    maxLines = 1,
                )
                Box(
                    modifier = Modifier
                        .clip(WenwenTokens.Radius.capsule)
                        .background(colors.accentPink.copy(alpha = 0.45f))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        "共 ${controller.selectedCount} 件",
                        style = WenwenTokens.Typography.label,
                        color = colors.textPrimary,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(
                MatchSlot.entries.joinToString(" · ") { it.label },
                style = WenwenTokens.Typography.micro.copy(lineHeight = 13.sp),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(9.dp))
            Text(
                if (controller.emptySlots.isEmpty()) {
                    "五个部位都选好了"
                } else {
                    "还空着" +
                        controller.emptySlots.joinToString("、") { it.label } +
                        "，不满五件也能保存"
                },
                style = WenwenTokens.Typography.micro.copy(lineHeight = 13.sp),
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(12.dp))
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    painterResource(R.drawable.ic_ai_sparkle),
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    if (controller.lockedCount > 0) {
                        "已锁定 ${controller.lockedCount} 件，可继续调整"
                    } else {
                        "还没有锁定，点锁头留住喜欢的"
                    },
                    style = WenwenTokens.Typography.micro.copy(lineHeight = 13.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .align(Alignment.End)
                    .clickable { onPreviewClick() }
                    .semantics {
                        role = Role.Button
                        contentDescription = "放大看预览效果"
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(WenwenTokens.Radius.capsule)
                        .background(colors.pageBackground),
                    contentAlignment = Alignment.Center,
                ) {
                Icon(
                    painterResource(R.drawable.ic_expand),
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(18.dp),
                )
                }
            }
        }
    }
}

/**
 * 平铺预览：演示会话初始五件用真人演示图，真实单品五部位平铺真实照片，
 * 缺图走图示占位不拿演示图顶替。真人试穿定版时再生成。
 */
@Composable
private fun FlatLayPreview(
    controller: MatchController,
    isDemo: Boolean,
    photoFileFor: (String) -> File?,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = Modifier
            .width(128.dp)
            .height(166.dp)
            .clip(WenwenTokens.Radius.cardSmall)
            .background(garmentBoxColor())
            .semantics {
                contentDescription = "当前搭配平铺预览，共 ${controller.selectedCount} 件"
            },
    ) {
        val initialIds = setOf("top-knit", "bottom-trousers", "outer-coat", "shoes-loafers", "bag-tote")
        val selectedIds = MatchSlot.entries.mapNotNull { controller.itemOf(it)?.id }.toSet()
        if (isDemo && selectedIds == initialIds) {
            Image(
                painter = painterResource(R.drawable.demo_match_hero),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                MatchSlot.entries.chunked(2).forEach { rowSlots ->
                    Row(modifier = Modifier.weight(1f)) {
                        rowSlots.forEach { slot ->
                            val item = controller.itemOf(slot)
                            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                                val photoBitmap = rememberItemPhoto(item?.photoHash, photoFileFor)
                                if (photoBitmap != null && item != null) {
                                    Image(bitmap = photoBitmap, contentDescription = "${item.name}的照片", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                } else if (isDemo && item?.imageRes != null) {
                                    Image(painterResource(item.imageRes), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                } else if (item != null) {
                                    Canvas(modifier = Modifier.fillMaxSize()) { drawGarment(item.kind, garmentColor(item.colorTier)) }
                                } else {
                                    Icon(painterResource(R.drawable.ic_plus), contentDescription = null, tint = WenwenTokens.lightColors.textSecondary, modifier = Modifier.align(Alignment.Center).size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
                .clip(WenwenTokens.Radius.capsule)
                .background(WenwenTokens.lightColors.textPrimary.copy(alpha = 0.82f))
                .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                painterResource(R.drawable.ic_ai_sparkle),
                contentDescription = null,
                tint = WenwenTokens.lightColors.onPrimaryButton,
                modifier = Modifier.size(12.dp),
            )
            Text(
                "预览效果",
                style = WenwenTokens.Typography.label,
                color = WenwenTokens.lightColors.onPrimaryButton,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SlotRow(
    slot: MatchSlot,
    item: MatchItem?,
    locked: Boolean,
    isDemo: Boolean,
    photoFileFor: (String) -> File?,
    onRowClick: () -> Unit,
    onLockClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(75.dp)
            .clip(WenwenTokens.Radius.cardSmall)
            .background(colors.surface)
            .then(
                if (locked) {
                    Modifier.border(
                        1.dp,
                        colors.accentPink,
                        WenwenTokens.Radius.cardSmall,
                    )
                } else {
                    Modifier
                },
            )
            .clickable { onRowClick() }
            .padding(start = 10.dp, end = 10.dp)
            .semantics {
                role = Role.Button
                contentDescription = if (item == null) {
                    "${slot.label}未选择，点按去挑选"
                } else {
                    "${slot.label} ${item.name}，${item.detail}" +
                        if (locked) "，已锁定" else "，点按替换"
                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.width(24.dp)) {
            Text(
                slot.label,
                style = WenwenTokens.Typography.body.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
                color = colors.textPrimary,
                maxLines = 1,
            )
            Box(
                modifier = Modifier
                    .padding(top = 9.dp)
                    .size(6.dp)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(if (item == null) colors.iconBackground else colors.accentCamel),
            )
        }
        Spacer(Modifier.width(9.dp))
        Box(
            modifier = Modifier
                .size(width = 60.dp, height = 61.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(garmentBoxColor()),
            contentAlignment = Alignment.Center,
        ) {
            val photoBitmap = rememberItemPhoto(item?.photoHash, photoFileFor)
            if (photoBitmap != null && item != null) {
                Image(bitmap = photoBitmap, contentDescription = "${item.name}的照片", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else if (isDemo && item?.imageRes != null) {
                Image(painterResource(item.imageRes), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else if (item != null) {
                Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                    drawGarment(item.kind, garmentColor(item.colorTier))
                }
            } else {
                Icon(painterResource(R.drawable.ic_plus), contentDescription = null, tint = WenwenTokens.lightColors.textSecondary, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                item?.name ?: "未选择",
                style = WenwenTokens.Typography.titleSmall.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
                color = if (item == null) colors.textSecondary else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                item?.detail ?: "去挑选，或用 AI 补全",
                style = WenwenTokens.Typography.micro.copy(fontSize = 9.5.sp, lineHeight = 13.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (item != null) {
            if (locked) {
                Box(
                    modifier = Modifier
                        .clip(WenwenTokens.Radius.capsule)
                        .background(colors.accentPink)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        "已锁定",
                        style = WenwenTokens.Typography.label,
                        // 粉底上恒用深色字，亮暗都读得清
                        color = WenwenTokens.lightColors.textPrimary,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.width(2.dp))
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clickable { onLockClick() }
                    .semantics {
                        role = Role.Button
                        selected = locked
                        contentDescription = if (locked) {
                            "取消锁定${slot.label}"
                        } else {
                            "锁定${slot.label}"
                        }
                    },
                contentAlignment = Alignment.CenterEnd,
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(WenwenTokens.Radius.capsule)
                        .background(
                            if (locked) colors.accentPink else colors.pageBackground,
                        )
                        .then(
                            if (locked) {
                                Modifier
                            } else {
                                Modifier.border(
                                    1.dp,
                                    colors.iconBackground,
                                    WenwenTokens.Radius.capsule,
                                )
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(if (locked) R.drawable.ic_lock else R.drawable.ic_lock_open),
                        contentDescription = null,
                        tint = if (locked) {
                            WenwenTokens.lightColors.textPrimary
                        } else {
                            colors.textPrimary
                        },
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
        Spacer(Modifier.width(2.dp))
        Icon(
            painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(15.dp),
        )
    }
}

/** 部位选择列表，当前件带已选标记。 */
@Composable
private fun SlotPicker(
    slot: MatchSlot,
    options: List<MatchItem>,
    currentId: String?,
    isDemo: Boolean,
    photoFileFor: (String) -> File?,
    onPick: (MatchItem) -> Unit,
) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(WenwenTokens.Radius.cardSmall)
            .background(colors.surface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "选${slot.label}",
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                val isCurrent = option.id == currentId
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onPick(option) }
                        .semantics {
                            role = Role.Button
                            selected = isCurrent
                            contentDescription = "${option.name}，${option.detail}" +
                                if (isCurrent) "，当前已选" else ""
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .clip(WenwenTokens.Radius.cardSmall)
                            .background(garmentBoxColor())
                            .then(
                                if (isCurrent) {
                                    Modifier.border(
                                        1.dp,
                                        colors.textPrimary,
                                        WenwenTokens.Radius.cardSmall,
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        val photoBitmap = rememberItemPhoto(option.photoHash, photoFileFor)
                        if (photoBitmap != null) {
                            Image(bitmap = photoBitmap, contentDescription = "${option.name}的照片", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        } else if (isDemo && option.imageRes != null) {
                            Image(painterResource(option.imageRes), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        } else {
                            Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                                drawGarment(option.kind, garmentColor(option.colorTier))
                            }
                        }
                        if (isCurrent) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(16.dp)
                                    .clip(WenwenTokens.Radius.capsule)
                                    .background(colors.primaryButton),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painterResource(R.drawable.ic_check),
                                    contentDescription = null,
                                    tint = colors.onPrimaryButton,
                                    modifier = Modifier.size(11.dp),
                                )
                            }
                        }
                    }
                    Text(
                        option.name,
                        style = WenwenTokens.Typography.caption,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun AiCompleteButton(
    completing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(WenwenTokens.Radius.capsule)
            .background(colors.primaryButton.copy(alpha = if (completing) 0.4f else 1f))
            .clickable(enabled = !completing) { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = if (completing) "AI 补全，正在处理" else "AI 补全"
            },
        contentAlignment = Alignment.Center,
    ) {
        if (completing) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(
                    color = colors.onPrimaryButton,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    "正在补全…",
                    style = WenwenTokens.Typography.body.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onPrimaryButton,
                )
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painterResource(R.drawable.ic_ai_sparkle),
                    contentDescription = null,
                    tint = colors.onPrimaryButton,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    "AI 补全",
                    style = WenwenTokens.Typography.body.copy(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
                    color = colors.onPrimaryButton,
                )
                Icon(
                    painterResource(R.drawable.ic_arrow_right),
                    contentDescription = null,
                    tint = colors.onPrimaryButton,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun SecondaryEntry(
    iconRes: Int,
    label: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = modifier
            .height(42.dp)
            .clickable { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = description
            },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(iconRes), contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(17.dp))
        Text(
            " $label",
            style = WenwenTokens.Typography.caption.copy(fontSize = 12.sp, lineHeight = 16.sp),
            color = colors.textPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun MatchLoadingCard() {
    val colors = LocalWenwenColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(WenwenTokens.Radius.cardLarge)
            .background(colors.surface)
            .padding(WenwenTokens.Spacing.sectionGap),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(WenwenTokens.Radius.capsule)
                .background(colors.iconBackground),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.ic_ai_sparkle),
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(WenwenTokens.Size.iconGrid),
            )
        }
        Text(
            "正在准备你的衣橱…",
            style = WenwenTokens.Typography.titleSmall,
            color = colors.textPrimary,
        )
        Text(
            "单品马上列好。",
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun MatchEmptyWardrobeGuide(onImportClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(WenwenTokens.Radius.cardLarge)
            .background(colors.surface)
            .padding(WenwenTokens.Spacing.pageMargin),
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        Text(
            "还没有单品",
            style = WenwenTokens.Typography.titleSmall,
            color = colors.textPrimary,
        )
        Text(
            "先录入几件常穿的，就能开始搭配。",
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
        )
        WenwenPrimaryButton(text = "去录入衣服", onClick = onImportClick)
    }
}

@Composable
private fun MatchErrorBanner(
    title: String,
    message: String,
    retryLabel: String,
    onRetry: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(WenwenTokens.Radius.cardSmall)
            .background(colors.surface)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painterResource(R.drawable.ic_info),
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = WenwenTokens.Typography.caption.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                maxLines = 1,
            )
            Text(
                message,
                style = WenwenTokens.Typography.label,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        WenwenChip(label = retryLabel, selected = false, onClick = onRetry)
    }
}

/** Preview 显式演示：演示池加演示徽标，保存明示演示不能落库。 */
@Composable
private fun MatchDemoPreview(emptySlot: MatchSlot? = null) {
    MatchScreen(
        onNavigate = {},
        state = MatchUiState.Content(),
        controller = remember { demoMatchController(emptySlot = emptySlot) },
        isDemo = true,
        onSaveOutfit = {
            SaveOutfitResult.Failure("演示数据不能保存，录入真实衣服后就能保存。")
        },
    )
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun MatchLightPreview() {
    WenwenWardrobeTheme(darkTheme = false) { MatchDemoPreview() }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun MatchDarkPreview() {
    WenwenWardrobeTheme(darkTheme = true) { MatchDemoPreview() }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun MatchEmptySlotPreview() {
    WenwenWardrobeTheme(darkTheme = false) {
        MatchDemoPreview(emptySlot = MatchSlot.ACCESSORY)
    }
}
