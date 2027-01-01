package com.wenwen.wardrobe.ui.navigation

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.ui.graphics.graphicsLayer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.core.content.FileProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.tooling.preview.Preview
import com.wenwen.wardrobe.ui.theme.AppearanceMode
import com.wenwen.wardrobe.ui.theme.BottomBarStyle
import com.wenwen.wardrobe.ui.theme.BottomBarStylePrefs
import com.wenwen.wardrobe.ui.notice.TopNoticeController
import com.wenwen.wardrobe.ui.theme.ContentFontScalePrefs
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenMotion
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.model.WearSource
import com.wenwen.wardrobe.domain.repository.ItemRepository
import com.wenwen.wardrobe.domain.repository.OutfitRepository
import com.wenwen.wardrobe.domain.repository.WearRecordRepository
import com.wenwen.wardrobe.ui.category.CategoryDetailScreen
import com.wenwen.wardrobe.ui.category.WardrobeCategory
import com.wenwen.wardrobe.ui.detail.DetailPhotoRemoval
import com.wenwen.wardrobe.ui.detail.ItemDetailData
import com.wenwen.wardrobe.ui.detail.ItemDetailScreen
import com.wenwen.wardrobe.ui.detail.LoadingSharedHero
import com.wenwen.wardrobe.ui.detail.ItemDetailUiState
import com.wenwen.wardrobe.ui.myoutfits.MyOutfitsScreen
import com.wenwen.wardrobe.ui.likes.LikesUiState
import com.wenwen.wardrobe.ui.likes.likedOutfitId
import com.wenwen.wardrobe.ui.likes.likesUiState
import com.wenwen.wardrobe.ui.likes.sameItemSet
import com.wenwen.wardrobe.ui.favorites.FavoritesUiState
import com.wenwen.wardrobe.ui.favorites.demoFavoriteEntries
import com.wenwen.wardrobe.ui.favorites.favoritesUiState
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.ui.flowselector.ItemSelectorScreen
import com.wenwen.wardrobe.ui.flowselector.SelectorDraftsSaver
import com.wenwen.wardrobe.ui.flowselector.SelectorSavedState
import com.wenwen.wardrobe.ui.flowselector.SelectorUiState
import com.wenwen.wardrobe.ui.flowselector.selectorFiltersFor
import com.wenwen.wardrobe.ui.flowselector.selectorUiState
import com.wenwen.wardrobe.ui.flowselector.toSelectorItem
import com.wenwen.wardrobe.ui.match.MatchController
import com.wenwen.wardrobe.ui.match.MatchSwapOutcome
import com.wenwen.wardrobe.ui.match.MatchItem
import com.wenwen.wardrobe.ui.match.MatchSavedState
import com.wenwen.wardrobe.ui.match.MatchSavedStateSaver
import com.wenwen.wardrobe.ui.match.MatchScreen
import com.wenwen.wardrobe.ui.match.MatchSlot
import com.wenwen.wardrobe.ui.match.MatchUiState
import com.wenwen.wardrobe.ui.match.SaveOutfitResult
import com.wenwen.wardrobe.ui.match.demoMatchController
import com.wenwen.wardrobe.ui.match.matchSlotFor
import com.wenwen.wardrobe.ui.match.matchVisibleSlots
import com.wenwen.wardrobe.ui.match.matchUiState
import com.wenwen.wardrobe.ui.match.toMatchItem
import com.wenwen.wardrobe.ui.shuffle.ShuffleController
import com.wenwen.wardrobe.ui.shuffle.demoShuffleOutfits
import com.wenwen.wardrobe.ui.shuffle.ShuffleScreen
import com.wenwen.wardrobe.ui.shuffle.ShuffleUiState
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.today.TodayItem
import com.wenwen.wardrobe.ui.today.TodayOutfit
import com.wenwen.wardrobe.ui.today.demoTodayOutfits
import com.wenwen.wardrobe.data.tryon.TryOnQueueStore
import com.wenwen.wardrobe.data.tryon.TryOnSemiAutoStore
import com.wenwen.wardrobe.ui.tryon.TryOnGenerationState
import com.wenwen.wardrobe.ui.tryon.TryOnManualQueueController
import com.wenwen.wardrobe.ui.tryon.TryOnResultWriteback
import com.wenwen.wardrobe.ui.tryon.TryOnSemiAutoController
import com.wenwen.wardrobe.ui.tryon.TryOnScreen
import com.wenwen.wardrobe.ui.tryon.TryOnUiState
import com.wenwen.wardrobe.ui.tryon.TryOnEntryState
import com.wenwen.wardrobe.ui.tryon.resolveTryOnSwapEmptySlots
import com.wenwen.wardrobe.ui.tryon.tryOnEntryState
import com.wenwen.wardrobe.ui.components.AddEntry
import com.wenwen.wardrobe.ui.settings.SettingsScreen
import com.wenwen.wardrobe.data.backup.BackupConflictChoice
import com.wenwen.wardrobe.data.backup.BackupException
import com.wenwen.wardrobe.data.backup.BackupService
import com.wenwen.wardrobe.data.backup.BackupSettings
import com.wenwen.wardrobe.data.local.WardrobeDatabase
import com.wenwen.wardrobe.data.repository.RoomItemPhotoRepository
import com.wenwen.wardrobe.data.settings.ExternalOpenRouteRequest
import com.wenwen.wardrobe.coordination.AppEffect
import com.wenwen.wardrobe.coordination.AppEvent
import com.wenwen.wardrobe.coordination.AppReducer
import com.wenwen.wardrobe.coordination.AppState
import com.wenwen.wardrobe.coordination.CrossPageIntentRouter
import com.wenwen.wardrobe.coordination.LockGate
import com.wenwen.wardrobe.coordination.NavigationAdapter
import com.wenwen.wardrobe.coordination.TryOnEntryCoordinator
import com.wenwen.wardrobe.data.settings.NotificationOpenRoute
import com.wenwen.wardrobe.data.tryon.TryOnCompletionLogic
import com.wenwen.wardrobe.data.tryon.TryOnCompletionNotifier
import com.wenwen.wardrobe.data.tryon.TryOnNotificationAnalytics
import com.wenwen.wardrobe.data.tryon.TryOnRemoteState
import com.wenwen.wardrobe.data.settings.ReminderScheduler
import com.wenwen.wardrobe.ui.settingsdetail.AboutSettingsScreen
import com.wenwen.wardrobe.ui.settingsdetail.BackupPhase
import com.wenwen.wardrobe.ui.settingsdetail.BackupSettingsScreen
import com.wenwen.wardrobe.ui.settingsdetail.ClearAllStep
import com.wenwen.wardrobe.ui.settingsdetail.ConflictChoice
import com.wenwen.wardrobe.ui.settingsdetail.NotificationPermission
import com.wenwen.wardrobe.ui.settingsdetail.NotificationSettingsScreen
import com.wenwen.wardrobe.ui.settingsdetail.PrivacySettingsScreen
import com.wenwen.wardrobe.ui.settingsdetail.RecycleItem
import com.wenwen.wardrobe.ui.settingsdetail.ReminderSettingsScreen
import com.wenwen.wardrobe.ui.settingsdetail.RestoreConflict
import com.wenwen.wardrobe.ui.settingsdetail.SettingsDetailState
import com.wenwen.wardrobe.ui.settingsdetail.SettingsOperationResult
import com.wenwen.wardrobe.ui.settingsdetail.StorageBreakdown
import com.wenwen.wardrobe.ui.settingsdetail.ThemeSettingsScreen
import com.wenwen.wardrobe.ui.settingsdetail.TryOnSettingsScreen
import com.wenwen.wardrobe.ui.settingsdetail.UpdatePhase
import com.wenwen.wardrobe.ui.settingsdetail.UpdateChangelogScreen
import com.wenwen.wardrobe.ui.settingsdetail.UpdateSettingsScreen
import com.wenwen.wardrobe.update.CachedUpdateNotes
import com.wenwen.wardrobe.update.UpdateChannel
import com.wenwen.wardrobe.update.UpdateClient
import com.wenwen.wardrobe.update.UpdateInstaller
import com.wenwen.wardrobe.update.UpdateManifest
import com.wenwen.wardrobe.ui.update.UpdateDialog
import com.wenwen.wardrobe.update.UpdateNotes
import com.wenwen.wardrobe.update.UpdateDownloadResult
import com.wenwen.wardrobe.update.UpdateFetchResult
import com.wenwen.wardrobe.update.UpdatePromptPolicy
import com.wenwen.wardrobe.update.UpdateSourceConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import kotlinx.coroutines.withContext
import com.wenwen.wardrobe.data.photo.AndroidPhotoTransform
import com.wenwen.wardrobe.data.photo.ImportedPhoto
import com.wenwen.wardrobe.data.photo.PhotoEditSpec
import com.wenwen.wardrobe.data.photo.PhotoImportException
import com.wenwen.wardrobe.data.photo.PhotoStore
import com.wenwen.wardrobe.data.photo.PhotoTier
import com.wenwen.wardrobe.data.photo.importFromUri
import com.wenwen.wardrobe.data.photo.importFromUriWithQuality
import com.wenwen.wardrobe.data.analytics.AnalyticsEvent
import com.wenwen.wardrobe.data.analytics.AnalyticsEventName
import com.wenwen.wardrobe.data.analytics.AnalyticsLogger
import com.wenwen.wardrobe.data.analytics.AnalyticsTryOnTelemetrySink
import com.wenwen.wardrobe.data.analytics.TryOnTelemetrySink
import com.wenwen.wardrobe.data.photo.nearDuplicateWarningFor
import com.wenwen.wardrobe.ui.flowimport.BatchConfirmUndoResult
import com.wenwen.wardrobe.ui.flowimport.CameraAccess
import com.wenwen.wardrobe.ui.flowimport.CaptureFlowScreen
import com.wenwen.wardrobe.ui.flowimport.CropRotateResult
import com.wenwen.wardrobe.ui.flowimport.CaptureSource
import com.wenwen.wardrobe.ui.flowimport.CaptureUiState
import com.wenwen.wardrobe.ui.flowimport.CapturedShot
import com.wenwen.wardrobe.ui.flowimport.ClothingRecognizer
import com.wenwen.wardrobe.ui.flowimport.classifyCameraAccess
import com.wenwen.wardrobe.ui.flowimport.FileIntakeQueueStore
import com.wenwen.wardrobe.ui.flowimport.IntakeDraftPersister
import com.wenwen.wardrobe.ui.flowimport.IntakeQueueStore
import com.wenwen.wardrobe.ui.flowimport.IntakeRestoreBuffer
import com.wenwen.wardrobe.ui.flowimport.IntakeService
import com.wenwen.wardrobe.ui.flowimport.MockClothingRecognizer
import com.wenwen.wardrobe.ui.flowimport.ManualEnqueueResult
import com.wenwen.wardrobe.ui.flowimport.MuseImportProgress
import com.wenwen.wardrobe.ui.flowimport.MuseImportSummary
import com.wenwen.wardrobe.ui.flowimport.clonePendingItem
import com.wenwen.wardrobe.ui.flowimport.manualPendingItem
import com.wenwen.wardrobe.ui.flowimport.shouldDeleteManualSourceOnFailure
import com.wenwen.wardrobe.ui.flowimport.SourceCleanupResult
import com.wenwen.wardrobe.ui.flowimport.drainAfterPersist
import com.wenwen.wardrobe.ui.flowimport.importAfterSourcePersisted
import com.wenwen.wardrobe.ui.flowimport.mergeDraftShots
import com.wenwen.wardrobe.ui.flowimport.mergePendingQueue
import com.wenwen.wardrobe.ui.flowimport.withCoverPhoto
import com.wenwen.wardrobe.ui.flowimport.PendingConfirmScreen
import com.wenwen.wardrobe.ui.flowimport.PendingField
import com.wenwen.wardrobe.ui.flowimport.PendingItem
import com.wenwen.wardrobe.ui.flowimport.PendingUiState
import com.wenwen.wardrobe.ui.flowimport.ShotStatus
import com.wenwen.wardrobe.ui.imports.ImportEntry
import com.wenwen.wardrobe.ui.imports.ImportScreen
import com.wenwen.wardrobe.ui.imports.ImportUiState
import com.wenwen.wardrobe.ui.imports.categoryCountsOf
import com.wenwen.wardrobe.ui.imports.demoImportState
import com.wenwen.wardrobe.ui.flowedit.isPhotoGroupConflict
import com.wenwen.wardrobe.ui.flowedit.photoGroupSignature
import com.wenwen.wardrobe.ui.flowedit.EditItemScreen
import com.wenwen.wardrobe.ui.flowedit.EditUiState
import com.wenwen.wardrobe.ui.flowedit.EditableItem
import com.wenwen.wardrobe.ui.flowedit.FinalizeScreen
import com.wenwen.wardrobe.ui.flowedit.FinalizeUiState
import com.wenwen.wardrobe.ui.flowedit.FinalizeWearRecorder
import com.wenwen.wardrobe.ui.flowedit.demoOutfitSessionStore
import com.wenwen.wardrobe.ui.style.StyleScreen
import com.wenwen.wardrobe.ui.style.styleUiState
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.today.TodayPreferenceStore
import com.wenwen.wardrobe.ui.today.TodayViewModel
import com.wenwen.wardrobe.ui.wardrobe.WardrobeBottomBarController
import com.wenwen.wardrobe.ui.wardrobe.WardrobeDeleteController
import com.wenwen.wardrobe.ui.wardrobe.WardrobeDeleteState
import com.wenwen.wardrobe.ui.wardrobe.WardrobeFilter
import com.wenwen.wardrobe.ui.wardrobe.WardrobeScreen
import com.wenwen.wardrobe.ui.wardrobe.wardrobeUiState

/**
 * 18 选择器的进入上下文：03 搭配换部位。
 * 提交回写，成功/取消都清理，不残留上一次上下文。
 * 22 失效换一件已随减法删除（Issue #132）。
 */
private sealed interface SelectorContext {
    data class MatchEdit(val slot: MatchSlot) : SelectorContext
}

