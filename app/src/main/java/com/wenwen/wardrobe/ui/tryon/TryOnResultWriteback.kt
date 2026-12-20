package com.wenwen.wardrobe.ui.tryon

import com.wenwen.wardrobe.data.photo.PhotoStore
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.repository.OutfitRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 导入试穿结果回写搭配（Issue #309，信任批 P0-4）。
 *
 * 以前手动导入与半自动下载导入只把结果图落到 tryon-results/ 并把
 * 队列请求标 done，从未回写搭配行的 tryOnPhotoHash。收藏封面、今日
 * 大卡与备份都按 tryOnPhotoHash 解析照片仓库 MAIN 档，离开试穿页
 * 这张图就等于没挂上。现在两条导入路在标 done / ack 之前先走这里：
 * 结果图经照片仓库只落 MAIN 档拿到哈希，再局部更新搭配行。
 *
 * 三种结果分开说，不假装：
 * - [Linked] 图已落盘且哈希已挂到对应搭配；
 * - [SavedNotLinked] 图已安全落盘，但找不到可诚实关联的搭配
 *   （搭配已删除、请求没带单品快照、单品已不在衣橱、本地库未接线），
 *   队列可以完成，提示明说没挂上；
 * - [Failed] 图没落盘或写库失败，队列不标 done、不 ack，保留重试。
 */
sealed interface TryOnWritebackResult {
    data class Linked(val photoHash: String) : TryOnWritebackResult

    data class SavedNotLinked(val message: String) : TryOnWritebackResult

    data class Failed(val message: String) : TryOnWritebackResult
}

/**
 * 回写服务。宿主注入真实仓储、照片仓库与真实单品集合的现读入口，
 * 与收藏/喜欢回写共用同一把锁串行化「判重、建行、局部更新」，
 * 避免并发回调把同一套建成两行或旧快照覆盖。
 */
class TryOnResultWriteback(
    private val outfitRepository: () -> OutfitRepository?,
    private val photoStore: () -> PhotoStore?,
    /** 真实衣橱单品 id 集合现读；还没读完返回 null，不猜。 */
    private val realItemIds: () -> Set<String>?,
    private val mutex: Mutex,
) {

    /**
     * 控制器是同步接口且约定调用方放后台线程（见两个控制器类注释），
     * 这里在后台线程内阻塞等回写完成，顺序上保证标 done / ack 之前
     * 哈希已经落库。不许在主线程调用。
     */
    fun writebackBlocking(
        outfitId: String,
        itemIds: List<String>,
        bytes: ByteArray,
    ): TryOnWritebackResult = runBlocking { writeback(outfitId, itemIds, bytes) }

    suspend fun writeback(
        outfitId: String,
        itemIds: List<String>,
        bytes: ByteArray,
    ): TryOnWritebackResult {
        val store = photoStore()
            ?: return TryOnWritebackResult.SavedNotLinked(
                "试穿图已保存，但本地照片库还没接好，没挂到搭配上。",
            )
        val hash = try {
            store.importMainOnlyPhoto(bytes)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            return TryOnWritebackResult.Failed(
                "试穿图没存上，没挂到搭配上，可以再试一次。",
            )
        }
        val repository = outfitRepository()
            ?: return TryOnWritebackResult.SavedNotLinked(
                "试穿图已保存，但本地库还没接好，没挂到搭配上。",
            )
        return try {
            mutex.withLock {
                // 锁内现读数据库判重：同 id 优先，同单品集合已保存过
                // 就挂那一行，不重复建搭配（与收藏回写同口径）。
                val outfits = repository.observeOutfits().first()
                // 先按 id 找，找不到再按单品集合找：两类候选同时
                // 存在时不能让排在前面的同集合行抢走请求 id 那行。
                val existing = outfits.firstOrNull {
                    it.deletedAt == null && it.id == outfitId
                } ?: outfits.firstOrNull {
                    it.deletedAt == null && itemIds.isNotEmpty() &&
                        it.itemIds.toSet() == itemIds.toSet()
                }
                if (existing != null) {
                    val updated = repository.updateTryOnPhotoHash(existing.id, hash)
                    if (updated != null) {
                        TryOnWritebackResult.Linked(hash)
                    } else {
                        // 读到后又被删：不复活，图保留并明说。
                        TryOnWritebackResult.SavedNotLinked(
                            "试穿图已保存，但这套搭配已经不在了，没挂到搭配上。",
                        )
                    }
                } else {
                    createAndLink(repository, outfitId, itemIds, hash)
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            TryOnWritebackResult.Failed(
                "试穿图已保存，但没挂到搭配上，可以再试一次。",
            )
        }
    }

    /**
     * 搭配行尚不存在时按请求带的单品快照建行。快照为空（旧请求）、
     * 单品已不在真实衣橱（演示套或已删单品）都不建行、不猜，
     * 图保留并明说没挂上。同 id 已删除行不复活。
     */
    private suspend fun createAndLink(
        repository: OutfitRepository,
        outfitId: String,
        itemIds: List<String>,
        hash: String,
    ): TryOnWritebackResult {
        if (repository.getOutfitIncludingDeleted(outfitId)?.deletedAt != null) {
            return TryOnWritebackResult.SavedNotLinked(
                "试穿图已保存，但这套搭配已经删了，没挂到搭配上。",
            )
        }
        val distinctIds = itemIds.filter { it.isNotBlank() }.distinct()
        if (distinctIds.isEmpty() || distinctIds.size != itemIds.size) {
            return TryOnWritebackResult.SavedNotLinked(
                "试穿图已保存，但这条请求没带搭配单品，没挂到搭配上。" +
                    "重新发一条生成请求，导入后就能挂上。",
            )
        }
        val realIds = realItemIds()
            ?: return TryOnWritebackResult.SavedNotLinked(
                "试穿图已保存，但本地搭配还没读完，没挂到搭配上。",
            )
        if (distinctIds.any { it !in realIds }) {
            return TryOnWritebackResult.SavedNotLinked(
                "试穿图已保存，但这套里的衣服已经不在衣橱里，没挂到搭配上。",
            )
        }
        val created = repository.upsertOutfit(
            Outfit(
                id = outfitId,
                name = if (outfitId.startsWith("match-")) "我的搭配" else "今日搭配",
                itemIds = distinctIds,
                tryOnPhotoHash = hash,
            ),
        )
        return if (created.tryOnPhotoHash == hash) {
            TryOnWritebackResult.Linked(hash)
        } else {
            TryOnWritebackResult.Failed("试穿图已保存，但没挂到搭配上，可以再试一次。")
        }
    }
}
