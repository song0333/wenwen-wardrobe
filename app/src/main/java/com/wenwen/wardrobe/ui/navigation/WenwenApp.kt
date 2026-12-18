package com.wenwen.wardrobe.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.wenwen.wardrobe.ui.components.DemoBadge
import com.wenwen.wardrobe.ui.components.OutfitCard
import com.wenwen.wardrobe.ui.components.WenwenChip
import com.wenwen.wardrobe.ui.components.WenwenPrimaryButton
import com.wenwen.wardrobe.ui.components.WenwenSecondaryButton
import com.wenwen.wardrobe.ui.components.WenwenTitleBar
import com.wenwen.wardrobe.ui.components.sampleOutfitItems
import com.wenwen.wardrobe.ui.theme.AppearanceMode
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.detail.ItemDetailScreen
import com.wenwen.wardrobe.ui.size.SizeAdviceScreen
import com.wenwen.wardrobe.ui.weekplan.WeekPlanScreen
import com.wenwen.wardrobe.ui.likes.LikesScreen
import com.wenwen.wardrobe.ui.favorites.FavoritesScreen
import com.wenwen.wardrobe.ui.stats.StatsScreen
import com.wenwen.wardrobe.ui.share.ShareScreen
import com.wenwen.wardrobe.ui.match.MatchScreen
import com.wenwen.wardrobe.ui.shuffle.ShuffleScreen
import com.wenwen.wardrobe.ui.tryon.TryOnScreen
import com.wenwen.wardrobe.ui.settings.SettingsScreen
import com.wenwen.wardrobe.ui.flowimport.CaptureFlowScreen
import com.wenwen.wardrobe.ui.flowimport.CaptureUiState
import com.wenwen.wardrobe.ui.flowimport.CapturedShot
import com.wenwen.wardrobe.ui.flowimport.PendingConfirmScreen
import com.wenwen.wardrobe.ui.flowimport.PendingField
import com.wenwen.wardrobe.ui.flowimport.PendingItem
import com.wenwen.wardrobe.ui.flowimport.PendingUiState
import com.wenwen.wardrobe.ui.imports.ImportScreen
import com.wenwen.wardrobe.ui.flowedit.EditItemScreen
import com.wenwen.wardrobe.ui.flowedit.EditUiState
import com.wenwen.wardrobe.ui.flowedit.FinalizeHostScreen
import com.wenwen.wardrobe.ui.flowedit.FinalizeUiState
import com.wenwen.wardrobe.ui.flowedit.FinalizeWearRecorder
import com.wenwen.wardrobe.ui.flowedit.InvalidOutfitScreen
import com.wenwen.wardrobe.ui.flowedit.InvalidUiState
import com.wenwen.wardrobe.ui.style.StyleScreen
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.wardrobe.WardrobeScreen

