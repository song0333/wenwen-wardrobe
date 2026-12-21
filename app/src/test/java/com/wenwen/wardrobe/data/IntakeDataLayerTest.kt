package com.wenwen.wardrobe.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.wenwen.wardrobe.data.local.IntakeItemEntity
import com.wenwen.wardrobe.data.local.IntakeJobEntity
import com.wenwen.wardrobe.data.local.Converters
import com.wenwen.wardrobe.data.local.Migrations
import com.wenwen.wardrobe.data.local.toDomain
import com.wenwen.wardrobe.data.local.toEntity
import com.wenwen.wardrobe.domain.intake.IntakeItemRecord
import com.wenwen.wardrobe.domain.intake.IntakeJob
import com.wenwen.wardrobe.data.local.WardrobeDatabase
import com.wenwen.wardrobe.domain.intake.IntakeFailureCode
import com.wenwen.wardrobe.domain.intake.IntakeItemStatus
import com.wenwen.wardrobe.ui.flowimport.CaptureSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 治追踪第一片数据层（Issue #160）：迁移建表、状态推进守卫、失败/恢复/计数。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IntakeDataLayerTest {
    private lateinit var db: WardrobeDatabase
    private val now = 1_700_000_000_000L

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            WardrobeDatabase::class.java,
        ).allowMainThreadQueries().build()
    }

    @After fun tearDown() = db.close()

    private fun job(id: String = "job-1", total: Int = 3) = IntakeJobEntity(
        id = id, source = CaptureSource.ALBUM, totalCount = total,
        createdAt = now, updatedAt = now,
    )

    private fun item(id: String, hash: String? = "hash-$id") = IntakeItemEntity(
        id = id, jobId = "job-1", photoHash = hash, createdAt = now, updatedAt = now,
    )

    @Test fun migration5To6CreatesTablesAndKeepsOldRows() {
        val sqlite = db.openHelper.writableDatabase
        sqlite.execSQL(
            "INSERT INTO `items` (`id`,`name`,`category`,`color_name`,`color_hex`,`seasons`," +
                "`photo_hash`,`cutout_hash`,`tags`,`note`,`tag_params`,`created_at`,`updated_at`," +
                "`deleted_at`,`sync_state`) VALUES " +
                "('i1','裤','BOTTOM',NULL,NULL,'AUTUMN','a.webp',NULL,'',NULL,NULL,100,200,NULL,'SYNCED')",
        )
        sqlite.execSQL("DROP TABLE IF EXISTS `intake_items`")
        sqlite.execSQL("DROP TABLE IF EXISTS `intake_jobs`")
        Migrations.MIGRATION_5_6.migrate(sqlite)
        sqlite.query("SELECT COUNT(*) FROM `items`").use { c ->
            assertTrue(c.moveToFirst()); assertEquals(1, c.getInt(0))
        }
        sqlite.query("SELECT COUNT(*) FROM `intake_jobs`").use { c ->
            assertTrue(c.moveToFirst()); assertEquals(0, c.getInt(0))
        }
        sqlite.query("SELECT COUNT(*) FROM `intake_items`").use { c ->
            assertTrue(c.moveToFirst()); assertEquals(0, c.getInt(0))
        }
    }

    /** 6 到 7 迁移（Issue #342）：旧单品加列后默认参与推荐。 */
    @Test fun migration6To7AddsExcludeColumnDefaultFalse() {
        val helper = androidx.sqlite.db.framework
            .FrameworkSQLiteOpenHelperFactory().create(
                androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration
                    .builder(ApplicationProvider.getApplicationContext())
                    .name(null)
                    .callback(
                        object : androidx.sqlite.db.SupportSQLiteOpenHelper
                            .Callback(6) {
                            override fun onCreate(
                                db: androidx.sqlite.db.SupportSQLiteDatabase,
                            ) {
                                db.execSQL(
                                    "CREATE TABLE `items` (`id` TEXT NOT NULL, " +
                                        "`name` TEXT NOT NULL, PRIMARY KEY(`id`))",
                                )
                                db.execSQL(
                                    "INSERT INTO `items` VALUES ('i1','大衣')",
                                )
                            }

                            override fun onUpgrade(
                                db: androidx.sqlite.db.SupportSQLiteDatabase,
                                oldVersion: Int,
                                newVersion: Int,
                            ) = Unit
                        },
                    )
                    .build(),
            )
        val sqlite = helper.writableDatabase
        Migrations.MIGRATION_6_7.migrate(sqlite)
        sqlite.query(
            "SELECT `exclude_from_recommendation` FROM `items` WHERE `id`='i1'",
        ).use { c ->
            assertTrue(c.moveToFirst()); assertEquals(0, c.getInt(0))
        }
        helper.close()
        assertEquals(6, Migrations.MIGRATION_6_7.startVersion)
        assertEquals(7, Migrations.MIGRATION_6_7.endVersion)
    }

    @Test fun transitionGuardBlocksIllegalAndAllowsLegal() = runBlocking {
        db.intakeJobDao().insert(job())
        db.intakeItemDao().insertAll(listOf(item("a"), item("b"), item("c")))
        val dao = db.intakeItemDao()
        // QUEUED -> RECOGNIZING 合法；重复推进 0 行，原状态保留。
        assertEquals(1, dao.transition("a", listOf(IntakeItemStatus.QUEUED), IntakeItemStatus.RECOGNIZING, now + 1))
        assertEquals(0, dao.transition("a", listOf(IntakeItemStatus.QUEUED), IntakeItemStatus.RECOGNIZING, now + 2))
        assertEquals(IntakeItemStatus.RECOGNIZING, dao.getById("a")?.status)
        // 跳过后不能再识别。
        assertEquals(1, dao.transition("b", listOf(IntakeItemStatus.QUEUED), IntakeItemStatus.SKIPPED, now + 1))
        assertEquals(0, dao.transition("b", listOf(IntakeItemStatus.QUEUED), IntakeItemStatus.RECOGNIZING, now + 2))
        assertEquals(IntakeItemStatus.SKIPPED, dao.getById("b")?.status)
        assertEquals(3, dao.observeForJob("job-1").first().size)
    }

    @Test fun failureAttemptSavedAndInterruptedReset() = runBlocking {
        db.intakeJobDao().insert(job())
        db.intakeItemDao().insertAll(listOf(item("a"), item("b")))
        val dao = db.intakeItemDao()
        dao.transition("a", listOf(IntakeItemStatus.QUEUED), IntakeItemStatus.RECOGNIZING, now + 1)
        assertEquals(1, dao.markFailed("a", IntakeFailureCode.RECOGNITION_TIMEOUT, "超时", now + 2))
        val failed = dao.getById("a")!!
        assertEquals(IntakeItemStatus.FAILED, failed.status)
        assertEquals(IntakeFailureCode.RECOGNITION_TIMEOUT, failed.failureCode)
        assertEquals(1, failed.attemptCount)
        // 只允许 FAILED -> RECOGNIZING 重试。
        assertEquals(1, dao.transition("a", listOf(IntakeItemStatus.FAILED), IntakeItemStatus.RECOGNIZING, now + 3))
        // 进程中断恢复：识别中的 a 回排队；b 排队不动。
        assertEquals(1, dao.resetInterrupted(now + 4))
        assertEquals(IntakeItemStatus.QUEUED, dao.getById("a")?.status)
        // 保存路径清失败信息并记 savedItemId；已保存不能被失败覆盖。
        dao.transition("b", listOf(IntakeItemStatus.QUEUED), IntakeItemStatus.NEEDS_CONFIRMATION, now + 1)
        assertEquals(1, dao.markSaved("b", "item-9", now + 2))
        assertEquals("item-9", dao.getById("b")?.savedItemId)
        assertNull(dao.getById("b")?.failureCode)
        assertEquals(0, dao.markFailed("b", IntakeFailureCode.SAVE_FAILED, "x", now + 3))
        assertEquals(IntakeItemStatus.SAVED, dao.getById("b")?.status)
    }

    @Test fun statusCountsAndJobProgressAndCancel() = runBlocking {
        db.intakeJobDao().insert(job())
        db.intakeItemDao().insertAll(listOf(item("a"), item("b"), item("c")))
        val dao = db.intakeItemDao()
        dao.transition("a", listOf(IntakeItemStatus.QUEUED), IntakeItemStatus.SKIPPED, now + 1)
        val counts = dao.observeStatusCounts("job-1").first()
            .associate { it.status to it.count }
        assertEquals(2, counts[IntakeItemStatus.QUEUED])
        assertEquals(1, counts[IntakeItemStatus.SKIPPED])
        assertEquals(1, db.intakeJobDao().updateProgress("job-1", 1, now + 2))
        assertEquals(1, db.intakeJobDao().getById("job-1")?.completedCount)
        assertEquals(1, db.intakeJobDao().markCancelled("job-1", now + 3))
        assertEquals(0, db.intakeJobDao().markCancelled("job-1", now + 4))
        assertEquals("hash-a", dao.getByPhotoHash("hash-a")?.photoHash)
    }

    @Test fun cancelledJobBlocksItemAdvanceAndInterruptedReset() = runBlocking {
        db.intakeJobDao().insert(job())
        db.intakeItemDao().insertAll(listOf(item("a"), item("b"), item("c")))
        val dao = db.intakeItemDao()
        dao.transition("a", listOf(IntakeItemStatus.QUEUED), IntakeItemStatus.RECOGNIZING, now + 1)
        dao.transition("c", listOf(IntakeItemStatus.QUEUED), IntakeItemStatus.NEEDS_CONFIRMATION, now + 1)
        assertEquals(1, db.intakeJobDao().markCancelled("job-1", now + 2))
        // 取消后推进、失败、保存全部 0 行，原状态保留。
        assertEquals(0, dao.transition("b", listOf(IntakeItemStatus.QUEUED), IntakeItemStatus.RECOGNIZING, now + 3))
        assertEquals(0, dao.markFailed("a", IntakeFailureCode.RECOGNITION_FAILED, "x", now + 3))
        assertEquals(0, dao.markSaved("c", "item-1", now + 3))
        assertEquals(IntakeItemStatus.QUEUED, dao.getById("b")?.status)
        assertEquals(IntakeItemStatus.RECOGNIZING, dao.getById("a")?.status)
        // 取消批次的中断件不恢复排队。
        assertEquals(0, dao.resetInterrupted(now + 4))
        assertEquals(IntakeItemStatus.RECOGNIZING, dao.getById("a")?.status)
        // 只许收尾到 CANCELLED。
        assertEquals(1, dao.transition("a", listOf(IntakeItemStatus.RECOGNIZING), IntakeItemStatus.CANCELLED, now + 5))
        assertEquals(IntakeItemStatus.CANCELLED, dao.getById("a")?.status)
    }

    @Test fun convertersAndMappersRoundTripAndUnknownFallback() {
        val c = Converters()
        CaptureSource.entries.forEach {
            assertEquals(it, c.stringToCaptureSource(c.captureSourceToString(it)))
        }
        assertEquals(CaptureSource.BURST, c.stringToCaptureSource("NOPE"))
        IntakeItemStatus.entries.forEach {
            assertEquals(it, c.stringToIntakeStatus(c.intakeStatusToString(it)))
        }
        assertEquals(IntakeItemStatus.QUEUED, c.stringToIntakeStatus("NOPE"))
        IntakeFailureCode.entries.forEach {
            assertEquals(it, c.stringToIntakeFailure(c.intakeFailureToString(it)))
        }
        assertNull(c.intakeFailureToString(null))
        assertNull(c.stringToIntakeFailure(null))
        assertNull(c.stringToIntakeFailure("NOPE"))
        val job = IntakeJob(
            id = "j", source = CaptureSource.BURST, totalCount = 2,
            createdAt = now, updatedAt = now,
        )
        assertEquals(job, job.toEntity().toDomain())
        val record = IntakeItemRecord(
            id = "r", jobId = "j", photoHash = "h",
            status = IntakeItemStatus.FAILED,
            failureCode = IntakeFailureCode.UNKNOWN, attemptCount = 2,
            createdAt = now, updatedAt = now,
        )
        assertEquals(record, record.toEntity().toDomain())
    }

    @Test fun remainingDaoPathsSoftDeleteAndUpsert() = runBlocking {
        val jobs = db.intakeJobDao()
        val items = db.intakeItemDao()
        jobs.insert(job())
        jobs.upsert(job().copy(totalCount = 5))
        assertEquals(5, jobs.observeById("job-1").first()?.totalCount)
        assertEquals(1, jobs.observeAll().first().size)
        items.insert(item("a"))
        items.upsert(item("a").copy(confidence = 0.9f))
        assertEquals(0.9f, items.getById("a")?.confidence)
        assertEquals(1, items.softDelete("a", now + 1))
        assertNull(items.getById("a"))
        assertEquals(1, items.getAllIncludingDeleted().size)
        assertEquals(1, jobs.softDelete("job-1", now + 1))
        assertNull(jobs.getById("job-1"))
        assertEquals(1, jobs.getAllIncludingDeleted().size)
        items.deleteAll()
        jobs.deleteAll()
        assertTrue(items.getAllIncludingDeleted().isEmpty())
        assertTrue(jobs.getAllIncludingDeleted().isEmpty())
    }
}
