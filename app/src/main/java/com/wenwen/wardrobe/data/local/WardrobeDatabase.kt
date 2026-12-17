package com.wenwen.wardrobe.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration

/**
 * 本地库是唯一数据源。版本 1。
 * 表结构改动升版本并在 Migrations 里加迁移步骤，不许删库重建，
 * 所以这里不调 fallbackToDestructiveMigration，缺迁移就报错暴露问题。
 */
@Database(
    entities = [
        ItemEntity::class,
        OutfitEntity::class,
        WearRecordEntity::class,
        WeekPlanEntity::class,
    ],
    version = WardrobeDatabase.VERSION,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class WardrobeDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao
    abstract fun outfitDao(): OutfitDao
    abstract fun wearRecordDao(): WearRecordDao
    abstract fun weekPlanDao(): WeekPlanDao

    companion object {
        const val VERSION = 1
        const val NAME = "wenwen-wardrobe.db"

        fun create(context: Context): WardrobeDatabase =
            Room.databaseBuilder(context.applicationContext, WardrobeDatabase::class.java, NAME)
                .addMigrations(*Migrations.ALL)
                .build()
    }
}

/**
 * 迁移骨架。以后升版本时在这里加 Migration 并登记到 ALL，
 * 迁移只加字段不删字段，旧备份恢复用例保留，迁移测试随版本补。
 * 例：val MIGRATION_1_2 = object : Migration(1, 2) { override fun migrate(db) { ... } }
 */
object Migrations {
    val ALL: Array<Migration> = emptyArray()
}
