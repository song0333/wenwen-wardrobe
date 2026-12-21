package com.wenwen.wardrobe.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 本地库是唯一数据源。版本 6（Issue #160 治追踪录入状态两表）。
 * 表结构改动升版本并在 Migrations 里加迁移步骤，不许删库重建，
 * 所以这里不调 fallbackToDestructiveMigration，缺迁移就报错暴露问题。
 */
@Database(
    entities = [
        ItemEntity::class,
        ItemPhotoEntity::class,
        OutfitEntity::class,
        WearRecordEntity::class,
        IntakeJobEntity::class,
        IntakeItemEntity::class,
    ],
    version = WardrobeDatabase.VERSION,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class WardrobeDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao
    abstract fun itemPhotoDao(): ItemPhotoDao
    abstract fun outfitDao(): OutfitDao
    abstract fun wearRecordDao(): WearRecordDao
    abstract fun intakeJobDao(): IntakeJobDao
    abstract fun intakeItemDao(): IntakeItemDao

    companion object {
        const val VERSION = 7
        const val NAME = "wenwen-wardrobe.db"

        fun create(context: Context): WardrobeDatabase =
            Room.databaseBuilder(context.applicationContext, WardrobeDatabase::class.java, NAME)
                .addMigrations(*Migrations.ALL)
                .addCallback(object : RoomDatabase.Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        Migrations.createItemPhotoGuards(db)
                    }
                })
                .build()
    }
}

/**
 * 迁移步骤。旧备份恢复用例保留，迁移测试随版本补。
 * 1 到 2（Issue #132 朋友反馈减法，用户 2026-12-18 裁决）：
 * 单品表重建，去掉状态、穿着次数、上次穿、存放位置四列与状态索引，
 * 基本字段和照片引用原样保留；周计划整表删除；
 * 穿着记录保留作后台信号，旧 PLAN_AUTO 来源统一改记 MANUAL。
 * 这是唯一一次删列迁移：删的都是裁决作废的展示字段，不动单品基本数据。
 */
