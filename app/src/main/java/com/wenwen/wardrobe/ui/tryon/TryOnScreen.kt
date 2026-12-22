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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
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
import com.wenwen.wardrobe.ui.components.WenwenChip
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
 * 04 试穿页，全 App 的风格锚点。对齐 visual-baseline/v0.1.0 试穿页亮暗基准图：
 * 居中标题、分段控件上身分解、真人大图、5 件单品横条、
 * 就穿这套和换一套双按钮、收藏次级入口。无底部导航。
 * 分段切换只换大图区，单品横条不变；真人试穿只在定版时生成，
 * 生成中保留旧图和进度文案，失败保留分解视图加重试。演示数据带演示标签。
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
    var showConsent by remember(semiAuto) { mutableStateOf(false) }
    var pendingSemiUpload by remember(semiAuto) { mutableStateOf(false) }
    LaunchedEffect(semiAuto) {
        if (semiAuto != null) {
            semiRecords = withContext(Dispatchers.IO) { semiAuto.records() }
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
                    "先点刷新试穿队列看状态，或取消它再重新发。"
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
                val prepared = itemPairs.mapNotNull { (pick, file) ->
                    TryOnPhotoPreparer.prepareFile(file)?.let { bytes ->
                        bytes to TryOnPhotoMarkers.itemSourceKey(pick.itemId, pick.isCover)
                    }
                }
                semi.upload(
                    request = request,
                    personJpeg = person,
                    itemJpegs = prepared.map { it.first },
                    nowMillis = System.currentTimeMillis(),
                    itemSourceKeys = prepared.map { it.second },
                    expectedPhotoEpoch = expectedPhotoEpoch,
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
                        "也可以点「发给 Marley 生成」手动转发。"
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
            val savedMessage = withContext(Dispatchers.IO) {
                val bytes = context.contentResolver.openInputStream(uri)?.use {
                    TryOnPhotoPreparer.prepareStream(it)
                }
                if (bytes != null) {
                    when (val outcome = semi.savePersonPhoto(bytes)) {
                        is TryOnSemiAutoController.Outcome.Ok -> outcome.message
                        is TryOnSemiAutoController.Outcome.Failed -> outcome.message
                    }
                } else {
                    null
                }
            }
            if (savedMessage == null) {
                queueNotice = "这张人物照读不出来，换一张再试。"
                pendingSemiUpload = false
                return@launch
            }
            queueNotice = savedMessage + "可以在隐私与数据里更换或删除。"
            if (pendingSemiUpload) {
                pendingSemiUpload = false
                startSemiUpload()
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
        val active = semiRecords.lastOrNull { it.state.isActive || it.cancelUnconfirmed }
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
                queueNotice = "没有同意上传，照片没有发出去。可以点「发给 Marley 生成」手动转发。"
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
                context.startActivity(Intent.createChooser(send, "发给 Marley 生成"))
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
            .verticalScroll(rememberScrollState())
            // 本页按设计图量测：361dp 宽内容区约 335dp，左右边距 13dp（全局令牌 20dp 不动）
            .padding(horizontal = 13.dp)
            // 纵向预算 361x800：顶栏52+分段44+间距6+大图430+搭配行44
            // +横条116+间距10+双按钮48+间距2+次级44+底留白4=800，次级入口首屏全露
            .padding(bottom = navigationBarBottom + 4.dp),
    ) {
        TryOnHeader(
            onBack = onBack,
            onNavigate = onNavigate,
            manualQueueEnabled = manualQueue != null,
            frequencyLabel = manualQueue?.let {
                TryOnManualQueue.frequency(queueRequests, System.currentTimeMillis())
                    .summaryText()
            },
            onShareManualQueue = { shareManualQueueRequest() },
            onImportManualQueue = { importLauncher.launch("image/*") },
            semiAutoEnabled = semiAuto != null,
            semiStatusLabel = semiRecords.maxByOrNull { it.updatedAtMillis }
                ?.let { "试穿队列：${it.state.label}" },
            hasActiveSemi = hasActiveSemi,
            onSemiUpload = { requestSemiUpload() },
            onSemiRefresh = { refreshSemi(manual = true) },
            onSemiCancel = { cancelSemi() },
        )
        when (val state = initialState) {
            TryOnUiState.Empty -> WenwenEmptyState(
                title = "还没有可以试穿的搭配",
                message = "先去搭配页选几件衣服，定版后就能看上身效果。",
                actionLabel = "去搭配看看",
                onAction = { onNavigate(WenwenRoute.Match) },
            )
            is TryOnUiState.Content -> TryOnContent(
                state = state,
                isDemo = isDemo,
                onGenerateTryOn = onGenerateTryOn,
                onNavigate = onNavigate,
                onFinalize = onFinalize,
                onOpenItem = onOpenItem,
                onOutfitChanged = { currentOutfit = it },
                queueNotice = queueNotice,
                photoFileFor = photoFileFor,
                tryOnPhotoFileFor = tryOnPhotoFileFor,
                onToggleFavorite = onToggleFavorite,
                onToggleLike = onToggleLike,
                generationAvailable = generationAvailable,
                onShareManualQueue = if (manualQueue != null) {
                    { shareManualQueueRequest() }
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
            )
        }
    }
}

@Composable
private fun TryOnHeader(
    onBack: () -> Unit,
    onNavigate: (WenwenRoute) -> Unit,
    manualQueueEnabled: Boolean = false,
    frequencyLabel: String? = null,
    onShareManualQueue: () -> Unit = {},
    onImportManualQueue: () -> Unit = {},
    semiAutoEnabled: Boolean = false,
    semiStatusLabel: String? = null,
    hasActiveSemi: Boolean = false,
    onSemiUpload: () -> Unit = {},
    onSemiRefresh: () -> Unit = {},
    onSemiCancel: () -> Unit = {},
) {
    var menuOpen by remember { mutableStateOf(false) }
    WenwenSecondaryHeader(
        title = "虚拟试穿",
        subtitle = "AI 生成示意 · 上身效果仅供参考",
        onBack = onBack,
        parentMargin = 13.dp,
    ) {
        Box {
                HeaderIconButton(
                    iconRes = R.drawable.ic_more,
                    description = "更多操作",
                    onClick = { menuOpen = true },
                )
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("收藏搭配") },
                        onClick = {
                            menuOpen = false
                            onNavigate(WenwenRoute.Favorites)
                        },
                    )
                    if (manualQueueEnabled) {
                        DropdownMenuItem(
                            text = { Text("发给 Marley 生成") },
                            onClick = {
                                menuOpen = false
                                onShareManualQueue()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("导入试穿结果") },
                            onClick = {
                                menuOpen = false
                                onImportManualQueue()
                            },
                        )
                        if (semiAutoEnabled) {
                            DropdownMenuItem(
                                text = { Text("上传队列发给 Marley") },
                                onClick = {
                                    menuOpen = false
                                    onSemiUpload()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("刷新试穿队列") },
                                onClick = {
                                    menuOpen = false
                                    onSemiRefresh()
                                },
                            )
                            if (hasActiveSemi) {
                                DropdownMenuItem(
                                    text = { Text("取消排队请求") },
                                    onClick = {
                                        menuOpen = false
                                        onSemiCancel()
                                    },
                                )
                            }
                            if (semiStatusLabel != null) {
                                DropdownMenuItem(
                                    text = { Text(semiStatusLabel) },
                                    onClick = { menuOpen = false },
                                    enabled = false,
                                )
                            }
                        }
                        if (frequencyLabel != null) {
                            DropdownMenuItem(
                                text = { Text(frequencyLabel) },
                                // 频率行只展示，点按关菜单；enabled=false 时不会触发。
                                onClick = { menuOpen = false },
                                enabled = false,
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
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun TryOnContent(
    state: TryOnUiState.Content,
    isDemo: Boolean,
    onGenerateTryOn: suspend (TryOnGenerationRequest) -> TryOnGenerationResult,
    onNavigate: (WenwenRoute) -> Unit,
    onFinalize: (TodayOutfit) -> Unit,
    onOpenItem: (String) -> Unit,
    onOutfitChanged: (TodayOutfit) -> Unit = {},
    queueNotice: String? = null,
    importedResult: Pair<TryOnRequest, File>? = null,
    photoFileFor: (String) -> File? = { null },
    tryOnPhotoFileFor: (String) -> File? = photoFileFor,
    onToggleFavorite: suspend (TodayOutfit, Boolean) -> String? = { _, _ -> null },
    onToggleLike: suspend (TodayOutfit, Boolean) -> String? = { _, _ -> null },
    generationAvailable: Boolean = false,
    onShareManualQueue: (() -> Unit)? = null,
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
    var immersive by remember(state) { mutableStateOf(false) }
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

    Column {
        if (!immersive) {
            TryOnSegmented(
                mode = controller.mode,
                onSelect = {
                    controller.selectMode(it)
                    version++
                },
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
        TryOnHero(
            outfit = outfit,
            mode = controller.mode,
            generation = generation,
            pageLabel = controller.pageLabel,
            liked = controller.liked,
            immersive = immersive,
            isDemo = isDemo,
            hasPersonalPhoto = state.hasPersonalPhoto,
            useDemoPhoto = isDemo && outfit.id == "demo-1",
            photoFileFor = photoFileFor,
            tryOnPhotoFileFor = tryOnPhotoFileFor,
            importedResultFile = importedResult?.second,
            onItemClick = { item -> onOpenItem(item.id) },
            onFullscreenClick = { immersive = !immersive },
            onLikeClick = {
                // 喜欢落库成功才翻状态（Issue #233），失败明示可重试。
                if (!toggleBusy) {
                    toggleBusy = true
                    val target = !controller.liked
                    val current = controller.current
                    scope.launch {
                        val error = try {
                            onToggleLike(current, target)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            "没存上，当前这套还在，可以再试一次。"
                        }
                        if (error == null) {
                            if (controller.current.id == current.id) {
                                controller.setLiked(target)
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
            onCancelGeneration = {
                generationJob?.cancel()
                generationJob = null
                controller.cancelGeneration()
                version++
            },
        )
        if (generation is TryOnGenerationState.Failed && !immersive) {
            GenerationFailedBanner(
                message = generation.message,
                // 自动生成未接通时重试注定失败（Issue #233）：主入口改
                // 发给 Marley 生成；真接通后才显示重试。
                actionLabel = when {
                    generationAvailable -> "重试"
                    onShareManualQueue != null -> "发给 Marley 生成"
                    else -> null
                },
                onAction = {
                    if (!generationAvailable) {
                        onShareManualQueue?.invoke()
                    } else {
                    // 重试重新调用生成接口（Issue #170）：接口失败就保持
                    // 失败和分解视图，不延迟后假成功；取消后旧结果丢弃。
                    controller.retryGeneration()
                    version++
                    val retryOutfit = controller.current
                    generationJob?.cancel()
                    generationJob = scope.launch {
                        val result = try {
                            withTimeout(
                                TryOnGenerationState.TIMEOUT_SECONDS * 1000L,
                            ) {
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
                                message = "生成超时，先看分解图，稍后再重试。",
                            )
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            TryOnGenerationResult.Failure(
                                reason = TryOnFailureReason.UNKNOWN,
                                message = "试穿图没生成成功，先看分解图，稍后再重试。",
                            )
                        }
                        if (controller.current.id == retryOutfit.id &&
                            controller.isGenerating
                        ) {
                            when (result) {
                                is TryOnGenerationResult.Success ->
                                    if (result.photoHash.isNotBlank()) {
                                        controller.completeGeneration()
                                    } else {
                                        controller.failGeneration(
                                            "试穿结果没有图片，先看分解图，稍后再重试。",
                                        )
                                    }
                                is TryOnGenerationResult.Failure ->
                                    controller.failGeneration(result.message)
                            }
                            version++
                        }
                    }
                    }
                },
            )
        }
        if (!immersive) {
            Row(
                modifier = Modifier.fillMaxWidth().height(WenwenTokens.Spacing.minTouchTarget),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "本套搭配",
                    style = WenwenTokens.Typography.body.copy(
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.textPrimary,
                )
                Text(
                    "  共 ${outfit.items.size} 件",
                    style = WenwenTokens.Typography.label.copy(lineHeight = 14.sp),
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    modifier = Modifier
                        .height(WenwenTokens.Spacing.minTouchTarget)
                        .clickable { outfit.items.firstOrNull()?.let { onOpenItem(it.id) } }
                        .semantics {
                            role = Role.Button
                            contentDescription = "查看搭配详情"
                        }
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "查看详情",
                        style = WenwenTokens.Typography.label.copy(lineHeight = 14.sp),
                        color = colors.textSecondary,
                    )
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            TryOnItemStrip(
                items = outfit.items,
                useDemoPhoto = isDemo && outfit.id == "demo-1",
                photoFileFor = photoFileFor,
                onItemClick = { item -> onOpenItem(item.id) },
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ConfirmButton(
                    confirmed = controller.confirmed,
                    enabled = !controller.confirmed && !swapping && !controller.isGenerating,
                    // 定版确认走 21 页逐件核对后记入穿着记录（Issue #87），
                    // 本页不再原地假记已确认。
                    onClick = { onFinalize(controller.current) },
                    modifier = Modifier.weight(1f),
                )
                SwapButton(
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
            }
            val notice = when {
                controller.confirmed && controller.isGenerating ->
                    "已定版，正在生成上身效果…"
                controller.confirmed -> "已记录今天穿这套，明天再给你搭新的。"
                controller.swapExhausted -> "就这几套了，选一套喜欢的吧。"
                controller.mode == TryOnViewMode.EXPLODED &&
                    generation is TryOnGenerationState.Ready ->
                    "先看分解，点就穿这套定版后生成上身效果。"
                else -> null
            }
            Spacer(modifier = Modifier.height(2.dp))
            SecondaryEntries(
                favorited = controller.favorited,
                onFavoriteClick = {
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
            )
            if (toggleError != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    toggleError.orEmpty(),
                    style = WenwenTokens.Typography.label.copy(lineHeight = 14.sp),
                    color = colors.textSecondary,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            // 提示文案排在次级入口之后，不把入口顶出首屏
            if (notice != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    notice,
                    style = WenwenTokens.Typography.label.copy(lineHeight = 14.sp),
                    color = colors.textSecondary,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            // 手动队列提示排在次级入口之后，和上面的提示同一口径：
            // 默认态不出现，不改 361x800 首屏几何和截图基准。
            if (queueNotice != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    queueNotice,
                    style = WenwenTokens.Typography.label.copy(lineHeight = 14.sp),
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
}

/** 是否已换到最后一套。换完只提示，不再走换一套过渡。 */
private fun TryOnController.currentIndexIsLast(): Boolean =
    pageLabel.substringBefore(" /").toInt() >= outfitCount

/** 分段控件两段：上身、分解（Issue #368 图层整合进分解）。外框高 32dp、选中胶囊 26dp；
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

/** 大图区。两段共用同一块区域，切换只换这里，单品横条不变。 */
@Composable
private fun TryOnHero(
    outfit: TodayOutfit,
    mode: TryOnViewMode,
    generation: TryOnGenerationState,
    pageLabel: String,
    liked: Boolean,
    immersive: Boolean,
    isDemo: Boolean,
    hasPersonalPhoto: Boolean,
    useDemoPhoto: Boolean,
    photoFileFor: (String) -> File? = { null },
    tryOnPhotoFileFor: (String) -> File? = photoFileFor,
    importedResultFile: File? = null,
    onItemClick: (TodayItem) -> Unit = {},
    onFullscreenClick: () -> Unit,
    onLikeClick: () -> Unit,
    onCancelGeneration: () -> Unit,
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
    val modeDescription = when (mode) {
        TryOnViewMode.ON_BODY ->
            if (hasTryOnImage) "试穿效果" else "本套单品，还没有上身图"
        TryOnViewMode.EXPLODED -> "单品分解平铺"
    }
    val photo = WenwenTokens.lightColors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (immersive) {
                    Modifier.aspectRatio(0.62f)
                } else {
                    // 设计图大图高约 430dp，固定高度保证次级入口首屏全露
                    Modifier.height(430.dp)
                },
            )
            .shadow(
                elevation = 6.dp,
                shape = WenwenTokens.Radius.cardLarge,
                ambientColor = photo.accentCamel.copy(alpha = 0.35f),
                spotColor = photo.accentCamel.copy(alpha = 0.35f),
            )
            .clip(WenwenTokens.Radius.cardLarge)
            // 大卡底跟随主题（Issue #368）：暗色暖黑不留奶油大块，照片本身不压暗。
            // 先铺不透明底色再叠渐变，暗色下半透明色不会透出页面深底
            .background(colors.surface)
            .background(
                Brush.verticalGradient(
                    listOf(
                        photo.accentCamel.copy(alpha = 0.08f),
                        Color.Transparent,
                        photo.accentCamel.copy(alpha = 0.16f),
                    ),
                ),
            )
            .semantics {
                contentDescription = if (hasPersonalPhoto) {
                    "$modeDescription，共 ${outfit.items.size} 件单品"
                } else {
                    "$modeDescription，共 ${outfit.items.size} 件单品。" +
                        "默认模特图，可上传本人照片，可选"
                }
            },
    ) {
        // 人物脚下柔和投影，压住占位图示的硬边；真人演示图不用
        if (!useDemoPhoto) Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 26.dp)
                .size(width = 150.dp, height = 20.dp)
                .clip(WenwenTokens.Radius.capsule)
                .background(
                    Brush.radialGradient(
                        listOf(
                            photo.textPrimary.copy(alpha = 0.16f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )
        when (mode) {
            TryOnViewMode.ON_BODY -> when {
                useDemoPhoto -> {
                    // 演示真人试穿图，只对应 demo-1 这一套，带演示标签
                    Image(
                        painter = painterResource(R.drawable.demo_tryon_hero),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                importedBitmap != null -> Image(
                    // 导入的生成结果上大图（Issue #233），不只挂一行缩略图。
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
                else -> ExplodedView(
                    // 没有上身图就拼本套真实单品照片，缺图占位，
                    // 不画驼色图示冒充 AI 真实上身（Issue #233）。
                    items = outfit.items,
                    useDemoPhoto = false,
                    photoFileFor = photoFileFor,
                    onItemClick = onItemClick,
                )
            }
            TryOnViewMode.EXPLODED -> ExplodedView(
                items = outfit.items,
                useDemoPhoto = useDemoPhoto,
                photoFileFor = photoFileFor,
                onItemClick = onItemClick,
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 7.dp, top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier
                    // 设计图 AI 徽章高约 20dp、字高约 8.5dp、图标约 9.4dp
                    .height(20.dp)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.surface.copy(alpha = 0.92f))
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ai_sparkle),
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(10.dp),
                )
                Text(
                    when (mode) {
                        TryOnViewMode.ON_BODY ->
                            if (hasTryOnImage) "试穿效果" else "本套单品"
                        TryOnViewMode.EXPLODED -> "单品分解"
                    },
                    style = WenwenTokens.Typography.label.copy(lineHeight = 14.sp),
                    color = colors.textPrimary,
                    maxLines = 1,
                )
            }
            if (isDemo) {
                // 演示标签保留但更小更淡，不抢 AI 角标
                Box(
                    modifier = Modifier
                        .clip(WenwenTokens.Radius.capsule)
                        .background(photo.accentPink.copy(alpha = 0.40f))
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                        .semantics { contentDescription = "演示数据" },
                ) {
                    Text(
                        "演示",
                        style = WenwenTokens.Typography.label.copy(lineHeight = 14.sp),
                        color = photo.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
        if (mode == TryOnViewMode.ON_BODY) Column(
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 1.dp, end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            CircleIconButton(
                iconRes = R.drawable.ic_expand,
                description = if (immersive) "退出全屏" else "全屏看试穿效果",
                onClick = onFullscreenClick,
            )
            CircleIconButton(
                iconRes = if (liked) R.drawable.ic_like_filled else R.drawable.ic_like,
                description = if (liked) "已喜欢，点按取消喜欢" else "喜欢这套搭配",
                onClick = onLikeClick,
                tint = if (liked) colors.accentPink else null,
                filled = liked,
            )
        }
        if (mode == TryOnViewMode.ON_BODY) {
            HeroPill(
                text = pageLabel,
                modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
            )
        }
        if (generation is TryOnGenerationState.Generating) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .clip(WenwenTokens.Radius.capsule)
                        .background(colors.surface.copy(alpha = 0.94f))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(
                        color = colors.textPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        if (generation.showSlowHint) {
                            "还在生成，稍等一下…"
                        } else {
                            "正在生成上身效果…"
                        },
                        style = WenwenTokens.Typography.label.copy(lineHeight = 14.sp),
                        color = colors.textPrimary,
                    )
                }
                WenwenChip(label = "取消生成", selected = false, onClick = onCancelGeneration)
            }
        }
    }
}

/**
 * 分解视图（Issue #368）：单品平铺带层名标签与真实保暖，件数决定版式不留空位。
 * 排列按外到内，层名按品类推导；点格子进单品详情，与单品横条一致。
 */
@Composable
private fun ExplodedView(
    items: List<TodayItem>,
    useDemoPhoto: Boolean,
    photoFileFor: (String) -> File? = { null },
    onItemClick: (TodayItem) -> Unit = {},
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
        ExplodedCell(
            item = item,
            index = demoIndex(item),
            useDemoPhoto = useDemoPhoto,
            photoFileFor = photoFileFor,
            onClick = { onItemClick(item) },
            modifier = modifier,
        )
    }
    val contentModifier = Modifier
        .fillMaxSize()
        .padding(top = 52.dp, start = 16.dp, end = 16.dp, bottom = 16.dp)
    when (explodedLayout(sorted)) {
        ExplodedLayout.SINGLE -> Box(contentModifier) {
            sorted.firstOrNull()?.let { Cell(it, Modifier.fillMaxSize()) }
        }
        ExplodedLayout.PAIR -> Row(
            modifier = contentModifier,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            sorted.forEach { Cell(it, Modifier.weight(1f).fillMaxHeight()) }
        }
        ExplodedLayout.OUTER_TOP -> Column(
            modifier = contentModifier,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Cell(sorted[0], Modifier.weight(1.2f).fillMaxWidth())
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                sorted.drop(1).forEach { Cell(it, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
        ExplodedLayout.FIVE_OUTER -> Column(
            modifier = contentModifier,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.weight(1.6f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Cell(sorted[0], Modifier.weight(1.1f).fillMaxHeight())
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    sorted.subList(1, 3).forEach {
                        Cell(it, Modifier.weight(1f).fillMaxWidth())
                    }
                }
            }
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                sorted.subList(3, 5).forEach {
                    Cell(it, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
        ExplodedLayout.GRID -> Column(
            modifier = contentModifier,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            sorted.chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowItems.forEach { Cell(it, Modifier.weight(1f).fillMaxHeight()) }
                }
            }
        }
        ExplodedLayout.GRID_SCROLL -> LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = contentModifier,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(
                keyedSorted,
                key = { (_, key) -> key },
                contentType = { WenwenLazyContentType.ITEM_CARD },
            ) { (item, _) ->
                Cell(item, Modifier.fillMaxWidth().aspectRatio(0.85f))
            }
        }
    }
}

@Composable
private fun ExplodedCell(
    item: TodayItem,
    index: Int,
    useDemoPhoto: Boolean,
    photoFileFor: (String) -> File? = { null },
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    val layerLabel = tryOnLayerLabel(item.category)
    val warmth = item.warmth?.takeIf { it in 1..5 }
    val description = listOfNotNull(
        layerLabel,
        item.name,
        warmth?.let { "保暖 $it/5" },
    ).joinToString("，")
    Box(
        modifier = modifier
            .shadow(2.dp, WenwenTokens.Radius.cardSmall)
            .clip(WenwenTokens.Radius.cardSmall)
            .background(
                Brush.verticalGradient(
                    listOf(colors.surface, colors.iconBackground),
                ),
            )
            .clickable { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = description
            },
    ) {
        val photoBitmap = if (useDemoPhoto) {
            null
        } else {
            rememberItemPhoto(item.photoHash, photoFileFor)
        }
        val bottomPad = if (warmth != null) 38.dp else 22.dp
        if (useDemoPhoto) {
            Image(
                painter = painterResource(demoItemRes(index)),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(bottom = bottomPad),
            )
        } else if (photoBitmap != null) {
            Image(
                bitmap = photoBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().padding(bottom = bottomPad),
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize().padding(bottom = bottomPad)) {
                drawGarment(item.kind, garmentColor(item.colorTier))
            }
        }
        if (layerLabel != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.primaryButton)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    layerLabel,
                    style = WenwenTokens.Typography.label.copy(lineHeight = 14.sp),
                    color = colors.onPrimaryButton,
                    maxLines = 1,
                )
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 5.dp, start = 6.dp, end = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                item.name,
                style = WenwenTokens.Typography.label.copy(lineHeight = 14.sp)
                    .scaledContent(LocalContentFontScale.current),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            if (warmth != null) {
                Text(
                    "保暖 $warmth/5",
                    style = WenwenTokens.Typography.label.copy(lineHeight = 14.sp)
                        .scaledContent(LocalContentFontScale.current),
                    color = colors.textSecondary,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** 生成失败提示条。保留分解视图，点重试重新生成。 */
@Composable
private fun GenerationFailedBanner(
    message: String,
    actionLabel: String? = "重试",
    onAction: () -> Unit,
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
            painter = painterResource(R.drawable.ic_info),
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "还没有上身图",
                style = WenwenTokens.Typography.caption.copy(lineHeight = 16.sp, fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                maxLines = 1,
            )
            Text(
                message,
                style = WenwenTokens.Typography.label.copy(lineHeight = 14.sp),
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (actionLabel != null) {
            WenwenChip(label = actionLabel, selected = false, onClick = onAction)
        }
    }
}

/** 圆形图标按钮：视觉直径 26dp，共享图标集，可点区域 44dp。 */
@Composable
private fun CircleIconButton(
    @DrawableRes iconRes: Int,
    description: String,
    onClick: () -> Unit,
    tint: Color? = null,
    filled: Boolean = false,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = Modifier
            .size(WenwenTokens.Spacing.minTouchTarget)
            .clickable { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = description
                if (filled) selected = true
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .shadow(3.dp, WenwenTokens.Radius.capsule)
                .clip(WenwenTokens.Radius.capsule)
                .background(colors.surface.copy(alpha = 0.92f))
                .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = tint ?: colors.textPrimary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun HeroPill(text: String, modifier: Modifier = Modifier) {
    val photo = WenwenTokens.lightColors
    Box(
        modifier = modifier
            .clip(WenwenTokens.Radius.capsule)
            .background(photo.textPrimary.copy(alpha = 0.28f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            text,
            style = WenwenTokens.Typography.label.copy(lineHeight = 14.sp),
            color = photo.onPrimaryButton,
            maxLines = 1,
        )
    }
}

/** 单品横条：卡高 80dp、卡宽约 62dp、间距 6dp，暖米底托商品图；第一件粉色描边加粉勾，名称下带颜色副行。 */
@Composable
private fun TryOnItemStrip(
    items: List<TodayItem>,
    useDemoPhoto: Boolean,
    photoFileFor: (String) -> File? = { null },
    onItemClick: (TodayItem) -> Unit,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items.forEachIndexed { index, item ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onItemClick(item) }
                    .semantics {
                        role = Role.Button
                        contentDescription = "${item.name}，${item.detail}"
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(80.dp)
                        .shadow(2.dp, RoundedCornerShape(12.dp))
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.productCardBackground)
                        .background(colors.accentCamel.copy(alpha = 0.10f))
                        .border(
                            1.dp,
                            if (index == 0) {
                                colors.accentPink
                            } else {
                                colors.iconBackground
                            },
                            RoundedCornerShape(12.dp),
                        ),
                ) {
                    val photoBitmap = if (useDemoPhoto) {
                        null
                    } else {
                        rememberItemPhoto(
                            item.photoHash, photoFileFor, PhotoVariant.Thumbnail200,
                        )
                    }
                    if (useDemoPhoto) {
                        Image(
                            painter = painterResource(demoItemRes(index)),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(4.dp),
                        )
                    } else if (photoBitmap != null) {
                        Image(
                            bitmap = photoBitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
                            drawGarment(item.kind, garmentColor(item.colorTier))
                        }
                    }
                    if (index == 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(14.dp)
                                .clip(WenwenTokens.Radius.capsule)
                                .background(colors.accentPink),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = null,
                                tint = WenwenTokens.lightColors.onPrimaryButton,
                                modifier = Modifier.size(10.dp),
                            )
                        }
                    }
                }
                Text(
                    item.name,
                    style = WenwenTokens.Typography.caption.copy(lineHeight = 16.sp).scaledContent(LocalContentFontScale.current),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 16.dp),
                )
                Text(
                    item.detail,
                    style = WenwenTokens.Typography.label.copy(lineHeight = 14.sp).scaledContent(LocalContentFontScale.current),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 14.dp),
                )
            }
        }
    }
}

/** 演示单品图，只对应 demo-1 五件，顺序和单品横条一致。 */
private fun demoItemRes(index: Int): Int = when (index) {
    0 -> R.drawable.demo_item_coat
    1 -> R.drawable.demo_item_top
    2 -> R.drawable.demo_item_bottom
    3 -> R.drawable.demo_item_shoes
    else -> R.drawable.demo_item_bag
}

/** 就穿这套主按钮。双按钮等宽高 48dp、文字 15sp。确认后变已确认。 */
@Composable
private fun ConfirmButton(
    confirmed: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = modifier
            .height(WenwenTokens.Size.secondaryButtonHeight)
            .clip(WenwenTokens.Radius.capsule)
            .clickable(enabled = enabled) { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = if (confirmed) "已确认，今天就穿这套" else "就穿这套"
                if (confirmed) selected = true
            },
        contentAlignment = Alignment.Center,
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .shadow(4.dp, WenwenTokens.Radius.capsule)
            .clip(WenwenTokens.Radius.capsule)
            .background(colors.primaryButton.copy(alpha = if (enabled || confirmed) 1f else 0.4f)),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (confirmed) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = colors.onPrimaryButton,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                if (confirmed) "已确认，就穿这套" else "就穿这套",
                style = WenwenTokens.Typography.body.copy(
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.onPrimaryButton,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!confirmed) {
                Text(
                    "→",
                    style = WenwenTokens.Typography.body.copy(lineHeight = 18.sp),
                    color = colors.onPrimaryButton,
                    maxLines = 1,
                )
            }
        }
    }
    }
}

/** 换一套次按钮。与主按钮等宽，高 48dp。 */
@Composable
private fun SwapButton(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = modifier
            .height(WenwenTokens.Size.secondaryButtonHeight)
            .clip(WenwenTokens.Radius.capsule)
            .clickable(enabled = enabled) { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = "换一套搭配"
            },
        contentAlignment = Alignment.Center,
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(WenwenTokens.Radius.capsule)
            .background(colors.surface)
            .border(1.dp, colors.textSecondary.copy(alpha = 0.35f), WenwenTokens.Radius.capsule),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_replace),
                contentDescription = null,
                tint = if (enabled) colors.textPrimary else colors.textSecondary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                "换一套",
                style = WenwenTokens.Typography.body.copy(lineHeight = 18.sp),
                color = if (enabled) colors.textPrimary else colors.textSecondary,
                maxLines = 1,
            )
        }
    }
    }
}

@Composable
private fun SecondaryEntries(
    favorited: Boolean,
    onFavoriteClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
    ) {
        SecondaryEntry(
            iconRes = if (favorited) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark,
            label = if (favorited) "已收藏" else "收藏搭配",
            description = if (favorited) "已收藏，点按取消收藏" else "收藏这套搭配",
            onClick = onFavoriteClick,
            modifier = Modifier.width(120.dp),
        )
    }
}

@Composable
private fun SecondaryEntry(
    @DrawableRes iconRes: Int,
    label: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = modifier
            .height(WenwenTokens.Spacing.minTouchTarget)
            .clickable { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = description
            },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(16.dp),
        )
        Text(
            " $label",
            style = WenwenTokens.Typography.label.copy(lineHeight = 14.sp),
            color = colors.textPrimary,
            maxLines = 1,
        )
    }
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
                style = WenwenTokens.Typography.label.copy(lineHeight = 14.sp),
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