/** 每个页面能去的二级页入口。占位阶段先保证入口出口无死路，后续逐页替换成真页面。 */
private fun entriesOf(route: WenwenRoute): List<WenwenRoute> = when (route) {
    WenwenRoute.Today -> listOf(
        WenwenRoute.WeekPlan, WenwenRoute.TryOn, WenwenRoute.Shuffle,
        WenwenRoute.Favorites, WenwenRoute.SizeAdvice, WenwenRoute.Share, WenwenRoute.Likes,
    )
    WenwenRoute.Wardrobe -> listOf(
        WenwenRoute.Import, WenwenRoute.Settings, WenwenRoute.ItemDetail,
        WenwenRoute.Style, WenwenRoute.Stats,
    )
    WenwenRoute.Match -> listOf(
        WenwenRoute.TryOn, WenwenRoute.Shuffle, WenwenRoute.Share,
    )
    WenwenRoute.TryOn -> listOf(
        WenwenRoute.Finalize, WenwenRoute.Favorites, WenwenRoute.SizeAdvice,
        WenwenRoute.Share, WenwenRoute.ItemDetail,
    )
    WenwenRoute.Shuffle -> listOf(WenwenRoute.Likes, WenwenRoute.ItemDetail)
    WenwenRoute.Import -> listOf(
        WenwenRoute.CaptureFlow, WenwenRoute.PendingConfirm, WenwenRoute.Wardrobe,
    )
    WenwenRoute.CaptureFlow -> listOf(WenwenRoute.PendingConfirm)
    WenwenRoute.PendingConfirm -> emptyList()
    WenwenRoute.WeekPlan -> listOf(
        WenwenRoute.Match, WenwenRoute.TryOn, WenwenRoute.InvalidOutfit,
    )
    WenwenRoute.ItemDetail -> listOf(
        WenwenRoute.EditItem, WenwenRoute.Match, WenwenRoute.Share,
    )
    WenwenRoute.EditItem -> emptyList()
    WenwenRoute.Finalize -> listOf(WenwenRoute.Match)
    WenwenRoute.InvalidOutfit -> listOf(WenwenRoute.Favorites, WenwenRoute.WeekPlan)
    WenwenRoute.Settings -> emptyList()
    WenwenRoute.Favorites -> listOf(WenwenRoute.TryOn, WenwenRoute.InvalidOutfit)
    WenwenRoute.SizeAdvice -> emptyList()
    WenwenRoute.Share -> emptyList()
    WenwenRoute.Style -> emptyList()
    WenwenRoute.Stats -> listOf(WenwenRoute.ItemDetail)
    WenwenRoute.Likes -> listOf(WenwenRoute.TryOn)
}

/**
 * 导航宿主。三 Tab 和二级页进出、返回规则、底栏显隐都在这里接线。
 * 页面内容先占位，后续批次逐页替换，路由和底栏规则不变。
 */
