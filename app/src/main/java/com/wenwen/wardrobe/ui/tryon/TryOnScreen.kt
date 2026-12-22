package com.wenwen.wardrobe.ui.tryon

import android.content.Intent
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
import com.wenwen.wardrobe.data.tryon.TryOnConfigImport
import com.wenwen.wardrobe.data.tryon.TryOnPagePhase
import com.wenwen.wardrobe.data.tryon.TryOnPageState
import com.wenwen.wardrobe.data.tryon.TryOnPhotoPreparer
import com.wenwen.wardrobe.data.tryon.TryOnPhotoMarkers
import com.wenwen.wardrobe.data.tryon.TryOnPhotoSelection
import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.data.tryon.TryOnRemoteRecord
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
 * 04 试穿页（Issue #420 片 2 改版）：分段控件上身分解、
 * 单品自适应网格减法展示、状态一行加三步进度细线、
 * 全宽主按钮上身试穿、手动退路底部小字。无底部导航。
 * 状态与主按钮只认片 1 状态契约，生成中保留旧结果，
 * 失败给人话原因加再试一次。演示数据带演示标签。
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
) {
    val colors = LocalWenwenColors.current
    val context = LocalContext.current
    val queueScope = rememberCoroutineScope()
    var queueRequests by remember(manualQueue) { mutableStateOf<List<TryOnRequest>>(emptyList()) }
    var queueNotice by remember(manualQueue) { mutableStateOf<String?>(null) }
    var currentOutfit by remember { mutableStateOf<TodayOutfit?>(null) }
    LaunchedEffect(manualQueue) {
        if (manualQueue != null) {
            queueRequests = withContext(Dispatchers.IO) { manualQueue.requests() }
        }
    }
    fun reloadQueue() {
        val queue = manualQueue ?: return
        queueScope.launch {
            queueRequests = withContext(Dispatchers.IO) { queue.requests() }
        }
    }
    var semiRecords by remember(semiAuto) {
        mutableStateOf<List<TryOnRemoteRecord>>(emptyList())
    }
    // 本套页面状态契约（Issue #420 片 1）：状态行与主按钮的唯一来源，
    // 记录或当前套变化时重算，等待时长只在刷新时更新不做假进度。
    var pageState by remember(semiAuto) { mutableStateOf<TryOnPageState?>(null) }
    var showConsent by remember(semiAuto) { mutableStateOf(false) }
    var pendingSemiUpload by remember(semiAuto) { mutableStateOf(false) }
    // 人物照预览确认（Issue #437）：待确认新照只在内存，确认才落槽。
    var hasPersonPhoto by remember(semiAuto) { mutableStateOf(false) }
    var showPersonPreview by remember(semiAuto) { mutableStateOf(false) }
    var pendingPersonBytes by remember(semiAuto) {
        mutableStateOf<ByteArray?>(null)
    }
    var pendingPersonSuspect by remember(semiAuto) { mutableStateOf(false) }
    LaunchedEffect(semiAuto) {
        if (semiAuto != null) {
            semiRecords = withContext(Dispatchers.IO) { semiAuto.records() }
            hasPersonPhoto = withContext(Dispatchers.IO) {
                semiAuto.hasPersonPhoto()
            }
            // 到期前 7 天提醒（Issue #402）：只提示不阻断使用。
            val freshness = withContext(Dispatchers.IO) {
                semiAuto.configFreshness(System.currentTimeMillis())
            }
            if (freshness == TryOnConfigImport.ConfigFreshness.EXPIRING_SOON &&
                queueNotice == null
            ) {
                queueNotice = "试穿配置将在 7 天内过期，请尽快到隐私与数据" +
                    "导入新配置文件。提醒期间仍可正常使用。"
            }
        }
    }
    LaunchedEffect(semiAuto, semiRecords, queueRequests, currentOutfit?.id) {
        val semi = semiAuto
        val outfitId = currentOutfit?.id
        pageState = if (semi != null && outfitId != null) {
            withContext(Dispatchers.IO) {
                semi.pageStateForOutfit(outfitId, System.currentTimeMillis())
            }
        } else {
            null
        }
    }
    fun reloadSemi() {
        val semi = semiAuto ?: return
        queueScope.launch {
            semiRecords = withContext(Dispatchers.IO) { semi.records() }
            reloadQueue()
        }
    }
    suspend fun refreshSemiNow(manual: Boolean) {
        val semi = semiAuto ?: return
        run {
            val outcomes = withContext(Dispatchers.IO) {
                semi.refreshAll(System.currentTimeMillis(), manual = manual)
            }
            if (manual) {
                queueNotice = outcomes.lastOrNull()?.let {
                    when (it) {
                        is TryOnSemiAutoController.Outcome.Ok -> it.message
                        is TryOnSemiAutoController.Outcome.Failed -> it.message
                    }
                } ?: "现在没有排队中的半自动请求。"
            } else {
                outcomes.filterIsInstance<TryOnSemiAutoController.Outcome.Ok>()
                    .lastOrNull()?.let { queueNotice = it.message }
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
    val hasActiveSemi = semiRecords.any {
        it.state.isActive || it.ackPending || it.cancelUnconfirmed
    }
    LaunchedEffect(semiAuto, hasActiveSemi) {
        if (semiAuto == null || !hasActiveSemi) return@LaunchedEffect
        while (true) {
            delay(semiAuto.nextPollDelayMillis())
            // 等这一轮刷新真正完成再排下一轮，不积压刷新任务，
            // 退避按整轮结果更新。
            refreshSemiNow(manual = false)
        }
    }
    fun startSemiUpload() {
        val semi = semiAuto ?: return
        val queue = manualQueue
        val outfit = currentOutfit
        if (queue == null || outfit == null) {
            queueNotice = "先选一套搭配，再发给 Marley 生成。"
            return
        }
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
                val state = withContext(Dispatchers.IO) {
                    semi.pageStateForOutfit(
                        outfit.id, System.currentTimeMillis(),
                    )
                }
                queueNotice = "这套已经在队列里了：${state.statusLabel}，" +
                    "没有重复发送。"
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
                queueNotice = "这套有一条还没发出去的请求 ${active.id}，" +
                    "先点状态行刷新看状态，或取消它再重新发。"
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
                queueNotice = "这套搭配还没有真实单品照片，没法上传排队。" +
                    "先录入真实照片，或改走手动转发。"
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
                )
            }
            val dropped = selection.droppedDetailCount + selection.droppedCoverCount
            val dropNote = if (dropped > 0) {
                "这次带了 ${itemPairs.size} 张单品图（封面优先），" +
                    "有 $dropped 张角度图因张数上限没带上。"
            } else {
                ""
            }
            queueNotice = when (outcome) {
                is TryOnSemiAutoController.Outcome.Ok -> outcome.message + dropNote
                is TryOnSemiAutoController.Outcome.Failed ->
                    outcome.message + dropNote +
                        "也可以点底部手动发给 Marley。"
            }
            reloadSemi()
        }
    }
    val personPhotoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        val semi = semiAuto
        if (uri == null || semi == null) {
            pendingSemiUpload = false
            return@rememberLauncherForActivityResult
        }
        queueScope.launch {
            val bytes = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use {
                    TryOnPhotoPreparer.prepareStream(it)
                }
            }
            if (bytes == null) {
                queueNotice = "这张人物照读不出来，换一张再试。"
                pendingSemiUpload = false
                return@launch
            }
            // 先预览确认再落槽（Issue #437），取消保留旧照。
            pendingPersonBytes = bytes
            pendingPersonSuspect = isSuspectedScreenshotName(
                queryDisplayName(context, uri) ?: uri.lastPathSegment,
            )
            showPersonPreview = true
        }
    }
    fun confirmPendingPersonPhoto() {
        val semi = semiAuto ?: return
        val bytes = pendingPersonBytes ?: return
        queueScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                semi.savePersonPhoto(bytes)
            }
            pendingPersonBytes = null
            pendingPersonSuspect = false
            showPersonPreview = false
            when (outcome) {
                is TryOnSemiAutoController.Outcome.Ok -> {
                    hasPersonPhoto = true
                    queueNotice = outcome.message +
                        "可以在隐私与数据里更换或删除。"
                    if (pendingSemiUpload) {
                        pendingSemiUpload = false
                        startSemiUpload()
                    }
                }
                is TryOnSemiAutoController.Outcome.Failed -> {
                    queueNotice = outcome.message
                    pendingSemiUpload = false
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
                    val state = withContext(Dispatchers.IO) {
                        semi.pageStateForOutfit(
                            outfit.id, System.currentTimeMillis(),
                        )
                    }
                    queueNotice = "这套已经在队列里了：${state.statusLabel}，" +
                        "没有重复发送。"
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
                    queueNotice = if (
                        freshness == TryOnConfigImport.ConfigFreshness.EXPIRED
                    ) {
                        "试穿配置已过期，照片没有发出去。去隐私与数据导入新配置文件，" +
                            "或改走手动转发。"
                    } else {
                        "试穿队列还没配置好，照片没有发出去。去隐私与数据导入配置文件，" +
                            "或改走手动转发。"
                    }
                    onNavigate(WenwenRoute.PrivacySettings)
                }
                !consented -> showConsent = true
                !hasPerson -> {
                    pendingSemiUpload = true
                    queueNotice = "先选一张人物照，选好就发到队列排队。"
                    personPhotoLauncher.launch("image/*")
                }
                else -> startSemiUpload()
            }
        }
    }
    fun cancelSemi() {
        val semi = semiAuto ?: return
        val active = pageState?.record?.takeIf {
            it.state.isActive || it.cancelUnconfirmed
        } ?: semiRecords.lastOrNull {
            it.outfitId == currentOutfit?.id &&
                (it.state.isActive || it.cancelUnconfirmed)
        }
        if (active == null) {
            queueNotice = "现在没有可以取消的排队请求。"
            return
        }
        queueScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                semi.cancel(active.id, System.currentTimeMillis())
            }
            queueNotice = when (outcome) {
                is TryOnSemiAutoController.Outcome.Ok -> outcome.message
                is TryOnSemiAutoController.Outcome.Failed -> outcome.message
            }
            reloadSemi()
        }
    }
    if (showPersonPreview && semiAuto != null) {
        PersonPhotoPreviewDialog(
            currentFile = semiAuto.personPhotoFile(),
            pendingBytes = pendingPersonBytes,
            suspectedScreenshot = pendingPersonSuspect,
            onReselect = {
                pendingPersonBytes = null
                pendingPersonSuspect = false
                showPersonPreview = false
                personPhotoLauncher.launch("image/*")
            },
            onConfirm = { confirmPendingPersonPhoto() },
            onDismiss = {
                pendingPersonBytes = null
                pendingPersonSuspect = false
                showPersonPreview = false
                pendingSemiUpload = false
            },
        )
    }
    if (showConsent) {
        TryOnConsentDialog(
            onAgree = {
                showConsent = false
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
                            pendingSemiUpload = true
                            queueNotice = "已同意。先选一张人物照，选好就发到队列排队。"
                            personPhotoLauncher.launch("image/*")
                        }
                    }
                }
            },
            onDismiss = {
                showConsent = false
                queueNotice = "没有同意上传，照片没有发出去。可以点底部手动发给 Marley。"
            },
        )
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        val queue = manualQueue
        if (uri == null || queue == null) return@rememberLauncherForActivityResult
        queueScope.launch {
            val (outcome, frequency) = withContext(Dispatchers.IO) {
                val displayName = queryDisplayName(context, uri)
                val extension = context.contentResolver.getType(uri)
                    ?.substringAfterLast('/')
                    ?.replace("jpeg", "jpg")
                val result = queue.importResult(displayName, extension) {
                    context.contentResolver.openInputStream(uri)
                }
                result to queue.frequency(System.currentTimeMillis())
            }
            queueNotice = when (outcome) {
                is TryOnManualQueueController.ImportOutcome.Done -> {
                    val how = if (outcome.viaFileNameId) {
                        "已按文件名编号对上号"
                    } else {
                        "文件名没有请求编号，已挂到最近一条排队请求"
                    }
                    val writebackNote = when (val writeback = outcome.writeback) {
                        is TryOnWritebackResult.Linked -> "已挂到这套搭配上。"
                        is TryOnWritebackResult.SavedNotLinked -> writeback.message
                        is TryOnWritebackResult.Failed -> writeback.message
                    }
                    "已导入试穿结果 ${outcome.request.id}，$how，状态已完成。" +
                        writebackNote + frequency.summaryText()
                }
                is TryOnManualQueueController.ImportOutcome.Rejected -> outcome.message
            }
            reloadQueue()
        }
    }
    fun shareManualQueueRequest() {
        val queue = manualQueue ?: return
        val outfit = currentOutfit
        if (outfit == null) {
            queueNotice = "先选一套搭配，再发给 Marley 生成。"
            return
        }
        queueScope.launch {
            val (request, frequency) = withContext(Dispatchers.IO) {
                val created = queue.createRequest(
                    outfitId = outfit.id,
                    itemNames = outfit.items.map { it.name },
                    nowMillis = System.currentTimeMillis(),
                    itemIds = outfit.items.map { it.id },
                )
                created to queue.frequency(System.currentTimeMillis())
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
                queueNotice = "已建试穿请求 ${request.id}，状态排队中。" +
                    "请在分享面板把指令发出去，再转发进 Marley 旁聊；" +
                    "Marley 不在线时请求停在排队中。" +
                    frequency.summaryText()
            } catch (e: Exception) {
                queueNotice = "已建试穿请求 ${request.id}，状态排队中，但没有可用的分享应用。" +
                    "换个应用再试，或稍后再发。"
            }
            reloadQueue()
        }
    }
    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.pageBackground)
            // 沉浸铺满后标题避开状态栏和挖孔，底色照常铺到顶（与今日/搭配页同口径，Issue #142）
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                ),
            )
            // 本页按设计图量测：361dp 宽内容区约 335dp，左右边距 13dp（全局令牌 20dp 不动）
            .padding(horizontal = 13.dp)
            .padding(bottom = navigationBarBottom + 4.dp),
    ) {
        TryOnHeader(
            onBack = onBack,
            // 更多菜单只留导入试穿结果（Issue #420 片 2）：收藏、
            // 手动分享、队列上传、刷新、取消、状态频率灰字全部移出，
            // 分别由次级行、底部手动退路、主按钮与状态行承担。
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
                queueNotice = queueNotice,
                pageState = pageState,
                onPrimaryTryOn = if (semiAuto != null) {
                    { requestSemiUpload() }
                } else {
                    null
                },
                onRefreshQueue = if (semiAuto != null) {
                    { refreshSemi(manual = true) }
                } else {
                    null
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
                onShareManualQueue = if (manualQueue != null) {
                    { shareManualQueueRequest() }
                } else {
                    null
                },
                personPhotoFile = semiAuto?.personPhotoFile(),
                hasPersonPhoto = hasPersonPhoto,
                onPersonPhotoClick = if (semiAuto != null) {
                    {
                        if (hasPersonPhoto) {
                            pendingPersonBytes = null
                            showPersonPreview = true
                        } else {
                            personPhotoLauncher.launch("image/*")
                        }
                    }
                } else {
                    null
                },
                importedResult = manualQueue?.let { queue ->
                    queueRequests
                        .filter {
                            it.outfitId == currentOutfit?.id &&
                                it.status == TryOnRequestStatus.DONE
                        }
                        .maxByOrNull { it.createdAtMillis }
                        ?.let { request -> queue.resultFile(request)?.let { request to it } }
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun TryOnHeader(
    onBack: () -> Unit,
    onImportManualQueue: (() -> Unit)? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    WenwenSecondaryHeader(
        title = "虚拟试穿",
        subtitle = "AI 生成示意 · 上身效果仅供参考",
        onBack = onBack,
        parentMargin = 13.dp,
    ) {
        if (onImportManualQueue != null) {
            Box {
                HeaderIconButton(
                    iconRes = R.drawable.ic_more,
                    description = "更多操作",
                    onClick = { menuOpen = true },
                )
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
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
            modifier = Modifier.size(18.dp),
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

    // 状态行与主按钮只认片 1 状态契约（Issue #420 片 2）；
    // 旧自动生成通道的生成中与失败只在队列没有活动单时叠加展示，
    // 不再有静态文案冒充真实状态。
    val queueActive = pageState?.phase == TryOnPagePhase.QUEUED ||
        pageState?.phase == TryOnPagePhase.GENERATING
    val legacyGenerating = generation is TryOnGenerationState.Generating && !queueActive
    val legacyFailed = generation as? TryOnGenerationState.Failed
    val statusText = when {
        legacyGenerating -> if ((generation as TryOnGenerationState.Generating).showSlowHint) {
            "还在生成，稍等一下…"
        } else {
            "生成中"
        }
        legacyFailed != null && !queueActive &&
            pageState?.phase != TryOnPagePhase.FAILED -> legacyFailed.message
        else -> pageState?.statusLabel ?: "可以发给 Marley 生成"
    }
    val primary = when {
        legacyGenerating -> TryOnPrimaryAction(
            label = "生成中…",
            subtitle = "走队列生成，约几分钟",
            enabled = false,
        )
        legacyFailed != null && !queueActive &&
            pageState?.phase != TryOnPagePhase.FAILED -> TryOnPrimaryAction(
            label = "再试一次",
            subtitle = "重新发到队列生成",
            enabled = true,
        )
        else -> tryOnPrimaryAction(pageState)
    }
    val progressStep = if (legacyGenerating) 1 else tryOnProgressStep(pageState)
    val showCancel = tryOnCanCancel(pageState) || legacyGenerating
    val showRefresh = onRefreshQueue != null || queueActive || legacyGenerating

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
            },
        )
        Spacer(modifier = Modifier.height(8.dp))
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
        if (notice != null) {
            Text(
                notice,
                style = WenwenTokens.Typography.labelLine,
                color = colors.textSecondary,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (toggleError != null) {
            Text(
                toggleError.orEmpty(),
                style = WenwenTokens.Typography.labelLine,
                color = colors.textSecondary,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        // 状态一行：真实状态加等待时长，刷新图标与取消并排右端。
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = WenwenTokens.Spacing.minTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(
                        if (queueActive || legacyGenerating) {
                            colors.accentCamel
                        } else {
                            colors.accentPink
                        },
                    ),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                statusText,
                style = WenwenTokens.Typography.body.copy(lineHeight = 18.sp)
                    .scaledContent(LocalContentFontScale.current),
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (showRefresh) {
                HeaderIconButton(
                    iconRes = R.drawable.ic_update,
                    description = "刷新试穿队列",
                    onClick = { onRefreshQueue?.invoke() },
                )
            }
            if (showCancel) {
                Box(
                    modifier = Modifier
                        .height(WenwenTokens.Spacing.minTouchTarget)
                        .clip(WenwenTokens.Radius.capsule)
                        .clickable {
                            if (tryOnCanCancel(pageState)) {
                                onCancelQueue?.invoke()
                            } else {
                                generationJob?.cancel()
                                generationJob = null
                                controller.cancelGeneration()
                                version++
                            }
                        }
                        .semantics {
                            role = Role.Button
                            contentDescription = "取消排队请求"
                        }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "取消",
                        style = WenwenTokens.Typography.body.copy(lineHeight = 18.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
        if (progressStep != null) {
            TryOnProgress(step = progressStep)
            Spacer(modifier = Modifier.height(8.dp))
        }
        TryOnPrimaryButton(
            action = primary,
            onClick = {
                when {
                    legacyFailed != null && !queueActive &&
                        pageState?.phase != TryOnPagePhase.FAILED &&
                        generationAvailable -> retryLegacyGeneration()
                    onPrimaryTryOn != null -> onPrimaryTryOn()
                    onShareManualQueue != null -> onShareManualQueue()
                    else -> Unit
                }
            },
        )
        // 手动退路降为底部小字（Issue #420 片 2），触摸目标 44dp。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(WenwenTokens.Spacing.minTouchTarget)
                .clip(WenwenTokens.Radius.capsule)
                .clickable(enabled = onShareManualQueue != null) {
                    onShareManualQueue?.invoke()
                }
                .semantics {
                    role = Role.Button
                    contentDescription = "手动发给 Marley，队列不可用时"
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "手动发给 Marley（队列不可用时）",
                style = WenwenTokens.Typography.labelLine
                    .scaledContent(LocalContentFontScale.current),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (queueNotice != null) {
            Text(
                queueNotice,
                style = WenwenTokens.Typography.labelLine,
                color = colors.textSecondary,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (importedResult != null) {
            Spacer(modifier = Modifier.height(8.dp))
            ImportedResultRow(request = importedResult.first, file = importedResult.second)
        }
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
                .height(32.dp)
                .clip(WenwenTokens.Radius.capsule)
                .background(colors.surface),
        )
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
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
                            .padding(horizontal = 3.dp)
                            .height(26.dp)
                            .clip(WenwenTokens.Radius.capsule)
                            .then(
                                if (selected) {
                                    Modifier.background(
                                        if (isDark) colors.primaryButton else colors.accentPink.copy(alpha = 0.55f),
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            entry.label,
                            style = WenwenTokens.Typography.body.copy(
                                lineHeight = 18.sp,
                                fontWeight = if (selected) {
                                    FontWeight.SemiBold
                                } else {
                                    FontWeight.Normal
                                },
                            ),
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
    onItemClick: (TodayItem) -> Unit = {},
    modifier: Modifier = Modifier,
) {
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
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(WenwenTokens.Radius.cardLarge),
            ) {
                when {
                    useDemoPhoto -> Image(
                        painter = painterResource(R.drawable.demo_tryon_hero),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    importedBitmap != null -> Image(
                        bitmap = importedBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    tryOnBitmap != null -> Image(
                        bitmap = tryOnBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (isDemo) {
                    val photo = WenwenTokens.lightColors
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                            .clip(WenwenTokens.Radius.capsule)
                            .background(photo.accentPink.copy(alpha = 0.40f))
                            .padding(horizontal = 6.dp, vertical = 1.dp)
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
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
        verticalArrangement = Arrangement.spacedBy(10.dp),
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
                horizontalArrangement = Arrangement.spacedBy(12.dp),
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
        verticalArrangement = Arrangement.spacedBy(4.dp),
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
                    modifier = Modifier.fillMaxSize().padding(4.dp),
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
                Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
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
            modifier = Modifier.fillMaxWidth().height(18.dp),
        )
    }
}

/** 三步进度细线：已发送、生成中、结果就绪，不编百分比。 */
@Composable
private fun TryOnProgress(step: Int) {
    val colors = LocalWenwenColors.current
    val labels = listOf("已发送", "生成中", "结果就绪")
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        verticalAlignment = Alignment.Top,
    ) {
        labels.forEachIndexed { index, label ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(56.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(WenwenTokens.Radius.capsule)
                        .then(
                            when {
                                index < step -> Modifier.background(colors.accentCamel)
                                index == step -> Modifier
                                    .background(colors.surface)
                                    .border(2.dp, colors.accentCamel, WenwenTokens.Radius.capsule)
                                else -> Modifier
                                    .background(colors.surface)
                                    .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule)
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        index < step -> Icon(
                            painter = painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            tint = WenwenTokens.lightColors.onPrimaryButton,
                            modifier = Modifier.size(12.dp),
                        )
                        index == step -> Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(WenwenTokens.Radius.capsule)
                                .background(colors.accentCamel),
                        )
                        else -> Unit
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    label,
                    style = WenwenTokens.Typography.labelLine,
                    color = if (index <= step) colors.textPrimary else colors.textSecondary,
                    maxLines = 1,
                )
            }
            if (index < labels.lastIndex) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 9.dp)
                        .height(2.dp)
                        .background(
                            if (index < step) colors.accentCamel else colors.iconBackground,
                        ),
                )
            }
        }
    }
}

/** 全宽主按钮：标题加副文案，禁用态同几何占位不跳布局。 */
@Composable
private fun TryOnPrimaryButton(
    action: TryOnPrimaryAction,
    onClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(WenwenTokens.Size.primaryButtonHeight)
            .clip(WenwenTokens.Radius.capsule)
            .background(
                if (action.enabled) {
                    colors.accentCamel
                } else {
                    colors.accentCamel.copy(alpha = 0.45f)
                },
            )
            .clickable(enabled = action.enabled) { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = action.label
                if (!action.enabled) selected = false
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                action.label,
                style = WenwenTokens.Typography.body.copy(
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                ).scaledContent(LocalContentFontScale.current),
                color = WenwenTokens.lightColors.onPrimaryButton,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                action.subtitle,
                style = WenwenTokens.Typography.labelLine
                    .scaledContent(LocalContentFontScale.current),
                color = WenwenTokens.lightColors.onPrimaryButton.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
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
            modifier = Modifier.size(16.dp),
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

/** 已导入结果图一行：缩略图加请求编号和状态，只在导入完成后出现。 */
@Composable
private fun ImportedResultRow(request: TryOnRequest, file: File) {
    val colors = LocalWenwenColors.current
    val bitmap = rememberAsyncPhotoByFile(
        photoHash = null,
        file = file,
        variant = PhotoVariant.List600,
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 固定 72dp 图片槽位：加载中、失败与成功同几何，不跳行（Issue #190）。
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.photoBackdrop),
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "已导入的试穿结果图",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_dress),
                    contentDescription = "试穿结果图加载中",
                    tint = colors.accentCamel,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
        Column {
            Text(
                "已导入试穿结果",
                style = WenwenTokens.Typography.body.copy(
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.textPrimary,
            )
            Text(
                "${request.id} · ${request.status.label}",
                style = WenwenTokens.Typography.labelLine,
                color = colors.textSecondary,
            )
        }
    }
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
