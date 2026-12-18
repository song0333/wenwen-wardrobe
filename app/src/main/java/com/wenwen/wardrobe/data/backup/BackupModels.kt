package com.wenwen.wardrobe.data.backup

import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.model.WeekPlanEntry

/**
 * 备份核心模型与合并纯逻辑（Issue #88 / #57 批次5备份部分）。
 * 格式与流程真源 docs/BACKUP-SETTINGS.md；本文件不碰 Android，
 * 合并、冲突、校验结论都可单测。删除标记参与合并，删过的不复活。
 */

/** 四表全量数据，含删除标记。备份、恢复、快照共用同一形状。 */
data class WardrobeData(
    val items: List<WardrobeItem> = emptyList(),
    val outfits: List<Outfit> = emptyList(),
    val wearRecords: List<WearRecord> = emptyList(),
    val weekPlans: List<WeekPlanEntry> = emptyList(),
) {
    val aliveItemCount: Int get() = items.count { it.deletedAt == null }
    val deletedItemCount: Int get() = items.count { it.deletedAt != null }
}

/**
 * 随备份走的设置与身体信息。不含任何账号凭据、令牌、渠道密钥。
 * 合并恢复保留本机这一份；覆盖恢复才应用备份这一份。
 */
data class BackupSettings(
    val appearance: String = "system",
    val dailyReminder: Boolean = true,
    val reminderHour: Int = 7,
    val reminderMinute: Int = 30,
    val backupReminderInApp: Boolean = true,
    val notifyUpdateAvailable: Boolean = true,
    val notifyBackup: Boolean = false,
    val reduceMotionManual: Boolean = false,
    val bodyHeightCm: Int? = null,
    val bodyWeightKg: Int? = null,
    val likedItemIds: Set<String> = emptySet(),
)

data class BackupManifestInfo(
    val formatVersion: Int,
    val appVersion: String,
    val exportedAtMillis: Long,
    val itemCount: Int,
    val outfitCount: Int,
    val wearRecordCount: Int,
    val weekPlanCount: Int,
    val photoCount: Int,
)

/** 备份包问题分类，界面按分类显示日常话，不把技术报错直接给朋友看。 */
sealed class BackupException(message: String) : Exception(message) {
    class Corrupt(detail: String) :
        BackupException("这个备份文件可能损坏了（$detail），换一个备份试试。原数据没有动。")

    class TooNew(val formatVersion: Int) :
        BackupException("这个备份是新版应用导出的，先更新应用再恢复。原数据没有动。")

    class NotEnoughSpace(val neededBytes: Long, val availableBytes: Long) :
        BackupException("手机存储不够恢复这个备份，先清出一点空间再试。原数据没有动。")

    class LocalChanged :
        BackupException("预览之后本机数据变了，重新选择备份文件预览再恢复。原数据没有动。")

    class IoFailed(detail: String) :
        BackupException("操作没完成（$detail），原数据保留，可重试。")
}

/** 冲突逐项选择：保留本机或用备份这一条。 */
enum class BackupConflictChoice { KEEP_LOCAL, USE_BACKUP }

/**
 * 一条恢复冲突：两侧都有且内容不同。
 * defaultChoice 是合并规则赢家（取新、平局墓碑、本机兜底），
 * 预览里逐项可改选，改选覆盖默认。
 */
data class BackupConflictInfo(
    /** 表名加 id，例如 item:<id>，选择映射的键。 */
    val key: String,
    val label: String,
    val localUpdatedAt: Long,
    val backupUpdatedAt: Long,
    val localDeleted: Boolean,
    val backupDeleted: Boolean,
    val defaultChoice: BackupConflictChoice,
)

object BackupMerge {
    /**
     * 列出两侧都有且内容不同的全部记录。无冲突记录（仅一侧、或两侧相同）
     * 不进预览，合并时自动处理。
     */
    fun conflicts(local: WardrobeData, backup: WardrobeData): List<BackupConflictInfo> {
        val result = mutableListOf<BackupConflictInfo>()
        result += tableConflicts(
            "item", local.items, backup.items,
            id = { it.id }, label = { it.name },
            updatedAt = { it.updatedAt }, deleted = { it.deletedAt != null },
        )
        result += tableConflicts(
            "outfit", local.outfits, backup.outfits,
            id = { it.id }, label = { "搭配「${it.name}」" },
            updatedAt = { it.updatedAt }, deleted = { it.deletedAt != null },
        )
        result += tableConflicts(
            "wear", local.wearRecords, backup.wearRecords,
            id = { it.id }, label = { "穿着记录" },
            updatedAt = { it.updatedAt }, deleted = { it.deletedAt != null },
        )
        result += tableConflicts(
            "plan", local.weekPlans, backup.weekPlans,
            id = { it.id }, label = { "周计划" },
            updatedAt = { it.updatedAt }, deleted = { it.deletedAt != null },
        )
        return result
    }

