package com.wenwen.wardrobe.ui.flowedit

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.model.WearSource
import com.wenwen.wardrobe.domain.repository.WearRecordRepository
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 21 定版确认的穿着记录写入与误确认撤销（Issue #87 集成接线）。
 *
 * 确认时按部位清单的真实单品 id 逐件写入穿着记录，并精确保存本次
 * 写入的记录 id；纠正时只撤销这批 id，不删该单品的其它历史记录。
 * 仓储事务负责单品 wearCount / lastWornAt 汇总与回退。
 * 任一件写入失败，整批回滚已写部分，不留半套记录；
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

    /** 写入穿着记录。成功返回 true；已确认过、缺真实单品 id 或写入失败返回 false。 */
    suspend fun confirm(slots: List<FinalizeSlot>): Boolean = mutex.withLock {
        if (writtenRecordIds.isNotEmpty()) return false
        val itemIds = slots.map { it.itemId.trim() }
        if (itemIds.isEmpty() || itemIds.any { it.isEmpty() }) return false
        val written = mutableListOf<String>()
        try {
            for (itemId in itemIds.distinct()) {
                val saved = wears.addWearRecord(
                    WearRecord(
                        id = newRecordId(),
                        itemId = itemId,
                        wornDate = todayEpochDay(),
                        source = WearSource.MANUAL,
                    ),
                )
                written += saved.id
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) { rollback(written) }
            throw e
        } catch (e: Exception) {
            rollback(written)
            return false
        }
        writtenRecordIds = written
        true
    }

    /** 误确认纠正：撤销本次确认写入的全部记录。无可撤销或撤销失败返回 false。 */
    suspend fun correct(): Boolean = mutex.withLock {
        if (writtenRecordIds.isEmpty()) return false
        val remaining = mutableListOf<String>()
        for (id in writtenRecordIds) {
            try {
                wears.deleteWearRecord(id)
            } catch (e: CancellationException) {
                remaining += id
                remaining += writtenRecordIds.drop(writtenRecordIds.indexOf(id) + 1)
                writtenRecordIds = remaining
                throw e
            } catch (e: Exception) {
                remaining += id
            }
        }
        writtenRecordIds = remaining
        remaining.isEmpty()
    }

    private suspend fun rollback(written: List<String>) {
        for (id in written) {
            try {
                wears.deleteWearRecord(id)
            } catch (e: Exception) {
                // 回滚尽力而为；原写入失败已返回 false，界面提示重试。
                if (e is CancellationException) throw e
            }
        }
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
) {
    val slots = (initialState as? FinalizeUiState.Content)?.slots.orEmpty()
    FinalizeScreen(
        onBack = onBack,
        initialState = initialState,
        onReshuffle = onReshuffle,
        onConfirmed = { recorder?.confirm(slots) ?: false },
        onConfirmationCorrected = { recorder?.correct() ?: false },
        modifier = modifier,
    )
}
