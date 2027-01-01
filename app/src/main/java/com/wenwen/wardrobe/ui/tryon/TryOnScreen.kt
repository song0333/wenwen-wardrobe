package com.wenwen.wardrobe.ui.tryon

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.data.tryon.TryOnCompletionLogic
import com.wenwen.wardrobe.data.tryon.TryOnConfigImport
import com.wenwen.wardrobe.data.tryon.TryOnPagePhase
import com.wenwen.wardrobe.data.tryon.TryOnPageState
import com.wenwen.wardrobe.data.tryon.TryOnPhotoPreparer
import com.wenwen.wardrobe.data.tryon.TryOnPhotoMarkers
import com.wenwen.wardrobe.data.tryon.TryOnPhotoSelection
import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.data.tryon.TryOnRemoteState
import com.wenwen.wardrobe.data.tryon.TryOnSemiAuto
import com.wenwen.wardrobe.domain.tryon.TryOnFailureReason
import com.wenwen.wardrobe.domain.tryon.TryOnGenerationRequest
import com.wenwen.wardrobe.domain.tryon.TryOnGenerationResult
import com.wenwen.wardrobe.domain.tryon.UnavailableTryOnRepository
import com.wenwen.wardrobe.ui.components.PhotoVariant
import com.wenwen.wardrobe.ui.components.WenwenEmptyState
import com.wenwen.wardrobe.ui.components.rememberAsyncPhotoByFile
import com.wenwen.wardrobe.ui.components.rememberItemPhoto
import com.wenwen.wardrobe.ui.match.MatchSlot
import com.wenwen.wardrobe.ui.match.MatchSwapOutcome
import com.wenwen.wardrobe.ui.match.matchVisibleSlots
import com.wenwen.wardrobe.ui.notice.FallbackTopNoticeHost
import com.wenwen.wardrobe.ui.notice.LocalTopNotice
import com.wenwen.wardrobe.ui.notice.TopNoticeController
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalContentFontScale
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.LocalWenwenDarkTheme
import com.wenwen.wardrobe.ui.theme.scaledContent
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.today.TodayItem
import com.wenwen.wardrobe.ui.today.TodayOutfit
import com.wenwen.wardrobe.ui.today.demoTodayOutfits
import com.wenwen.wardrobe.ui.today.drawGarment
import com.wenwen.wardrobe.ui.today.garmentColor
import com.wenwen.wardrobe.ui.components.WenwenSecondaryHeader
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * 04 试穿页（Issue #525 单线）：搭配确认（人物照大图+单品条）
 * →生成中（单一动态状态区真实状态）→上身大图+底部单品条，
 * 无分段切换、无分解页。无底部导航。
 * 点生成立即乐观反馈正在发送，完成落库后直接显示上身大图；
 * 状态文案不暴露后端，手动发送收进菜单与失败次动作。
 * 演示数据带演示标签。
 */
