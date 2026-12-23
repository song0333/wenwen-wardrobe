package com.wenwen.wardrobe.ui.detail

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.domain.model.ItemPhoto
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.wenwen.wardrobe.ui.components.DemoBadge
import com.wenwen.wardrobe.ui.components.PhotoVariant
import com.wenwen.wardrobe.ui.components.rememberItemPhoto
import java.io.File
import com.wenwen.wardrobe.ui.lazy.WenwenLazyContentType
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.navigation.WenwenSharedTransition
import com.wenwen.wardrobe.ui.navigation.rememberSharedItemBoundsModifier
import com.wenwen.wardrobe.ui.navigation.rememberSharedItemImageModifier
import com.wenwen.wardrobe.ui.theme.LocalContentFontScale
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.scaledContent
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.components.WenwenSecondaryHeader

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
    /**
     * 更多菜单删除确认后回调（信任批 P0-7）：宿主落库成功返回 true，
     * 页面才进已删除态；失败返回 false，页面留原样可重试。
     */
    onDeleted: suspend () -> Boolean = { true },
    /** 已删除态撤销删除：宿主恢复成功返回 true，页面才回来。 */
    onUndoDelete: suspend () -> Boolean = { true },
    /**
     * 更多菜单复制一件（Issue #339）：宿主把本件预填成待确认草稿
     * 并打开待确认页，成功返回 true；失败返回 false 留在详情明示
     * 原因。为空时不显菜单项（演示单品不进真实队列）。
     */
    onClone: (suspend () -> Boolean)? = null,
    /** 演示会话数据带演示徽标，真实单品不带。 */
    isDemo: Boolean = false,
    /** 宿主回写失败提示，覆盖页面状态文案，不假报已保存。 */
    externalMessage: String? = null,
    /** 真实照片文件解析，宿主按 LIST 档给、详情采样 MAIN 档（Issue #239）。 */
    photoFileFor: (String) -> File? = { null },
    /** 点常搭卡：宿主按收藏/喜欢标记进对应列表；演示卡回搭配页。 */
    onOpenCombo: (ComboSuggestion) -> Unit = { onNavigate(WenwenRoute.Match) },
    /**
     * 用它搭一套：把本件 id 交给宿主换进搭配并锁定（信任批 P0-3）。
     * 默认只跳搭配页保预览与旧调用方；生产宿主必须注入真接线，
     * 换件或锁定失败留在详情明说，不假装已锁定。
     */
    onUseInOutfit: (String) -> Unit = { onNavigate(WenwenRoute.Match) },
    /** 减少动效（Issue #270）：轮播跳转直接切换不做滑动动画。 */
    reduceMotion: Boolean = false,
    /** 长按缩略图设封面，宿主落库；为空时不显菜单（演示单品）。 */
    onSetCoverPhoto: ((ItemPhoto) -> Unit)? = null,
    /**
     * 长按缩略图删这张（信任批 P0-7）：先确认，宿主落库成功返回
     * 删除结果（含递补封面），页面才显撤销条；失败返回 null。
     * 为空时不显菜单（演示单品）。
     */
    onRemovePhoto: (suspend (ItemPhoto) -> DetailPhotoRemoval?)? = null,
    /** 撤销删照片：宿主恢复成功返回 true，撤销条才收起。 */
    onRestorePhoto: (suspend (ItemPhoto, String?) -> Boolean)? = null,
    /**
     * 衣橱到详情共享转场上下文（Issue #390）：只有衣橱来源由
     * 宿主传入，大图挂共享 modifier；为空时不挂，布局不变。
     */
    sharedTransition: WenwenSharedTransition? = null,
    /** 共享转场匹配的单品 id，宿主按导航参数传入，加载态也可用。 */
    sharedItemId: String? = null,
    /** 加载态先显的大图信息，衣橱来源且宿主已知单品时传入。 */
    loadingSharedHero: LoadingSharedHero? = null,
) {
    val colors = LocalWenwenColors.current
    // 共享 modifier 在页面顶层按单品 id 建一次（Issue #390）：
    // 加载态大图与内容态大图共用同一组，加载转内容不重挂、
    // 不重启飞行动画。无转场上下文时两组都是空 modifier。
    val sharedHeroItemId = sharedItemId
        ?: (initialState as? ItemDetailUiState.Content)?.data?.id
    val sharedBoundsModifier = rememberSharedItemBoundsModifier(
        sharedTransition, sharedHeroItemId, WenwenTokens.Radius.cardLarge,
    )
    val sharedImageModifier = rememberSharedItemImageModifier(
        sharedTransition, sharedHeroItemId,
    )
    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var statusText by remember { mutableStateOf<String?>(null) }
    var showMore by remember { mutableStateOf(false) }
    var deleted by remember { mutableStateOf(false) }
    // 删除确认与撤销（信任批 P0-7，与编辑页一致）：点删除只弹确认，
    // 取消什么都不发生；落库成功才进已删除态或显照片撤销条。
    var confirmDeleteItem by remember { mutableStateOf(false) }
    var confirmRemovePhoto by remember { mutableStateOf<ItemPhoto?>(null) }
    var pendingUndoPhoto by remember {
        mutableStateOf<Pair<ItemPhoto, String?>?>(null)
    }
    var actionBusy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // 照片撤销窗口五秒，与衣橱/收藏/喜欢撤销同口径；到期只收入口，
    // 软删行不物理清理。操作中不收，失败保留入口可重试。
    LaunchedEffect(pendingUndoPhoto?.first?.id) {
        if (pendingUndoPhoto != null) {
            delay(5000)
            if (!actionBusy) pendingUndoPhoto = null
        }
    }

    Box(
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            ),
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = WenwenTokens.Spacing.pageMargin)
                .padding(bottom = navigationBarBottom + WenwenTokens.Spacing.compactGap),
        ) {
            WenwenSecondaryHeader(
                title = "单品详情",
                subtitle = null,
                onBack = onBack,
            ) {
                IconButton(R.drawable.ic_more, "更多") { showMore = !showMore }
            }
            when (val state = initialState) {
                ItemDetailUiState.Loading -> {
                    // 衣橱来源加载态先显大图几何接住共享转场
                    // （Issue #390）：同哈希列表档缓存图与网格同
                    // 缓存键同步命中，内容到达后同几何换高清图；
                    // 无大图信息时维持原样只有提示卡。
                    val hero = loadingSharedHero
                    if (hero != null && sharedTransition != null) {
                        Box(
                            Modifier.fillMaxWidth()
                                .height(WenwenTokens.ItemDetail.heroHeight),
                        ) {
                            Box(
                                Modifier.fillMaxSize()
                                    .then(sharedBoundsModifier)
                                    .clip(WenwenTokens.Radius.cardLarge)
                                    .background(colors.productCardBackground),
                            ) {
                                val cachedBitmap = rememberItemPhoto(
                                    hero.photoHash, photoFileFor,
                                )
                                if (cachedBitmap != null) {
                                    Image(
                                        bitmap = cachedBitmap,
                                        contentDescription = hero.name,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                            .then(sharedImageModifier),
                                    )
                                } else {
                                    Column(
                                        Modifier.align(Alignment.Center),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_dress),
                                            contentDescription = "${hero.name}照片暂不可用",
                                            tint = colors.accentCamel,
                                            modifier = Modifier.size(
                                                WenwenTokens.Size.missingPhotoIconSize,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                    }
                    MessageCard("正在读取单品…")
                }
                is ItemDetailUiState.Error -> MessageCard(state.message)
                is ItemDetailUiState.Content -> {
                    val controller = remember(state) { ItemDetailController(state.data) }
                    var version by remember { mutableIntStateOf(0) }
                    @Suppress("UNUSED_EXPRESSION")
                    version
                    val data = controller.data
                    if (deleted || controller.deleted) {
                        // 与编辑页已删除态同文案同撤销（信任批 P0-7）；
                        // 宿主恢复成功才回来，失败留在已删除态可重试。
                        MessageCard(
                            "「${data.name}」已删除。已保存的搭配不会被删，" +
                                "收藏里会提示移除。",
                        )
                        Spacer(Modifier.height(WenwenTokens.Spacing.contentGap))
                        PrimaryButton("撤销删除") {
                            if (!actionBusy) {
                                actionBusy = true
                                scope.launch {
                                    if (onUndoDelete()) {
                                        controller.undoDelete()
                                        deleted = false
                                        statusText = "已恢复「${data.name}」"
                                    }
                                    actionBusy = false
                                }
                            }
                        }
                        Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                        SecondaryAction(
                            R.drawable.ic_chevron_left, "返回衣橱",
                            Modifier.fillMaxWidth(),
                        ) { onBack() }
                    } else {
                        if (data.photos.size > 1) {
                        // 多图轮播（Issue #270）：大图高不变，缩略图条在卡下；
                        // 单图走下面原版式，不显页码与缩略图条。
                        DetailMultiPhoto(
                            sharedBoundsModifier = sharedBoundsModifier,
                            sharedTransition = sharedTransition,
                            sharedItemId = sharedHeroItemId,
                            data = data,
                            photoFileFor = photoFileFor,
                            isDemo = isDemo,
                            reduceMotion = reduceMotion,
                            onSetCoverPhoto = onSetCoverPhoto,
                            onRemovePhoto = if (onRemovePhoto != null) {
                                { photo -> confirmRemovePhoto = photo }
                            } else {
                                null
                            },
                            onToggleLiked = {
                                statusText = if (controller.toggleLiked()) {
                                    version++; onDataChanged(controller.data); "已喜欢"
                                } else {
                                    version++; onDataChanged(controller.data); "已取消喜欢"
                                }
                            },
                        )
                        } else {
                        // 大图卡。共享转场两组（Issue #390）：内层容器
                        // sharedBounds 加图片 sharedElement，演示徽标与
                        // 喜欢按钮留在共享子树外随本页淡入，不跟着飞。
                        Box(
                            Modifier.fillMaxWidth().height(WenwenTokens.ItemDetail.heroHeight),
                        ) {
                        Box(
                            Modifier.fillMaxSize()
                                .then(sharedBoundsModifier)
                                .clip(WenwenTokens.Radius.cardLarge)
                                .background(colors.productCardBackground),
                        ) {
                            // 大图真显示（Issue #239）：真实单品按哈希解码
                            // 本机照片（MAIN 档采样），演示单品显演示图；
                            // 没照片或文件暂不可用诚实占位，不拿演示图顶替。
                            // MAIN 档未命中时先用同哈希列表档缓存图
                            // （Issue #390）：与衣橱网格同缓存键同步命中，
                            // 接住共享转场，高清图到达后同几何直接替换。
                            val mainBitmap = rememberItemPhoto(
                                data.photoHash, photoFileFor, PhotoVariant.Main1600,
                            )
                            val listBitmap = rememberItemPhoto(
                                data.photoHash, photoFileFor,
                            )
                            val photoBitmap = mainBitmap ?: listBitmap
                            when {
                                photoBitmap != null -> Image(
                                    bitmap = photoBitmap,
                                    contentDescription = data.name,
                                    // 用户裁决 2026-12-18：大图完整显示，不裁下摆
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                        .then(sharedImageModifier),
                                )
                                data.imageRes != null -> Image(
                                    painter = painterResource(data.imageRes),
                                    contentDescription = data.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                        .then(sharedImageModifier),
                                )
                                else -> Column(
                                    Modifier.align(Alignment.Center),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_dress),
                                        contentDescription = "${data.name}照片暂不可用",
                                        tint = colors.accentCamel,
                                        modifier = Modifier.size(WenwenTokens.Size.missingPhotoIconSize),
                                    )
                                    Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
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
                        }
                            if (isDemo) {
                                DemoBadge(
                                    Modifier.align(Alignment.TopStart)
                                        .padding(start = WenwenTokens.Spacing.cardGap, top = WenwenTokens.Spacing.cardGap),
                                )
                            }
                            Box(
                                Modifier.align(Alignment.TopEnd).padding(WenwenTokens.Spacing.compactGap)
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
                                    Modifier.size(WenwenTokens.ItemDetail.likeButtonSize).clip(WenwenTokens.Radius.capsule)
                                        .background(colors.pageBackground.copy(alpha = WenwenTokens.Alpha.likeButtonBackground)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(
                                            if (data.liked) R.drawable.ic_like_filled
                                            else R.drawable.ic_like,
                                        ),
                                        contentDescription = null,
                                        tint = colors.accentPink,
                                        modifier = Modifier.size(WenwenTokens.Size.iconLarge),
                                    )
                                }
                            }
                        }
                        }
                        Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                        DetailTitleBlock(data)
                        // 方案 A 核心表格：只显已保存字段，没填不占行。
                        if (data.coreFields.isNotEmpty()) {
                            Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                            DetailFieldTable(data.coreFields)
                        }
                        if (data.moreFields.isNotEmpty()) {
                            Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
                            var moreExpanded by remember(data.id) {
                                mutableStateOf(false)
                            }
                            Row(
                                Modifier.fillMaxWidth()
                                    .height(WenwenTokens.Spacing.minTouchTarget)
                                    .clip(WenwenTokens.Radius.cardSmall)
                                    .background(colors.surface)
                                    .clickable(role = Role.Button) {
                                        moreExpanded = !moreExpanded
                                    }
                                    .padding(horizontal = WenwenTokens.Spacing.cardGap)
                                    .semantics {
                                        contentDescription =
                                            if (moreExpanded) "收起更多参数" else "展开更多参数"
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "更多参数",
                                    style = WenwenTokens.Typography.bodyLine,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    painter = painterResource(R.drawable.ic_chevron_right),
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(WenwenTokens.Size.iconMedium)
                                        .rotate(if (moreExpanded) 270f else 90f),
                                )
                            }
                            if (moreExpanded) {
                                Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                                DetailFieldTable(data.moreFields)
                            }
                        }
                        // 常搭为空整段不占位（方案 A），有已保存搭配才显。
                        if (data.combos.isNotEmpty()) {
                            Spacer(Modifier.height(WenwenTokens.Spacing.contentGap))
                            Text(
                                "常搭组合",
                                style = WenwenTokens.Typography.sectionTitle,
                                color = colors.textPrimary,
                            )
                            Spacer(Modifier.height(WenwenTokens.Spacing.tinyGap))
                            run {
                                Row(horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap)) {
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
                                                Modifier.fillMaxWidth().height(WenwenTokens.ItemDetail.comboCardHeight)
                                                    .clip(WenwenTokens.Radius.cardSmall)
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
                                            Spacer(Modifier.height(WenwenTokens.Spacing.tinyGap))
                                            Text(
                                                combo.label,
                                                style = WenwenTokens.Typography.captionCompact,
                                                color = colors.textPrimary,
                                            )
                                        }
                                    }
                                    if (data.combos.size == 1) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(WenwenTokens.Spacing.contentGap))
                        // 暂不参与推荐开关（Issue #342）：打开后今日推荐
                        // 与洗牌都不选它，衣橱里仍保留；切换即回写持久化。
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(WenwenTokens.Radius.cardSmall)
                                .background(colors.surface)
                                .toggleable(
                                    value = data.excludeFromRecommendation,
                                    role = Role.Switch,
                                ) {
                                    val on =
                                        controller.toggleExcludeFromRecommendation()
                                    version++
                                    onDataChanged(controller.data)
                                    statusText = if (on) {
                                        "已设为暂不参与推荐"
                                    } else {
                                        "已恢复参与推荐"
                                    }
                                }
                                .padding(horizontal = WenwenTokens.Spacing.cardGap, vertical = WenwenTokens.Spacing.looseGap)
                                .semantics {
                                    contentDescription = "暂不参与推荐"
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "暂不参与推荐",
                                    style = WenwenTokens.Typography.bodyLine,
                                    color = colors.textPrimary,
                                )
                                Text(
                                    "打开后今日推荐和洗牌都不会选它",
                                    style = WenwenTokens.Typography.captionDense,
                                    color = colors.textSecondary,
                                )
                            }
                            Box(
                                Modifier.size(width = WenwenTokens.ItemDetail.switchWidth, height = WenwenTokens.ItemDetail.switchHeight)
                                    .clip(WenwenTokens.Radius.capsule)
                                    .background(
                                        if (data.excludeFromRecommendation) {
                                            colors.accentCamel
                                        } else {
                                            colors.bottomBarBorder
                                        },
                                    )
                                    .padding(WenwenTokens.Spacing.miniGap),
                                contentAlignment = if (
                                    data.excludeFromRecommendation
                                ) {
                                    Alignment.CenterEnd
                                } else {
                                    Alignment.CenterStart
                                },
                            ) {
                                Box(
                                    Modifier.size(WenwenTokens.ItemDetail.switchThumbSize)
                                        .clip(WenwenTokens.Radius.capsule)
                                        .background(colors.pageBackground),
                                )
                            }
                        }
                        Spacer(Modifier.height(WenwenTokens.Spacing.contentGap))
                        PrimaryButton("用它搭一套") {
                            // 默认锁定本件：传本件 id 给宿主，
                            // 已删除不给 id、不假装跳转成功（P0-3）。
                            controller.outfitLockId()?.let(onUseInOutfit)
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
                style = WenwenTokens.Typography.captionDense,
                color = colors.onChipSelected,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(
                        bottom = navigationBarBottom +
                            if (pendingUndoPhoto != null) WenwenTokens.ItemDetail.statusBottomOffsetWithUndo else WenwenTokens.ItemDetail.statusBottomOffset,
                    )
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.chipSelected)
                    .padding(horizontal = WenwenTokens.Spacing.cardGap, vertical = WenwenTokens.Spacing.inlineGap)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (showMore) {
            Column(
                Modifier.align(Alignment.TopEnd)
                    .padding(top = WenwenTokens.ItemDetail.menuTopOffset, end = WenwenTokens.Spacing.pageMargin)
                    .clip(WenwenTokens.Radius.cardSmall)
                    .background(colors.settingsCardSurface)
                    .border(1.dp, colors.bottomBarBorder, WenwenTokens.Radius.cardSmall)
                    .padding(vertical = WenwenTokens.Spacing.inlineGap),
            ) {
                // 复制一件进草稿（Issue #339）：真实单品才显，
                // 已删除态不显；忙状态拦同一次连点建两份草稿，
                // 失败留在详情由宿主明示，原件不动。
                if (onClone != null && !deleted &&
                    initialState is ItemDetailUiState.Content
                ) {
                    Text(
                        "复制一件",
                        style = WenwenTokens.Typography.bodyLine,
                        color = colors.textPrimary,
                        modifier = Modifier.clickable(role = Role.Button) {
                            showMore = false
                            if (!actionBusy) {
                                actionBusy = true
                                scope.launch {
                                    onClone()
                                    actionBusy = false
                                }
                            }
                        }.padding(horizontal = WenwenTokens.Spacing.pageMargin, vertical = WenwenTokens.Spacing.cardGap)
                            .semantics { contentDescription = "复制一件" },
                    )
                }
                Text(
                    "删除单品",
                    style = WenwenTokens.Typography.bodyLine,
                    color = colors.textPrimary,
                    modifier = Modifier.clickable(role = Role.Button) {
                        // 先确认再删（信任批 P0-7），取消什么都不发生。
                        showMore = false
                        confirmDeleteItem = true
                    }.padding(horizontal = WenwenTokens.Spacing.pageMargin, vertical = WenwenTokens.Spacing.cardGap)
                        .semantics { contentDescription = "删除单品" },
                )
            }
        }
        // 照片删除撤销条（信任批 P0-7）：落库成功才出现，五秒窗口；
        // 撤销成功才收起，失败保留可重试，关闭只收入口不真删行。
        pendingUndoPhoto?.let { (photo, promotedCoverId) ->
            Row(
                Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = navigationBarBottom + WenwenTokens.ItemDetail.undoBarBottomOffset)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.chipSelected)
                    .padding(start = WenwenTokens.Spacing.cardGap, end = WenwenTokens.Spacing.inlineGap, top = WenwenTokens.Spacing.inlineGap, bottom = WenwenTokens.Spacing.inlineGap)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (photo.isCover) {
                        "封面已删，下一张已成为封面"
                    } else {
                        "已删一张照片"
                    },
                    style = WenwenTokens.Typography.captionDense,
                    color = colors.onChipSelected,
                    maxLines = 1,
                )
                Spacer(Modifier.width(WenwenTokens.Spacing.inlineGap))
                Text(
                    "撤销",
                    style = WenwenTokens.Typography.captionDense.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onChipSelected,
                    modifier = Modifier
                        .clip(WenwenTokens.Radius.capsule)
                        .clickable(role = Role.Button) {
                            val restore = onRestorePhoto
                            if (!actionBusy && restore != null) {
                                actionBusy = true
                                scope.launch {
                                    if (restore(photo, promotedCoverId)) {
                                        pendingUndoPhoto = null
                                    }
                                    actionBusy = false
                                }
                            }
                        }
                        .padding(horizontal = WenwenTokens.Spacing.looseGap, vertical = WenwenTokens.Spacing.inlineGap)
                        .semantics { contentDescription = "撤销删除照片" },
                )
                Text(
                    "关闭",
                    style = WenwenTokens.Typography.captionDense,
                    color = colors.onChipSelected,
                    modifier = Modifier
                        .clip(WenwenTokens.Radius.capsule)
                        .clickable(role = Role.Button) {
                            if (!actionBusy) pendingUndoPhoto = null
                        }
                        .padding(horizontal = WenwenTokens.Spacing.looseGap, vertical = WenwenTokens.Spacing.inlineGap)
                        .semantics { contentDescription = "关闭撤销提示" },
                )
            }
        }
        // 删单品确认（信任批 P0-7）：文案与编辑页一致，另明示试穿
        // 缓存标记撤销后不恢复；取消与系统返回都不删。
        if (confirmDeleteItem) {
            val itemName = (initialState as? ItemDetailUiState.Content)
                ?.data?.name ?: "这件单品"
            AlertDialog(
                onDismissRequest = { if (!actionBusy) confirmDeleteItem = false },
                title = { Text("删除「$itemName」？") },
                text = {
                    Text(
                        "删除后可撤销。已保存的搭配不会被删，收藏里会提示移除。" +
                            "试穿缓存标记会一并撤销，撤销删除不会恢复它。",
                    )
                },
                confirmButton = {
                    TextButton(
                        enabled = !actionBusy,
                        onClick = {
                            actionBusy = true
                            scope.launch {
                                if (onDeleted()) {
                                    deleted = true
                                    pendingUndoPhoto = null
                                }
                                confirmDeleteItem = false
                                actionBusy = false
                            }
                        },
                    ) { Text("删除") }
                },
                dismissButton = {
                    TextButton(
                        enabled = !actionBusy,
                        onClick = { confirmDeleteItem = false },
                    ) { Text("取消") }
                },
            )
        }
        // 删照片确认（信任批 P0-7）：说明删的是哪张、封面递补与可撤销；
        // 取消什么都不发生，落库成功才显撤销条。
        confirmRemovePhoto?.let { photo ->
            val label = photo.caption?.takeIf { it.isNotBlank() }
                ?.let { "「$it」" } ?: "这张照片"
            AlertDialog(
                onDismissRequest = {
                    if (!actionBusy) confirmRemovePhoto = null
                },
                title = { Text("删除$label？") },
                text = {
                    Text(
                        if (photo.isCover) {
                            "这是封面，删后下一张会自动成为封面。" +
                                "删除后五秒内可撤销。"
                        } else {
                            "删除后五秒内可撤销。"
                        },
                    )
                },
                confirmButton = {
                    TextButton(
                        enabled = !actionBusy,
                        onClick = {
                            val remove = onRemovePhoto
                            if (remove == null) {
                                confirmRemovePhoto = null
                            } else {
                                actionBusy = true
                                scope.launch {
                                    val result = remove(photo)
                                    if (result != null) {
                                        pendingUndoPhoto =
                                            photo to result.promotedCoverId
                                    }
                                    confirmRemovePhoto = null
                                    actionBusy = false
                                }
                            }
                        },
                    ) { Text("删除") }
                },
                dismissButton = {
                    TextButton(
                        enabled = !actionBusy,
                        onClick = { confirmRemovePhoto = null },
                    ) { Text("取消") }
                },
            )
        }
    }
}