/**
 * 导航宿主。四 Tab、中间加号抽屉和二级页进出、返回规则、底栏显隐都在这里接线。
 * 页面内容先占位，后续批次逐页替换，路由和底栏规则不变。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun WenwenApp(
    appearance: AppearanceMode = AppearanceMode.System,
    onAppearanceChange: (AppearanceMode) -> Unit = {},
    contentFontScalePercent: Int = 100,
    onContentFontScaleChange: (Int) -> Unit = {},
    /** 底栏材质（Issue #613）：默认实心，设置页切换即时生效落盘。 */
    bottomBarStyle: BottomBarStyle = BottomBarStyle.Solid,
    onBottomBarStyleChange: (BottomBarStyle) -> Unit = {},
    /** 23-29 备份/恢复/清空共用同一数据库实例；为空时执行入口明示未接线。 */
    database: WardrobeDatabase? = null,
    /** 20/21 本地库仓储。生产由 MainActivity 同一数据库注入；为空时只走演示会话。 */
    itemRepository: ItemRepository? = null,
    outfitRepository: OutfitRepository? = null,
    wearRecordRepository: WearRecordRepository? = null,
    /** 06/16/17 录入照片仓库。生产由 MainActivity 注入；为空保持演示接线。 */
    photoStore: PhotoStore? = null,
    /** 本地埋点（Issue #156）：生产注入，演示与截图为空不记录。 */
    analyticsLogger: AnalyticsLogger? = null,
    /** 识别适配层。当前模拟识别带演示标签，真 AI 后续换实现。 */
    recognizer: ClothingRecognizer = MockClothingRecognizer(),
    /** 待确认队列存储注入点，测试用；生产默认 app 私有文件。 */
    intakeQueueStore: IntakeQueueStore? = null,
    /** 起始路由，测试与预览用；生产默认今日页。 */
    initialEntry: WenwenNavEntry = WenwenNavEntry(WenwenRoute.Today),
    /**
     * 启动自动检查升级并弹窗（Issue #157）。生产 MainActivity 传 true；
     * 截图测试与 Preview 默认关，不让渲染去碰网络。
     */
    autoCheckUpdate: Boolean = false,
    /**
     * 显式演示会话（Issue #165）：只有 Preview、截图和明确的演示测试开启，
     * 搭配页和选择器才用演示池并带演示徽标。生产不传；缺仓储时搭配页
     * 进错误态明示，不拿演示数据冒充真实衣橱。
     */
    demoSession: Boolean = false,
    /**
     * 通知直达请求（Issue #238）：序号加路由名，更新通知点开直达
     * 应用更新页。序号消费后记入可保存状态，旋转或恢复不重放；
     * 普通启动为空，不重置当前页面。
     */
    externalOpenRouteRequest: ExternalOpenRouteRequest? = null,
    /**
     * 今日页日期行覆盖（Issue #387 截图基准冻结）：截图传固定日期行，
     * 生产不传走真实日期。不传时行为与此前一致。
     */
    dateLine: String? = null,
) {
    val context = LocalContext.current
    val topNoticeController = remember { TopNoticeController() }
    // 本地埋点（Issue #156 A2）：演示会话不记录，业务成功后才发，
    // 写失败由日志器静默丢弃不影响业务。
    fun logAnalytics(
        name: AnalyticsEventName,
        props: Map<String, Any?> = emptyMap(),
        durationMs: Long? = null,
    ) {
        if (demoSession) return
        analyticsLogger?.log(AnalyticsEvent(name, props, durationMs))
    }
    // 试穿全链路埋点（Issue #445）：演示会话不注入，记录失败静默。
    val tryOnTelemetry: TryOnTelemetrySink =
        if (demoSession || analyticsLogger == null) {
            TryOnTelemetrySink.NONE
        } else {
            AnalyticsTryOnTelemetrySink(context, analyticsLogger)
        }
    val tryOnNotificationAnalytics = object : TryOnNotificationAnalytics {
        override fun onShown() = Unit
        override fun onClicked() = Unit
        override fun onShown(recordId: String, attempt: Int) {
            tryOnTelemetry.record(
                AnalyticsEventName.TRYON_NOTIFICATION_SHOWN,
                recordId, attempt, trigger = "notification",
                offPage = true,
            )
        }
        override fun onClicked(recordId: String, attempt: Int) {
            tryOnTelemetry.record(
                AnalyticsEventName.TRYON_NOTIFICATION_CLICKED,
                recordId, attempt, trigger = "notification",
                offPage = true,
            )
            // visible 不在此记：深链可能回搭配页，落地上身确定后
            // 才记（Issue #445 终审）。
        }
    }
    // 导航状态可保存（Issue #183、#291）：四 Tab 独立栈，进程被杀恢复上次
    // Tab 与二级页；恢复数据损坏回今日根页。initialEntry 只在没有
    // 恢复数据时作初值，测试与预览传二级页仍直达该页。
    val saveableStateHolder = rememberSaveableStateHolder()
    var navState by rememberSaveable(stateSaver = WenwenNavStateSaver) {
        mutableStateOf(WenwenNavState.fromInitialEntry(initialEntry))
    }
    // 待清理的 holder key：导航移除页面后先记下，等新页面组合完成
    // 再 removeState。组合完成前旧 provider 还在，直接删会被它
    // 离开组合时重新保存回来，旧滚动就复活了。
    var pendingHolderRemoval by remember { mutableStateOf<Set<String>>(emptySet()) }
    var consumedOpenRouteSeq by rememberSaveable { mutableStateOf(0L) }
    // 试穿完成通知深链待解析（Issue #446）：等 Room 搭配与单品到达
    // 再组装上身页，解析逻辑在 openTryOn 定义之后。
    var pendingTryOnOpen by remember {
        mutableStateOf<ExternalOpenRouteRequest?>(null)
    }
    // 前台状态与回前台序号：完成 watcher 与回 App 就绪横幅共用。
    var appForeground by remember { mutableStateOf(true) }
    var resumeCheckSeq by remember { mutableIntStateOf(0) }
    val navigator = remember {
        WenwenNavigator(navState) { next ->
            // 栈里明确移除的页面清掉 holder 状态，再进同页不复活旧滚动；
            // 切 Tab 只是换 activeTab，栈还在，状态保留。
            val oldKeys = navState.tabStacks.flatMap { (tab, stack) ->
                stack.map { wenwenSaveableStateKey(tab, it) }
            }.toSet()
            val newKeys = next.tabStacks.flatMap { (tab, stack) ->
                stack.map { wenwenSaveableStateKey(tab, it) }
            }.toSet()
            pendingHolderRemoval = pendingHolderRemoval +
                NavigationAdapter.removedHolderKeys(oldKeys, newKeys)
            navState = next
        }
    }
    // 外部路由决策走纯 reducer（Issue #563 B3）：宿主仍持有已消费
    // 序号与待解析请求真源，只把快照喂给 reducer 并执行 effect，
    // 去重与分流口径见 docs/B3-HOST-BEHAVIOR-CONTRACT.md 契约一。
    LaunchedEffect(externalOpenRouteRequest) {
        val request = externalOpenRouteRequest ?: return@LaunchedEffect
        val reduction = AppReducer.reduce(
            AppState(
                consumedExternalRequestId = consumedOpenRouteSeq,
                pendingTryOnRequestId = pendingTryOnOpen?.requestId,
            ),
            AppEvent.ExternalRouteReceived(request.requestId, request.route),
        )
        consumedOpenRouteSeq = reduction.state.consumedExternalRequestId
        reduction.effects.forEach { effect ->
            when (effect) {
                AppEffect.OpenUpdateSettings ->
                    navigator.openSettingsDetail(WenwenRoute.UpdateSettings)
                is AppEffect.RegisterPendingTryOn -> pendingTryOnOpen = request
                else -> Unit
            }
        }
    }
    // 16 录入与 17 待确认共享同一队列（Issue #85）：汇总分流结果真实传入待确认页。
    // 生产导航不预置演示数据：录入页空队列进入，待确认直达为空队列，
    // 演示数据只用于 Preview、截图基准与测试。真实识别接线后由数据层替换。
    var pendingState by remember { mutableStateOf<PendingUiState>(PendingUiState.Empty) }
    // 03 搭配与 18 选择器共享同一会话（Issue #86）：控制器上提到宿主，
    // 进选择器再回来已选、锁定不重置。生产候选池只含 Room 未删除单品
    // （Issue #165），随 roomItems 发射 reconcile；演示池只在显式
    // 演示会话注入并带演示徽标，缺仓储不冒充演示。
    val matchController = remember(demoSession) {
        if (demoSession) demoMatchController() else MatchController(emptyList())
    }
    // 搭配选择/锁定/菜单保存态（Issue #187）：杀进程后恢复，
    // 真实池到达前挂 pending 不被自动补全覆盖；演示会话不恢复不回写。
    var matchSavedState by rememberSaveable(stateSaver = MatchSavedStateSaver) {
        mutableStateOf(MatchSavedState())
    }
    var matchRestoreApplied by remember(demoSession) { mutableStateOf(false) }
    if (!demoSession && !matchRestoreApplied) {
        matchController.restoreSavedState(matchSavedState)
        matchRestoreApplied = true
    }
    LaunchedEffect(matchController.revision, demoSession) {
        if (!demoSession) {
            matchSavedState = matchController.savedState(matchSavedState.menuExpanded)
        }
    }
    // 选择器上下文与按部位草稿（Issue #187）：上下文存部位名杀进程可恢复，
    // 草稿按部位键控，取消保留、确认成功清该部位。
    var selectorSlotName by rememberSaveable { mutableStateOf<String?>(null) }
    val selectorContext: SelectorContext? = selectorSlotName
        ?.let { name -> MatchSlot.entries.firstOrNull { it.name == name } }
        ?.let { SelectorContext.MatchEdit(it) }
    var selectorDrafts by rememberSaveable(stateSaver = SelectorDraftsSaver) {
        mutableStateOf<Map<String, SelectorSavedState>>(emptyMap())
    }
    // 收藏/喜欢会话真源：判定引用已删单品，卡上直接提示移除（Issue #132）。
    val outfitStore = remember { demoOutfitSessionStore() }
    // 收藏移除走 Room isFavorite 落库（Issue #167）、喜欢移除走 Room
    // isLiked 落库（Issue #168），双列表独立，都不再读移除偏好；
    // 旧偏好只在清空全部数据时一并清掉。
    // 05 洗牌与 19 锁定抽屉共享同一会话：牌组、锁定、喜欢不重置。
    // 演示与真实控制器所有权在 TodayViewModel（Issue #343），
    // 生产真实牌组在 roomItems 到达后由推荐管线产出并 reconcile，
    // 见下方 shuffleState（Issue #166）。
    // 20 编辑与 21 定版宿主接线（Issue #126 线 A）：路由带单品或搭配 id，
    // 宿主按 id 解析数据。本地库有真实数据读本地库并回写本地库；
    // 本地库没有且是已知演示 id 读演示会话（带演示徽标，只改内存，
    // 不写生产本地库）；都不是就明示缺失或空状态，不造假成功。
    val demoStore = remember { DemoSessionStore() }
    // 演示穿着记录与真实仓储同一接口：详情、定版写演示记录，
    // 宿主推荐管线持续观察其 Flow，与真实记录合并重聚合。
    val demoWearRepository = remember(demoStore) { DemoWearRecordRepository(demoStore) }
    // 今日推荐由宿主推荐管线产出（Issue #132）：初值演示套，
    // 穿着记录发射后按后台信号重排；真实单品不足时回退演示套
    // 显示穿搭卡（Issue #137），不整卡消失。
    // 今日专属状态迁 TodayViewModel（Issue #343）：状态持有类加
    // mutableStateOf，宿主无 key remember 持有，初值只认创建时
    // itemRepository 是否为空，推荐与 Room 管线仍在宿主转发结果。
    val todayViewModel = remember {
        TodayViewModel(hasItemRepository = itemRepository != null)
    }
    // 今日收藏/爱心、右滑喜欢、洗牌喜欢共用一把锁串行化
    // （Issue #169 复评 P2）：跨入口同一套不建成两行。
    val likeMutex = remember { Mutex() }
    var demoVersion by remember { mutableIntStateOf(0) }
    @Suppress("UNUSED_EXPRESSION")
    demoVersion
    var roomItems by remember {
        mutableStateOf<List<WardrobeItem>?>(if (itemRepository == null) emptyList() else null)
    }
    var wardrobeLoadFailed by remember { mutableStateOf(false) }
    // 衣橱页重新读取（Issue #164）：递增序号重订 Room Flow，
    // 失败后旧订阅已结束，不重订重试只是视觉动作。
    var wardrobeReloadKey by remember { mutableIntStateOf(0) }
    var wardrobeRefreshing by remember { mutableStateOf(false) }
    // 全量搭配首次读取失败（复评 P1）：记失败并可重订，
    // 今日进错误态可重试，不永久加载。
    var outfitLoadFailed by remember { mutableStateOf(false) }
    var outfitReloadKey by remember { mutableIntStateOf(0) }
    // 衣橱删除/撤销状态机在宿主，落库成功才报已删除，切页不丢撤销窗口。
    val wardrobeDeleteController = remember { WardrobeDeleteController() }
    // 衣橱底栏自动隐藏控制器在宿主（Issue #627），只接衣橱根页。
    val wardrobeBottomBarController = remember { WardrobeBottomBarController() }
    var roomOutfits by remember {
        mutableStateOf<List<Outfit>?>(if (outfitRepository == null) emptyList() else null)
    }
    // 收藏页真数据（Issue #167）：单独观察收藏流，与喜欢双列表不合并；
    // 失败单独记，保留上一份列表，重新读取真重订收藏流与单品流。
    var favoriteOutfits by remember {
        mutableStateOf<List<Outfit>?>(if (outfitRepository == null) emptyList() else null)
    }
    var favoritesLoadFailed by remember { mutableStateOf(false) }
    var favoritesReloadKey by remember { mutableIntStateOf(0) }
    var favoritesRefreshing by remember { mutableStateOf(false) }
    var favoriteRemoveNotice by remember { mutableStateOf<String?>(null) }
    // 移除成功后五秒撤销窗口（设计规范 10 收藏页）：撤销把标记写回库。
    var favoriteUndo by remember { mutableStateOf<Pair<String, String>?>(null) }
    var demoRemovedFavoriteIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var removingFavoriteIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    // 点收藏/喜欢卡进试穿时所选的那一套（Issue #167/#168）：试穿页
    // 展示所选搭配，不拿今日搭配顶替；离开收藏/喜欢/试穿流程后清掉。
    var tryOnSelectedOutfit by remember { mutableStateOf<TodayOutfit?>(null) }
    var tryOnFinalizeError by remember { mutableStateOf<String?>(null) }
    // 试穿换一套上下文（Issue #669）：进入时锁定件与亲手留空
    // 快照，换一套只认与当前套交集的锁、留空不回填。
    var tryOnLockedItemIds by remember {
        mutableStateOf<Set<String>>(emptySet())
    }
    var tryOnExplicitEmptySlots by remember {
        mutableStateOf<Set<MatchSlot>>(emptySet())
    }
    var tryOnLockedEmptySlots by remember {
        mutableStateOf<Set<MatchSlot>>(emptySet())
    }
    // 试穿槽位编辑后的当前组合（Issue #684）：试穿页会话
    // 持有槽位状态，宿主只同步组合供换一套认当前件与留空；
    // 入口套不变，进页与换套成功时清掉，不回写搭配页。
    var tryOnEditedOutfit by remember {
        mutableStateOf<TodayOutfit?>(null)
    }
    // 喜欢页真数据（Issue #168）：单独观察喜欢流只认 isLiked，与收藏
    // 双列表不合并；失败单独记保留上一份，重新读取真重订喜欢流与单品流。
    var likedOutfits by remember {
        mutableStateOf<List<Outfit>?>(if (outfitRepository == null) emptyList() else null)
    }
    var likedLoadFailed by remember { mutableStateOf(false) }
    var likedReloadKey by remember { mutableIntStateOf(0) }
    var likedRefreshing by remember { mutableStateOf(false) }
    // 移除喜欢成功后五秒撤销窗口（与收藏同口径）：撤销把标记写回库。
    var likeUndo by remember { mutableStateOf<Pair<String, String>?>(null) }
    var removingLikeIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    // 本地库观察失败保留上一份列表，不让后台观察把宿主带崩；
    // 取消照常抛。推荐管线观察同口径，见 RecommendationHost。
    LaunchedEffect(itemRepository, wardrobeReloadKey) {
        try {
            itemRepository?.observeItems()?.collect {
                roomItems = it
                wardrobeLoadFailed = false
                wardrobeRefreshing = false
                // 重读成功才恢复今日页：错误态时显式触发推荐重算，
                // 列表相等也不停在错误态（Issue #169 终审 P1）。
                todayViewModel.onItemsCollected()
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // 保留上一份单品列表，并记读取失败：去重集合可能不完整，
            // 压缩包导入据此阻止，不拿旧列表判重。衣橱页据此显示
            // 错误态或旧数据警告，重试递增 wardrobeReloadKey 真重订。
            wardrobeLoadFailed = true
            wardrobeRefreshing = false
        }
    }
    // 撤销窗口五秒，宿主计时切页也到期；只收起入口，不再删一次。
    LaunchedEffect(wardrobeDeleteController.state) {
        if (wardrobeDeleteController.state is WardrobeDeleteState.UndoAvailable) {
            delay(5000)
            wardrobeDeleteController.expireUndo()
        }
    }
    // 一件多图（Issue #270）：照片仓储与单品共用同一数据库实例；
    // 张数流喂衣橱角标，详情/编辑按单品观察照片组。database 为空
    // （预览/演示）时不接线，页面走单图版式不冒充多图。
    val itemPhotoRepository = remember(database) {
        database?.let { RoomItemPhotoRepository(it) }
    }
    var photoCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    LaunchedEffect(itemPhotoRepository) {
        try {
            itemPhotoRepository?.observePhotoCounts()?.collect { photoCounts = it }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // 张数读失败只丢角标，衣橱本体照常显示，不带崩宿主。
            photoCounts = emptyMap()
        }
    }
    val wardrobeState = remember(
        roomItems, wardrobeLoadFailed, wardrobeRefreshing, photoCounts,
    ) {
        wardrobeUiState(roomItems, wardrobeLoadFailed, wardrobeRefreshing, photoCounts)
    }
    // 搭配候选池随 Room 发射同步（Issue #165）：只含未删除单品，
    // 已删已选清空解锁，其余已选和锁定保留；演示会话不碰真实池。
    LaunchedEffect(roomItems, demoSession) {
        if (!demoSession) {
            roomItems?.let { items ->
                matchController.reconcilePool(items.map(WardrobeItem::toMatchItem))
            }
        }
    }
    val matchState = remember(
        roomItems, wardrobeLoadFailed, wardrobeRefreshing, demoSession, itemRepository,
    ) {
        when {
            demoSession -> MatchUiState.Content()
            itemRepository == null -> MatchUiState.Error(
                "本地库还没接好，重新打开 App 再试。",
            )
            else -> matchUiState(roomItems, wardrobeLoadFailed, wardrobeRefreshing)
        }
    }
    // 衣橱和搭配共用重新读取：递增序号真重订 Room Flow；
    // 未接仓储时观察不会发射，如实保持错误态，不切成永久加载。
    fun retryRoomItems() {
        outfitReloadKey++
        if (itemRepository == null) {
            wardrobeLoadFailed = true
            wardrobeRefreshing = false
        } else {
            wardrobeLoadFailed = false
            wardrobeRefreshing = true
            wardrobeReloadKey++
        }
    }
    // 今日收藏/喜欢回写 Room（Issue #169）：串行写防并发交错；
    // 同单品集合已保存过只改标记保留原行，第一次标记才建行，
    // 取消标记且无行不建空记录。成功返回 null，失败返回提示，
    // 界面不翻状态。演示套明示不能存，不写 Room。
    suspend fun writeTodayOutfitFlag(
        outfit: TodayOutfit,
        favorite: Boolean? = null,
        liked: Boolean? = null,
    ): String? {
        // 按单品是否真实判定（Issue #233）：今日回退演示时从收藏进的
        // 真实套照样能落库，演示套单品不在真实衣橱才拒绝。
        val realItemIds = roomItems?.map { it.id }?.toSet()
        if (realItemIds == null) {
            return "本地搭配还没读完，这套还没存上，可以再试一次。"
        }
        if (outfit.items.isEmpty() ||
            outfit.items.any { it.id.isBlank() || it.id !in realItemIds }
        ) {
            return "演示搭配不能收藏，录入真实衣服后就能收藏。"
        }
        val repository = outfitRepository
            ?: return "本地库还没接好，这套还没存上，可以再试一次。"
        return likeMutex.withLock {
            try {
                // 已保存搭配还没读到时不猜：先明示稍后再试，
                // 避免 upsert 覆盖已有行的锁定与试穿照片。
                if (roomOutfits == null) {
                    return@withLock "本地搭配还没读完，这套还没存上，可以再试一次。"
                }
                val itemIds = outfit.items.map { it.id }
                // 锁内现读数据库判重（复评 P2）：缓存可能滞后，
                // 与右滑/洗牌同口径，同一套不建成两行。
                val existing = repository.observeOutfits().first().firstOrNull {
                    it.deletedAt == null &&
                        (it.id == outfit.id || it.itemIds.toSet() == itemIds.toSet())
                }
                val target = favorite ?: liked ?: return@withLock null
                when {
                    existing != null -> {
                        val updated = if (favorite != null) {
                            repository.updateFavorite(existing.id, target)
                        } else {
                            repository.updateLiked(existing.id, target)
                        }
                        if (updated == null) {
                            "这套已经不在衣橱搭配里了，没存上。"
                        } else {
                            logAnalytics(
                                if (favorite != null) {
                                    AnalyticsEventName.FAVORITE_TOGGLED
                                } else {
                                    AnalyticsEventName.LIKE_TOGGLED
                                },
                                mapOf("target" to "outfit", "on" to target),
                            )
                            null
                        }
                    }
                    !target -> null
                    else -> {
                        repository.upsertOutfit(
                            Outfit(
                                id = outfit.id,
                                name = "今日搭配",
                                itemIds = itemIds,
                                aiReason = outfit.reason,
                                tryOnPhotoHash = outfit.tryOnPhotoHash,
                                isFavorite = favorite ?: outfit.isFavorite,
                                isLiked = liked ?: outfit.isLiked,
                            ),
                        )
                        logAnalytics(
                            if (favorite != null) {
                                AnalyticsEventName.FAVORITE_TOGGLED
                            } else {
                                AnalyticsEventName.LIKE_TOGGLED
                            },
                            mapOf("target" to "outfit", "on" to target),
                        )
                        null
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                "没存上，当前这套还在，可以再试一次。"
            }
        }
    }
    // 真实照片统一按 LIST 档解析，衣橱、搭配和选择器同一口径；
    // 试穿图只存 MAIN 档，LIST 缺失回退 MAIN（Issue #167 收藏封面，
    // 今日大卡试穿图同口径 Issue #169 终审 P2）。
    val photoFileFor: (String) -> java.io.File? = { hash ->
        photoStore?.let { store ->
            runCatching { store.resolveListOrMain(hash) }.getOrNull()
        }
    }
    // 试穿照片只存主图档（终审 P2），今日大卡按 MAIN 解析。
    val tryOnPhotoFileFor: (String) -> java.io.File? = { hash ->
        photoStore?.let { store ->
            runCatching { store.resolve(hash, PhotoTier.MAIN) }.getOrNull()
        }
    }
    // 05 洗牌真实牌组（Issue #166）：生产只用 Room 未删除单品走
    // 推荐管线产出套，带真实 id 与照片哈希；洗牌拼图固定五槽位，
    // 只收五件套（Issue #232，少件套只进今日页），凑不齐五件
    // 诚实空状态引导录入，不回退演示牌组。演示会话才用演示牌组。
    val shuffleSeason = seasonOfMonth(LocalDate.now().monthValue)
    // 回到今日 Tab 时重建牌组，让本轮左右滑喜好分进后续排序
    // （Issue #521 终审）：滑动当下不重洗当前牌组，离开再回来
    // 才按新喜好分重排，控制器 reconcile 保游标/锁定/喜欢。
    LaunchedEffect(navigator.current) {
        todayViewModel.onRouteChanged(navigator.current == WenwenRoute.Today)
    }
    val realShuffleDeck = remember(
        roomItems, demoSession, shuffleSeason, todayViewModel.shuffleDeckEpoch,
    ) {
        if (demoSession) {
            emptyList()
        } else {
            roomItems?.let { items ->
                buildHostRecommendation(
                    candidateItems = items,
                    records = emptyList(),
                    isDemo = false,
                    season = shuffleSeason,
                    count = 6,
                    // 今日只洗牌后左右滑喜好喂后续牌组排序（Issue
                    // #521 终审 P1）：建牌组时现读喜好分，本轮滑动
                    // 不重洗当前牌组，下次建组（重进/衣橱变化）生效。
                    preferenceScores =
                        TodayPreferenceStore.load(context).itemScores,
                ).todayOutfits.let(::shuffleDeckOf)
            } ?: emptyList()
        }
    }
    LaunchedEffect(realShuffleDeck, roomItems, demoSession) {
        if (!demoSession && realShuffleDeck.isNotEmpty()) {
            val existing = todayViewModel.realShuffleController
            if (existing == null) {
                todayViewModel.realShuffleController =
                    ShuffleController(realShuffleDeck)
            } else {
                existing.reconcileOutfits(
                    realShuffleDeck,
                    availableItemIds = roomItems.orEmpty().map { it.id }.toSet(),
                )
            }
        }
    }
    // 洗牌喜欢状态以 Room 已存标记为准（重进页面、Room 发射后恢复），
    // 不只靠本次会话记忆；爱心与完成页计数都从这里同步。
    LaunchedEffect(
        todayViewModel.realShuffleController, roomOutfits, roomItems, demoSession,
    ) {
        val controller = todayViewModel.realShuffleController
        val items = roomItems
        val outfits = roomOutfits
        if (!demoSession && controller != null && items != null && outfits != null) {
            val itemById = items.associateBy { it.id }
            val likedOutfits = outfits
                .filter { it.isLiked && it.deletedAt == null }
                .mapNotNull { outfit ->
                    val members = outfit.itemIds.mapNotNull { itemById[it] }
                    if (members.size != outfit.itemIds.size || members.isEmpty()) {
                        null
                    } else {
                        TodayOutfit(
                            id = outfit.id,
                            weatherLine = "",
                            reason = outfit.aiReason ?: "",
                            items = members.map { item ->
                                TodayItem(
                                    name = item.name,
                                    detail = item.colorName ?: "",
                                    kind = when (matchSlotFor(item.category)) {
                                        MatchSlot.TOP -> GarmentKind.TOP
                                        MatchSlot.BOTTOM -> GarmentKind.BOTTOM
                                        MatchSlot.OUTERWEAR -> GarmentKind.COAT
                                        MatchSlot.SHOES -> GarmentKind.SHOES
                                        MatchSlot.ACCESSORY -> GarmentKind.BAG
                                    },
                                    id = item.id,
                                    photoHash = item.photoHash.takeIf { it.isNotBlank() },
                                    category = item.category,
                                    warmth = item.tagParams?.warmth,
                                )
                            },
                        )
                    }
                }
            controller.setLikedOutfits(likedOutfits)
        }
    }
    val shuffleState = remember(
        roomItems, wardrobeLoadFailed, wardrobeRefreshing,
        demoSession, itemRepository, realShuffleDeck,
    ) {
        when {
            demoSession -> ShuffleUiState.Content(demoShuffleOutfits)
            itemRepository == null -> ShuffleUiState.Error(
                "本地库还没接好，重新打开 App 再试。",
            )
            roomItems == null && wardrobeLoadFailed -> ShuffleUiState.Error(
                "衣橱没读出来，请再试一次。",
            )
            roomItems == null -> ShuffleUiState.Loading
            realShuffleDeck.isEmpty() && wardrobeLoadFailed ->
                ShuffleUiState.Error("衣橱没读出来，请再试一次。")
            realShuffleDeck.isEmpty() && wardrobeRefreshing ->
                ShuffleUiState.Loading
            realShuffleDeck.isEmpty() ->
                ShuffleUiState.Empty(availableCount = roomItems.orEmpty().size)
            wardrobeLoadFailed -> ShuffleUiState.Content(
                realShuffleDeck,
                warning = "显示的是上次读到的单品",
            )
            else -> ShuffleUiState.Content(realShuffleDeck)
        }
    }
    val activeShuffleController =
        todayViewModel.activeShuffleController(demoSession)
    /**
     * 洗牌喜欢落库（Issue #166）：同一组合固定搭配 id，喜欢与撤销
     * 只改 isLiked 标记，与收藏双列表不合并；已有记录保留收藏标记。
     * 落库失败返回 false，界面停在当前卡不报已存到喜欢。
     * 与今日右滑共用 likedOutfitId 规范 id 并先按同组单品查找
     * （Issue #168 终审 P1）：跨入口喜欢同一套不重复建卡，
     * 旧 shuffle-like- 记录也按同组复用。
     */
    suspend fun persistShuffleLike(outfit: TodayOutfit, liked: Boolean): Boolean {
        val repository = outfitRepository ?: return false
        val itemIds = outfit.items.map { it.id }
        if (itemIds.any { it.isBlank() } ||
            itemIds.distinct().size != itemIds.size
        ) {
            return false
        }
        val lockedIds = activeShuffleController
            ?.takeIf { controller ->
                controller.current.items.map { it.id }.toSet() == itemIds.toSet()
            }
            ?.let { controller ->
                controller.lockedSlots
                    .mapNotNull { slot -> controller.current.items.getOrNull(slot)?.id }
            }
            .orEmpty()
        val outfitId = likedOutfitId(itemIds)
        return likeMutex.withLock { try {
            val existing = repository.observeOutfits().first()
                .firstOrNull { sameItemSet(it.itemIds, itemIds) }
                ?: repository.getOutfit(outfitId)
            when {
                existing != null ->
                    repository.updateLiked(existing.id, liked) != null
                !liked -> true
                else -> {
                    repository.upsertOutfit(
                        Outfit(
                            id = outfitId,
                            name = "洗牌搭配",
                            itemIds = itemIds,
                            lockedItemIds = lockedIds,
                            aiReason = outfit.reason.takeIf { it.isNotBlank() },
                            isLiked = true,
                        ),
                    )
                    true
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // 不换随机 id 重试：撤销按固定 id 查询，随机记录会让
            // 撤销查不到却报成功。固定 id 写不进去就如实失败可重试。
            false
        } }
    }
    var likesMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(outfitRepository, outfitReloadKey) {
        try {
            outfitRepository?.observeOutfits()?.collect {
                roomOutfits = it
                outfitLoadFailed = false
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // 首次读取失败记失败（复评 P1）：今日守卫等 roomOutfits，
            // 不记失败会永久加载；重试递增 outfitReloadKey 真重订。
            outfitLoadFailed = true
            if (roomOutfits == null) {
                todayViewModel.applyOutfitLoadFailure()
            }
        }
    }
    // 搭配页收藏状态恢复（Issue #364 终审 P1）：进程重建后当前选择
    // 与某套已收藏搭配单品集合一致时，顶栏书签回填充态，
    // 再点走取消收藏而不是新建一套。
    LaunchedEffect(roomOutfits, matchController.revision, demoSession) {
        if (!demoSession) {
            roomOutfits?.filter { it.isFavorite }?.forEach {
                matchController.restoreFavorite(it.id, it.itemIds)
            }
        }
    }
    // 喜欢页只读 observeLikedOutfits 的 isLiked 真实搭配，与收藏
    // 双列表不合并（Issue #168）；失败保留上一份并明示，重试真重订。
    LaunchedEffect(outfitRepository, likedReloadKey) {
        try {
            outfitRepository?.observeLikedOutfits()?.collect {
                likedOutfits = it
                likedLoadFailed = false
                likedRefreshing = false
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            likedLoadFailed = true
            likedRefreshing = false
        }
    }
    // 撤销窗口五秒，宿主计时切页也到期；只收起入口，不再移除一次。
    LaunchedEffect(likeUndo) {
        val current = likeUndo
        if (current != null) {
            delay(5000)
            // 只收起自己这一项，期间新写入的撤销入口不被旧计时清掉。
            if (likeUndo == current) likeUndo = null
        }
    }
    // 单品列表没读出来时同样算失败，不把缺失判定做假。
    val likesState = remember(
        likedOutfits, roomItems, likedLoadFailed, wardrobeLoadFailed,
        likedRefreshing, wardrobeRefreshing, outfitRepository, demoSession,
    ) {
        if (outfitRepository == null && !demoSession) {
            // 生产缺仓储明示错误，不拿空列表冒充还没有喜欢。
            LikesUiState.Error(
                "本地库还没接好，重新打开 App 再试。",
            )
        } else {
            likesUiState(
                outfits = likedOutfits,
                items = roomItems,
                loadFailed = likedLoadFailed || wardrobeLoadFailed,
                refreshing = likedRefreshing || wardrobeRefreshing,
            )
        }
    }
    fun retryLikes() {
        if (outfitRepository == null) {
            likedLoadFailed = true
            likedRefreshing = false
        } else {
            likedLoadFailed = false
            likedRefreshing = true
            likedReloadKey++
        }
        retryRoomItems()
    }
    // 点收藏/喜欢卡进试穿的所选套组装：只带未删单品，部分缺失也
    // 能看剩下的；成员全缺失返回空，调用方明示不拿今日搭配顶替。
    fun selectedTodayOutfit(outfit: Outfit): TodayOutfit? {
        val itemById = roomItems.orEmpty()
            .filter { it.deletedAt == null }.associateBy { it.id }
        val members = outfit.itemIds.mapNotNull { itemById[it] }
        if (members.isEmpty()) return null
        return TodayOutfit(
            id = outfit.id,
            weatherLine = "",
            reason = outfit.aiReason ?: "",
            items = members.map { item ->
                TodayItem(
                    name = item.name,
                    detail = item.colorName ?: "",
                    kind = when (matchSlotFor(item.category)) {
                        MatchSlot.TOP -> GarmentKind.TOP
                        MatchSlot.BOTTOM -> GarmentKind.BOTTOM
                        MatchSlot.OUTERWEAR -> GarmentKind.COAT
                        MatchSlot.SHOES -> GarmentKind.SHOES
                        MatchSlot.ACCESSORY -> GarmentKind.BAG
                    },
                    id = item.id,
                    photoHash = item.photoHash.takeIf { it.isNotBlank() },
                    category = item.category,
                    warmth = item.tagParams?.warmth,
                )
            },
            tryOnPhotoHash = outfit.tryOnPhotoHash?.takeIf { it.isNotBlank() },
            isFavorite = outfit.isFavorite,
            isLiked = outfit.isLiked,
        )
    }
    LaunchedEffect(outfitRepository, favoritesReloadKey) {
        try {
            outfitRepository?.observeFavoriteOutfits()?.collect {
                favoriteOutfits = it
                favoritesLoadFailed = false
                favoritesRefreshing = false
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // 保留上一份收藏列表并明示没能更新，重试真重订。
            favoritesLoadFailed = true
            favoritesRefreshing = false
        }
    }
    // 撤销窗口五秒，宿主计时切页也到期；只收起入口，不再移除一次。
    LaunchedEffect(favoriteUndo) {
        if (favoriteUndo != null) {
            delay(5000)
            favoriteUndo = null
        }
    }
    val favoritesState = remember(
        favoriteOutfits, roomItems, favoritesLoadFailed, wardrobeLoadFailed,
        favoritesRefreshing, wardrobeRefreshing, demoSession, demoRemovedFavoriteIds,
        outfitRepository, itemRepository,
    ) {
        when {
            demoSession -> FavoritesUiState.Content(
                demoFavoriteEntries.filter { it.id !in demoRemovedFavoriteIds },
            )
            outfitRepository == null || itemRepository == null ->
                FavoritesUiState.Error("本地库还没接好，重新打开 App 再试。", canRetry = false)
            else -> favoritesUiState(
                favoriteOutfits = favoriteOutfits,
                items = roomItems,
                favoritesLoadFailed = favoritesLoadFailed,
                itemsLoadFailed = wardrobeLoadFailed,
                refreshing = favoritesRefreshing || wardrobeRefreshing,
            )
        }
    }
    fun retryFavorites() {
        if (outfitRepository == null) {
            favoritesLoadFailed = true
            favoritesRefreshing = false
        } else {
            favoritesLoadFailed = false
            favoritesRefreshing = true
            favoritesReloadKey++
        }
        retryRoomItems()
    }
    var editExternalMessage by remember { mutableStateOf<String?>(null) }
    var wardrobeActionMessage by remember { mutableStateOf<String?>(null) }
    var detailExternalMessage by remember { mutableStateOf<String?>(null) }
    // 详情删除快照（信任批 P0-7）：删除成功后单品从观察列表消失、
    // 解析成 Missing，靠快照保留已删除态与撤销入口；第二项记来源
    // 是否真实单品，撤销按来源分流，不按当前列表猜。
    var detailDeletedSnapshot by remember {
        mutableStateOf<Pair<ItemDetailData, Boolean>?>(null)
    }
    // 类别二级页编辑回流（Issue #651）：从类别页进编辑记来源，
    // 返回时停介绍页（令牌递增），改了类别则原地换新类别页定位。
    var categoryEditOrigin by remember {
        mutableStateOf<Pair<String, String>?>(null)
    }
    var categoryReturnIntroToken by remember { mutableStateOf(0L) }
    LaunchedEffect(navState.currentEntry.route) {
        val route = navState.currentEntry.route
        if (route != WenwenRoute.WardrobeCategoryDetail &&
            route != WenwenRoute.EditItem
        ) {
            categoryEditOrigin = null
        }
    }
    var finalizeSessionSeq by remember { mutableIntStateOf(0) }
    var likedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    // 编辑会话来源与快照：删除后单品从本地库观察列表消失、演示会话也查不到，
    // 靠快照保留撤销删除入口，不被缺失态顶掉。
    val editDemoById = remember { mutableMapOf<String, Boolean>() }
    val editSnapshotById = remember { mutableMapOf<String, EditUiState.Content>() }
    val editWasDeletedById = remember { mutableMapOf<String, Boolean>() }
    // 本会话上一笔整组回写的签名（Issue #270 冲突判定）。
    val lastWrittenPhotoSignatureById = remember { mutableMapOf<String, String>() }
    val editMutex = remember { Mutex() }
    // 编辑回写任务登记：点完成/返回先等回写落定，失败留在编辑页可见可重试，
    // 不让失败提示落在已离开的页面。
    val editJobs = remember { mutableListOf<kotlinx.coroutines.Job>() }
    var editLeaving by remember { mutableStateOf(false) }
    // 23–29 设置二级共享同一状态真源（Issue #88 集成）：初值读现有偏好键，
    // 变更即时落盘；09 与七页共用，23/28 同一开关、27 外观即时生效。
    // 备份/恢复/导出/清空走 BackupService 真执行；database 为空（预览/测试）
    // 时 executionWired=false，页面明示未接线，不报成功。
    val scope = rememberCoroutineScope()
    LaunchedEffect(analyticsLogger) {
        if (!demoSession && analyticsLogger != null) {
            analyticsLogger.pruneOnColdStart()
            logAnalytics(
                AnalyticsEventName.SESSION_STARTED,
                mapOf("entry" to "launcher"),
            )
        }
    }
    // 06/16/17 真数据接线（Refs #57 线 C）：相册选图/系统相机拍照后逐张
    // 复制压缩三档 WebP 进应用目录，模拟识别带演示标签，拍完汇总一律
    // 进待确认队列落盘（高置信也不直入库，Issue #300），17 页确认后真写 Room。
    // itemRepository 或 photoStore 为空时（预览/旧测试）保持原演示接线。
    val intakeReal = itemRepository != null && photoStore != null
    val intakeStore = remember(context, intakeQueueStore) {
        intakeQueueStore ?: FileIntakeQueueStore(File(context.filesDir, "intake"))
    }
    val intakeService = remember(itemRepository, intakeStore) {
        itemRepository?.let { IntakeService(it, intakeStore) }
    }
    var intakeQueue by remember { mutableStateOf<List<PendingItem>>(emptyList()) }
    var intakeLoadError by remember { mutableStateOf<String?>(null) }
    var importNotice by remember { mutableStateOf<String?>(null) }
    // 品类分布点跳衣橱筛选请求（Issue #237）：序号加筛选，衣橱消费后应用。
    var wardrobeFilterRequest by remember {
        mutableStateOf<Pair<Long, WardrobeFilter>?>(null)
    }
    var museImporting by remember { mutableStateOf(false) }
    var museImportJob by remember { mutableStateOf<Job?>(null) }
    // 标签包过程（Issue #239）：进度三阶段件数与完成摘要弹窗，宿主持有。
    var museProgress by remember { mutableStateOf<MuseImportProgress?>(null) }
    var museSummary by remember { mutableStateOf<MuseImportSummary?>(null) }
    var intakeShots by remember { mutableStateOf<List<CapturedShot>>(emptyList()) }
    var intakeSource by remember { mutableStateOf(CaptureSource.BURST) }
    var intakeCameraDenied by remember { mutableStateOf(false) }
    // 永久拒绝与相机不可用分开（Issue #312）：前者去设置开启，
    // 后者是无相机应用等启动失败，不冒充权限问题。
    var intakeCameraPermanentlyDenied by remember { mutableStateOf(false) }
    var intakeCameraUnavailable by remember { mutableStateOf(false) }
    val cameraPrefs = remember {
        context.getSharedPreferences("settings-ui", Context.MODE_PRIVATE)
    }
    var intakeDraftRestored by remember { mutableStateOf(false) }
    var pendingSessionSeq by remember { mutableIntStateOf(0) }
    val intakeMutex = remember { Mutex() }
    // 草稿与队列整表保存走单线程有序写入：按事件提交顺序落盘，
    // 旧快照不许覆盖新快照。所有队列/草稿文件写都经此调度器。
    val intakePersistDispatcher = remember {
        Dispatchers.IO.limitedParallelism(1)
    }
    // 互斥覆盖完整读改写（含 Room 写库挂起点），调度器保证取锁顺序即事件顺序。
    val intakePersistMutex = remember { Mutex() }
    // 草稿保存序号门禁：旧快照不覆盖新快照，清理相机缓存前可等待确认落盘。
    val intakeDraftPersister = remember(intakeStore) {
        IntakeDraftPersister { shots -> intakeStore.saveDraft(shots) }
    }
    // 已确认出队的件 id：旧会话整表回写时过滤，防已入库件回队列。
    val intakeConfirmedIds = remember { mutableSetOf<String>() }
    // 待确认已删除件 id（Issue #234）：队列合并时不复活，撤销时移出。
    val intakeDeletedIds = remember { mutableSetOf<String>() }
    var intakeDraftCorrupt by remember { mutableStateOf(false) }
    var intakeQueueLoadFailed by remember { mutableStateOf(false) }
    // 原图恢复引用持久化在草稿 shot 的 sourceUri 里：相机缓存文件在
    // 照片复制拿到哈希之前一直可凭它重试，进程重启不丢唯一原图。
    var pendingCameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingRetakeItemId by rememberSaveable { mutableStateOf<String?>(null) }
    // B 手动添加拍照中（Issue #299）：与连拍、重拍共用相机启动器，
    // 靠这个标记分流结果；进程回收后凭它回收手动照片不走识别。
    var pendingManualCamera by rememberSaveable { mutableStateOf(false) }
    // 手动添加成功直达一屏表单的件 id，普通进待确认先看总览。
    var pendingFocusItemId by remember { mutableStateOf<String?>(null) }
    // 启动恢复门禁：草稿和队列读完前到达的相机/相册结果先暂存，
    // 恢复合并后按顺序放行，不整表覆盖旧草稿、不放弃旧草稿。
    val intakeRestoreBuffer = remember { IntakeRestoreBuffer<() -> Unit>() }
    // 17 页重拍失败反馈：权限拒绝、相机启动失败、照片没存上都在 17 页
    // 明示并给相册替换/重新申请权限，不只改 16 页的拒绝状态。
    var intakeRetakeNotice by remember { mutableStateOf<String?>(null) }
    var intakeQualityNotice by remember { mutableStateOf<String?>(null) }
    var intakeQualityNoticeItemId by remember { mutableStateOf<String?>(null) }

    fun deleteCameraCache(uri: Uri) {
        // 只删应用自己的相机缓存文件，相册原图永远不动。
        if (uri.authority == "${context.packageName}.fileprovider") {
            runCatching { context.contentResolver.delete(uri, null, null) }
        }
    }

    fun deleteShotSource(shot: CapturedShot) {
        shot.sourceUri?.let { deleteCameraCache(Uri.parse(it)) }
    }

    fun refreshPhotoPaths(items: List<PendingItem>): List<PendingItem> =
        items.map { item ->
            val hash = item.photoHash
            if (hash != null && photoStore != null) {
                item.copy(photoPath = photoStore.resolve(hash, PhotoTier.LIST).absolutePath)
            } else {
                item
            }
        }

    fun persistDraft(shots: List<CapturedShot>) {
        if (intakeDraftCorrupt) return
        // 恢复完成前不许整表保存：新输入已暂存，恢复合并后统一落盘。
        if (intakeReal && !intakeRestoreBuffer.restored) return
        val sequence = intakeDraftPersister.nextSequence()
        val job = scope.launch(intakePersistDispatcher) {
            if (!intakeDraftPersister.persist(sequence, shots)) {
                intakeLoadError = "录入草稿没存上，照片已保留，退出前先确认完"
            }
        }
        // 任务在真正保存之前被取消时 persist 没机会解除序号
        // pending，在这里放弃序号，取消的快照不永久阻塞
        // 来源清理；已保存完的序号重复放弃无副作用。
        job.invokeOnCompletion { cause ->
            if (cause is CancellationException) {
                intakeDraftPersister.abandonSequence(sequence)
            }
        }
    }

    /**
     * 可等待的草稿保存：返回 true 表示这份或更新的快照已落盘，
     * 不表示这份快照本身在磁盘上。删相机缓存原图走
     * persistDraftAndDeleteSource、导入前确认来源引用走
     * persistSourceDraftAwait，都按实际落盘快照校验，
     * 不许只看这个 Boolean。失败明示错误并返回 false，
     * 来源文件与 sourceUri 都保留。恢复合并保存也走这里，
     * 不受恢复门禁拦截——它就是放行前的屏障本身。
     * 等待期间被取消时放弃序号，取消不阻塞后续清理。
     */
    suspend fun persistDraftAwait(shots: List<CapturedShot>): Boolean {
        if (intakeDraftCorrupt) return false
        val sequence = intakeDraftPersister.nextSequence()
        val persisted = try {
            withContext(intakePersistDispatcher) {
                intakeDraftPersister.persist(sequence, shots)
            }
        } catch (e: CancellationException) {
            intakeDraftPersister.abandonSequence(sequence)
            throw e
        }
        if (!persisted) {
            intakeLoadError = "录入草稿没存上，照片已保留，退出前先确认完"
        }
        return persisted
    }

    /**
     * 导入前来源门禁：保存草稿并按实际落盘的最新快照确认
     * [shotId] 仍带 [sourceUri]，确认后才许开始复制导入。
     * 更新快照已移除这一件或清掉来源时返回 false 不导入，
     * 不拿 persist 的 Boolean 当恢复引用已落盘的证据，
     * 杀进程后重启仍有来源可恢复才开始复制。失败明示由
     * 调用方按这一件的状态处理，这里不先报草稿错误。
     */
    suspend fun persistSourceDraftAwait(
        shots: List<CapturedShot>,
        shotId: String,
        sourceUri: String,
    ): Boolean {
        if (intakeDraftCorrupt) return false
        val sequence = intakeDraftPersister.nextSequence()
        return try {
            withContext(intakePersistDispatcher) {
                intakeDraftPersister.persistAndConfirmSourceReference(
                    sequence, shots, shotId, sourceUri,
                )
            }
        } catch (e: CancellationException) {
            intakeDraftPersister.abandonSequence(sequence)
            throw e
        }
    }

    /**
     * 保存草稿并在实际落盘的最新快照确认 [shotId] 不再引用来源、
     * 且没有未解除的更新序号后，才执行 [deleteSource] 删相机
     * 缓存原图。清理被仍带 sourceUri 的更新快照取代或被
     * pending 序号拦截时不删，调用方把来源引用恢复回内存并
     * 可等待地重新持久化，内存与磁盘不分叉；保存失败明示
     * 错误，来源文件与引用都保留。等待期间被取消时放弃序号。
     */
    suspend fun persistDraftAndDeleteSource(
        shots: List<CapturedShot>,
        shotId: String,
        deleteSource: () -> Unit,
    ): SourceCleanupResult {
        if (intakeDraftCorrupt) return SourceCleanupResult.PERSIST_FAILED
        val sequence = intakeDraftPersister.nextSequence()
        val result = try {
            withContext(intakePersistDispatcher) {
                intakeDraftPersister.persistAndDeleteSource(
                    sequence, shots, shotId, deleteSource,
                )
            }
        } catch (e: CancellationException) {
            intakeDraftPersister.abandonSequence(sequence)
            throw e
        }
        if (result == SourceCleanupResult.PERSIST_FAILED) {
            intakeLoadError = "录入草稿没存上，照片已保留，退出前先确认完"
        }
        return result
    }

    fun updateShot(shot: CapturedShot) {
        intakeShots = intakeShots.map { if (it.id == shot.id) shot else it }
        persistDraft(intakeShots)
    }

    fun processIntakeUri(uri: Uri, source: CaptureSource, label: String, shotId: String) {
        val store = photoStore ?: return
        scope.launch {
            intakeMutex.withLock {
                var intakeStage = "import"
                try {
                    // 复制之前先把带来源 Uri 的草稿落盘，并按实际
                    // 落盘的最新快照确认这一件仍带这个来源引用：
                    // 复制失败或进程被回收后，重启仍能凭草稿里的
                    // 来源重试同一张原图。只看保存 Boolean 不够，
                    // 更新快照已移除这一件或清掉来源时保存仍报
                    // 成功，照常导入会在杀进程后无恢复引用。
                    // 确认失败就停止本次导入：这一件还在且没哈希
                    // 时转可重试失败并明示，来源文件不动；这一件
                    // 已被移除或已有哈希可恢复时不误报失败。
                    val qualityImport = importAfterSourcePersisted(
                        persistSourceDraft = {
                            persistSourceDraftAwait(
                                intakeShots, shotId, uri.toString(),
                            )
                        },
                        onPersistFailed = {
                            val current = intakeShots
                                .firstOrNull { it.id == shotId }
                            if (current != null && current.photoHash == null) {
                                updateShot(
                                    current.copy(
                                        status = ShotStatus.FAILED,
                                        confidence = null,
                                        failureReason =
                                            "草稿没存上，这张先没导入，" +
                                            "照片已保留，只重试这一件",
                                        sourceUri = current.sourceUri
                                            ?: uri.toString(),
                                    ),
                                )
                                intakeLoadError =
                                    "录入草稿没存上，这张先没导入，" +
                                    "照片已保留，只重试这一件"
                            }
                        },
                    ) {
                        withContext(Dispatchers.IO) {
                            store.importFromUriWithQuality(
                                context.contentResolver, uri,
                            )
                        }
                    } ?: return@withLock
                    val imported = qualityImport.imported
                    // 近似图提示（Issue #337）：新图与已有单品缩略图
                    // 现算 pHash 比对，近似只提示不自动合并覆盖，
                    // 继续录入生成新单品，移除只删这一件待录入。
                    // 近似提示是非阻塞提醒：仓储读取或比对失败只跳过
                    // 提示，不阻断照片落盘和识别。
                    val nearDuplicateWarning = try {
                        withContext(Dispatchers.IO) {
                            // 衣橱流还没加载完时直接读仓储首帧，不静默跳过。
                            val existingItems = roomItems
                                ?: itemRepository?.observeItems()?.first()
                                ?: emptyList()
                            nearDuplicateWarningFor(
                                newThumb = imported.files[PhotoTier.THUMB],
                                existingItems = existingItems,
                                thumbFileFor = { hash ->
                                    store.resolve(hash, PhotoTier.THUMB)
                                },
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                    // 照片三档一落盘先把带哈希的草稿等确认落盘，进程
                    // 回收后可凭哈希恢复识别；此时来源引用还在草稿里。
                    val currentShot = intakeShots.firstOrNull { it.id == shotId }
                    if (currentShot != null) {
                        intakeShots = intakeShots.map {
                            if (it.id == shotId) {
                                it.copy(
                                    photoHash = imported.photoHash,
                                    thumbPath = imported.files[PhotoTier.THUMB]
                                        ?.absolutePath,
                                    qualityWarning = qualityImport.warning,
                                    nearDuplicateWarning = nearDuplicateWarning,
                                )
                            } else {
                                it
                            }
                        }
                        persistDraftAwait(intakeShots)
                    }
                    intakeStage = "recognize"
                    val outcome = recognizer.recognize(imported, source)
                    val recognition = outcome.pending.copy(id = "pending-$shotId")
                    val readyShot = CapturedShot(
                        id = shotId,
                        label = label,
                        status = ShotStatus.READY,
                        confidence = outcome.confidence,
                        photoHash = imported.photoHash,
                        thumbPath = imported.files[PhotoTier.THUMB]?.absolutePath,
                        recognition = recognition,
                        // 哈希已落盘，来源引用清理，凭哈希恢复。
                        sourceUri = null,
                        qualityWarning = qualityImport.warning,
                        nearDuplicateWarning = nearDuplicateWarning,
                    )
                    intakeShots = intakeShots.map {
                        if (it.id == shotId) readyShot else it
                    }
                    // 带哈希、清来源的草稿确认落盘、且实际落盘的
                    // 最新快照不再引用来源后才删相机缓存原图：
                    // 保存失败或清理快照被带来源的更新快照取代时
                    // 不删，重启可凭哈希或来源恢复，不丢唯一原图。
                    val cleanup = persistDraftAndDeleteSource(
                        intakeShots, shotId,
                    ) { deleteCameraCache(uri) }
                    if (cleanup != SourceCleanupResult.DELETED) {
                        // 没删成（被 pending 序号拦截或保存失败）：
                        // 来源引用恢复回内存，并可等待地重新持久化
                        // 确认落盘，内存与磁盘不分叉；重新持久化
                        // 的序号更高，pending 的旧快照之后只会被
                        // 取代跳过，不把已清来源的草稿写回来。
                        // 后续清理确认前不删缓存。
                        intakeShots = intakeShots.map {
                            if (it.id == shotId) {
                                it.copy(sourceUri = uri.toString())
                            } else {
                                it
                            }
                        }
                        persistDraftAwait(intakeShots)
                    }
                    logAnalytics(
                        AnalyticsEventName.INTAKE_COMPLETED,
                        mapOf(
                            "source" to when (source) {
                                CaptureSource.BURST -> "camera"
                                CaptureSource.ALBUM -> "album"
                                CaptureSource.WORN_SINGLE -> "worn_single"
                            },
                            "saved_count" to 1,
                            "needs_confirm_count" to 1,
                        ),
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: PhotoImportException.QualityRejected) {
                    logAnalytics(
                        AnalyticsEventName.INTAKE_FAILED,
                        mapOf(
                            "source" to when (source) {
                                CaptureSource.BURST -> "camera"
                                CaptureSource.ALBUM -> "album"
                                CaptureSource.WORN_SINGLE -> "worn_single"
                            },
                            "failure_code" to when (e.kind) {
                                com.wenwen.wardrobe.data.photo
                                    .PhotoQualityIssueKind.UNDECODABLE ->
                                    "undecodable"
                                else -> "too_small"
                            },
                            "stage" to "import",
                        ),
                    )
                    // 质检硬拦截（Issue #336）：识别前挡下，不落盘不识别。
                    // 重试同一张必然再失败，只明示原因，移除后换一张。
                    val current = intakeShots.firstOrNull { it.id == shotId }
                    updateShot(
                        (current ?: CapturedShot(id = shotId, label = label)).copy(
                            status = ShotStatus.FAILED,
                            confidence = null,
                            failureReason = e.message,
                            sourceUri = current?.sourceUri ?: uri.toString(),
                            qualityHardFailure = true,
                        ),
                    )
                } catch (e: Exception) {
                    logAnalytics(
                        AnalyticsEventName.INTAKE_FAILED,
                        mapOf(
                            "source" to when (source) {
                                CaptureSource.BURST -> "camera"
                                CaptureSource.ALBUM -> "album"
                                CaptureSource.WORN_SINGLE -> "worn_single"
                            },
                            "failure_code" to "unknown",
                            "stage" to intakeStage,
                        ),
                    )
                    // 失败不丢照片：来源 Uri 留在草稿里落盘，只重试这一件，
                    // 进程重启后仍能重试同一张相机原图。
                    val current = intakeShots.firstOrNull { it.id == shotId }
                    updateShot(
                        (current ?: CapturedShot(id = shotId, label = label)).copy(
                            status = ShotStatus.FAILED,
                            confidence = null,
                            failureReason = (e as? PhotoImportException)?.message
                                ?: if (uri.authority ==
                                    "${context.packageName}.fileprovider"
                                ) {
                                    "这张没处理成功，照片已保留，只重试这一件"
                                } else {
                                    // 相册 Uri 不是可靠恢复源：授权可能随
                                    // 进程重启失效，明示重新选图路径。
                                    "这张没处理成功，只重试这一件；" +
                                        "相册原图失效时移除这一件后重新选图"
                                },
                            sourceUri = current?.sourceUri ?: uri.toString(),
                        ),
                    )
                }
            }
        }
    }

    fun enqueueIntakeUri(uri: Uri, source: CaptureSource) {
        // 同一张相机缓存图不重复入队：恢复回收与相机回调先后到达时只录一次。
        if (uri.authority == "${context.packageName}.fileprovider" &&
            intakeShots.any { it.sourceUri == uri.toString() }
        ) {
            return
        }
        val shotId = IntakeService.newShotId()
        logAnalytics(
            AnalyticsEventName.INTAKE_STARTED,
            mapOf(
                "source" to when (source) {
                    CaptureSource.BURST -> "camera"
                    CaptureSource.ALBUM -> "album"
                    CaptureSource.WORN_SINGLE -> "worn_single"
                },
                "selected_count" to 1,
            ),
        )
        val label = "第${intakeShots.size + 1}件"
        intakeShots = intakeShots + CapturedShot(
            id = shotId,
            label = label,
            sourceUri = uri.toString(),
        )
        persistDraft(intakeShots)
        processIntakeUri(uri, source, label, shotId)
    }

    fun retryFailedIntake() {
        intakeShots.filter {
            it.status == ShotStatus.FAILED && !it.qualityHardFailure
        }.forEach { shot ->
            val uri = shot.retrySourceUri?.let { Uri.parse(it) }
            when {
                uri != null -> {
                    updateShot(
                        shot.copy(status = ShotStatus.RECOGNIZING, failureReason = null),
                    )
                    processIntakeUri(uri, intakeSource, shot.label, shot.id)
                }
                shot.photoHash != null && shot.recognition == null -> {
                    // 照片已落盘、识别被进程回收打断：凭哈希重跑识别。
                    val store = photoStore
                    if (store != null) {
                        updateShot(
                            shot.copy(status = ShotStatus.RECOGNIZING, failureReason = null),
                        )
                        scope.launch {
                            intakeMutex.withLock {
                                try {
                                    val imported = com.wenwen.wardrobe.data.photo.ImportedPhoto(
                                        photoHash = shot.photoHash,
                                        cutoutHash = null,
                                        files = PhotoTier.REQUIRED.associateWith {
                                            store.resolve(shot.photoHash, it)
                                        },
                                        deduplicated = true,
                                        totalBytes = 0,
                                    )
                                    val outcome = recognizer.recognize(imported, intakeSource)
                                    val readyShot = shot.copy(
                                        status = ShotStatus.READY,
                                        confidence = outcome.confidence,
                                        failureReason = null,
                                        recognition = outcome.pending
                                            .copy(id = "pending-${shot.id}"),
                                        sourceUri = null,
                                    )
                                    intakeShots = intakeShots.map {
                                        if (it.id == shot.id) readyShot else it
                                    }
                                    // 清来源的草稿确认落盘、且落盘最新
                                    // 快照不再引用来源、没有未解除的
                                    // 更新序号后才删相机缓存；没删成
                                    // 把来源引用恢复回内存并可等待地
                                    // 重新持久化，内存与磁盘不分叉，
                                    // 来源文件与引用都保留。
                                    val cleanup = persistDraftAndDeleteSource(
                                        intakeShots, shot.id,
                                    ) { deleteShotSource(shot) }
                                    if (cleanup != SourceCleanupResult.DELETED) {
                                        intakeShots = intakeShots.map {
                                            if (it.id == shot.id) {
                                                it.copy(sourceUri = shot.sourceUri)
                                            } else {
                                                it
                                            }
                                        }
                                        persistDraftAwait(intakeShots)
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    updateShot(
                                        shot.copy(
                                            status = ShotStatus.FAILED,
                                            failureReason = "识别没完成，照片已保留，只重试这一件",
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
                shot.photoHash != null && shot.recognition != null -> {
                    // 照片和识别都在，失败在汇总写库：回到就绪，重新点拍完了提交，
                    // 同一单品 id 复用，不重复建行。
                    updateShot(
                        shot.copy(
                            status = ShotStatus.READY,
                            confidence = shot.recognition.confidencePercent / 100f,
                            failureReason = null,
                        ),
                    )
                }
                else -> updateShot(
                    shot.copy(
                        failureReason = "原图来源已失效，移除这一件后重新选图",
                    ),
                )
            }
        }
    }

    val albumLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 30),
    ) { uris ->
        // 恢复完成前选图结果先暂存，旧草稿合并后再按顺序入队。
        if (intakeRestoreBuffer.offer {
                uris.forEach { enqueueIntakeUri(it, CaptureSource.ALBUM) }
            }
        ) {
            return@rememberLauncherForActivityResult
        }
        uris.forEach { enqueueIntakeUri(it, CaptureSource.ALBUM) }
    }
    fun launchAlbum() {
        // 相册只是替代路径，不等于相机权限已恢复（Issue #312）：
        // 取消选图后被拒横幅保留，已拍照常可确认，不清拒绝态。
        try {
            albumLauncher.launch(
                PickVisualMediaRequest(
                    ActivityResultContracts.PickVisualMedia.ImageOnly,
                ),
            )
        } catch (e: Exception) {
            intakeLoadError = "相册打不开，换个方式录入，已拍的保留"
        }
    }

    /**
     * Muse 标签包导入（Issue #222）：有界流式读包，压缩包上限先于整包
     * 驻留内存校验；整包校验在数据层先行，拒绝零副作用。取消不回滚：
     * 已进待确认的保留，重新导入同一包按 partial 续导。导入后重读
     * 持久化队列再跳转，不拿旧队列开待确认页。
     */
    fun importMuseFromUri(uri: Uri) {
        val store = photoStore ?: return
        val service = intakeService ?: run {
            importNotice = "本地库还没接好，标签包还没导入"
            return
        }
        if (museImporting) return
        if (roomItems == null) {
            importNotice = "衣橱还在读取，稍后再选标签包"
            return
        }
        if (wardrobeLoadFailed || intakeQueueLoadFailed || intakeDraftCorrupt) {
            importNotice = "衣橱、待确认或草稿读取失败，先别重复录入，重启 App 再试"
            return
        }
        museImporting = true
        museProgress = null
        museSummary = null
        importNotice = "正在校验标签包，整包通过才导入…"
        museImportJob = scope.launch {
            try {
                val summary = intakeMutex.withLock {
                    if (roomItems == null || wardrobeLoadFailed ||
                        intakeQueueLoadFailed || intakeDraftCorrupt
                    ) {
                        return@withLock null
                    }
                    val bytes = withContext(Dispatchers.IO) {
                        val input = context.contentResolver.openInputStream(uri)
                            ?: error("标签包打不开")
                        input.use { stream ->
                            val out = java.io.ByteArrayOutputStream()
                            val buffer = ByteArray(64 * 1024)
                            var total = 0L
                            while (true) {
                                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                val read = stream.read(buffer)
                                if (read < 0) break
                                total += read
                                if (total > MUSE_PACKAGE_MAX_BYTES) {
                                    error("标签包太大了，换个小一点的包再导入")
                                }
                                out.write(buffer, 0, read)
                            }
                            out.toByteArray()
                        }
                    }
                    withContext(Dispatchers.IO) {
                        service.importMusePackage(
                            bytes,
                            importPhoto = {
                                if (museImportJob?.isCancelled == true) {
                                    throw CancellationException("用户取消导入")
                                }
                                store.importPhoto(it)
                            },
                            onProgress = { museProgress = it },
                        )
                    }
                }
                if (summary == null) {
                    importNotice = "衣橱、待确认或草稿读取失败，先别重复录入"
                    return@launch
                }
                // 重读持久化队列刷新状态，失败不拿旧队列跳转。
                val queue = withContext(intakePersistDispatcher) {
                    runCatching { refreshPhotoPaths(intakeStore.loadPending()) }
                        .getOrNull()
                }
                if (queue == null) {
                    importNotice = "标签包已处理，但待确认读取失败，重启 App 再看"
                    return@launch
                }
                intakeQueue = queue
                importNotice = when {
                    summary.state.name == "REJECTED" ->
                        summary.message ?: "这个标签包没通过校验，没有导入"
                    summary.alreadyImported ->
                        "这个标签包已经导入过了，去待确认核对"
                    summary.queued > 0 ->
                        "已导入 ${summary.queued} 件到待确认" +
                            (if (summary.skippedDuplicates > 0) {
                                "，跳过重复 ${summary.skippedDuplicates} 件"
                            } else {
                                ""
                            }) +
                            (if (summary.failed > 0) {
                                "，${summary.failed} 件没存上，重新导入同一包可续上"
                            } else {
                                ""
                            })
                    summary.skippedDuplicates > 0 ->
                        "这些衣服已经有了，跳过重复 ${summary.skippedDuplicates} 件"
                    else -> summary.message ?: "标签包里没有可导入的衣服"
                }
                // 摘要弹窗先给朋友看包详情与失败详情，去待确认由她点，
                // 不再导入完直接跳转打断（Issue #239）。
                if (summary.queued > 0 || summary.alreadyImported) {
                    pendingState = PendingUiState.Content(queue)
                    pendingSessionSeq++
                }
                museSummary = summary
            } catch (e: CancellationException) {
                val queue = withContext(
                    kotlinx.coroutines.NonCancellable + intakePersistDispatcher,
                ) {
                    runCatching { refreshPhotoPaths(intakeStore.loadPending()) }
                        .getOrNull()
                }
                if (queue != null) intakeQueue = queue
                importNotice = "已取消导入，已导入的留在待确认，重新导入同一包可续上"
            } catch (e: Exception) {
                importNotice = e.message?.takeIf { it.contains("标签包") }
                    ?: "标签包没导入成功，换个包再试，已录的保留"
            } finally {
                museImporting = false
                museImportJob = null
                museProgress = null
            }
        }
    }

    val museLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            if (intakeRestoreBuffer.offer { importMuseFromUri(uri) }) {
                return@rememberLauncherForActivityResult
            }
            importMuseFromUri(uri)
        }
    }
    fun launchMuse() {
        try {
            museLauncher.launch(
                arrayOf(
                    "application/zip",
                    "application/x-zip-compressed",
                    "application/octet-stream",
                ),
            )
        } catch (e: Exception) {
            importNotice = "文件选择打不开，换个方式录入，已拍的保留"
        }
    }


    /**
     * 17 页换照片：重拍或相册选一张，三档落盘后只换队列里这一件的
     * 照片字段，用户已填的品类、季节保留，不另录一件。
     * 失败在 17 页明示并保留恢复入口；相机缓存文件用完清理，
     * 相册原图不动。
     */
    fun replacePendingPhoto(uri: Uri, retakeId: String) {
        val store = photoStore ?: return
        scope.launch {
            intakeMutex.withLock {
                try {
                    val qualityImport = withContext(Dispatchers.IO) {
                        store.importFromUriWithQuality(context.contentResolver, uri)
                    }
                    val imported = qualityImport.imported
                    // 锁内以最新落盘队列为准，只换目标的照片字段；
                    // 目标已确认出队则不写回，已确认件不回队列。
                    val queue = withContext(intakePersistDispatcher) {
                        intakePersistMutex.withLock {
                            val latest = intakeStore.loadPending()
                                .filterNot { it.id in intakeConfirmedIds }
                            val merged = latest.map { item ->
                                if (item.id == retakeId) {
                                    // 换封面口径与裁剪旋转共用（Issue #338）。
                                    item.withCoverPhoto(
                                        newHash = imported.photoHash,
                                        newPhotoPath = imported.files[PhotoTier.LIST]
                                            ?.absolutePath,
                                        editedAt = System.currentTimeMillis(),
                                    )
                                } else {
                                    item
                                }
                            }
                            intakeStore.savePending(merged)
                            merged
                        }
                    }
                    intakeQueue = queue
                    pendingState = PendingUiState.Content(queue)
                    pendingSessionSeq++
                    intakeQualityNotice = qualityImport.warning
                    intakeQualityNoticeItemId = retakeId
                    deleteCameraCache(uri)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: PhotoImportException.QualityRejected) {
                    // 质检硬拦截：不换照片，原来的照片和选择保留，明示原因。
                    deleteCameraCache(uri)
                    intakeRetakeNotice = e.message +
                        "原来的照片保留，可以从相册选一张替换，或再拍一次。"
                } catch (e: Exception) {
                    deleteCameraCache(uri)
                    intakeRetakeNotice =
                        "这张照片没存上，原来的照片和选择保留。" +
                        "可以从相册选一张替换，或再拍一次。"
                }
            }
        }
    }

    /**
     * 17 页裁剪旋转（Issue #338）：读封面 MAIN 档变换生成新三档，
     * 成功只回调新哈希由本页更新草稿，确认后才入库，未确认不新增
     * 单品。恒等变换不生成新照片。失败回调 null，编辑器保原图
     * 和已填选择。抠图延后（#471），这里不接抠图服务。
     */
    fun cropRotatePendingPhoto(
        item: PendingItem,
        spec: PhotoEditSpec,
        done: (CropRotateResult?) -> Unit,
    ) {
        val store = photoStore
        val sourceHash = item.photoHash
        if (store == null || sourceHash == null) {
            done(null)
            return
        }
        scope.launch {
            val result = try {
                withContext(Dispatchers.IO) {
                    val mainFile = store.resolve(sourceHash, PhotoTier.MAIN)
                    if (!mainFile.isFile || mainFile.length() <= 0) {
                        throw PhotoImportException.Undecodable()
                    }
                    if (mainFile.length() > PhotoStore.MAX_SOURCE_BYTES) {
                        throw PhotoImportException.SourceTooLarge(mainFile.length())
                    }
                    val source = mainFile.readBytes()
                    val bounds = AndroidPhotoTransform.boundsOf(source)
                        ?: throw PhotoImportException.Undecodable()
                    if (spec.isIdentityFor(bounds.first, bounds.second)) {
                        CropRotateResult(
                            newHash = sourceHash,
                            photoPath = item.photoPath,
                            unchanged = true,
                        )
                    } else {
                        val transformed = AndroidPhotoTransform.transform(source, spec)
                        val imported = store.importPhoto(transformed)
                        CropRotateResult(
                            newHash = imported.photoHash,
                            photoPath = imported.files[PhotoTier.LIST]?.absolutePath,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            done(result)
        }
    }

    fun openPendingQueue(focusItemId: String? = null) {
        pendingFocusItemId = focusItemId
        pendingState = when {
            intakeLoadError != null && intakeQueue.isEmpty() ->
                PendingUiState.Error(intakeLoadError!!)
            intakeQueue.isEmpty() -> PendingUiState.Empty
            else -> PendingUiState.Content(intakeQueue)
        }
        pendingSessionSeq++
        navigator.navigate(WenwenRoute.PendingConfirm)
    }

    /**
     * B 手动添加（Issue #299）：照片落盘后建空表单件进同一待确认
     * 队列直达 A 一屏，不走识别、不做无照片件。去重：同一张照片
     * 已在待确认打开那件，已在衣橱明示不建第二件。取消拍或选
     * 不建件。识别失败件手动填成功后离开草稿，失败保留原草稿。
     */
    fun manualBlockedNotice(): String? = when {
        !intakeReal || intakeService == null -> "本地库还没接好，手动添加还没开始"
        roomItems == null -> "衣橱还在读取，稍后再手动添加"
        intakeQueueLoadFailed || intakeDraftCorrupt ->
            "待确认或草稿读取失败，先别重复录入，重启 App 再试"
        else -> null
    }

    fun wardrobePhotoHashes(): Set<String> =
        roomItems.orEmpty().flatMap { item ->
            listOf(item.photoHash) + item.photos.map { it.photoHash }
        }.toSet()

    fun enqueueManualItem(
        item: PendingItem,
        failedShot: CapturedShot?,
        qualityWarning: String? = null,
    ) {
        val service = intakeService ?: return
        scope.launch {
            try {
                val result = withContext(intakePersistDispatcher) {
                    intakePersistMutex.withLock {
                        service.enqueueManual(item, wardrobePhotoHashes())
                    }
                }
                when (result) {
                    is ManualEnqueueResult.Enqueued -> {
                        intakeQueue = refreshPhotoPaths(result.queue)
                        if (failedShot != null) {
                            intakeShots = intakeShots.filterNot {
                                it.id == failedShot.id
                            }
                            persistDraft(intakeShots)
                            deleteShotSource(failedShot)
                        }
                        importNotice = null
                        // 质检软提示随待确认页 notice 显示（Issue #336），
                        // 不写 importNotice，避免入队成功清掉后看不到。
                        intakeQualityNotice = qualityWarning
                        intakeQualityNoticeItemId = result.item.id
                        openPendingQueue(focusItemId = result.item.id)
                    }
                    is ManualEnqueueResult.AlreadyPending -> {
                        intakeQueue = refreshPhotoPaths(result.queue)
                        if (failedShot != null) {
                            intakeShots = intakeShots.filterNot {
                                it.id == failedShot.id
                            }
                            persistDraft(intakeShots)
                            deleteShotSource(failedShot)
                        }
                        importNotice = "这张照片已经在待确认里，打开那件继续填"
                        intakeQualityNotice = qualityWarning
                        intakeQualityNoticeItemId = result.existing.id
                        openPendingQueue(focusItemId = result.existing.id)
                    }
                    ManualEnqueueResult.AlreadyInWardrobe -> {
                        importNotice = "这张照片已经在衣橱里了，没有再建一件"
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                importNotice = "手动添加没存上，照片和已录的都保留，再试一次"
            }
        }
    }

    fun processManualUri(
        uri: Uri,
        extraPhotoHashes: List<String> = emptyList(),
        failedShot: CapturedShot? = null,
    ) {
        val store = photoStore ?: return
        manualBlockedNotice()?.let {
            importNotice = it
            return
        }
        scope.launch {
            intakeMutex.withLock {
                try {
                    val qualityImport = withContext(Dispatchers.IO) {
                        store.importFromUriWithQuality(context.contentResolver, uri)
                    }
                    val imported = qualityImport.imported
                    val item = manualPendingItem(
                        id = "pending-manual-" +
                            IntakeService.newShotId().removePrefix("shot-"),
                        photoHash = imported.photoHash,
                        photoPath = imported.files[PhotoTier.LIST]?.absolutePath,
                        extraPhotoHashes = extraPhotoHashes,
                    )
                    // 识别失败件的相机原图等入队成功再删，入队失败
                    // 草稿来源还在可重试；新拍手动件照片已落盘可删缓存。
                    if (failedShot == null) deleteCameraCache(uri)
                    // 质检软提示不阻塞手动填，随入队传到待确认页明示。
                    enqueueManualItem(item, failedShot, qualityImport.warning)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 识别失败件的来源是草稿唯一恢复源，再导入
                    // 失败也保留，清出空间后还能重试；成功入队
                    // 后 enqueueManualItem 才清理来源。
                    if (shouldDeleteManualSourceOnFailure(failedShot)) {
                        deleteCameraCache(uri)
                    }
                    importNotice =
                        (e as? PhotoImportException)?.message
                            ?: if (failedShot != null) {
                                "这张照片没存上，原图和草稿都保留，清出空间后再试"
                            } else {
                                "这张照片没存上，手动添加没开始，换一张再试"
                            }
                }
            }
        }
    }

    fun manualFromFailedShot(shot: CapturedShot) {
        manualBlockedNotice()?.let {
            importNotice = it
            return
        }
        val hash = shot.photoHash
        val store = photoStore
        when {
            hash != null && store != null -> enqueueManualItem(
                manualPendingItem(
                    id = "pending-manual-" +
                        IntakeService.newShotId().removePrefix("shot-"),
                    photoHash = hash,
                    photoPath = store.resolve(hash, PhotoTier.LIST).absolutePath,
                    extraPhotoHashes =
                        shot.recognition?.photos?.map { it.hash }.orEmpty(),
                ),
                failedShot = shot,
            )
            shot.sourceUri != null ->
                processManualUri(Uri.parse(shot.sourceUri), failedShot = shot)
            else -> importNotice = "这一件的原图来源已失效，移除后重新拍或选一张手动填"
        }
    }

    val manualAlbumLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) {
            // 取消选图不建件，明示没有手动添加。
            importNotice = "已取消手动添加，没有建件"
        } else if (!intakeRestoreBuffer.offer { processManualUri(uri) }) {
            processManualUri(uri)
        }
    }
    fun launchManualAlbum() {
        manualBlockedNotice()?.let {
            importNotice = it
            return
        }
        try {
            manualAlbumLauncher.launch(
                PickVisualMediaRequest(
                    ActivityResultContracts.PickVisualMedia.ImageOnly,
                ),
            )
        } catch (e: Exception) {
            importNotice = "相册打不开，手动添加没开始，可以拍一张手动填"
        }
    }

    fun handleCameraResultNow(success: Boolean, uriText: String?, retakeId: String?) {
        if (!success || uriText == null) {
            // 取消拍照不改原批次，清理无效临时文件；手动添加取消不建件。
            if (pendingManualCamera) {
                pendingManualCamera = false
                importNotice = "已取消手动添加，没有建件"
            }
            uriText?.let { deleteCameraCache(Uri.parse(it)) }
            return
        }
        val uri = Uri.parse(uriText)
        when {
            pendingManualCamera -> {
                pendingManualCamera = false
                processManualUri(uri)
            }
            retakeId == null -> enqueueIntakeUri(uri, intakeSource)
            else -> replacePendingPhoto(uri, retakeId)
        }
    }
    fun handleCameraResult(success: Boolean) {
        val uriText = pendingCameraUri
        val retakeId = pendingRetakeItemId
        // 恢复完成前到达的相机结果先暂存，pending 引用不清：
        // 暂存期间进程被回收，重启恢复后凭 pending 引用回收这张原图。
        if (intakeRestoreBuffer.offer {
                pendingCameraUri = null
                pendingRetakeItemId = null
                handleCameraResultNow(success, uriText, retakeId)
            }
        ) {
            return
        }
        pendingCameraUri = null
        pendingRetakeItemId = null
        handleCameraResultNow(success, uriText, retakeId)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { success -> handleCameraResult(success) }

    // 17 页相册替代重拍：单选一张替换当前件照片，不走批量录入。
    val retakeAlbumLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val retakeId = pendingRetakeItemId
        if (uri != null && retakeId != null) {
            if (intakeRestoreBuffer.offer {
                    pendingRetakeItemId = null
                    replacePendingPhoto(uri, retakeId)
                }
            ) {
                return@rememberLauncherForActivityResult
            }
            pendingRetakeItemId = null
            replacePendingPhoto(uri, retakeId)
        }
    }
    fun launchRetakeAlbum(retakeItemId: String) {
        pendingRetakeItemId = retakeItemId
        try {
            retakeAlbumLauncher.launch(
                PickVisualMediaRequest(
                    ActivityResultContracts.PickVisualMedia.ImageOnly,
                ),
            )
        } catch (e: Exception) {
            pendingRetakeItemId = null
            intakeRetakeNotice =
                "相册打不开，原来的照片和选择保留。" +
                "可以再试一次，或重新申请相机权限。"
        }
    }

    fun launchCamera(retakeItemId: String? = null) {
        try {
            val dir = File(context.cacheDir, "camera").apply { mkdirs() }
            val file = File(dir, "intake-${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            pendingCameraUri = uri.toString()
            pendingRetakeItemId = retakeItemId
            intakeCameraDenied = false
            intakeCameraPermanentlyDenied = false
            intakeCameraUnavailable = false
            cameraLauncher.launch(uri)
        } catch (e: Exception) {
            // 无相机应用或启动失败：16 页走相册导入替代路径；
            // 17 页重拍在本页明示失败并给相册替换/重新申请权限。
            pendingCameraUri = null
            pendingRetakeItemId = null
            if (pendingManualCamera) {
                pendingManualCamera = false
                importNotice = "相机打不开，手动添加没开始，可以从相册选一张手动填"
            } else if (retakeItemId != null) {
                intakeRetakeNotice =
                    "相机打不开，重拍没成功。原来的照片和选择保留，" +
                    "可以从相册选一张替换，或重新申请相机权限。"
            } else {
                intakeCameraUnavailable = true
                intakeCameraDenied = false
                intakeCameraPermanentlyDenied = false
            }
        }
    }
    fun openCameraSettings() {
        try {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + context.packageName),
                ),
            )
        } catch (e: Exception) {
            importNotice = "设置页打不开，已拍的保留，可以从相册导入"
        }
    }
    fun cameraAccessNow(): CameraAccess = classifyCameraAccess(
        granted = context.checkSelfPermission(Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED,
        askedBefore = cameraPrefs.getBoolean("camera-permission-asked", false),
        shouldShowRationale = (context as? Activity)
            ?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
            ?: false,
    )
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            intakeCameraDenied = false
            intakeCameraPermanentlyDenied = false
            intakeCameraUnavailable = false
            launchCamera(pendingRetakeItemId)
        } else {
            val permanent =
                cameraAccessNow() == CameraAccess.DENIED_PERMANENT
            if (pendingManualCamera) {
                pendingManualCamera = false
                if (permanent) {
                    importNotice =
                        "相机权限已关闭，手动添加没开始。可以从相册选一张手动填，" +
                        "或去设置里开启相机。"
                    intakeCameraDenied = true
                    intakeCameraPermanentlyDenied = true
                    intakeCameraUnavailable = false
                } else {
                    importNotice = "相机权限没开，手动添加没开始。可以从相册选一张手动填。"
                }
            } else if (pendingRetakeItemId != null) {
                // 17 页重拍权限被拒：在 17 页明示，不只改 16 页拒绝状态。
                pendingRetakeItemId = null
                intakeRetakeNotice = if (permanent) {
                    "相机权限已关闭，重拍没成功。原来的照片和选择保留，" +
                        "可以从相册选一张替换，或去设置里开启相机。"
                } else {
                    "相机权限没开，重拍没成功。原来的照片和选择保留，" +
                        "可以从相册选一张替换，或重新申请相机权限。"
                }
            } else {
                intakeCameraDenied = true
                intakeCameraPermanentlyDenied = permanent
                intakeCameraUnavailable = false
            }
        }
    }
    fun requestCamera(retakeItemId: String? = null, manual: Boolean = false) {
        pendingRetakeItemId = retakeItemId
        pendingManualCamera = manual
        if (retakeItemId != null) intakeRetakeNotice = null
        when (cameraAccessNow()) {
            CameraAccess.GRANTED -> {
                intakeCameraDenied = false
                intakeCameraPermanentlyDenied = false
                launchCamera(retakeItemId)
            }
            CameraAccess.DENIED_PERMANENT -> {
                // 系统不会再弹窗，不盲目申请；横幅给去设置出口。
                if (manual) {
                    pendingManualCamera = false
                    importNotice =
                        "相机权限已关闭，手动添加没开始。可以从相册选一张手动填，" +
                        "或去设置里开启相机。"
                    intakeCameraDenied = true
                    intakeCameraPermanentlyDenied = true
                    intakeCameraUnavailable = false
                } else if (retakeItemId != null) {
                    pendingRetakeItemId = null
                    intakeRetakeNotice =
                        "相机权限已关闭，重拍没成功。原来的照片和选择保留，" +
                        "可以从相册选一张替换，或去设置里开启相机。"
                } else {
                    intakeCameraDenied = true
                    intakeCameraPermanentlyDenied = true
                    intakeCameraUnavailable = false
                }
            }
            CameraAccess.DENIED_RETRYABLE -> {
                cameraPrefs.edit()
                    .putBoolean("camera-permission-asked", true)
                    .apply()
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }

    fun launchManualCamera() {
        manualBlockedNotice()?.let {
            importNotice = it
            return
        }
        requestCamera(manual = true)
    }


    // 各页 onNavigate 统一走这里（终审 P1）：真实模式进待确认必须先
    // openPendingQueue 按当前 intakeQueue 刷新 pendingState 并换会话，
    // 裸 navigate 会看到初始空队列或上一轮旧队列；录入页主按钮
    // 「先核对待确认 N 件」、衣橱待确认入口都经此路。演示模式
    // pendingState 由演示流程预置，不刷新以免清掉演示队列。
    // 连点穿透防护标记（Issue #657）：预锁定成功直切搭配页前置位，
    // 到达搭配页后由屏蔽 Effect 消费；普通返回不置位不屏蔽。
    var pendingClickShield by remember { mutableStateOf(false) }

    // 预锁定统一执行（Issue #563 B3）：判定走 LockGate，controller
    // 仍是锁态唯一写入权威；成功清提示切搭配页并浮层明示，失败
    // 留在当前页明示。衣橱入口成功后 aroundSlot 只补空位。
    fun handlePreLock(
        source: LockGate.EntrySource,
        item: MatchItem?,
        // 类别二级页直达试穿（Issue #669）：成功落点回调返回
        // 是否已导航；不传保持切搭配页旧落点。setMessage 放
        // 最后，旧调用点尾随 lambda 不被 onLocked 抢绑。
        onLocked: (() -> Boolean)? = null,
        setMessage: (String?) -> Unit,
    ) {
        when (
            val attempt = LockGate.preLockAttempt(
                source,
                item != null,
                inMatchSlots = item?.slot in matchVisibleSlots,
            )
        ) {
            is LockGate.PreLockDecision.NotSynced -> setMessage(attempt.message)
            is LockGate.PreLockDecision.NotInMatch -> setMessage(attempt.message)
            is LockGate.PreLockDecision.Attempt -> {
                val locked = item != null && matchController.selectAndLock(
                    item,
                    clearOtherLocks =
                        source == LockGate.EntrySource.CategoryUse,
                )
                when (val result = LockGate.preLockResult(item?.name.orEmpty(), locked)) {
                    is LockGate.PreLockDecision.Locked -> {
                        if (attempt.fillAroundSlot && item != null) {
                            matchController.aroundSlot(item.slot)
                        }
                        setMessage(null)
                        pendingClickShield = true
                        val navigated = onLocked?.invoke() ?: run {
                            navigator.navigate(WenwenRoute.Match)
                            true
                        }
                        if (navigated) {
                            topNoticeController.show(result.notice)
                        } else {
                            pendingClickShield = false
                        }
                    }
                    is LockGate.PreLockDecision.SavingBlocked ->
                        setMessage(result.message)
                    else -> Unit
                }
            }
            else -> Unit
        }
    }
    // 跨页意图分流走路由器（Issue #563 B3）：决策在 reducer，
    // 路由器按顺序分发宿主命令，口径见行为契约二。路由器不持有
    // 状态，每次调用传入当前 intakeReal 快照。
    val intentRouter = CrossPageIntentRouter(
        CrossPageIntentRouter.Handlers(
            navigate = { navigator.navigate(WenwenRoute.valueOf(it)) },
            openPendingQueue = { openPendingQueue() },
            launchMusePicker = { launchMuse() },
            launchAlbumPicker = { launchAlbum() },
            openCaptureFlow = { sourceName ->
                intakeSource = CaptureSource.valueOf(sourceName)
                navigator.navigate(WenwenRoute.CaptureFlow)
            },
        ),
    )
    fun navigateRoute(route: WenwenRoute) {
        intentRouter.navigateRoute(route.name, intakeReal)
    }

    /**
     * 加号抽屉总入口接线（Issue #291）：五项都复用现有流程，
     * 压在打开抽屉的根页所在栈上，返回落回该根页、抽屉关闭。
     * Muse 直达录入页并拉起选包，进度、取消确认、完成摘要
     * 仍由录入页承载；选包取消停在录入页，返回回原根页。
     * 连拍与相册进连拍页，汇总进待确认后返回回连拍页，
     * 与录入页入口同一口径。待确认走队列打开流程刷新会话。
     */
    fun handleAddEntry(entry: AddEntry) {
        intentRouter.addEntry(entry.name, intakeReal)
    }

    LaunchedEffect(intakeReal, intakeStore) {
        if (!intakeReal) return@LaunchedEffect
        // 启动恢复与新输入互斥协议：队列与草稿在持久化单线程加互斥锁内
        // 读取和对账，期间到达的相机/相册结果由 intakeRestoreBuffer
        // 暂存；恢复结果与内存新输入按 id 合并，旧草稿不被整表覆盖、
        // 也不因内存非空被放弃；合并落盘后才按顺序放行暂存输入。
        var loadedQueue: List<PendingItem> = emptyList()
        var loadedDraft: List<CapturedShot> = emptyList()
        var queueFailed = false
        var draftFailed = false
        withContext(intakePersistDispatcher) {
            intakePersistMutex.withLock {
                // 队列与草稿分开读：一边损坏不挡另一边，损坏原文件不覆盖。
                try {
                    loadedQueue = refreshPhotoPaths(intakeStore.loadPending())
                } catch (e: Exception) {
                    queueFailed = true
                }
                try {
                    val rawDraft = intakeStore.loadDraft()
                    // 对账剔除已分流草稿：队列已保存、草稿清理前被杀时，
                    // 已分流件不再次成为可提交输入。剔除结果写回草稿。
                    val reconciled = intakeService?.reconcileDraft(rawDraft)
                        ?: rawDraft
                    if (reconciled.size != rawDraft.size) {
                        intakeStore.saveDraft(reconciled)
                    }
                    loadedDraft = reconciled.map { shot ->
                        val hash = shot.photoHash
                        val recovered = if (shot.status == ShotStatus.RECOGNIZING) {
                            // 处理中被进程回收打断：转可重试失败，不永久停在识别中。
                            // 有哈希凭哈希重跑识别，有来源 Uri 凭原图重试复制。
                            shot.copy(
                                status = ShotStatus.FAILED,
                                failureReason = when {
                                    hash != null ->
                                        "识别被打断，照片已保留，只重试这一件"
                                    shot.sourceUri != null ->
                                        "照片复制被打断，照片已保留，只重试这一件"
                                    else -> "原图来源已失效，移除这一件后重新选图"
                                },
                            )
                        } else {
                            shot
                        }
                        if (hash != null && photoStore != null) {
                            recovered.copy(
                                thumbPath = photoStore.resolve(hash, PhotoTier.THUMB)
                                    .absolutePath,
                                recognition = recovered.recognition?.let { item ->
                                    item.copy(
                                        photoPath = photoStore
                                            .resolve(hash, PhotoTier.LIST).absolutePath,
                                    )
                                },
                            )
                        } else {
                            recovered
                        }
                    }
                } catch (e: Exception) {
                    draftFailed = true
                }
            }
        }
        // 回到主线程合并：内存里可能已有恢复期间的新输入，按 id 合并。
        if (queueFailed) {
            intakeQueueLoadFailed = true
            intakeLoadError = "待确认队列读取失败，照片已保留，先别重复录入"
        } else {
            val loadedIds = loadedQueue.map { it.id }.toSet()
            intakeQueue = loadedQueue + intakeQueue.filter { it.id !in loadedIds }
        }
        if (draftFailed) {
            intakeDraftCorrupt = true
            intakeLoadError = "录入草稿读取失败，照片已保留，先别重复录入"
        } else {
            intakeShots = mergeDraftShots(loadedDraft, intakeShots)
            if (loadedDraft.isNotEmpty()) intakeDraftRestored = true
        }
        // 恢复屏障：合并草稿等确认落盘后才放行暂存输入。等待期间
        // 到达的新输入继续暂存，放行后的保存序号更大，恢复的旧
        // 合并快照不可能覆盖新输入的快照。
        intakeRestoreBuffer.drainAfterPersist(
            persistMerged = { persistDraftAwait(intakeShots) },
            handle = { it() },
        )
        // 相机结果暂存期间进程被回收、或相机打开期间被回收后回调未到：
        // pending 引用还在且缓存文件已有照片，回收这张原图继续录入。
        // 文件为空是取消拍照留下的，不回收，等回调清理。
        val pendingUriText = pendingCameraUri
        if (pendingUriText != null) {
            val pendingUri = Uri.parse(pendingUriText)
            val cameraFile = pendingUri.lastPathSegment?.let {
                File(File(context.cacheDir, "camera"), it)
            }
            if (cameraFile != null && cameraFile.length() > 0) {
                val retakeId = pendingRetakeItemId
                val manual = pendingManualCamera
                pendingCameraUri = null
                pendingRetakeItemId = null
                pendingManualCamera = false
                when {
                    manual -> processManualUri(pendingUri)
                    retakeId == null -> enqueueIntakeUri(pendingUri, intakeSource)
                    else -> replacePendingPhoto(pendingUri, retakeId)
                }
            }
        }
    }
    // 导入试穿结果回写搭配 tryOnPhotoHash（Issue #309）：手动与
    // 半自动两条导入路共用，标 done / ack 之前同步回写；
    // 与收藏回写共用 likeMutex，真实单品集合现读不猜。
    val tryOnResultWriteback = remember {
        TryOnResultWriteback(
            outfitRepository = { outfitRepository },
            photoStore = { photoStore },
            realItemIds = { roomItems?.map { it.id }?.toSet() },
            mutex = likeMutex,
        )
    }
    // 试穿手动队列（Issue #134）：请求记录存 App 私有目录，重启不丢。
    val tryOnManualQueue = remember {
        TryOnManualQueueController(
            store = TryOnQueueStore(context.filesDir),
            resultWriteback = tryOnResultWriteback::writebackBlocking,
            // 导入结果图标记完成前真解码校验：文件头对但内容截断的
            // 文件解码不出像素，明确拒绝，请求保持排队中。
            imageValidator = { file ->
                runCatching {
                    val bounds = android.graphics.BitmapFactory.Options()
                        .apply { inJustDecodeBounds = true }
                    android.graphics.BitmapFactory.decodeFile(file.absolutePath, bounds)
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                        false
                    } else {
                        var sample = 1
                        while (bounds.outWidth / (sample * 2) >= 512 ||
                            bounds.outHeight / (sample * 2) >= 512
                        ) {
                            sample *= 2
                        }
                        val bitmap = android.graphics.BitmapFactory.decodeFile(
                            file.absolutePath,
                            android.graphics.BitmapFactory.Options()
                                .apply { inSampleSize = sample },
                        )
                        val ok = bitmap != null
                        bitmap?.recycle()
                        ok
                    }
                }.getOrDefault(false)
            },
        )
    }
    // 半自动试穿队列（Issue #264/#265）：默认未配置关闭，配置与令牌只存
    // 本机私有目录（令牌加密），不写死生产地址。手动队列退路保留。
    val tryOnSemiAuto = remember {
        TryOnSemiAutoController(
            store = TryOnSemiAutoStore(context.filesDir),
            queueStore = TryOnQueueStore(context.filesDir),
            resultWriteback = tryOnResultWriteback::writebackBlocking,
            telemetry = tryOnTelemetry,
            imageValidator = { file ->
                runCatching {
                    val bounds = android.graphics.BitmapFactory.Options()
                        .apply { inJustDecodeBounds = true }
                    android.graphics.BitmapFactory.decodeFile(file.absolutePath, bounds)
                    bounds.outWidth > 0 && bounds.outHeight > 0
                }.getOrDefault(false)
            },
        )
    }
    // 真实单品喜欢状态读本机偏好，重启后仍在。
    LaunchedEffect(context) {
        // 11 尺码建议已退役（Issue #132）：旧版身高体重偏好升级后清掉，不留存。
        BackupService.clearLegacyBodyInfoPrefs(context)
        likedIds = LikedPrefs.load(context)
    }
    // 穿了记录后台信号真接线（Issue #132）：持续观察真实穿着仓储与
    // 演示会话记录的 Flow，合并后每次发射都重新聚合信号、构造
    // RecommendationRequest 走推荐规则产出今日推荐，并把同一信号
    // 注入 03 搭配补全。候选池有真实单品用真实单品；没有真实单品
    // 时用演示池，演示池也真走请求管线。真实单品不足以凑五部位时
    // 回退演示套显示穿搭卡并标演示（Issue #137），不整卡消失，
    // 也不冒充真实推荐；凑齐后自动切真实套。
    val wardrobeLoadFailedNow by rememberUpdatedState(wardrobeLoadFailed)
    val roomOutfitsNow by rememberUpdatedState(roomOutfits)
    // 已保存搭配首帧到达也触发一次重算（复评）：否则收藏/喜欢/
    // 试穿图初值要等穿着流下次发射才回填。之后收藏回写只改
    // roomOutfits 内容不改 loaded 布尔，不重洗本轮牌组。
    LaunchedEffect(
        wearRecordRepository, roomItems, roomOutfits == null,
        todayViewModel.reloadKey,
    ) {
        // 真实数据首帧未到时先不产出，避免演示套闪一下再切真实套。
        if (itemRepository != null && roomItems == null) return@LaunchedEffect
        if (outfitRepository != null && roomOutfits == null) return@LaunchedEffect
        val realItems = roomItems.orEmpty()
        val isDemo = itemRepository == null
        val candidates = if (isDemo) demoCandidateItems() else realItems
        val wearFlow = if (wearRecordRepository == null) {
            demoWearRepository.observeAllWearRecords()
        } else {
            combine(
                wearRecordRepository.observeAllWearRecords(),
                demoWearRepository.observeAllWearRecords(),
            ) { real, demo -> real + demo }
        }
        observeHostRecommendations(
            wearRecords = wearFlow,
            candidateItems = { candidates },
            isDemo = { isDemo },
            season = seasonOfMonth(LocalDate.now().monthValue),
            preferenceScores = {
                // 每次推荐重算时现读喜好分（Issue #137）：清空全部
                // 数据后同进程重新录入，旧喜好不许再进排序；
                // 滑动本身不触发重算，本轮牌组不重洗。
                TodayPreferenceStore.load(context).itemScores
            },
            // 已保存搭配现读不作重算触发：收藏回写后不重洗本轮牌组，
            // 下次推荐重算时标记初值与 Room 一致（Issue #169）。
            savedOutfits = { roomOutfitsNow.orEmpty() },
        ) { host ->
            matchController.wearSignals = host.request.wearSignals
            // 衣橱读取失败时保留错误态与上一套真实套，不被演示回退顶掉
            if (!wardrobeLoadFailedNow) {
                val display = todayDisplayFor(host, isDemo)
                // 缺部位态随 uiState 传入（Issue #232），不再只传套列表
                todayViewModel.applyRecommendation(display.uiState, display.isDemo)
            }
        }
    }
    // 今日页失败态（Issue #169）：真实衣橱读不出来时明示并保留
    // 上一套真实套，重试重订 Room 真重读，不塞演示套冒充恢复。
    LaunchedEffect(wardrobeLoadFailed) {
        if (wardrobeLoadFailed && itemRepository != null) {
            todayViewModel.applyWardrobeLoadFailure()
        }
    }
    val settingsPrefs = remember {
        context.getSharedPreferences("settings-ui", Context.MODE_PRIVATE)
    }
    val updatePrefs = remember {
        context.getSharedPreferences("update-channel", Context.MODE_PRIVATE)
    }
    var updateChannel by remember {
        mutableStateOf(
            UpdateChannel.fromId(updatePrefs.getString("channel", "stable") ?: "stable"),
        )
    }
    // 更新源（Issue #184）：无存量偏好回退 GitHub，主源未通验不自动启用。
    var updateSourceConfig by remember {
        mutableStateOf(UpdateSourceConfig.decode(updatePrefs.getString("source", null)))
    }
    // 本次检查实际成功的源，下载首选它，不重新用用户选源猜。
    var updateSuccessSource by remember { mutableStateOf<UpdateSourceConfig?>(null) }
    fun notificationPermission(): NotificationPermission =
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            NotificationPermission.GRANTED
        } else if (settingsPrefs.getBoolean("notification-permission-asked", false) &&
            (context as? Activity)?.shouldShowRequestPermissionRationale(
                Manifest.permission.POST_NOTIFICATIONS,
            ) != true
        ) {
            // 问过且系统不再弹框，视为已被关闭，引导去系统设置。
            NotificationPermission.DENIED
        } else {
            // 从未询问或可再次询问，不谎称已被系统关闭。
            NotificationPermission.UNKNOWN
        }
    fun cachedNotes(channel: UpdateChannel): CachedUpdateNotes? =
        CachedUpdateNotes.decode(updatePrefs.getString("notes-${channel.id}", null), channel)
    var settingsDetailState by remember {
        mutableStateOf(
            SettingsDetailState(
                dailyReminder = settingsPrefs.getBoolean("reminder", true),
                reminderHour = settingsPrefs.getInt("reminder-hour", 7),
                reminderMinute = settingsPrefs.getInt("reminder-minute", 30),
                backupReminderInApp = settingsPrefs.getBoolean("backup-reminder-in-app", true),
                notificationPermission = notificationPermission(),
                notifyUpdateAvailable = settingsPrefs.getBoolean("notify-update", true),
                notifyBackup = settingsPrefs.getBoolean("notify-backup", false),
                versionName = UpdateInstaller.currentVersion(context).first,
                channelLabel = updateChannel.label,
                updateSourceConfig = updateSourceConfig,
                changelogSummary = cachedNotes(updateChannel)?.let {
                    UpdateNotes.summary(it.releaseNotes)
                },
                changelogFull = cachedNotes(updateChannel)?.releaseNotes,
                changelogVersion = cachedNotes(updateChannel)?.versionName,
                reduceMotionManual = settingsPrefs.getBoolean("reduce-motion", false),
                reduceMotionSystem = Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f,
                ) == 0f,
                appearance = appearance,
                bottomBarStyle = bottomBarStyle,
                contentFontScalePercent = contentFontScalePercent,
                executionWired = database != null,
            ),
        )
    }
    // 从系统设置改完通知权限或动画缩放回来，ON_RESUME 刷新，不显示旧值。
    val lifecycleOwner = context as? androidx.activity.ComponentActivity
    DisposableEffect(lifecycleOwner) {
        if (lifecycleOwner == null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                appForeground = true
                resumeCheckSeq++
            }
            if (event == Lifecycle.Event.ON_STOP) {
                appForeground = false
            }
            if (event == Lifecycle.Event.ON_RESUME) {
                // 从设置开启相机回来自动清除被拒态（Issue #312）；
                // 未授予保持横幅，不自动拉起相机。
                if (context.checkSelfPermission(Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
                ) {
                    intakeCameraDenied = false
                    intakeCameraPermanentlyDenied = false
                }
                settingsDetailState = settingsDetailState.copy(
                    notificationPermission = notificationPermission(),
                    reduceMotionSystem = Settings.Global.getFloat(
                        context.contentResolver,
                        Settings.Global.ANIMATOR_DURATION_SCALE,
                        1f,
                    ) == 0f,
                )
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var updateManifest by remember { mutableStateOf<UpdateManifest?>(null) }
    // 启动自动检查发现新版时要弹的清单；稍后或立即更新后清空（Issue #157）。
    var updatePromptManifest by remember { mutableStateOf<UpdateManifest?>(null) }
    var updateApk by remember { mutableStateOf<File?>(null) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    var checkJob by remember { mutableStateOf<Job?>(null) }
    // 请求代次：取消/重下/切渠道后，旧任务迟到回填一律丢弃（codex 评审 P1）。
    var checkGeneration by remember { mutableIntStateOf(0) }
    var downloadGeneration by remember { mutableIntStateOf(0) }
    val backupService = remember(database, intakeStore) {
        database?.let {
            BackupService(
                context, it, UpdateInstaller.currentVersion(context).first,
                protectedPhotoHashes = {
                    // 待确认队列与草稿照片不在 Room，墓碑清理不许误删（#272）。
                    runCatching {
                        (intakeStore.loadPending().flatMap { pending ->
                            listOfNotNull(pending.photoHash) +
                                pending.photos.map { it.hash }
                        } + intakeStore.loadDraft().mapNotNull { it.photoHash })
                            .toSet()
                    }.getOrNull()
                },
            )
        }
    }
    // 打开通知类开关但没权限：先申请，被拒开关回弹并明示去系统设置；
    // 站内备份提醒不依赖通知权限，是权限拒绝时的替代路径。
    var pendingPermissionIntent by remember {
        mutableStateOf<SettingsDetailState?>(null)
    }
    // 权限回调与 applySettingsDetail 互相引用，用持有者打破声明顺序。
    val applySettingsDetailRef = remember {
        mutableStateOf<(SettingsDetailState) -> Unit>({})
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val intended = pendingPermissionIntent
        pendingPermissionIntent = null
        if (granted && intended != null) {
            applySettingsDetailRef.value(
                intended.copy(notificationPermission = NotificationPermission.GRANTED),
            )
        } else {
            settingsDetailState = settingsDetailState.copy(
                notificationPermission = NotificationPermission.DENIED,
            )
        }
    }
    fun applySettingsDetail(next: SettingsDetailState) {
        val prev = settingsDetailState
        val turningOnNotification =
            (next.dailyReminder && !prev.dailyReminder) ||
                (next.notifyUpdateAvailable && !prev.notifyUpdateAvailable) ||
                (next.notifyBackup && !prev.notifyBackup)
        if (turningOnNotification &&
            notificationPermission() != NotificationPermission.GRANTED
        ) {
            val reverted = next.copy(
                dailyReminder = prev.dailyReminder,
                notifyUpdateAvailable = prev.notifyUpdateAvailable,
                notifyBackup = prev.notifyBackup,
            )
            settingsDetailState = reverted
            settingsPrefs.edit()
                .putBoolean("notification-permission-asked", true)
                .apply()
            pendingPermissionIntent = next
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        settingsDetailState = next
        settingsPrefs.edit()
            .putBoolean("reminder", next.dailyReminder)
            .putInt("reminder-hour", next.reminderHour)
            .putInt("reminder-minute", next.reminderMinute)
            .putBoolean("backup-reminder-in-app", next.backupReminderInApp)
            .putBoolean("notify-update", next.notifyUpdateAvailable)
            .putBoolean("notify-backup", next.notifyBackup)
            .putBoolean("reduce-motion", next.reduceMotionManual)
            .apply()
        if (next.appearance != appearance) onAppearanceChange(next.appearance)
        if (next.bottomBarStyle != bottomBarStyle) {
            onBottomBarStyleChange(next.bottomBarStyle)
        }
        if (next.contentFontScalePercent != prev.contentFontScalePercent) {
            onContentFontScaleChange(next.contentFontScalePercent)
        }
        if (next.dailyReminder != prev.dailyReminder ||
            next.notifyBackup != prev.notifyBackup ||
            next.reminderHour != prev.reminderHour ||
            next.reminderMinute != prev.reminderMinute
        ) {
            ReminderScheduler.reschedule(context)
        }
    }
    applySettingsDetailRef.value = ::applySettingsDetail
    // 09 分段改外观后，27 的选中态跟随同一真源。
    LaunchedEffect(appearance) {
        if (settingsDetailState.appearance != appearance) {
            settingsDetailState = settingsDetailState.copy(appearance = appearance)
        }
    }
    LaunchedEffect(bottomBarStyle) {
        if (settingsDetailState.bottomBarStyle != bottomBarStyle) {
            settingsDetailState =
                settingsDetailState.copy(bottomBarStyle = bottomBarStyle)
        }
    }
    fun openSystemNotificationSettings() {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
    /**
     * 检查升级。手动检查从设置页发起，结果写设置页状态；
     * 启动自动检查（auto）失败静默不打扰，成功发现新版且没被稍后过才弹窗
     * （Issue #157）。下载、校验、安装进行中不重复检查，不覆盖进行中状态。
     */
    fun checkUpdate(auto: Boolean = false) {
        val phase = settingsDetailState.updatePhase
        if (auto && (phase is UpdatePhase.Checking ||
                phase is UpdatePhase.Downloading ||
                phase is UpdatePhase.Verifying ||
                phase is UpdatePhase.InstallPendingAuth ||
                phase is UpdatePhase.InstallSystemConfirm)
        ) {
            return
        }
        val channel = updateChannel
        val sourceConfig = updateSourceConfig
        val generation = ++checkGeneration
        checkJob?.cancel()
        checkJob = scope.launch {
            val result = try {
                withContext(Dispatchers.IO) {
                    UpdateClient().fetch(channel, Build.VERSION.SDK_INT, sourceConfig)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                // 核心层已分类传输/校验失败，这里只兜未预期异常，平静文案不露细节。
                if (generation == checkGeneration && channel == updateChannel &&
                    sourceConfig == updateSourceConfig && !auto
                ) {
                    settingsDetailState = settingsDetailState.copy(
                        updatePhase = UpdatePhase.Failed("暂时没连上更新服务，稍后可重试"),
                        updateSourceNotice = null,
                    )
                }
                return@launch
            }
            if (generation != checkGeneration || channel != updateChannel ||
                sourceConfig != updateSourceConfig
            ) {
                return@launch
            }
            when (result) {
                is UpdateFetchResult.Success -> {
                val manifest = result.manifest
                updateManifest = manifest
                updateSuccessSource = result.config
                updatePrefs.edit()
                    .putString(
                        "notes-${channel.id}",
                        CachedUpdateNotes.fromManifest(manifest).encode(),
                    )
                    .apply()
                val currentVersionCode = UpdateInstaller.currentVersion(context).second
                val newer = manifest.isNewerThan(currentVersionCode)
                if (newer) {
                    // 28 更新可用开关开且有权限且当天没发过才推送。
                    ReminderScheduler.notifyUpdateAvailable(context, manifest.versionName)
                }
                // 自动检查不覆盖下载/安装进行中的状态；手动检查入口已被
                // 控制器同口径拦住，这里只守自动检查迟到回填。
                val currentPhase = settingsDetailState.updatePhase
                if (currentPhase !is UpdatePhase.Downloading &&
                    currentPhase !is UpdatePhase.Verifying &&
                    currentPhase !is UpdatePhase.InstallPendingAuth &&
                    currentPhase !is UpdatePhase.InstallSystemConfirm
                ) {
                    settingsDetailState = settingsDetailState.copy(
                        updatePhase = if (newer) {
                            UpdatePhase.Available(manifest.versionName, "刚刚")
                        } else {
                            UpdatePhase.UpToDate("刚刚")
                        },
                        changelogSummary = UpdateNotes.summary(manifest.releaseNotes),
                        changelogFull = manifest.releaseNotes,
                        changelogVersion = manifest.versionName,
                        changelogCachedLabel = "刚刚",
                        updateSourceNotice = if (result.source != sourceConfig.kind) {
                            "正在使用备用更新源检查"
                        } else {
                            null
                        },
                    )
                }
                // 已在应用更新页或其日志二级页、或下载安装进行中
                // 不弹窗打断，只更新页面状态（Issue #400）。
                val busy = currentPhase is UpdatePhase.Downloading ||
                    currentPhase is UpdatePhase.Verifying ||
                    currentPhase is UpdatePhase.InstallPendingAuth ||
                    currentPhase is UpdatePhase.InstallSystemConfirm
                if (auto && !busy &&
                    navigator.current != WenwenRoute.UpdateSettings &&
                    navigator.current != WenwenRoute.UpdateChangelog &&
                    UpdatePromptPolicy.shouldPrompt(
                        manifestVersionCode = manifest.versionCode,
                        currentVersionCode = currentVersionCode,
                        dismissedVersionCode = updatePrefs.getLong(
                            UpdatePromptPolicy.dismissedVersionCodeKey(channel),
                            0L,
                        ),
                    )
                ) {
                    updatePromptManifest = manifest
                }
                }
                is UpdateFetchResult.TransportFailure -> {
                    // 都连不上：平静文案不露状态码，上次日志缓存不动。
                    if (!auto) {
                        settingsDetailState = settingsDetailState.copy(
                            updatePhase = UpdatePhase.Failed(
                                "暂时没连上更新服务，稍后可重试",
                            ),
                            updateSourceNotice = null,
                        )
                    }
                }
                is UpdateFetchResult.ValidationFailure -> {
                    // 校验失败不切源掩盖，原因来自核心层中文文案。
                    if (!auto) {
                        settingsDetailState = settingsDetailState.copy(
                            updatePhase = UpdatePhase.Failed(result.reason),
                            updateSourceNotice = null,
                        )
                    }
                }
            }
        }
    }
    // 启动自动检查一次（Issue #157）；只在生产入口开启，
    // 截图测试与 Preview 不碰网络。失败静默，有新版才弹窗。
    LaunchedEffect(autoCheckUpdate) {
        if (autoCheckUpdate) checkUpdate(auto = true)
    }
    /** 弹窗点稍后或点外关闭：按渠道记下已忽略版本，同版本不再自动弹。 */
    fun dismissUpdatePrompt() {
        val manifest = updatePromptManifest ?: return
        updatePrefs.edit()
            .putLong(
                UpdatePromptPolicy.dismissedVersionCodeKey(updateChannel),
                manifest.versionCode,
            )
            .apply()
        updatePromptManifest = null
    }
    fun downloadUpdate() {
        val generation = ++downloadGeneration
        downloadJob?.cancel()
        downloadJob = scope.launch {
            try {
                // 重启后清单不在内存：先按当前源重新检查，取本次成功源再下载，
                // 不凭旧状态或旧成功源直接下包。
                val manifest = updateManifest ?: run {
                    // 重新检查期间明确忙碌，切源/切渠道会被拒绝。
                    settingsDetailState = settingsDetailState.copy(
                        updatePhase = UpdatePhase.Checking,
                    )
                    val channel = updateChannel
                    val sourceConfig = updateSourceConfig
                    when (
                        val fetched = withContext(Dispatchers.IO) {
                            UpdateClient().fetch(
                                channel,
                                Build.VERSION.SDK_INT,
                                sourceConfig,
                            )
                        }
                    ) {
                        is UpdateFetchResult.Success -> {
                            if (generation != downloadGeneration) return@launch
                            updateManifest = fetched.manifest
                            updateSuccessSource = fetched.config
                            settingsDetailState = settingsDetailState.copy(
                                updatePhase = UpdatePhase.Downloading(
                                    fetched.manifest.versionName,
                                    0f,
                                ),
                                updateSourceNotice =
                                    if (fetched.source != sourceConfig.kind) {
                                        "正在使用备用更新源检查"
                                    } else {
                                        null
                                    },
                            )
                            fetched.manifest
                        }
                        is UpdateFetchResult.TransportFailure -> {
                            if (generation == downloadGeneration) {
                                settingsDetailState = settingsDetailState.copy(
                                    updatePhase = UpdatePhase.Failed(
                                        "暂时没连上更新服务，稍后可重试",
                                    ),
                                    updateSourceNotice = null,
                                )
                            }
                            return@launch
                        }
                        is UpdateFetchResult.ValidationFailure -> {
                            if (generation == downloadGeneration) {
                                settingsDetailState = settingsDetailState.copy(
                                    updatePhase = UpdatePhase.Failed(fetched.reason),
                                    updateSourceNotice = null,
                                )
                            }
                            return@launch
                        }
                    }
                }
                // 每代次独立文件，取消后重下不与旧任务同文件并发写。
                val destination = File(
                    File(context.cacheDir, "updates"),
                    "wenwen-wardrobe-v${manifest.versionName}-$generation.apk",
                )
                val downloadConfig = updateSuccessSource ?: updateSourceConfig
                val downloadResult = withContext(Dispatchers.IO) {
                    UpdateClient().downloadApk(
                        manifest,
                        downloadConfig,
                        destination,
                    ) { downloaded, total ->
                        scope.launch {
                            val phase = settingsDetailState.updatePhase
                            if (generation == downloadGeneration &&
                                phase is UpdatePhase.Downloading &&
                                phase.newVersion == manifest.versionName
                            ) {
                                settingsDetailState = settingsDetailState.copy(
                                    updatePhase = phase.copy(
                                        progress = if (total > 0) {
                                            downloaded.toFloat() / total
                                        } else {
                                            0f
                                        },
                                    ),
                                )
                            }
                        }
                    }
                }
                if (generation != downloadGeneration) return@launch
                val apk = when (downloadResult) {
                    is UpdateDownloadResult.Success -> {
                        updateSuccessSource = downloadResult.config
                        settingsDetailState = settingsDetailState.copy(
                            updateSourceNotice =
                                if (downloadResult.source != downloadConfig.kind) {
                                    "正在使用备用更新源检查"
                                } else {
                                    null
                                },
                        )
                        downloadResult.file
                    }
                    is UpdateDownloadResult.TransportFailure -> {
                        settingsDetailState = settingsDetailState.copy(
                            updatePhase = UpdatePhase.Failed(
                                "暂时没连上更新服务，稍后可重试",
                            ),
                            updateSourceNotice = null,
                        )
                        return@launch
                    }
                    is UpdateDownloadResult.ValidationFailure -> {
                        settingsDetailState = settingsDetailState.copy(
                            updatePhase = UpdatePhase.VerifyFailed(
                                manifest.versionName,
                                downloadResult.reason,
                            ),
                            updateSourceNotice = null,
                        )
                        return@launch
                    }
                }
                settingsDetailState = settingsDetailState.copy(
                    updatePhase = UpdatePhase.Verifying(manifest.versionName),
                )
                withContext(Dispatchers.IO) {
                    UpdateInstaller.verifyArchive(context, apk, manifest)
                }
                if (generation != downloadGeneration) return@launch
                updateApk = apk
                settingsDetailState = settingsDetailState.copy(
                    updatePhase = UpdatePhase.InstallPendingAuth(manifest.versionName),
                )
            } catch (error: CancellationException) {
                // 取消已由页面回到有新版，迟到结果不覆盖。
                throw error
            } catch (error: Exception) {
                if (generation != downloadGeneration) return@launch
                val phase = settingsDetailState.updatePhase
                settingsDetailState = settingsDetailState.copy(
                    updatePhase = if (phase is UpdatePhase.Verifying) {
                        UpdatePhase.VerifyFailed(
                            updateManifest?.versionName ?: "",
                            error.message ?: "校验失败，旧版保留，可重试",
                        )
                    } else {
                        UpdatePhase.Failed(error.message ?: "下载更新失败，可重试")
                    },
                    updateSourceNotice = null,
                )
            }
        }
    }
    fun cancelDownload() {
        downloadGeneration++
        downloadJob?.cancel()
    }
    /** 弹窗点立即更新：进应用更新页并自动下载，沿用现有下载校验安装链路。 */
    fun startUpdateFromPrompt() {
        val manifest = updatePromptManifest ?: return
        updatePromptManifest = null
        updateManifest = manifest
        settingsDetailState = settingsDetailState.copy(
            updatePhase = UpdatePhase.Downloading(manifest.versionName, 0f),
            changelogSummary = UpdateNotes.summary(manifest.releaseNotes),
            changelogFull = manifest.releaseNotes,
            changelogVersion = manifest.versionName,
            changelogCachedLabel = "刚刚",
        )
        if (navigator.current != WenwenRoute.UpdateSettings) {
            navigator.openSettingsDetail(WenwenRoute.UpdateSettings)
        }
        downloadUpdate()
    }
    // ---- 23-29 真执行接线（Issue #88 线 B）：备份/恢复/存储/隐私/提醒 ----
    fun settingsDateLabel(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date(millis))
    fun settingsBytesLabel(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
        bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
        else -> "%.2f GB".format(bytes / (1024.0 * 1024 * 1024))
    }
    fun refreshSettingsData() {
        val service = backupService ?: return
        scope.launch {
            val refreshed = withContext(Dispatchers.IO) {
                val data = service.loadData()
                val storage = service.storageBytes()
                val deleted = service.deletedItems()
                Triple(data, storage, deleted)
            }
            val (data, storage, deleted) = refreshed
            settingsDetailState = settingsDetailState.copy(
                executionWired = true,
                storage = StorageBreakdown(
                    photoLabel = settingsBytesLabel(storage.photoBytes),
                    dataLabel = settingsBytesLabel(storage.dataBytes),
                    snapshotLabel = settingsBytesLabel(storage.snapshotBytes),
                    snapshotCleanable = storage.dailySnapshotBytes > 0,
                    totalLabel = settingsBytesLabel(
                        storage.photoBytes + storage.dataBytes + storage.snapshotBytes,
                    ),
                ),
                recycleCount = deleted.size,
                recycleItems = deleted.map { item ->
                    RecycleItem(
                        id = item.id,
                        label = item.name,
                        deletedLabel = "删除于 " +
                            settingsDateLabel(item.deletedAt ?: 0L) + " · 三十天内找回",
                    )
                },
                lastBackupLabel = service.lastBackupAtMillis()
                    ?.let { settingsDateLabel(it) },
                backupOverdueDot = settingsDetailState.backupReminderInApp &&
                    service.backupOverdue(data.aliveItemCount),
                undoRestoreAvailable = service.undoAvailable(),
                overwriteClearCount = data.aliveItemCount,
            )
        }
    }
    fun syncAppliedSettings(applied: BackupSettings?) {
        if (applied == null) return
        val mode = AppearanceMode.fromStorage(applied.appearance)
        settingsDetailState = settingsDetailState.copy(
            dailyReminder = applied.dailyReminder,
            reminderHour = applied.reminderHour,
            reminderMinute = applied.reminderMinute,
            backupReminderInApp = applied.backupReminderInApp,
            notifyUpdateAvailable = applied.notifyUpdateAvailable,
            notifyBackup = applied.notifyBackup,
            reduceMotionManual = applied.reduceMotionManual,
            appearance = mode,
            contentFontScalePercent = applied.contentFontScalePercent
                ?.let { com.wenwen.wardrobe.ui.theme.ContentFontScale.normalizePercent(it) }
                ?: settingsDetailState.contentFontScalePercent,
            bottomBarStyle = applied.bottomBarStyle
                ?.let { BottomBarStyle.fromStorage(it) }
                ?: settingsDetailState.bottomBarStyle,
        )
        if (mode != appearance) onAppearanceChange(mode)
        applied.contentFontScalePercent?.let { percent ->
            val normalized =
                com.wenwen.wardrobe.ui.theme.ContentFontScale.normalizePercent(percent)
            if (normalized != contentFontScalePercent) {
                onContentFontScaleChange(normalized)
            }
        }
        applied.bottomBarStyle?.let { stored ->
            val style = BottomBarStyle.fromStorage(stored)
            if (style != bottomBarStyle) onBottomBarStyleChange(style)
        }
        likedIds = applied.likedItemIds
        ReminderScheduler.reschedule(context)
    }
    // 启动先处理未完成恢复日志，再留每日快照、刷真数据、按偏好排提醒。
    LaunchedEffect(backupService) {
        ReminderScheduler.reschedule(context)
        val service = backupService ?: return@LaunchedEffect
        val recoveryMessage = withContext(Dispatchers.IO) {
            val message = service.recoverIfNeeded()
            service.purgeExpiredDeleted()
            service.ensureDailySnapshot()
            message
        }
        if (recoveryMessage != null) {
            // 启动恢复中断的备份已把设置写入偏好（终审 P1）：内容字体倍率
            // 必须重读偏好同步到主题与设置页，旧备份缺字段时偏好未改、
            // 重读即本机原值，不覆盖。普通恢复/撤销走 syncAppliedSettings。
            val recoveredPercent = ContentFontScalePrefs.load(context)
            val recoveredStyle = BottomBarStylePrefs.load(context)
            settingsDetailState = settingsDetailState.copy(
                restoreMessage = recoveryMessage,
                contentFontScalePercent = recoveredPercent,
                bottomBarStyle = recoveredStyle,
            )
            if (recoveredPercent != contentFontScalePercent) {
                onContentFontScaleChange(recoveredPercent)
            }
            if (recoveredStyle != bottomBarStyle) {
                onBottomBarStyleChange(recoveredStyle)
            }
        }
        refreshSettingsData()
    }
    var pendingExportFromPrivacy by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(
        // octet-stream 避免系统给 .wenwen-backup 文件名再加 .zip 后缀。
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri: Uri? ->
        val service = backupService
        if (uri == null || service == null) {
            // 用户取消选位置：不记上次备份，备份与隐私导出状态都回到空闲。
            pendingExportFromPrivacy = false
            settingsDetailState = settingsDetailState.copy(
                backupPhase = BackupPhase.Idle,
                exportResult = SettingsOperationResult.IDLE,
            )
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val manifest = context.contentResolver.openOutputStream(uri)
                        ?.use { output -> service.exportTo(output) }
                        ?: throw BackupException.IoFailed("打不开选中的位置")
                    // 写完并关闭成功才记上次备份时间。
                    service.markExported(manifest.exportedAtMillis)
                    manifest
                }
            }
            result.onSuccess { manifest ->
                settingsDetailState = settingsDetailState.copy(
                    backupPhase = BackupPhase.Done(
                        settingsDateLabel(manifest.exportedAtMillis),
                    ),
                    lastBackupLabel = settingsDateLabel(manifest.exportedAtMillis),
                    backupOverdueDot = false,
                    exportResult = if (pendingExportFromPrivacy) {
                        SettingsOperationResult.COMPLETED
                    } else {
                        settingsDetailState.exportResult
                    },
                )
                refreshSettingsData()
            }.onFailure { error ->
                if (error is CancellationException) throw error
                settingsDetailState = settingsDetailState.copy(
                    backupPhase = BackupPhase.Failed(
                        error.message ?: "备份失败，原数据保留，可重试",
                    ),
                    exportResult = if (pendingExportFromPrivacy) {
                        SettingsOperationResult.FAILED
                    } else {
                        settingsDetailState.exportResult
                    },
                )
            }
        }
    }
    fun startExport(fromPrivacy: Boolean) {
        val service = backupService
        if (service == null) {
            settingsDetailState = settingsDetailState.copy(
                backupPhase = BackupPhase.Failed("暂时无法备份，请重试。"),
                exportResult = SettingsOperationResult.NOT_WIRED,
            )
            return
        }
        pendingExportFromPrivacy = fromPrivacy
        if (fromPrivacy) {
            settingsDetailState = settingsDetailState.copy(
                exportResult = SettingsOperationResult.IN_PROGRESS,
            )
        }
        exportLauncher.launch(service.exportFileName())
    }
    val restorePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        val service = backupService
        if (uri == null || service == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val input = context.contentResolver.openInputStream(uri)
                        ?: throw BackupException.IoFailed("打不开选中的文件")
                    service.prepareRestore(input)
                }
            }
            result.onSuccess { preview ->
                settingsDetailState = settingsDetailState.copy(
                    restorePreviewLabel = "备份于 " +
                        settingsDateLabel(preview.manifest.exportedAtMillis) +
                        " · ${preview.aliveItemCount} 件单品 · " +
                        "${preview.manifest.photoCount} 张照片，校验已通过",
                    restoreConflicts = preview.conflicts.map { conflict ->
                        RestoreConflict(
                            id = conflict.key,
                            label = conflict.label,
                            detail = "本机" +
                                (if (conflict.localDeleted) "已删除" else "在用") +
                                "，改于 " + settingsDateLabel(conflict.localUpdatedAt) +
                                "；备份" +
                                (if (conflict.backupDeleted) "已删除" else "在用") +
                                "，改于 " + settingsDateLabel(conflict.backupUpdatedAt),
                            choice = if (
                                conflict.defaultChoice == BackupConflictChoice.USE_BACKUP
                            ) {
                                ConflictChoice.USE_BACKUP
                            } else {
                                ConflictChoice.KEEP_LOCAL
                            },
                        )
                    },
                    overwriteClearCount = preview.overwriteClearCount,
                    restoreMessage = null,
                )
            }.onFailure { error ->
                if (error is CancellationException) throw error
                settingsDetailState = settingsDetailState.copy(
                    restorePreviewLabel = null,
                    restoreConflicts = emptyList(),
                    restoreMessage = error.message
                        ?: "这个备份文件没通过校验，原数据没有动。",
                )
            }
        }
    }
    fun applyRestore(overwrite: Boolean, conflicts: List<RestoreConflict>) {
        val service = backupService ?: return
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    if (overwrite) {
                        service.applyOverwrite()
                    } else {
                        service.applyMerge(
                            conflicts.associate { conflict ->
                                conflict.id to if (
                                    conflict.choice == ConflictChoice.USE_BACKUP
                                ) {
                                    BackupConflictChoice.USE_BACKUP
                                } else {
                                    BackupConflictChoice.KEEP_LOCAL
                                }
                            },
                        )
                    }
                }
            }
            result.onSuccess { restored ->
                settingsDetailState = settingsDetailState.copy(
                    restoreConflicts = emptyList(),
                    restorePreviewLabel = null,
                    restoreMessage = "恢复完成：${restored.aliveItemCount} 件单品、" +
                        "${restored.outfitCount} 套搭配" +
                        if (restored.keptLocalConflicts > 0) {
                            "，${restored.keptLocalConflicts} 处冲突保留了本机版本"
                        } else {
                            ""
                        } + "。七天内可撤销。",
                    undoRestoreAvailable = true,
                )
                syncAppliedSettings(restored.appliedSettings)
                refreshSettingsData()
            }.onFailure { error ->
                if (error is CancellationException) throw error
                settingsDetailState = settingsDetailState.copy(
                    restoreMessage = error.message
                        ?: "恢复没完成，原数据保留，可重试。",
                )
                refreshSettingsData()
            }
        }
    }
    fun undoRestore() {
        val service = backupService ?: return
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { service.undoRestore() }
            }
            result.onSuccess { restored ->
                settingsDetailState = settingsDetailState.copy(
                    restoreMessage = "已撤销上次恢复，回到恢复前的数据。",
                    undoRestoreAvailable = false,
                )
                syncAppliedSettings(restored.appliedSettings)
                refreshSettingsData()
            }.onFailure { error ->
                if (error is CancellationException) throw error
                settingsDetailState = settingsDetailState.copy(
                    restoreMessage = error.message ?: "撤销没完成，可重试。",
                )
            }
        }
    }

    // ---- 20/21 接线辅助（Issue #126 线 A） ----
    fun openItem(itemId: String) {
        detailExternalMessage = null
        detailDeletedSnapshot = null
        navigator.navigate(WenwenRoute.ItemDetail, itemId = itemId)
    }
    // 衣橱类别二级页入口（Issue #651）：点类别进该类页，点瀑布流
    // 单品进所属类别页定位那件；解析不到单品回全部类别页不崩。
    fun openCategory(category: WardrobeCategory, focusItemId: String? = null) {
        detailExternalMessage = null
        detailDeletedSnapshot = null
        navigator.navigate(
            WenwenRoute.WardrobeCategoryDetail,
            categoryKey = category.name,
            focusItemId = focusItemId,
        )
    }
    fun openWardrobeItem(itemId: String) {
        val item = roomItems?.firstOrNull { it.id == itemId }
        if (item == null) {
            openItem(itemId)
        } else {
            openCategory(WardrobeCategory.of(item.category), itemId)
        }
    }
    fun openEdit(data: ItemDetailData) {
        editExternalMessage = null
        navigator.navigate(WenwenRoute.EditItem, itemId = data.id)
    }
    fun applyDetailChange(data: ItemDetailData, deleted: Boolean = false) {
        val persisted = roomItems?.firstOrNull { it.id == data.id }
        if (persisted != null) {
            // 真实单品喜欢状态存本机偏好，重启后仍在；演示喜欢只进会话。
            likedIds = if (data.liked) likedIds + data.id else likedIds - data.id
            LikedPrefs.save(context, likedIds)
        }
        if (persisted != null && itemRepository != null) {
            scope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        if (deleted) {
                            itemRepository.deleteItem(data.id)
                            // 删单品即撤销其试穿缓存标记，服务端删除待下次队列交互重试。
                            tryOnSemiAuto.onItemPhotosRemoved(
                                data.id, System.currentTimeMillis(),
                            )
                        } else {
                            itemRepository.upsertItem(
                                persisted.copy(
                                    name = data.name,
                                    excludeFromRecommendation =
                                        data.excludeFromRecommendation,
                                ),
                            )
                        }
                    }
                }
                detailExternalMessage = result.exceptionOrNull()?.let {
                    "保存到本机失败，已保留当前修改，可重试"
                }
            }
        } else {
            demoStore.applyDetail(data, deleted)
            demoVersion++
        }
    }
    fun applyDetailRecordWear(data: ItemDetailData) {
        val persisted = roomItems?.any { it.id == data.id } == true
        if (persisted && wearRecordRepository != null) {
            scope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        wearRecordRepository.addWearRecord(
                            WearRecord(
                                itemId = data.id,
                                wornDate = LocalDate.now().toEpochDay(),
                                source = WearSource.MANUAL,
                            ),
                        )
                    }
                }
                if (result.isSuccess) {
                    logAnalytics(
                        AnalyticsEventName.WEAR_CONFIRMED,
                        mapOf("source" to "finalize", "item_count" to 1),
                    )
                }
                detailExternalMessage = result.exceptionOrNull()?.let {
                    "记录穿着失败，可重试"
                }
            }
        } else {
            // 演示单品记录穿着真写一条演示穿着记录，宿主观察到
            // 发射后重新聚合信号重排推荐，不只改展示字段。
            demoStore.applyDetail(data, deleted = false)
            scope.launch {
                val result = runCatching {
                    demoWearRepository.addWearRecord(
                        WearRecord(
                            itemId = data.id,
                            wornDate = LocalDate.now().toEpochDay(),
                            source = WearSource.MANUAL,
                        ),
                    )
                }
                detailExternalMessage = result.exceptionOrNull()?.let {
                    "记录穿着失败，可重试"
                }
            }
            demoVersion++
        }
    }
    // 详情页与类别页共用删除/撤销/复制落库（Issue #651 codex 终审
    // P1）：同一实现注入两个入口，标记清理与文案不漂移。演示件
    // 由调用方传 applyDemo 回写演示会话，真实件走 Room。
    suspend fun deleteDetailItem(
        data: ItemDetailData,
        persisted: Boolean,
        applyDemo: (() -> Unit)? = null,
    ): Boolean {
        if ((persisted && itemRepository == null) ||
            (!persisted && applyDemo == null)
        ) return false
        val result = runCatching {
            editMutex.withLock {
                if (persisted && itemRepository != null) {
                    withContext(Dispatchers.IO) {
                        itemRepository.deleteItem(data.id)
                        // 删单品即撤销试穿缓存标记，撤销删除不恢复；
                        // 标记撤销失败不推翻已落库删除，只明示待重试。
                        runCatching {
                            tryOnSemiAuto.onItemPhotosRemoved(
                                data.id, System.currentTimeMillis(),
                            )
                        }.isFailure
                    }
                } else {
                    applyDemo?.invoke()
                    false
                }
            }
        }
        return result.fold(
            onSuccess = { markerCleanupFailed ->
                detailDeletedSnapshot = data to persisted
                detailExternalMessage = if (markerCleanupFailed) {
                    "已删除，试穿标记待下次重试撤销"
                } else {
                    null
                }
                true
            },
            onFailure = {
                detailExternalMessage = "删除没成功，这件还在，可以再试一次"
                false
            },
        )
    }
    suspend fun undoDetailDelete(
        expectedId: String? = null,
        applyDemo: ((ItemDetailData) -> Unit)? = null,
    ): Boolean {
        val snapshot = detailDeletedSnapshot
            ?.takeIf { expectedId == null || it.first.id == expectedId }
            ?: return false
        val (data, persisted) = snapshot
        if ((persisted && itemRepository == null) ||
            (!persisted && applyDemo == null)
        ) return false
        val result = runCatching {
            editMutex.withLock {
                if (persisted && itemRepository != null) {
                    withContext(Dispatchers.IO) {
                        itemRepository.restoreItem(data.id)
                    }
                } else {
                    applyDemo?.invoke(data)
                }
            }
        }
        return result.fold(
            onSuccess = {
                detailDeletedSnapshot = null
                detailExternalMessage = null
                true
            },
            onFailure = {
                detailExternalMessage =
                    "撤销没成功，这件还没回来，可以再点撤销"
                false
            },
        )
    }
    suspend fun cloneDetailItem(source: WardrobeItem?): Boolean {
        val service = intakeService
        return when {
            service == null || !intakeReal || source == null -> {
                detailExternalMessage = "本地库还没接好，暂时不能复制"
                false
            }
            intakeQueueLoadFailed || intakeDraftCorrupt -> {
                detailExternalMessage =
                    "待确认队列读取失败，先别重复录入，重启 App 再试"
                false
            }
            else -> {
                val result = runCatching {
                    val draft = clonePendingItem(
                        source = source,
                        pendingId = "pending-clone-" +
                            IntakeService.newShotId().removePrefix("shot-"),
                        photoPath = photoFileFor(source.photoHash)
                            ?.absolutePath,
                        coverEditedAt = System.currentTimeMillis(),
                    )
                    withContext(intakePersistDispatcher) {
                        intakePersistMutex.withLock {
                            service.enqueueClone(draft)
                        }
                    }
                }
                result.fold(
                    onSuccess = { enqueued ->
                        intakeQueue = refreshPhotoPaths(enqueued.queue)
                        detailExternalMessage = null
                        openPendingQueue(focusItemId = enqueued.item.id)
                        true
                    },
                    onFailure = { error ->
                        if (error is CancellationException) throw error
                        detailExternalMessage =
                            "复制没存上，原来的这件没动，可以再试一次"
                        false
                    },
                )
            }
        }
    }
    fun applyEditChange(editable: EditableItem, deleted: Boolean) {
        editSnapshotById[editable.id] = EditUiState.Content(editable)
        // 已落库删除状态只在回写成功后更新，且在锁内读取：恢复失败保留
        // 恢复意图，快速删除后撤销也按前序任务落定后的状态决定恢复。
        val persistedItem = roomItems?.firstOrNull { it.id == editable.id }
        val persisted = persistedItem != null || editDemoById[editable.id] == false
        if (persisted && itemRepository != null) {
            editDemoById[editable.id] = false
            editJobs += scope.launch {
                editMutex.withLock {
                    val wasDeleted = editWasDeletedById[editable.id] == true
                    var photoGroupConflict = false
                    val result = runCatching {
                        withContext(Dispatchers.IO) {
                            // 照片组改过才整组回写（Issue #270）；未改
                            // 不携带旧快照。回写前与库里当前组比对签名：
                            // 别处已改组则保留最新组，不用旧快照覆盖。
                            val photosToWrite = if (
                                editable.hasPhotos && editable.photosDirty &&
                                editable.photos.isNotEmpty()
                            ) {
                                val currentGroup = itemPhotoRepository
                                    ?.getPhotos(editable.id).orEmpty()
                                // 本会话连续改组时库里是上一笔自己写的组，
                                // 不算冲突；与基线和上一笔都不同才是别处改的，
                                // 别处删空整组同样算冲突（Issue #270）。
                                if (
                                    isPhotoGroupConflict(
                                        baseSignature =
                                        editable.photosBaseSignature,
                                        currentGroup = currentGroup,
                                        photosToWrite = editable.photos,
                                        lastWrittenSignature =
                                        lastWrittenPhotoSignatureById[
                                            editable.id,
                                        ],
                                    )
                                ) {
                                    photoGroupConflict = true
                                    emptyList()
                                } else {
                                    editable.photos
                                }
                            } else {
                                emptyList()
                            }
                            when {
                                deleted -> {
                                    itemRepository.deleteItem(editable.id)
                                    tryOnSemiAuto.onItemPhotosRemoved(
                                        editable.id, System.currentTimeMillis(),
                                    )
                                }
                                wasDeleted -> {
                                    itemRepository.restoreItem(editable.id)
                                    val restored = itemRepository.getItem(editable.id)
                                        ?: error("恢复后单品不存在")
                                    itemRepository.upsertItem(
                                        restored.copy(
                                            name = editable.name,
                                            // 换照片/撤销回写哈希（Issue #239）：
                                            // hasPhoto 为真才写，空表示撤销回没照片。
                                            photoHash = if (editable.hasPhoto) {
                                                editable.photoHash.orEmpty()
                                            } else {
                                                restored.photoHash
                                            },
                                            category = editable.category ?: restored.category,
                                            seasons = if (editable.hasSeasons) {
                                                editable.seasons.toList()
                                            } else {
                                                restored.seasons
                                            },
                                            tagParams = if (editable.hasTagParams) {
                                                editable.tagParams
                                            } else {
                                                restored.tagParams
                                            },
                                            // 照片组改过才整组回写（Issue #270）；
                                            // 未改不携带旧快照，封面行由
                                            // photoHash 同步路径维护。
                                            photos = photosToWrite,
                                        ),
                                    )
                                }
                                else -> {
                                    val current = itemRepository.getItem(editable.id)
                                        ?: persistedItem
                                        ?: error("单品不存在，无法保存")
                                    itemRepository.upsertItem(
                                        current.copy(
                                            name = editable.name,
                                            photoHash = if (editable.hasPhoto) {
                                                editable.photoHash.orEmpty()
                                            } else {
                                                current.photoHash
                                            },
                                            category = editable.category ?: current.category,
                                            seasons = if (editable.hasSeasons) {
                                                editable.seasons.toList()
                                            } else {
                                                current.seasons
                                            },
                                            tagParams = if (editable.hasTagParams) {
                                                editable.tagParams
                                            } else {
                                                current.tagParams
                                            },
                                            photos = photosToWrite,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                    if (result.isSuccess && !deleted &&
                        (editable.photosDirty || editable.hasPhoto)
                    ) {
                        // 换照片后旧版本标记失效，下次试穿重新上传建新标记。
                        withContext(Dispatchers.IO) {
                            tryOnSemiAuto.onItemPhotosChanged(
                                editable.id, System.currentTimeMillis(),
                            )
                        }
                    }
                    if (result.isSuccess) {
                        editWasDeletedById[editable.id] = deleted
                        if (
                            editable.hasPhotos && editable.photosDirty &&
                            !photoGroupConflict
                        ) {
                            lastWrittenPhotoSignatureById[editable.id] =
                                photoGroupSignature(editable.photos)
                        }
                    }
                    editExternalMessage = result.exceptionOrNull()?.let {
                        "保存到本机失败，已保留当前修改，可重试"
                    } ?: if (photoGroupConflict) {
                        "照片已在别处更新，已保留最新照片组"
                    } else {
                        null
                    }
                }
            }
        } else {
            editDemoById[editable.id] = true
            editWasDeletedById[editable.id] = deleted
            demoStore.applyEdit(editable, deleted)
            demoVersion++
        }
    }
    // 进试穿统一带当前套（Issue #233）：今日滑到的套、搭配当前套、
    // 收藏/喜欢所选套都走这里，已保存同套的收藏/喜欢/试穿图标记补齐。
    // 搭配页入口状态真实来源（Issue #437）：进搭配页时读一次
    // 半自动请求记录，label 只认真实活动单与已保存结果图。
    var tryOnEntryRecords by remember {
        mutableStateOf<List<com.wenwen.wardrobe.data.tryon.TryOnRemoteRecord>>(
            emptyList(),
        )
    }
    var tryOnUnseenDoneIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var lastMatchTryOnRefreshAt by remember { mutableStateOf(0L) }
    // 试穿单线（Issue #525）：入口只带选定一套，有结果图直接
    // 显示上身大图，无图进搭配确认，不再带落地分段。
    // 已保存搭配快照供协调器判定（Issue #563 B3），组装仍在宿主。
    fun savedOutfitSnapshots(): List<TryOnEntryCoordinator.SavedOutfitSnapshot>? =
        roomOutfits?.map {
            TryOnEntryCoordinator.SavedOutfitSnapshot(
                id = it.id,
                itemIds = it.itemIds,
                deleted = it.deletedAt != null,
                tryOnPhotoHash = it.tryOnPhotoHash,
                isFavorite = it.isFavorite,
                isLiked = it.isLiked,
            )
        }
    fun openTryOn(
        outfit: TodayOutfit,
        lockedItemIds: Set<String>? = null,
        explicitEmptySlots: Set<MatchSlot>? = null,
    ) {
        // 换一套上下文（Issue #669）：默认锁取搭配锁与当前套
        // 交集；亲手留空只在当前套就是搭配当前套时带入，
        // 今日/心动套不凭空继承无关留空。
        val outfitIds = outfit.items.map { it.id }.toSet()
        tryOnLockedItemIds = (lockedItemIds
            ?: matchController.lockedItemIds().toSet())
            .intersect(outfitIds)
        val isMatchCurrent = outfitIds ==
            matchController.selectedItemIds().toSet()
        tryOnExplicitEmptySlots = explicitEmptySlots
            ?: if (isMatchCurrent) {
                matchController.explicitEmptySlots()
            } else {
                emptySet()
            }
        tryOnLockedEmptySlots = if (isMatchCurrent) {
            matchController.lockedEmptySlots()
        } else {
            emptySet()
        }
        val merge = TryOnEntryCoordinator.mergeEntrySelection(
            selectedOutfitId = outfit.id,
            selectedItemIds = outfit.items.map { it.id },
            selectedTryOnPhotoHash = outfit.tryOnPhotoHash,
            savedOutfits = savedOutfitSnapshots(),
        )
        tryOnSelectedOutfit = when (merge) {
            TryOnEntryCoordinator.EntryMerge.KeepSelected -> outfit
            is TryOnEntryCoordinator.EntryMerge.MergeSaved -> outfit.copy(
                tryOnPhotoHash = merge.tryOnPhotoHash,
                isFavorite = merge.isFavorite,
                isLiked = merge.isLiked,
            )
        }
        tryOnEditedOutfit = null
        tryOnFinalizeError = null
        navigator.navigate(WenwenRoute.TryOn)
    }
    // 换一套成功替换当前试穿套（Issue #669）：合并已保存同套
    // 标记，不重复导航，返回栈保持原入口。
    fun replaceTryOnOutfit(outfit: TodayOutfit) {
        val merge = TryOnEntryCoordinator.mergeEntrySelection(
            selectedOutfitId = outfit.id,
            selectedItemIds = outfit.items.map { it.id },
            selectedTryOnPhotoHash = outfit.tryOnPhotoHash,
            savedOutfits = savedOutfitSnapshots(),
        )
        tryOnSelectedOutfit = when (merge) {
            TryOnEntryCoordinator.EntryMerge.KeepSelected -> outfit
            is TryOnEntryCoordinator.EntryMerge.MergeSaved -> outfit.copy(
                tryOnPhotoHash = merge.tryOnPhotoHash,
                isFavorite = merge.isFavorite,
                isLiked = merge.isLiked,
            )
        }
        tryOnEditedOutfit = null
        tryOnFinalizeError = null
    }
    val route = navState.currentEntry.route
    // 试穿完成本地通知 v1（Issue #446）：离开试穿页后宿主 watcher
    // 约 5 秒一查、单次窗口 10 分钟，进程存活期间尽力发现完成；
    // 页内完成不弹（watcher 与页内轮询互斥），取消/失败不弹，
    // 重复结果靠落盘 notified 标记只弹一次。进程被冻结或杀掉
    // 不保证送达，回 App 靠未读红点与就绪横幅兜底。
    var tryOnWatchDeadlineMillis by remember { mutableStateOf(0L) }
    var tryOnReadyBanner by remember {
        mutableStateOf<Pair<String, String?>?>(null)
    }
    var tryOnBannerCheckSeq by remember { mutableIntStateOf(0) }
    val tryOnRefreshMutex = remember { Mutex() }
    /**
     * 刷新队列并处理新完成：搭配页一次刷新与 watcher 共用同一把锁
     * 做完成判定，竞态下不漏弹不双弹。返回本轮是否有刷新失败。
     */
    suspend fun refreshTryOnAndNotify(): Boolean =
        tryOnRefreshMutex.withLock {
            val result = withContext(Dispatchers.IO) {
                val unseenBefore = tryOnSemiAuto.unseenDoneIds()
                val outcomes = runCatching {
                    tryOnSemiAuto.refreshAll(
                        System.currentTimeMillis(),
                        trackPollBackoff = false,
                    )
                }.getOrDefault(emptyList())
                val records = tryOnSemiAuto.records()
                val unseenAfter = tryOnSemiAuto.unseenDoneIds()
                val newly = TryOnCompletionLogic.newlyCompleted(
                    unseenBefore = unseenBefore,
                    records = records,
                    unseenAfter = unseenAfter,
                    notifiedIds = tryOnSemiAuto.notifiedDoneIds(),
                    hasLocalResult = { tryOnSemiAuto.hasLocalResult(it) },
                ).map { record -> record.id to tryOnSemiAuto.outfitIdForRecord(record) }
                Triple(records, unseenAfter, newly) to
                    outcomes.any {
                        it is TryOnSemiAutoController.Outcome.Failed
                    }
            }
            val (records, unseen, newly) = result.first
            tryOnEntryRecords = records
            tryOnUnseenDoneIds = unseen
            var bannerCheckNeeded = false
            newly.forEach { (recordId, outfitId) ->
                val posted = TryOnCompletionNotifier.post(
                    context, recordId, outfitId,
                )
                // 弹过或没权限都记账只给一次机会，之后靠红点与横幅；
                // 没弹成的留给就绪横幅，不标记已展示。通知已弹的
                // 同步落盘横幅已展示（Issue #628），重启后不再
                // 补弹一条内容相同的就绪横幅，红点照常保留。
                withContext(Dispatchers.IO) {
                    tryOnSemiAuto.markDoneNotified(recordId)
                    if (posted) tryOnSemiAuto.markBannerShownDone(recordId)
                }
                if (posted) {
                    tryOnNotificationAnalytics.onShown(
                        recordId,
                        tryOnSemiAuto.recordFor(recordId)?.attempt ?: 1,
                    )
                } else {
                    bannerCheckNeeded = true
                }
            }
            if (bannerCheckNeeded) tryOnBannerCheckSeq++
            result.second
        }
    LaunchedEffect(route, tryOnSemiAuto) {
        if (demoSession) return@LaunchedEffect
        if (WenwenRoute.TryOn == route) {
            // 回试穿页结束本轮监听，下次离开重新起 10 分钟窗口。
            tryOnWatchDeadlineMillis = 0L
            return@LaunchedEffect
        }
        if (tryOnWatchDeadlineMillis == 0L) {
            tryOnWatchDeadlineMillis = System.currentTimeMillis() +
                TryOnCompletionLogic.WATCH_WINDOW_MILLIS
        }
        var failureStreak = 0
        while (!TryOnCompletionLogic.watchExpired(
                tryOnWatchDeadlineMillis -
                    TryOnCompletionLogic.WATCH_WINDOW_MILLIS,
                System.currentTimeMillis(),
            )
        ) {
            val hasActive = withContext(Dispatchers.IO) {
                tryOnSemiAuto.activeRecords().isNotEmpty()
            }
            if (!hasActive) break
            val failed = refreshTryOnAndNotify()
            failureStreak = if (failed) failureStreak + 1 else 0
            val floor = withContext(Dispatchers.IO) {
                tryOnSemiAuto.consumePollFloorMillis()
            }
            val remaining = tryOnWatchDeadlineMillis -
                System.currentTimeMillis()
            if (remaining <= 0L) break
            delay(
                TryOnCompletionLogic.nextDelayMillis(failureStreak, floor)
                    .coerceAtMost(remaining),
            )
        }
    }
    // 回 App 就绪横幅（Issue #446 兜底、#628 去重与过期）：
    // 冷启或回前台发现 72 小时内首次发现、未查看且横幅从未
    // 展示过的已完成结果，非试穿页展示一次，点开直达上身；
    // 展示记账落盘，杀进程重进不复弹，超期或发现时间未知
    // 的旧单只留红点。红点照常保留，查看上身后清除。
    LaunchedEffect(
        appForeground, route, resumeCheckSeq, tryOnBannerCheckSeq,
    ) {
        if (demoSession || !appForeground || WenwenRoute.TryOn == route) {
            return@LaunchedEffect
        }
        val ready = withContext(Dispatchers.IO) {
            val candidate = TryOnCompletionLogic.readyBannerCandidate(
                records = tryOnSemiAuto.records(),
                unseenAtMillis = tryOnSemiAuto.unseenDoneAtMillis(),
                bannerShownIds = tryOnSemiAuto.bannerShownDoneIds(),
                nowMillis = System.currentTimeMillis(),
                hasLocalResult = { tryOnSemiAuto.hasLocalResult(it) },
            )
            // 先落盘记账再展示：记账成功才弹，进程在展示前
            // 被杀也只损失这一条横幅、红点还在，不会复弹。
            candidate?.takeIf {
                tryOnSemiAuto.markBannerShownDone(it.id)
            }?.let { record ->
                record.id to tryOnSemiAuto.outfitIdForRecord(record)
            }
        }
        if (ready != null) {
            tryOnReadyBanner = ready
        }
    }
    // 完成通知深链解析（Issue #446）：等 Room 搭配与单品到达后
    // 组装当前套直达上身；搭配已删或单品全缺失回搭配页靠红点，
    // 不拿今日搭配冒充对应结果。
    LaunchedEffect(pendingTryOnOpen, roomOutfits, roomItems) {
        val pending = pendingTryOnOpen ?: return@LaunchedEffect
        if (roomOutfits == null || roomItems == null) return@LaunchedEffect
        pendingTryOnOpen = null
        pending.tryOnRecordId?.let { recordId ->
            tryOnNotificationAnalytics.onClicked(
                recordId,
                tryOnSemiAuto.recordFor(recordId)?.attempt ?: 1,
            )
        }
        if (tryOnReadyBanner?.first == pending.tryOnRecordId) {
            tryOnReadyBanner = null
        }
        val manualRequest = withContext(Dispatchers.IO) {
            tryOnManualQueue.requests()
                .firstOrNull { it.id == pending.tryOnRecordId }
        }
        // 落点判定走协调器（Issue #563 B3），组装与埋点仍在宿主；
        // 数据未齐已在上方等待返回，此处判定不再等待。
        val decision = TryOnEntryCoordinator.resolveDeepLink(
            outfitsReady = true,
            itemsReady = true,
            pendingOutfitId = pending.tryOnOutfitId,
            manualOutfitId = manualRequest?.outfitId,
            manualItemIds = manualRequest?.itemIds,
            savedOutfits = savedOutfitSnapshots().orEmpty(),
            availableItemIds = roomItems.orEmpty()
                .filter { it.deletedAt == null }
                .map { it.id }
                .toSet(),
        )
        val outfit = when (decision) {
            is TryOnEntryCoordinator.DeepLinkDecision.OpenSaved ->
                roomOutfits.orEmpty()
                    .firstOrNull { it.id == decision.outfitId }
                    ?.let { selectedTodayOutfit(it) }
            is TryOnEntryCoordinator.DeepLinkDecision.Reconstruct -> {
                val itemById = roomItems.orEmpty()
                    .filter { it.deletedAt == null }.associateBy { it.id }
                val members = decision.itemIds.mapNotNull { itemById[it] }
                if (members.isEmpty()) {
                    null
                } else {
                    TodayOutfit(
                        id = decision.outfitId,
                        weatherLine = "",
                        reason = "",
                        items = members.map { item ->
                            TodayItem(
                                name = item.name,
                                detail = item.colorName ?: "",
                                kind = when (matchSlotFor(item.category)) {
                                    MatchSlot.TOP -> GarmentKind.TOP
                                    MatchSlot.BOTTOM -> GarmentKind.BOTTOM
                                    MatchSlot.OUTERWEAR -> GarmentKind.COAT
                                    MatchSlot.SHOES -> GarmentKind.SHOES
                                    MatchSlot.ACCESSORY -> GarmentKind.BAG
                                },
                                id = item.id,
                                photoHash = item.photoHash
                                    .takeIf { it.isNotBlank() },
                                category = item.category,
                                warmth = item.tagParams?.warmth,
                            )
                        },
                    )
                }
            }
            TryOnEntryCoordinator.DeepLinkDecision.WaitForData,
            TryOnEntryCoordinator.DeepLinkDecision.FallbackToMatch,
            -> null
        }
        if (outfit != null) {
            openTryOn(outfit)
            // 深链打开试穿页才记 visible（Issue #445）。
            pending.tryOnRecordId?.let { recordId ->
                tryOnTelemetry.record(
                    AnalyticsEventName.TRYON_VISIBLE,
                    recordId,
                    tryOnSemiAuto.recordFor(recordId)?.attempt ?: 1,
                    trigger = "notification",
                    offPage = true,
                )
            }
        } else {
            navigator.selectTab(WenwenRoute.Match)
        }
    }
    LaunchedEffect(route, tryOnSemiAuto) {
        if (route == WenwenRoute.Match) {
            // 离开试穿页后轮询已停（Issue #438）：进搭配页时若有
            // 活动单做一次有界刷新发现完成，失败静默保留旧状态；
            // 20 秒内重复进页不重复请求，不冒充后台实时监听。
            val now = System.currentTimeMillis()
            val refreshDue = now - lastMatchTryOnRefreshAt >=
                com.wenwen.wardrobe.data.tryon.TryOnSemiAuto
                    .POLL_INTERVAL_MILLIS
            if (refreshDue) lastMatchTryOnRefreshAt = now
            // 与完成 watcher 共用刷新加通知判定（Issue #446），
            // 进搭配页发现的完成同样只弹一次，不与 watcher 竞态双弹。
            val hasBlocking = withContext(Dispatchers.IO) {
                tryOnSemiAuto.records().any {
                    com.wenwen.wardrobe.data.tryon.TryOnPageStates
                        .isBlocking(it)
                }
            }
            if (hasBlocking && refreshDue) {
                refreshTryOnAndNotify()
            } else {
                val (records, unseen) = withContext(Dispatchers.IO) {
                    tryOnSemiAuto.records() to tryOnSemiAuto.unseenDoneIds()
                }
                tryOnEntryRecords = records
                tryOnUnseenDoneIds = unseen
            }
        }
    }
    LaunchedEffect(route) {
        // 定版/单品详情是试穿的下级页，回来仍是同一套（Issue #233）；
        // 清理判定走协调器，与 reducer RouteChanged 同一口径。
        if (TryOnEntryCoordinator.shouldClearSelection(route.name)) {
            tryOnSelectedOutfit = null
        }
    }

    // 只有今日根页不拦截，交给系统退出；衣橱、搭配、设置根页
    // 回今日，二级页退上一页（Issue #145、#291）。enabled 只看
    // canGoBack 时非今日根页栈深为 1，手势返回会直接退出桌面。
    // Issue #194：预测性返回与普通返回互斥启用不双触发，三种
    // 返回共用同一清理口径，快速连退由闸门防重复弹栈。
    val reduceMotion = settingsDetailState.reduceMotionEffective
    var backProgress by remember { mutableStateOf(0f) }
    val backGuard = remember { BackGestureGuard() }
    var suppressNextFade by remember { mutableStateOf(false) }
    val requestSystemBack: () -> Unit = {
        if (backProgress > 0f) suppressNextFade = true
        val accepted = backGuard.tryAccept(
            System.currentTimeMillis(),
            wenwenSaveableStateKey(navState.activeTab, navState.currentEntry),
        )
        // 返回判定走导航适配（Issue #563 B3）：选择器先清上下文。
        NavigationAdapter.backEffects(route.name, accepted)
            .forEach { effect ->
                when (effect) {
                    AppEffect.ClearSelectorContext -> selectorSlotName = null
                    AppEffect.GoBack -> navigator.goBack()
                    else -> Unit
                }
            }
        backProgress = 0f
    }
    WenwenBackHandler(
        enabled = navigator.canHandleSystemBack,
        onProgress = { backProgress = it },
        onBack = requestSystemBack,
    )

    // 今日页组装（脚手架+底栏+内容）在 WenwenShell.kt 并进截图指纹；
    // 本文只分发路由并把宿主推荐管线产出的今日状态传进去。
    // 页面可保存状态按 Tab 加路由加参数隔离（Issue #183）：
    // 切 Tab 回来滚动与筛选还在，栈移除后由 onChanged 清理。
    // 页面切换以单页淡入为主（Issue #194）：AnimatedContent 常驻
    // 承载内容，但只有衣橱到详情共享转场（Issue #390）才给
    // 淡入淡出规格，其余切换规格为无动画、退出页立即移除，
    // 不重演双页同场的状态与节点重复。共享链源帧在导航前已在
    // 同一宿主内，图片才能飞；底栏在退出帧内随淡出退场，
    // 底栏是悬浮叠加不占布局，退场不推挤网格与大图坐标。
    val frame = WenwenTransitionTarget(navState.activeTab, navState.currentEntry)
    // Issue #389 试点：页面淡入 spec 只走令牌层映射函数，
    // 页面不散用主题动效方案。
    val motionScheme = WenwenMotion.currentScheme()
    val enterAlpha = remember { androidx.compose.animation.core.Animatable(1f) }
    var prevFrame by remember { mutableStateOf<WenwenTransitionTarget?>(null) }
    LaunchedEffect(frame.stateKey, reduceMotion) {
        // Issue #370：按导航语义判定，切 Tab 与首帧直切不淡入，
        // 仅同 Tab 栈内 push/pop 内容区淡入；旧动画随 Effect 取消归一。
        val kind = WenwenTransitions.transitionKind(
            prevFrame?.tab, prevFrame?.stateKey, frame.tab, frame.stateKey,
        )
        val predictiveCommit = suppressNextFade
        suppressNextFade = false
        // 共享转场期间不叠内容淡入（Issue #390）：页面淡入淡出
        // 由 AnimatedContent 承担，共享图片在 overlay 不淡，
        // 再叠 enterAlpha 会双重淡化非共享内容。
        val sharedTransition = WenwenTransitions.isSharedItemTransition(
            prevFrame, frame, reduceMotion, predictiveCommit,
        )
        prevFrame = frame
        if (!sharedTransition &&
            WenwenTransitions.shouldFade(kind, reduceMotion, predictiveCommit)
        ) {
            enterAlpha.snapTo(0f)
            enterAlpha.animateTo(1f, WenwenMotion.pageEnterSpec(motionScheme, reduceMotion))
        } else {
            enterAlpha.snapTo(1f)
        }
    }
    val contentAlpha = WenwenTransitions.contentAlpha(enterAlpha.value, backProgress, reduceMotion)
    // 连点穿透防护（Issue #657）：直切后新页同帧可点，第二次连点
    // 会落在新页同位置按钮（详情「用它搭一套」连点穿透搭配页
    // 「试穿」）。只对预锁定入口直切搭配页短暂屏蔽指针输入，
    // 窗口内点按吞掉不排队，其余切换不屏蔽。连续切换时旧窗口
    // 随 Effect 取消、新窗口重新计时。
    var clickShieldActive by remember { mutableStateOf(false) }
    LaunchedEffect(frame.stateKey) {
        if (ClickThroughGuard.shouldShield(pendingClickShield, frame.entry.route)) {
            pendingClickShield = false
            clickShieldActive = true
            delay(ClickThroughGuard.WINDOW_MILLIS)
            clickShieldActive = false
        }
    }
    // 预测返回提交标记在组合期读出供 transitionSpec 捕获
    // （Issue #390）：提交帧与标记同轮到达，规格判定为降级直切，
    // 不在手势缩放后再飞一次。
    val predictiveCommitForSpec = suppressNextFade
    val pageTransition = updateTransition(frame, label = "wenwenPage")
    // holder 状态清理等转场结束（Issue #390 终审 P1）：共享转场
    // 期间退出帧仍在组合，它的 SaveableStateProvider 还活着，
    // 此时 removeState 会被退出帧离开组合时重新保存回来（如详情
    // 轮播页码复活）。isRunning 在组合期读出订阅变化，转场落稳
    // 后重组再清理；非共享切换规格为无动画，清理时机与改前一致。
    val pageTransitionRunning = pageTransition.isRunning
    WenwenHolderCleanupEffect(
        transitionRunning = pageTransitionRunning,
        pendingRemoval = pendingHolderRemoval,
        currentKeys = navState.tabStacks.flatMap { (tab, stack) ->
            stack.map { wenwenSaveableStateKey(tab, it) }
        }.toSet(),
        holder = saveableStateHolder,
        onPendingChange = { pendingHolderRemoval = it },
    )
    SharedTransitionLayout(Modifier.fillMaxSize()) {
    val sharedScope = this
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            val scale = WenwenTransitions.predictiveScale(backProgress, reduceMotion)
            scaleX = scale
            scaleY = scale
        }.then(
            // 共享转场 280ms 内拦截触摸（Issue #390）：防快速连点
            // 把目标帧改成第三页，共享键与源图不确定；系统返回
            // 不受影响，动画结束自动放行。连点穿透防护窗口
            // （Issue #657）共用同一拦截点：直切后短暂吞掉指针
            // 事件，防第二次连点落在新页同位置按钮。
            if (pageTransition.isRunning || clickShieldActive) {
                Modifier.pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            // 三个 pass 全消费：只消费 Initial 挡不住
                            // clickable 的 tap 检测（Issue #657 实测），
                            // Main/Final 一并消费才真正吞掉点按。
                            awaitPointerEvent(PointerEventPass.Initial)
                                .changes.forEach { it.consume() }
                            awaitPointerEvent(PointerEventPass.Main)
                                .changes.forEach { it.consume() }
                            awaitPointerEvent(PointerEventPass.Final)
                                .changes.forEach { it.consume() }
                        }
                    }
                }
            } else {
                Modifier
            },
        ),
    ) {
    pageTransition.AnimatedContent(
        contentKey = { it.stateKey },
        transitionSpec = {
            if (WenwenTransitions.isSharedItemTransition(
                    initialState, targetState, reduceMotion, predictiveCommitForSpec,
                )
            ) {
                ContentTransform(
                    fadeIn(WenwenMotion.pageEnterSpec(motionScheme, reduceMotion)),
                    fadeOut(WenwenMotion.pageEnterSpec(motionScheme, reduceMotion)),
                    sizeTransform = null,
                )
            } else {
                ContentTransform(
                    EnterTransition.None, ExitTransition.None, sizeTransform = null,
                )
            }
        },
        contentAlignment = Alignment.TopStart,
        modifier = Modifier.fillMaxSize(),
    ) { targetFrame ->
    val route = targetFrame.entry.route
    val sharedTransition = WenwenSharedTransition(sharedScope, this, reduceMotion)
    saveableStateHolder.SaveableStateProvider(
        key = targetFrame.stateKey,
    ) {
    if (route == WenwenRoute.Today) {
        // 今日只洗牌（Issue #521）：根页内容换现有洗牌页原样，
        // 与二级洗牌路由共用同一牌组、会话控制器与喜欢落库；
        // 底栏由 TodayRouteContent 固定叠加不动。锁定改单品条
        // 长按一步完成（Issue #536），无抽屉路由。
        TodayRouteContent(
            shuffleState = if (shuffleState is ShuffleUiState.Content &&
                activeShuffleController == null
            ) {
                ShuffleUiState.Loading
            } else {
                shuffleState
            },
            isDemo = demoSession,
            shuffleController = activeShuffleController,
            onNavigate = {
                navigateRoute(it)
            },
            onSelectTab = {
                navigator.selectTab(it)
            },
            onToggleLikeOutfit = if (demoSession) {
                null
            } else {
                { outfit, liked -> persistShuffleLike(outfit, liked) }
            },
            onPreference = { outfit, liked ->
                // 演示套滑动不写真实喜好分：演示单品 id 不是真实
                // 衣橱单品，写进去只会污染后续真实推荐排序。喜欢
                // 落库走 persistShuffleLike，这里只记喜好分信号。
                if (!demoSession) {
                    TodayPreferenceStore.record(context, outfit, liked)
                }
            },
            photoFileFor = photoFileFor,
            photoHashForItem = { id ->
                roomItems?.firstOrNull { it.id == id }?.photoHash
            },
            onRetry = { retryRoomItems() },
            onOpenTryOn = { outfit -> openTryOn(outfit) },
            reduceMotion = reduceMotion,
            dateLine = dateLine,
            pendingCount = if (intakeQueueLoadFailed) null else intakeQueue.size,
            onAddEntry = { entry -> handleAddEntry(entry) },
            contentAlpha = contentAlpha,
            topNoticeController = topNoticeController,
            bottomBarStyle = bottomBarStyle,
        )
    } else {
        WenwenShell(
            showsBottomBar = route.showsBottomBar,
            selectedTab = targetFrame.tab,
            onSelectTab = {
                navigator.selectTab(it)
            },
            reduceMotion = reduceMotion,
            pendingCount = if (intakeQueueLoadFailed) null else intakeQueue.size,
            onAddEntry = { entry -> handleAddEntry(entry) },
            contentAlpha = contentAlpha,
            topNoticeController = topNoticeController,
            bottomBarStyle = bottomBarStyle,
            wardrobeBottomBarController = if (route == WenwenRoute.Wardrobe) {
                wardrobeBottomBarController
            } else {
                null
            },
        ) {
            if (route == WenwenRoute.Settings) {
                SettingsScreen(
                    modifier = Modifier.fillMaxSize(),
                    onNavigate = {
                        navigateRoute(it)
                    },
                    reminderTimeLabel = if (!settingsDetailState.dailyReminder) {
                        "已关闭"
                    } else {
                        (if (settingsDetailState.reminderHour < 12) "早上 " else "下午 ") +
                            "${settingsDetailState.reminderHour}:" +
                            "%02d".format(settingsDetailState.reminderMinute)
                    },
                    backupSummary = settingsDetailState.lastBackupLabel
                        ?.let { "上次备份 $it" },
                )
            } else if (route == WenwenRoute.TryOn) {
                // 试穿生产接线（Issue #170/#233）：只展示带进来的当前套，
                // 没有所选套才回退今日牌组；单线（Issue #525）有试穿
                // 照片直接上身大图，没有进搭配确认诚实提示生成。
                val selectedOutfit = tryOnSelectedOutfit
                val tryOnIsDemo = demoSession ||
                    (selectedOutfit == null && todayViewModel.isDemo)
                val tryOnOutfits = selectedOutfit?.let { listOf(it) }
                    ?: todayViewModel.tryOnFallbackOutfits
                TryOnScreen(
                    onBack = {
                        requestSystemBack()
                    },
                    onNavigate = {
                        navigateRoute(it)
                    },
                    onFinalize = { outfit ->
                        if (tryOnIsDemo) {
                            demoStore.rememberOutfit(outfit)
                            finalizeSessionSeq++
                            navigator.navigate(
                                WenwenRoute.Finalize, outfitId = outfit.id,
                            )
                        } else {
                            // 穿了真记（Issue #233）：定版前先把当前套落库，
                            // 定版解析到真实搭配、穿着记录写真实仓储；
                            // 不再落演示会话冒充已记录。失败留在试穿明示。
                            val repository = outfitRepository
                            if (repository == null) {
                                tryOnFinalizeError =
                                    "本地库还没接好，这套还没定版，可以再试一次。"
                            } else {
                                scope.launch {
                                    try {
                                        val itemIds = outfit.items.map { it.id }
                                        val persistedId = likeMutex.withLock {
                                            val existing = repository
                                                .observeOutfits().first()
                                                .firstOrNull {
                                                    it.deletedAt == null &&
                                                        (it.id == outfit.id ||
                                                            it.itemIds.toSet() ==
                                                            itemIds.toSet())
                                                }
                                            if (existing != null) {
                                                existing.id
                                            } else {
                                                repository.upsertOutfit(
                                                    Outfit(
                                                        id = outfit.id,
                                                        name = if (
                                                            outfit.id.startsWith("match-")
                                                        ) {
                                                            "我的搭配"
                                                        } else {
                                                            "今日搭配"
                                                        },
                                                        itemIds = itemIds,
                                                        aiReason = outfit.reason
                                                            .takeIf { it.isNotBlank() },
                                                        tryOnPhotoHash =
                                                            outfit.tryOnPhotoHash,
                                                        isFavorite = outfit.isFavorite,
                                                        isLiked = outfit.isLiked,
                                                    ),
                                                ).id
                                            }
                                        }
                                        tryOnFinalizeError = null
                                        finalizeSessionSeq++
                                        navigator.navigate(
                                            WenwenRoute.Finalize,
                                            outfitId = persistedId,
                                        )
                                    } catch (error: CancellationException) {
                                        throw error
                                    } catch (error: Exception) {
                                        tryOnFinalizeError =
                                            "这套还没存好，没法定版，可以再试一次。"
                                    }
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    initialState = if (tryOnOutfits.isEmpty()) {
                        TryOnUiState.Empty
                    } else {
                        TryOnUiState.Content(
                            outfits = tryOnOutfits,
                            // 状态文案跟真实队列状态走（Issue #420 片 2），
                            // 不再注入静态失败文案冒充没接好。
                            initialGeneration = TryOnGenerationState.Ready,
                        )
                    },
                    isDemo = tryOnIsDemo,
                    manualQueue = tryOnManualQueue,
                    semiAuto = tryOnSemiAuto,
                    photoFileFor = photoFileFor,
                    itemPhotosFor = { itemId ->
                        itemPhotoRepository?.getPhotos(itemId).orEmpty()
                    },
                    tryOnPhotoFileFor = tryOnPhotoFileFor,
                    onToggleFavorite = { outfit, target ->
                        writeTodayOutfitFlag(outfit, favorite = target)
                    },
                    onToggleLike = { outfit, target ->
                        writeTodayOutfitFlag(outfit, liked = target)
                    },
                    // 单套换一套（Issue #669）：锁定件不动、其他
                    // 槽换新；无备选明示。无所选套的今日回退
                    // 牌组不传回调，保持多套 advance。
                    onSwapOutfit = if (selectedOutfit == null) {
                        null
                    } else {
                        {
                            // 换一套认槽位编辑后的当前组合
                            // （Issue #684）：叉掉的槽留空不回填，
                            // 换上的件按锁定交集处理；四槽全空时
                            // 从入口套重新换一套，不困在空组合。
                            val edited = tryOnEditedOutfit
                            val editedWornIds = edited?.items
                                ?.filter {
                                    it.category?.let { category ->
                                        matchSlotFor(category) in
                                            matchVisibleSlots
                                    } == true
                                }
                                ?.map { it.id }
                                .orEmpty()
                            val current = if (
                                edited != null && editedWornIds.isNotEmpty()
                            ) {
                                edited
                            } else {
                                tryOnSelectedOutfit
                            }
                            if (current == null) {
                                MatchSwapOutcome.NoAlternative(
                                    "先选一套搭配，再换一套。",
                                )
                            } else {
                                val (swapExplicitEmpty, swapLockedEmpty) =
                                    resolveTryOnSwapEmptySlots(
                                        hasEditedOutfit = edited != null,
                                        editedWornCount =
                                            editedWornIds.size,
                                        explicitEmptySlots =
                                            tryOnExplicitEmptySlots,
                                        lockedEmptySlots =
                                            tryOnLockedEmptySlots,
                                    )
                                val outcome = matchController
                                    .swapTryOnOutfit(
                                        currentItemIds =
                                            current.items.map { it.id },
                                        lockedItemIds = tryOnLockedItemIds,
                                        explicitEmptySlots =
                                            swapExplicitEmpty,
                                        lockedEmptySlots = swapLockedEmpty,
                                    )
                                if (outcome is
                                    MatchSwapOutcome.Swapped
                                ) {
                                    tryOnLockedItemIds =
                                        tryOnLockedItemIds.intersect(
                                            outcome.outfit.items
                                                .map { it.id }.toSet(),
                                        )
                                    val outcomeSlots =
                                        outcome.outfit.items
                                            .mapNotNull { item ->
                                                item.category?.let {
                                                    matchSlotFor(it)
                                                }
                                            }
                                            .toSet()
                                    tryOnExplicitEmptySlots =
                                        tryOnExplicitEmptySlots.filter {
                                            it !in outcomeSlots
                                        }.toSet()
                                    tryOnLockedEmptySlots =
                                        tryOnLockedEmptySlots.intersect(
                                            tryOnExplicitEmptySlots,
                                        )
                                    replaceTryOnOutfit(outcome.outfit)
                                }
                                outcome
                            }
                        }
                    },
                    // 换衣页候选池（Issue #684）：真实衣橱走
                    // Room 未删单品同一映射，演示走演示套单品；
                    // 衣橱还没读出来给空值，换衣页明示整理中。
                    slotCandidates = {
                        when {
                            tryOnIsDemo -> demoTodayOutfits
                                .flatMap { it.items }
                                .distinctBy { it.id }
                            roomItems == null -> null
                            else -> roomItems.orEmpty()
                                .filter { it.deletedAt == null }
                                .map { item ->
                                    TodayItem(
                                        name = item.name,
                                        detail = item.colorName ?: "",
                                        kind = when (
                                            matchSlotFor(item.category)
                                        ) {
                                            MatchSlot.TOP ->
                                                GarmentKind.TOP
                                            MatchSlot.BOTTOM ->
                                                GarmentKind.BOTTOM
                                            MatchSlot.OUTERWEAR ->
                                                GarmentKind.COAT
                                            MatchSlot.SHOES ->
                                                GarmentKind.SHOES
                                            MatchSlot.ACCESSORY ->
                                                GarmentKind.BAG
                                        },
                                        id = item.id,
                                        photoHash = item.photoHash
                                            .takeIf { it.isNotBlank() },
                                        category = item.category,
                                        warmth = item.tagParams?.warmth,
                                    )
                                }
                        }
                    },
                    initialExplicitEmptySlots = tryOnExplicitEmptySlots,
                    onSlotOutfitChanged = { outfit, explicitEmpty ->
                        tryOnEditedOutfit = outfit
                        tryOnExplicitEmptySlots = explicitEmpty
                    },
                )
                tryOnFinalizeError?.let { message ->
                    val colors = LocalWenwenColors.current
                    Box(
                        Modifier.align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(
                                horizontal = WenwenTokens.Spacing.pageMargin,
                                vertical = WenwenTokens.Spacing.cardGap,
                            )
                            .clip(WenwenTokens.Radius.cardSmall)
                            .background(colors.surfaceMuted)
                            .padding(
                                horizontal = WenwenTokens.Spacing.cardGap,
                                vertical = WenwenTokens.Spacing.compactGap,
                            ),
                    ) {
                        Text(
                            message,
                            style = WenwenTokens.Typography.caption,
                            color = colors.textSecondary,
                        )
                    }
                }
            } else if (route == WenwenRoute.Wardrobe) {
                WardrobeScreen(
                    onNavigate = {
                        navigateRoute(it)
                    },
                    // 点瀑布流单品进所属类别页定位，点类别行进该类页（#651）
                    onOpenItem = ::openWardrobeItem,
                    onOpenCategory = { category -> openCategory(category) },
                    modifier = Modifier.fillMaxSize(),
                    // 生产传 Room 真实状态与照片，演示不进生产路径（Issue #164）。
                    state = wardrobeState,
                    // 减少动效与底栏同口径，胶囊收放直接切换（Issue #255）。
                    reduceMotion = reduceMotion,
                    // 衣橱到详情共享转场（Issue #390）：网格图片挂
                    // 共享 modifier，异 Tab 不渲染本页不会错配。
                    sharedTransition = sharedTransition,
                    isDemo = false,
                    onRetry = { retryRoomItems() },
                    deleteState = wardrobeDeleteController.state,
                    onDeleteRequested = { id ->
                        val name = roomItems?.firstOrNull { it.id == id }?.name
                            ?: "这件衣服"
                        scope.launch {
                            wardrobeDeleteController.delete(id, name) {
                                val repository = itemRepository
                                    ?: error("本地库还没接好")
                                repository.deleteItem(id)
                                tryOnSemiAuto.onItemPhotosRemoved(
                                    id, System.currentTimeMillis(),
                                )
                            }
                        }
                    },
                    onUndoDelete = {
                        scope.launch {
                            wardrobeDeleteController.undo { id ->
                                val repository = itemRepository
                                    ?: error("本地库还没接好")
                                repository.restoreItem(id)
                            }
                        }
                    },
                    onDismissDeleteNotice = {
                        wardrobeDeleteController.dismissFailure()
                    },
                    externalFilterRequest = wardrobeFilterRequest,
                    photoFileFor = photoFileFor,
                    itemPhotosFor = { itemId ->
                        itemPhotoRepository?.getPhotos(itemId).orEmpty()
                    },
                    // Issue #236：待确认横幅读真实队列，长按编辑直达编辑页，
                    // 围绕它搭配把单品预锁定带进搭配页并补空位
                    // （Issue #522），再切搭配 Tab。
                    pendingCount = intakeQueue.size,
                    bottomBarController = wardrobeBottomBarController,
                    actionMessage = wardrobeActionMessage,
                    onDismissActionMessage = { wardrobeActionMessage = null },
                    onEditItem = { id ->
                        editExternalMessage = null
                        navigator.navigate(WenwenRoute.EditItem, itemId = id)
                    },
                    onUseInOutfit = { id ->
                        // 围绕它搭配（Issue #522）：候选池与 Room 可能
                        // 短暂不同步，回退最新 roomItems 转换；本件
                        // 预锁定为锚点并只补空位（已选不换、亲手
                        // 留空不回填，与搭配页扇形「围绕它」同口径）。
                        // 保存中未生效不切页，不静默失败。
                        val item = matchController.poolItems
                            .firstOrNull { it.id == id }
                            ?: roomItems?.firstOrNull { it.id == id }
                                ?.toMatchItem()
                        handlePreLock(
                            LockGate.EntrySource.WardrobeAround,
                            item,
                        ) { wardrobeActionMessage = it }
                    },
                )
            } else if (route == WenwenRoute.Shuffle) {
                ShuffleScreen(
                    onBack = {
                        requestSystemBack()
                    },
                    onNavigate = {
                        navigateRoute(it)
                    },
                    modifier = Modifier.fillMaxSize(),
                    // 真实牌组到达但会话控制器还没建好时先加载，
                    // 不拿演示牌组顶一帧（Issue #166）。
                    initialState = if (shuffleState is ShuffleUiState.Content &&
                        activeShuffleController == null
                    ) {
                        ShuffleUiState.Loading
                    } else {
                        shuffleState
                    },
                    isDemo = demoSession,
                    initialController = activeShuffleController,
                    onOpenTryOn = { outfit -> openTryOn(outfit) },
                    onRetry = { retryRoomItems() },
                    photoFileFor = photoFileFor,
                    photoHashForItem = { id ->
                        roomItems?.firstOrNull { it.id == id }?.photoHash
                    },
                    onToggleLikeOutfit = if (demoSession) {
                        null
                    } else {
                        { outfit, liked -> persistShuffleLike(outfit, liked) }
                    },
                    reduceMotion = reduceMotion,
                )
            } else if (route == WenwenRoute.Import) {
                ImportScreen(
                    onBack = {
                        requestSystemBack()
                    },
                    onNavigate = {
                        navigateRoute(it)
                    },
                    modifier = Modifier.fillMaxSize(),
                    // 真数据模式件数读 Room 与待确认队列；演示模式保持原演示数。
                    initialState = if (intakeReal) {
                        if (roomItems == null) {
                            ImportUiState.Loading
                        } else {
                            // 被拒不丢真实计数（Issue #312），横幅单独传。
                            ImportUiState.Content(
                                importedCount = roomItems?.size ?: 0,
                                pendingCount = intakeQueue.size,
                                categoryCounts = categoryCountsOf(
                                    roomItems.orEmpty().map { it.category },
                                ),
                            )
                        }
                    } else {
                        demoImportState
                    },
                    onEntrySelected = if (intakeReal) {
                        { entry ->
                            when (entry) {
                                ImportEntry.BURST -> {
                                    intakeSource = CaptureSource.BURST
                                    navigator.navigate(WenwenRoute.CaptureFlow)
                                }
                                ImportEntry.ALBUM -> {
                                    intakeSource = CaptureSource.ALBUM
                                    navigator.navigate(WenwenRoute.CaptureFlow)
                                    launchAlbum()
                                }
                                ImportEntry.WORN_SINGLE -> {
                                    intakeSource = CaptureSource.WORN_SINGLE
                                    navigator.navigate(WenwenRoute.CaptureFlow)
                                    requestCamera()
                                }
                                ImportEntry.PENDING -> openPendingQueue()
                            }
                        }
                    } else {
                        null
                    },
                    onPrimaryAction = if (intakeReal) {
                        {
                            intakeSource = CaptureSource.BURST
                            navigator.navigate(WenwenRoute.CaptureFlow)
                        }
                    } else {
                        null
                    },
                    onAlbumImport = if (intakeReal) {
                        {
                            intakeSource = CaptureSource.ALBUM
                            navigator.navigate(WenwenRoute.CaptureFlow)
                            launchAlbum()
                        }
                    } else {
                        null
                    },
                    onCategorySelected = { filter ->
                        // 序号用时间戳：进程重建后不与已消费序号撞号被丢弃。
                        wardrobeFilterRequest =
                            System.currentTimeMillis() to filter
                        navigator.navigate(WenwenRoute.Wardrobe)
                    },
                    onMuseImport = if (intakeReal) {
                        { launchMuse() }
                    } else {
                        null
                    },
                    museImporting = museImporting,
                    onCancelMuseImport = { museImportJob?.cancel() },
                    museProgress = museProgress,
                    museSummary = museSummary,
                    onDismissMuseSummary = { museSummary = null },
                    onMuseSummaryGoPending = {
                        navigateRoute(WenwenRoute.PendingConfirm)
                    },
                    notice = importNotice,
                    onManualCamera = if (intakeReal) {
                        { launchManualCamera() }
                    } else {
                        null
                    },
                    onManualAlbum = if (intakeReal) {
                        { launchManualAlbum() }
                    } else {
                        null
                    },
                    cameraDenied = intakeReal && intakeCameraDenied,
                    cameraPermanentlyDenied =
                        intakeReal && intakeCameraPermanentlyDenied,
                    cameraUnavailable = intakeReal && intakeCameraUnavailable,
                    onRetryOpenCamera = if (intakeReal) {
                        {
                            intakeSource = CaptureSource.BURST
                            navigator.navigate(WenwenRoute.CaptureFlow)
                            requestCamera()
                        }
                    } else {
                        null
                    },
                    onOpenCameraSettings = if (intakeReal) {
                        { openCameraSettings() }
                    } else {
                        null
                    },
                )
            } else if (route == WenwenRoute.Match) {
                MatchScreen(
                    onNavigate = {
                        navigateRoute(it)
                    },
                    state = matchState,
                    controller = matchController,
                    isDemo = demoSession,
                    reduceMotion = reduceMotion,
                    onRetry = { retryRoomItems() },
                    onSaveOutfit = { request ->
                        // 保存即收藏（Issue #165）：落库成功才报已保存，
                        // 失败保留选择可重试，不拿演示或内存状态冒充。
                        val repository = outfitRepository
                        when {
                            demoSession -> SaveOutfitResult.Failure(
                                "演示数据不能保存，录入真实衣服后就能保存。",
                            )
                            repository == null -> SaveOutfitResult.Failure(
                                "本地库还没接好，这套还没保存，当前选择还在。",
                            )
                            else -> try {
                                SaveOutfitResult.Success(
                                    repository.upsertOutfit(
                                        Outfit(
                                            id = request.outfitId,
                                            name = request.name,
                                            itemIds = request.itemIds,
                                            lockedItemIds = request.lockedItemIds,
                                            aiReason = request.aiReason,
                                            isFavorite = true,
                                        ),
                                    ),
                                )
                            } catch (error: CancellationException) {
                                throw error
                            } catch (error: Exception) {
                                SaveOutfitResult.Failure(
                                    "保存失败，当前选择还在，可以再试一次。",
                                )
                            }
                        }
                    },
                    photoFileFor = photoFileFor,
                    onUnfavoriteOutfit = { outfitId ->
                        // 底部心动取消收藏（Issue #364、#598）：清收藏标记，
                        // 搭配行保留，成功才回未收藏态。
                        val repository = outfitRepository
                        if (demoSession || repository == null) {
                            false
                        } else {
                            repository.updateFavorite(outfitId, false) != null
                        }
                    },
                    onOpenSelector = { slot ->
                        // 配饰不进搭配页（Issue #597、#598）：四槽外
                        // 点按明示不打开选择器，防御旧入口。
                        if (slot in matchVisibleSlots) {
                            selectorSlotName = slot.name
                            navigator.navigate(WenwenRoute.ItemSelector)
                        } else {
                            topNoticeController.show(
                                LockGate.NOT_IN_MATCH_MESSAGE,
                            )
                        }
                    },
                    // 点按已有单品进大图详情（Issue #599）。
                    onOpenItemDetail = { itemId -> openItem(itemId) },
                    onOpenTryOn = { outfit -> openTryOn(outfit) },
                    tryOnEntryFor = { outfitId, itemIds ->
                        val hasResult = roomOutfits?.any {
                            it.deletedAt == null &&
                                it.itemIds.toSet() == itemIds.toSet() &&
                                !it.tryOnPhotoHash.isNullOrBlank()
                        } == true || (outfitId != null &&
                            tryOnEntryRecords.any {
                                it.outfitId == outfitId &&
                                    it.state ==
                                    com.wenwen.wardrobe.data.tryon
                                        .TryOnRemoteState.DONE
                            })
                        val hasActive = outfitId != null &&
                            tryOnEntryRecords.any {
                                it.outfitId == outfitId && it.state.isActive
                            }
                        tryOnEntryState(hasResult, hasActive)
                    },
                    tryOnUnseenFor = { outfitId, _ ->
                        outfitId != null && tryOnEntryRecords.any {
                            it.outfitId == outfitId &&
                                it.id in tryOnUnseenDoneIds
                        }
                    },
                    onOpenTryOnEntry = { outfit, _ ->
                        openTryOn(outfit)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (route == WenwenRoute.WardrobeCategoryDetail) {
                // 衣橱类别二级页 A2（Issue #651）：同类单品按衣橱
                // 顺序，当前件照片组单独观察；喜欢、暂不推荐、记录
                // 穿着、复制、删除撤销、用它搭、常搭全部复用详情
                // 宿主逻辑，不复制第二套落库路径。
                val category = WardrobeCategory.fromKey(
                    targetFrame.entry.categoryKey,
                )
                val focusItemId = targetFrame.entry.focusItemId
                var categoryCurrentId by remember(
                    category.name, focusItemId,
                ) { mutableStateOf(focusItemId) }
                var categoryPhotos by remember(categoryCurrentId) {
                    mutableStateOf<
                        List<com.wenwen.wardrobe.domain.model.ItemPhoto>?,
                        >(null)
                }
                LaunchedEffect(categoryCurrentId, itemPhotoRepository) {
                    val currentId = categoryCurrentId
                    if (currentId != null && itemPhotoRepository != null) {
                        try {
                            itemPhotoRepository.observePhotos(currentId)
                                .collect { categoryPhotos = it }
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            categoryPhotos = emptyList()
                            detailExternalMessage = "角度图没读出来，先显示封面"
                        }
                    }
                }
                // 编辑回流：返回停介绍页；改了类别原地换新类别页
                // 定位该件，不叠旧类别页。单品暂未回流时等观察
                // 发射再判，离开类别与编辑两页后清来源防串页。
                LaunchedEffect(
                    categoryEditOrigin, roomItems, category.name,
                ) {
                    val origin = categoryEditOrigin
                        ?: return@LaunchedEffect
                    if (origin.first != category.name) return@LaunchedEffect
                    val item = roomItems?.firstOrNull { it.id == origin.second }
                        ?: return@LaunchedEffect
                    categoryEditOrigin = null
                    categoryReturnIntroToken++
                    val owner = WardrobeCategory.of(item.category)
                    if (category != WardrobeCategory.ALL && owner != category) {
                        navigator.replaceCurrent(
                            WenwenNavEntry(
                                route = WenwenRoute.WardrobeCategoryDetail,
                                categoryKey = owner.name,
                                focusItemId = item.id,
                            ),
                        )
                    }
                }
                val categoryItems = roomItems.orEmpty()
                    .filter { category.contains(it.category) }
                    .map { item ->
                        item.toDetailData().copy(
                            photos = if (item.id == categoryCurrentId) {
                                categoryPhotos.orEmpty()
                            } else {
                                emptyList()
                            },
                            liked = item.id in likedIds,
                            combos = detailCombosFor(
                                item.id,
                                roomOutfits.orEmpty(),
                                roomItems.orEmpty(),
                            ),
                        )
                    }
                CategoryDetailScreen(
                    category = category,
                    items = categoryItems,
                    focusItemId = focusItemId,
                    loading = roomItems == null,
                    errorMessage = if (
                        wardrobeLoadFailed && categoryItems.isEmpty() &&
                        roomItems != null
                    ) {
                        "衣橱没读出来，请返回上一页再试一次。"
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxSize(),
                    isDemo = false,
                    reduceMotion = reduceMotion,
                    externalMessage = detailExternalMessage,
                    photoFileFor = photoFileFor,
                    returnIntroToken = categoryReturnIntroToken,
                    onBack = { requestSystemBack() },
                    onCurrentItemChanged = { id ->
                        if (categoryCurrentId != id) categoryCurrentId = id
                    },
                    onEdit = { data ->
                        categoryEditOrigin = category.name to data.id
                        openEdit(data)
                    },
                    onDataChanged = { applyDetailChange(it) },
                    onRecordWear = ::applyDetailRecordWear,
                    onDeleted = { data ->
                        deleteDetailItem(
                            data,
                            persisted = roomItems?.any {
                                it.id == data.id
                            } == true,
                        )
                    },
                    onUndoDelete = { data ->
                        undoDetailDelete(expectedId = data.id)
                    },
                    onClone = { data ->
                        cloneDetailItem(
                            roomItems?.firstOrNull { it.id == data.id }
                                ?.copy(
                                    photos = categoryPhotos.orEmpty()
                                        .ifEmpty {
                                            roomItems?.firstOrNull {
                                                it.id == data.id
                                            }?.photos.orEmpty()
                                        },
                                ),
                        )
                    },
                    onUseInOutfit = { id ->
                        // 类别二级页直达试穿（Issue #669，用户
                        // 定版）：锁定本件、补空位后带当前套进
                        // 虚拟试穿预览，不经搭配页；失败留原页
                        // 明示。详情页与衣橱围绕它不扩大。
                        val item = matchController.poolItems
                            .firstOrNull { it.id == id }
                            ?: roomItems?.firstOrNull { it.id == id }
                                ?.toMatchItem()
                        handlePreLock(
                            LockGate.EntrySource.CategoryUse,
                            item,
                            onLocked = {
                                val outfit =
                                    matchController.currentTryOnOutfit()
                                val coreMissing =
                                    matchController.coreMissingSlots()
                                if (outfit == null ||
                                    coreMissing.isNotEmpty()
                                ) {
                                    // 补空位后核心部位仍缺（Issue
                                    // #669 codex P1）：留原页明示
                                    // 缺什么，不带不成套进试穿。
                                    detailExternalMessage =
                                        if (coreMissing.isEmpty()) {
                                            "暂时没凑出一套，先去搭配页看看。"
                                        } else {
                                            "衣橱里还缺" + coreMissing
                                                .joinToString("、") {
                                                    it.label
                                                } +
                                                "，先录一件再用它搭一套。"
                                        }
                                    false
                                } else {
                                    openTryOn(
                                        outfit,
                                        lockedItemIds = setOf(id),
                                        explicitEmptySlots =
                                            matchController
                                                .explicitEmptySlots(),
                                    )
                                    true
                                }
                            },
                        ) { detailExternalMessage = it }
                    },
                    onOpenCombo = { combo ->
                        // 常搭卡按标记进收藏/喜欢列表，与详情同口径。
                        when {
                            combo.isFavorite -> navigator.navigate(
                                WenwenRoute.MyOutfits,
                                segment = SavedOutfitSegment.Favorites,
                            )
                            combo.isLiked -> navigator.navigate(
                                WenwenRoute.MyOutfits,
                                segment = SavedOutfitSegment.Likes,
                            )
                            else -> navigator.navigate(WenwenRoute.Match)
                        }
                    },
                    onImportClick = {
                        navigator.navigate(WenwenRoute.Import)
                    },
                )
            } else if (route == WenwenRoute.ItemDetail) {
                val itemId = targetFrame.entry.itemId
                val resolution = resolveItem(itemId, roomItems, demoStore)
                // 多图照片组（Issue #270）：真实单品观察照片流，首帧
                // 到达前先加载，不先闪单图版式再跳多图；演示单图。
                var detailPhotos by remember(itemId) {
                    mutableStateOf<List<com.wenwen.wardrobe.domain.model.ItemPhoto>?>(null)
                }
                LaunchedEffect(itemId, itemPhotoRepository, resolution) {
                    if (resolution is ItemResolution.Persisted &&
                        itemPhotoRepository != null && itemId != null
                    ) {
                        try {
                            itemPhotoRepository.observePhotos(itemId).collect {
                                detailPhotos = it
                            }
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            detailPhotos = emptyList()
                            detailExternalMessage = "角度图没读出来，先显示封面"
                        }
                    }
                }
                val detailState = when (resolution) {
                    ItemResolution.Loading -> ItemDetailUiState.Loading
                    ItemResolution.Missing -> detailDeletedSnapshot
                        ?.takeIf { it.first.id == itemId }
                        ?.let { ItemDetailUiState.Content(it.first) }
                        ?: ItemDetailUiState.Error(
                            "这件单品已经不在衣橱里了，返回上一页看看。",
                        )
                    is ItemResolution.Persisted -> if (
                        itemPhotoRepository != null && detailPhotos == null
                    ) {
                        ItemDetailUiState.Loading
                    } else {
                        ItemDetailUiState.Content(
                        resolution.item.toDetailData().copy(
                            photos = detailPhotos.orEmpty(),
                            liked = resolution.item.id in likedIds,
                            // 常搭真数据（Issue #239）：已保存搭配含本件才显。
                            combos = detailCombosFor(
                                resolution.item.id,
                                roomOutfits.orEmpty(),
                                roomItems.orEmpty(),
                            ),
                        ),
                        )
                    }
                    is ItemResolution.Demo -> ItemDetailUiState.Content(
                        resolution.item.toDetailData(),
                    )
                }
                ItemDetailScreen(
                    onBack = {
                        requestSystemBack()
                    },
                    onNavigate = {
                        navigateRoute(it)
                    },
                    modifier = Modifier.fillMaxSize(),
                    initialState = detailState,
                    onEdit = ::openEdit,
                    onDataChanged = { applyDetailChange(it) },
                    onRecordWear = ::applyDetailRecordWear,
                    onDeleted = {
                        val data = (detailState as? ItemDetailUiState.Content)?.data
                        if (data == null) {
                            false
                        } else {
                            deleteDetailItem(
                                data,
                                persisted =
                                    resolution is ItemResolution.Persisted,
                                applyDemo = {
                                    demoStore.applyDetail(
                                        data, deleted = true,
                                    )
                                    demoVersion++
                                },
                            )
                        }
                    },
                    onUndoDelete = {
                        undoDetailDelete(
                            applyDemo = { data ->
                                demoStore.applyDetail(data, deleted = false)
                                demoVersion++
                            },
                        )
                    },
                    onClone = if (resolution is ItemResolution.Persisted) {
                        {
                            cloneDetailItem(
                                resolution.item.copy(
                                    photos = detailPhotos.orEmpty()
                                        .ifEmpty { resolution.item.photos },
                                ),
                            )
                        }
                    } else {
                        null
                    },
                    isDemo = resolution is ItemResolution.Demo,
                    // 共享转场只认衣橱来源（Issue #390）：详情在
                    // 衣橱 Tab 栈内才挂共享 modifier，今日、搭配、
                    // 收藏来源不传，降级原有淡入。加载态大图信息
                    // 同口径，宿主已知单品时先显缓存图接转场。
                    sharedTransition = sharedTransition.takeIf {
                        targetFrame.tab == WenwenRoute.Wardrobe
                    },
                    sharedItemId = itemId,
                    loadingSharedHero = (resolution as? ItemResolution.Persisted)
                        ?.takeIf { targetFrame.tab == WenwenRoute.Wardrobe }
                        ?.let { persisted ->
                            LoadingSharedHero(
                                itemId = persisted.item.id,
                                name = persisted.item.name,
                                photoHash = persisted.item.photoHash
                                    .takeIf { it.isNotBlank() },
                            )
                        },
                    onUseInOutfit = { id ->
                        // 用它搭一套默认锁定本件（信任批 P0-3）：
                        // 候选池优先、Room 最新数据回退，与衣橱
                        // 「用它搭」同一口径（Issue #236），再多
                        // 锁定一步。演示会话的演示件不在演示池时
                        // 按演示数据构造，只在演示会话内用，
                        // 不把演示 id 注入生产搭配。换件加锁定
                        // 全成才切搭配页；失败留在详情明说，
                        // 原选择与原锁定不被破坏。
                        val item = matchController.poolItems
                            .firstOrNull { it.id == id }
                            ?: roomItems?.firstOrNull { it.id == id }
                                ?.toMatchItem()
                            ?: (resolution as? ItemResolution.Demo)
                                ?.takeIf { demoSession }
                                ?.item
                                ?.takeIf { it.id == id }
                                ?.let { demo ->
                                    MatchItem(
                                        id = demo.id,
                                        slot = matchSlotFor(demo.category),
                                        name = demo.name,
                                        detail = demo.meta,
                                        kind = when (
                                            matchSlotFor(demo.category)
                                        ) {
                                            MatchSlot.TOP -> GarmentKind.TOP
                                            MatchSlot.BOTTOM ->
                                                GarmentKind.BOTTOM
                                            MatchSlot.OUTERWEAR ->
                                                GarmentKind.COAT
                                            MatchSlot.SHOES ->
                                                GarmentKind.SHOES
                                            MatchSlot.ACCESSORY ->
                                                GarmentKind.BAG
                                        },
                                        imageRes = demo.imageRes,
                                        category = demo.category,
                                    )
                                }
                        handlePreLock(
                            LockGate.EntrySource.DetailUse,
                            item,
                        ) { detailExternalMessage = it }
                    },
                    externalMessage = detailExternalMessage,
                    photoFileFor = photoFileFor,
                    reduceMotion = reduceMotion,
                    onSetCoverPhoto = if (
                        resolution is ItemResolution.Persisted &&
                        itemPhotoRepository != null
                    ) {
                        { photo ->
                            scope.launch {
                                // 与编辑回写同一把锁串行（Issue #270）。
                                val result = runCatching {
                                    editMutex.withLock {
                                        withContext(Dispatchers.IO) {
                                            itemPhotoRepository.setCover(photo.id)
                                        }
                                    }
                                }
                                val message = result.exceptionOrNull()?.let {
                                    it.message ?: "封面没设上，原封面保留，可以再试一次"
                                } ?: "已设为封面，衣橱和搭配里都显示这张"
                                detailExternalMessage = message
                                delay(2500)
                                if (detailExternalMessage == message) {
                                    detailExternalMessage = null
                                }
                            }
                        }
                    } else {
                        null
                    },
                    onRemovePhoto = if (
                        resolution is ItemResolution.Persisted &&
                        itemPhotoRepository != null
                    ) {
                        { photo ->
                            // 确认后才删（信任批 P0-7）：同一把锁串行，
                            // 成功返回递补封面给撤销条，失败返回 null
                            // 并明示原因，照片与原封面保留。
                            val result = runCatching {
                                editMutex.withLock {
                                    withContext(Dispatchers.IO) {
                                        itemPhotoRepository.removePhoto(photo.id)
                                    }
                                }
                            }
                            result.fold(
                                onSuccess = { remaining ->
                                    detailExternalMessage = null
                                    DetailPhotoRemoval(
                                        promotedCoverId = if (photo.isCover) {
                                            remaining.firstOrNull { it.isCover }?.id
                                        } else {
                                            null
                                        },
                                    )
                                },
                                onFailure = {
                                    detailExternalMessage =
                                        it.message ?: "这张没删掉，可以再试一次"
                                    null
                                },
                            )
                        }
                    } else {
                        null
                    },
                    onRestorePhoto = if (
                        resolution is ItemResolution.Persisted &&
                        itemPhotoRepository != null
                    ) {
                        { photo, promotedCoverId ->
                            // 撤销删照片（信任批 P0-7）：恢复库里软删行；
                            // 封面被用户改选过则保持现封面并明示。
                            // 失败保留撤销条可重试。
                            val result = runCatching {
                                editMutex.withLock {
                                    withContext(Dispatchers.IO) {
                                        itemPhotoRepository.restorePhoto(
                                            photo, promotedCoverId,
                                        )
                                    }
                                }
                            }
                            result.fold(
                                onSuccess = { restored ->
                                    detailExternalMessage = when {
                                        photo.isCover &&
                                            !restored.coverRestored ->
                                            "照片已恢复，封面保持现在的"
                                        photo.isCover -> "封面已恢复"
                                        else -> "已恢复这张照片"
                                    }
                                    true
                                },
                                onFailure = {
                                    detailExternalMessage =
                                        it.message
                                            ?: "撤销没成功，这张还没回来，可以再点撤销"
                                    false
                                },
                            )
                        }
                    } else {
                        null
                    },
                    onOpenCombo = { combo ->
                        // 常搭卡按标记进收藏/喜欢列表（Issue #239），
                        // 两样都不是的已保存搭配回搭配页，不编造去向。
                        when {
                            combo.isFavorite -> navigator.navigate(
                                WenwenRoute.MyOutfits,
                                segment = SavedOutfitSegment.Favorites,
                            )
                            combo.isLiked -> navigator.navigate(
                                WenwenRoute.MyOutfits,
                                segment = SavedOutfitSegment.Likes,
                            )
                            else -> navigator.navigate(WenwenRoute.Match)
                        }
                    },
                )
            } else if (route == WenwenRoute.MyOutfits) {
                // 收藏与喜欢合并单页双分段（Issue #294）：数据双列表，
                // 移除/撤销/点卡试穿各走原逻辑，互不影响。
                MyOutfitsScreen(
                    segment = navState.currentEntry.segment,
                    onSegmentChange = { navigator.setSavedOutfitSegment(it) },
                    onBack = { requestSystemBack() },
                    onNavigate = { navigateRoute(it) },
                    favoritesState = favoritesState,
                    likesState = likesState,
                    isDemo = demoSession,
                    favoriteRemoveNotice = favoriteRemoveNotice,
                    likeRemoveNotice = likesMessage,
                    favoriteUndoNotice = favoriteUndo?.let { "已移除收藏「${it.second}」" },
                    likeUndoNotice = likeUndo?.let { "已移除喜欢「${it.second}」" },
                    removingFavoriteIds = removingFavoriteIds,
                    removingLikeIds = removingLikeIds,
                    photoFileFor = photoFileFor,
                    onViewOutfitCover = { outfitId, coverPhotoHash ->
                        // 心动详情/预览打开上身图清未查看（Issue
                        // #628）：封面确是该套 tryOnPhotoHash 且
                        // 文件在本机才清，封面回退单品图不清；
                        // 记录身份与结果哈希在控制器内再核一遍。
                        if (!demoSession && coverPhotoHash != null) {
                            val outfit = roomOutfits?.firstOrNull {
                                it.id == outfitId && it.deletedAt == null
                            }
                            if (outfit?.tryOnPhotoHash == coverPhotoHash &&
                                photoFileFor(coverPhotoHash)?.isFile == true
                            ) {
                                scope.launch {
                                    val cleared = withContext(Dispatchers.IO) {
                                        tryOnSemiAuto
                                            .markDoneSeenForViewedOutfit(
                                                outfitId, coverPhotoHash,
                                            )
                                    }
                                    if (cleared.isNotEmpty()) {
                                        tryOnUnseenDoneIds =
                                            tryOnUnseenDoneIds - cleared.toSet()
                                    }
                                }
                            }
                        }
                    },
                    onRetryFavorites = { retryFavorites() },
                    onRetryLikes = { retryLikes() },
                    onUndoRemoveFavorite = {
                        val undo = favoriteUndo
                        if (undo != null) {
                            if (demoSession) {
                                demoRemovedFavoriteIds =
                                    demoRemovedFavoriteIds - undo.first
                                favoriteUndo = null
                            } else {
                                scope.launch {
                                    try {
                                        val restored = outfitRepository
                                            ?.updateFavorite(undo.first, true)
                                        if (restored == null) {
                                            favoriteRemoveNotice =
                                                "撤销没成功，这套还没回到收藏里，可以再点撤销。"
                                        } else {
                                            favoriteRemoveNotice = null
                                            if (favoriteUndo == undo) favoriteUndo = null
                                        }
                                    } catch (error: CancellationException) {
                                        throw error
                                    } catch (error: Exception) {
                                        favoriteRemoveNotice =
                                            "撤销没成功，这套还没回到收藏里，可以再点撤销。"
                                    }
                                }
                            }
                        }
                    },
                    onUndoRemoveLike = {
                        val undo = likeUndo
                        if (undo != null) {
                            scope.launch {
                                try {
                                    val restored = outfitRepository
                                        ?.updateLiked(undo.first, true)
                                    if (restored == null) {
                                        likesMessage =
                                            "撤销没成功，这套还没回到喜欢里，可以再点撤销"
                                    } else {
                                        likesMessage = null
                                        if (likeUndo == undo) likeUndo = null
                                    }
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (error: Exception) {
                                    likesMessage =
                                        "撤销没成功，这套还没回到喜欢里，可以再点撤销"
                                }
                            }
                        }
                    },
                    onRemoveFavorite = { outfitId ->
                        val name = (favoritesState as? FavoritesUiState.Content)
                            ?.entries?.firstOrNull { it.id == outfitId }?.name
                            ?: "这套搭配"
                        if (demoSession) {
                            demoRemovedFavoriteIds =
                                demoRemovedFavoriteIds + outfitId
                            favoriteRemoveNotice = null
                            favoriteUndo = outfitId to name
                        } else if (outfitId !in removingFavoriteIds) {
                            removingFavoriteIds = removingFavoriteIds + outfitId
                            scope.launch {
                                try {
                                    val updated = outfitRepository
                                        ?.updateFavorite(outfitId, false)
                                    if (updated == null) {
                                        favoriteRemoveNotice =
                                            "移除没成功，这套还在收藏里，可以再试一次。"
                                    } else {
                                        favoriteRemoveNotice = null
                                        favoriteUndo = outfitId to name
                                    }
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (error: Exception) {
                                    favoriteRemoveNotice =
                                        "移除没成功，这套还在收藏里，可以再试一次。"
                                } finally {
                                    removingFavoriteIds =
                                        removingFavoriteIds - outfitId
                                }
                            }
                        }
                    },
                    onRemoveLike = { outfitId ->
                        val name = (likesState as? LikesUiState.Content)
                            ?.entries?.firstOrNull { it.outfitId == outfitId }?.name
                            ?: "这套搭配"
                        if (outfitId !in removingLikeIds) {
                            removingLikeIds = removingLikeIds + outfitId
                            scope.launch {
                                try {
                                    val updated = outfitRepository
                                        ?.updateLiked(outfitId, false)
                                    if (updated == null) {
                                        likesMessage =
                                            "移除没成功，这套还在喜欢里，可以再试一次"
                                    } else {
                                        likesMessage = null
                                        likeUndo = outfitId to name
                                    }
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (error: Exception) {
                                    likesMessage =
                                        "移除没成功，这套还在喜欢里，可以再试一次"
                                } finally {
                                    removingLikeIds =
                                        removingLikeIds - outfitId
                                }
                            }
                        }
                    },
                    onOpenFavorite = { outfitId ->
                        val selected = if (demoSession) {
                            demoFavoriteEntries.firstOrNull { it.id == outfitId }
                                ?.let { entry ->
                                    TodayOutfit(
                                        id = entry.id,
                                        weatherLine = "",
                                        reason = entry.detailLine ?: "",
                                        items = entry.items.map { thumb ->
                                            TodayItem(
                                                name = thumb.name,
                                                detail = "",
                                                kind = GarmentKind.TOP,
                                                id = thumb.id,
                                            )
                                        },
                                    )
                                }
                        } else {
                            favoriteOutfits
                                ?.firstOrNull { it.id == outfitId }
                                ?.let { selectedTodayOutfit(it) }
                        }
                        if (selected == null) {
                            favoriteRemoveNotice =
                                "这套单品都已删除，没法试穿，可以移除收藏"
                        } else {
                            favoriteRemoveNotice = null
                            openTryOn(selected)
                        }
                    },
                    onOpenLike = { outfitId ->
                        val outfit = likedOutfits
                            ?.firstOrNull { it.id == outfitId }
                        val selected = outfit?.let { selectedTodayOutfit(it) }
                        if (selected == null) {
                            likesMessage =
                                "这套单品都已删除，没法试穿，可以移除喜欢"
                        } else {
                            likesMessage = null
                            openTryOn(selected)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (route == WenwenRoute.Style) {
                // 我的风格接真实衣橱统计（Issue #308）：状态由单品流推导，
                // 不再恒显空态；读取失败可重新读取真重订 Room 流。
                StyleScreen(
                    onBack = {
                        requestSystemBack()
                    },
                    initialState = styleUiState(roomItems, wardrobeLoadFailed),
                    modifier = Modifier.fillMaxSize(),
                    onRetry = { retryRoomItems() },
                )
            } else if (route == WenwenRoute.CaptureFlow) {
                CaptureFlowScreen(
                    initialState = CaptureUiState.Content(
                        shots = emptyList(),
                        source = intakeSource,
                        draftRestored = intakeReal && intakeDraftRestored,
                    ),
                    onBack = {
                        requestSystemBack()
                    },
                    onAlbumImport = { if (intakeReal) launchAlbum() },
                    notice = importNotice,
                    onGoPending = { summary ->
                        if (intakeReal) {
                            openPendingQueue()
                        } else {
                            pendingState = PendingUiState.Content(
                                summary.pending.map { it.toPendingItem() },
                            )
                            navigator.navigate(WenwenRoute.PendingConfirm)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    externalShots = if (intakeReal) intakeShots else null,
                    cameraDenied = if (intakeReal) intakeCameraDenied else null,
                    onShutterRequest = if (intakeReal) {
                        { requestCamera() }
                    } else {
                        null
                    },
                    onRemoveShot = if (intakeReal) {
                        { shot ->
                            intakeShots = intakeShots.filterNot { it.id == shot.id }
                            // 移除后的草稿确认落盘、且落盘最新快照里
                            // 这一件已不存在、没有未解除的更新序号
                            // 才清理相机缓存原图；相册原图不动。
                            // 清理被 pending 序号或仍引用来源的落盘
                            // 快照拦截时不删，并把当前内存（这一件
                            // 已移除）可等待地重新持久化：新序号
                            // 更高，pending 的旧快照之后只会被取代
                            // 跳过，不把已移除的件写回磁盘，内存与
                            // 磁盘不分叉。保存失败时不重持久化，
                            // 磁盘旧草稿保留这一件与来源，重启仍可
                            // 凭来源重试，错误已明示。
                            scope.launch {
                                val cleanup = persistDraftAndDeleteSource(
                                    intakeShots, shot.id,
                                ) { deleteShotSource(shot) }
                                if (cleanup ==
                                    SourceCleanupResult.SOURCE_STILL_REFERENCED
                                ) {
                                    persistDraftAwait(intakeShots)
                                }
                            }
                        }
                    } else {
                        null
                    },
                    onRetryFailedExternal = if (intakeReal) {
                        { retryFailedIntake() }
                    } else {
                        null
                    },
                    onFinishRequest = if (intakeReal && intakeService != null) {
                        { summary, done ->
                            scope.launch {
                                try {
                                    val result = withContext(intakePersistDispatcher) {
                                        intakePersistMutex.withLock {
                                            intakeService.commitSummary(
                                                summary.pending + summary.failed,
                                            )
                                        }
                                    }
                                    intakeQueue = refreshPhotoPaths(
                                        withContext(Dispatchers.IO) {
                                            intakeService.loadQueue()
                                        },
                                    )
                                    // 已分流的件离开草稿，失败件保留草稿可重试；
                                    // 提交期间新选的照片不在本批，保留不动。
                                    val submittedIds = (
                                        summary.pending + summary.failed
                                        ).map { it.id }.toSet()
                                    intakeShots = result.failed +
                                        intakeShots.filter { it.id !in submittedIds }
                                    persistDraft(intakeShots)
                                    done(
                                        com.wenwen.wardrobe.ui.flowimport.IntakeSummary(
                                            pending = result.pending,
                                            failed = result.failed,
                                        ),
                                    )
                                } catch (e: Exception) {
                                    done(null)
                                }
                            }
                        }
                    } else {
                        null
                    },
                    onRetryOpenCamera = { if (intakeReal) requestCamera() },
                    showRetryCamera = intakeReal,
                    onManualFillFailed = if (intakeReal) {
                        { shot -> manualFromFailedShot(shot) }
                    } else {
                        null
                    },
                    cameraPermanentlyDenied =
                        intakeReal && intakeCameraPermanentlyDenied,
                    cameraUnavailable = intakeReal && intakeCameraUnavailable,
                    onOpenCameraSettings = {
                        if (intakeReal) openCameraSettings()
                    },
                )
            } else if (route == WenwenRoute.PendingConfirm) {
                key(pendingSessionSeq) {
                    PendingConfirmScreen(
                        onBack = {
                            requestSystemBack()
                        },
                        modifier = Modifier.fillMaxSize(),
                        initialState = pendingState,
                        onRetake = { item ->
                            if (intakeReal) requestCamera(retakeItemId = item.id)
                        },
                        retakeNotice = if (intakeReal) intakeRetakeNotice else null,
                        qualityNotice = if (intakeReal) intakeQualityNotice else null,
                        qualityNoticeItemId = if (intakeReal) {
                            intakeQualityNoticeItemId
                        } else {
                            null
                        },
                        onRetakeAlbum = if (intakeReal) {
                            { item -> launchRetakeAlbum(item.id) }
                        } else {
                            null
                        },
                        onCropRotateRequest = if (intakeReal) {
                            { item, spec, done ->
                                cropRotatePendingPhoto(item, spec, done)
                            }
                        } else {
                            null
                        },
                        onRetryLoad = {
                            if (intakeReal) {
                                scope.launch {
                                    try {
                                        // 走 service 互斥内读队列，与提交/
                                        // 确认/编辑串行，不读旧快照。
                                        val queue = withContext(Dispatchers.IO) {
                                            refreshPhotoPaths(
                                                intakeService?.loadQueue()
                                                    ?: intakeStore.loadPending(),
                                            )
                                        }
                                        intakeQueue = queue
                                        intakeLoadError = null
                                        openPendingQueue()
                                    } catch (e: Exception) {
                                        intakeLoadError =
                                            "待确认队列读取失败，照片已保留，先别重复录入"
                                    }
                                }
                            }
                        },
                        onConfirmRequest = if (intakeReal && intakeService != null) {
                            { item, done ->
                                scope.launch {
                                    try {
                                        withContext(intakePersistDispatcher) {
                                            intakePersistMutex.withLock {
                                                intakeService.confirmPending(item)
                                                // 标记在锁内更新，排队中的编辑合并
                                                // 取锁后能看到，不把已入库件写回。
                                                intakeConfirmedIds += item.id
                                            }
                                        }
                                        intakeQueue = intakeQueue.filterNot {
                                            it.id == item.id
                                        }
                                        done(true)
                                    } catch (e: Exception) {
                                        done(false)
                                    }
                                }
                            }
                        } else {
                            null
                        },
                        onUndoConfirmRequest = if (intakeReal && intakeService != null) {
                            { items, confirmedSince, done ->
                                scope.launch {
                                    val result = try {
                                        withContext(intakePersistDispatcher) {
                                            intakePersistMutex.withLock {
                                                val undo = intakeService
                                                    .undoConfirmBatch(
                                                        items,
                                                        confirmedSince,
                                                    )
                                                // 撤销成功的件移出已确认标记，
                                                // 随后的队列合并才不把它们过滤掉；
                                                // 失败件标记保留，还在衣橱里。
                                                intakeConfirmedIds
                                                    .removeAll(undo.restoredIds.toSet())
                                                undo
                                            }
                                        }
                                    } catch (e: Exception) {
                                        BatchConfirmUndoResult(
                                            restoredIds = emptyList(),
                                            failedIds = items.map { it.id },
                                        )
                                    }
                                    if (result.restoredIds.isNotEmpty()) {
                                        runCatching {
                                            intakeQueue = refreshPhotoPaths(
                                                withContext(Dispatchers.IO) {
                                                    intakeService.loadQueue()
                                                },
                                            )
                                        }
                                    }
                                    done(result)
                                }
                            }
                        } else {
                            null
                        },
                        onQueueChange = if (intakeReal && intakeService != null) {
                            val sessionAtEntry = pendingSessionSeq
                            { queue ->
                                // 失效会话（返回再进入前的旧页面）整表回写直接拒绝；
                                // 已确认出队的件过滤掉，不许回队列。
                                if (sessionAtEntry == pendingSessionSeq) {
                                    scope.launch(intakePersistDispatcher) {
                                        intakePersistMutex.withLock {
                                            try {
                                                // service 互斥内原子读改写：
                                                // 以最新落盘队列合并编辑，期间
                                                // 新入队的件保留，已确认件不回
                                                // 队列，并发提交/确认不丢更新。
                                                val merged = intakeService.editQueue {
                                                    latest ->
                                                    mergePendingQueue(
                                                        latest = latest,
                                                        edited = queue,
                                                        confirmedIds =
                                                            intakeConfirmedIds,
                                                        deletedIds =
                                                            intakeDeletedIds.toSet(),
                                                    )
                                                }
                                                withContext(Dispatchers.Main) {
                                                    intakeQueue = merged
                                                }
                                            } catch (e: Exception) {
                                                intakeLoadError =
                                                    "待确认选择没存上，照片和已填的先保留在本页"
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            null
                        },
                        onDeletedIdsChange = { ids ->
                            intakeDeletedIds.clear()
                            intakeDeletedIds.addAll(ids)
                        },
                        onGoWardrobe = {
                            navigator.navigate(WenwenRoute.Wardrobe)
                        },
                        onGoToday = {
                            navigator.navigate(WenwenRoute.Today)
                        },
                        onGoIntake = {
                            navigator.navigate(WenwenRoute.Import)
                        },
                        initialDetailItemId = pendingFocusItemId,
                    )
                }
            } else if (route == WenwenRoute.ItemSelector) {
                when (val selector = selectorContext) {
                    null -> {
                        // 缺上下文不造演示请求，空状态加安全返回与录入引导
                        ItemSelectorScreen(
                            onBack = {
                                requestSystemBack()
                            },
                            modifier = Modifier.fillMaxSize(),
                            onGoWardrobe = {
                                navigator.navigate(WenwenRoute.Wardrobe)
                            },
                            onGoImport = {
                                navigator.navigate(WenwenRoute.Import)
                            },
                            onRetry = { retryRoomItems() },
                        )
                    }
                    is SelectorContext.MatchEdit -> {
                        val slot = selector.slot
                        // 选择器状态与搭配页同口径（Issue #166）：生产
                        // 只含 Room 未删除单品带真实照片、分类和季节，
                        // 首帧加载、读失败错误真重订、空衣橱引导录入；
                        // 演示会话才用演示池并带演示徽标。
                        val selectorState = when {
                            demoSession -> SelectorUiState.Content(
                                matchController.poolItems.map { it.toSelectorItem() },
                            )
                            itemRepository == null -> SelectorUiState.Error(
                                "本地库还没接好，重新打开 App 再试。",
                            )
                            else -> selectorUiState(
                                roomItems,
                                wardrobeLoadFailed,
                                wardrobeRefreshing,
                            )
                        }
                        val selectorItems =
                            (selectorState as? SelectorUiState.Content)?.items
                                ?: emptyList()
                        ItemSelectorScreen(
                            onBack = {
                                // 取消保留该部位草稿，只清上下文不改搭配
                                selectorSlotName = null
                                requestSystemBack()
                            },
                            modifier = Modifier.fillMaxSize(),
                            initialState = selectorState,
                            freshItems = {
                                if (demoSession) {
                                    matchController.poolItems
                                        .map { it.toSelectorItem() }
                                } else {
                                    roomItems.orEmpty()
                                        .map(WardrobeItem::toSelectorItem)
                                }
                            },
                            photoFileFor = photoFileFor,
                            targetSlotLabel = slot.label,
                            lockedItemIds = MatchSlot.entries
                                .filter { matchController.isLocked(it) }
                                .mapNotNull { matchController.itemOf(it)?.id }
                                .toSet(),
                            initialSelectedId = matchController.itemOf(slot)?.id,
                            targetLocked = matchController.isLocked(slot),
                            // 选择器内直接锁/解（Issue #550）：宿主
                            // controller 是唯一权威，保存中拒绝。
                            onToggleTargetLock = { desired ->
                                matchController.setLocked(slot, desired)
                            },
                            targetLockAvailable = LockGate.targetLockAvailable(
                                hasItem = matchController.itemOf(slot) != null,
                                explicitEmpty =
                                    matchController.isExplicitEmpty(slot),
                            ),
                            filters = selectorFiltersFor(selectorItems, slot.label),
                            isDemo = demoSession,
                            savedDraft = if (demoSession) null else selectorDrafts[slot.name],
                            onDraftChange = { draft ->
                                // 演示会话不写生产草稿，防演示上下文污染真实恢复
                                if (!demoSession) {
                                    selectorDrafts = selectorDrafts + (slot.name to draft)
                                }
                            },
                            onSubmit = { result ->
                                // 锁定集合与进入时不一致说明会话已变，拒绝回写并让页面提示；
                                // 生产选中件还须仍在 Room 未删除列表里，删了不回写。
                                val lockedNow = MatchSlot.entries
                                    .filter { matchController.isLocked(it) }
                                    .mapNotNull { matchController.itemOf(it)?.id }
                                    .toSet()
                                // 候选与提交同一真实池：搭配池还没同步到
                                // 最新 Room 发射时，按同一映射现算补齐，
                                // 看得见的单品提交不许必然失败。
                                val item = matchController.poolItems.firstOrNull {
                                    it.id == result.selectedId
                                } ?: roomItems?.firstOrNull {
                                    it.id == result.selectedId
                                }?.toMatchItem()
                                val decision = LockGate.selectorSubmit(
                                    submittedLockedItemIds =
                                        result.lockedItemIds,
                                    currentLockedItemIds = lockedNow,
                                    itemResolved = item != null,
                                    demoSession = demoSession,
                                    stillInWardrobe = roomItems?.any {
                                        it.id == result.selectedId
                                    } == true,
                                    inMatchSlots = slot in matchVisibleSlots,
                                )
                                val ok = decision ==
                                    LockGate.SelectorSubmitDecision.Proceed &&
                                    item != null &&
                                    matchController.replace(slot, item)
                                if (ok && item != null) {
                                    // 确认成功才清该部位草稿，失败保留
                                    selectorDrafts = selectorDrafts - slot.name
                                    selectorSlotName = null
                                    requestSystemBack()
                                    // 亲手换件锁态保留在部位上，明示
                                    // 不让用户不知情（Issue #550）。
                                    LockGate.replaceNotice(
                                        item.name,
                                        slot.label,
                                        matchController.isLocked(slot),
                                    )?.let { topNoticeController.show(it) }
                                }
                                ok
                            },
                            onLeaveEmpty = {
                                // 亲手留空（Issue #441）：锁定也放行保持锁态，
                                // 成功清草稿回搭配，AI 补全不再回填该部位。
                                val ok = matchController.clearSlot(slot)
                                if (ok) {
                                    selectorDrafts = selectorDrafts - slot.name
                                    selectorSlotName = null
                                    requestSystemBack()
                                    LockGate.leaveEmptyNotice(
                                        slot.label,
                                        matchController.isLocked(slot),
                                    )?.let { topNoticeController.show(it) }
                                }
                                ok
                            },
                            onAiPick = {
                                // AI 挑一件（Issue #441）：按这套推荐只挑本部位，
                                // 理由一句话回选择页展示，挑不到诚实说明。
                                val outcome = matchController.aiPickForSlot(slot)
                                val picked = outcome.item
                                if (outcome.changed && picked != null) {
                                    selectorDrafts = selectorDrafts - slot.name
                                    com.wenwen.wardrobe.ui.flowselector
                                        .SelectorAiPickResult(
                                            itemId = picked.id,
                                            reason = outcome.reason,
                                        )
                                } else {
                                    // 失败返回空（终审 P1），选择页走失败态，
                                    // 不把失败理由当成功展示。
                                    null
                                }
                            },
                            onGoWardrobe = {
                                navigator.navigate(WenwenRoute.Wardrobe)
                            },
                            onGoImport = {
                                navigator.navigate(WenwenRoute.Import)
                            },
                            onRetry = { retryRoomItems() },
                        )
                    }
                }
            } else if (route == WenwenRoute.EditItem) {
                val itemId = targetFrame.entry.itemId
                val rawResolution = resolveItem(itemId, roomItems, demoStore)
                // 来源固定：真实单品删除后从观察列表消失，同 id 演示单品不能
                // 顶上来切换来源，否则撤销删除只改演示会话、真实单品仍删着。
                val resolution = if (
                    rawResolution is ItemResolution.Demo &&
                    itemId?.let { editDemoById[it] } == false
                ) {
                    ItemResolution.Missing
                } else {
                    rawResolution
                }
                // 多图照片组（Issue #270）：真实单品首帧到达前先加载，
                // 不拿空照片组进编辑页误判单图；快照保留撤销入口。
                var editPhotos by remember(itemId) {
                    mutableStateOf<List<com.wenwen.wardrobe.domain.model.ItemPhoto>?>(null)
                }
                LaunchedEffect(itemId, itemPhotoRepository, resolution) {
                    if (resolution is ItemResolution.Persisted &&
                        itemPhotoRepository != null && itemId != null
                    ) {
                        try {
                            itemPhotoRepository.observePhotos(itemId).collect {
                                editPhotos = it
                            }
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            editPhotos = emptyList()
                            editExternalMessage = "角度图没读出来，先按封面编辑"
                        }
                    }
                }
                val resolvedState = when (resolution) {
                    ItemResolution.Loading -> EditUiState.Loading
                    ItemResolution.Missing -> null
                    is ItemResolution.Persisted -> if (
                        itemPhotoRepository != null && editPhotos == null &&
                        itemId?.let { editSnapshotById[it] } == null
                    ) {
                        EditUiState.Loading
                    } else {
                        EditUiState.Content(
                            resolution.item.toEditableItem().copy(
                                photos = editPhotos.orEmpty(),
                                hasPhotos = itemPhotoRepository != null,
                                photosBaseSignature = photoGroupSignature(
                                    editPhotos.orEmpty(),
                                ),
                            ),
                        )
                    }
                    is ItemResolution.Demo -> EditUiState.Content(
                        resolution.item.toEditableItem(),
                    )
                }
                // 快照与来源登记放副作用里，不在组合期写普通 Map。
                LaunchedEffect(itemId, resolvedState) {
                    if (resolvedState is EditUiState.Content && itemId != null) {
                        editSnapshotById[itemId] = resolvedState
                        // 来源只登记一次或由演示升级为真实，绝不反向翻回演示。
                        if (editDemoById[itemId] != false) {
                            editDemoById[itemId] = resolution is ItemResolution.Demo
                        }
                    }
                }
                // 删除后解析不到单品时用会话快照保留撤销入口，不顶成缺失态。
                val editState = resolvedState
                    ?: itemId?.let { editSnapshotById[it] }
                    ?: EditUiState.Missing
                EditItemScreen(
                    // 换照片落盘（Issue #239）：真实单品才许换，相册图
                    // 复制压缩进应用目录返回哈希，页面回写落库可撤销；
                    // 演示单品或本地库未接好明示拒绝，原照片保留。
                    onImportPhoto = { uri ->
                        val store = photoStore
                        when {
                            resolution is ItemResolution.Demo || demoSession ->
                                throw IllegalStateException(
                                    "演示单品不能换照片，录入真实衣服后就能换。",
                                )
                            store == null -> throw IllegalStateException(
                                "本地库还没接好，原照片保留。",
                            )
                            else -> withContext(Dispatchers.IO) {
                                store.importFromUri(context.contentResolver, uri)
                                    .photoHash
                            }
                        }
                    },
                    photoFileFor = photoFileFor,
                    onBack = {
                        // 先等全部待回写落定：成功才离页，失败留在编辑页
                        // 显示失败提示并保留修改可重试。等待期间新增的回写
                        // 继续等到全部落定，重复点返回不重复退栈。
                        if (!editLeaving) {
                            editLeaving = true
                            scope.launch {
                                while (editJobs.isNotEmpty()) {
                                    val pending = editJobs.toList()
                                    editJobs.clear()
                                    pending.forEach { it.join() }
                                }
                                editLeaving = false
                                if (editExternalMessage == null) {
                                    requestSystemBack()
                                }
                            }
                        }
                    },
                    initialState = editState,
                    onItemChanged = ::applyEditChange,
                    modifier = Modifier.fillMaxSize(),
                    isDemo = resolution is ItemResolution.Demo ||
                        (resolution is ItemResolution.Missing &&
                            itemId?.let { editDemoById[it] } == true),
                    externalMessage = editExternalMessage,
                )
            } else if (route == WenwenRoute.Finalize) {
                val outfitId = targetFrame.entry.outfitId
                val resolution = resolveOutfit(outfitId, roomOutfits, roomItems, demoStore)
                val finalizeState = when (resolution) {
                    OutfitResolution.Loading -> FinalizeUiState.Loading
                    OutfitResolution.Empty -> FinalizeUiState.Empty
                    is OutfitResolution.Incomplete -> FinalizeUiState.Error(resolution.message)
                    is OutfitResolution.Persisted -> FinalizeUiState.Content(
                        slots = persistedFinalizeSlots(resolution.items),
                        aiReason = resolution.outfit.aiReason.orEmpty().take(30),
                    )
                    is OutfitResolution.Demo -> FinalizeUiState.Content(
                        slots = demoFinalizeSlots(resolution.outfit),
                        aiReason = resolution.outfit.reason.take(30),
                    )
                }
                val isDemoFinalize = resolution is OutfitResolution.Demo
                // 记录器按定版会话创建并稳定持有：确认与纠正用同一实例，
                // 换一套重新进定版是新会话，不被上一套的已确认状态挡住。
                // 真实搭配缺穿着记录仓储时确认明确失败，不回退演示仓储，
                // 避免 id 相撞时把真实记录写进演示会话。
                val recorder = remember(finalizeSessionSeq, outfitId, isDemoFinalize) {
                    when {
                        isDemoFinalize ->
                            FinalizeWearRecorder(DemoWearRecordRepository(demoStore))
                        wearRecordRepository != null ->
                            FinalizeWearRecorder(wearRecordRepository)
                        else -> null
                    }
                }
                val slots = (finalizeState as? FinalizeUiState.Content)?.slots.orEmpty()
                key(outfitId, finalizeSessionSeq) {
                FinalizeScreen(
                    onBack = {
                        requestSystemBack()
                    },
                    initialState = finalizeState,
                    onReshuffle = {
                        navigator.navigate(WenwenRoute.Match)
                    },
                    onConfirmed = {
                        val ok = recorder?.confirm(slots) ?: false
                        if (ok) {
                            demoVersion++
                            if (!isDemoFinalize) {
                                logAnalytics(
                                    AnalyticsEventName.WEAR_CONFIRMED,
                                    mapOf(
                                        "source" to "finalize",
                                        "item_count" to slots.size,
                                    ),
                                )
                            }
                        }
                        ok
                    },
                    onConfirmationCorrected = {
                        val ok = recorder?.correct() ?: false
                        if (ok) demoVersion++
                        ok
                    },
                    modifier = Modifier.fillMaxSize(),
                    isDemo = isDemoFinalize,
                    photoFileFor = photoFileFor,
                    onMissingPhoto = {
                        navigator.navigate(WenwenRoute.Wardrobe)
                    },
                )
                }
            } else if (route == WenwenRoute.ReminderSettings) {
                ReminderSettingsScreen(
                    onBack = {
                        requestSystemBack()
                    },
                    initialState = settingsDetailState.copy(
                        notificationPermission = notificationPermission(),
                    ),
                    onStateChange = ::applySettingsDetail,
                    onOpenSystemNotificationSettings = ::openSystemNotificationSettings,
                )
            } else if (route == WenwenRoute.UpdateSettings) {
                UpdateSettingsScreen(
                    onBack = {
                        requestSystemBack()
                    },
                    initialState = settingsDetailState,
                    onStateChange = ::applySettingsDetail,
                    onCheckUpdate = ::checkUpdate,
                    onDownloadUpdate = ::downloadUpdate,
                    onCancelDownload = ::cancelDownload,
                    onInstallUpdate = {
                        val apk = updateApk
                        if (apk != null) {
                            UpdateInstaller.launchInstall(context, apk)
                        } else {
                            settingsDetailState = settingsDetailState.copy(
                                updatePhase = UpdatePhase.Failed("安装包不在，请重新下载"),
                            )
                        }
                    },
                    onOpenChangelog = {
                        navigator.navigate(WenwenRoute.UpdateChangelog)
                    },
                )
            } else if (route == WenwenRoute.UpdateChangelog) {
                // 日志二级页只读宿主状态（Issue #400）：返回回应用
                // 更新页，渠道/源/检查阶段/缓存标签由宿主持保留；
                // 进程恢复后数据由启动缓存回填，无缓存显示空占位。
                UpdateChangelogScreen(
                    onBack = {
                        requestSystemBack()
                    },
                    initialState = settingsDetailState,
                )
            } else if (route == WenwenRoute.AboutSettings) {
                AboutSettingsScreen(
                    onBack = {
                        requestSystemBack()
                    },
                    initialState = settingsDetailState,
                    onStateChange = ::applySettingsDetail,
                )
            } else if (route == WenwenRoute.BackupSettings) {
                BackupSettingsScreen(
                    onBack = {
                        requestSystemBack()
                    },
                    initialState = settingsDetailState,
                    onStateChange = ::applySettingsDetail,
                    onBackupNow = { startExport(fromPrivacy = false) },
                    onPickRestoreFile = {
                        restorePickerLauncher.launch(arrayOf("*/*"))
                    },
                    onCancelRestorePreview = {
                        backupService?.cancelPreview()
                        settingsDetailState = settingsDetailState.copy(
                            restorePreviewLabel = null,
                            restoreConflicts = emptyList(),
                            restoreMessage = null,
                        )
                    },
                    onRestoreMerge = { conflicts ->
                        applyRestore(overwrite = false, conflicts = conflicts)
                    },
                    onRestoreOverwrite = {
                        applyRestore(overwrite = true, conflicts = emptyList())
                    },
                    onCleanSnapshot = {
                        val service = backupService
                        if (service == null) {
                            false
                        } else {
                            service.cleanDailySnapshots()
                            refreshSettingsData()
                            true
                        }
                    },
                    onUndoRestore = ::undoRestore,
                    onRestoreRecycleItem = { id ->
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                backupService?.restoreDeletedItem(id)
                            }
                            refreshSettingsData()
                        }
                    },
                    onPurgeRecycleItem = { id ->
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                backupService?.purgeDeletedItem(id)
                            }
                            refreshSettingsData()
                        }
                    },
                )
            } else if (route == WenwenRoute.ThemeSettings) {
                ThemeSettingsScreen(
                    onBack = {
                        requestSystemBack()
                    },
                    initialState = settingsDetailState,
                    onStateChange = ::applySettingsDetail,
                )
            } else if (route == WenwenRoute.NotificationSettings) {
                NotificationSettingsScreen(
                    onBack = {
                        requestSystemBack()
                    },
                    initialState = settingsDetailState.copy(
                        notificationPermission = notificationPermission(),
                    ),
                    onStateChange = ::applySettingsDetail,
                    onOpenSystemNotificationSettings = ::openSystemNotificationSettings,
                )
            } else if (route == WenwenRoute.PrivacySettings) {
                PrivacySettingsScreen(
                    onBack = {
                        requestSystemBack()
                    },
                    initialState = settingsDetailState,
                    onStateChange = ::applySettingsDetail,
                    onExportData = { startExport(fromPrivacy = true) },
                    onClearAllData = {
                        val service = backupService
                        if (service == null) {
                            settingsDetailState = settingsDetailState.copy(
                                clearAllStep = ClearAllStep.IDLE,
                                clearAllMessage = "暂时无法清空，数据没有动。",
                            )
                        } else {
                            scope.launch {
                                val result = runCatching {
                                    withContext(Dispatchers.IO) {
                                        val partial = service.clearAllData()
                                        // 清空一并撤回试穿缓存同意与标记，不让缓存活过清空。
                                        tryOnSemiAuto.onClearAllData(
                                            System.currentTimeMillis(),
                                        )
                                        // 清空全部连带清体验日志并关开关。
                                        analyticsLogger?.clear()
                                        com.wenwen.wardrobe.data.analytics
                                            .AnalyticsPrefs
                                            .setEnabled(context, false)
                                        partial
                                    }
                                }
                                result.onSuccess { partialMessage ->
                                    ReminderScheduler.clearGate(context)
                                    likedIds = emptySet()
                                    RemovedOutfitPrefs.saveFavorites(context, emptySet())
                                    RemovedOutfitPrefs.saveLikes(context, emptySet())
                                                                settingsDetailState = settingsDetailState.copy(
                                        clearAllStep = if (partialMessage == null) {
                                            ClearAllStep.DONE
                                        } else {
                                            ClearAllStep.IDLE
                                        },
                                        clearAllMessage = partialMessage,
                                        recycleCount = 0,
                                        recycleItems = emptyList(),
                                        restorePreviewLabel = null,
                                        restoreConflicts = emptyList(),
                                        undoRestoreAvailable = false,
                                        lastBackupLabel = null,
                                        backupOverdueDot = false,
                                    )
                                    refreshSettingsData()
                                }.onFailure { error ->
                                    if (error is CancellationException) throw error
                                    settingsDetailState = settingsDetailState.copy(
                                        clearAllStep = ClearAllStep.IDLE,
                                        clearAllMessage = error.message
                                            ?: "清空没完成，数据保留，可重试。",
                                    )
                                }
                            }
                        }
                    },
                    onBackupFirst = {
                        navigator.navigate(WenwenRoute.BackupSettings)
                    },
                )
            } else if (route == WenwenRoute.TryOnSettings) {
                TryOnSettingsScreen(
                    onBack = {
                        requestSystemBack()
                    },
                    semiAuto = tryOnSemiAuto,
                )
            } else error("未接线路由：$route")
        }
    }
    }
    }
    }
    }
    // 试穿就绪提示（Issue #446 并入 #547）：走顶部浮层带
    // 「查看」动作，5 秒自动退场只留入口红点，不盖标题行。
    LaunchedEffect(tryOnReadyBanner) {
        val banner = tryOnReadyBanner ?: return@LaunchedEffect
        topNoticeController.show(
            "试穿图好了，点开看上身效果",
            actionLabel = "查看",
            onAction = {
                tryOnReadyBanner = null
                pendingTryOnOpen = ExternalOpenRouteRequest(
                    requestId = TryOnCompletionLogic.nextRequestId(
                        System.currentTimeMillis(),
                    ),
                    route = NotificationOpenRoute.TRYON,
                    tryOnRecordId = banner.first,
                    tryOnOutfitId = banner.second,
                )
            },
        )
    }
    // 升级弹窗盖在当前页之上（Issue #157）：标题版本号，
    // 正文升级详情；稍后同版本不再自动弹，立即更新走现有链路。
    updatePromptManifest?.let { manifest ->
        UpdateDialog(
            versionName = manifest.versionName,
            releaseNotes = manifest.releaseNotes,
            channelLabel = updateChannel.label,
            onUpdateNow = ::startUpdateFromPrompt,
            onLater = ::dismissUpdatePrompt,
        )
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

/** 真实模式进待确认页前必须刷新队列状态（终审 P1），演示模式不刷新。 */
internal fun shouldRefreshPendingQueue(route: WenwenRoute, intakeReal: Boolean): Boolean =
    route == WenwenRoute.PendingConfirm && intakeReal

/** 已拍一件转待确认一件：识别结果未接真服务前，两项必填留给用户核对，不虚构品类。 */
private fun CapturedShot.toPendingItem(): PendingItem {
    val percent = ((confidence ?: 0f) * 100).toInt()
    return PendingItem(
        id = id,
        name = label,
        aiLine = if (confidence == null) {
            "识别中，先核对三项"
        } else {
            "识别拿不准，请核对三项"
        },
        confidencePercent = percent,
        categoryLabel = "请选择品类",
        uncertainFields = setOf(
            PendingField.CATEGORY, PendingField.SEASON,
        ),
    )
}

/** Muse 标签包压缩包字节上限：解压累计上限 300MB 之上留余量，有界读防整包驻留失控。 */
private const val MUSE_PACKAGE_MAX_BYTES = 128L * 1024 * 1024