@Composable
fun TryOnScreen(
    onBack: () -> Unit,
    onNavigate: (WenwenRoute) -> Unit,
    /** 就穿这套进 21 定版，带当前套（换套后是当前套，不是初始套）。 */
    onFinalize: (TodayOutfit) -> Unit = { onNavigate(WenwenRoute.Finalize) },
    modifier: Modifier = Modifier,
    // 生产默认空状态、非演示（Issue #170）：宿主必须显式传真实搭配，
    // 演示只在 Preview、截图测试或显式 isDemo=true 时出现。
    initialState: TryOnUiState = TryOnUiState.Empty,
    isDemo: Boolean = false,
    /**
     * 自动试穿生成接口。生产默认未接通实现，立即诚实失败；
     * 重试重新调用本接口，不延迟假成功。手动队列是当前真实路径。
     */
    onGenerateTryOn: suspend (TryOnGenerationRequest) -> TryOnGenerationResult =
        UnavailableTryOnRepository::generate,
    /**
     * 手动试穿队列（Issue #134）。宿主注入真控制器；Preview 和截图测试
     * 不注入，菜单不显示队列两项，页面几何和基准图不变。
     */
    manualQueue: TryOnManualQueueController? = null,
    /**
     * 半自动队列（Issue #264/#265）。宿主注入真控制器；未配置队列地址和
     * 令牌时入口明示未配置并退手动转发。Preview 和截图测试不注入。
     */
    semiAuto: TryOnSemiAutoController? = null,
    /** 真实单品照片解析（Issue #233），宿主按 LIST 档给。 */
    photoFileFor: (String) -> File? = { null },
    /**
     * 单品照片组（Issue #272）：试穿选图封面加细节图，宿主接照片仓库；
     * 不注入时只带封面，Preview 与截图测试几何不变。
     */
    itemPhotosFor: suspend (String) -> List<ItemPhoto> = { emptyList() },
    /** 已保存试穿照片解析，宿主按 MAIN 档给。 */
    tryOnPhotoFileFor: (String) -> File? = photoFileFor,
    /** 收藏/喜欢落库（Issue #233）：成功返回 null，失败返回提示且不翻状态。 */
    onToggleFavorite: suspend (TodayOutfit, Boolean) -> String? = { _, _ ->
        "本地库还没接好，这套还没存上，可以再试一次。"
    },
    // 爱心已按 Issue #420 片 2 减法移除，参数保留兼容宿主接线，
    // 喜欢在今日与洗牌页操作，本页不再展示。
    @Suppress("UNUSED_PARAMETER")
    onToggleLike: suspend (TodayOutfit, Boolean) -> String? = { _, _ ->
        "本地库还没接好，这套还没存上，可以再试一次。"
    },
    /** 自动生成真接通才给重试（Issue #233）；未接通只给发给 Marley 主入口。 */
    generationAvailable: Boolean = false,
    /**
     * 仅预览与截图摆拍用的状态注入（Issue #438 五态基准）：
     * 生产宿主不传，真实状态只认半自动控制器记录。
     */
    previewPageState: TryOnPageState? = null,
    previewOptimistic: TryOnOptimisticState? = null,
    /**
     * 单套换一套（Issue #669）：宿主按锁定件不动、其他槽换新
     * 生成下一套并替换当前套；无备选返回明示原因。不传时
     * 保持旧多套 advance 与单套禁用几何（Preview/截图不变）。
     */
    onSwapOutfit: (() -> MatchSwapOutcome)? = null,
    /**
     * 换衣页候选池（Issue #684）：宿主按现有数据通路给
     * （Room 未删单品或演示池），空值表示衣橱还在读；
     * 本页只按部位与连衣裙互斥过滤，不新建数据层。
     */
    slotCandidates: (MatchSlot) -> List<TodayItem>? = { emptyList() },
    /** 入口亲手留空槽（Issue #669/#684），换一套不回填。 */
    initialExplicitEmptySlots: Set<MatchSlot> = emptySet(),
    /**
     * 槽位编辑同步宿主（Issue #684）：当前组合与亲手留空槽，
     * 供换一套与定版认当前组合；不回写搭配页选择。
     */
    onSlotOutfitChanged: (TodayOutfit, Set<MatchSlot>) -> Unit =
        { _, _ -> },
) {
    val colors = LocalWenwenColors.current
    val context = LocalContext.current
    val queueScope = rememberCoroutineScope()
    // 队列状态迁 ViewModel（Issue #346）：按拆分前 remember key 分两槽
    // 独立重置，IO 编排与协程作用域仍在本组合函数，行为零变化。
    val manualQueueVm = remember(manualQueue) { TryOnManualQueueViewModel() }
    val semiAutoVm = remember(semiAuto) { TryOnSemiAutoViewModel() }
    var currentOutfit by remember { mutableStateOf<TodayOutfit?>(null) }
    // 四槽状态归本页会话持有（Issue #684）：内容层按入口套
    // 初始化与换套重置，叉不穿/换衣/加回/撤销都在这里改，
    // 当前组合同步宿主供换一套与定版。
    var slotState by remember { mutableStateOf<TryOnSlotState?>(null) }
    var pickerSlot by remember { mutableStateOf<MatchSlot?>(null) }
    // 生成中蒙版态（Issue #654）：内容层上报，顶栏菜单同步
    // 隐藏，忙碌时除返回与取消外无可点入口，槽位全锁。
    var contentBusy by remember { mutableStateOf(false) }
    // 不穿撤销走顶部 Overlay 带动作提示（Issue #547/#684）：
    // 宿主注入统一通道优先，无宿主（预览/单测）自带兜底宿主，
    // 不做底部浮条与仓库通知规范冲突。
    val providedNotice = LocalTopNotice.current
    val fallbackNotice = remember { TopNoticeController() }
    val noticeController = providedNotice ?: fallbackNotice
    fun applySlotState(next: TryOnSlotState) {
        slotState = next
        currentOutfit = next.outfit()
        onSlotOutfitChanged(next.outfit(), next.explicitEmptySlots)
    }
    fun removeSlot(slot: MatchSlot) {
        val current = slotState ?: return
        val removedItem = current.slots[slot] ?: return
        if (contentBusy) return
        applySlotState(current.remove(slot))
        noticeController.show(
            text = "已不穿${slot.label}",
            actionLabel = "撤销",
            actionContentDescription = "撤销不穿${slot.label}",
            onAction = {
                // 生成中不改槽位；撤销只认同一基准套且该槽
                // 仍空着，后续加回或换套后旧撤销失效，
                // 不覆盖后续选择（终审 P2）。
                val now = slotState
                if (!contentBusy && now != null &&
                    now.base.id == current.base.id &&
                    now.slots[slot] == null
                ) {
                    now.replace(slot, removedItem)
                        ?.let { applySlotState(it) }
                }
            },
        )
    }
    LaunchedEffect(manualQueue) {
        if (manualQueue != null) {
            manualQueueVm.queueRequests = withContext(Dispatchers.IO) { manualQueue.requests() }
        }
    }
    fun reloadQueue() {
        val queue = manualQueue ?: return
        queueScope.launch {
            manualQueueVm.queueRequests = withContext(Dispatchers.IO) { queue.requests() }
        }
    }
    // 发送中换套清乐观态（Issue #438），转移逻辑在 ViewModel。
    LaunchedEffect(currentOutfit?.id) {
        semiAutoVm.onCurrentOutfitChanged(currentOutfit?.id)
    }
    LaunchedEffect(semiAuto) {
        if (semiAuto != null) {
            semiAutoVm.semiRecords = withContext(Dispatchers.IO) { semiAuto.records() }
            semiAutoVm.hasPersonPhoto = withContext(Dispatchers.IO) {
                semiAuto.hasPersonPhoto()
            }
            // 到期前 7 天提醒（Issue #402）：只提示不阻断使用。
            val freshness = withContext(Dispatchers.IO) {
                semiAuto.configFreshness(System.currentTimeMillis())
            }
            if (freshness == TryOnConfigImport.ConfigFreshness.EXPIRING_SOON &&
                manualQueueVm.queueNotice == null
            ) {
                manualQueueVm.queueNotice = "试穿配置将在 7 天内过期，请尽快到试穿设置" +
                    "导入新配置文件。提醒期间仍可正常使用。"
            }
        }
    }
    LaunchedEffect(semiAuto, semiAutoVm.semiRecords, manualQueueVm.queueRequests, currentOutfit?.id) {
        val semi = semiAuto
        val outfitId = currentOutfit?.id
        semiAutoVm.pageState = if (semi != null && outfitId != null) {
            withContext(Dispatchers.IO) {
                semi.pageStateForOutfit(outfitId, System.currentTimeMillis())
            }
        } else {
            null
        }
    }
    // 乐观态交接与临时提示覆盖（Issue #438），转移逻辑在 ViewModel，
    // effect key 与顺序同拆分前。
    LaunchedEffect(
        semiAutoVm.pageState?.phase,
        semiAutoVm.pageState?.record?.state,
        semiAutoVm.pageState?.record?.cancelUnconfirmed,
    ) {
        semiAutoVm.onPageStateHandover(currentOutfit?.id)
    }
    LaunchedEffect(semiAutoVm.pageState?.phase) {
        if (semiAutoVm.onPhaseChanged(semiAutoVm.pageState?.phase)) {
            manualQueueVm.queueNotice = null
        }
    }
    // 结果可见埋点（Issue #445）：DONE 且结果图已落本机、页面正在
    // 展示时记一次，进程内去重，重复组合不重复记。
    val visibleRecordedIds = remember { mutableSetOf<String>() }
    LaunchedEffect(
        semiAutoVm.pageState?.record?.id,
        semiAutoVm.pageState?.record?.state,
    ) {
        val semi = semiAuto ?: return@LaunchedEffect
        val record = semiAutoVm.pageState?.record
            ?: return@LaunchedEffect
        if (record.state == TryOnRemoteState.DONE &&
            record.id !in visibleRecordedIds &&
            withContext(Dispatchers.IO) { semi.hasLocalResult(record.id) }
        ) {
            visibleRecordedIds.add(record.id)
            semi.recordVisible(record)
        }
    }
    fun reloadSemi() {
        val semi = semiAuto ?: return
        queueScope.launch {
            semiAutoVm.semiRecords = withContext(Dispatchers.IO) { semi.records() }
            reloadQueue()
        }
    }
    suspend fun refreshSemiNow(manual: Boolean) {
        val semi = semiAuto ?: return
        run {
            val outcomes = withContext(Dispatchers.IO) {
                semi.refreshAll(System.currentTimeMillis(), manual = manual)
            }
            // 结果原文只进诊断（Issue #438）：状态区表达状态本身，
            // 这里只留状态区说不了的临时提示，如图未挂上搭配。
            manualQueueVm.queueNotice = when {
                outcomes.any { "没挂到" in it.message } ->
                    "试穿图好了，还没挂到这套搭配上。"
                manual && outcomes.isEmpty() -> "现在没有正在生成的试穿。"
                manual -> outcomes.filterIsInstance<
                    TryOnSemiAutoController.Outcome.Failed>()
                    .lastOrNull()?.let {
                        com.wenwen.wardrobe.data.tryon.TryOnPageStates
                            .humanFailureReason(it.message)
                    }
                else -> manualQueueVm.queueNotice
            }
            reloadSemi()
        }
    }
    fun refreshSemi(manual: Boolean) {
        queueScope.launch { refreshSemiNow(manual) }
    }
    // 前台轮询（Issue #265）：本页可见且有待处理请求时查状态，20 秒起
    // 退避（没变化/失败逐步拉长到 5 分钟，状态变化清零），离开页面
    // 组合取消即停；无待处理零请求。手动刷新不受间隔限制并清退避。
    LaunchedEffect(semiAuto, semiAutoVm.hasActiveSemi) {
        if (semiAuto == null || !semiAutoVm.hasActiveSemi) return@LaunchedEffect
        while (true) {
            delay(semiAuto.nextPollDelayMillis())
            // 等这一轮刷新真正完成再排下一轮，不积压刷新任务，
            // 退避按整轮结果更新。
            refreshSemiNow(manual = false)
        }
    }
    /** 发送中取消落盘后的墓碑取消（Issue #438）。 */
    suspend fun cancelRecordAfterSend(
        semi: TryOnSemiAutoController,
        recordId: String,
        outfitId: String,
    ) {
        val outcome = withContext(Dispatchers.IO) {
            val result = semi.cancel(recordId, System.currentTimeMillis())
            // 取消成功才清落盘意图；失败保留，刷新路径再执行，
            // 不误杀之后的新单靠过期与新发送清除兜底。
            if (result !is TryOnSemiAutoController.Outcome.Failed) {
                semi.clearCancelIntent(outfitId, System.currentTimeMillis())
            }
            result
        }
        if (outcome is TryOnSemiAutoController.Outcome.Failed) {
            semiAutoVm.optimistic = null
            semiAutoVm.clearCancelRequestFor(outfitId)
            manualQueueVm.queueNotice = com.wenwen.wardrobe.data.tryon.TryOnPageStates
                .humanFailureReason(outcome.message)
        } else {
            manualQueueVm.queueNotice = null
        }
    }
    fun startSemiUpload() {
        val semi = semiAuto ?: return
        val queue = manualQueue
        val outfit = currentOutfit
        if (queue == null || outfit == null) {
            semiAutoVm.optimistic = null
            manualQueueVm.queueNotice = "先选一套搭配，再生成试穿图。"
            return
        }
        // 生成只带四槽穿着件（Issue #684）：空槽不送该件，
        // 不穿部位随请求进提示词；发送途中改槽不串本单快照。
        val wornItems = slotState?.wornItems ?: outfit.items
        val omittedLabels = slotState?.omittedLabels ?: emptyList()
        if (wornItems.isEmpty()) {
            semiAutoVm.optimistic = null
            manualQueueVm.queueNotice = "先加一件衣服，再开始试穿。"
            return
        }
        // 同意/人物照续发路径也立即给发送反馈（Issue #438）。
        semiAutoVm.beginSendingIfIdle(outfit.id)
        val expectedPhotoEpoch = semi.photoEpoch()
        queueScope.launch {
            // 同套幂等（Issue #420 片 1）：已有活动请求时只展示
            // 该单状态，不建新单；还没发出去的待发送单复用原请求
            // 重试，沿用原尝试号。控制器上传层还有同一道拦截，
            // 连点竞态也建不出第二单。
            val active = withContext(Dispatchers.IO) {
                semi.activeRecordForOutfit(outfit.id)
            }
            if (active != null &&
                active.state != TryOnRemoteState.LOCAL_PENDING
            ) {
                if (semiAutoVm.cancelRequestedOutfitId == outfit.id) {
                    cancelRecordAfterSend(semi, active.id, outfit.id)
                } else {
                    manualQueueVm.queueNotice = "这套已经在生成了，没有重复发送。"
                }
                reloadSemi()
                return@launch
            }
            val reuseRequest = if (
                active?.state == TryOnRemoteState.LOCAL_PENDING
            ) {
                withContext(Dispatchers.IO) {
                    queue.requests().firstOrNull { it.id == active.id }
                }
            } else {
                null
            }
            if (active?.state == TryOnRemoteState.LOCAL_PENDING &&
                reuseRequest == null
            ) {
                if (semiAutoVm.cancelRequestedOutfitId == outfit.id) {
                    cancelRecordAfterSend(semi, active.id, outfit.id)
                } else {
                    semiAutoVm.optimistic = null
                    manualQueueVm.queueNotice = "这次还没发出去，先刷新看状态，" +
                        "或取消它再重新发。"
                }
                reloadSemi()
                return@launch
            }
            // 试穿选图（Issue #272）：封面必带，细节/上身图补位，
            // 单品图至多 MAX_PHOTOS-1 张，截断在结果提示里明示。
            val selection = withContext(Dispatchers.IO) {
                TryOnPhotoSelection.select(
                    items = wornItems.map { item ->
                        TryOnPhotoSelection.ItemInput(
                            itemId = item.id,
                            itemName = item.name,
                            coverHash = item.photoHash,
                            photos = runCatching { itemPhotosFor(item.id) }
                                .getOrDefault(emptyList()),
                        )
                    },
                    maxItemPhotos = TryOnSemiAuto.MAX_PHOTOS - 1,
                )
            }
            // 选图与文件成对保留，标记槽位（单品+封面/角度）与照片一一对应。
            val itemPairs = selection.picks.mapNotNull { pick ->
                photoFileFor(pick.photoHash)?.takeIf { it.isFile }?.let { pick to it }
            }
            if (itemPairs.isEmpty()) {
                semiAutoVm.optimistic = null
                semiAutoVm.clearCancelRequestFor(outfit.id)
                semi.clearCancelIntent(outfit.id, System.currentTimeMillis())
                manualQueueVm.queueNotice = "这套还没有真实单品照片，" +
                    "先录入真实照片，或手动发送。"
                return@launch
            }
            val outcome = withContext(Dispatchers.IO) {
                val request = reuseRequest ?: queue.createRequest(
                    outfitId = outfit.id,
                    itemNames = wornItems.map { it.name },
                    nowMillis = System.currentTimeMillis(),
                    itemIds = wornItems.map { it.id },
                    omittedSlotLabels = omittedLabels,
                )
                val person = if (semi.hasPersonPhoto()) {
                    semi.personPhotoFile().readBytes()
                } else {
                    null
                }
                // label 与照片成对透传（Issue #436）：封面/细节/上身图
                // 语义不丢不串，口径与手动转发文本「单品名·label」一致。
                val prepared = itemPairs.mapNotNull { (pick, file) ->
                    TryOnPhotoPreparer.prepareFile(file)?.let { bytes ->
                        Triple(
                            bytes,
                            TryOnPhotoMarkers.itemSourceKey(pick.itemId, pick.isCover),
                            "${pick.itemName}·${pick.label}",
                        )
                    }
                }
                semi.upload(
                    request = request,
                    personJpeg = person,
                    itemJpegs = prepared.map { it.first },
                    nowMillis = System.currentTimeMillis(),
                    itemSourceKeys = prepared.map { it.second },
                    expectedPhotoEpoch = expectedPhotoEpoch,
                    itemLabels = prepared.map { it.third },
                    clearCancelIntentBeforeSeq = semiAutoVm.sendSeq,
                )
            }
            val dropped = selection.droppedDetailCount + selection.droppedCoverCount
            val dropNote = if (dropped > 0) {
                "有几张角度图没带上，封面图都带了。"
            } else {
                null
            }
            if (semiAutoVm.cancelRequestedOutfitId == outfit.id) {
                // 发送中取消（Issue #438）：记录已落盘就走墓碑取消，
                // 没落盘才回可重试态，不假装没发过。
                val recordId = outcome.record?.id ?: withContext(Dispatchers.IO) {
                    semi.activeRecordForOutfit(outfit.id)?.id
                }
                if (recordId != null) {
                    cancelRecordAfterSend(semi, recordId, outfit.id)
                } else {
                    semiAutoVm.optimistic = null
                    semiAutoVm.clearCancelRequestFor(outfit.id)
                    withContext(Dispatchers.IO) {
                        semi.clearCancelIntent(
                            outfit.id, System.currentTimeMillis(),
                        )
                    }
                    manualQueueVm.queueNotice = "已取消发送，照片没有发出去。"
                }
                reloadSemi()
                return@launch
            }
            manualQueueVm.queueNotice = when (outcome) {
                is TryOnSemiAutoController.Outcome.Ok -> dropNote
                is TryOnSemiAutoController.Outcome.Failed -> {
                    semiAutoVm.optimistic = null
                    if (outcome.record?.state ==
                        TryOnRemoteState.LOCAL_PENDING
                    ) {
                        dropNote
                    } else {
                        com.wenwen.wardrobe.data.tryon.TryOnPageStates
                            .humanFailureReason(outcome.message) +
                            (dropNote?.let { " $it" } ?: "")
                    }
                }
            }
            reloadSemi()
        }
    }
    val personPhotoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        val semi = semiAuto
        if (uri == null || semi == null) {
            semiAutoVm.pendingSemiUpload = false
            return@rememberLauncherForActivityResult
        }
        queueScope.launch {
            val bytes = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use {
                    TryOnPhotoPreparer.prepareStream(it)
                }
            }
            if (bytes == null) {
                manualQueueVm.queueNotice = "这张人物照读不出来，换一张再试。"
                semiAutoVm.pendingSemiUpload = false
                return@launch
            }
            // 先预览确认再落槽（Issue #437），取消保留旧照。
            semiAutoVm.pendingPersonBytes = bytes
            semiAutoVm.pendingPersonSuspect = isSuspectedScreenshotName(
                queryDisplayName(context, uri) ?: uri.lastPathSegment,
            )
            semiAutoVm.showPersonPreview = true
        }
    }
    fun confirmPendingPersonPhoto() {
        val semi = semiAuto ?: return
        val bytes = semiAutoVm.pendingPersonBytes ?: return
        queueScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                semi.savePersonPhoto(bytes)
            }
            semiAutoVm.pendingPersonBytes = null
            semiAutoVm.pendingPersonSuspect = false
            semiAutoVm.showPersonPreview = false
            when (outcome) {
                is TryOnSemiAutoController.Outcome.Ok -> {
                    semiAutoVm.hasPersonPhoto = true
                    manualQueueVm.queueNotice = "人物照已保存。" +
                        "可以在试穿设置里更换或删除。"
                    if (semiAutoVm.pendingSemiUpload) {
                        semiAutoVm.pendingSemiUpload = false
                        startSemiUpload()
                    }
                }
                is TryOnSemiAutoController.Outcome.Failed -> {
                    manualQueueVm.queueNotice = com.wenwen.wardrobe.data.tryon
                        .TryOnPageStates.humanFailureReason(outcome.message)
                    semiAutoVm.pendingSemiUpload = false
                }
            }
        }
    }
    fun requestSemiUpload() {
        val semi = semiAuto ?: return
        queueScope.launch {
            // 有活动单先展示该单状态（Issue #420 片 1）：已建单
            // 不被配置过期等门禁带去配置页，重复点击不建新单。
            val outfit = currentOutfit
            if (outfit != null) {
                val active = withContext(Dispatchers.IO) {
                    semi.activeRecordForOutfit(outfit.id)
                }
                if (active != null &&
                    active.state != TryOnRemoteState.LOCAL_PENDING
                ) {
                    if (semiAutoVm.cancelRequestedOutfitId == outfit.id) {
                        cancelRecordAfterSend(semi, active.id, outfit.id)
                    } else {
                        manualQueueVm.queueNotice = "这套已经在生成了，没有重复发送。"
                    }
                    reloadSemi()
                    return@launch
                }
            }
            val (consented, freshness, hasPerson) = withContext(Dispatchers.IO) {
                Triple(
                    semi.consent().isConsented,
                    semi.configFreshness(System.currentTimeMillis()),
                    semi.hasPersonPhoto(),
                )
            }
            when {
                // 未配置或已过期只直达试穿设置配置区（Issue #402），
                // 试穿页不内嵌第二套导入或填写表单。
                freshness == TryOnConfigImport.ConfigFreshness.NOT_CONFIGURED ||
                    freshness == TryOnConfigImport.ConfigFreshness.EXPIRED -> {
                    semiAutoVm.optimistic = null
                    semiAutoVm.clearCancelRequestFor(currentOutfit?.id)
                    currentOutfit?.id?.let { outfitId ->
                        semi.clearCancelIntent(
                            outfitId, System.currentTimeMillis(),
                        )
                    }
                    manualQueueVm.queueNotice = if (
                        freshness == TryOnConfigImport.ConfigFreshness.EXPIRED
                    ) {
                        "配置已过期，照片没有发出去。" +
                            "去试穿设置导入新配置文件，或手动发送。"
                    } else {
                        "还没配置好，照片没有发出去。" +
                            "去试穿设置导入配置文件，或手动发送。"
                    }
                    onNavigate(WenwenRoute.TryOnSettings)
                }
                !consented -> {
                    semiAutoVm.optimistic = null
                    semiAutoVm.clearCancelRequestFor(currentOutfit?.id)
                    currentOutfit?.id?.let { outfitId ->
                        semi.clearCancelIntent(
                            outfitId, System.currentTimeMillis(),
                        )
                    }
                    semiAutoVm.showConsent = true
                }
                !hasPerson -> {
                    semiAutoVm.optimistic = null
                    semiAutoVm.clearCancelRequestFor(currentOutfit?.id)
                    currentOutfit?.id?.let { outfitId ->
                        semi.clearCancelIntent(
                            outfitId, System.currentTimeMillis(),
                        )
                    }
                    semiAutoVm.pendingSemiUpload = true
                    manualQueueVm.queueNotice = "先选一张人物照，选好就开始生成。"
                    personPhotoLauncher.launch("image/*")
                }
                else -> startSemiUpload()
            }
        }
    }
    fun cancelSemi() {
        val semi = semiAuto ?: return
        // 发送中取消（Issue #438）：同步反馈，落盘后墓碑取消。
        if (semiAutoVm.optimistic == TryOnOptimisticState.SENDING) {
            semiAutoVm.optimistic = TryOnOptimisticState.CANCELLING
            // 意图同步落盘（Issue #438）：小文件直写，离页取消
            // 页面协程也丢不了，刷新仍墓碑取消。
            val outfitId = semiAutoVm.optimisticOutfitId ?: currentOutfit?.id
            semiAutoVm.cancelRequestedOutfitId = outfitId
            if (outfitId != null) {
                semi.markCancelIntent(
                    outfitId, System.currentTimeMillis(), semiAutoVm.sendSeq,
                )
            }
            return
        }
        if (semiAutoVm.optimistic == TryOnOptimisticState.CANCELLING) return
        val active = semiAutoVm.pageState?.record?.takeIf { it.state.isActive }
            ?: semiAutoVm.semiRecords.lastOrNull {
                it.outfitId == currentOutfit?.id && it.state.isActive
            }
        if (active == null) {
            manualQueueVm.queueNotice = "现在没有可以取消的生成。"
            return
        }
        semiAutoVm.optimistic = TryOnOptimisticState.CANCELLING
        queueScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                semi.cancel(active.id, System.currentTimeMillis())
            }
            if (outcome is TryOnSemiAutoController.Outcome.Failed) {
                semiAutoVm.optimistic = null
                manualQueueVm.queueNotice = com.wenwen.wardrobe.data.tryon.TryOnPageStates
                    .humanFailureReason(outcome.message)
            } else {
                manualQueueVm.queueNotice = null
            }
            reloadSemi()
        }
    }
    // 完成通知权限（Issue #446）：首次点生成且未授予未问过时先
    // 说明一次，两个选项都继续生成；问过永不自动再弹，拒绝靠
    // 页内状态与入口红点。与设置页提醒问询分开记账。
    var showNotificationAsk by remember { mutableStateOf(false) }
    fun proceedPrimaryClicked() {
        if (semiAutoVm.onPrimaryClicked(
                currentOutfit?.id,
                System.currentTimeMillis(),
            )
        ) {
            requestSemiUpload()
        }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        // 同意或拒绝都继续生成，权限不阻塞试穿。
        proceedPrimaryClicked()
    }
    fun markNotificationAsked() {
        context.getSharedPreferences("settings-ui", Context.MODE_PRIVATE)
            .edit().putBoolean("tryon-notification-asked", true).apply()
    }
    /** 主按钮点击同步乐观反馈（Issue #438，≤200ms 首帧）。 */
    fun onPrimaryClicked() {
        // 权限说明在乐观反馈之前：弹窗期间不假装已经发送。
        val granted = context.checkSelfPermission(
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        val askedBefore = context.getSharedPreferences(
            "settings-ui", Context.MODE_PRIVATE,
        ).getBoolean("tryon-notification-asked", false)
        if (semiAuto != null &&
            TryOnCompletionLogic.shouldAskPermission(granted, askedBefore)
        ) {
            showNotificationAsk = true
        } else {
            proceedPrimaryClicked()
        }
    }
    if (showNotificationAsk) {
        TryOnNotificationAskDialog(
            onAllow = {
                showNotificationAsk = false
                markNotificationAsked()
                notificationPermissionLauncher.launch(
                    Manifest.permission.POST_NOTIFICATIONS,
                )
            },
            onSkip = {
                showNotificationAsk = false
                markNotificationAsked()
                proceedPrimaryClicked()
            },
        )
    }
    if (semiAutoVm.showPersonPreview && semiAuto != null) {
        PersonPhotoPreviewDialog(
            currentFile = semiAuto.personPhotoFile(),
            pendingBytes = semiAutoVm.pendingPersonBytes,
            suspectedScreenshot = semiAutoVm.pendingPersonSuspect,
            onReselect = {
                semiAutoVm.pendingPersonBytes = null
                semiAutoVm.pendingPersonSuspect = false
                semiAutoVm.showPersonPreview = false
                personPhotoLauncher.launch("image/*")
            },
            onConfirm = { confirmPendingPersonPhoto() },
            onDismiss = {
                semiAutoVm.pendingPersonBytes = null
                semiAutoVm.pendingPersonSuspect = false
                semiAutoVm.showPersonPreview = false
                semiAutoVm.pendingSemiUpload = false
            },
        )
    }
    if (semiAutoVm.showConsent) {
        TryOnConsentDialog(
            onAgree = {
                semiAutoVm.showConsent = false
                val semi = semiAuto
                if (semi != null) {
                    queueScope.launch {
                        val hasPerson = withContext(Dispatchers.IO) {
                            semi.recordConsent(System.currentTimeMillis())
                            semi.hasPersonPhoto()
                        }
                        if (hasPerson) {
                            startSemiUpload()
                        } else {
                            semiAutoVm.pendingSemiUpload = true
                            manualQueueVm.queueNotice = "已同意。先选一张人物照，选好就开始生成。"
                            personPhotoLauncher.launch("image/*")
                        }
                    }
                }
            },
            onDismiss = {
                semiAutoVm.showConsent = false
                manualQueueVm.queueNotice = "没有同意上传，照片没有发出去。"
            },
        )
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        val queue = manualQueue
        if (uri == null || queue == null) return@rememberLauncherForActivityResult
        queueScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                val displayName = queryDisplayName(context, uri)
                val extension = context.contentResolver.getType(uri)
                    ?.substringAfterLast('/')
                    ?.replace("jpeg", "jpg")
                queue.importResult(displayName, extension) {
                    context.contentResolver.openInputStream(uri)
                }
            }
            manualQueueVm.queueNotice = when (outcome) {
                is TryOnManualQueueController.ImportOutcome.Done -> {
                    val writebackNote = when (val writeback = outcome.writeback) {
                        is TryOnWritebackResult.Linked -> "已挂到这套搭配上。"
                        is TryOnWritebackResult.SavedNotLinked ->
                            "还没挂到这套搭配上。"
                        is TryOnWritebackResult.Failed ->
                            com.wenwen.wardrobe.data.tryon.TryOnPageStates
                                .humanFailureReason(writeback.message)
                    }
                    "试穿图已导入。$writebackNote"
                }
                is TryOnManualQueueController.ImportOutcome.Rejected -> when {
                    "读不出" in outcome.message ->
                        "这张图读不出来，没有导入，选结果图再试。"
                    "没有重复导入" in outcome.message ->
                        "这张图已经导入过了，没有重复导入。"
                    else -> "这张图没有导入，先生成一次再导入结果图。"
                }
            }
            reloadQueue()
        }
    }
    fun shareManualQueueRequest() {
        val queue = manualQueue ?: return
        val outfit = currentOutfit
        if (outfit == null) {
            manualQueueVm.queueNotice = "先选一套搭配，再手动发送。"
            return
        }
        // 手动通路同口径（Issue #684）：只带穿着件，
        // 不穿部位写进指令文本。
        val wornItems = slotState?.wornItems ?: outfit.items
        val omittedLabels = slotState?.omittedLabels ?: emptyList()
        if (wornItems.isEmpty()) {
            manualQueueVm.queueNotice = "先加一件衣服，再手动发送。"
            return
        }
        queueScope.launch {
            val request = withContext(Dispatchers.IO) {
                queue.createRequest(
                    outfitId = outfit.id,
                    itemNames = wornItems.map { it.name },
                    nowMillis = System.currentTimeMillis(),
                    itemIds = wornItems.map { it.id },
                    omittedSlotLabels = omittedLabels,
                )
            }
            // 分享带本套真实单品照片（Issue #233），照片目录已登记
            // res/xml/file_paths.xml；缺图单品不带，文本里仍请附人物照。
            // 选图口径同半自动（Issue #272）：封面加细节/上身图，
            // 单品图至多 5 张，指令文本标注每张角度与省略张数。
            val selection = withContext(Dispatchers.IO) {
                TryOnPhotoSelection.select(
                    items = wornItems.map { item ->
                        TryOnPhotoSelection.ItemInput(
                            itemId = item.id,
                            itemName = item.name,
                            coverHash = item.photoHash,
                            photos = runCatching { itemPhotosFor(item.id) }
                                .getOrDefault(emptyList()),
                        )
                    },
                    maxItemPhotos = TryOnSemiAuto.MAX_PHOTOS - 1,
                )
            }
            val pickedFiles = selection.picks.mapNotNull { pick ->
                photoFileFor(pick.photoHash)?.takeIf { it.isFile }
                    ?.let { pick to it.absolutePath }
            }
            val dropped = selection.droppedDetailCount + selection.droppedCoverCount
            val payload = TryOnManualQueue.sharePayload(
                request = request,
                isDemo = isDemo,
                photoPaths = pickedFiles.map { it.second },
                photoNotes = pickedFiles.map { (pick, _) ->
                    "${pick.itemName}·${pick.label}"
                } + listOfNotNull(
                    if (dropped > 0) {
                        "另有 $dropped 张角度图因张数上限没带上，只带封面优先的图"
                    } else {
                        null
                    },
                ),
            )
            val send = if (payload.hasPhotos) {
                val uris = payload.photoPaths.map { path ->
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        File(path),
                    )
                }
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "image/*"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                    putExtra(Intent.EXTRA_TEXT, payload.text)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } else {
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, payload.text)
                }
            }
            try {
                context.startActivity(Intent.createChooser(send, "手动发给 Marley"))
                manualQueueVm.queueNotice = "请在分享面板把指令发出去。" +
                    "生成好后从右上角菜单导入结果图。"
            } catch (e: Exception) {
                manualQueueVm.queueNotice = "没有可用的分享应用，换个应用再试。"
            }
            reloadQueue()
        }
    }
    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // 全屏查看源（Issue #439）：打开时冻结当前显示图文件，
    // overlay 盖整页不卸载底层，上身 tab 与滚动位置保持。
    var fullscreenSource by remember {
        mutableStateOf<TryOnFullscreenSource?>(null)
    }
    // 生成开始时关闭已打开的全屏与换衣覆盖层，蒙版锁定不留后门。
    LaunchedEffect(contentBusy) {
        if (contentBusy) {
            fullscreenSource = null
            pickerSlot = null
        }
    }
    Box(modifier = modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.pageBackground)
            // 沉浸铺满后标题避开状态栏和挖孔，底色照常铺到顶（与今日/搭配页同口径，Issue #142）
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                ),
            )
            // 本页按设计图量测：361dp 宽内容区约 335dp，左右边距 13dp（全局令牌 20dp 不动）
            .padding(horizontal = WenwenTokens.TryOn.pageHorizontalPadding)
            .padding(bottom = navigationBarBottom + WenwenTokens.TryOn.pageBottomPadding),
    ) {
        TryOnHeader(
            onBack = onBack,
            showMenu = !contentBusy,
            // 就穿这套移出主区（Issue #654）后，定版入口收进菜单
            // 「确认穿着」，穿了记录旅程不 orphan；生成中菜单隐藏。
            // 全空槽不给定版入口（Issue #684）：至少穿一件。
            onConfirmWorn = currentOutfit
                ?.takeIf { slotState?.canGenerate != false }
                ?.let { outfit ->
                    { onFinalize(outfit) }
                },
            // 手动发送收进菜单（Issue #438），失败与未配置时
            // 状态区另给次动作兜底，不藏到找不到。
            onShareManualQueue = if (manualQueue != null) {
                { shareManualQueueRequest() }
            } else {
                null
            },
            onImportManualQueue = if (manualQueue != null) {
                { importLauncher.launch("image/*") }
            } else {
                null
            },
        )
        when (val state = initialState) {
            TryOnUiState.Empty -> Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                WenwenEmptyState(
                    title = "还没有可以试穿的搭配",
                    message = "先去搭配页选几件衣服，定版后就能看上身效果。",
                    actionLabel = "去搭配看看",
                    onAction = { onNavigate(WenwenRoute.Match) },
                )
            }
            is TryOnUiState.Content -> TryOnContent(
                state = state,
                isDemo = isDemo,
                onGenerateTryOn = onGenerateTryOn,
                onFinalize = onFinalize,
                slotState = slotState,
                initialExplicitEmptySlots = initialExplicitEmptySlots,
                onSlotStateChanged = { next ->
                    // 内容层初始化/换套重置只同步当前组合，
                    // 用户编辑走 applySlotState 另行同步宿主。
                    slotState = next
                    currentOutfit = next.outfit()
                },
                onRemoveSlot = { slot -> removeSlot(slot) },
                onOpenPicker = { slot ->
                    if (!contentBusy) pickerSlot = slot
                },
                queueNotice = manualQueueVm.queueNotice,
                pageState = previewPageState ?: semiAutoVm.pageState,
                optimistic = previewOptimistic ?: semiAutoVm.optimistic,
                elapsedTickEnabled = semiAuto != null || previewPageState == null,
                onResultSeen = { recordId ->
                    val semi = semiAuto
                    if (semi != null) {
                        queueScope.launch {
                            withContext(Dispatchers.IO) {
                                semi.markDoneSeen(recordId)
                            }
                        }
                    }
                },
                onPrimaryTryOn = if (semiAuto != null) {
                    { onPrimaryClicked() }
                } else {
                    null
                },
                // 摆拍态给空回调，刷新次动作与生产同几何（Issue #438）。
                onRefreshQueue = when {
                    semiAuto != null -> ({ refreshSemi(manual = true) })
                    previewPageState != null -> ({})
                    else -> null
                },
                onCancelQueue = if (semiAuto != null) {
                    { cancelSemi() }
                } else {
                    null
                },
                photoFileFor = photoFileFor,
                tryOnPhotoFileFor = tryOnPhotoFileFor,
                onToggleFavorite = onToggleFavorite,
                generationAvailable = generationAvailable,
                onShareManualQueue = when {
                    manualQueue != null -> ({ shareManualQueueRequest() })
                    previewPageState != null -> ({})
                    else -> null
                },
                personPhotoFile = semiAuto?.personPhotoFile(),
                hasPersonPhoto = semiAutoVm.hasPersonPhoto,
                onPersonPhotoClick = if (semiAuto != null) {
                    {
                        if (semiAutoVm.hasPersonPhoto) {
                            semiAutoVm.pendingPersonBytes = null
                            semiAutoVm.showPersonPreview = true
                        } else {
                            personPhotoLauncher.launch("image/*")
                        }
                    }
                } else {
                    null
                },
                onOpenFullscreen = { fullscreenSource = it },
                importedResult = manualQueue?.let { queue ->
                    manualQueueVm.importedResultFor(currentOutfit?.id) {
                        queue.resultFile(it)
                    }
                },
                onBusyChanged = { contentBusy = it },
                onSwapOutfit = onSwapOutfit,
                modifier = Modifier.weight(1f),
            )
        }
    }
    fullscreenSource?.let { source ->
        TryOnResultFullscreen(
            source = source,
            onDismiss = { fullscreenSource = null },
        )
    }
    // 换衣页覆盖整页（Issue #684）：点一件换上返回，
    // 生成中已由 contentBusy 效应关闭且打不开。
    val picker = pickerSlot
    val currentSlots = slotState
    if (picker != null && currentSlots != null && !contentBusy) {
        val pool = slotCandidates(picker)
        TryOnSlotPicker(
            slot = picker,
            candidates = pool?.let {
                tryOnSlotCandidates(picker, it, currentSlots)
            },
            currentItemId = currentSlots.slots[picker]?.id,
            emptyMessage = if (
                picker == MatchSlot.TOP &&
                currentSlots.slots[MatchSlot.BOTTOM]?.category ==
                com.wenwen.wardrobe.domain.model.Category.DRESS
            ) {
                "穿连衣裙时不加上衣，先不穿连衣裙再加。"
            } else {
                null
            },
            photoFileFor = photoFileFor,
            onBack = { pickerSlot = null },
            onPick = { item ->
                if (!contentBusy) {
                    currentSlots.replace(picker, item)?.let { next ->
                        applySlotState(next)
                        pickerSlot = null
                    }
                }
            },
        )
    }
    if (providedNotice == null) {
        FallbackTopNoticeHost(fallbackNotice)
    }
    }
}