object Migrations {
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `items_new` (" +
                    "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `category` TEXT NOT NULL, " +
                    "`color_name` TEXT, `color_hex` TEXT, `seasons` TEXT NOT NULL, " +
                    "`photo_hash` TEXT NOT NULL, `cutout_hash` TEXT, `tags` TEXT NOT NULL, " +
                    "`note` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, " +
                    "`deleted_at` INTEGER, `sync_state` TEXT NOT NULL, PRIMARY KEY(`id`))",
            )
            db.execSQL(
                "INSERT INTO `items_new` (`id`, `name`, `category`, `color_name`, `color_hex`, " +
                    "`seasons`, `photo_hash`, `cutout_hash`, `tags`, `note`, `created_at`, " +
                    "`updated_at`, `deleted_at`, `sync_state`) " +
                    "SELECT `id`, `name`, `category`, `color_name`, `color_hex`, `seasons`, " +
                    "`photo_hash`, `cutout_hash`, `tags`, `note`, `created_at`, `updated_at`, " +
                    "`deleted_at`, `sync_state` FROM `items`",
            )
            db.execSQL("DROP TABLE `items`")
            db.execSQL("ALTER TABLE `items_new` RENAME TO `items`")
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_items_category` ON `items` (`category`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_items_deleted_at` ON `items` (`deleted_at`)",
            )
            db.execSQL("DROP TABLE IF EXISTS `week_plan`")
            db.execSQL(
                "UPDATE `wear_records` SET `source` = 'MANUAL' WHERE `source` = 'PLAN_AUTO'",
            )
        }
    }

    /**
     * 2 到 3（Issue #144）：单品表加可空 tag_params 列存结构化参数 JSON，
     * 旧行留空照常打开，不重建表、不动照片引用与索引。
     */
    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `items` ADD COLUMN `tag_params` TEXT")
        }
    }

    /**
     * 3 到 4（Issue #163）：搭配表加收藏/喜欢两列，只增列默认值 0，
     * 旧搭配两标记均为否，不重建表、不动单品引用与索引。
     */
    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `outfits` ADD COLUMN `is_favorite` INTEGER NOT NULL DEFAULT 0",
            )
            db.execSQL(
                "ALTER TABLE `outfits` ADD COLUMN `is_liked` INTEGER NOT NULL DEFAULT 0",
            )
        }
    }

    /**
     * 封面不变量触发器：每件至多一张未删封面、同件未删哈希不重复（Issue #269）。
     * Room 2.6.1 @Index 无 where 参数（CI 编译实证），额外部分索引会被 Room
     * 开库校验拒绝（真 v4 迁移开库测试实证），改触发器，迁移与新建库回调共用。
     */
    fun createItemPhotoGuards(db: SupportSQLiteDatabase) {
        listOf("INSERT", "UPDATE").forEach { op ->
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS `item_photos_one_cover_$op` " +
                    "BEFORE $op ON `item_photos` " +
                    "WHEN NEW.`is_cover` = 1 AND NEW.`deleted_at` IS NULL AND EXISTS (" +
                    "SELECT 1 FROM `item_photos` WHERE `item_id` = NEW.`item_id` " +
                    "AND `id` != NEW.`id` AND `is_cover` = 1 AND `deleted_at` IS NULL) " +
                    "BEGIN SELECT RAISE(ABORT, 'one cover per item'); END",
            )
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS `item_photos_unique_hash_$op` " +
                    "BEFORE $op ON `item_photos` " +
                    "WHEN NEW.`deleted_at` IS NULL AND EXISTS (" +
                    "SELECT 1 FROM `item_photos` WHERE `item_id` = NEW.`item_id` " +
                    "AND `id` != NEW.`id` AND `photo_hash` = NEW.`photo_hash` " +
                    "AND `deleted_at` IS NULL) " +
                    "BEGIN SELECT RAISE(ABORT, 'duplicate photo hash'); END",
            )
        }
    }

    /**
     * 4 到 5（Issue #269）：新增 item_photos 表，旧单图回填为封面行，
     * 不重建 items、不动搭配与穿着记录；deleted_at 跟随单品。
     */
    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `item_photos` (" +
                    "`id` TEXT NOT NULL, `item_id` TEXT NOT NULL, `photo_hash` TEXT NOT NULL, " +
                    "`sort_order` INTEGER NOT NULL, `is_cover` INTEGER NOT NULL DEFAULT 0, " +
                    "`caption` TEXT, `kind` TEXT NOT NULL DEFAULT 'UNKNOWN', " +
                    "`created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, " +
                    "`deleted_at` INTEGER, `sync_state` TEXT NOT NULL, PRIMARY KEY(`id`))",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_item_photos_item_id` " +
                    "ON `item_photos` (`item_id`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_item_photos_deleted_at` " +
                    "ON `item_photos` (`deleted_at`)",
            )
            createItemPhotoGuards(db)
            db.execSQL(
                "INSERT INTO `item_photos` (`id`, `item_id`, `photo_hash`, `sort_order`, " +
                    "`is_cover`, `caption`, `kind`, `created_at`, `updated_at`, `deleted_at`, " +
                    "`sync_state`) SELECT 'photo-' || `id`, `id`, `photo_hash`, 1000, 1, NULL, " +
                    "'UNKNOWN', `created_at`, `updated_at`, `deleted_at`, `sync_state` FROM `items`",
            )
        }
    }

    /**
     * 5 到 6（Issue #160 治追踪第一片）：新增 intake_jobs / intake_items 两表，
     * 只建新表与索引，不动 items/outfits/wear_records/item_photos，旧数据零损失。
     */
    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `intake_jobs` (" +
                    "`id` TEXT NOT NULL, `source` TEXT NOT NULL, " +
                    "`total_count` INTEGER NOT NULL, `completed_count` INTEGER NOT NULL, " +
                    "`cancelled_at` INTEGER, `created_at` INTEGER NOT NULL, " +
                    "`updated_at` INTEGER NOT NULL, `deleted_at` INTEGER, " +
                    "`sync_state` TEXT NOT NULL, PRIMARY KEY(`id`))",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_intake_jobs_deleted_at` ON `intake_jobs` (`deleted_at`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_intake_jobs_created_at` ON `intake_jobs` (`created_at`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `intake_items` (" +
                    "`id` TEXT NOT NULL, `job_id` TEXT NOT NULL, `photo_hash` TEXT, " +
                    "`status` TEXT NOT NULL, `confidence` REAL, `failure_code` TEXT, " +
                    "`failure_message` TEXT, `attempt_count` INTEGER NOT NULL, " +
                    "`draft_json` TEXT, `saved_item_id` TEXT, " +
                    "`created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, " +
                    "`deleted_at` INTEGER, `sync_state` TEXT NOT NULL, PRIMARY KEY(`id`))",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_intake_items_job_id` ON `intake_items` (`job_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_intake_items_status` ON `intake_items` (`status`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_intake_items_photo_hash` ON `intake_items` (`photo_hash`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_intake_items_deleted_at` ON `intake_items` (`deleted_at`)")
        }
    }

    /** 暂不参与推荐开关列（Issue #342）：旧单品默认参与推荐。 */
    val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `items` ADD COLUMN " +
                    "`exclude_from_recommendation` INTEGER NOT NULL DEFAULT 0",
            )
        }
    }

    val ALL: Array<Migration> = arrayOf(
        MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5,
        MIGRATION_5_6, MIGRATION_6_7,
    )
}
