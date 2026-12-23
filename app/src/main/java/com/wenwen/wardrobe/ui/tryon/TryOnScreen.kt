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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import com.wenwen.wardrobe.ui.lazy.WenwenLazyContentType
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalContentFontScale
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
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
 * 04 试穿页（Issue #438 单一动态状态区）：分段控件上身分解、
 * 单品自适应网格展示、一个动态状态与动作区。无底部导航。
 * 点生成立即乐观反馈正在发送，完成落库后自动切上身；
 * 状态文案不暴露后端，手动发送收进菜单与失败次动作。
 * 演示数据带演示标签。
 */
@Composable
fun TryOnScreen(
    onBack: () -> Unit,
    onNavigate: (WenwenRoute) -> Unit,
    /** 就穿这套进 21 定版，带当前套（换套后是当前套，不是初始套）。 */
    onFinalize: (TodayOutfit) -> Unit = { onNavigate(WenwenRoute.Finalize) },
    /** 点单品进详情，带单品 id。 */
    onOpenItem: (String) -> Unit = { onNavigate(WenwenRoute.ItemDetail) },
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
) {
    val colors = LocalWenwenColors.current
    val context = LocalContext.current
    val queueScope = rememberCoroutineScope()
    // 队列状态迁 ViewModel（Issue #346）：按拆分前 remember key 分两槽
    // 独立重置，IO 编排与协程作用域仍在本组合函数，行为零变化。
    val manualQueueVm = remember(manualQueue) { TryOnManualQueueViewModel() }
    val semiAutoVm = remember(semiAuto) { TryOnSemiAutoViewModel() }
    var currentOutfit by remember { mutableStateOf<TodayOutfit?>(null) }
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
                manualQueueVm.queueNotice = "试穿配置将在 7 天内过期，请尽快到隐私与数据" +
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
                    items = outfit.items.map { item ->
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
                    itemNames = outfit.items.map { it.name },
                    nowMillis = System.currentTimeMillis(),
                    itemIds = outfit.items.map { it.id },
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
                        "可以在隐私与数据里更换或删除。"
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
                // 未配置或已过期只直达隐私与数据配置区（Issue #402），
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
                            "去隐私与数据导入新配置文件，或手动发送。"
                    } else {
                        "还没配置好，照片没有发出去。" +
                            "去隐私与数据导入配置文件，或手动发送。"
                    }
                    onNavigate(WenwenRoute.PrivacySettings)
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
        queueScope.launch {
            val request = withContext(Dispatchers.IO) {
                queue.createRequest(
                    outfitId = outfit.id,
                    itemNames = outfit.items.map { it.name },
                    nowMillis = System.currentTimeMillis(),
                    itemIds = outfit.items.map { it.id },
                )
            }
            // 分享带本套真实单品照片（Issue #233），照片目录已登记
            // res/xml/file_paths.xml；缺图单品不带，文本里仍请附人物照。
            // 选图口径同半自动（Issue #272）：封面加细节/上身图，
            // 单品图至多 5 张，指令文本标注每张角度与省略张数。
            val selection = withContext(Dispatchers.IO) {
                TryOnPhotoSelection.select(
                    items = outfit.items.map { item ->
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
                onOpenItem = onOpenItem,
                onOutfitChanged = { currentOutfit = it },
                queueNotice = manualQueueVm.queueNotice,
                pageState = previewPageState ?: semiAutoVm.pageState,
                optimistic = previewOptimistic ?: semiAutoVm.optimistic,
                elapsedTickEnabled = semiAuto != null,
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
    }
}

@Composable
private fun TryOnHeader(
    onBack: () -> Unit,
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
        if (onShareManualQueue != null || onImportManualQueue != null) {
            Box {
                HeaderIconButton(
                    iconRes = R.drawable.ic_more,
                    description = "更多操作",
                    onClick = { menuOpen = true },
                )
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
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
    onFinalize: (TodayOutfit) -> Unit,
    onOpenItem: (String) -> Unit,
    onOutfitChanged: (TodayOutfit) -> Unit = {},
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
    onToggleFavorite: suspend (TodayOutfit, Boolean) -> String? = { _, _ -> null },
    generationAvailable: Boolean = false,
    onShareManualQueue: (() -> Unit)? = null,
    personPhotoFile: File? = null,
    hasPersonPhoto: Boolean = false,
    onPersonPhotoClick: (() -> Unit)? = null,
    onOpenFullscreen: (TryOnFullscreenSource) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    // Issue #188：分段恢复，生成中杀进程回来落可重试失败不永久转圈。
    var savedState by rememberSaveable(stateSaver = TryOnSavedStateSaver) {
        mutableStateOf(TryOnSavedState())
    }
    val controller = remember(state) {
        TryOnController(state.outfits, state.initialMode, state.initialGeneration).also {
            if (!savedState.isDefault) it.restoreSavedState(savedState)
        }
    }
    var version by remember(state) { mutableIntStateOf(0) }
    var swapping by remember(state) { mutableStateOf(false) }
    var generationJob by remember(state) { mutableStateOf<Job?>(null) }
    var toggleBusy by remember(state) { mutableStateOf(false) }
    var toggleError by remember(state) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    @Suppress("UNUSED_EXPRESSION")
    version
    LaunchedEffect(version, controller) {
        savedState = controller.snapshot()
    }
    val outfit = controller.current
    val generation = controller.generation
    SideEffect { onOutfitChanged(outfit) }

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

    // 完成自动切上身（Issue #438）：只在结果落库且本套能显示图后
    // 边沿触发一次；进页已完成不拽人，手动切回分解不反复拽回。
    val doneRecordId = pageState?.record?.takeIf {
        it.state == TryOnRemoteState.DONE &&
            (it.outfitId == null || it.outfitId == outfit.id)
    }?.id
    val doneKey = doneRecordId?.takeIf {
        importedResult?.first?.id == it || !outfit.tryOnPhotoHash.isNullOrBlank()
    } ?: importedResult?.first?.id
    var autoSwitchInitialized by remember(state) { mutableStateOf(false) }
    var lastAutoSwitchedKey by rememberSaveable(state) {
        mutableStateOf<String?>(null)
    }
    var previousAutoSwitchOutfitId by remember(state) {
        mutableStateOf<String?>(null)
    }
    LaunchedEffect(doneKey, outfit.id) {
        val outfitChanged = previousAutoSwitchOutfitId != null &&
            previousAutoSwitchOutfitId != outfit.id
        previousAutoSwitchOutfitId = outfit.id
        if (!autoSwitchInitialized) {
            autoSwitchInitialized = true
            if (doneKey != null) {
                lastAutoSwitchedKey = doneKey
                if (controller.mode == TryOnViewMode.ON_BODY) {
                    onResultSeen(doneKey)
                }
            }
            return@LaunchedEffect
        }
        // 换到已有旧结果的套不拽人，只认同套完成边沿。
        if (outfitChanged) {
            if (doneKey != null) lastAutoSwitchedKey = doneKey
            return@LaunchedEffect
        }
        if (doneKey != null && doneKey != lastAutoSwitchedKey) {
            lastAutoSwitchedKey = doneKey
            if (controller.mode == TryOnViewMode.EXPLODED) {
                controller.selectMode(TryOnViewMode.ON_BODY)
                version++
            }
            onResultSeen(doneKey)
        }
    }

    fun retryLegacyGeneration() {
        // 重试重新调用生成接口（Issue #170）：接口失败就保持失败，
        // 不延迟后假成功；取消后旧结果丢弃。
        controller.retryGeneration()
        version++
        val retryOutfit = controller.current
        generationJob?.cancel()
        generationJob = scope.launch {
            val result = try {
                withTimeout(TryOnGenerationState.TIMEOUT_SECONDS * 1000L) {
                    onGenerateTryOn(
                        TryOnGenerationRequest(
                            outfitId = retryOutfit.id,
                            itemIds = retryOutfit.items.map { it.id },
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
            if (controller.current.id == retryOutfit.id && controller.isGenerating) {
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
        TryOnSegmented(
            mode = controller.mode,
            onSelect = {
                controller.selectMode(it)
                version++
                // 手动切到上身看到图，清红点（Issue #438）。
                if (it == TryOnViewMode.ON_BODY && doneKey != null) {
                    onResultSeen(doneKey)
                }
            },
        )
        Spacer(modifier = Modifier.height(WenwenTokens.Spacing.compactGap))
        // 展示区占剩余高度：7 件以上在区内滚动，状态区与主按钮
        // 固定底部不被顶走（Issue #420 片 2）。
        TryOnDisplay(
            outfit = outfit,
            mode = controller.mode,
            isDemo = isDemo,
            hasPersonalPhoto = state.hasPersonalPhoto,
            useDemoPhoto = isDemo && outfit.id == "demo-1",
            photoFileFor = photoFileFor,
            tryOnPhotoFileFor = tryOnPhotoFileFor,
            importedResultFile = importedResult?.second,
            onOpenFullscreen = onOpenFullscreen,
            onItemClick = { item -> onOpenItem(item.id) },
            modifier = Modifier.weight(1f),
        )
        if (onPersonPhotoClick != null) {
            PersonPhotoRow(
                file = personPhotoFile,
                hasPhoto = hasPersonPhoto,
                onClick = onPersonPhotoClick,
            )
        }
        // 次级行：就穿这套、换一套、收藏压缩一行，触摸目标 44dp。
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SecondaryEntry(
                iconRes = R.drawable.ic_check,
                label = if (controller.confirmed) "已确认" else "就穿这套",
                description = if (controller.confirmed) {
                    "已确认，今天就穿这套"
                } else {
                    "就穿这套"
                },
                enabled = !controller.confirmed && !swapping && !controller.isGenerating,
                selected = controller.confirmed,
                onClick = { onFinalize(controller.current) },
                modifier = Modifier.weight(1f),
            )
            SecondaryEntry(
                iconRes = R.drawable.ic_replace,
                label = "换一套",
                description = "换一套搭配",
                enabled = controller.canSwap && !swapping &&
                    !controller.isGenerating && controller.outfitCount > 1,
                onClick = {
                    if (controller.currentIndexIsLast()) {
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
                modifier = Modifier.weight(1f),
            )
            SecondaryEntry(
                iconRes = if (controller.favorited) {
                    R.drawable.ic_bookmark_filled
                } else {
                    R.drawable.ic_bookmark
                },
                label = if (controller.favorited) "已收藏" else "收藏搭配",
                description = if (controller.favorited) {
                    "已收藏，点按取消收藏"
                } else {
                    "收藏这套搭配"
                },
                enabled = !toggleBusy,
                selected = controller.favorited,
                onClick = {
                    // 收藏落库成功才翻状态（Issue #233），重启保留。
                    if (!toggleBusy) {
                        toggleBusy = true
                        val target = !controller.favorited
                        val current = controller.current
                        scope.launch {
                            val error = try {
                                onToggleFavorite(current, target)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                "没存上，当前这套还在，可以再试一次。"
                            }
                            if (error == null) {
                                if (controller.current.id == current.id) {
                                    controller.setFavorited(target)
                                }
                                toggleError = null
                            } else {
                                toggleError = error
                            }
                            toggleBusy = false
                            version++
                        }
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }
        val notice = when {
            controller.confirmed && controller.isGenerating ->
                "已定版，正在生成上身效果…"
            controller.confirmed -> "已记录今天穿这套，明天再给你搭新的。"
            controller.swapExhausted -> "就这几套了，选一套喜欢的吧。"
            else -> null
        }
        // 单一动态状态区（Issue #438）：状态、主动作、次动作与
        // 临时提示一处承接，不再有三步细线、底部日志与结果行。
        TryOnStatusZone(
            model = statusModel,
            transientNotice = queueNotice ?: toggleError ?: notice,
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
            elapsedTickEnabled = elapsedTickEnabled,
        )
    }
}

/** 是否已换到最后一套。换完只提示，不再走换一套过渡。 */
private fun TryOnController.currentIndexIsLast(): Boolean =
    pageLabel.substringBefore(" /").toInt() >= outfitCount

/** 分段控件两段：上身、分解。外框高 32dp、选中胶囊 26dp；
 * 选中亮色蜜桃粉胶囊、暗色奶油胶囊，触摸区 44dp 不裁切。 */
@Composable
private fun TryOnSegmented(mode: TryOnViewMode, onSelect: (TryOnViewMode) -> Unit) {
    val colors = LocalWenwenColors.current
    val isDark = colors == WenwenTokens.darkColors
    Box(
        modifier = Modifier.fillMaxWidth().height(WenwenTokens.Spacing.minTouchTarget),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(WenwenTokens.TryOn.tryOnSegmentedHeight)
                .clip(WenwenTokens.Radius.capsule)
                .background(colors.surface),
        )
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.tinyGap),
        ) {
            TryOnViewMode.entries.forEach { entry ->
                val selected = entry == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelect(entry) }
                        .semantics {
                            role = Role.Button
                            this.selected = selected
                            contentDescription =
                                if (selected) "${entry.label}，已选中" else entry.label
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = WenwenTokens.Spacing.miniGap)
                            .height(WenwenTokens.TryOn.segmentedItemHeight)
                            .clip(WenwenTokens.Radius.capsule)
                            .then(
                                if (selected) {
                                    Modifier.background(
                                        if (isDark) colors.primaryButton else colors.accentPink.copy(alpha = WenwenTokens.Alpha.tryOnSegmentedAlpha),
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            entry.label,
                            style = WenwenTokens.Typography.styleTagChipText.copy(fontWeight = if (selected) {
                                    FontWeight.SemiBold
                                } else {
                                    FontWeight.Normal
                                }),
                            color = when {
                                selected && isDark -> colors.onPrimaryButton
                                selected -> colors.textPrimary
                                else -> colors.textSecondary
                            },
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 展示区（Issue #420 片 2 减法）：删分类胶囊、爱心、全屏、
 * 标题胶囊与外层大卡片嵌套。没有上身图时直接铺单品自适应
 * 网格，照片加一行小字名称；有上身图时整区只放试穿图，
 * 照片不变暗，演示标签保留明示。
 */
@Composable
private fun TryOnDisplay(
    outfit: TodayOutfit,
    mode: TryOnViewMode,
    isDemo: Boolean,
    hasPersonalPhoto: Boolean,
    useDemoPhoto: Boolean,
    photoFileFor: (String) -> File? = { null },
    tryOnPhotoFileFor: (String) -> File? = photoFileFor,
    importedResultFile: File? = null,
    onOpenFullscreen: (TryOnFullscreenSource) -> Unit = {},
    onItemClick: (TodayItem) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    // 上身图只认导入结果或已保存试穿照片（Issue #233），没有就不冒充。
    val importedBitmap = importedResultFile?.let { file ->
        rememberAsyncPhotoByFile(photoHash = null, file = file, variant = PhotoVariant.Main1600)
    }
    val tryOnBitmap = if (useDemoPhoto) {
        null
    } else {
        rememberItemPhoto(outfit.tryOnPhotoHash, tryOnPhotoFileFor)
    }
    val hasTryOnImage = useDemoPhoto || importedBitmap != null || tryOnBitmap != null
    val showImage = mode == TryOnViewMode.ON_BODY && hasTryOnImage
    Box(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = when {
                    showImage -> "试穿效果，共 ${outfit.items.size} 件单品"
                    hasPersonalPhoto -> "本套单品照片，共 ${outfit.items.size} 件"
                    else -> "本套单品照片，共 ${outfit.items.size} 件。" +
                        "还没有上身图，点上身试穿生成"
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
                    // 保比例完整显示不裁头脚（Issue #439），
                    // 留白区用 surface 衬底，照片不变暗。
                    .background(colors.surface)
                    .clickable { onOpenFullscreen(fullscreenSource) }
                    .semantics {
                        role = Role.Button
                        contentDescription = "试穿结果图，点按全屏查看"
                    },
            ) {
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
                // 视觉圆钮 32dp，深色半透明底托白图标。
                Box(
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
                    val photo = WenwenTokens.lightColors
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(WenwenTokens.Spacing.looseGap)
                            .clip(WenwenTokens.Radius.capsule)
                            .background(photo.accentPink.copy(alpha = WenwenTokens.Alpha.tryOnDisplayAlpha))
                            .padding(horizontal = WenwenTokens.Spacing.inlineGap, vertical = 1.dp)
                            .semantics { contentDescription = "演示数据" },
                    ) {
                        Text(
                            "演示",
                            style = WenwenTokens.Typography.labelLine,
                            color = photo.textSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        } else {
            TryOnItemGrid(
                items = outfit.items,
                useDemoPhoto = useDemoPhoto,
                photoFileFor = photoFileFor,
                onItemClick = onItemClick,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * 单品自适应网格（Issue #420 片 2）：行规则见 tryOnGridRows，
 * 5 件上行大图下行小图，7 件以上区内滚动三列小图。
 * 排列按外到内，同层保持搭配原序。
 */
@Composable
private fun TryOnItemGrid(
    items: List<TodayItem>,
    useDemoPhoto: Boolean,
    photoFileFor: (String) -> File? = { null },
    onItemClick: (TodayItem) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val sorted = sortedTryOnItems(items)
    // key 在排序前与单品绑定（Issue #385），空 id 不用排序后下标兜底。
    val keyedSorted = items.zip(tryOnItemKeys(items))
        .sortedBy { (item, _) -> tryOnLayerOrder(item.category) }
    // 演示图按原搭配顺序对应单品，排序后仍按 id 回找原下标，不串图。
    fun demoIndex(item: TodayItem): Int =
        items.indexOfFirst { it.id == item.id && it.id.isNotBlank() }
            .takeIf { it >= 0 } ?: items.indexOf(item)
    @Composable
    fun Cell(item: TodayItem, modifier: Modifier) {
        TryOnItemCell(
            item = item,
            index = demoIndex(item),
            useDemoPhoto = useDemoPhoto,
            photoFileFor = photoFileFor,
            onClick = { onItemClick(item) },
            modifier = modifier,
        )
    }
    val rows = tryOnGridRows(
        itemCount = sorted.size,
        hasOuter = sorted.any { it.category == com.wenwen.wardrobe.domain.model.Category.OUTERWEAR },
    )
    if (rows.isEmpty()) {
        // 7 件以上：展示区内滚动，状态区与主按钮固定底部。
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
            verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.looseGap),
        ) {
            items(
                keyedSorted,
                key = { (_, key) -> key },
                contentType = { WenwenLazyContentType.ITEM_CARD },
            ) { (item, _) ->
                Cell(item, Modifier.fillMaxWidth().aspectRatio(0.72f))
            }
        }
        return
    }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.looseGap),
    ) {
        var offset = 0
        rows.forEachIndexed { rowIndex, count ->
            val rowItems = sorted.subList(offset, offset + count)
            offset += count
            // 5 件上行大图、3 件有外层上行大图，行高权重拉开。
            val rowWeight = when {
                sorted.size == 5 && rowIndex == 0 -> 1.35f
                sorted.size == 3 && count == 1 -> 1.2f
                else -> 1f
            }
            Row(
                modifier = Modifier.weight(rowWeight),
                horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
            ) {
                rowItems.forEach { item ->
                    Cell(item, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

/** 单品格：照片加一行小字名称，长名省略号，不压胶囊不压条。 */
@Composable
private fun TryOnItemCell(
    item: TodayItem,
    index: Int,
    useDemoPhoto: Boolean,
    photoFileFor: (String) -> File? = { null },
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = modifier
            .clickable { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = item.name
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.tinyGap),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(WenwenTokens.Radius.cardSmall)
                .background(colors.productCardBackground),
        ) {
            val photoBitmap = if (useDemoPhoto) {
                null
            } else {
                rememberItemPhoto(item.photoHash, photoFileFor)
            }
            if (useDemoPhoto) {
                Image(
                    painter = painterResource(demoItemRes(index)),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(WenwenTokens.Spacing.tinyGap),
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
                Canvas(modifier = Modifier.fillMaxSize().padding(WenwenTokens.Spacing.compactGap)) {
                    drawGarment(item.kind, garmentColor(item.colorTier))
                }
            }
        }
        Text(
            item.name,
            style = WenwenTokens.Typography.labelLine
                .scaledContent(LocalContentFontScale.current),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().height(WenwenTokens.TryOn.tryOnItemCellHeight),
        )
    }
}

@Composable
private fun SecondaryEntry(
    @DrawableRes iconRes: Int,
    label: String,
    description: String,
    enabled: Boolean = true,
    selected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = modifier
            .height(WenwenTokens.Spacing.minTouchTarget)
            .clip(WenwenTokens.Radius.capsule)
            .clickable(enabled = enabled) { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = description
                if (selected) this.selected = true
            },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = if (enabled || selected) colors.textPrimary else colors.textSecondary,
            modifier = Modifier.size(WenwenTokens.TryOn.secondaryEntrySize),
        )
        Text(
            " $label",
            style = WenwenTokens.Typography.labelLine
                .scaledContent(LocalContentFontScale.current),
            color = if (enabled || selected) colors.textPrimary else colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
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
private fun TryOnExplodedPreview() {
    WenwenWardrobeTheme(darkTheme = false) {
        TryOnScreen(
            onBack = {},
            onNavigate = {},
            initialState = TryOnUiState.Content(
                demoTodayOutfits,
                initialMode = TryOnViewMode.EXPLODED,
            ),
            isDemo = true,
        )
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun TryOnExplodedDarkPreview() {
    WenwenWardrobeTheme(darkTheme = true) {
        TryOnScreen(
            onBack = {},
            onNavigate = {},
            initialState = TryOnUiState.Content(
                demoTodayOutfits,
                initialMode = TryOnViewMode.EXPLODED,
            ),
            isDemo = true,
        )
    }
}