@Composable
private fun TryOnHeader(
    onBack: () -> Unit,
    showMenu: Boolean = true,
    onConfirmWorn: (() -> Unit)? = null,
    onShareManualQueue: (() -> Unit)? = null,
    onImportManualQueue: (() -> Unit)? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    WenwenSecondaryHeader(
        title = "虚拟试穿",
        // 副标题删除（Issue #438）：与状态区重复且暴露后端说法。
        subtitle = null,
        onBack = onBack,
        parentMargin = WenwenTokens.TryOn.headerSideMargin,
    ) {
        if (showMenu && (onConfirmWorn != null || onShareManualQueue != null || onImportManualQueue != null)) {
            Box {
                HeaderIconButton(
                    iconRes = R.drawable.ic_more,
                    description = "更多操作",
                    onClick = { menuOpen = true },
                )
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (onConfirmWorn != null) {
                        DropdownMenuItem(
                            text = { Text("确认穿着") },
                            onClick = {
                                menuOpen = false
                                onConfirmWorn()
                            },
                        )
                    }
                    if (onShareManualQueue != null) {
                        DropdownMenuItem(
                            text = { Text("手动发给 Marley") },
                            onClick = {
                                menuOpen = false
                                onShareManualQueue()
                            },
                        )
                    }
                    if (onImportManualQueue != null) {
                        DropdownMenuItem(
                            text = { Text("导入试穿结果") },
                            onClick = {
                                menuOpen = false
                                onImportManualQueue()
                            },
                        )
                    }
                }
            }
        }
    }
}