/** 方案 A 字段表格：左列字段名、右列已保存值，行间细线，圆角裁切。 */
@Composable
private fun DetailFieldTable(fields: List<DetailField>) {
    val colors = LocalWenwenColors.current
    Column(
        Modifier.fillMaxWidth()
            .clip(WenwenTokens.ItemDetail.fieldTableShape)
            .border(1.dp, colors.bottomBarBorder, WenwenTokens.ItemDetail.fieldTableShape),
    ) {
        fields.forEachIndexed { index, field ->
            if (index > 0) {
                Box(
                    Modifier.fillMaxWidth().height(1.dp)
                        .background(colors.bottomBarBorder),
                )
            }
            Row(Modifier.fillMaxWidth()) {
                Text(
                    field.label,
                    style = WenwenTokens.Typography.captionRelaxed,
                    color = colors.textSecondary,
                    modifier = Modifier.width(WenwenTokens.ItemDetail.fieldLabelWidth)
                        .background(colors.surface)
                        .padding(horizontal = WenwenTokens.Spacing.cardGap, vertical = WenwenTokens.Spacing.looseGap),
                )
                Text(
                    field.value,
                    style = WenwenTokens.Typography.bodyLine.copy(fontWeight = FontWeight.SemiBold).scaledContent(LocalContentFontScale.current),
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                        .padding(horizontal = WenwenTokens.Spacing.cardGap, vertical = WenwenTokens.ItemDetail.fieldValueVerticalPadding),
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
                modifier = Modifier.size(WenwenTokens.ItemDetail.comboPlaceholderIconSize),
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
            modifier = Modifier.size(WenwenTokens.ItemDetail.moreIconSize),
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
            style = WenwenTokens.Typography.bodyLine.copy(fontWeight = FontWeight.SemiBold),
            color = colors.onPrimaryButton,
        )
        Spacer(Modifier.width(WenwenTokens.Spacing.looseGap))
        Icon(
            painter = painterResource(R.drawable.ic_arrow_right),
            contentDescription = null,
            tint = colors.onPrimaryButton,
            modifier = Modifier.size(WenwenTokens.Size.iconMedium),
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
            modifier = Modifier.size(WenwenTokens.Size.iconMedium),
        )
        Spacer(Modifier.width(WenwenTokens.Spacing.inlineGap))
        Text(
            label,
            style = WenwenTokens.Typography.captionCompact,
            color = colors.textPrimary,
        )
    }
}

@Composable
private fun MessageCard(message: String) {
    val colors = LocalWenwenColors.current
    Box(
        Modifier.fillMaxWidth().clip(WenwenTokens.Radius.cardLarge)
            .background(colors.surface).padding(horizontal = WenwenTokens.Spacing.pageMargin, vertical = WenwenTokens.ItemDetail.messageCardVerticalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            message,
            style = WenwenTokens.Typography.bodyRelaxed,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
        )
    }
}

/** 详情标题块：单图与多图共用，版式数值与改前一致。 */
@Composable
private fun DetailTitleBlock(data: ItemDetailData) {
    val colors = LocalWenwenColors.current
    Text(
        data.name,
        style = WenwenTokens.Typography.detailTitle.scaledContent(LocalContentFontScale.current),
        color = colors.textPrimary,
        modifier = Modifier.semantics { heading() },
    )
    Text(
        data.meta,
        style = WenwenTokens.Typography.captionRelaxed
            .scaledContent(LocalContentFontScale.current),
        color = colors.textSecondary,
    )
}

/**
 * 多图轮播（Issue #270）：大图卡高 282dp 与单图一致，左右滑看角度图；
 * 页码点加当前/总数、caption 左下胶囊无则不占位；卡下缩略图条
 * 56dp 方图 8dp 间距，封面蜜桃粉描边加「封面」标，当前页驼色外描边，
 * 点缩略图跳转，长按菜单设封面/删除。减少动效时跳转直接切换。
 * 横滑只在大图卡内消费，系统边缘返回照常（真机待验）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DetailMultiPhoto(
    data: ItemDetailData,
    /** 共享转场容器组 modifier（Issue #390），页面顶层建好传入。 */
    sharedBoundsModifier: Modifier = Modifier,
    sharedTransition: WenwenSharedTransition? = null,
    sharedItemId: String? = null,
    photoFileFor: (String) -> File?,
    isDemo: Boolean,
    reduceMotion: Boolean,
    onSetCoverPhoto: ((ItemPhoto) -> Unit)?,
    onRemovePhoto: ((ItemPhoto) -> Unit)?,
    onToggleLiked: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    val photos = data.photos
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(
        initialPage = photos.indexOfFirst { it.isCover }.coerceAtLeast(0),
        pageCount = { photos.size },
    )
    val coverIndex = photos.indexOfFirst { it.isCover }.coerceAtLeast(0)
    val currentIndex = pagerState.currentPage.coerceIn(0, photos.lastIndex)
    val current = photos[currentIndex]
    fun goTo(index: Int) {
        val target = index.coerceIn(0, photos.lastIndex)
        scope.launch {
            if (reduceMotion) {
                pagerState.scrollToPage(target)
            } else {
                pagerState.animateScrollToPage(target)
            }
        }
    }
    // 共享转场（Issue #390）：轮播容器挂 sharedBounds，封面页
    // 图片挂 sharedElement；徽标、喜欢按钮、页码行留在共享
    // 子树外。滑到非封面页后图片组停挂，返回降级淡入。
    Box(
        Modifier.fillMaxWidth().height(WenwenTokens.ItemDetail.heroHeight)
            .semantics {
                contentDescription = "照片轮播，第 ${currentIndex + 1} 张，共 ${photos.size} 张" +
                    (current.caption?.takeIf { it.isNotBlank() }?.let { "，$it" } ?: "") +
                    if (current.isCover) "，封面" else ""
                customActions = buildList {
                    if (currentIndex > 0) {
                        add(CustomAccessibilityAction("上一张") { goTo(currentIndex - 1); true })
                    }
                    if (currentIndex < photos.lastIndex) {
                        add(CustomAccessibilityAction("下一张") { goTo(currentIndex + 1); true })
                    }
                    if (onSetCoverPhoto != null && !current.isCover) {
                        add(
                            CustomAccessibilityAction("设为封面") {
                                onSetCoverPhoto(current); true
                            },
                        )
                    }
                }
            },
    ) {
        Box(
            Modifier.fillMaxSize()
                .then(sharedBoundsModifier)
                .clip(WenwenTokens.Radius.cardLarge)
                .background(colors.productCardBackground),
        ) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            val photo = photos[page]
            val mainBitmap = rememberItemPhoto(
                photo.photoHash, photoFileFor, PhotoVariant.Main1600,
            )
            // 封面页 MAIN 未命中先用列表档缓存图接共享转场，
            // 与单图同口径（Issue #390）；非封面页不额外解码。
            val listBitmap = if (page == coverIndex) {
                rememberItemPhoto(photo.photoHash, photoFileFor)
            } else {
                null
            }
            val bitmap = mainBitmap ?: listBitmap
            val sharedImageModifier = rememberSharedItemImageModifier(
                sharedTransition, sharedItemId,
                enabled = page == coverIndex && currentIndex == coverIndex,
            )
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().then(sharedImageModifier),
                    )
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            painter = painterResource(R.drawable.ic_dress),
                            contentDescription = null,
                            tint = colors.accentCamel,
                            modifier = Modifier.size(WenwenTokens.Size.missingPhotoIconSize),
                        )
                        Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                        Text(
                            "这张照片暂不可用，长按下方缩略图可删",
                            style = WenwenTokens.Typography.caption,
                            color = colors.textSecondary,
                        )
                    }
                }
            }
        }
        }
        if (isDemo) {
            DemoBadge(
                Modifier.align(Alignment.TopStart).padding(start = WenwenTokens.Spacing.cardGap, top = WenwenTokens.Spacing.cardGap),
            )
        }
        Box(
            Modifier.align(Alignment.TopEnd).padding(WenwenTokens.Spacing.compactGap)
                .size(WenwenTokens.Spacing.minTouchTarget)
                .toggleable(value = data.liked, role = Role.Switch) { onToggleLiked() }
                .semantics {
                    contentDescription = if (data.liked) "已喜欢" else "喜欢"
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(WenwenTokens.ItemDetail.likeButtonSize).clip(WenwenTokens.Radius.capsule)
                    .background(colors.pageBackground.copy(alpha = WenwenTokens.Alpha.likeButtonBackground)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(
                        if (data.liked) R.drawable.ic_like_filled else R.drawable.ic_like,
                    ),
                    contentDescription = null,
                    tint = colors.accentPink,
                    modifier = Modifier.size(WenwenTokens.Size.iconLarge),
                )
            }
        }
        // 底部一行：caption 左、页码点中、当前/总数右，互不挤压。
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .padding(horizontal = WenwenTokens.Spacing.cardGap, vertical = WenwenTokens.Spacing.looseGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val caption = current.caption?.takeIf { it.isNotBlank() }
            if (caption != null) {
                Text(
                    caption,
                    style = WenwenTokens.Typography.imageBadgeLine,
                    color = colors.onImageBadge,
                    maxLines = 1,
                    modifier = Modifier.clip(WenwenTokens.Radius.capsule)
                        .background(colors.imageBadgeBackground)
                        .padding(horizontal = WenwenTokens.Spacing.looseGap, vertical = WenwenTokens.Spacing.tinyGap),
                )
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.inlineGap)) {
                photos.forEachIndexed { index, _ ->
                    Box(
                        Modifier.size(if (index == currentIndex) WenwenTokens.ItemDetail.pagerDotActiveSize else WenwenTokens.ItemDetail.pagerDotInactiveSize)
                            .clip(WenwenTokens.Radius.capsule)
                            .background(
                                if (index == currentIndex) {
                                    colors.accentPink
                                } else {
                                    colors.onImageBadge.copy(alpha = WenwenTokens.Alpha.pagerDotInactive)
                                },
                            ),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                "${currentIndex + 1}/${photos.size}",
                style = WenwenTokens.Typography.pagerLine,
                color = colors.onImageBadge,
                modifier = Modifier.clip(WenwenTokens.Radius.capsule)
                    .background(colors.imageBadgeBackground)
                    .padding(horizontal = WenwenTokens.Spacing.looseGap, vertical = WenwenTokens.Spacing.tinyGap)
                    .semantics {
                        contentDescription = "第 ${currentIndex + 1} 张，共 ${photos.size} 张"
                    },
            )
        }
    }
    Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap)) {
        itemsIndexed(
            photos,
            key = { _, photo -> "photo:${photo.id}" },
            contentType = { _, _ -> WenwenLazyContentType.PHOTO_CELL },
        ) { index, photo ->
            var menuOpen by remember(photo.id) { mutableStateOf(false) }
            val isCurrent = index == currentIndex
            Box(
                Modifier.size(WenwenTokens.ItemDetail.thumbOuterSize)
                    .clip(WenwenTokens.Radius.cardSmall)
                    .border(
                        width = WenwenTokens.ItemDetail.thumbBorderWidth,
                        color = if (isCurrent) {
                            colors.accentCamel
                        } else {
                            colors.pageBackground
                        },
                        shape = WenwenTokens.Radius.cardSmall,
                    )
                    .combinedClickable(
                        onClick = { goTo(index) },
                        onLongClick = {
                            if (onSetCoverPhoto != null || onRemovePhoto != null) {
                                menuOpen = true
                            }
                        },
                    )
                    .semantics {
                        role = Role.Button
                        selected = isCurrent
                        contentDescription = "第 ${index + 1} 张照片" +
                            (photo.caption?.takeIf { it.isNotBlank() }
                                ?.let { "，$it" } ?: "") +
                            (if (photo.isCover) "，封面" else "") +
                            (if (isCurrent) "，当前显示" else "") +
                            "，点开查看，长按设封面或删除"
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(WenwenTokens.ItemDetail.thumbInnerSize).clip(WenwenTokens.Radius.smallSurface)
                        .background(colors.productCardBackground)
                        .border(
                            width = WenwenTokens.ItemDetail.thumbBorderWidth,
                            color = if (photo.isCover) {
                                colors.accentPink
                            } else {
                                colors.productCardBackground
                            },
                            shape = WenwenTokens.Radius.smallSurface,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    val thumb = rememberItemPhoto(
                        photo.photoHash, photoFileFor, PhotoVariant.Thumbnail200,
                    )
                    if (thumb != null) {
                        Image(
                            bitmap = thumb,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_dress),
                            contentDescription = null,
                            tint = colors.accentCamel,
                            modifier = Modifier.size(WenwenTokens.Size.iconGrid),
                        )
                    }
                    if (photo.isCover) {
                        Text(
                            "封面",
                            style = WenwenTokens.Typography.coverBadgeLabel,
                            color = colors.onImageBadge,
                            modifier = Modifier.align(Alignment.TopStart)
                                .padding(WenwenTokens.Spacing.tinyGap)
                                .clip(WenwenTokens.Radius.capsule)
                                .background(colors.imageBadgeBackground)
                                .padding(horizontal = WenwenTokens.Spacing.inlineGap, vertical = WenwenTokens.Spacing.microGap),
                        )
                    }
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                ) {
                    if (onSetCoverPhoto != null) {
                        DropdownMenuItem(
                            text = { Text(if (photo.isCover) "已是封面" else "设为封面") },
                            enabled = !photo.isCover,
                            onClick = {
                                menuOpen = false
                                onSetCoverPhoto(photo)
                            },
                        )
                    }
                    if (onRemovePhoto != null) {
                        DropdownMenuItem(
                            text = { Text("删除这张") },
                            onClick = {
                                menuOpen = false
                                onRemovePhoto(photo)
                            },
                        )
                    }
                }
            }
        }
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
