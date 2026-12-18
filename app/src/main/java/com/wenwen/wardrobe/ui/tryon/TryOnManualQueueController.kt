package com.wenwen.wardrobe.ui.tryon

import com.wenwen.wardrobe.data.tryon.TryOnQueueStore
import java.io.File
import java.io.InputStream

/**
 * 试穿手动队列的业务动作：建请求、导入结果图、查频率。
 * 文件读写走 TryOnQueueStore，调用方负责放后台线程。
 * 界面只负责系统分享、选图和显示提示文案。
 */
class TryOnManualQueueController(private val store: TryOnQueueStore) {

    fun requests(): List<TryOnRequest> = store.load()

    fun frequency(nowMillis: Long): TryOnManualQueue.Frequency =
        TryOnManualQueue.frequency(store.load(), nowMillis)

    /** 建一条排队中的请求并落盘，分享面板取消也不丢记录。 */
    fun createRequest(
        outfitId: String,
        itemNames: List<String>,
        nowMillis: Long,
    ): TryOnRequest {
        val request = TryOnManualQueue.newRequest(outfitId, itemNames, nowMillis)
        store.upsert(request)
        return request
    }

    sealed interface ImportOutcome {
        data class Done(val request: TryOnRequest, val viaFileNameId: Boolean) : ImportOutcome

        /** 明确失败，文案直接给界面显示，结果图没有挂到任何搭配上。 */
        data class Rejected(val message: String) : ImportOutcome
    }

    /**
     * 导入结果图：先按文件名 id 或最近 pending 匹配，再把图片复制进
     * 私有目录 tryon-results/ 并把状态改 done。复制失败把请求标 failed
     * 并明说，重新点「发给 Marley 生成」建新请求即可。
     */
    fun importResult(
        fileName: String?,
        extension: String?,
        openStream: () -> InputStream?,
    ): ImportOutcome {
        val requests = store.load()
        val matched = when (val match = TryOnManualQueue.matchImport(requests, fileName)) {
            is TryOnManualQueue.ImportMatch.Matched -> match
            is TryOnManualQueue.ImportMatch.UnknownId -> return ImportOutcome.Rejected(
                "这张图的文件名编号 ${match.id} 不在队列里，没有导入。" +
                    "请确认发的是这台手机上建的请求。",
            )
            is TryOnManualQueue.ImportMatch.AlreadyFinished -> return ImportOutcome.Rejected(
                "请求 ${match.request.id} 已经${match.request.status.label}，没有重复导入。",
            )
            TryOnManualQueue.ImportMatch.NoPending -> return ImportOutcome.Rejected(
                "队列里没有排队中的请求，这张图没有导入。" +
                    "先点「发给 Marley 生成」建一条请求。",
            )
        }
        val request = matched.request
        val ext = sanitizeExtension(extension) ?: sanitizeExtension(fileName?.substringAfterLast('.', ""))
            ?: "webp"
        val relativePath = "${TryOnQueueStore.RESULTS_DIR}/${request.id}-result.$ext"
        return try {
            val input = openStream() ?: throw IllegalStateException("读不到选中的图片")
            store.resultsDir.mkdirs()
            val target = File(store.resultsDir, "${request.id}-result.$ext")
            input.use { source ->
                target.outputStream().use { sink -> source.copyTo(sink) }
            }
            check(target.length() > 0L) { "选中的图片是空文件" }
            val done = TryOnManualQueue.markDone(request, relativePath)
            store.upsert(done)
            ImportOutcome.Done(done, viaFileNameId = matched.viaFileNameId)
        } catch (e: Exception) {
            val reason = e.message ?: "导入失败"
            runCatching { store.upsert(TryOnManualQueue.markFailed(request, reason)) }
            ImportOutcome.Rejected("结果图导入失败，请求 ${request.id} 已标记失败：$reason。" +
                "重新点「发给 Marley 生成」建新请求即可。")
        }
    }

    /** 当前搭配最近一条已完成请求，界面显示已导入结果图用。 */
    fun latestDoneForOutfit(outfitId: String): TryOnRequest? = store.load()
        .filter { it.outfitId == outfitId && it.status == TryOnRequestStatus.DONE }
        .maxByOrNull { it.createdAtMillis }

    /** 结果图相对路径转私有目录文件。 */
    fun resultFile(request: TryOnRequest): File? =
        request.resultPath?.let { File(store.resultsDir.parentFile, it) }

    private fun sanitizeExtension(raw: String?): String? {
        val ext = raw?.trim()?.lowercase()?.removePrefix(".") ?: return null
        return ext.takeIf { it in ALLOWED_EXTENSIONS }
    }

    companion object {
        private val ALLOWED_EXTENSIONS = setOf("webp", "jpg", "jpeg", "png", "heic", "heif")
    }
}
