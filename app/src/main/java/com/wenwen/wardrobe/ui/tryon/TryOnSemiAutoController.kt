package com.wenwen.wardrobe.ui.tryon

import com.wenwen.wardrobe.data.analytics.AnalyticsEventName
import com.wenwen.wardrobe.data.analytics.TryOnTelemetrySink
import com.wenwen.wardrobe.data.tryon.TryOnCacheConsentRecord
import com.wenwen.wardrobe.data.tryon.TryOnCacheScope
import com.wenwen.wardrobe.data.tryon.TryOnCompletionLogic
import com.wenwen.wardrobe.data.tryon.TryOnConfigCodeClient
import com.wenwen.wardrobe.data.tryon.TryOnConfigImport
import com.wenwen.wardrobe.data.tryon.TryOnConsentRecord
import com.wenwen.wardrobe.data.tryon.TryOnMarkerState
import com.wenwen.wardrobe.data.tryon.TryOnPageState
import com.wenwen.wardrobe.data.tryon.TryOnPageStates
import com.wenwen.wardrobe.data.tryon.TryOnPhotoMarker
import com.wenwen.wardrobe.data.tryon.TryOnPhotoMarkerStore
import com.wenwen.wardrobe.data.tryon.TryOnPhotoMarkers
import com.wenwen.wardrobe.data.tryon.TryOnQueueStore
import com.wenwen.wardrobe.data.tryon.TryOnRemoteRecord
import com.wenwen.wardrobe.data.tryon.TryOnRemoteState
import com.wenwen.wardrobe.data.tryon.TryOnSemiAuto
import com.wenwen.wardrobe.data.tryon.TryOnSemiAutoClient
import com.wenwen.wardrobe.data.tryon.TryOnSemiAutoStore
import java.io.File

/**
 * 半自动队列业务动作（Issue #264/#265）：上传、轮询、下载导入、ack、取消、撤回。
 * 与手动队列同 id 对号：一条请求只走一条路，已上传不重复分享，
 * 已手动分享的 pending 不重复上传（靠远程记录是否存在判定）。
 * 调用方负责放后台线程。失败一律给日常话并保留手动退路。
 */
