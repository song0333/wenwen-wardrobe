package com.wenwen.wardrobe.ui.tryon

import com.wenwen.wardrobe.data.tryon.TryOnConsentRecord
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
    private val client: TryOnSemiAutoClient = TryOnSemiAutoClient(config = { store.loadConfig() }),
    /** 结果图真解码校验，宿主注入；默认只查文件头。 */
    private val imageValidator: (File) -> Boolean = {
        TryOnManualQueueController.isSupportedImageFile(it)
    },
) {
    /** 上传、刷新、取消、撤回串行，避免网络返回覆盖取消终态。 */
    private val lock = Any()

    fun config(): TryOnSemiAuto.Config = store.loadConfig()
    fun saveConfig(config: TryOnSemiAuto.Config) = store.saveConfig(config)
    fun consent(): TryOnConsentRecord = store.loadConsent()
    fun recordConsent(nowMillis: Long): TryOnConsentRecord = store.recordConsent(nowMillis)
    fun hasPersonPhoto(): Boolean = store.hasPersonPhoto()
    fun personPhotoFile(): File = store.personPhotoFile
    fun savePersonPhoto(jpegBytes: ByteArray) = store.savePersonPhoto(jpegBytes)
    fun deletePersonPhoto(): Boolean = store.deletePersonPhoto()
    fun records(): List<TryOnRemoteRecord> = store.loadRecords()
    fun recordFor(id: String): TryOnRemoteRecord? = store.recordFor(id)
    fun activeRecords(): List<TryOnRemoteRecord> =
        store.loadRecords().filter { it.state.isActive || it.ackPending || it.cancelUnconfirmed }

    sealed interface Outcome {
        data class Ok(val message: String, val record: TryOnRemoteRecord? = null) : Outcome
        data class Failed(val message: String, val record: TryOnRemoteRecord? = null) : Outcome
    }

    /**
     * 上传一条已本地落盘的请求。调用前须已同意且已配置；
     * 未同意、未配置、无真实单品照都在这里诚实拦下，不发网络请求。
     */
    fun upload(
        request: TryOnRequest,
        personJpeg: ByteArray?,
        itemJpegs: List<ByteArray>,
        nowMillis: Long,
    ): Outcome = synchronized(lock) { uploadLocked(request, personJpeg, itemJpegs, nowMillis) }

    private fun uploadLocked(
        request: TryOnRequest,
        personJpeg: ByteArray?,
        itemJpegs: List<ByteArray>,
        nowMillis: Long,
    ): Outcome {
        if (!consent().isConsented) {
            return Outcome.Failed("还没同意上传照片，照片没有发出去。可以改走手动转发")
        }
        if (!config().isConfigured) {
            return Outcome.Failed(
                "试穿队列还没配置好，照片没有发出去。到隐私与数据里填队列地址和令牌，" +
                    "也可以改走手动转发",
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
        val photos = listOf(TryOnSemiAuto.UploadPhoto("person", personJpeg)) +
            itemJpegs.take(TryOnSemiAuto.MAX_PHOTOS - 1)
                .map { TryOnSemiAuto.UploadPhoto("item", it) }
        TryOnSemiAuto.validateUpload(photos)?.let { return Outcome.Failed(it) }
        val contentHash = TryOnSemiAuto.uploadContentHash(photos)
        if (existing?.contentHash != null && existing.contentHash != contentHash) {
            return Outcome.Failed(
                "这条请求之前发过但结果还没确认，照片已经换了，不能用同一条请求重发。" +
                    "先刷新看状态，或取消这条再重新建一条",
                existing,
            )
        }
        // 先落本地远程记录再上传，上传中断、App 被杀都不丢请求。
        val local = (existing ?: TryOnRemoteRecord(request.id)).copy(
            state = TryOnRemoteState.LOCAL_PENDING,
            updatedAtMillis = nowMillis,
            contentHash = contentHash,
        )
        store.upsertRecord(local)
        val response = try {
            client.createRequest(request.id, request.outfitId, request.itemNames, photos)
        } catch (e: Exception) {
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
        )
        store.upsertRecord(next)
        return Outcome.Ok("已发到试穿队列，请求 ${request.id}：${next.state.label}。", next)
    }

    /**
     * 轮询一条请求：查状态、收敛、result_ready 时下载校验导入并 ack，
     * ackPending 时补发 ack。无待处理时调用方不调本方法，零请求。
     */
    fun refresh(requestId: String, nowMillis: Long): Outcome =
        synchronized(lock) { refreshLocked(requestId, nowMillis) }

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
            return Outcome.Failed(
                when (response.status) {
                    401, 403 -> "队列令牌不对或已失效，状态还没刷新成功。" +
                        "到隐私与数据里检查令牌，请求还在队列里"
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

    /** 刷新全部待处理请求，合并轮询，一条一条查但共用一个定时器。 */
    fun refreshAll(nowMillis: Long): List<Outcome> =
        activeRecords().map { refresh(it.id, nowMillis) }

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
            ackPending(imported, nowMillis)
        } catch (e: Exception) {
            Outcome.Failed("结果图保存失败，还没导入，可以再刷新一次或改走手动导入", record)
        }
    }

    private fun ackPending(record: TryOnRemoteRecord, nowMillis: Long): Outcome {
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
            Outcome.Ok("试穿图已取回，请求 ${record.id} 已完成。", next)
        } else {
            // 结果已在本机，ack 没确认如实说，下次刷新补发。
            Outcome.Ok(
                "试穿图已取回并保存，队列那边还没确认，下次刷新会自动补确认。",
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
        store.recordRevoke(nowMillis)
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
        return if (unconfirmed == 0) {
            Outcome.Ok("已撤回同意，不再自动上传。排队中的请求已取消，队列里的照片已删除。")
        } else {
            Outcome.Ok(
                "已撤回同意，不再自动上传。有 $unconfirmed 条请求队列那边删除还没确认，" +
                    "联网后到试穿页刷新会再通知队列删除。",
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