@Composable
fun WenwenApp(
    appearance: AppearanceMode = AppearanceMode.System,
    onAppearanceChange: (AppearanceMode) -> Unit = {},
    /** 21 定版穿着记录写入器。生产由 MainActivity 注入 Room 仓储。 */
    finalizeRecorder: FinalizeWearRecorder? = null,
) {
    val navigator = remember { WenwenNavigator() }
    var version by remember { mutableIntStateOf(0) }
    // 16 录入与 17 待确认共享同一队列（Issue #85）：汇总分流结果真实传入待确认页。
    // 生产导航不预置演示数据：录入页空队列进入，待确认直达为空队列，
    // 演示数据只用于 Preview、截图基准与测试。真实识别接线后由数据层替换。
    var pendingState by remember { mutableStateOf<PendingUiState>(PendingUiState.Empty) }
    // 20/21/22 共享宿主状态（Issue #87）：真实数据层接线前生产不塞演示数据，
    // 编辑页为单品缺失态、定版页为空态、失效页为搭配缺失态，均可返回来源；
    // 21 的确认/纠正回调已接真实穿着记录仓储（finalizeRecorder），
    // 有真实搭配清单注入后即走同一写入/撤销路径。
    val editState by remember { mutableStateOf<EditUiState>(EditUiState.Missing) }
    val finalizeState by remember { mutableStateOf<FinalizeUiState>(FinalizeUiState.Empty) }
    val invalidState by remember { mutableStateOf<InvalidUiState>(InvalidUiState.OutfitMissing) }
    // 读一次 version，让返回栈变化触发重组
    @Suppress("UNUSED_EXPRESSION")
    version
    val route = navigator.current

    BackHandler(enabled = navigator.canGoBack) {
        navigator.goBack()
        version++
    }

    // 今日页组装（脚手架+底栏+内容）全在 WenwenShell.kt 并进截图指纹；
    // 本文只分发，改其他页面接线不改变今日页整屏图、不触发重截。
    if (route == WenwenRoute.Today) {
        TodayRouteContent(
            onNavigate = {
                navigator.navigate(it)
                version++
            },
            onSelectTab = {
                navigator.selectTab(it)
                version++
            },
        )
    } else {
        WenwenShell(
            showsBottomBar = route.showsBottomBar,
            selectedTab = navigator.currentTab,
            onSelectTab = {
                navigator.selectTab(it)
                version++
            },
        ) {
            if (route == WenwenRoute.Settings) {
                SettingsScreen(
                    appearance = appearance,
                    onAppearanceChange = onAppearanceChange,
                    onBack = {
                        navigator.goBack()
                        version++
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (route == WenwenRoute.TryOn) {
                TryOnScreen(
                    onBack = {
                        navigator.goBack()
                        version++
                    },
                    onNavigate = {
                        navigator.navigate(it)
                        version++
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (route == WenwenRoute.Wardrobe) {
                WardrobeScreen(
                    onNavigate = {
                        navigator.navigate(it)
                        version++
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (route == WenwenRoute.Shuffle) {
                ShuffleScreen(
                    onBack = {
                        navigator.goBack()
                        version++
                    },
                    onNavigate = {
                        navigator.navigate(it)
                        version++
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (route == WenwenRoute.Import) {
                ImportScreen(
                    onBack = {
                        navigator.goBack()
                        version++
                    },
                    onNavigate = {
                        navigator.navigate(it)
                        version++
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (route == WenwenRoute.Match) {
                MatchScreen(
                    onNavigate = {
                        navigator.navigate(it)
                        version++
                    },
                    onBack = {
                        if (navigator.canGoBack) {
                            navigator.goBack()
                        } else {
                            navigator.selectTab(WenwenRoute.Today)
                        }
                        version++
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (route == WenwenRoute.ItemDetail) {
                ItemDetailScreen(
                    onBack = {
                        navigator.goBack()
                        version++
                    },
                    onNavigate = {
                        navigator.navigate(it)
                        version++
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (route == WenwenRoute.SizeAdvice) {
                SizeAdviceScreen(
                    onBack = {
                        navigator.goBack()
                        version++
                    },
                    onNavigate = {
                        navigator.navigate(it)
                        version++
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (route == WenwenRoute.WeekPlan) {
                WeekPlanScreen(
                    onBack = {
                        navigator.goBack()
                        version++
                    },
                    onNavigate = {
                        navigator.navigate(it)
                        version++
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (route == WenwenRoute.Likes) {
                LikesScreen(
                    onBack = {
                        navigator.goBack()
                        version++
                    },
                    onNavigate = {
                        navigator.navigate(it)
                        version++
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (route == WenwenRoute.Favorites) {
                FavoritesScreen(
                    onBack = {
                        navigator.goBack()
                        version++
                    },
                    onNavigate = {
                        navigator.navigate(it)
                        version++
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (route == WenwenRoute.Stats) {
                StatsScreen(
                    onBack = {
                        navigator.goBack()
                        version++
                    },
                    onNavigate = {
                        navigator.navigate(it)
                        version++
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (route == WenwenRoute.Share) {
                ShareScreen(
                    onBack = {
                        navigator.goBack()
                        version++
                    },
                    onNavigate = {
                        navigator.navigate(it)
                        version++
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (route == WenwenRoute.Style) {
                StyleScreen(
                    onBack = {
                        navigator.goBack()
                        version++
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (route == WenwenRoute.CaptureFlow) {
                CaptureFlowScreen(
                    initialState = CaptureUiState.Content(emptyList()),
                    onBack = {
                        navigator.goBack()
                        version++
                    },
                    onGoPending = { summary ->
                        pendingState = PendingUiState.Content(
                            summary.pending.map { it.toPendingItem() },
                        )
                        navigator.navigate(WenwenRoute.PendingConfirm)
                        version++
                    },
                    onCorrectDirectImported = { shot ->
                        pendingState = PendingUiState.Content(listOf(shot.toPendingItem()))
                        navigator.navigate(WenwenRoute.PendingConfirm)
                        version++
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (route == WenwenRoute.PendingConfirm) {
                PendingConfirmScreen(
                    onBack = {
                        navigator.goBack()
                        version++
                    },
                    modifier = Modifier.fillMaxSize(),
                    initialState = pendingState,
                )
            } else if (route == WenwenRoute.EditItem) {
                EditItemScreen(
                    onBack = {
                        navigator.goBack()
                        version++
                    },
                    initialState = editState,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (route == WenwenRoute.Finalize) {
                FinalizeHostScreen(
                    onBack = {
                        navigator.goBack()
                        version++
                    },
                    initialState = finalizeState,
                    onReshuffle = {
                        navigator.navigate(WenwenRoute.Match)
                        version++
                    },
                    recorder = finalizeRecorder,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (route == WenwenRoute.InvalidOutfit) {
                InvalidOutfitScreen(
                    onBack = {
                        navigator.goBack()
                        version++
                    },
                    initialState = invalidState,
                    modifier = Modifier.fillMaxSize(),
                )
            } else PlaceholderScreen(
                route = route,
                canGoBack = navigator.canGoBack,
                onBack = {
                    navigator.goBack()
                    version++
                },
                onNavigate = {
                    navigator.navigate(it)
                    version++
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun PlaceholderScreen(
    route: WenwenRoute,
    canGoBack: Boolean,
    onBack: () -> Unit,
    onNavigate: (WenwenRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    // 沉浸铺满后内容自己避让：顶部避开状态栏和挖孔，底部留白再加导航栏高度，
    // 最后一行不被胶囊和手势条遮住。页面底色在避让区后面照常铺满。
    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.pageBackground)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                ),
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = WenwenTokens.Spacing.pageMargin)
            .padding(
                top = WenwenTokens.Spacing.pageMargin,
                bottom = navigationBarBottom + if (route.showsBottomBar) {
                    WenwenTokens.BottomBar.contentBottomPadding
                } else {
                    WenwenTokens.Spacing.sectionGap
                },
            ),
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        WenwenTitleBar(
            title = route.title,
            subtitle = "页面占位，后续按基准图逐屏实现",
            onBack = if (canGoBack) onBack else null,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap)) {
            DemoBadge()
            Text(
                if (route.showsBottomBar) "本页带底栏" else "本页无底栏",
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
            )
        }
        OutfitCard(
            title = "今日通勤搭配",
            reason = "羊绒大衣配直筒裤，保暖又利落。",
            items = sampleOutfitItems,
            isDemo = true,
            onItemClick = { onNavigate(WenwenRoute.ItemDetail) },
        )
        val entries = entriesOf(route)
        if (entries.isNotEmpty()) {
            Text(
                "去看看",
                style = WenwenTokens.Typography.titleSmall,
                color = colors.textPrimary,
            )
            entries.chunked(3).forEach { rowEntries ->
                Row(horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.gridColumnGap)) {
                    rowEntries.forEach { entry ->
                        WenwenChip(
                            label = entry.title,
                            selected = false,
                            onClick = { onNavigate(entry) },
                        )
                    }
                }
            }
        }
        WenwenPrimaryButton(text = "就穿这套", onClick = {})
        WenwenSecondaryButton(text = "换一套", onClick = {})
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun WenwenAppLightPreview() {
    WenwenWardrobeTheme(darkTheme = false) { WenwenApp() }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun WenwenAppDarkPreview() {
    WenwenWardrobeTheme(darkTheme = true) { WenwenApp() }
}

/** 已拍一件转待确认一件：识别结果未接真服务前，三项必填留给用户核对，不虚构品类。 */
private fun CapturedShot.toPendingItem(): PendingItem {
    val percent = ((confidence ?: 0f) * 100).toInt()
    return PendingItem(
        id = id,
        name = label,
        aiLine = if (confidence == null) {
            "识别中，先核对三项"
        } else {
            "识别置信度 $percent%，请核对三项"
        },
        confidencePercent = percent,
        categoryLabel = "请选择品类",
        uncertainFields = setOf(
            PendingField.CATEGORY, PendingField.SEASON, PendingField.STATUS,
        ),
    )
}
