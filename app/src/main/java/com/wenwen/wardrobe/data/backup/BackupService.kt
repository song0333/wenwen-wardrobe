package com.wenwen.wardrobe.data.backup

import android.content.Context
import androidx.room.withTransaction
import com.wenwen.wardrobe.data.local.WardrobeDatabase
import com.wenwen.wardrobe.data.local.toDomain
import com.wenwen.wardrobe.data.local.toEntity
import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.ui.theme.ContentFontScale
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/**
 * 备份/恢复/存储/清空的真实执行服务（Issue #88 / #57）。
 *
 * 恢复事务口径（codex 方案评审 P1 修正）：
 * 1. 先全量校验备份包，校验不过原数据不动；
 * 2. 原子写好 undo 包并校验通过，才写恢复日志（PREPARED）；
 * 3. 日志转 APPLYING 后移照片、单事务换三表、按模式应用设置；
 * 4. 写 COMMITTED 后才清理无引用照片并清日志，undo 包保留七天供撤销；
 * 5. 任一步失败或进程被杀，下次启动按日志用 undo 包整包回退，
 *    回退成功并校验后才清日志。清理每日快照不碰 undo 目录。
 */
class BackupService(
    context: Context,
    private val database: WardrobeDatabase,
    private val appVersion: String,
    /**
     * Room 之外仍在用的照片哈希（待确认队列与草稿，Issue #272）：
     * 墓碑文件清理前纳入保留集合；返回 null 表示读不到，
     * 清理失败关闭整轮跳过，不把未知引用当无引用删文件。
     */
    private val protectedPhotoHashes: () -> Set<String>? = { emptySet() },
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val appContext = context.applicationContext
    private val filesDir: File = appContext.filesDir
    private val photoDir = File(filesDir, "photos")
    private val dailySnapshotDir = File(filesDir, "backup-snapshots/daily")
    private val undoDir = File(filesDir, "backup-undo")
    private val stagingDir = File(filesDir, "backup-staging")
    private val undoFile = File(undoDir, "undo-restore.${BackupArchive.FILE_EXTENSION}")
    private val journalFile = File(undoDir, "restore-journal.json")

    private val settingsPrefs =
        appContext.getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)
    private val likedPrefs =
        appContext.getSharedPreferences(LIKED_PREFS, Context.MODE_PRIVATE)
    private val metaPrefs =
        appContext.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)

    private val mutex = Mutex()
    private var pending: PendingRestore? = null

    private data class PendingRestore(
        val parsed: ParsedBackup,
        val localFingerprint: String,
        val conflicts: List<BackupConflictInfo>,
        val overwriteClearCount: Int,
    )

    data class RestorePreview(
        val manifest: BackupManifestInfo,
        val conflicts: List<BackupConflictInfo>,
        val overwriteClearCount: Int,
        val aliveItemCount: Int,
    )

    data class RestoreResult(
        val aliveItemCount: Int,
        val outfitCount: Int,
        val keptLocalConflicts: Int,
        val appliedSettings: BackupSettings?,
    )

    data class StorageBytes(
        val photoBytes: Long,
        val dataBytes: Long,
        val snapshotBytes: Long,
        val dailySnapshotBytes: Long,
    )

    // ---- 读取当前数据与设置 ----

    suspend fun loadData(): WardrobeData {
        val photosByItem = database.itemPhotoDao().getAllIncludingDeleted()
            .groupBy { it.itemId }
        return WardrobeData(
            items = database.itemDao().getAllIncludingDeleted().map { entity ->
                entity.toDomain().copy(
                    photos = photosByItem[entity.id].orEmpty().map { it.toDomain() },
                )
            },
        outfits = database.outfitDao().getAllIncludingDeleted().map { it.toDomain() },
            wearRecords = database.wearRecordDao().getAllIncludingDeleted()
                .map { it.toDomain() },
        )
    }

    fun loadSettings(): BackupSettings = BackupSettings(
        appearance = settingsPrefs.getString(KEY_APPEARANCE, "system") ?: "system",
        dailyReminder = settingsPrefs.getBoolean(KEY_REMINDER, true),
        reminderHour = settingsPrefs.getInt(KEY_REMINDER_HOUR, 7),
        reminderMinute = settingsPrefs.getInt(KEY_REMINDER_MINUTE, 30),
        backupReminderInApp = settingsPrefs.getBoolean(KEY_BACKUP_REMINDER_IN_APP, true),
        notifyUpdateAvailable = settingsPrefs.getBoolean(KEY_NOTIFY_UPDATE, true),
        notifyBackup = settingsPrefs.getBoolean(KEY_NOTIFY_BACKUP, false),
        reduceMotionManual = settingsPrefs.getBoolean(KEY_REDUCE_MOTION, false),
        contentFontScalePercent = ContentFontScale.normalizePercent(
            settingsPrefs.getInt(KEY_CONTENT_FONT_SCALE, ContentFontScale.DEFAULT_PERCENT),
        ),
        bottomBarStyle = settingsPrefs.getString(KEY_BOTTOM_BAR_STYLE, null)
            ?.takeIf { it == "glass" || it == "solid" } ?: "solid",
        likedItemIds = likedPrefs.getStringSet(KEY_LIKED_IDS, emptySet())?.toSet()
            ?: emptySet(),
    )

    fun lastBackupAtMillis(): Long? =
        metaPrefs.getLong(KEY_LAST_BACKUP_AT, 0L).takeIf { it > 0L }

    /** 超 30 天或从没备份且录入满 30 件，显示小红点。 */
    fun backupOverdue(aliveItemCount: Int): Boolean {
        val last = lastBackupAtMillis()
        return if (last == null) {
            aliveItemCount >= 30
        } else {
            clock() - last > OVERDUE_MILLIS
        }
    }

    // ---- 导出 ----

    /**
     * 写备份包到调用方打开的流。调用方关闭流成功后调 [markExported]，
     * 写失败或用户取消都不记上次备份时间。
     */
    suspend fun exportTo(output: OutputStream): BackupManifestInfo = mutex.withLock {
        BackupArchive.write(
            output = output,
            data = loadData(),
            settings = loadSettings(),
            photoDir = photoDir,
            appVersion = appVersion,
            exportedAtMillis = clock(),
        )
    }

    fun markExported(atMillis: Long) {
        metaPrefs.edit().putLong(KEY_LAST_BACKUP_AT, atMillis).apply()
    }

    fun exportFileName(atMillis: Long = clock()): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.CHINA).format(Date(atMillis))
        return "文文衣橱备份-$stamp.${BackupArchive.FILE_EXTENSION}"
    }

    // ---- 恢复：校验预览 ----

    /**
     * 复制用户选的文件到暂存、全量校验、算冲突预览。
     * 校验失败抛 [BackupException]，原数据不动，暂存清理。
     */
    suspend fun prepareRestore(input: InputStream): RestorePreview = mutex.withLock {
        clearStaging()
        stagingDir.mkdirs()
        val packageFile = File(stagingDir, "picked.${BackupArchive.FILE_EXTENSION}")
        try {
            copyWithCap(input, packageFile, MAX_PACKAGE_BYTES)
            val stagingPhotos = File(stagingDir, "photos")
            val parsed = BackupArchive.read(packageFile, stagingPhotos)
            val local = loadData()
            val conflicts = BackupMerge.conflicts(local, parsed.data, parsed.manifest.formatVersion)
            pending = PendingRestore(
                parsed = parsed,
                localFingerprint = fingerprint(local),
                conflicts = conflicts,
                overwriteClearCount = local.aliveItemCount,
            )
            RestorePreview(
                manifest = parsed.manifest,
                conflicts = conflicts,
                overwriteClearCount = local.aliveItemCount,
                aliveItemCount = parsed.data.aliveItemCount,
            )
        } catch (e: BackupException) {
            pending = null
            clearStaging()
            throw e
        } catch (e: IOException) {
            pending = null
            clearStaging()
            throw BackupException.IoFailed("读不了选中的文件")
        }
    }

    fun cancelPreview() {
        pending = null
        clearStaging()
    }

    fun hasPendingPreview(): Boolean = pending != null

    // ---- 恢复：应用 ----

    suspend fun applyMerge(choices: Map<String, BackupConflictChoice>): RestoreResult =
        mutex.withLock {
            val current = pending ?: throw BackupException.IoFailed("还没有选择备份文件")
            val local = loadData()
            if (fingerprint(local) != current.localFingerprint) {
                throw BackupException.LocalChanged()
            }
            val merged = BackupMerge.merge(
                local, current.parsed.data, choices,
                current.parsed.manifest.formatVersion,
            )
            val keptLocal = current.conflicts.count { conflict ->
                (choices[conflict.key] ?: conflict.defaultChoice) ==
                    BackupConflictChoice.KEEP_LOCAL
            }
            applyWithJournal(
                targetData = merged,
                targetSettings = null,
                stagingPhotoDir = current.parsed.stagingPhotoDir,
                mode = MODE_MERGE,
            )
            pending = null
            clearStaging()
            RestoreResult(
                aliveItemCount = merged.aliveItemCount,
                outfitCount = merged.outfits.count { it.deletedAt == null },
                keptLocalConflicts = keptLocal,
                appliedSettings = null,
            )
        }

    suspend fun applyOverwrite(): RestoreResult = mutex.withLock {
        val current = pending ?: throw BackupException.IoFailed("还没有选择备份文件")
        val local = loadData()
        if (fingerprint(local) != current.localFingerprint) {
            throw BackupException.LocalChanged()
        }
        applyWithJournal(
            targetData = current.parsed.data,
            targetSettings = current.parsed.settings,
            stagingPhotoDir = current.parsed.stagingPhotoDir,
            mode = MODE_OVERWRITE,
        )
        pending = null
        clearStaging()
        RestoreResult(
            aliveItemCount = current.parsed.data.aliveItemCount,
            outfitCount = current.parsed.data.outfits.count { it.deletedAt == null },
            keptLocalConflicts = 0,
            appliedSettings = current.parsed.settings,
        )
    }

    /** 七天内撤销上次恢复：用 undo 包覆盖回去，成功后消费 undo 包。 */
    suspend fun undoRestore(): RestoreResult = mutex.withLock {
        pending = null
        if (!undoAvailable()) throw BackupException.IoFailed("没有可撤销的恢复")
        val stagingPhotos = File(stagingDir, "undo-photos")
        clearStaging()
        val parsed = BackupArchive.read(undoFile, stagingPhotos)
        // 撤销本身也走日志：中途被杀时启动回退重放 undo 包，结果一致。
        writeJournal(PHASE_APPLYING, MODE_UNDO, emptyList())
        try {
            moveStagingPhotos(stagingPhotos)
            replaceAllData(parsed.data)
            applySettings(parsed.settings)
            writeJournal(PHASE_COMMITTED, MODE_UNDO, emptyList())
        } catch (e: Exception) {
            // 日志保留，启动恢复会重放；本次先如实报错。
            throw BackupException.IoFailed("撤销没完成，重新打开应用会自动处理")
        }
        pruneUnreferencedPhotos(parsed.data)
        journalFile.delete()
        undoFile.delete()
        clearStaging()
        RestoreResult(
            aliveItemCount = parsed.data.aliveItemCount,
            outfitCount = parsed.data.outfits.count { it.deletedAt == null },
            keptLocalConflicts = 0,
            appliedSettings = parsed.settings,
        )
    }

    fun undoAvailable(): Boolean =
        undoFile.isFile && clock() - undoFile.lastModified() <= UNDO_WINDOW_MILLIS

    /**
     * 启动/进设置时调用：有未完成恢复日志就整包回退；
     * 已提交日志只清理；过期 undo 删除。返回要提示用户的话，无事返回 null。
     */
    suspend fun recoverIfNeeded(): String? = mutex.withLock {
        pending = null
        // 有未完成日志时 undo 是回退源，过期也不许先删；无日志才清过期 undo。
        if (!journalFile.isFile) {
            if (!undoAvailable() && undoFile.isFile) undoFile.delete()
            return@withLock null
        }
        val journal = runCatching { JSONObject(journalFile.readText()) }.getOrNull()
        val phase = journal?.optString("phase")
        val mode = journal?.optString("mode")
        if (phase == PHASE_COMMITTED) {
            journalFile.delete()
            return@withLock null
        }
        if (!undoFile.isFile) {
            journalFile.delete()
            return@withLock "上次恢复没完成，临时备份不在了，数据保持恢复前状态请核对。"
        }
        // 回退/重放 undo 包：覆盖模式与撤销模式目标都是 undo 包内容。
        val stagingPhotos = File(stagingDir, "recover-photos")
        clearStaging()
        val parsed = try {
            BackupArchive.read(undoFile, stagingPhotos)
        } catch (e: BackupException) {
            return@withLock "上次恢复没完成，临时备份校验没通过，数据请核对。"
        }
        writeJournal(PHASE_ROLLING_BACK, mode ?: MODE_OVERWRITE, emptyList())
        moveStagingPhotos(stagingPhotos)
        replaceAllData(parsed.data)
        applySettings(parsed.settings)
        pruneUnreferencedPhotos(parsed.data)
        journalFile.delete()
        clearStaging()
        if (mode == MODE_UNDO) {
            undoFile.delete()
            "上次撤销恢复没完成，已自动处理完。"
        } else {
            "上次恢复没完成，已自动回退到恢复前的数据。"
        }
    }

    private suspend fun applyWithJournal(
        targetData: WardrobeData,
        targetSettings: BackupSettings?,
        stagingPhotoDir: File?,
        mode: String,
    ) {
        // 空间预估：暂存照片已占一份，undo 包再占一份当前照片。
        val needed = dirBytes(photoDir) + (stagingPhotoDir?.let { dirBytes(it) } ?: 0L)
        val available = filesDir.usableSpace
        if (available in 1 until needed) {
            throw BackupException.NotEnoughSpace(needed, available)
        }
        writeUndoPackage()
        // undo 包校验通过才写日志，日志存在必有可用回退源。
        BackupArchive.read(undoFile)
        writeJournal(PHASE_PREPARED, mode, emptyList())
        try {
            writeJournal(PHASE_APPLYING, mode, emptyList())
            val created = moveStagingPhotos(stagingPhotoDir)
            writeJournal(PHASE_APPLYING, mode, created)
            replaceAllData(targetData)
            targetSettings?.let { applySettings(it) }
            writeJournal(PHASE_COMMITTED, mode, created)
        } catch (e: Exception) {
            // 进程内失败立刻整包回退；回退也失败则保留日志等启动重试。
            val rolledBack = runCatching { rollbackFromUndo() }.isSuccess
            if (rolledBack) {
                journalFile.delete()
                throw BackupException.IoFailed("恢复没完成，已回退到恢复前的数据")
            }
            throw BackupException.IoFailed("恢复没完成，重新打开应用会自动回退")
        }
        pruneUnreferencedPhotos(targetData)
        journalFile.delete()
    }

    private suspend fun rollbackFromUndo() {
        val stagingPhotos = File(stagingDir, "rollback-photos")
        val parsed = BackupArchive.read(undoFile, stagingPhotos)
        writeJournal(PHASE_ROLLING_BACK, MODE_OVERWRITE, emptyList())
        moveStagingPhotos(stagingPhotos)
        replaceAllData(parsed.data)
        applySettings(parsed.settings)
        pruneUnreferencedPhotos(parsed.data)
    }

    private suspend fun writeUndoPackage() {
        undoDir.mkdirs()
        val temp = File(undoDir, "undo-temp.${BackupArchive.FILE_EXTENSION}")
        temp.outputStream().use { output ->
            BackupArchive.write(
                output = output,
                data = loadData(),
                settings = loadSettings(),
                photoDir = photoDir,
                appVersion = appVersion,
                exportedAtMillis = clock(),
            )
        }
        if (undoFile.exists()) undoFile.delete()
        if (!temp.renameTo(undoFile)) {
            temp.delete()
            throw BackupException.IoFailed("临时备份没写上")
        }
        undoFile.setLastModified(clock())
    }

    private fun writeJournal(phase: String, mode: String, createdPhotos: List<String>) {
        undoDir.mkdirs()
        val json = JSONObject()
            .put("phase", phase)
            .put("mode", mode)
            .put("startedAtMillis", clock())
            .put("createdPhotos", JSONArray(createdPhotos))
        val temp = File(undoDir, "restore-journal-temp.json")
        temp.writeText(json.toString())
        if (journalFile.exists()) journalFile.delete()
        if (!temp.renameTo(journalFile)) {
            temp.delete()
            throw BackupException.IoFailed("恢复日志没写上")
        }
    }

    /** 暂存照片移入照片目录，同名跳过；返回这次新建的文件名。 */
    private fun moveStagingPhotos(stagingPhotoDir: File?): List<String> {
        if (stagingPhotoDir == null || !stagingPhotoDir.isDirectory) return emptyList()
        photoDir.mkdirs()
        val created = mutableListOf<String>()
        stagingPhotoDir.listFiles()?.forEach { staged ->
            if (!BackupArchive.isPhotoName(staged.name)) return@forEach
            val target = File(photoDir, staged.name)
            if (target.isFile && target.length() > 0) return@forEach
            val temp = File(photoDir, ".tmp-${staged.name}")
            staged.inputStream().use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
            }
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.delete()
                throw IOException("照片落位失败 ${staged.name}")
            }
            created += staged.name
        }
        return created
    }

    private suspend fun replaceAllData(data: WardrobeData) {
        database.withTransaction {
            database.wearRecordDao().deleteAll()
            database.outfitDao().deleteAll()
            database.itemPhotoDao().deleteAll()
            database.itemDao().deleteAll()
            data.items.forEach { item ->
                database.itemDao().upsert(item.toEntity())
                // 照片组同步（Issue #269）：备份带 photos 用其全量，
                // 旧备份只有封面哈希时回填一行封面，恢复不丢封面不变量。
                val rows = item.photos.ifEmpty {
                    listOf(
                        ItemPhoto(
                            id = "photo-" + item.id, itemId = item.id,
                            photoHash = item.photoHash, sortOrder = 1000, isCover = true,
                            createdAt = item.createdAt, updatedAt = item.updatedAt,
                            deletedAt = item.deletedAt, syncState = item.syncState,
                        ),
                    )
                }
                rows.forEach { database.itemPhotoDao().upsert(it.copy(itemId = item.id).toEntity()) }
            }
            data.outfits.forEach { database.outfitDao().upsert(it.toEntity()) }
            data.wearRecords.forEach { database.wearRecordDao().upsert(it.toEntity()) }
        }
    }

    private fun applySettings(settings: BackupSettings) {
        settingsPrefs.edit()
            .putString(KEY_APPEARANCE, settings.appearance)
            .putBoolean(KEY_REMINDER, settings.dailyReminder)
            .putInt(KEY_REMINDER_HOUR, settings.reminderHour)
            .putInt(KEY_REMINDER_MINUTE, settings.reminderMinute)
            .putBoolean(KEY_BACKUP_REMINDER_IN_APP, settings.backupReminderInApp)
            .putBoolean(KEY_NOTIFY_UPDATE, settings.notifyUpdateAvailable)
            .putBoolean(KEY_NOTIFY_BACKUP, settings.notifyBackup)
            .putBoolean(KEY_REDUCE_MOTION, settings.reduceMotionManual)
            .apply {
                settings.contentFontScalePercent?.let {
                    putInt(KEY_CONTENT_FONT_SCALE, ContentFontScale.normalizePercent(it))
                }
                settings.bottomBarStyle?.let {
                    putString(KEY_BOTTOM_BAR_STYLE, it)
                }
            }
            .commit()
        likedPrefs.edit().putStringSet(KEY_LIKED_IDS, settings.likedItemIds).commit()
    }

    /**
     * 只删当前数据不再引用的照片文件；引用中的同名文件不动。
     * 待确认队列与草稿照片不在 Room，纳入保留集合不误删（#272）。
     */
    private fun pruneUnreferencedPhotos(data: WardrobeData) {
        val protectedHashes = protectedPhotoHashes() ?: return
        val referenced = BackupArchive.referencedPhotoNames(data) +
            protectedHashes.flatMap { hash ->
                listOf("main", "list", "thumb").map { tier -> "$hash-$tier.webp" }
            }
        photoDir.listFiles()?.forEach { file ->
            if (BackupArchive.isPhotoName(file.name) && file.name !in referenced) {
                file.delete()
            }
        }
    }

    // ---- 每日快照与存储 ----

    /** 每天首次进设置留一份只数据快照，保留七天。失败不挡设置页。 */
    suspend fun ensureDailySnapshot() {
        mutex.withLock {
            runCatching {
                dailySnapshotDir.mkdirs()
                val day = SimpleDateFormat("yyyyMMdd", Locale.CHINA).format(Date(clock()))
                val today = File(
                    dailySnapshotDir,
                    "snapshot-$day.${BackupArchive.FILE_EXTENSION}",
                )
                if (!today.isFile) {
                    val temp = File(dailySnapshotDir, "snapshot-temp")
                    temp.outputStream().use { output ->
                        BackupArchive.write(
                            output = output,
                            data = loadData(),
                            settings = loadSettings(),
                            photoDir = null,
                            appVersion = appVersion,
                            exportedAtMillis = clock(),
                        )
                    }
                    if (!temp.renameTo(today)) temp.delete()
                }
                val cutoff = clock() - UNDO_WINDOW_MILLIS
                dailySnapshotDir.listFiles()?.forEach { file ->
                    if (file.lastModified() < cutoff) file.delete()
                }
            }
        }
    }

    fun storageBytes(): StorageBytes {
        val dbFile = appContext.getDatabasePath(WardrobeDatabase.NAME)
        val dataBytes = listOf(dbFile, File(dbFile.path + "-wal"), File(dbFile.path + "-shm"))
            .sumOf { if (it.isFile) it.length() else 0L }
        val dailyBytes = dirBytes(dailySnapshotDir)
        return StorageBytes(
            photoBytes = dirBytes(photoDir),
            dataBytes = dataBytes,
            // 快照占用含每日快照与恢复撤销临时备份；清理只清每日快照。
            snapshotBytes = dailyBytes + dirBytes(undoDir),
            dailySnapshotBytes = dailyBytes,
        )
    }

    /** 只清理每日快照，撤销恢复的 undo 包不动。返回实际清掉的字节。 */
    fun cleanDailySnapshots(): Long {
        val before = dirBytes(dailySnapshotDir)
        dailySnapshotDir.listFiles()?.forEach { it.delete() }
        return before - dirBytes(dailySnapshotDir)
    }

    // ---- 回收站 ----

    suspend fun deletedItems() = database.itemDao().getDeleted().map { it.toDomain() }

    suspend fun restoreDeletedItem(id: String) {
        mutex.withLock { database.itemDao().restore(id, clock()) }
    }

    /** 彻底删除回收站单品：删行，照片无其他引用时才删文件。 */
    suspend fun purgeDeletedItem(id: String) {
        mutex.withLock {
            val item = database.itemDao().getByIdIncludingDeleted(id) ?: return@withLock
            if (item.deletedAt == null) return@withLock
            database.withTransaction {
                database.itemPhotoDao().deleteForItem(id)
                database.itemDao().deleteRow(id)
            }
            pruneUnreferencedPhotos(loadData())
        }
    }

    /**
     * 超过三十天的已删除单品自动彻底删除。返回清掉件数。
     * 顺带清理超三十天的已删照片墓碑行（Issue #272）：删图先软删
     * 保留撤销与备份恢复窗口，超期后删行，文件按引用计数决定去留，
     * 同哈希仍被其他单品、封面缓存、抠图或试穿图引用时不删文件。
     * 不认识的孤儿文件不自动批量删，避免误删待确认队列照片。
     */
    suspend fun purgeExpiredDeleted(): Int = mutex.withLock {
        // 待确认保护集合读不到：整轮清理失败关闭，下次启动重试，
        // 过期单品与照片墓碑都不动（Issue #272 终审 P1）。
        val protectedHashes = protectedPhotoHashes() ?: return@withLock 0
        val cutoff = clock() - RECYCLE_WINDOW_MILLIS
        val expired = database.itemDao().getDeleted().filter {
            (it.deletedAt ?: Long.MAX_VALUE) < cutoff
        }
        val expiredPhotos = database.itemPhotoDao().getAllIncludingDeleted()
            .filter { (it.deletedAt ?: Long.MAX_VALUE) < cutoff }
        database.withTransaction {
            expired.forEach {
                database.itemPhotoDao().deleteForItem(it.id)
                database.itemDao().deleteRow(it.id)
            }
            expiredPhotos.forEach { database.itemPhotoDao().deleteRow(it.id) }
        }
        if (expired.isNotEmpty()) pruneUnreferencedPhotos(loadData())
        if (expiredPhotos.isNotEmpty()) {
            val referenced = BackupArchive.referencedPhotoNames(loadData()) +
                protectedHashes.flatMap { hash ->
                    listOf("main", "list", "thumb").map { tier -> "$hash-$tier.webp" }
                }
            expiredPhotos.map { it.photoHash }.distinct().forEach { hash ->
                listOf("main", "list", "thumb").forEach { tier ->
                    val name = "$hash-$tier.webp"
                    if (name !in referenced) File(photoDir, name).delete()
                }
            }
        }
        expired.size
    }

    // ---- 隐私：清空 ----

    /**
     * 清空全部数据：三表、照片、每日快照、undo 与日志、暂存、
     * 喜欢、收藏/喜欢移除记录、上次备份记录，以及退役的旧版
     * 身高体重偏好（body-info，Issue #132 后不再写入，旧数据不留存）。
     * 保留外观与提醒等界面偏好。
     * 先事务删库再删文件；文件没删干净返回提示，可重试（幂等）。
     */
    suspend fun clearAllData(): String? = mutex.withLock {
        pending = null
        database.withTransaction {
            database.wearRecordDao().deleteAll()
            database.outfitDao().deleteAll()
            database.itemPhotoDao().deleteAll()
            database.itemDao().deleteAll()
        }
        var leftover = 0
        listOf(photoDir, dailySnapshotDir, undoDir, stagingDir).forEach { dir ->
            // 递归删子目录（暂存照片、快照子目录），删不掉的计数如实报告。
            dir.walkBottomUp().forEach { file ->
                if (file != dir && !file.delete()) leftover++
            }
        }
        likedPrefs.edit().clear().commit()
        appContext.getSharedPreferences(OUTFIT_LISTS_PREFS, Context.MODE_PRIVATE)
            .edit().clear().commit()
        // 今日左右滑喜好信号一并清掉（Issue #137），不留存。
        appContext.getSharedPreferences(TODAY_PREFERENCE_PREFS, Context.MODE_PRIVATE)
            .edit().clear().commit()
        clearLegacyBodyInfoPrefs(appContext)
        metaPrefs.edit().remove(KEY_LAST_BACKUP_AT).commit()
        if (leftover > 0) {
            "数据已清空，有 $leftover 个文件没删掉，再点一次清空重试。"
        } else {
            null
        }
    }

    // ---- 工具 ----

    private fun clearStaging() {
        stagingDir.listFiles()?.forEach { file ->
            if (file.isDirectory) {
                file.listFiles()?.forEach { it.delete() }
            }
            file.delete()
        }
    }

    private fun copyWithCap(input: InputStream, target: File, capBytes: Long) {
        var total = 0L
        input.use { source ->
            target.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = source.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > capBytes) {
                        throw BackupException.Corrupt("备份文件太大")
                    }
                    output.write(buffer, 0, read)
                }
            }
        }
    }

    private fun dirBytes(dir: File): Long =
        dir.listFiles()?.sumOf { file ->
            if (file.isDirectory) dirBytes(file) else file.length()
        } ?: 0L

    /** 预览指纹：预览后本机数据变了就拒绝应用，要求重新预览。 */
    private fun fingerprint(data: WardrobeData): String {
        val digest = MessageDigest.getInstance("SHA-256")
        fun add(rows: List<String>) {
            rows.sorted().forEach { digest.update(it.toByteArray(Charsets.UTF_8)) }
        }
        add(data.items.map { "i:${it.id}:${it.updatedAt}:${it.deletedAt}" })
        add(data.outfits.map { "o:${it.id}:${it.updatedAt}:${it.deletedAt}" })
        add(data.wearRecords.map { "w:${it.id}:${it.updatedAt}:${it.deletedAt}" })
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        // 偏好键与宿主/LikedPrefs 现行键一致，改键须同步。
        const val SETTINGS_PREFS = "settings-ui"
        const val LIKED_PREFS = "liked-items"
        const val META_PREFS = "backup-meta"

        /** 收藏/喜欢移除记录偏好，与宿主 RemovedOutfitPrefs 同名，改名须同步。 */
        const val OUTFIT_LISTS_PREFS = "outfit-lists"

        /** 今日左右滑喜好偏好，与 TodayPreferenceStore 同名，改名须同步。 */
        const val TODAY_PREFERENCE_PREFS = "today-preference"

        /** 退役的旧版身高体重偏好（11 尺码建议已删，Issue #132），只清不写。 */
        const val LEGACY_BODY_PREFS = "body-info"

        /**
         * 清掉旧版身高体重偏好。升级到减法版后启动时清一次，
         * 清空全部数据时也清；退役数据不在本机留存。
         */
        fun clearLegacyBodyInfoPrefs(context: Context) {
            context.applicationContext
                .getSharedPreferences(LEGACY_BODY_PREFS, Context.MODE_PRIVATE)
                .edit().clear().commit()
        }
        const val KEY_APPEARANCE = "appearance"
        const val KEY_REMINDER = "reminder"
        const val KEY_REMINDER_HOUR = "reminder-hour"
        const val KEY_REMINDER_MINUTE = "reminder-minute"
        const val KEY_BACKUP_REMINDER_IN_APP = "backup-reminder-in-app"
        const val KEY_NOTIFY_UPDATE = "notify-update"
        const val KEY_NOTIFY_BACKUP = "notify-backup"
        const val KEY_REDUCE_MOTION = "reduce-motion"
        const val KEY_CONTENT_FONT_SCALE = "content-font-scale-percent"
        const val KEY_BOTTOM_BAR_STYLE = "bottom_bar_style"
        const val KEY_LIKED_IDS = "liked-ids"
        const val KEY_LAST_BACKUP_AT = "last-backup-at"

        private const val MAX_PACKAGE_BYTES = 2L * 1024 * 1024 * 1024
        private const val OVERDUE_MILLIS = 30L * 24 * 60 * 60 * 1000
        private const val UNDO_WINDOW_MILLIS = 7L * 24 * 60 * 60 * 1000
        private const val RECYCLE_WINDOW_MILLIS = 30L * 24 * 60 * 60 * 1000

        private const val PHASE_PREPARED = "prepared"
        private const val PHASE_APPLYING = "applying"
        private const val PHASE_COMMITTED = "committed"
        private const val PHASE_ROLLING_BACK = "rolling-back"
        private const val MODE_MERGE = "merge"
        private const val MODE_OVERWRITE = "overwrite"
        private const val MODE_UNDO = "undo"
    }
}
