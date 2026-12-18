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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.tooling.preview.Preview
import com.wenwen.wardrobe.ui.theme.AppearanceMode
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.model.WearSource
import com.wenwen.wardrobe.domain.repository.ItemRepository
import com.wenwen.wardrobe.domain.repository.OutfitRepository
import com.wenwen.wardrobe.domain.repository.WearRecordRepository
import com.wenwen.wardrobe.ui.detail.ItemDetailData
import com.wenwen.wardrobe.ui.detail.ItemDetailScreen
import com.wenwen.wardrobe.ui.detail.ItemDetailUiState
import com.wenwen.wardrobe.ui.size.SharedPrefsBodyInfoStore
import com.wenwen.wardrobe.ui.size.SizeAdviceScreen
import com.wenwen.wardrobe.ui.weekplan.WeekPlanScreen
import com.wenwen.wardrobe.ui.likes.LikesScreen
import com.wenwen.wardrobe.ui.favorites.FavoritesScreen
import com.wenwen.wardrobe.ui.stats.StatsScreen
import com.wenwen.wardrobe.ui.share.ShareScreen
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.ui.flowselector.ItemSelectorScreen
import com.wenwen.wardrobe.ui.flowselector.LockDrawerScreen
import com.wenwen.wardrobe.ui.flowselector.LockItem
import com.wenwen.wardrobe.ui.flowselector.LockUiState
import com.wenwen.wardrobe.ui.flowselector.SelectorFilter
import com.wenwen.wardrobe.ui.flowselector.SelectorItem
import com.wenwen.wardrobe.ui.flowselector.SelectorUiState
import com.wenwen.wardrobe.ui.match.MatchScreen
import com.wenwen.wardrobe.ui.match.MatchSlot
import com.wenwen.wardrobe.ui.match.demoMatchController
import com.wenwen.wardrobe.ui.match.demoMatchPool
import com.wenwen.wardrobe.ui.shuffle.ShuffleController
import com.wenwen.wardrobe.ui.shuffle.demoShuffleOutfits
import com.wenwen.wardrobe.ui.shuffle.ShuffleScreen
import com.wenwen.wardrobe.data.tryon.TryOnQueueStore
import com.wenwen.wardrobe.ui.tryon.TryOnManualQueueController
import com.wenwen.wardrobe.ui.tryon.TryOnScreen
import com.wenwen.wardrobe.ui.settings.SettingsScreen
import com.wenwen.wardrobe.data.backup.BackupConflictChoice
import com.wenwen.wardrobe.data.backup.BackupException
import com.wenwen.wardrobe.data.backup.BackupService
import com.wenwen.wardrobe.data.backup.BackupSettings
import com.wenwen.wardrobe.data.local.WardrobeDatabase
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
import com.wenwen.wardrobe.ui.settingsdetail.UpdatePhase
import com.wenwen.wardrobe.ui.settingsdetail.UpdateSettingsScreen
import com.wenwen.wardrobe.update.CachedUpdateNotes
import com.wenwen.wardrobe.update.UpdateChannel
import com.wenwen.wardrobe.update.UpdateClient
import com.wenwen.wardrobe.update.UpdateInstaller
import com.wenwen.wardrobe.update.UpdateManifest
import com.wenwen.wardrobe.update.UpdateNotes
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import kotlinx.coroutines.withContext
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
import com.wenwen.wardrobe.ui.flowedit.BodyInfo
import com.wenwen.wardrobe.ui.flowedit.EditableItem
import com.wenwen.wardrobe.ui.flowedit.FinalizeScreen
import com.wenwen.wardrobe.ui.flowedit.FinalizeUiState
import com.wenwen.wardrobe.ui.flowedit.FinalizeWearRecorder
import com.wenwen.wardrobe.ui.flowedit.DEMO_FAVORITE_OUTFIT_IDS
import com.wenwen.wardrobe.ui.flowedit.DEMO_LIKE_OUTFIT_IDS
import com.wenwen.wardrobe.ui.flowedit.InvalidOutfitScreen
import com.wenwen.wardrobe.ui.flowedit.InvalidUiState
import com.wenwen.wardrobe.ui.flowedit.demoOutfitSessionStore
import com.wenwen.wardrobe.ui.flowedit.flowLabel
import com.wenwen.wardrobe.ui.style.StyleScreen
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.wardrobe.WardrobeScreen