class TryOnSemiAutoController(
    private val store: TryOnSemiAutoStore,
    private val queueStore: TryOnQueueStore,
    /** 照片标记映射与缓存同意，与队列同私有目录，不进备份。 */
    private val markerStore: TryOnPhotoMarkerStore = TryOnPhotoMarkerStore(store.filesDir),
    private val client: TryOnSemiAutoClient = TryOnSemiAutoClient(
        config = { store.loadConfig() },
        deviceId = { store.deviceId() },
        deviceCredential = { store.deviceCredential() },
    ),
    /** 结果图真解码校验，宿主注入；默认只查文件头。 */
    private val imageValidator: (File) -> Boolean = {
        TryOnManualQueueController.isSupportedImageFile(it)
    },
    /**
     * 下载导入结果回写搭配 tryOnPhotoHash（Issue #309），宿主注入
     * 真实现，在本地标 done 与 ack 之前同步执行（本控制器约定
     * 后台线程调用）。回写失败不 ack，保留 result_ready 重试；
     * 未注入时明说已保存未挂上。
     */
    private val resultWriteback: (
        (outfitId: String, itemIds: List<String>, bytes: ByteArray) -> TryOnWritebackResult
    )? = null,
    /**
     * 全链路埋点出口（Issue #445）：默认不记录，宿主注入真实现；
     * 记录失败由实现层静默吞掉，永不阻塞生成与通知。
     */
    private val telemetry: TryOnTelemetrySink = TryOnTelemetrySink.NONE,
    /** 兑换码客户端（Issue #645 片 2 短码、片 3 扫码），单测注入假传输。 */
    private val configCodeClient: TryOnConfigCodeClient =
        TryOnConfigCodeClient(pendingStore = store),
) {
    /** 结果在试穿页实际可见时由页面调用（Issue #445）。 */
    fun recordVisible(record: TryOnRemoteRecord) {
        recordTelemetry(
            AnalyticsEventName.TRYON_VISIBLE, record,
            trigger = "poll", offPage = false,
        )
    }

    /** 埋点记录兜底吞异常，主路径不因埋点失败（Issue #445）。 */
    private fun recordTelemetry(
        name: AnalyticsEventName,
        record: TryOnRemoteRecord,
        resultCode: String = "ok",
        trigger: String? = null,
        photoCount: Int? = null,
        byteCount: Long? = null,
        cacheHit: Boolean? = null,
        queued: Boolean? = null,
        offPage: Boolean? = null,
        failureCode: String? = null,
    ) {
        runCatching {
            telemetry.record(
                name = name,
                recordId = record.id,
                attempt = record.attempt,
                resultCode = resultCode,
                trigger = trigger,
                photoCount = photoCount,
                byteCount = byteCount,
                cacheHit = cacheHit,
                queued = queued,
                offPage = offPage,
                failureCode = failureCode,
            )
        }
    }
    /** 上传、刷新、取消、撤回串行，避免网络返回覆盖取消终态。 */
    private val lock = Any()

    /** 轮询退避计数：整轮没变化或查失败累加，状态变化/手动刷新清零。 */
    private var pollStreak: Int = 0
    private var pollFloorMillis: Long = 0L

    /**
     * 照片快照代次：换/删人物照、单品照片变化、关缓存、撤回同意
     * 都递增。页面准备照片前取一代次，上传时在锁内复核；代次变了
     * 说明快照已过期，旧照片不上传、不重新登记标记。
     */
    private var photoEpoch: Long = 0L

    fun photoEpoch(): Long = synchronized(lock) { photoEpoch }

    /** 下一次自动轮询等待时长（退避后），页面定时器按这个等。 */
    fun nextPollDelayMillis(): Long = synchronized(lock) {
        maxOf(TryOnSemiAuto.pollDelayMillis(pollStreak), pollFloorMillis)
    }

    fun config(): TryOnSemiAuto.Config = store.loadConfig()
    fun saveConfig(config: TryOnSemiAuto.Config) = store.saveConfig(config)

    /** 已保存配置的过期状态（Issue #402）：7 天内提醒、到期暂停新建。 */
    fun configFreshness(nowMillis: Long): TryOnConfigImport.ConfigFreshness =
        TryOnConfigImport.freshness(config(), nowMillis)

    /**
     * 导入暂存配置（Issue #402）：先对暂存地址与令牌自动跑连通性
     * 三步，全绿才一次写入原子替换旧配置；任一步失败丢弃暂存，
     * 旧配置原样保留。导入不触碰同意记录与设备凭据。
     * 返回三步结果，界面据此展示步骤与失败分类。
     */
    fun importStagedConfig(
        staged: TryOnConfigImport.StagedConfig,
    ): TryOnConfigImport.HealthResult = synchronized(lock) {
        val health = client.healthCheck(staged.queueUrl, staged.token)
        if (health.allPassed) {
            store.saveConfig(staged.toConfig())
            // 导入真正成功才清幂等暂存（Issue #645）：连通性失败时
            // 保留同键，进程被杀后同码同键可在重试窗内再兑换。
            store.clearPendingConfigCodeRedeem()
        }
        health
    }

    /** 兑换码兑换结果：暂存待确认，或失败分类（旧配置原样保留）。 */
    sealed interface ConfigCodeRedeemOutcome {
        data class Staged(val staged: TryOnConfigImport.StagedConfig) :
            ConfigCodeRedeemOutcome

        data class Failed(val failure: TryOnConfigImport.Failure) :
            ConfigCodeRedeemOutcome
    }

    /**
     * 输入短码兑换（Issue #645 片 2）：向内置 rendezvous 地址兑换回
     * 签名配置原文，喂现有 [TryOnConfigImport.parse] 验签暂存，与
     * 文件导入共用确认弹窗、连通性三步与原子替换，不复制一份。
     * 兑换失败、验签失败都只回分类，旧配置与同意都不动；验签失败
     * 是终局，清幂等暂存；可重试兑换失败保留同键。
     */
    fun redeemShortCode(
        code: String,
        nowMillis: Long = System.currentTimeMillis(),
        trustedKeys: Map<String, String> = TryOnConfigImport.TRUSTED_PUBLIC_KEYS,
    ): ConfigCodeRedeemOutcome =
        redeemConfigCode(code, nowMillis, trustedKeys) {
            configCodeClient.redeemShortCode(it)
        }

    /**
     * 扫码长码兑换（Issue #645 片 3，kind=qr）：与短码同一兑换
     * 客户端、同一幂等口径（绑码哈希）、同一验签暂存管线。
     * 调用方先用 TryOnConfigQr.parsePayload 严格解析载荷，非法
     * 载荷不走到这里、不发请求。
     */
    fun redeemQrCode(
        code: String,
        nowMillis: Long = System.currentTimeMillis(),
        trustedKeys: Map<String, String> = TryOnConfigImport.TRUSTED_PUBLIC_KEYS,
    ): ConfigCodeRedeemOutcome =
        redeemConfigCode(code, nowMillis, trustedKeys) {
            configCodeClient.redeemQrCode(it)
        }

    private fun redeemConfigCode(
        code: String,
        nowMillis: Long,
        trustedKeys: Map<String, String>,
        redeem: (String) -> TryOnConfigCodeClient.RedeemResult,
    ): ConfigCodeRedeemOutcome = synchronized(lock) {
        when (val result = redeem(code)) {
            is TryOnConfigCodeClient.RedeemResult.Failed ->
                ConfigCodeRedeemOutcome.Failed(result.failure)
            is TryOnConfigCodeClient.RedeemResult.Ok ->
                when (
                    val parsed = TryOnConfigImport.parse(
                        result.configText.toByteArray(Charsets.UTF_8),
                        nowMillis,
                        trustedKeys,
                    )
                ) {
                    is TryOnConfigImport.ParseResult.Ok ->
                        ConfigCodeRedeemOutcome.Staged(parsed.staged)
                    is TryOnConfigImport.ParseResult.Failed -> {
                        store.clearPendingConfigCodeRedeem()
                        ConfigCodeRedeemOutcome.Failed(parsed.failure)
                    }
                }
        }
    }

    /** 对已保存配置重新测试连通性三步，只读，不改配置与同意。 */
    fun testConnection(): TryOnConfigImport.HealthResult {
        val current = config()
        if (!current.isConfigured) return TryOnConfigImport.mapHealth(null, "")
        return client.healthCheck(current.baseUrl, current.token)
    }
    fun consent(): TryOnConsentRecord = store.loadConsent()
    fun recordConsent(nowMillis: Long): TryOnConsentRecord = store.recordConsent(nowMillis)
    fun hasPersonPhoto(): Boolean = store.hasPersonPhoto()
    fun personPhotoFile(): File = store.personPhotoFile

    fun cacheConsent(): TryOnCacheConsentRecord = markerStore.loadCacheConsent()

    /** 本地标记映射（只读查看/测试），标记不进日志与界面文案。 */
    fun photoMarkers(): List<TryOnPhotoMarker> = markerStore.loadMarkers()

    /**
     * 保存/更换人物照。内容变了就是新版本：旧人物照标记立即本地撤销，
     * 服务端缓存删除确认不了的留待删队列，如实写进结果，不假装已删。
     * 同内容重复保存不撤销已有标记。
     */
    fun savePersonPhoto(
        jpegBytes: ByteArray,
        nowMillis: Long = System.currentTimeMillis(),
    ): Outcome = synchronized(lock) {
        val newHash = TryOnSemiAuto.sha256Hex(jpegBytes)
        val currentMarker = markerStore.activeMarkerFor(
            TryOnCacheScope.PERSON, TryOnPhotoMarkers.PERSON_SOURCE_KEY, newHash,
        )
        val hasStaleMarker = markerStore.loadMarkers().any {
            it.scope == TryOnCacheScope.PERSON &&
                it.sourceKey == TryOnPhotoMarkers.PERSON_SOURCE_KEY &&
                it.state != TryOnMarkerState.REVOKED && it.sha256 != newHash
        }
        val changed = hasStaleMarker && currentMarker == null
        photoEpoch++
        try {
            store.savePersonPhoto(jpegBytes)
        } catch (e: Exception) {
            // 保存失败旧照保留（Issue #437 终审 P1），如实报失败不崩。
            return@synchronized Outcome.Failed(
                "人物照没存上，原来的还在，再试一次。",
            )
        }
        if (!changed) {
            Outcome.Ok("人物照已存到本机。")
        } else {
            revokeMarkersLocked(nowMillis) { it.scope == TryOnCacheScope.PERSON }
            val confirmed = flushPendingDeletesLocked(nowMillis)
            Outcome.Ok(
                if (confirmed) {
                    "人物照已更换，服务里保存的旧人物照已删除。"
                } else {
                    "人物照已更换；服务里保存的旧人物照删除还没确认，" +
                        "下次打开试穿会自动重试删除。"
                },
            )
        }
    }

    /** 删除人物照：先撤销人物照标记，再删本机文件，服务端删除未确认如实说。 */
    fun deletePersonPhoto(
        nowMillis: Long = System.currentTimeMillis(),
    ): Outcome = synchronized(lock) {
        photoEpoch++
        revokeMarkersLocked(nowMillis) { it.scope == TryOnCacheScope.PERSON }
        val deleted = store.deletePersonPhoto()
        val confirmed = flushPendingDeletesLocked(nowMillis)
        when {
            !deleted -> Outcome.Failed("人物照没删掉，再试一次。保存已取消，不会再用。")
            confirmed -> Outcome.Ok("人物照已从本机删除，服务里保存的也已删除。")
            else -> Outcome.Ok(
                "人物照已从本机删除；服务里保存的删除还没确认，" +
                    "下次打开试穿会自动重试删除。",
            )
        }
    }

    /**
     * 开关照片缓存同意（人物照/单品分开，默认关）。
     * 打开只记同意，不预上传任何照片，首次试穿时才按需上传选中的那几张；
     * 关掉立即撤销该类全部标记并尝试删服务端缓存，未确认如实计数。
     */
    fun setCacheConsent(
        scope: TryOnCacheScope,
        enabled: Boolean,
        nowMillis: Long,
    ): Outcome = synchronized(lock) {
        val current = markerStore.loadCacheConsent()
        if (enabled) {
            if (!consent().isConsented) {
                return@synchronized Outcome.Failed(
                    "先同意上传照片，再打开保存${scope.label}。没同意之前照片不会上传，" +
                        "也可以继续手动发送。",
                )
            }
            val base = if (current.version == TryOnSemiAuto.CACHE_CONSENT_VERSION) {
                current
            } else {
                // 文案升版后旧同意不自动延续到新版，另一类也要重新同意。
                TryOnCacheConsentRecord(version = TryOnSemiAuto.CACHE_CONSENT_VERSION)
            }
            val next = when (scope) {
                TryOnCacheScope.PERSON ->
                    base.copy(personConsentedAtMillis = nowMillis)
                TryOnCacheScope.ITEM ->
                    base.copy(itemConsentedAtMillis = nowMillis)
            }
            markerStore.saveCacheConsent(next)
            Outcome.Ok(
                "保存${scope.label}已打开。不会现在上传，第一次试穿时只上传选中的" +
                    "${scope.label}，之后不用重复上传。随时可以关掉。",
            )
        } else {
            val next = when (scope) {
                TryOnCacheScope.PERSON ->
                    current.copy(personRevokedAtMillis = nowMillis)
                TryOnCacheScope.ITEM ->
                    current.copy(itemRevokedAtMillis = nowMillis)
            }
            markerStore.saveCacheConsent(next)
            photoEpoch++
            revokeMarkersLocked(nowMillis) { it.scope == scope }
            // 服务端同意一并撤回：先落盘待确认再发网络，失败保留
            // 待撤回记录下次刷新重试，不吞掉。
            revokeServerConsentLocked("marker_${scope.wireName}", nowMillis)
            val confirmed = flushPendingDeletesLocked(nowMillis)
            Outcome.Ok(
                if (confirmed) {
                    "保存${scope.label}已关掉，服务里保存的已删除。" +
                        "之后试穿每次都要上传照片，或改走手动发送。"
                } else {
                    "保存${scope.label}已关掉；服务里保存的删除还没确认，" +
                        "下次打开试穿会自动重试删除。"
                },
            )
        }
    }

    /**
     * 单品照片被换掉/删掉时撤销该单品全部标记（封面与角度图）。
     * 只做本地撤销不发网络，不拖慢删单品操作；服务端删除进待删队列，
     * 下次上传/刷新队列时重试。撤销后恢复单品也不复活旧标记，
     * 下次试穿重新上传建新标记。
     */
    fun onItemPhotosChanged(itemId: String, nowMillis: Long): Int =
        synchronized(lock) { revokeItemMarkersLocked(itemId, nowMillis) }

    fun onItemPhotosRemoved(itemId: String, nowMillis: Long): Int =
        synchronized(lock) { revokeItemMarkersLocked(itemId, nowMillis) }

    private fun revokeItemMarkersLocked(itemId: String, nowMillis: Long): Int {
        photoEpoch++
        return revokeMarkersLocked(nowMillis) {
            it.scope == TryOnCacheScope.ITEM &&
                it.sourceKey.startsWith("$itemId#")
        }
    }

    /** 清空全部数据时一并撤回缓存同意与全部标记，不让缓存活过清空。 */
    fun onClearAllData(nowMillis: Long): Outcome = synchronized(lock) {
        photoEpoch++
        val current = markerStore.loadCacheConsent()
        markerStore.saveCacheConsent(
            current.copy(
                personRevokedAtMillis = nowMillis,
                itemRevokedAtMillis = nowMillis,
            ),
        )
        revokeMarkersLocked(nowMillis) { true }
        val confirmed = flushPendingDeletesLocked(nowMillis)
        Outcome.Ok(
            if (confirmed) {
                "保存的试穿照片已删除。"
            } else {
                "保存的试穿照片删除还没确认，" +
                    "下次打开试穿会自动重试删除。"
            },
        )
    }

    /** 撤销符合条件的活标记，返回新撤销条数。已撤销的不重复处理。 */
    private fun revokeMarkersLocked(
        nowMillis: Long,
        predicate: (TryOnPhotoMarker) -> Boolean,
    ): Int {
        val markers = markerStore.loadMarkers()
        var count = 0
        val next = markers.map { marker ->
            if (marker.state != TryOnMarkerState.REVOKED && predicate(marker)) {
                count++
                marker.copy(
                    state = TryOnMarkerState.REVOKED,
                    deletePending = true,
                    updatedAtMillis = nowMillis,
                )
            } else {
                marker
            }
        }
        if (count > 0) markerStore.saveMarkers(next)
        return count
    }

    /**
     * 撤回服务端同意：先把待撤回 scope 与时间落盘，再发网络。
     * 未配置、网络失败、服务端回非成功（含清理未确认的 503）
     * 都保留待撤回记录，下次刷新或恢复配置后重试；只有服务端
     * 确认成功才清。返回是否已确认。
     */
    private fun revokeServerConsentLocked(scope: String?, nowMillis: Long): Boolean {
        store.markPendingConsentRevoke(scope, nowMillis)
        return flushPendingConsentRevokesLocked()
            .let { store.pendingConsentRevokes()[scope] == null }
    }

    /**
     * 重试全部待确认的服务端同意撤回，全部确认返回 true。
     * 本地已经重新同意的 scope，旧待撤回已被新同意取代，直接
     * 作废不发送，避免迟到的旧撤回撤掉新同意。
     */
    private fun flushPendingConsentRevokesLocked(): Boolean {
        val pending = store.pendingConsentRevokes()
        if (pending.isEmpty()) return true
        val cache = markerStore.loadCacheConsent()
        for ((scope, revokedAt) in pending) {
            val superseded = when (scope) {
                null -> consent().isConsented && cache.anyConsented
                "queue" -> consent().isConsented
                "marker_person" -> cache.isConsented(TryOnCacheScope.PERSON)
                "marker_item" -> cache.isConsented(TryOnCacheScope.ITEM)
                else -> false
            }
            if (superseded) store.clearPendingConsentRevoke(scope, revokedAt)
        }
        val remaining = store.pendingConsentRevokes()
        if (remaining.isEmpty()) return true
        if (!config().isConfigured) return false
        for ((scope, revokedAt) in remaining) {
            val response = try {
                client.revokeConsent(scope)
            } catch (e: Exception) {
                continue
            }
            if (response.isSuccess) {
                store.clearPendingConsentRevoke(scope, revokedAt)
            }
        }
        return store.pendingConsentRevokes().isEmpty()
    }

    /**
     * 重试待删标记的服务端删除，逐个撤销（Worker 接口
     * POST /v1/markers/:markerId/revoke）。未配置或没待删时不发请求；
     * 全部确认返回 true，还有没确认的返回 false 并保留待删记录。
     * 404 表示服务端已无此标记，按已删除确认；deletionPending 表示
     * 还有在途请求引用，保留待删下次再试，不假装已删。
     */
    private fun flushPendingDeletesLocked(nowMillis: Long): Boolean {
        val pending = markerStore.pendingDeletes()
        if (pending.isEmpty()) return true
        if (!config().isConfigured) return false
        val confirmedIds = mutableSetOf<String>()
        for (marker in pending) {
            val response = try {
                client.revokeMarker(marker.marker)
            } catch (e: Exception) {
                continue
            }
            val deletionPending = response.body.contains(
                Regex("\"deletionPending\"\\s*:\\s*true"),
            )
            if (response.status == 404 ||
                (response.isSuccess && !deletionPending)
            ) {
                confirmedIds += marker.marker
            }
        }
        if (confirmedIds.isNotEmpty()) {
            markerStore.saveMarkers(
                markerStore.loadMarkers().map { marker ->
                    if (marker.marker in confirmedIds) {
                        marker.copy(deletePending = false, updatedAtMillis = nowMillis)
                    } else {
                        marker
                    }
                },
            )
        }
        return confirmedIds.size == pending.size
    }

    fun records(): List<TryOnRemoteRecord> = store.loadRecords()

    /** 未查看的已完成结果 id（Issue #438 红点）。 */
    fun unseenDoneIds(): Set<String> = store.loadUnseenDoneIds()

    /** 已看到上身图，清除红点（Issue #438）。 */
    fun markDoneSeen(requestId: String) = store.markDoneSeen(requestId)

    /** 未查看结果的首次发现时刻，0 为旧格式未知（Issue #628）。 */
    fun unseenDoneAtMillis(): Map<String, Long> =
        store.loadUnseenDoneAtMillis()

    /** 已展示过就绪横幅的请求 id（Issue #628 落盘去重）。 */
    fun bannerShownDoneIds(): Set<String> = store.loadBannerShownDoneIds()

    /** 记一笔横幅已展示；true 为首次，false 为此前已展示。 */
    fun markBannerShownDone(requestId: String): Boolean =
        store.markBannerShownDone(requestId)

    /**
     * 心动搭配/搭配详情打开上身图后清未查看标记（Issue
     * #628）：只清身份与结果哈希都对上的记录，返回实际
     * 清掉的 id 供宿主同步红点状态。调用方放后台线程。
     */
    fun markDoneSeenForViewedOutfit(
        outfitId: String,
        viewedPhotoHash: String?,
    ): List<String> {
        val manualById = queueStore.load().associateBy { it.id }
        val cleared = TryOnCompletionLogic.unseenIdsToClearOnView(
            records = store.loadRecords(),
            unseenIds = store.loadUnseenDoneIds(),
            outfitId = outfitId,
            viewedPhotoHash = viewedPhotoHash,
            outfitIdForRecord = { outfitIdOf(it, manualById) },
        )
        cleared.forEach { store.markDoneSeen(it) }
        return cleared
    }

    /** 已弹过完成通知的请求 id（Issue #446 去重，与红点分开记账）。 */
    fun notifiedDoneIds(): Set<String> = store.loadNotifiedDoneIds()

    /** 记一笔完成通知已弹；true 为首次，false 为此前已弹过。 */
    fun markDoneNotified(requestId: String): Boolean =
        store.markDoneNotified(requestId)

    /** 服务端限流下限（Retry-After），完成 watcher 不查得比它更密。 */
    fun pollFloorMillis(): Long = synchronized(lock) { pollFloorMillis }

    /**
     * 取走并清空限流下限（Issue #446）：watcher 已经按下限等过
     * 一轮，旧下限不残留到后续轮次，恢复后回约 5 秒监听。
     */
    fun consumePollFloorMillis(): Long = synchronized(lock) {
        val floor = pollFloorMillis
        pollFloorMillis = 0L
        floor
    }

    /**
     * 结果图是否已落本机可打开（Issue #446）：手动队列同 id 记录
     * 已 done 且结果文件在。未落库不弹完成通知，深链不落空页。
     */
    fun hasLocalResult(requestId: String): Boolean {
        val request = queueStore.load().firstOrNull { it.id == requestId }
            ?: return false
        val relativePath = request.resultPath ?: return false
        return File(queueStore.resultsDir.parentFile, relativePath).isFile
    }

    /** 记录属于哪套搭配（完成通知深链用），对不上返回空不猜。 */
    fun outfitIdForRecord(record: TryOnRemoteRecord): String? =
        outfitIdOf(record, queueStore.load().associateBy { it.id })

    /** 发送中取消意图落盘（Issue #438）：离页/杀进程后刷新执行。 */
    fun markCancelIntent(outfitId: String, nowMillis: Long, sendSeq: Long = 0L) =
        store.markCancelIntent(outfitId, nowMillis, sendSeq)

    /** 新发送或取消已执行后清除意图，不误杀新单（Issue #438）。 */
    fun clearCancelIntent(outfitId: String, nowMillis: Long) =
        store.clearCancelIntent(outfitId, nowMillis)
    fun recordFor(id: String): TryOnRemoteRecord? = store.recordFor(id)
    fun activeRecords(): List<TryOnRemoteRecord> =
        store.loadRecords().filter { TryOnPageStates.isBlocking(it) }

    /**
     * 记录属于哪套搭配：新记录自带 outfitId，旧记录回退手动队列
     * 同 id 记录对号（Issue #420 片 1）。两边都对不上返回空，
     * 不猜归属，这类旧单不参与同套幂等拦截。
     */
    private fun outfitIdOf(
        record: TryOnRemoteRecord,
        manualById: Map<String, TryOnRequest>,
    ): String? = record.outfitId ?: manualById[record.id]?.outfitId

    private fun recordsForOutfitLocked(outfitId: String): List<TryOnRemoteRecord> {
        val manualById = queueStore.load().associateBy { it.id }
        return store.loadRecords().filter { outfitIdOf(it, manualById) == outfitId }
    }

    /**
     * 本套搭配的活动请求（排队、生成中、结果取回中，或取消删除、
     * ack 未确认）。有活动单时再点只展示该单状态，不建新单；
     * 这是请求级幂等，按钮禁用只是视觉层（Issue #420 片 1，
     * 真机连发两单靠服务端哈希兜底的教训）。
     */
    fun activeRecordForOutfit(outfitId: String): TryOnRemoteRecord? =
        synchronized(lock) {
            recordsForOutfitLocked(outfitId)
                .filter { TryOnPageStates.isBlocking(it) }
                .maxByOrNull { it.updatedAtMillis }
        }

    /**
     * 本套搭配的页面状态契约（Issue #420 片 1），片 2 按 phase
     * 排主按钮与状态行。最新记录取活动单优先，其次最近终态；
     * 旧结果有无看手动队列已完成记录，重新生成期间保留展示。
     */
    fun pageStateForOutfit(outfitId: String, nowMillis: Long): TryOnPageState =
        synchronized(lock) {
            val records = recordsForOutfitLocked(outfitId)
            val latest = records.filter { TryOnPageStates.isBlocking(it) }
                .maxByOrNull { it.updatedAtMillis }
                ?: records.maxByOrNull { it.updatedAtMillis }
            val hasPreviousResult = queueStore.load().any {
                it.outfitId == outfitId && it.status == TryOnRequestStatus.DONE
            } || records.any { it.state == TryOnRemoteState.DONE }
            TryOnPageStates.derive(
                freshness = configFreshness(nowMillis),
                isConsented = consent().isConsented,
                hasPersonPhoto = hasPersonPhoto(),
                latestRecord = latest,
                hasPreviousResult = hasPreviousResult,
                nowMillis = nowMillis,
            )
        }

    sealed interface Outcome {
        /** 诊断原文，可能带请求编号；主界面不原样渲染（Issue #438）。 */
        val message: String
        val record: TryOnRemoteRecord?

        data class Ok(
            override val message: String,
            override val record: TryOnRemoteRecord? = null,
        ) : Outcome

        data class Failed(
            override val message: String,
            override val record: TryOnRemoteRecord? = null,
        ) : Outcome
    }

    /**
     * 上传一条已本地落盘的请求。调用前须已同意且已配置；
     * 未同意、未配置、无真实单品照都在这里诚实拦下，不发网络请求。
     */
    /**
     * [itemSourceKeys] 与 [itemJpegs] 一一对应的本地来源槽位
     * （itemId#cover / itemId#detail），只存本地映射不上网；
     * 不传时按内容哈希作槽位，换图撤销靠显式钩子与人物照路径。
     */
    fun upload(
        request: TryOnRequest,
        personJpeg: ByteArray?,
        itemJpegs: List<ByteArray>,
        nowMillis: Long,
        itemSourceKeys: List<String> = emptyList(),
        expectedPhotoEpoch: Long? = null,
        itemLabels: List<String> = emptyList(),
        clearCancelIntentBeforeSeq: Long? = null,
    ): Outcome = synchronized(lock) {
        // 新发送清旧取消意图在控制器锁内做（Issue #438）：与
        // refreshAll 互斥，刷新读到旧意图也取消不了新单；本次
        // 发送中取消的意图时刻在点击之后，不会被清掉。
        if (clearCancelIntentBeforeSeq != null &&
            request.outfitId != null
        ) {
            store.clearCancelIntentIfBeforeSeq(
                request.outfitId,
                clearCancelIntentBeforeSeq,
                nowMillis,
            )
        }
        uploadLocked(
            request, personJpeg, itemJpegs, nowMillis, itemSourceKeys,
            expectedPhotoEpoch, itemLabels,
        )
    }

    private fun uploadLocked(
        request: TryOnRequest,
        personJpeg: ByteArray?,
        itemJpegs: List<ByteArray>,
        nowMillis: Long,
        itemSourceKeys: List<String>,
        expectedPhotoEpoch: Long?,
        itemLabels: List<String> = emptyList(),
    ): Outcome {
        // 同套幂等（Issue #420 片 1）：本套已有别的活动请求时，
        // 这次点击只展示该单状态，不建新单、不发照片。放在配置与
        // 同意门禁之前，因为已建单不被配置过期阻断，重复点击
        // 看到该单状态才是对的。连点竞态下页面可能已建了重复的
        // 手动记录，把它如实标失败合并掉，不留假排队单。
        val blocking = recordsForOutfitLocked(request.outfitId)
            .filter { it.id != request.id && TryOnPageStates.isBlocking(it) }
            .maxByOrNull { it.updatedAtMillis }
        if (blocking != null) {
            markManualFailed(request.id, "同一套已有排队请求，重复单已合并")
            return Outcome.Ok(
                "这套已经在队列里了，请求 ${blocking.id}：${blocking.state.label}，" +
                    "没有重复发送。",
                blocking,
            )
        }
        // 快照复核：准备照片期间换图/删图/撤回过，旧快照作废，
        // 不上传、不重新登记标记，请用户按当前照片重新发送。
        if (expectedPhotoEpoch != null && expectedPhotoEpoch != photoEpoch) {
            return Outcome.Failed(
                "照片刚刚换过或删过，这次准备的旧照片没有发出去。" +
                    "按现在的照片重新发送，或改走手动转发",
            )
        }
        if (personJpeg != null && store.hasPersonPhoto()) {
            val currentHash = TryOnSemiAuto.sha256Hex(store.personPhotoFile.readBytes())
            if (currentHash != TryOnSemiAuto.sha256Hex(personJpeg)) {
                return Outcome.Failed(
                    "人物照刚刚换过，这次准备的旧人物照没有发出去。" +
                        "按现在的人物照重新发送，或改走手动转发",
                )
            }
        }
        if (!consent().isConsented) {
            return Outcome.Failed("还没同意上传照片，照片没有发出去。可以改走手动转发")
        }
        if (!config().isConfigured) {
            return Outcome.Failed(
                "试穿队列还没配置好，照片没有发出去。到试穿设置里导入配置文件或手动填写，" +
                    "也可以改走手动转发",
            )
        }
        // 导入配置到期只暂停新建上传（Issue #402）：已建单的轮询、
        // 取消、ack 不走这里，不被过期阻断；同意与设备凭据不级联。
        if (configFreshness(nowMillis) ==
            TryOnConfigImport.ConfigFreshness.EXPIRED
        ) {
            return Outcome.Failed(
                "试穿配置已过期，照片没有发出去。请到试穿设置里导入新配置文件，" +
                    "或用手动转发",
            )
        }
        val existing = store.recordFor(request.id)
        if (existing != null && existing.state != TryOnRemoteState.LOCAL_PENDING) {
            return Outcome.Ok(
                "请求 ${request.id} 已经在队列里，${existing.state.label}，没有重复发送。",
                existing,
            )
        }
        if (personJpeg == null) {
            return Outcome.Failed("先选一张人物照，再发给 Marley 生成")
        }
        // label 契约（Issue #436）：传了就必须与单品照一一对应且非空，
        // 对不上在本地诚实失败、零请求，不许错位标注发出去；
        // 人物照恰好一张由类型（单值）加 validateUpload 双重把关。
        val keptItems = itemJpegs.take(TryOnSemiAuto.MAX_PHOTOS - 1)
        if (itemLabels.isNotEmpty() &&
            (itemLabels.size != itemJpegs.size ||
                itemLabels.any { it.isBlank() })
        ) {
            return Outcome.Failed(
                "这套衣服的照片说明对不上，照片没有发出去。重新发送一次，" +
                    "或改走手动转发",
            )
        }
        // 没传单品 label 的旧调用保持旧 note 口径（单品名清单），
        // 不因人物照单 label 把单品说明挤掉。
        val photos = listOf(
            TryOnSemiAuto.UploadPhoto(
                "person", personJpeg,
                label = if (itemLabels.isEmpty()) "" else "人物照",
            ),
        ) + keptItems.mapIndexed { index, bytes ->
            TryOnSemiAuto.UploadPhoto(
                "item", bytes,
                label = itemLabels.getOrNull(index)?.trim().orEmpty(),
            )
        }
        TryOnSemiAuto.validateUpload(photos)?.let { return Outcome.Failed(it) }
        // 升级前待发送记录的旧指纹不含 label：同照片同顺序重试时
        // 必须沿用旧 note 口径发，否则服务端指纹含 note 会判
        // id_conflict（响应丢失已入队那单）。新指纹与旧指纹都
        // 对不上才是真换了内容。
        val legacyHash = TryOnSemiAuto.uploadContentHash(
            photos, includeLabel = false,
        )
        val legacyRetry = existing?.contentHash == legacyHash &&
            existing.contentHash != TryOnSemiAuto.uploadContentHash(photos)
        val sendPhotos = if (legacyRetry) {
            photos.map { it.copy(label = "") }
        } else {
            photos
        }
        val contentHash = if (legacyRetry) legacyHash
            else TryOnSemiAuto.uploadContentHash(sendPhotos)
        if (existing?.contentHash != null &&
            existing.contentHash != contentHash &&
            existing.contentHash != legacyHash
        ) {
            return Outcome.Failed(
                "这条请求之前发过但结果还没确认，照片已经换了，不能用同一条请求重发。" +
                    "先刷新看状态，或取消这条再重新建一条",
                existing,
            )
        }
        // 先落本地远程记录再上传，上传中断、App 被杀都不丢请求。
        // 新单带搭配归属与尝试号（Issue #420 片 1）：失败重试、
        // 重新生成都是新尝试号，旧记录保留；同 id 待发送重试
        // 沿用原尝试号，不算新尝试。
        val attempt = existing?.attempt ?: (
            (recordsForOutfitLocked(request.outfitId)
                .maxOfOrNull { it.attempt } ?: 0) + 1
            )
        val local = (existing ?: TryOnRemoteRecord(request.id)).copy(
            state = TryOnRemoteState.LOCAL_PENDING,
            updatedAtMillis = nowMillis,
            contentHash = contentHash,
            outfitId = request.outfitId,
            attempt = attempt,
        )
        store.upsertRecord(local)
        // 埋点（Issue #445）：点击到达控制器、重试新 attempt、
        // 上传开始（本地记录已落盘、网络未发）都是真实信号。
        recordTelemetry(
            AnalyticsEventName.TRYON_CLICK, local, trigger = "click",
            photoCount = sendPhotos.size,
            byteCount = sendPhotos.sumOf { it.bytes.size.toLong() },
        )
        if (existing != null || attempt > 1) {
            recordTelemetry(
                AnalyticsEventName.TRYON_RETRY, local, trigger = "retry",
            )
        }
        // 待删的旧缓存与待确认的同意撤回先重试；没确认不挡新请求，
        // 记录保留下次再试。注意：刚撤回又重新同意时，旧待撤回
        // 若在此刻才送达服务端会撤掉新同意，所以只重试 scope
        // 仍处于本地撤回状态的记录（见 flush 时的本地状态核对）。
        flushPendingDeletesLocked(nowMillis)
        flushPendingConsentRevokesLocked()
        // 服务端同意登记（queue v1，只发设备标识不发照片）：本地已同意
        // 才走到这里。登记失败不单独挡单，建请求时服务端门槛会如实
        // 拒绝（不支持服务端同意的旧存储则照常受理）。
        val queueGrant = try {
            client.grantConsent(listOf("queue"), TryOnSemiAuto.CONSENT_VERSION)
        } catch (e: Exception) {
            null
        }
        if (queueGrant != null && !queueGrant.isSuccess &&
            queueGrant.status in listOf(401, 403, 409)
        ) {
            return Outcome.Failed(
                TryOnSemiAuto.friendlyError(queueGrant.status, queueGrant.errorCode),
                local,
            )
        }
        val cacheConsent = markerStore.loadCacheConsent()
        val useCache = cacheConsent.anyConsented
        val resolved = if (useCache) {
            when (val result = resolveCacheEntriesLocked(
                photos = sendPhotos,
                itemSourceKeys = itemSourceKeys,
                cacheConsent = cacheConsent,
                nowMillis = nowMillis,
            )) {
                is CacheResolution.Failed -> {
                    recordTelemetry(
                        AnalyticsEventName.TRYON_CACHE, local,
                        resultCode = "failed", trigger = "cache",
                        photoCount = sendPhotos.size,
                        failureCode = "network",
                    )
                    return Outcome.Failed(result.message, local)
                }
                is CacheResolution.Ok -> result
            }
        } else {
            null
        }
        if (resolved != null) {
            // 缓存查找落定才记，命中未命中都明示（Issue #445）。
            recordTelemetry(
                AnalyticsEventName.TRYON_CACHE, local, trigger = "cache",
                photoCount = sendPhotos.size,
                cacheHit = resolved.hitCount > 0,
            )
        }
        // 实际上传开始：授权与缓存解析都已落定、建请求发出前
        // （Issue #445），提前失败不留假开始事件。
        recordTelemetry(
            AnalyticsEventName.TRYON_UPLOAD_STARTED, local,
            trigger = "click", photoCount = sendPhotos.size,
            byteCount = sendPhotos.sumOf { it.bytes.size.toLong() },
        )
        val response = try {
            if (resolved != null) {
                client.createRequestWithEntries(
                    request.id, request.outfitId, request.itemNames,
                    resolved.entries, resolved.inlinePhotos,
                    request.omittedSlotLabels,
                )
            } else {
                client.createRequest(
                    request.id, request.outfitId, request.itemNames,
                    sendPhotos, request.omittedSlotLabels,
                )
            }
        } catch (e: Exception) {
            recordTelemetry(
                AnalyticsEventName.TRYON_UPLOAD_DONE, local,
                resultCode = "network", trigger = "click",
                failureCode = "network",
            )
            // 响应丢失时服务端可能已接收，不说成确定没发出去。
            return Outcome.Failed(
                "发送结果还没确认，照片可能已经在队列排队。先点刷新试穿队列看状态，" +
                    "确认没排上再重试，不要同时手动转发同一套，避免 Marley 收到两份",
                local,
            )
        }
        if (!response.isSuccess) {
            // 服务端终态（如已取消墓碑）如实收敛，不复活。
            val remote = response.remoteState
            val next = if (remote != null && remote.isTerminal) {
                local.copy(state = remote, updatedAtMillis = nowMillis)
                    .also { store.upsertRecord(it) }
            } else {
                local
            }
            recordTelemetry(
                AnalyticsEventName.TRYON_UPLOAD_DONE, local,
                resultCode = if (response.status == 429) {
                    "rate_limited"
                } else {
                    "failed"
                },
                trigger = "click", failureCode = "server",
            )
            return Outcome.Failed(
                if (response.status >= 500) {
                    "发送结果还没确认，照片可能已经在队列排队。先点刷新试穿队列看状态，" +
                        "确认没排上再重试，不要同时手动转发同一套，避免 Marley 收到两份"
                } else {
                    TryOnSemiAuto.friendlyError(response.status, response.errorCode)
                },
                next,
            )
        }
        val state = response.remoteState ?: TryOnRemoteState.QUEUED
        val next = local.copy(
            state = TryOnSemiAuto.converge(local.state, state),
            updatedAtMillis = nowMillis,
            // 入队时间以服务端受理成功为准（Issue #420 片 1）；
            // 同 id 待发送重试成功时重新起算，不把本地卡住的
            // 时间算进已等待。已入队单的重复确认不刷新它。
            enqueuedAtMillis = if (
                local.enqueuedAtMillis <= 0L ||
                existing?.state == TryOnRemoteState.LOCAL_PENDING
            ) {
                nowMillis
            } else {
                local.enqueuedAtMillis
            },
        )
        store.upsertRecord(next)
        val cacheNote = when {
            resolved == null -> ""
            resolved.uploadedCount == 0 && resolved.inlinePhotos.isEmpty() &&
                resolved.hitCount > 0 ->
                "这次照片都命中缓存，只发了标记清单，没有重复上传照片。"
            resolved.hitCount > 0 || resolved.uploadedCount > 0 ->
                "命中缓存 ${resolved.hitCount} 张只发了标记，" +
                    "补传进缓存 ${resolved.uploadedCount} 张" +
                    if (resolved.inlinePhotos.isNotEmpty()) {
                        "，另有 ${resolved.inlinePhotos.size} 张直接上传。"
                    } else {
                        "。"
                    }
            else -> ""
        }
        recordTelemetry(
            AnalyticsEventName.TRYON_UPLOAD_DONE, next, trigger = "click",
            photoCount = sendPhotos.size,
            byteCount = sendPhotos.sumOf { it.bytes.size.toLong() },
            cacheHit = resolved?.let { it.hitCount > 0 },
        )
        recordTelemetry(
            AnalyticsEventName.TRYON_ENQUEUED, next, trigger = "click",
            queued = true,
            cacheHit = resolved?.let { it.hitCount > 0 },
        )
        return Outcome.Ok(
            "已发到试穿队列，请求 ${request.id}：${next.state.label}。$cacheNote",
            next,
        )
    }

    private sealed interface CacheResolution {
        data class Ok(
            val entries: List<TryOnSemiAuto.PhotoEntry>,
            val inlinePhotos: List<TryOnSemiAuto.UploadPhoto>,
            val hitCount: Int = 0,
            val uploadedCount: Int = 0,
        ) : CacheResolution

        data class Failed(val message: String) : CacheResolution
    }

    /**
     * 标记缓存增量协议：同意了缓存的那类照片先发标记清单核对，
     * 服务端回缺失（含过期）才补传那几张，命中就只发标记建请求。
     * 没同意缓存的那类仍内联上传。核对或补传失败不静默改回整包上传，
     * 如实失败并退手动/关缓存重试，避免保留口径被悄悄改变。
     */
    /** 补传确认的标记落本地：状态已缓存，到期以服务端 expiresAt 为准封顶 7 天。 */
    private fun saveStoredMarkersLocked(expiryByMarker: Map<String, Long>, nowMillis: Long) {
        markerStore.saveMarkers(
            markerStore.loadMarkers().map { marker ->
                val expiry = expiryByMarker[marker.marker]
                if (expiry != null && marker.state != TryOnMarkerState.REVOKED) {
                    marker.copy(
                        state = TryOnMarkerState.CACHED,
                        expiresAtMillis = expiry,
                        updatedAtMillis = nowMillis,
                    )
                } else {
                    marker
                }
            },
        )
    }

    private fun resolveCacheEntriesLocked(
        photos: List<TryOnSemiAuto.UploadPhoto>,
        itemSourceKeys: List<String>,
        cacheConsent: TryOnCacheConsentRecord,
        nowMillis: Long,
    ): CacheResolution {
        val scopes = photos.map {
            if (it.role == "person") TryOnCacheScope.PERSON else TryOnCacheScope.ITEM
        }
        val sourceKeys = photos.mapIndexed { index, photo ->
            when {
                photo.role == "person" -> TryOnPhotoMarkers.PERSON_SOURCE_KEY
                else -> itemSourceKeys.getOrNull(index - 1)
                    ?: "item-content#${photo.sha256}"
            }
        }
        // 同槽位内容变了就是新版本：旧标记撤销，新标记随机生成。
        var markers = markerStore.loadMarkers()
        val chosen = arrayOfNulls<TryOnPhotoMarker>(photos.size)
        photos.forEachIndexed { index, photo ->
            if (!cacheConsent.isConsented(scopes[index])) return@forEachIndexed
            val existing = markers.firstOrNull {
                it.scope == scopes[index] && it.sourceKey == sourceKeys[index] &&
                    it.state != TryOnMarkerState.REVOKED
            }
            chosen[index] = when {
                existing != null && existing.sha256 == photo.sha256 -> existing
                else -> {
                    if (existing != null) {
                        markers = markers.map {
                            if (it.marker == existing.marker) {
                                it.copy(
                                    state = TryOnMarkerState.REVOKED,
                                    deletePending = true,
                                    updatedAtMillis = nowMillis,
                                )
                            } else {
                                it
                            }
                        }
                    }
                    TryOnPhotoMarker(
                        marker = TryOnPhotoMarkers.newMarker(),
                        scope = scopes[index],
                        sourceKey = sourceKeys[index],
                        sha256 = photo.sha256,
                        createdAtMillis = nowMillis,
                        updatedAtMillis = nowMillis,
                    ).also { markers = markers + it }
                }
            }
        }
        markerStore.saveMarkers(markers)
        val cachedMarkers = chosen.filterNotNull()
        if (cachedMarkers.isEmpty()) {
            return CacheResolution.Ok(
                entries = photos.mapIndexed { index, photo ->
                    TryOnSemiAuto.PhotoEntry.Inline(
                        "photo$index", photo.role, photo.sha256, photo.label,
                    )
                },
                inlinePhotos = photos,
            )
        }
        // 服务端标记同意登记（marker_person/marker_item v2，与 queue
        // v1 分次）：本地已同意的那类才登记，登记不上不发照片、
        // 不静默改回整包上传。
        val grantScopes = cachedMarkers.map { "marker_${it.scope.wireName}" }
            .distinct()
        val granted = try {
            client.grantConsent(grantScopes, TryOnSemiAuto.CACHE_CONSENT_VERSION)
        } catch (e: Exception) {
            return CacheResolution.Failed(
                "没连上队列服务登记照片缓存同意，照片还没发出去。可以联网后重试，" +
                    "也可以改走手动转发",
            )
        }
        if (!granted.isSuccess) {
            return CacheResolution.Failed(
                "队列服务没收下照片缓存同意（${granted.status}），照片还没发出去。" +
                    "可以稍后重试，到试穿设置里关掉照片缓存后每次上传，" +
                    "也可以改走手动转发",
            )
        }
        // 增量清单：只发标记核对，服务端回 hits/missing（含过期）。
        val check = try {
            client.checkMarkers(cachedMarkers)
        } catch (e: Exception) {
            return CacheResolution.Failed(
                "没连上队列服务核对照片缓存，照片还没发出去。可以联网后重试，" +
                    "也可以改走手动转发",
            )
        }
        if (!check.isSuccess) {
            return CacheResolution.Failed(
                "队列服务没收下照片缓存清单（${check.status}），照片还没发出去。" +
                    "可以稍后重试，到试穿设置里关掉照片缓存后每次上传，" +
                    "也可以改走手动转发",
            )
        }
        val sentIds = cachedMarkers.map { it.marker }.toSet()
        val parsed = TryOnSemiAuto.parseCacheCheck(check.body, sentIds)
            ?: return CacheResolution.Failed(
                "队列服务回的照片缓存清单对不上，照片还没发出去。" +
                    "可以稍后重试，到试穿设置里关掉照片缓存后每次上传，" +
                    "也可以改走手动转发",
            )
        val (hits, missing) = parsed
        val photoByMarker = cachedMarkers.associateWith { marker ->
            photos[chosen.indexOf(marker)]
        }
        val toUpload = cachedMarkers.filter { marker ->
            marker.marker in missing ||
                (marker.state == TryOnMarkerState.CACHED &&
                    marker.expiresAtMillis <= nowMillis)
        }
        // 缺失的逐张补传建标记（Worker 一次一张），服务端回 expiresAt。
        // 已存好的先落本地，中途失败下次核对命中不重复传。
        val storedExpiry = mutableMapOf<String, Long>()
        for (marker in toUpload) {
            val uploaded = try {
                client.uploadMarker(marker, photoByMarker.getValue(marker))
            } catch (e: Exception) {
                return CacheResolution.Failed(
                    "照片缓存补传没连上队列服务，这次请求还没发出去。" +
                        "可以联网后重试，也可以改走手动转发",
                )
            }
            if (!uploaded.isSuccess ||
                TryOnSemiAuto.jsonStringField(uploaded.body, "markerId") != marker.marker
            ) {
                if (storedExpiry.isNotEmpty()) {
                    saveStoredMarkersLocked(storedExpiry, nowMillis)
                }
                return CacheResolution.Failed(
                    "照片缓存还没存好，这次请求还没发出去。可以稍后重试，" +
                        "到试穿设置里关掉照片缓存后每次上传，也可以改走手动转发",
                )
            }
            val serverExpiry = TryOnSemiAuto.parseIsoMillis(uploaded.body, "expiresAt")
            storedExpiry[marker.marker] = minOf(
                nowMillis + TryOnSemiAuto.CACHE_TTL_MILLIS,
                serverExpiry?.takeIf { it > nowMillis }
                    ?: (nowMillis + TryOnSemiAuto.CACHE_TTL_MILLIS),
            )
        }
        if (storedExpiry.isNotEmpty()) {
            saveStoredMarkersLocked(storedExpiry, nowMillis)
        }
        // 只有服务端明确命中的才记为已缓存；补传成功的走 storedExpiry。
        val hitIds = hits - storedExpiry.keys
        if (hitIds.isNotEmpty()) {
            markers = markerStore.loadMarkers().map { marker ->
                if (marker.marker in hitIds &&
                    marker.state != TryOnMarkerState.REVOKED
                ) {
                    marker.copy(
                        state = TryOnMarkerState.CACHED,
                        expiresAtMillis = if (marker.expiresAtMillis > nowMillis) {
                            marker.expiresAtMillis
                        } else {
                            nowMillis + TryOnSemiAuto.CACHE_TTL_MILLIS
                        },
                        updatedAtMillis = nowMillis,
                    )
                } else {
                    marker
                }
            }
            markerStore.saveMarkers(markers)
        }
        val inlinePhotos = mutableListOf<TryOnSemiAuto.UploadPhoto>()
        val entries = photos.mapIndexed { index, photo ->
            val marker = chosen[index]
            if (marker != null) {
                TryOnSemiAuto.PhotoEntry.Cached(
                    marker.marker, photo.role, photo.sha256, photo.label,
                )
            } else {
                val field = "photo${inlinePhotos.size}"
                inlinePhotos += photo
                TryOnSemiAuto.PhotoEntry.Inline(
                    field, photo.role, photo.sha256, photo.label,
                )
            }
        }
        TryOnSemiAuto.validateEntries(entries)?.let {
            return CacheResolution.Failed(it)
        }
        return CacheResolution.Ok(
            entries, inlinePhotos,
            hitCount = hits.size, uploadedCount = storedExpiry.size,
        )
    }

    /**
     * 轮询一条请求：查状态、收敛、result_ready 时下载校验导入并 ack，
     * ackPending 时补发 ack。无待处理时调用方不调本方法，零请求。
     */
    fun refresh(
        requestId: String,
        nowMillis: Long,
        manual: Boolean = false,
    ): Outcome = synchronized(lock) {
        if (manual) {
            pollStreak = 0
            pollFloorMillis = 0L
        }
        val before = store.recordFor(requestId)?.state
        val outcome = refreshLocked(requestId, nowMillis)
        val after = store.recordFor(requestId)?.state
        when {
            outcome is Outcome.Failed -> pollStreak++
            after != before -> {
                pollStreak = 0
                pollFloorMillis = 0L
            }
            else -> pollStreak++
        }
        outcome
    }

    private fun refreshLocked(requestId: String, nowMillis: Long): Outcome {
        val local = store.recordFor(requestId)
            ?: return Outcome.Failed("这条请求不在半自动队列里")
        if (!config().isConfigured) {
            return Outcome.Failed("试穿队列还没配置好，没法刷新状态。可以改走手动导入", local)
        }
        // 待确认取消优先于补 ack：撤回后不再确认下载，只重试删除。
        if (local.cancelUnconfirmed) {
            return cancelLocked(requestId, nowMillis)
        }
        if (local.ackPending) {
            return ackPending(local, nowMillis)
        }
        if (local.state.isTerminal) {
            return Outcome.Ok("请求 $requestId：${local.state.label}。", local)
        }
        val response = try {
            client.fetchStatus(requestId)
        } catch (e: Exception) {
            return Outcome.Failed("没连上队列服务，状态还没刷新，稍后再试", local)
        }
        if (!response.isSuccess) {
            if (response.status == 404) {
                // 服务端没有这条请求：退回待发送，重新上传入口才走得通。
                val next = local.copy(
                    state = TryOnRemoteState.LOCAL_PENDING,
                    updatedAtMillis = nowMillis,
                )
                store.upsertRecord(next)
                return Outcome.Failed(
                    "队列里找不到这条请求，可能还没排上。" +
                        "可以重新上传，或改走手动转发",
                    next,
                )
            }
            if (response.status == 410) {
                val next = local.copy(
                    state = TryOnRemoteState.EXPIRED, updatedAtMillis = nowMillis,
                )
                store.upsertRecord(next)
                markManualFailed(requestId, "等太久已过期")
                return Outcome.Ok("请求 $requestId：${next.state.label}。", next)
            }
            if (response.status == 429) {
                response.retryAfterSeconds?.let { seconds ->
                    pollFloorMillis = maxOf(
                        pollFloorMillis,
                        (seconds * 1000L).coerceAtMost(
                            TryOnSemiAuto.POLL_MAX_INTERVAL_MILLIS,
                        ),
                    )
                }
            }
            return Outcome.Failed(
                when (response.status) {
                    401, 403 -> "队列令牌不对或已失效，状态还没刷新成功。" +
                        "到试穿设置里检查令牌，请求还在队列里"
                    429 -> "查得太密了，稍等一会儿再刷新"
                    else -> "状态还没确认，稍后再刷新看请求还在不在队列里"
                },
                local,
            )
        }
        val remote = response.remoteState
            ?: return Outcome.Failed("队列返回的状态看不懂，稍后再刷新", local)
        val converged = TryOnSemiAuto.converge(local.state, remote)
        var next = local.copy(
            state = converged,
            failureReason = TryOnSemiAuto.jsonStringField(response.body, "failReason")
                ?: local.failureReason,
            updatedAtMillis = nowMillis,
            // 旧记录没有入队时间：首次刷新到活动态时用上次更新
            // 时间回填一次，之后不再动，已等待不从零重算。
            enqueuedAtMillis = if (
                local.enqueuedAtMillis <= 0L && converged.isActive
            ) {
                local.updatedAtMillis.takeIf { it > 0L } ?: nowMillis
            } else {
                local.enqueuedAtMillis
            },
        )
        store.upsertRecord(next)
        when (converged) {
            TryOnRemoteState.RESULT_READY -> return downloadAndImport(next, nowMillis)
            TryOnRemoteState.FAILED -> markManualFailed(
                requestId, next.failureReason ?: "这次没生成成功",
            )
            TryOnRemoteState.CANCELLED, TryOnRemoteState.EXPIRED ->
                markManualFailed(requestId, converged.label)
            else -> Unit
        }
        return Outcome.Ok("请求 $requestId：${next.state.label}。", next)
    }

    /**
     * 刷新全部待处理请求，合并轮询，一条一条查但共用一个定时器。
     * 顺带重试待删缓存标记；手动刷新清退避，自动轮询按退避计数拉长间隔。
     */
    fun refreshAll(
        nowMillis: Long,
        manual: Boolean = false,
        /**
         * 完成 watcher 的 5 秒轮询不计入页内退避（Issue #446）：
         * 不然离页查几轮，回页内轮询间隔被顶到几分钟。
         * 限流下限照常记录，watcher 自己遵守。
         */
        trackPollBackoff: Boolean = true,
    ): List<Outcome> =
        synchronized(lock) {
            if (manual) {
                pollStreak = 0
                pollFloorMillis = 0L
            }
            flushPendingDeletesLocked(nowMillis)
            flushPendingConsentRevokesLocked()
            // 发送中取消意图（Issue #438）：离页后落盘的单在刷新时
            // 执行墓碑取消，意图执行完即清；还没落盘的意图保留到过期。
            val cancelIntents = store.loadCancelIntents(nowMillis)
            if (cancelIntents.isNotEmpty()) {
                activeRecords()
                    .filter { it.outfitId in cancelIntents }
                    .forEach { record ->
                        // 执行前复核意图仍在（Issue #438）。
                        if (record.outfitId !in
                            store.loadCancelIntents(nowMillis)
                        ) {
                            return@forEach
                        }
                        val outcome = cancelLocked(record.id, nowMillis)
                        if (outcome !is Outcome.Failed) {
                            store.clearCancelIntent(
                                record.outfitId.orEmpty(), nowMillis,
                            )
                        }
                    }
            }
            val records = activeRecords()
            val before = records.associate { it.id to it.state }
            // 整轮在锁内跑完再统一更新退避：延迟只随轮次变化，
            // 不随记录条数与顺序变化。
            val outcomes = records.map { refreshLocked(it.id, nowMillis) }
            // 完成发现记未读（Issue #438）：只在非完成转完成时记，
            // 已查看清除后不因重复刷新复活；试穿页自动切上身后清除，
            // 离开页面时搭配页入口亮红点。发现时刻随记落盘
            // （Issue #628 横幅 72 小时新鲜窗口），不用记录
            // updatedAt，后者会被 ack 等后续写刷新冒充新完成。
            records.forEach { record ->
                if (before[record.id] != TryOnRemoteState.DONE &&
                    store.recordFor(record.id)?.state == TryOnRemoteState.DONE
                ) {
                    store.markDoneUnseen(record.id, nowMillis)
                }
            }
            val changed = records.any {
                store.recordFor(it.id)?.state != before[it.id]
            }
            val failed = outcomes.any { it is Outcome.Failed }
            if (trackPollBackoff) {
                when {
                    changed && !failed -> {
                        pollStreak = 0
                        pollFloorMillis = 0L
                    }
                    records.isNotEmpty() -> pollStreak++
                }
            }
            outcomes
        }

    private fun downloadAndImport(record: TryOnRemoteRecord, nowMillis: Long): Outcome {
        val response = try {
            client.downloadResult(record.id)
        } catch (e: Exception) {
            return Outcome.Failed("试穿图好了，但没连上队列取回来，稍后再刷新", record)
        }
        if (!response.isSuccess) {
            return Outcome.Failed(
                TryOnSemiAuto.friendlyError(response.status, response.errorCode), record,
            )
        }
        TryOnSemiAuto.validateResult(response.bytes, response.sha256Header)?.let {
            // 校验失败不 ack，队列不删唯一结果，请求保持 result_ready 可重试。
            return Outcome.Failed(it, record)
        }
        val ext = TryOnSemiAuto.extensionFor(TryOnSemiAuto.detectImageType(response.bytes))
        val relativePath = "${TryOnQueueStore.RESULTS_DIR}/${record.id}-result.$ext"
        return try {
            queueStore.resultsDir.mkdirs()
            val target = File(queueStore.resultsDir, "${record.id}-result.$ext")
            val tmp = File(queueStore.resultsDir, "${record.id}-result.$ext.tmp")
            tmp.writeBytes(response.bytes)
            if (!imageValidator(tmp)) {
                tmp.delete()
                return Outcome.Failed(
                    "取回的结果图读不出图片内容，还没导入，可以再刷新一次或改走手动导入",
                    record,
                )
            }
            if (!tmp.renameTo(target)) {
                target.delete()
                check(tmp.renameTo(target)) { "结果图保存失败" }
            }
            // 回写搭配 tryOnPhotoHash 在标 done 与 ack 之前
            // （Issue #309）：回写失败不 ack、不标 done，请求保持
            // result_ready，下次刷新重新下载重试；已保存未挂上
            // 则照常 ack 并在提示里明说，不让远端一直留着结果。
            val manualRequest = queueStore.load()
                .firstOrNull { it.id == record.id }
            val writeback = when {
                manualRequest == null -> TryOnWritebackResult.SavedNotLinked(
                    "试穿图已保存，但找不到对应搭配，没挂到搭配上。",
                )
                resultWriteback == null -> TryOnWritebackResult.SavedNotLinked(
                    "试穿图已保存，但还没挂到搭配上。",
                )
                else -> resultWriteback.invoke(
                    manualRequest.outfitId,
                    manualRequest.itemIds,
                    response.bytes,
                )
            }
            if (writeback is TryOnWritebackResult.Failed) {
                return Outcome.Failed(
                    writeback.message + "可以再刷新一次重试。",
                    record,
                )
            }
            val writebackNote = when (writeback) {
                is TryOnWritebackResult.Linked -> "已挂到这套搭配上。"
                is TryOnWritebackResult.SavedNotLinked -> writeback.message
                is TryOnWritebackResult.Failed -> ""
            }
            // 本地落盘成功才 ack；ack 失败记 ackPending，下次补发不重复导入。
            markManualDone(record.id, relativePath)
            val sha = TryOnSemiAuto.sha256Hex(response.bytes)
            val imported = record.copy(
                state = TryOnRemoteState.DONE,
                ackPending = true,
                resultSha256 = sha,
                updatedAtMillis = nowMillis,
            )
            store.upsertRecord(imported)
            recordTelemetry(
                AnalyticsEventName.TRYON_DOWNLOAD_DONE, imported,
                trigger = "poll", byteCount = response.bytes.size.toLong(),
            )
            ackPending(imported, nowMillis, writebackNote)
        } catch (e: Exception) {
            Outcome.Failed("结果图保存失败，还没导入，可以再刷新一次或改走手动导入", record)
        }
    }

    private fun ackPending(
        record: TryOnRemoteRecord,
        nowMillis: Long,
        writebackNote: String = "",
    ): Outcome {
        val response = try {
            client.ack(record.id)
        } catch (e: Exception) {
            null
        }
        return if (response != null && response.isSuccess) {
            val next = record.copy(
                state = TryOnRemoteState.DONE, ackPending = false,
                updatedAtMillis = nowMillis,
            )
            store.upsertRecord(next)
            recordTelemetry(
                AnalyticsEventName.TRYON_ACK, next, trigger = "poll",
            )
            Outcome.Ok(
                "试穿图已取回，请求 ${record.id} 已完成。$writebackNote",
                next,
            )
        } else {
            recordTelemetry(
                AnalyticsEventName.TRYON_ACK, record,
                resultCode = "failed", trigger = "poll",
                failureCode = "network",
            )
            // 结果已在本机，ack 没确认如实说，下次刷新补发。
            Outcome.Ok(
                "试穿图已取回并保存，队列那边还没确认，下次刷新会自动补确认。" +
                    writebackNote,
                record,
            )
        }
    }

    /** 取消排队请求。通知失败本地如实提示删除未确认，不假装已删。 */
    fun cancel(requestId: String, nowMillis: Long): Outcome =
        synchronized(lock) { cancelLocked(requestId, nowMillis) }

    private fun cancelLocked(requestId: String, nowMillis: Long): Outcome {
        val local = store.recordFor(requestId)
            ?: return Outcome.Failed("这条请求不在半自动队列里")
        if (local.state == TryOnRemoteState.DONE && !local.ackPending) {
            return Outcome.Failed("请求 $requestId 已经完成，没法取消", local)
        }
        if (local.state.isTerminal && !local.cancelUnconfirmed && !local.ackPending) {
            return Outcome.Ok("请求 $requestId：${local.state.label}。", local)
        }
        if (local.state == TryOnRemoteState.LOCAL_PENDING && !local.cancelUnconfirmed) {
            // 还没上传成功也可能已被服务端接收，仍调取消留墓碑；未配置时只本地取消并明示。
            if (!config().isConfigured) {
                val next = local.copy(
                    state = TryOnRemoteState.CANCELLED, cancelUnconfirmed = true,
                    updatedAtMillis = nowMillis,
                )
                store.upsertRecord(next)
                markManualFailed(requestId, "已取消")
                recordTelemetry(
                    AnalyticsEventName.TRYON_CLEANUP, next,
                    resultCode = "failed", trigger = "cleanup",
                    failureCode = "unknown",
                )
                return Outcome.Ok(
                    "请求 $requestId 已在本机取消。队列还没配置，照片删除还没确认。",
                    next,
                )
            }
        }
        val response = try {
            client.cancel(requestId)
        } catch (e: Exception) {
            null
        }
        return if (response != null && response.isSuccess) {
            val next = local.copy(
                state = TryOnRemoteState.CANCELLED, cancelUnconfirmed = false,
                ackPending = false, updatedAtMillis = nowMillis,
            )
            store.upsertRecord(next)
            markManualFailed(requestId, "已取消")
            recordTelemetry(
                AnalyticsEventName.TRYON_CLEANUP, next,
                resultCode = "cancelled", trigger = "cleanup",
            )
            Outcome.Ok("请求 $requestId 已取消，照片已从队列删除。", next)
        } else if (response != null && response.status == 409) {
            val remote = response.remoteState
            if (remote != null && remote.isTerminal) {
                val next = local.copy(
                    state = remote, cancelUnconfirmed = false, updatedAtMillis = nowMillis,
                )
                store.upsertRecord(next)
                Outcome.Ok("请求 $requestId：${remote.label}，没有取消。", next)
            } else {
                recordTelemetry(
                    AnalyticsEventName.TRYON_CLEANUP, local,
                    resultCode = "failed", trigger = "cleanup",
                    failureCode = "server",
                )
                Outcome.Failed("这条请求现在没法取消，先刷新看最新状态", local)
            }
        } else {
            val next = local.copy(
                state = TryOnRemoteState.CANCELLED, cancelUnconfirmed = true,
                ackPending = false,
                updatedAtMillis = nowMillis,
            )
            store.upsertRecord(next)
            markManualFailed(requestId, "已取消")
            recordTelemetry(
                AnalyticsEventName.TRYON_CLEANUP, next,
                resultCode = "failed", trigger = "cleanup",
                failureCode = "network",
            )
            Outcome.Ok(
                "请求 $requestId 已在本机取消，队列那边照片删除还没确认，" +
                    "联网后刷新会再通知队列删除。",
                next,
            )
        }
    }

    /**
     * 撤回同意：先记撤回时间，再逐个取消非终态请求。
     * 取消失败的明示计数，不假装撤回干净。已下载结果不受影响。
     */
    fun revokeConsent(nowMillis: Long): Outcome =
        synchronized(lock) { revokeConsentLocked(nowMillis) }

    private fun revokeConsentLocked(nowMillis: Long): Outcome {
        photoEpoch++
        store.recordRevoke(nowMillis)
        // 缓存同意一并撤回：标记立即失效，服务端缓存删除未确认如实计数。
        val cache = markerStore.loadCacheConsent()
        markerStore.saveCacheConsent(
            cache.copy(
                personRevokedAtMillis = nowMillis,
                itemRevokedAtMillis = nowMillis,
            ),
        )
        revokeMarkersLocked(nowMillis) { true }
        // 服务端同意全部撤回（尽力而为）：成功则服务端取消在途请求
        // 并删标记缓存；失败靠下面的逐单取消与逐标记撤销兜底。
        val serverRevokeConfirmed = revokeServerConsentLocked(null, nowMillis)
        val cacheDeleteConfirmed = flushPendingDeletesLocked(nowMillis)
        val active = store.loadRecords().filter {
            it.state.isActive || it.cancelUnconfirmed || it.ackPending
        }
        var unconfirmed = 0
        for (record in active) {
            val outcome = cancelLocked(record.id, nowMillis)
            val after = store.recordFor(record.id)
            if (after?.cancelUnconfirmed == true || after?.ackPending == true) unconfirmed++
            if (outcome is Outcome.Failed) unconfirmed++
        }
        if (!cacheDeleteConfirmed) unconfirmed++
        if (!serverRevokeConfirmed) unconfirmed++
        return if (unconfirmed == 0) {
            Outcome.Ok(
                "已撤回同意，不再自动上传，保存照片也已关掉。" +
                    "正在试穿的请求已取消，服务里的照片已删除。",
            )
        } else {
            Outcome.Ok(
                "已撤回同意，不再自动上传，保存照片已关掉。" +
                    "有 $unconfirmed 项服务那边删除还没确认，" +
                    "联网后打开试穿页会自动重试删除。",
            )
        }
    }

    private fun markManualDone(requestId: String, relativePath: String) {
        val request = queueStore.load().firstOrNull { it.id == requestId } ?: return
        if (request.status == TryOnRequestStatus.PENDING) {
            queueStore.upsert(TryOnManualQueue.markDone(request, relativePath))
        }
    }

    private fun markManualFailed(requestId: String, reason: String) {
        val request = queueStore.load().firstOrNull { it.id == requestId } ?: return
        if (request.status == TryOnRequestStatus.PENDING) {
            queueStore.upsert(TryOnManualQueue.markFailed(request, reason))
        }
    }
}
