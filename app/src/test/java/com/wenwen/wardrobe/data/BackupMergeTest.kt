package com.wenwen.wardrobe.data

import com.wenwen.wardrobe.data.backup.BackupConflictChoice
import com.wenwen.wardrobe.data.backup.BackupMerge
import com.wenwen.wardrobe.data.backup.WardrobeData
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.WardrobeItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 合并语义：取新、删除不复活、逐项选择覆盖默认（Issue #57）。 */
class BackupMergeTest {
    private fun item(
        id: String,
        name: String = "单品$id",
        updatedAt: Long = 100L,
        deletedAt: Long? = null,
    ) = WardrobeItem(
        id = id,
        name = name,
        category = Category.TOP,
        photoHash = "a".repeat(64),
        createdAt = 10L,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
    )

    @Test
    fun mergeTakesNewerAndKeepsSingleSideRows() {
        val local = WardrobeData(
            items = listOf(
                item("1", name = "本机新版", updatedAt = 200L),
                item("2", name = "只有本机"),
            ),
        )
        val backup = WardrobeData(
            items = listOf(
                item("1", name = "备份旧版", updatedAt = 100L),
                item("3", name = "只有备份"),
            ),
        )
        val merged = BackupMerge.merge(local, backup)
        assertEquals(3, merged.items.size)
        assertEquals("本机新版", merged.items.first { it.id == "1" }.name)
        assertTrue(merged.items.any { it.id == "2" })
        assertTrue(merged.items.any { it.id == "3" })
    }

    @Test
    fun deletedDoesNotResurrectFromOlderBackup() {
        val local = WardrobeData(
            items = listOf(item("1", updatedAt = 300L, deletedAt = 300L)),
        )
        val backup = WardrobeData(
            items = listOf(item("1", name = "备份里还活着", updatedAt = 100L)),
        )
        val merged = BackupMerge.merge(local, backup)
        assertEquals(300L, merged.items.single().deletedAt)
    }

    @Test
    fun newerBackupTombstoneDeletesLocalAlive() {
        val local = WardrobeData(items = listOf(item("1", updatedAt = 100L)))
        val backup = WardrobeData(
            items = listOf(item("1", updatedAt = 200L, deletedAt = 200L)),
        )
        val merged = BackupMerge.merge(local, backup)
        assertEquals(200L, merged.items.single().deletedAt)
    }

    @Test
    fun tieTombstoneWinsAndTieAliveKeepsLocal() {
        val local = WardrobeData(
            items = listOf(
                item("1", updatedAt = 100L),
                item("2", name = "本机", updatedAt = 100L),
            ),
        )
        val backup = WardrobeData(
            items = listOf(
                item("1", updatedAt = 100L, deletedAt = 100L),
                item("2", name = "备份", updatedAt = 100L),
            ),
        )
        val merged = BackupMerge.merge(local, backup)
        assertEquals(100L, merged.items.first { it.id == "1" }.deletedAt)
        assertEquals("本机", merged.items.first { it.id == "2" }.name)
        assertNull(merged.items.first { it.id == "2" }.deletedAt)
    }

    @Test
    fun userChoiceOverridesDefaultWinner() {
        val local = WardrobeData(
            items = listOf(item("1", name = "本机新版", updatedAt = 200L)),
        )
        val backup = WardrobeData(
            items = listOf(item("1", name = "备份旧版", updatedAt = 100L)),
        )
        val conflicts = BackupMerge.conflicts(local, backup)
        assertEquals(1, conflicts.size)
        assertEquals(BackupConflictChoice.KEEP_LOCAL, conflicts.single().defaultChoice)
        val merged = BackupMerge.merge(
            local, backup,
            mapOf("item:1" to BackupConflictChoice.USE_BACKUP),
        )
        assertEquals("备份旧版", merged.items.single().name)
    }

    @Test
    fun identicalRowsAreNotConflicts() {
        val data = WardrobeData(items = listOf(item("1")))
        assertTrue(BackupMerge.conflicts(data, data).isEmpty())
    }

    @Test
    fun backupOnlyTombstoneIsKept() {
        val backup = WardrobeData(
            items = listOf(item("9", updatedAt = 100L, deletedAt = 100L)),
        )
        val merged = BackupMerge.merge(WardrobeData(), backup)
        assertEquals(1, merged.items.size)
        assertEquals(0, merged.aliveItemCount)
        assertEquals(1, merged.deletedItemCount)
    }
}