/**
 * 18 选择器的进入上下文，互斥：03 搭配换部位，或 22 失效换一件。
 * 提交按上下文分流回写，成功/取消都清理，不残留上一次上下文。
 */
private sealed interface SelectorContext {
    data class MatchEdit(val slot: MatchSlot) : SelectorContext
    data class InvalidOutfitReplace(
        val outfitId: String,
        val oldItemId: String,
        val targetLabel: String,
    ) : SelectorContext
}

/**
 * 导航宿主。三 Tab 和二级页进出、返回规则、底栏显隐都在这里接线。
 * 页面内容先占位，后续批次逐页替换，路由和底栏规则不变。
 */
@Composable
fun WenwenApp(
    appearance: AppearanceMode = AppearanceMode.System,
    onAppearanceChange: (AppearanceMode) -> Unit = {},
    /** 23-29 备份/恢复/清空共用同一数据库实例；为空时执行入口明示未接线。 */
    database: WardrobeDatabase? = null,
    /** 20/21 本地库仓储。生产由 MainActivity 同一数据库注入；为空时只走演示会话。 */
    itemRepository: ItemRepository? = null,
    outfitRepository: OutfitRepository? = null,
    wearRecordRepository: WearRecordRepository? = null,
    /** 起始路由，测试与预览用；生产默认今日页。 */
    initialEntry: WenwenNavEntry = WenwenNavEntry(WenwenRoute.Today),
) {
    val navigator = remember { WenwenNavigator(initialEntry) }
    var version by remember { mutableIntStateOf(0) }
    // 16 录入与 17 待确认共享同一队列（Issue #85）：汇总分流结果真实传入待确认页。
    // 生产导航不预置演示数据：录入页空队列进入，待确认直达为空队列，
    // 演示数据只用于 Preview、截图基准与测试。真实识别接线后由数据层替换。
    var pendingState by remember { mutableStateOf<PendingUiState>(PendingUiState.Empty) }
    // 03 搭配与 18 选择器共享同一会话（Issue #86）：控制器上提到宿主，
    // 进选择器再回来已选、锁定不重置。数据先演示并带演示标签，真数据接线后换池。
    val matchController = remember { demoMatchController() }
    var selectorContext by remember { mutableStateOf<SelectorContext?>(null) }
    // 22 失效搭配会话真源（Issue #126 线 B）：收藏、喜欢、周计划与 22
    // 共用同一 outfitId，换一件/AI 补回写后三处重新解析同一结果。
    // 演示会话带徽标、只在内存回写，不宣称已持久化；生产周计划仍为空，
    // 不造计划卡，有计划数据注入且搭配失效时同一入口进 22。
    val outfitStore = remember { demoOutfitSessionStore() }
    var invalidOutfitId by remember { mutableStateOf<String?>(null) }
    var invalidNotice by remember { mutableStateOf<String?>(null) }
    var weekSelectedDate by remember { mutableStateOf<java.time.LocalDate?>(null) }
    fun openInvalidOutfit(outfitId: String) {
        invalidOutfitId = outfitId
        invalidNotice = null
        navigator.navigate(WenwenRoute.InvalidOutfit)
        version++
    }
    // 05 洗牌与 19 锁定抽屉共享同一会话：牌组、锁定、喜欢不重置。
    val shuffleController = remember { ShuffleController(demoShuffleOutfits) }
    // 20 编辑与 21 定版宿主接线（Issue #126 线 A）：路由带单品或搭配 id，
    // 宿主按 id 解析数据。本地库有真实数据读本地库并回写本地库；
    // 本地库没有且是已知演示 id 读演示会话（带演示徽标，只改内存，
    // 不写生产本地库）；都不是就明示缺失或空状态，不造假成功。
    // 22 失效搭配由上面的 outfitStore 按 invalidOutfitId 解析（线 B）。
    val demoStore = remember { DemoSessionStore() }
    var demoVersion by remember { mutableIntStateOf(0) }
    @Suppress("UNUSED_EXPRESSION")
    demoVersion
    var roomItems by remember {
        mutableStateOf<List<WardrobeItem>?>(if (itemRepository == null) emptyList() else null)
    }
    var roomOutfits by remember {
        mutableStateOf<List<Outfit>?>(if (outfitRepository == null) emptyList() else null)
    }
    LaunchedEffect(itemRepository) {
        itemRepository?.observeItems()?.collect { roomItems = it }
    }
    LaunchedEffect(outfitRepository) {
        outfitRepository?.observeOutfits()?.collect { roomOutfits = it }
    }
    var bodyInfo by remember { mutableStateOf(BodyInfo()) }
    var editExternalMessage by remember { mutableStateOf<String?>(null) }
    var detailExternalMessage by remember { mutableStateOf<String?>(null) }
    var finalizeSessionSeq by remember { mutableIntStateOf(0) }
    var likedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    // 编辑会话来源与快照：删除后单品从本地库观察列表消失、演示会话也查不到，
    // 靠快照保留撤销删除入口，不被缺失态顶掉。
    val editDemoById = remember { mutableMapOf<String, Boolean>() }
    val editSnapshotById = remember { mutableMapOf<String, EditUiState.Content>() }
    val editWasDeletedById = remember { mutableMapOf<String, Boolean>() }
    val editMutex = remember { Mutex() }
    // 编辑回写任务登记：点完成/返回先等回写落定，失败留在编辑页可见可重试，
    // 不让失败提示落在已离开的页面。
    val editJobs = remember { mutableListOf<kotlinx.coroutines.Job>() }
    var editLeaving by remember { mutableStateOf(false) }
    // 23–29 设置二级共享同一状态真源（Issue #88 集成）：初值读现有偏好键，
    // 变更即时落盘；09 与七页共用，23/28 同一开关、27 外观即时生效。
    // 备份/恢复/导出/清空走 BackupService 真执行；database 为空（预览/测试）
    // 时 executionWired=false，页面明示未接线，不报成功。
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 身体信息（线 C BodyInfoStore 定版）：11 尺码页与 20 编辑页共用同一
    // body-info 偏好与同一宿主状态，任一页变更另一页即时看到并落盘。
    // 真实单品喜欢状态读本机偏好，重启后仍在。
    val bodyInfoStore = remember { SharedPrefsBodyInfoStore(context) }
    // 试穿手动队列（Issue #134）：请求记录存 App 私有目录，重启不丢。
    val tryOnManualQueue = remember {
        TryOnManualQueueController(
            store = TryOnQueueStore(context.filesDir),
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
    LaunchedEffect(bodyInfoStore, context) {
        bodyInfo = bodyInfoStore.load()
        likedIds = LikedPrefs.load(context)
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
                channelLabel = "${updateChannel.label} · 点按切换",
                changelogSummary = cachedNotes(updateChannel)?.let {
                    UpdateNotes.summary(it.releaseNotes)
                },
                reduceMotionManual = settingsPrefs.getBoolean("reduce-motion", false),
                reduceMotionSystem = Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f,
                ) == 0f,
                appearance = appearance,
                executionWired = database != null,
            ),
        )
    }
    // 从系统设置改完通知权限回来，ON_RESUME 刷新权限态，不显示旧值。
    val lifecycleOwner = context as? androidx.activity.ComponentActivity
    DisposableEffect(lifecycleOwner) {
        if (lifecycleOwner == null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                settingsDetailState = settingsDetailState.copy(
                    notificationPermission = notificationPermission(),
                )
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var updateManifest by remember { mutableStateOf<UpdateManifest?>(null) }
    var updateApk by remember { mutableStateOf<File?>(null) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    var checkJob by remember { mutableStateOf<Job?>(null) }
    // 请求代次：取消/重下/切渠道后，旧任务迟到回填一律丢弃（codex 评审 P1）。
    var checkGeneration by remember { mutableIntStateOf(0) }
    var downloadGeneration by remember { mutableIntStateOf(0) }
    val backupService = remember(database) {
        database?.let {
            BackupService(context, it, UpdateInstaller.currentVersion(context).first)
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
    fun openSystemNotificationSettings() {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
    fun checkUpdate() {
        val channel = updateChannel
        val generation = ++checkGeneration
        checkJob?.cancel()
        checkJob = scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    UpdateClient().fetchManifest(channel, Build.VERSION.SDK_INT)
                }
            }.onSuccess { manifest ->
                if (generation != checkGeneration || channel != updateChannel) return@onSuccess
                updateManifest = manifest
                updatePrefs.edit()
                    .putString(
                        "notes-${channel.id}",
                        CachedUpdateNotes.fromManifest(manifest).encode(),
                    )
                    .apply()
                val newer = manifest.isNewerThan(
                    UpdateInstaller.currentVersion(context).second,
                )
                if (newer) {
                    // 28 更新可用开关开且有权限且当天没发过才推送。
                    ReminderScheduler.notifyUpdateAvailable(context, manifest.versionName)
                }
                settingsDetailState = settingsDetailState.copy(
                    updatePhase = if (newer) {
                        UpdatePhase.Available(manifest.versionName, "刚刚")
                    } else {
                        UpdatePhase.UpToDate("刚刚")
                    },
                    changelogSummary = UpdateNotes.summary(manifest.releaseNotes),
                    changelogCachedLabel = "刚刚",
                )
            }.onFailure { error ->
                if (error is CancellationException) throw error
                if (generation != checkGeneration || channel != updateChannel) return@onFailure
                settingsDetailState = settingsDetailState.copy(
                    updatePhase = UpdatePhase.Failed(
                        error.message ?: "检查更新失败，可重试",
                    ),
                )
            }
        }
    }
    fun downloadUpdate() {
        val manifest = updateManifest
        if (manifest == null) {
            settingsDetailState = settingsDetailState.copy(
                updatePhase = UpdatePhase.Failed("请先检查更新"),
            )
            return
        }
        val generation = ++downloadGeneration
        downloadJob?.cancel()
        downloadJob = scope.launch {
            try {
                // 每代次独立文件，取消后重下不与旧任务同文件并发写。
                val destination = File(
                    File(context.cacheDir, "updates"),
                    "wenwen-wardrobe-v${manifest.versionName}-$generation.apk",
                )
                val apk = withContext(Dispatchers.IO) {
                    UpdateClient().downloadApk(manifest, destination) { downloaded, total ->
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
                            manifest.versionName,
                            error.message ?: "校验失败，旧版保留，可重试",
                        )
                    } else {
                        UpdatePhase.Failed(error.message ?: "下载更新失败，可重试")
                    },
                )
            }
        }
    }
    fun cancelDownload() {
        downloadGeneration++
        downloadJob?.cancel()
    }
    fun toggleUpdateChannel() {
        val phase = settingsDetailState.updatePhase
        if (phase is UpdatePhase.Checking || phase is UpdatePhase.Downloading ||
            phase is UpdatePhase.Verifying
        ) {
            return
        }
        val next = if (updateChannel == UpdateChannel.Stable) {
            UpdateChannel.Test
        } else {
            UpdateChannel.Stable
        }
        checkGeneration++
        downloadGeneration++
        checkJob?.cancel()
        downloadJob?.cancel()
        updateChannel = next
        updatePrefs.edit().putString("channel", next.id).apply()
        updateManifest = null
        updateApk = null
        settingsDetailState = settingsDetailState.copy(
            channelLabel = "${next.label} · 点按切换",
            updatePhase = UpdatePhase.NotChecked(),
            changelogSummary = cachedNotes(next)?.let { UpdateNotes.summary(it.releaseNotes) },
            changelogCachedLabel = null,
        )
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
                bodyInfoPresent = service.bodyInfoPresent(),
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
            bodyInfoPresent = applied.bodyHeightCm != null ||
                applied.bodyWeightKg != null,
        )
        if (mode != appearance) onAppearanceChange(mode)
        bodyInfo = bodyInfoStore.load()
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
            settingsDetailState = settingsDetailState.copy(
                restoreMessage = recoveryMessage,
            )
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
                backupPhase = BackupPhase.Failed("备份执行未接线，尚未备份。"),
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
        navigator.navigate(WenwenRoute.ItemDetail, itemId = itemId)
        version++
    }
    fun openEdit(data: ItemDetailData) {
        editExternalMessage = null
        navigator.navigate(WenwenRoute.EditItem, itemId = data.id)
        version++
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
                        } else {
                            itemRepository.upsertItem(
                                persisted.copy(
                                    name = data.name,
                                    status = data.status.toDomainStatus(),
                                    storageLocation = data.storageLocation
                                        .takeIf { it != "未标注" },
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
                detailExternalMessage = result.exceptionOrNull()?.let {
                    "记录穿着失败，可重试"
                }
            }
        } else {
            demoStore.applyDetail(data, deleted = false)
            demoVersion++
        }
    }
    fun applyEditChange(editable: EditableItem, nextBodyInfo: BodyInfo, deleted: Boolean) {
        bodyInfo = nextBodyInfo
        bodyInfoStore.save(nextBodyInfo)
        editSnapshotById[editable.id] = EditUiState.Content(editable, nextBodyInfo)
        // 已落库删除状态只在回写成功后更新，且在锁内读取：恢复失败保留
        // 恢复意图，快速删除后撤销也按前序任务落定后的状态决定恢复。
        val persistedItem = roomItems?.firstOrNull { it.id == editable.id }
        val persisted = persistedItem != null || editDemoById[editable.id] == false
        if (persisted && itemRepository != null) {
            editDemoById[editable.id] = false
            editJobs += scope.launch {
                editMutex.withLock {
                    val wasDeleted = editWasDeletedById[editable.id] == true
                    val result = runCatching {
                        withContext(Dispatchers.IO) {
                            when {
                                deleted -> itemRepository.deleteItem(editable.id)
                                wasDeleted -> {
                                    itemRepository.restoreItem(editable.id)
                                    val restored = itemRepository.getItem(editable.id)
                                        ?: error("恢复后单品不存在")
                                    itemRepository.upsertItem(
                                        restored.copy(
                                            name = editable.name,
                                            status = editable.status,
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
                                            status = editable.status,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                    if (result.isSuccess) {
                        editWasDeletedById[editable.id] = deleted
                    }
                    editExternalMessage = result.exceptionOrNull()?.let {
                        "保存到本机失败，已保留当前修改，可重试"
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
    // 读一次 version，让返回栈变化触发重组
    @Suppress("UNUSED_EXPRESSION")
    version
    val route = navigator.current

    BackHandler(enabled = navigator.canGoBack) {
        // 系统返回与页面返回同一清理口径：选择器取消不改搭配并回 22 提示，
        // 离开 22 清掉 outfitId，不残留上一次失效上下文。
        when {
            route == WenwenRoute.ItemSelector &&
                selectorContext is SelectorContext.InvalidOutfitReplace -> {
                invalidNotice = "还没选新的，原搭配保留不改"
                selectorContext = null
            }
            route == WenwenRoute.ItemSelector -> selectorContext = null
            route == WenwenRoute.InvalidOutfit -> {
                invalidOutfitId = null
                invalidNotice = null
            }
        }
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
            onOpenItem = ::openItem,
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
                    onNavigate = {
                        navigator.navigate(it)
                        version++
                    },
                    sharedReminder = settingsDetailState.dailyReminder,
                    onReminderChange = {
                        applySettingsDetail(settingsDetailState.copy(dailyReminder = it))
                    },
                    sharedReduceMotion = settingsDetailState.reduceMotionManual,
                    onReduceMotionChange = {
                        applySettingsDetail(
                            settingsDetailState.copy(reduceMotionManual = it),
                        )
                    },
                    reminderTimeLabel = (if (settingsDetailState.reminderHour < 12) "早上 " else "下午 ") +
                        "${settingsDetailState.reminderHour}:" +
                        "%02d".format(settingsDetailState.reminderMinute),
                    backupSummary = settingsDetailState.lastBackupLabel
                        ?.let { "上次备份 $it" },
                    storageSummary = settingsDetailState.storage
                        ?.totalLabel?.takeIf { it.isNotEmpty() },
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
                    onFinalize = { outfit ->
                        demoStore.rememberOutfit(outfit)
                        finalizeSessionSeq++
                        navigator.navigate(WenwenRoute.Finalize, outfitId = outfit.id)
                        version++
                    },
                    onOpenItem = ::openItem,
                    modifier = Modifier.fillMaxSize(),
                    manualQueue = tryOnManualQueue,
                )
            } else if (route == WenwenRoute.Wardrobe) {
                WardrobeScreen(
                    onNavigate = {
                        navigator.navigate(it)
                        version++
                    },
                    onOpenItem = ::openItem,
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
                    initialController = shuffleController,
                    onOpenLockDrawer = {
                        navigator.navigate(WenwenRoute.LockDrawer)
                        version++
                    },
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
                    initialController = matchController,
                    onOpenSelector = { slot ->
                        selectorContext = SelectorContext.MatchEdit(slot)
                        navigator.navigate(WenwenRoute.ItemSelector)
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
                val itemId = navigator.currentEntry.itemId
                val resolution = resolveItem(itemId, roomItems, demoStore)
                val detailState = when (resolution) {
                    ItemResolution.Loading -> ItemDetailUiState.Loading
                    ItemResolution.Missing -> ItemDetailUiState.Error(
                        "这件单品已经不在衣橱里了，返回上一页看看。",
                    )
                    is ItemResolution.Persisted -> ItemDetailUiState.Content(
                        resolution.item.toDetailData()
                            .copy(liked = resolution.item.id in likedIds),
                    )
                    is ItemResolution.Demo -> ItemDetailUiState.Content(
                        resolution.item.toDetailData(),
                    )
                }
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
                    initialState = detailState,
                    onEdit = ::openEdit,
                    onDataChanged = { applyDetailChange(it) },
                    onRecordWear = ::applyDetailRecordWear,
                    onDeleted = {
                        val data = (detailState as? ItemDetailUiState.Content)?.data
                        if (data != null) applyDetailChange(data, deleted = true)
                    },
                    isDemo = resolution is ItemResolution.Demo,
                    externalMessage = detailExternalMessage,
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
                    initialBodyInfo = bodyInfo,
                    onBodyInfoChange = { next ->
                        bodyInfo = next
                        bodyInfoStore.save(next)
                    },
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
                    onOpenInvalidOutfit = ::openInvalidOutfit,
                    modifier = Modifier.fillMaxSize(),
                    selectedDate = weekSelectedDate,
                    onSelectedDateChange = { weekSelectedDate = it },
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
                    invalidOutfitIds =
                        outfitStore.needsAdjustmentIds(DEMO_LIKE_OUTFIT_IDS),
                    onOpenInvalidOutfit = ::openInvalidOutfit,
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
                    invalidOutfitIds =
                        outfitStore.needsAdjustmentIds(DEMO_FAVORITE_OUTFIT_IDS),
                    onOpenInvalidOutfit = ::openInvalidOutfit,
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
                    onOpenItem = ::openItem,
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
            } else if (route == WenwenRoute.ItemSelector) {
                when (val selector = selectorContext) {
                    null -> {
                        // 缺上下文不造演示请求，空状态加安全返回
                        ItemSelectorScreen(
                            onBack = {
                                navigator.goBack()
                                version++
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    is SelectorContext.MatchEdit -> {
                        val slot = selector.slot
                        ItemSelectorScreen(
                            onBack = {
                                selectorContext = null
                                navigator.goBack()
                                version++
                            },
                            modifier = Modifier.fillMaxSize(),
                            initialState = SelectorUiState.Content(
                                demoMatchPool.map { item ->
                                    SelectorItem(
                                        id = item.id,
                                        name = item.name,
                                        slotLabel = item.slot.label,
                                        category = item.slot.category,
                                        categoryLabel = item.slot.label,
                                        season = Season.ALL_SEASON,
                                        seasonLabel = "四季",
                                        colorName = item.detail.substringBefore(" ·"),
                                        status = item.status,
                                    )
                                },
                            ),
                            targetSlotLabel = slot.label,
                            lockedItemIds = MatchSlot.entries
                                .filter { matchController.isLocked(it) }
                                .mapNotNull { matchController.itemOf(it)?.id }
                                .toSet(),
                            initialSelectedId = matchController.itemOf(slot)?.id,
                            targetLocked = matchController.isLocked(slot),
                            filters = listOf(
                                SelectorFilter("全部"),
                                SelectorFilter(slot.label, categoryLabel = slot.label),
                                SelectorFilter("四季", season = Season.ALL_SEASON),
                            ),
                            isDemo = true,
                            onSubmit = { result ->
                                // 锁定集合与进入时不一致说明会话已变，拒绝回写并让页面提示
                                val lockedNow = MatchSlot.entries
                                    .filter { matchController.isLocked(it) }
                                    .mapNotNull { matchController.itemOf(it)?.id }
                                    .toSet()
                                val item = demoMatchPool.firstOrNull {
                                    it.id == result.selectedId
                                }
                                val ok = result.lockedItemIds == lockedNow &&
                                    item != null &&
                                    matchController.replace(slot, item)
                                if (ok) {
                                    selectorContext = null
                                    navigator.goBack()
                                    version++
                                }
                                ok
                            },
                            onGoWardrobe = {
                                navigator.navigate(WenwenRoute.Wardrobe)
                                version++
                            },
                        )
                    }
                    is SelectorContext.InvalidOutfitReplace -> {
                        // 22 换一件：候选只列同品类可穿、未删除、不在搭配内；
                        // 提交由 outfitStore 校验回写，成功回原 22 显示已修复，
                        // 取消回 22 提示未改。失效件即使锁定也允许修复，
                        // 锁定集合由 store 同步换成新单品。
                        ItemSelectorScreen(
                            onBack = {
                                invalidNotice = "还没选新的，原搭配保留不改"
                                selectorContext = null
                                navigator.goBack()
                                version++
                            },
                            modifier = Modifier.fillMaxSize(),
                            initialState = SelectorUiState.Content(
                                outfitStore.candidatesFor(
                                    selector.outfitId, selector.oldItemId,
                                ).map { item ->
                                    SelectorItem(
                                        id = item.id,
                                        name = item.name,
                                        slotLabel = selector.targetLabel,
                                        category = item.category,
                                        categoryLabel = selector.targetLabel,
                                        season = Season.ALL_SEASON,
                                        seasonLabel = "四季",
                                        status = item.status,
                                    )
                                },
                            ),
                            targetSlotLabel = selector.targetLabel,
                            lockedItemIds = emptySet(),
                            initialSelectedId = null,
                            targetLocked = false,
                            filters = listOf(
                                SelectorFilter("全部"),
                                SelectorFilter(
                                    selector.targetLabel,
                                    categoryLabel = selector.targetLabel,
                                ),
                                SelectorFilter("四季", season = Season.ALL_SEASON),
                            ),
                            isDemo = true,
                            onSubmit = { result ->
                                val ok = outfitStore.replaceItem(
                                    selector.outfitId,
                                    selector.oldItemId,
                                    result.selectedId,
                                )
                                if (ok) {
                                    invalidNotice = null
                                    selectorContext = null
                                    navigator.goBack()
                                    version++
                                }
                                ok
                            },
                            onGoWardrobe = {
                                navigator.navigate(WenwenRoute.Wardrobe)
                                version++
                            },
                        )
                    }
                }
            } else if (route == WenwenRoute.LockDrawer) {
                val outfit = shuffleController.current
                val slotLabels = listOf("外套", "上衣", "下装", "鞋", "配饰")
                LockDrawerScreen(
                    onBack = {
                        navigator.goBack()
                        version++
                    },
                    modifier = Modifier.fillMaxSize(),
                    initialState = LockUiState.Content(
                        outfit.items.mapIndexed { index, item ->
                            LockItem(
                                id = "slot-$index",
                                name = item.name,
                                slotLabel = slotLabels.getOrElse(index) { "单品" },
                            )
                        },
                    ),
                    initialLockedIds = shuffleController.lockedSlots
                        .map { "slot-$it" }.toSet(),
                    outfitName = outfit.items.joinToString(" + ") { it.name },
                    canCombine = { ids ->
                        shuffleController.canCombineWith(
                            ids.mapNotNull { it.removePrefix("slot-").toIntOrNull() }.toSet(),
                        )
                    },
                    applyLocks = { ids ->
                        shuffleController.applyLockedSlotsAndContinue(
                            ids.mapNotNull { it.removePrefix("slot-").toIntOrNull() }.toSet(),
                        )
                    },
                    onApplied = {
                        navigator.goBack()
                        version++
                    },
                    initialLiked = shuffleController.currentLiked,
                    onLikeChange = { liked ->
                        if (liked != shuffleController.currentLiked) {
                            shuffleController.toggleSaveCurrent()
                        }
                    },
                    onUndoLike = {
                        // 撤销喜欢回原卡：关抽屉回洗牌当前卡
                        navigator.goBack()
                        version++
                    },
                    isDemo = true,
                )
            } else if (route == WenwenRoute.EditItem) {
                val itemId = navigator.currentEntry.itemId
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
                val resolvedState = when (resolution) {
                    ItemResolution.Loading -> EditUiState.Loading
                    ItemResolution.Missing -> null
                    is ItemResolution.Persisted -> EditUiState.Content(
                        resolution.item.toEditableItem(), bodyInfo,
                    )
                    is ItemResolution.Demo -> EditUiState.Content(
                        resolution.item.toEditableItem(), bodyInfo,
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
                                    navigator.goBack()
                                    version++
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
                val outfitId = navigator.currentEntry.outfitId
                val resolution = resolveOutfit(outfitId, roomOutfits, roomItems, demoStore)
                val finalizeState = when (resolution) {
                    OutfitResolution.Loading -> FinalizeUiState.Loading
                    OutfitResolution.Empty -> FinalizeUiState.Empty
                    is OutfitResolution.Incomplete -> FinalizeUiState.Error(resolution.message)
                    is OutfitResolution.Persisted -> FinalizeUiState.Content(
                        slots = persistedFinalizeSlots(resolution.items),
                        aiReason = (resolution.outfit.aiReason ?: "就穿这一套").take(30),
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
                        navigator.goBack()
                        version++
                    },
                    initialState = finalizeState,
                    onReshuffle = {
                        navigator.navigate(WenwenRoute.Match)
                        version++
                    },
                    onConfirmed = {
                        val ok = recorder?.confirm(slots) ?: false
                        if (ok) demoVersion++
                        ok
                    },
                    onConfirmationCorrected = {
                        val ok = recorder?.correct() ?: false
                        if (ok) demoVersion++
                        ok
                    },
                    modifier = Modifier.fillMaxSize(),
                    isDemo = isDemoFinalize,
                )
                }
            } else if (route == WenwenRoute.InvalidOutfit) {
                val outfitId = invalidOutfitId
                InvalidOutfitScreen(
                    onBack = {
                        invalidOutfitId = null
                        invalidNotice = null
                        navigator.goBack()
                        version++
                    },
                    initialState = outfitId?.let {
                        outfitStore.resolveState(it, invalidNotice)
                    } ?: InvalidUiState.OutfitMissing,
                    onReplaceItem = { item ->
                        val category = item.category
                        if (outfitId == null || category == null) {
                            // 查不到的单品没有品类，不猜目标部位，明确提示。
                            invalidNotice =
                                "这件单品已经查不到，先保留这套或撤销删除后再处理"
                            version++
                        } else {
                            selectorContext = SelectorContext.InvalidOutfitReplace(
                                outfitId = outfitId,
                                oldItemId = item.id,
                                targetLabel = category.flowLabel(),
                            )
                            invalidNotice = null
                            navigator.navigate(WenwenRoute.ItemSelector)
                            version++
                        }
                    },
                    onAiFill = {
                        val filled = outfitId?.let { outfitStore.aiFill(it) }
                        invalidNotice = if (filled == null) {
                            "AI 没找到相近的，已保留原搭配，可重试或自己换一件"
                        } else {
                            null
                        }
                        version++
                    },
                    onKeepWaiting = {
                        outfitId?.let { outfitStore.keepWaiting(it) }
                        version++
                    },
                    isDemo = true,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (route == WenwenRoute.ReminderSettings) {
                ReminderSettingsScreen(
                    onBack = {
                        navigator.goBack()
                        version++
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
                        navigator.goBack()
                        version++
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
                    onChannelChange = ::toggleUpdateChannel,
                )
            } else if (route == WenwenRoute.AboutSettings) {
                AboutSettingsScreen(
                    onBack = {
                        navigator.goBack()
                        version++
                    },
                    initialState = settingsDetailState,
                    onStateChange = ::applySettingsDetail,
                )
            } else if (route == WenwenRoute.BackupSettings) {
                BackupSettingsScreen(
                    onBack = {
                        navigator.goBack()
                        version++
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
                        navigator.goBack()
                        version++
                    },
                    initialState = settingsDetailState,
                    onStateChange = ::applySettingsDetail,
                )
            } else if (route == WenwenRoute.NotificationSettings) {
                NotificationSettingsScreen(
                    onBack = {
                        navigator.goBack()
                        version++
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
                        navigator.goBack()
                        version++
                    },
                    initialState = settingsDetailState,
                    onStateChange = ::applySettingsDetail,
                    onClearBodyInfo = {
                        val service = backupService
                        if (service == null) {
                            false
                        } else {
                            service.clearBodyInfo()
                            bodyInfo = bodyInfoStore.load()
                            true
                        }
                    },
                    onExportData = { startExport(fromPrivacy = true) },
                    onClearAllData = {
                        val service = backupService
                        if (service == null) {
                            settingsDetailState = settingsDetailState.copy(
                                clearAllStep = ClearAllStep.IDLE,
                                clearAllMessage = "清空执行未接线，数据没有动。",
                            )
                        } else {
                            scope.launch {
                                val result = runCatching {
                                    withContext(Dispatchers.IO) {
                                        service.clearAllData()
                                    }
                                }
                                result.onSuccess { partialMessage ->
                                    ReminderScheduler.clearGate(context)
                                    likedIds = emptySet()
                                    bodyInfo = bodyInfoStore.load()
                                    settingsDetailState = settingsDetailState.copy(
                                        clearAllStep = if (partialMessage == null) {
                                            ClearAllStep.DONE
                                        } else {
                                            ClearAllStep.IDLE
                                        },
                                        clearAllMessage = partialMessage,
                                        bodyInfoPresent = false,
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
                        version++
                    },
                )
            } else error("未接线路由：$route")
        }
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
