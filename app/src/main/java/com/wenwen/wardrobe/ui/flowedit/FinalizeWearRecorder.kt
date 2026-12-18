package com.wenwen.wardrobe.ui.flowedit

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.model.WearSource
import com.wenwen.wardrobe.domain.repository.WearRecordRepository
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 21 定版确认的穿着记录写入与误确认撤销（Issue #87 集成接线）。
 *
 * 确认时按部位清单的真实单品 id 逐件写入穿着记录，并精确保存本次
 * 写入的记录 id；纠正时只撤销这批 id，不删该单品的其它历史记录。
 * 仓储事务负责单品 wearCount / lastWornAt 汇总与回退。
 * 整批单事务写入，任一件失败整批不落库，不留半套记录；
 * 清单未关联真实单品 id 时拒绝写入，不造假成功。
 * 重复确认、重复纠正都无副作用（返回 false）。
 */
class FinalizeWearRecorder(
    private val wears: WearRecordRepository,
    private val todayEpochDay: () -> Long = { LocalDate.now().toEpochDay() },
    private val newRecordId: () -> String = { UUID.randomUUID().toString() },
) {
    private val mutex = Mutex()

    /** 本次确认已写入、尚未撤销的穿着记录 id。 */
    var writtenRecordIds: List<String> = emptyList()
        private set

    /**
     * 本批已确认成功。写入被取消时结果未知：writtenRecordIds 保留计划 id，
     * 下次确认先按这批 id 清理（已落库的删掉、未落库的删除无副作用）
     * 再重写，不重复记；纠正同样可按这批 id 撤销。
     */
    private var confirmedBatch = false

    /** 写入穿着记录。成功返回 true；已确认过、缺真实单品 id 或写入失败返回 false。 */
    suspend fun confirm(slots: List<FinalizeSlot>): Boolean = mutex.withLock {
        if (confirmedBatch) return false
        val itemIds = slots.map { it.itemId.trim() }
        if (itemIds.isEmpty() || itemIds.any { it.isEmpty() }) return false
        if (writtenRecordIds.isNotEmpty()) {
            // 上次写入取消、结果未知：先清理计划批次再重写，避免重复记录。
            try {
                wears.deleteWearRecords(writtenRecordIds)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return false
            }
            writtenRecordIds = emptyList()
        }
        val records = itemIds.distinct().map { itemId ->
            WearRecord(
                id = newRecordId(),
                itemId = itemId,
                wornDate = todayEpochDay(),
                source = WearSource.MANUAL,
            )
        }
        // 先记计划 id：整批事务取消时若已提交，纠正/重试仍能定位这批。
        writtenRecordIds = records.map { it.id }
        try {
            // 仓储整批单事务：任一件失败整批不落库，不靠补偿删除。
            wears.addWearRecords(records)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            writtenRecordIds = emptyList()
            return false
        }
        confirmedBatch = true
        true
    }

    /** 误确认纠正：整批撤销本次确认写入的记录。无可撤销或撤销失败返回 false。 */
    suspend fun correct(): Boolean = mutex.withLock {
        if (writtenRecordIds.isEmpty()) return false
        try {
            wears.deleteWearRecords(writtenRecordIds)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 撤销失败保留批次 id，可重试纠正，不假报已撤销。
            return false
        }
        writtenRecordIds = emptyList()
        confirmedBatch = false
        true
    }
}

/**
 * 21 页导航宿主：把确认/纠正回调接到真实穿着记录仓储。
 * recorder 为空（未接数据层）时确认一律失败提示，不假报已记入；
 * 生产入口由 MainActivity 注入 Room 仓储记录器。
 */
@Composable
fun FinalizeHostScreen(
    onBack: () -> Unit,
    initialState: FinalizeUiState = FinalizeUiState.Loading,
    onReshuffle: () -> Unit = onBack,
    recorder: FinalizeWearRecorder?,
    modifier: Modifier = Modifier,
    isDemo: Boolean = false,
) {
    val slots = (initialState as? FinalizeUiState.Content)?.slots.orEmpty()
    FinalizeScreen(
        onBack = onBack,
        initialState = initialState,
        onReshuffle = onReshuffle,
        onConfirmed = { recorder?.confirm(slots) ?: false },
        onConfirmationCorrected = { recorder?.correct() ?: false },
        modifier = modifier,
        isDemo = isDemo,
    )
}