/** 顶部栏图标按钮：共享图标集细线图标，视觉无底，触摸目标 44dp。 */
@Composable
private fun HeaderIconButton(
    @DrawableRes iconRes: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = modifier
            .size(WenwenTokens.Spacing.minTouchTarget)
            .clip(WenwenTokens.Radius.capsule)
            .clickable { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(WenwenTokens.TryOn.headerIconButtonSize),
        )
    }
}

@Composable
private fun TryOnContent(
    state: TryOnUiState.Content,
    isDemo: Boolean,
    onGenerateTryOn: suspend (TryOnGenerationRequest) -> TryOnGenerationResult,
    // Issue #654：本页去掉就穿这套，参数保留兼容宿主接线。
    @Suppress("UNUSED_PARAMETER") onFinalize: (TodayOutfit) -> Unit,
    slotState: TryOnSlotState? = null,
    initialExplicitEmptySlots: Set<MatchSlot> = emptySet(),
    onSlotStateChanged: (TryOnSlotState) -> Unit = {},
    onRemoveSlot: (MatchSlot) -> Unit = {},
    onOpenPicker: (MatchSlot) -> Unit = {},
    queueNotice: String? = null,
    pageState: TryOnPageState? = null,
    optimistic: TryOnOptimisticState? = null,
    elapsedTickEnabled: Boolean = false,
    onResultSeen: (String) -> Unit = {},
    onPrimaryTryOn: (() -> Unit)? = null,
    onRefreshQueue: (() -> Unit)? = null,
    onCancelQueue: (() -> Unit)? = null,
    importedResult: Pair<TryOnRequest, File>? = null,
    photoFileFor: (String) -> File? = { null },
    tryOnPhotoFileFor: (String) -> File? = photoFileFor,
    // Issue #654：本页去掉收藏搭配，参数保留兼容宿主接线。
    @Suppress("UNUSED_PARAMETER")
    onToggleFavorite: suspend (TodayOutfit, Boolean) -> String? = { _, _ -> null },
    generationAvailable: Boolean = false,
    onShareManualQueue: (() -> Unit)? = null,
    personPhotoFile: File? = null,
    hasPersonPhoto: Boolean = false,
    onPersonPhotoClick: (() -> Unit)? = null,
    onOpenFullscreen: (TryOnFullscreenSource) -> Unit = {},
    onBusyChanged: (Boolean) -> Unit = {},
    onSwapOutfit: (() -> MatchSwapOutcome)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    // Issue #188：保存态恢复，生成中杀进程回来落可重试失败不永久转圈。
    var savedState by rememberSaveable(stateSaver = TryOnSavedStateSaver) {
        mutableStateOf(TryOnSavedState())
    }
    val controller = remember(state) {
        TryOnController(state.outfits, state.initialGeneration).also {
            if (!savedState.isDefault) it.restoreSavedState(savedState)
        }
    }
    var version by remember(state) { mutableIntStateOf(0) }
    var swapping by remember(state) { mutableStateOf(false) }
    var swapNotice by remember(state) { mutableStateOf<String?>(null) }
    var generationJob by remember(state) { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    @Suppress("UNUSED_EXPRESSION")
    version
    LaunchedEffect(version, controller) {
        savedState = controller.snapshot()
    }
    val baseOutfit = controller.current
    // 四槽状态（Issue #684）：入口套或换套后的新套与槽位
    // 基准对不上就按新套重置；编辑只改槽位不改基准，
    // 展示与生成都认当前组合。
    val slots = slotState?.takeIf {
        it.base.id == baseOutfit.id &&
            it.base.items.map { item -> item.id } ==
            baseOutfit.items.map { item -> item.id }
    } ?: TryOnSlotState.fromOutfit(
        baseOutfit, initialExplicitEmptySlots,
    )
    if (slots !== slotState) {
        SideEffect { onSlotStateChanged(slots) }
    }
    val outfit = slots.outfit()
    val generation = controller.generation

    // 单一状态区只认映射表（Issue #438）；旧自动生成通道的
    // 生成中与失败只在没有活动单时叠加，不另拼状态文案。
    val queueActive = pageState?.phase == TryOnPagePhase.QUEUED ||
        pageState?.phase == TryOnPagePhase.GENERATING ||
        pageState?.phase == TryOnPagePhase.RESULT_READY
    val legacyGenerating = generation is TryOnGenerationState.Generating &&
        !queueActive && optimistic == null
    val legacyFailed = (generation as? TryOnGenerationState.Failed)
        ?.takeIf {
            !queueActive && optimistic == null &&
                pageState?.phase != TryOnPagePhase.FAILED
        }
    val statusModel = tryOnStatusZoneModel(
        state = pageState,
        optimistic = optimistic,
        legacyGenerating = legacyGenerating,
        legacySlowHint = (generation as? TryOnGenerationState.Generating)
            ?.showSlowHint == true,
        legacyFailedMessage = legacyFailed?.message,
    )

    // 生成中蒙版态（Issue #654）：忙碌判定只认状态映射表，
    // 计时起点认受理时刻，旧通道与乐观态从进入忙碌起算。
    val busyMaskLabel = statusModel.busyMaskLabel
    val busy = busyMaskLabel != null
    // 起点按忙碌会话记，标签切换（发送中到正在取消）不重置。
    val busyFallbackStart = remember(busy, outfit.id) {
        System.currentTimeMillis()
    }
    val busyStartMillis = statusModel.waitingStartMillis ?: busyFallbackStart
    SideEffect { onBusyChanged(busy) }

    // 图片解码统一在内容层判定（Issue #525 终审）：来源存在但
    // bitmap 未就绪是加载中，不进确认区、不清红点、不重复人物照行。
    val useDemoPhoto = isDemo && outfit.id == "demo-1"
    val importedBitmap = rememberAsyncPhotoByFile(
        photoHash = null,
        file = importedResult?.second,
        variant = PhotoVariant.Main1600,
    )
    val tryOnBitmap = rememberItemPhoto(
        if (useDemoPhoto) null else outfit.tryOnPhotoHash,
        tryOnPhotoFileFor,
    )
    val personBitmap = rememberAsyncPhotoByFile(
        photoHash = null,
        file = if (hasPersonPhoto) personPhotoFile else null,
        variant = PhotoVariant.Main1600,
    )
    val resultSourceExists = useDemoPhoto || importedResult != null ||
        !outfit.tryOnPhotoHash.isNullOrBlank()
    val resultImageVisible = useDemoPhoto || importedBitmap != null ||
        tryOnBitmap != null

    // 结果可见清红点（Issue #438/#525 终审）：完成身份绑定实际
    // 显示的图片来源，旧图可见不清新结果红点；换套跨解码等待
    // 保留身份，bitmap 迟到不误清。边沿逻辑在 TryOnResultSeenTracker。
    val doneRecordId = pageState?.record?.takeIf {
        it.state == TryOnRemoteState.DONE &&
            (it.outfitId == null || it.outfitId == outfit.id)
    }?.id
    val candidateKey = when {
        doneRecordId != null && (importedResult?.first?.id == doneRecordId ||
            !outfit.tryOnPhotoHash.isNullOrBlank()) -> doneRecordId
        else -> importedResult?.first?.id
    }
    val visibleKey = when {
        candidateKey == null -> null
        importedResult?.first?.id == candidateKey ->
            candidateKey.takeIf { importedBitmap != null }
        // 完成图在已保存照片里：导入图正占屏时不算看到完成图。
        else -> candidateKey.takeIf {
            importedBitmap == null && (useDemoPhoto || tryOnBitmap != null)
        }
    }
    val resultSeenTracker = remember(state) { TryOnResultSeenTracker() }
    LaunchedEffect(outfit.id, candidateKey, visibleKey, resultSourceExists) {
        resultSeenTracker.onFrame(
                outfit.id, candidateKey, visibleKey,
                sourceExists = resultSourceExists,
            )
            ?.let { onResultSeen(it) }
    }

    fun retryLegacyGeneration() {
        // 重试重新调用生成接口（Issue #170）：接口失败就保持失败，
        // 不延迟后假成功；取消后旧结果丢弃。
        controller.retryGeneration()
        version++
        val retryOutfit = outfit
        generationJob?.cancel()
        generationJob = scope.launch {
            val result = try {
                withTimeout(TryOnGenerationState.TIMEOUT_SECONDS * 1000L) {
                    onGenerateTryOn(
                        TryOnGenerationRequest(
                            outfitId = retryOutfit.id,
                            itemIds = slots.wornItems.map { it.id },
                            omittedSlotLabels = slots.omittedLabels,
                        ),
                    )
                }
            } catch (error: TimeoutCancellationException) {
                TryOnGenerationResult.Failure(
                    reason = TryOnFailureReason.TIMEOUT,
                    message = "生成超时，先看本套单品，稍后再重试。",
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                TryOnGenerationResult.Failure(
                    reason = TryOnFailureReason.UNKNOWN,
                    message = "试穿图没生成成功，先看本套单品，稍后再重试。",
                )
            }
            if (controller.current.id == baseOutfit.id && controller.isGenerating) {
                when (result) {
                    is TryOnGenerationResult.Success ->
                        if (result.photoHash.isNotBlank()) {
                            controller.completeGeneration()
                        } else {
                            controller.failGeneration(
                                "试穿结果没有图片，先看本套单品，稍后再重试。",
                            )
                        }
                    is TryOnGenerationResult.Failure ->
                        controller.failGeneration(result.message)
                }
                version++
            }
        }
    }

    Column(modifier = modifier) {
        // 展示区占剩余高度（Issue #525 单线）：有结果图显示上身
        // 大图，无图显示搭配确认区（人物照大图或诚实占位）；
        // 单品条常驻展示区下方，状态区与主按钮固定底部。
        TryOnDisplay(
            outfit = outfit,
            isDemo = isDemo,
            hasPersonalPhoto = hasPersonPhoto,
            onPersonPhotoClick = onPersonPhotoClick,
            useDemoPhoto = useDemoPhoto,
            tryOnPhotoFileFor = tryOnPhotoFileFor,
            importedResultFile = importedResult?.second,
            importedBitmap = importedBitmap,
            tryOnBitmap = tryOnBitmap,
            personBitmap = personBitmap,
            resultSourceExists = resultSourceExists,
            onOpenFullscreen = onOpenFullscreen,
            busyMaskLabel = busyMaskLabel,
            busyStartMillis = busyStartMillis,
            elapsedTickEnabled = elapsedTickEnabled,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.height(WenwenTokens.Spacing.compactGap))
        TryOnItemStrip(
            slotState = slots,
            useDemoPhoto = useDemoPhoto,
            demoItems = baseOutfit.items,
            photoFileFor = photoFileFor,
            busy = busy,
            onSlotClick = onOpenPicker,
            onRemoveSlot = onRemoveSlot,
        )
        // 人物照行只在已有结果图且非生成中时保留（重新生成前换照
        // 入口）；生成中蒙版锁定全部图片，行同步退场（Issue #654）。
        if (onPersonPhotoClick != null && resultImageVisible && !busy) {
            PersonPhotoRow(
                file = personPhotoFile,
                hasPhoto = hasPersonPhoto,
                onClick = onPersonPhotoClick,
            )
        }
        Spacer(modifier = Modifier.height(WenwenTokens.Spacing.compactGap))
        // 只留换一套全宽次级按钮（Issue #654）：就穿这套与收藏
        // 搭配移出本页；生成中置灰禁用，取消是唯一可点动作。
        // 单套回调模式（Issue #669）：宿主只带一套进试穿，
        // outfitCount 恒 1、canSwap 恒假，旧条件永远灰掉。
        // 有回调时不查多套条件，无备选也可点明示原因；
        // 生成中、忙碌、已确认仍禁用。多套保持原 advance。
        val singleSwapMode = controller.outfitCount == 1 &&
            onSwapOutfit != null
        SwapOutfitButton(
            enabled = if (singleSwapMode) {
                !swapping && !busy && !controller.isGenerating &&
                    !controller.confirmed
            } else {
                controller.canSwap && !swapping && !busy &&
                    !controller.isGenerating && controller.outfitCount > 1
            },
            onClick = {
                if (singleSwapMode) {
                    when (val outcome = onSwapOutfit?.invoke()) {
                        is MatchSwapOutcome.Swapped -> swapNotice = null
                        is MatchSwapOutcome.NoAlternative ->
                            swapNotice = outcome.message
                        MatchSwapOutcome.SavingBlocked ->
                            swapNotice = "搭配正在保存，稍后再换一套。"
                        null -> Unit
                    }
                } else if (controller.currentIndexIsLast()) {
                    controller.swap()
                    version++
                } else {
                    swapping = true
                    scope.launch {
                        delay(WenwenTokens.Motion.durationSwap.toLong())
                        controller.swap()
                        swapping = false
                        version++
                    }
                }
            },
        )
        Spacer(modifier = Modifier.height(WenwenTokens.Spacing.compactGap))
        val notice = when {
            busy -> null
            swapNotice != null -> swapNotice
            controller.swapExhausted && controller.outfitCount > 1 ->
                "已是最后一套搭配。"
            else -> null
        }
        // 主动作区（Issue #684）：无状态文字行，状态归主按钮
        // 与蒙版；全空槽主按钮置灰。
        TryOnStatusZone(
            model = statusModel,
            transientNotice = queueNotice ?: notice,
            onPrimary = {
                when {
                    legacyFailed != null && generationAvailable ->
                        retryLegacyGeneration()
                    onPrimaryTryOn != null -> onPrimaryTryOn()
                    onShareManualQueue != null -> onShareManualQueue()
                    else -> Unit
                }
            },
            onCancel = {
                if (legacyGenerating) {
                    generationJob?.cancel()
                    generationJob = null
                    controller.cancelGeneration()
                    version++
                } else {
                    onCancelQueue?.invoke()
                }
            },
            onRefresh = onRefreshQueue,
            onManualSend = onShareManualQueue,
            primaryEnabled = slots.canGenerate,
        )
    }
}

/** 是否已换到最后一套。换完只提示，不再走换一套过渡。 */
private fun TryOnController.currentIndexIsLast(): Boolean =
    pageLabel.substringBefore(" /").toInt() >= outfitCount

/**
 * 展示区（Issue #525 单线）：有试穿图整区只放上身大图，
 * 照片不变暗，演示标签保留明示；没有试穿图是搭配确认区，
 * 人物照大图（点按预览或更换）或诚实占位，不冒充结果图，
 * 单品在展示区下方单品条确认，不再有分解网格。
 */
@Composable
private fun TryOnDisplay(
    outfit: TodayOutfit,
    isDemo: Boolean,
    hasPersonalPhoto: Boolean,
    onPersonPhotoClick: (() -> Unit)? = null,
    useDemoPhoto: Boolean,
    tryOnPhotoFileFor: (String) -> File? = { null },
    importedResultFile: File? = null,
    importedBitmap: ImageBitmap? = null,
    tryOnBitmap: ImageBitmap? = null,
    personBitmap: ImageBitmap? = null,
    resultSourceExists: Boolean = false,
    onOpenFullscreen: (TryOnFullscreenSource) -> Unit = {},
    busyMaskLabel: String? = null,
    busyStartMillis: Long = 0L,
    elapsedTickEnabled: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    val busy = busyMaskLabel != null
    // 上身图只认导入结果或已保存试穿照片（Issue #233），没有就不冒充；
    // 来源存在但 bitmap 未就绪是加载中，不误进确认区（Issue #525 终审）。
    val showImage = useDemoPhoto || importedBitmap != null || tryOnBitmap != null
    val resultLoading = !showImage && resultSourceExists
    Box(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = when {
                    showImage -> "试穿效果，共 ${outfit.items.size} 件单品"
                    resultLoading -> "试穿图正在打开，共 ${outfit.items.size} 件单品"
                    hasPersonalPhoto -> "搭配确认，共 ${outfit.items.size} 件单品，" +
                        "人物照已选"
                    else -> "搭配确认，共 ${outfit.items.size} 件单品。" +
                        "还没有人物照，选好后点开始试穿生成"
                }
            },
    ) {
        if (showImage) {
            // 导出源与显示图绑定（Issue #439）：导入结果优先，
            // 其次已保存试穿照片 MAIN 档，演示图无原文件。
            val fullscreenSource = when {
                useDemoPhoto -> TryOnFullscreenSource(file = null, isDemo = true)
                importedBitmap != null -> TryOnFullscreenSource(
                    file = importedResultFile,
                    isDemo = false,
                )
                else -> TryOnFullscreenSource(
                    file = outfit.tryOnPhotoHash
                        ?.takeIf { it.isNotBlank() }
                        ?.let { hash ->
                            runCatching { tryOnPhotoFileFor(hash) }
                                .getOrNull()
                        },
                    isDemo = false,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(WenwenTokens.Radius.cardLarge)
                    // 保比例完整显示不裁头脚（Issue #439/#654），
                    // 两侧同图模糊延展垫底，照片不变暗。
                    .background(colors.surface)
                    .clickable(enabled = !busy) {
                        onOpenFullscreen(fullscreenSource)
                    }
                    .semantics {
                        role = Role.Button
                        contentDescription = "试穿结果图，点按全屏查看"
                    },
            ) {
                // 模糊延展垫底（Issue #654）：同图 Crop 填满加
                // 模糊，前景 Fit 全身完整，两侧不再留白边。
                when {
                    useDemoPhoto -> Image(
                        painter = painterResource(R.drawable.demo_tryon_hero),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                            .graphicsLayer {
                                scaleX = WenwenTokens.TryOn.maskBackdropScale
                                scaleY = WenwenTokens.TryOn.maskBackdropScale
                                alpha = WenwenTokens.TryOn.maskBackdropAlpha
                            }
                            .blur(WenwenTokens.TryOn.maskBlurRadius),
                    )
                    importedBitmap != null -> Image(
                        bitmap = importedBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                            .graphicsLayer {
                                scaleX = WenwenTokens.TryOn.maskBackdropScale
                                scaleY = WenwenTokens.TryOn.maskBackdropScale
                                alpha = WenwenTokens.TryOn.maskBackdropAlpha
                            }
                            .blur(WenwenTokens.TryOn.maskBlurRadius),
                    )
                    tryOnBitmap != null -> Image(
                        bitmap = tryOnBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                            .graphicsLayer {
                                scaleX = WenwenTokens.TryOn.maskBackdropScale
                                scaleY = WenwenTokens.TryOn.maskBackdropScale
                                alpha = WenwenTokens.TryOn.maskBackdropAlpha
                            }
                            .blur(WenwenTokens.TryOn.maskBlurRadius),
                    )
                }
                when {
                    useDemoPhoto -> Image(
                        painter = painterResource(R.drawable.demo_tryon_hero),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                    importedBitmap != null -> Image(
                        bitmap = importedBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                    tryOnBitmap != null -> Image(
                        bitmap = tryOnBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                // 右上角全屏入口（Issue #439）：触摸目标 44dp，
                // 视觉圆钮 32dp；生成中蒙版锁定，入口退场。
                if (!busy) Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(WenwenTokens.Spacing.minTouchTarget)
                        .clickable { onOpenFullscreen(fullscreenSource) }
                        .semantics {
                            role = Role.Button
                            contentDescription = "全屏查看结果图"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(WenwenTokens.TryOn.displayBadgeSize)
                            .clip(WenwenTokens.Radius.capsule)
                            .background(colors.imageBadgeBackground),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_expand),
                            contentDescription = null,
                            tint = WenwenTokens.lightColors.onPrimaryButton,
                            modifier = Modifier.size(WenwenTokens.TryOn.displayIconSize),
                        )
                    }
                }
                if (isDemo) {
                    val photo = WenwenTokens.IllustrationColors
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(WenwenTokens.Spacing.looseGap)
                            .clip(WenwenTokens.Radius.capsule)
                            .background(photo.pink.copy(alpha = WenwenTokens.Alpha.tryOnDisplayAlpha))
                            .padding(horizontal = WenwenTokens.Spacing.inlineGap, vertical = 1.dp)
                            .semantics { contentDescription = "演示数据" },
                    ) {
                        Text(
                            "演示",
                            style = WenwenTokens.Typography.labelLine,
                            color = photo.gray,
                            maxLines = 1,
                        )
                    }
                }
            }
        } else if (resultLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(WenwenTokens.Radius.cardLarge)
                    .background(colors.surface),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "试穿图正在打开…",
                    style = WenwenTokens.Typography.bodyTight,
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
        } else {
            // 搭配确认区（Issue #525）：人物照大图点按预览或更换，
            // 没有人物照诚实占位并给添加入口，不用单品网格顶替。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(WenwenTokens.Radius.cardLarge)
                    .background(colors.surface)
                    .then(
                        if (onPersonPhotoClick != null && !busy) {
                            Modifier.clickable { onPersonPhotoClick() }
                        } else {
                            Modifier
                        },
                    )
                    .semantics {
                        if (onPersonPhotoClick != null) {
                            role = Role.Button
                            contentDescription = if (hasPersonalPhoto) {
                                "人物照已选，点按预览或更换"
                            } else {
                                "还没有人物照，点按添加"
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (personBitmap != null) {
                    Image(
                        bitmap = personBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                            .graphicsLayer {
                                scaleX = WenwenTokens.TryOn.maskBackdropScale
                                scaleY = WenwenTokens.TryOn.maskBackdropScale
                                alpha = WenwenTokens.TryOn.maskBackdropAlpha
                            }
                            .blur(WenwenTokens.TryOn.maskBlurRadius),
                    )
                    Image(
                        bitmap = personBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (!busy) Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(WenwenTokens.Spacing.looseGap)
                            .clip(WenwenTokens.Radius.capsule)
                            .background(colors.imageBadgeBackground)
                            .padding(
                                horizontal = WenwenTokens.Spacing.inlineGap,
                                vertical = WenwenTokens.Spacing.tinyGap,
                            ),
                    ) {
                        Text(
                            "人物照 · 点按更换",
                            style = WenwenTokens.Typography.labelLine,
                            color = WenwenTokens.lightColors.onPrimaryButton,
                            maxLines = 1,
                        )
                    }
                } else if (!busy) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(
                            WenwenTokens.Spacing.compactGap,
                        ),
                        modifier = Modifier.padding(
                            horizontal = WenwenTokens.Spacing.pageMargin,
                        ),
                    ) {
                        Text(
                            if (hasPersonalPhoto) "人物照正在打开…" else "还没有人物照",
                            style = WenwenTokens.Typography.bodyTight,
                            color = colors.textPrimary,
                            maxLines = 1,
                        )
                        Text(
                            when {
                                hasPersonalPhoto -> "生成时用这张，点按预览或更换"
                                onPersonPhotoClick != null -> "点按添加，生成时用这张"
                                else -> "选好人物照，就能开始试穿"
                            },
                            style = WenwenTokens.Typography.captionRelaxed,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
        if (busyMaskLabel != null) {
            TryOnGeneratingMask(
                label = busyMaskLabel,
                startMillis = busyStartMillis,
                tickEnabled = elapsedTickEnabled,
            )
        }
    }
}

/**
 * 生成中粉紫渐变蒙版（Issue #654）：覆盖大图并拦截全部点击，
 * 中央白图片星光图标、状态词与真实计时只说一遍；不编百分比、
 * 不显示模型名。单品条同款蒙版浓度约一半，见 TryOnItemStrip。
 */
@Composable
private fun TryOnGeneratingMask(
    label: String,
    startMillis: Long,
    tickEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    var nowMillis by remember(startMillis) {
        mutableStateOf(System.currentTimeMillis())
    }
    LaunchedEffect(startMillis, tickEnabled) {
        if (!tickEnabled) return@LaunchedEffect
        while (true) {
            delay(1_000L)
            nowMillis = System.currentTimeMillis()
        }
    }
    val elapsed = tryOnElapsedClockLabel(startMillis, nowMillis)
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(WenwenTokens.Radius.cardLarge)
            .background(tryOnMaskBrush(alphaScale = 1f))
            .pointerInput(Unit) {
                detectTapGestures { }
            }
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = "$label，已等待 $elapsed，图片不可更换"
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(modifier = Modifier.size(WenwenTokens.TryOn.maskIconSize)) {
                Icon(
                    painter = painterResource(R.drawable.ic_album),
                    contentDescription = null,
                    tint = WenwenTokens.TryOnMask.onMask,
                    modifier = Modifier.fillMaxSize(),
                )
                Icon(
                    painter = painterResource(R.drawable.ic_ai_sparkle),
                    contentDescription = null,
                    tint = WenwenTokens.TryOnMask.onMask,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(
                            x = WenwenTokens.Spacing.compactGap,
                            y = -WenwenTokens.Spacing.compactGap,
                        )
                        .size(WenwenTokens.TryOn.maskSparkleSize),
                )
            }
            Spacer(modifier = Modifier.height(WenwenTokens.Spacing.looseGap))
            Text(
                label,
                style = WenwenTokens.Typography.titleLarge
                    .scaledContent(LocalContentFontScale.current),
                color = WenwenTokens.TryOnMask.onMask,
                maxLines = 1,
            )
            Text(
                elapsed,
                style = WenwenTokens.Typography.body
                    .scaledContent(LocalContentFontScale.current),
                color = WenwenTokens.TryOnMask.onMask,
                maxLines = 1,
            )
        }
    }
}

/** 粉紫渐变画刷（Issue #654）：亮暗色板取页面专属令牌。 */
@Composable
private fun tryOnMaskBrush(alphaScale: Float): Brush {
    val stops = if (LocalWenwenDarkTheme.current) {
        WenwenTokens.TryOnMask.darkStops
    } else {
        WenwenTokens.TryOnMask.lightStops
    }
    val alpha = WenwenTokens.TryOnMask.displayAlpha * alphaScale
    return Brush.linearGradient(
        colors = stops.map { it.copy(alpha = alpha) },
        start = Offset.Zero,
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
    )
}

/** 换一套全宽次级按钮（Issue #654）：生成中置灰禁用。 */
@Composable
private fun SwapOutfitButton(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(WenwenTokens.TryOn.swapButtonHeight)
            .clip(WenwenTokens.Radius.capsule)
            .background(if (enabled) colors.surface else colors.surfaceMuted)
            .border(
                width = WenwenTokens.TryOn.swapBorderWidth,
                color = colors.outlineStrong,
                shape = WenwenTokens.Radius.capsule,
            )
            .clickable(enabled = enabled) { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = "换一套搭配"
                if (!enabled) disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "换一套",
            style = WenwenTokens.Typography.body
                .scaledContent(LocalContentFontScale.current),
            color = if (enabled) colors.textPrimary else colors.textSecondary,
            maxLines = 1,
        )
    }
}

/**
 * 四槽单品条（Issue #684）：外套、上衣、下装、鞋四张卡等宽
 * 占满，卡下只显示部位名不显示衣服名称；右上角小叉不穿，
 * 空槽虚线框只留加号无文字；点卡或空槽进换衣页。
 * 生成中同款蒙版约一半浓度罩图片行并锁全部卡片（叉与
 * 点选不可用），状态词只在大图蒙版说一遍（Issue #654）。
 */
@Composable
private fun TryOnItemStrip(
    slotState: TryOnSlotState,
    useDemoPhoto: Boolean,
    demoItems: List<TodayItem> = emptyList(),
    photoFileFor: (String) -> File? = { null },
    busy: Boolean = false,
    onSlotClick: (MatchSlot) -> Unit = {},
    onRemoveSlot: (MatchSlot) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // 演示图按入口套原顺序对应单品，换件后新单品不在原套
    // 里就走图示占位，不串图。
    fun demoIndex(item: TodayItem): Int =
        demoItems.indexOfFirst { it.id == item.id && it.id.isNotBlank() }
    Box(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(WenwenTokens.TryOn.itemStripHeight),
            horizontalArrangement = Arrangement.spacedBy(
                WenwenTokens.Spacing.compactGap,
            ),
        ) {
            for (slot in matchVisibleSlots) {
                val item = slotState.slots[slot]
                if (item != null) {
                    TryOnSlotCell(
                        slot = slot,
                        item = item,
                        demoIndex = if (useDemoPhoto) {
                            demoIndex(item)
                        } else {
                            -1
                        },
                        photoFileFor = photoFileFor,
                        enabled = !busy,
                        onClick = { onSlotClick(slot) },
                        onRemove = { onRemoveSlot(slot) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                } else {
                    TryOnEmptySlotCell(
                        slot = slot,
                        enabled = !busy,
                        onClick = { onSlotClick(slot) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
        }
        if (busy) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(WenwenTokens.TryOn.itemMaskHeight)
                    .clip(WenwenTokens.Radius.cardSmall)
                    .background(
                        tryOnMaskBrush(
                            alphaScale = WenwenTokens.TryOnMask.itemAlphaScale,
                        ),
                    )
                    .pointerInput(Unit) { detectTapGestures { } }
                    .semantics {
                        contentDescription = "生成中，单品不可更换"
                    },
            )
        }
    }
}

/** 槽卡：照片加部位名一行，右上角小叉热区 44dp 视觉小圆。 */
@Composable
private fun TryOnSlotCell(
    slot: MatchSlot,
    item: TodayItem,
    demoIndex: Int,
    photoFileFor: (String) -> File? = { null },
    enabled: Boolean = true,
    onClick: () -> Unit = {},
    onRemove: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(
            WenwenTokens.Spacing.tinyGap,
        ),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(WenwenTokens.Radius.cardSmall)
                .background(colors.productCardBackground)
                .clickable(enabled = enabled) { onClick() }
                .semantics {
                    role = Role.Button
                    contentDescription =
                        "${slot.label}，${item.name}，点按换一件"
                    if (!enabled) disabled()
                },
        ) {
            val photoBitmap = if (demoIndex >= 0) {
                null
            } else {
                rememberItemPhoto(
                    item.photoHash, photoFileFor, PhotoVariant.List600,
                )
            }
            if (demoIndex >= 0) {
                Image(
                    painter = painterResource(demoItemRes(demoIndex)),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                        .padding(WenwenTokens.Spacing.tinyGap),
                )
            } else if (photoBitmap != null) {
                // 真实照片不变暗、不压遮罩，颜色留给衣服。
                Image(
                    bitmap = photoBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Canvas(
                    modifier = Modifier.fillMaxSize()
                        .padding(WenwenTokens.Spacing.compactGap),
                ) {
                    drawGarment(item.kind, garmentColor(item.colorTier))
                }
            }
            // 小叉：热区 44dp 贴右上角，视觉白圆小叉（定版图），
            // 点叉不穿这一件，不进换衣页。
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(WenwenTokens.Spacing.minTouchTarget)
                    .clickable(enabled = enabled) { onRemove() }
                    .semantics {
                        role = Role.Button
                        contentDescription = "不穿${slot.label}"
                        if (!enabled) disabled()
                    },
                contentAlignment = Alignment.TopEnd,
            ) {
                Box(
                    modifier = Modifier
                        .padding(
                            top = WenwenTokens.Spacing.tinyGap,
                            end = WenwenTokens.Spacing.tinyGap,
                        )
                        .size(WenwenTokens.TryOn.slotRemoveSize)
                        .clip(WenwenTokens.Radius.capsule)
                        .background(colors.surface),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "×",
                        style = WenwenTokens.Typography.body
                            .scaledContent(LocalContentFontScale.current),
                        color = colors.textPrimary,
                        maxLines = 1,
                    )
                }
            }
        }
        Text(
            slot.label,
            style = WenwenTokens.Typography.bodyStrong
                .scaledContent(LocalContentFontScale.current),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
                .height(WenwenTokens.TryOn.tryOnItemCellHeight),
        )
    }
}

/** 空槽：虚线框只留加号无文字，卡下仍是部位名，点按加回。 */
@Composable
private fun TryOnEmptySlotCell(
    slot: MatchSlot,
    enabled: Boolean = true,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(
            WenwenTokens.Spacing.tinyGap,
        ),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(WenwenTokens.Radius.cardSmall)
                .background(colors.accentSoft)
                .dashedSlotBorder(colors.accent)
                .clickable(enabled = enabled) { onClick() }
                .semantics {
                    role = Role.Button
                    contentDescription = "${slot.label}，空着，点按加一件"
                    if (!enabled) disabled()
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_plus),
                contentDescription = null,
                tint = colors.accentStrong,
                modifier = Modifier.size(WenwenTokens.Size.iconGrid),
            )
        }
        Text(
            slot.label,
            style = WenwenTokens.Typography.bodyStrong
                .scaledContent(LocalContentFontScale.current),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
                .height(WenwenTokens.TryOn.tryOnItemCellHeight),
        )
    }
}

/** 空槽虚线框，与搭配页空位同口径（虚线长短取 Match 令牌）。 */
private fun Modifier.dashedSlotBorder(
    color: androidx.compose.ui.graphics.Color,
): Modifier = drawBehind {
    drawRoundRect(
        color = color.copy(alpha = WenwenTokens.Alpha.dashedBorder),
        cornerRadius = CornerRadius(
            WenwenTokens.TryOn.slotCornerRadius.toPx(),
            WenwenTokens.TryOn.slotCornerRadius.toPx(),
        ),
        style = Stroke(
            width = WenwenTokens.TryOn.swapBorderWidth.toPx(),
            pathEffect = PathEffect.dashPathEffect(
                floatArrayOf(
                    WenwenTokens.Match.dashOnLength.toPx(),
                    WenwenTokens.Match.dashOffLength.toPx(),
                ),
            ),
        ),
    )
}

/** 演示单品图，只对应 demo-1 五件，顺序和网格一致。 */
private fun demoItemRes(index: Int): Int = when (index) {
    0 -> R.drawable.demo_item_coat
    1 -> R.drawable.demo_item_top
    2 -> R.drawable.demo_item_bottom
    3 -> R.drawable.demo_item_shoes
    else -> R.drawable.demo_item_bag
}

/** 选图后取显示文件名，导入匹配靠文件名里的请求编号对号。 */
private fun queryDisplayName(context: android.content.Context, uri: Uri): String? =
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) cursor.getString(index) else null
                } else {
                    null
                }
            }
    }.getOrNull()

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun TryOnLightPreview() {
    WenwenWardrobeTheme(darkTheme = false) {
        TryOnScreen(
            onBack = {},
            onNavigate = {},
            initialState = TryOnUiState.Content(demoTodayOutfits),
            isDemo = true,
        )
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun TryOnDarkPreview() {
    WenwenWardrobeTheme(darkTheme = true) {
        TryOnScreen(
            onBack = {},
            onNavigate = {},
            initialState = TryOnUiState.Content(demoTodayOutfits),
            isDemo = true,
        )
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun TryOnConfirmPreview() {
    WenwenWardrobeTheme(darkTheme = false) {
        TryOnScreen(
            onBack = {},
            onNavigate = {},
            initialState = TryOnUiState.Content(
                demoTodayOutfits.drop(1),
            ),
            isDemo = true,
        )
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun TryOnConfirmDarkPreview() {
    WenwenWardrobeTheme(darkTheme = true) {
        TryOnScreen(
            onBack = {},
            onNavigate = {},
            initialState = TryOnUiState.Content(
                demoTodayOutfits.drop(1),
            ),
            isDemo = true,
        )
    }
}