    /**
     * 合并：按 id 并集。仅一侧的保留（含墓碑，防旧备份把删过的带回来）；
     * 两侧都有时用户逐项选择优先，没选的按默认规则取新。
     */
    fun merge(
        local: WardrobeData,
        backup: WardrobeData,
        choices: Map<String, BackupConflictChoice> = emptyMap(),
    ): WardrobeData = WardrobeData(
        items = mergeTable("item", local.items, backup.items, choices, { it.id },
            { it.updatedAt }, { it.deletedAt != null }),
        outfits = mergeTable("outfit", local.outfits, backup.outfits, choices, { it.id },
            { it.updatedAt }, { it.deletedAt != null }),
        wearRecords = mergeTable("wear", local.wearRecords, backup.wearRecords, choices,
            { it.id }, { it.updatedAt }, { it.deletedAt != null }),
        weekPlans = mergeTable("plan", local.weekPlans, backup.weekPlans, choices,
            { it.id }, { it.updatedAt }, { it.deletedAt != null }),
    )

    /** 默认赢家：修改时间新的胜；平局墓碑胜（删除不复活）；再平局保留本机。 */
    internal fun defaultChoice(
        localUpdatedAt: Long,
        backupUpdatedAt: Long,
        localDeleted: Boolean,
        backupDeleted: Boolean,
    ): BackupConflictChoice = when {
        backupUpdatedAt > localUpdatedAt -> BackupConflictChoice.USE_BACKUP
        localUpdatedAt > backupUpdatedAt -> BackupConflictChoice.KEEP_LOCAL
        backupDeleted && !localDeleted -> BackupConflictChoice.USE_BACKUP
        else -> BackupConflictChoice.KEEP_LOCAL
    }

    private fun <T> tableConflicts(
        table: String,
        local: List<T>,
        backup: List<T>,
        id: (T) -> String,
        label: (T) -> String,
        updatedAt: (T) -> Long,
        deleted: (T) -> Boolean,
    ): List<BackupConflictInfo> {
        val backupById = backup.associateBy(id)
        return local.mapNotNull { localRow ->
            val backupRow = backupById[id(localRow)] ?: return@mapNotNull null
            if (localRow == backupRow) return@mapNotNull null
            BackupConflictInfo(
                key = "$table:${id(localRow)}",
                label = label(localRow),
                localUpdatedAt = updatedAt(localRow),
                backupUpdatedAt = updatedAt(backupRow),
                localDeleted = deleted(localRow),
                backupDeleted = deleted(backupRow),
                defaultChoice = defaultChoice(
                    updatedAt(localRow), updatedAt(backupRow),
                    deleted(localRow), deleted(backupRow),
                ),
            )
        }
    }

    private fun <T> mergeTable(
        table: String,
        local: List<T>,
        backup: List<T>,
        choices: Map<String, BackupConflictChoice>,
        id: (T) -> String,
        updatedAt: (T) -> Long,
        deleted: (T) -> Boolean,
    ): List<T> {
        val localById = local.associateBy(id)
        val backupById = backup.associateBy(id)
        val ids = (localById.keys + backupById.keys)
        return ids.map { rowId ->
            val localRow = localById[rowId]
            val backupRow = backupById[rowId]
            when {
                localRow == null -> backupRow!!
                backupRow == null -> localRow
                localRow == backupRow -> localRow
                else -> {
                    val choice = choices["$table:$rowId"] ?: defaultChoice(
                        updatedAt(localRow), updatedAt(backupRow),
                        deleted(localRow), deleted(backupRow),
                    )
                    if (choice == BackupConflictChoice.USE_BACKUP) backupRow else localRow
                }
            }
        }.sortedBy { id(it) }
    }
}
