package com.wenwen.wardrobe.data.backup

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemStatus
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.PlanStatus
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.SyncState
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WardrobeValidation
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.model.WearSource
import com.wenwen.wardrobe.domain.model.WeekPlanEntry
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * 备份包读写与校验（docs/BACKUP-SETTINGS.md 一、二节）。
 * ZIP 扩展名 .wenwen-backup：manifest.json + data 目录 JSON + photos 目录 +
 * checksums.json（除自身外每文件 SHA-256）。
 * 读取先全量校验后才返回，任一不过整包拒绝，调用方原数据不动。
 */

data class ParsedBackup(
    val manifest: BackupManifestInfo,
    val data: WardrobeData,
    val settings: BackupSettings,
    /** 包内照片文件名集合，形如 <hash>-main.webp。 */
    val photoNames: Set<String>,
    /** 包内照片解压总字节，恢复前算空间用。 */
    val photoBytes: Long,
    /** 照片已解压到的暂存目录；校验时未要求解压为 null。 */
    val stagingPhotoDir: File?,
)

object BackupArchive {
    const val FORMAT_VERSION = 1
    const val FILE_EXTENSION = "wenwen-backup"

    private const val MANIFEST = "manifest.json"
    private const val CHECKSUMS = "checksums.json"
    private const val ITEMS = "data/items.json"
    private const val OUTFITS = "data/outfits.json"
    private const val WEAR = "data/wear-records.json"
    private const val PLANS = "data/week-plans.json"
    private const val SETTINGS = "data/settings.json"
    private val REQUIRED = listOf(MANIFEST, CHECKSUMS, ITEMS, OUTFITS, WEAR, PLANS, SETTINGS)
    private val PHOTO_NAME = Regex("[0-9a-f]{64}-(main|list|thumb|cutout)\\.webp")

    private const val MAX_ENTRIES = 20_000
    private const val MAX_JSON_BYTES = 32L * 1024 * 1024
    private const val MAX_PHOTO_BYTES = 64L * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 2L * 1024 * 1024 * 1024
    private const val MAX_RATIO = 200L

    fun isPhotoName(name: String): Boolean = PHOTO_NAME.matches(name)

    /**
     * 写备份包。photoDir 为空表示只数据快照（每日快照），包内无照片，
     * 这种包只供内部回退，不给用户当恢复包（读取校验会因照片缺失拒绝，
     * 内部回退走 [readInternal]）。
     * 引用了却不在 photoDir 的照片文件直接失败，不写出恢复不了的包。
     */
    fun write(
        output: OutputStream,
        data: WardrobeData,
        settings: BackupSettings,
        photoDir: File?,
        appVersion: String,
        exportedAtMillis: Long,
    ): BackupManifestInfo {
        val photoFiles = if (photoDir == null) {
            emptyList()
        } else {
            referencedPhotoNames(data).map { name ->
                val file = File(photoDir, name)
                if (!file.isFile || file.length() == 0L) {
                    throw BackupException.IoFailed("有衣服照片文件不在本机，备份没写完")
                }
                name to file
            }
        }
        val manifest = BackupManifestInfo(
            formatVersion = FORMAT_VERSION,
            appVersion = appVersion,
            exportedAtMillis = exportedAtMillis,
            itemCount = data.items.size,
            outfitCount = data.outfits.size,
            wearRecordCount = data.wearRecords.size,
            weekPlanCount = data.weekPlans.size,
            photoCount = photoFiles.size,
        )
        val jsonEntries = linkedMapOf(
            MANIFEST to manifestJson(manifest, photoFiles.sumOf { it.second.length() }),
            ITEMS to itemsJson(data.items),
            OUTFITS to outfitsJson(data.outfits),
            WEAR to wearJson(data.wearRecords),
            PLANS to plansJson(data.weekPlans),
            SETTINGS to settingsJson(settings),
        )
        val checksums = JSONObject()
        ZipOutputStream(output.buffered()).use { zip ->
            jsonEntries.forEach { (name, json) ->
                val bytes = json.toString().toByteArray(Charsets.UTF_8)
                checksums.put(name, sha256(bytes))
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            photoFiles.forEach { (name, file) ->
                // 照片本身已压缩，ZIP 用存储模式不重复压。
                val entry = ZipEntry("photos/$name").apply {
                    method = ZipEntry.STORED
                    size = file.length()
                    compressedSize = file.length()
                    crc = crc32(file)
                }
                checksums.put("photos/$name", sha256(file))
                zip.putNextEntry(entry)
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            zip.putNextEntry(ZipEntry(CHECKSUMS))
            zip.write(checksums.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        return manifest
    }

    /**
     * 全量校验后返回。stagingPhotoDir 非空时照片解压到该目录，
     * 校验失败抛 [BackupException]，暂存目录由调用方清理。
     */
    fun read(file: File, stagingPhotoDir: File? = null): ParsedBackup =
        readInternal(file, stagingPhotoDir, requirePhotos = true)

    /** 内部快照读取：每日快照无照片，其余校验与用户恢复包一致。 */
    fun readInternal(file: File, stagingPhotoDir: File? = null): ParsedBackup =
        readInternal(file, stagingPhotoDir, requirePhotos = false)

    private fun readInternal(
        file: File,
        stagingPhotoDir: File?,
        requirePhotos: Boolean,
    ): ParsedBackup {
        val zip = try {
            ZipFile(file)
        } catch (e: IOException) {
            throw BackupException.Corrupt("打不开压缩包")
        }
        zip.use {
            val entries = zip.entries().toList()
            if (entries.size > MAX_ENTRIES) throw BackupException.Corrupt("文件太多")
            val names = entries.map { it.name }
            if (names.distinct().size != names.size) {
                throw BackupException.Corrupt("包里有重名文件")
            }
            var totalBytes = 0L
            entries.forEach { entry ->
                if (entry.isDirectory || !isAllowedEntry(entry.name)) {
                    throw BackupException.Corrupt("包里有不认识的文件 ${entry.name}")
                }
                val cap = if (entry.name.startsWith("photos/")) {
                    MAX_PHOTO_BYTES
                } else {
                    MAX_JSON_BYTES
                }
                if (entry.size < 0 || entry.size > cap) {
                    throw BackupException.Corrupt("${entry.name} 大小不正常")
                }
                if (entry.compressedSize > 0 && entry.size / entry.compressedSize > MAX_RATIO) {
                    throw BackupException.Corrupt("${entry.name} 压缩比不正常")
                }
                totalBytes += entry.size
                if (totalBytes > MAX_TOTAL_BYTES) {
                    throw BackupException.Corrupt("备份包太大")
                }
            }
            REQUIRED.forEach { required ->
                if (required !in names) throw BackupException.Corrupt("缺少 $required")
            }
            val manifest = parseManifest(readJson(zip, MANIFEST))
            if (manifest.formatVersion > FORMAT_VERSION) {
                throw BackupException.TooNew(manifest.formatVersion)
            }
            if (manifest.formatVersion < 1) throw BackupException.Corrupt("格式版本不对")

            val checksums = readJson(zip, CHECKSUMS)
            val expectedNames = names.toSet() - CHECKSUMS
            val checksumNames = checksums.keys().asSequence().toSet()
            if (checksumNames != expectedNames) {
                throw BackupException.Corrupt("校验清单和包内文件对不上")
            }
            var photoBytes = 0L
            val photoNames = mutableSetOf<String>()
            entries.forEach { entry ->
                if (entry.name == CHECKSUMS) return@forEach
                val expected = checksums.optString(entry.name)
                val actual = if (entry.name.startsWith("photos/")) {
                    val photoName = entry.name.removePrefix("photos/")
                    photoNames += photoName
                    photoBytes += entry.size
                    val target = stagingPhotoDir?.let { dir ->
                        dir.mkdirs()
                        File(dir, photoName)
                    }
                    zip.getInputStream(entry).use { input ->
                        if (target == null) {
                            sha256(input)
                        } else {
                            target.outputStream().use { out ->
                                sha256Copy(input, out)
                            }
                        }
                    }
                } else {
                    zip.getInputStream(entry).use { sha256(it) }
                }
                if (actual != expected) {
                    throw BackupException.Corrupt("${entry.name} 校验没通过")
                }
            }

            val data = WardrobeData(
                items = parseItems(readJsonArray(zip, ITEMS)),
                outfits = parseOutfits(readJsonArray(zip, OUTFITS)),
                wearRecords = parseWear(readJsonArray(zip, WEAR)),
                weekPlans = parsePlans(readJsonArray(zip, PLANS)),
            )
            val settings = parseSettings(readJson(zip, SETTINGS))
            if (manifest.itemCount != data.items.size ||
                manifest.outfitCount != data.outfits.size ||
                manifest.wearRecordCount != data.wearRecords.size ||
                manifest.weekPlanCount != data.weekPlans.size ||
                manifest.photoCount != photoNames.size
            ) {
                throw BackupException.Corrupt("清单条数和实际数据对不上")
            }
            validateData(data, if (requirePhotos) photoNames else null)
            return ParsedBackup(manifest, data, settings, photoNames, photoBytes, stagingPhotoDir)
        }
    }

    private fun isAllowedEntry(name: String): Boolean =
        name in REQUIRED ||
            (name.startsWith("photos/") && isPhotoName(name.removePrefix("photos/")))

    /** 数据引用的全部照片文件名：单品三档加抠图、搭配试穿图主图。 */
    fun referencedPhotoNames(data: WardrobeData): Set<String> {
        val names = mutableSetOf<String>()
        data.items.forEach { item ->
            listOf("main", "list", "thumb").forEach { tier ->
                names += "${item.photoHash}-$tier.webp"
            }
            item.cutoutHash?.let { names += "$it-cutout.webp" }
        }
        data.outfits.forEach { outfit ->
            outfit.tryOnPhotoHash?.let { names += "$it-main.webp" }
        }
        return names
    }

    private fun validateData(data: WardrobeData, photoNames: Set<String>?) {
        fun <T> uniqueIds(rows: List<T>, id: (T) -> String, what: String) {
            val ids = rows.map(id)
            if (ids.any { it.isBlank() } || ids.distinct().size != ids.size) {
                throw BackupException.Corrupt("$what 有空 id 或重复 id")
            }
        }
        uniqueIds(data.items, { it.id }, "单品")
        uniqueIds(data.outfits, { it.id }, "搭配")
        uniqueIds(data.wearRecords, { it.id }, "穿着记录")
        uniqueIds(data.weekPlans, { it.id }, "周计划")
        try {
            data.items.forEach { WardrobeValidation.validateItem(it) }
            data.outfits.forEach { WardrobeValidation.validateOutfit(it) }
            data.wearRecords.forEach { WardrobeValidation.validateWearRecord(it) }
            data.weekPlans.forEach { WardrobeValidation.validateWeekPlanEntry(it) }
        } catch (e: IllegalArgumentException) {
            throw BackupException.Corrupt(e.message ?: "数据字段不合规")
        }
        val itemIds = data.items.map { it.id }.toSet()
        val outfitIds = data.outfits.map { it.id }.toSet()
        data.outfits.forEach { outfit ->
            if (!itemIds.containsAll(outfit.itemIds)) {
                throw BackupException.Corrupt("搭配引用了不存在的单品")
            }
        }
        data.wearRecords.forEach { record ->
            if (record.itemId !in itemIds ||
                (record.outfitId != null && record.outfitId !in outfitIds)
            ) {
                throw BackupException.Corrupt("穿着记录引用了不存在的数据")
            }
        }
        data.weekPlans.forEach { plan ->
            if (plan.outfitId !in outfitIds) {
                throw BackupException.Corrupt("周计划引用了不存在的搭配")
            }
        }
        val alivePlanDates = data.weekPlans.filter { it.deletedAt == null }.map { it.planDate }
        if (alivePlanDates.distinct().size != alivePlanDates.size) {
            throw BackupException.Corrupt("同一天有多条周计划")
        }
        if (photoNames != null) {
            val missing = referencedPhotoNames(data) - photoNames
            if (missing.isNotEmpty()) {
                throw BackupException.Corrupt("有 ${missing.size} 张衣服照片不在备份包里")
            }
        }
    }

    // ---- JSON 写 ----

    private fun manifestJson(manifest: BackupManifestInfo, photoBytes: Long) = JSONObject()
        .put("backupFormatVersion", manifest.formatVersion)
        .put("appVersion", manifest.appVersion)
        .put("exportedAtMillis", manifest.exportedAtMillis)
        .put("itemCount", manifest.itemCount)
        .put("outfitCount", manifest.outfitCount)
        .put("wearRecordCount", manifest.wearRecordCount)
        .put("weekPlanCount", manifest.weekPlanCount)
        .put("photoCount", manifest.photoCount)
        .put("photoBytes", photoBytes)

    private fun itemsJson(items: List<WardrobeItem>): JSONArray {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("name", item.name)
                    .put("category", item.category.name)
                    .put("colorName", item.colorName ?: JSONObject.NULL)
                    .put("colorHex", item.colorHex ?: JSONObject.NULL)
                    .put("seasons", JSONArray(item.seasons.map { it.name }))
                    .put("status", item.status.name)
                    .put("photoHash", item.photoHash)
                    .put("cutoutHash", item.cutoutHash ?: JSONObject.NULL)
                    .put("tags", JSONArray(item.tags))
                    .put("wearCount", item.wearCount)
                    .put("lastWornAt", item.lastWornAt ?: JSONObject.NULL)
                    .put("storageLocation", item.storageLocation ?: JSONObject.NULL)
                    .put("note", item.note ?: JSONObject.NULL)
                    .put("createdAt", item.createdAt)
                    .put("updatedAt", item.updatedAt)
                    .put("deletedAt", item.deletedAt ?: JSONObject.NULL)
                    .put("syncState", item.syncState.name),
            )
        }
        return array
    }

    private fun outfitsJson(outfits: List<Outfit>): JSONArray {
        val array = JSONArray()
        outfits.forEach { outfit ->
            array.put(
                JSONObject()
                    .put("id", outfit.id)
                    .put("name", outfit.name)
                    .put("itemIds", JSONArray(outfit.itemIds))
                    .put("lockedItemIds", JSONArray(outfit.lockedItemIds))
                    .put("aiReason", outfit.aiReason ?: JSONObject.NULL)
                    .put("tryOnPhotoHash", outfit.tryOnPhotoHash ?: JSONObject.NULL)
                    .put("createdAt", outfit.createdAt)
                    .put("updatedAt", outfit.updatedAt)
                    .put("deletedAt", outfit.deletedAt ?: JSONObject.NULL)
                    .put("syncState", outfit.syncState.name),
            )
        }
        return array
    }

    private fun wearJson(records: List<WearRecord>): JSONArray {
        val array = JSONArray()
        records.forEach { record ->
            array.put(
                JSONObject()
                    .put("id", record.id)
                    .put("itemId", record.itemId)
                    .put("outfitId", record.outfitId ?: JSONObject.NULL)
                    .put("wornDate", record.wornDate)
                    .put("source", record.source.name)
                    .put("createdAt", record.createdAt)
                    .put("updatedAt", record.updatedAt)
                    .put("deletedAt", record.deletedAt ?: JSONObject.NULL)
                    .put("syncState", record.syncState.name),
            )
        }
        return array
    }

    private fun plansJson(plans: List<WeekPlanEntry>): JSONArray {
        val array = JSONArray()
        plans.forEach { plan ->
            array.put(
                JSONObject()
                    .put("id", plan.id)
                    .put("planDate", plan.planDate)
                    .put("outfitId", plan.outfitId)
                    .put("status", plan.status.name)
                    .put("createdAt", plan.createdAt)
                    .put("updatedAt", plan.updatedAt)
                    .put("deletedAt", plan.deletedAt ?: JSONObject.NULL)
                    .put("syncState", plan.syncState.name),
            )
        }
        return array
    }

    private fun settingsJson(settings: BackupSettings) = JSONObject()
        .put("appearance", settings.appearance)
        .put("dailyReminder", settings.dailyReminder)
        .put("reminderHour", settings.reminderHour)
        .put("reminderMinute", settings.reminderMinute)
        .put("backupReminderInApp", settings.backupReminderInApp)
        .put("notifyUpdateAvailable", settings.notifyUpdateAvailable)
        .put("notifyBackup", settings.notifyBackup)
        .put("reduceMotionManual", settings.reduceMotionManual)
        .put("bodyHeightCm", settings.bodyHeightCm ?: JSONObject.NULL)
        .put("bodyWeightKg", settings.bodyWeightKg ?: JSONObject.NULL)
        .put("likedItemIds", JSONArray(settings.likedItemIds.sorted()))

    // ---- JSON 读 ----

    private fun readJson(zip: ZipFile, name: String): JSONObject = try {
        JSONObject(readText(zip, name))
    } catch (e: JSONException) {
        throw BackupException.Corrupt("$name 不是合法 JSON")
    }

    private fun readJsonArray(zip: ZipFile, name: String): JSONArray = try {
        JSONArray(readText(zip, name))
    } catch (e: JSONException) {
        throw BackupException.Corrupt("$name 不是合法 JSON")
    }

    private fun readText(zip: ZipFile, name: String): String {
        val entry = zip.getEntry(name) ?: throw BackupException.Corrupt("缺少 $name")
        return zip.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) }
    }

    private fun parseManifest(json: JSONObject): BackupManifestInfo = try {
        BackupManifestInfo(
            formatVersion = json.getInt("backupFormatVersion"),
            appVersion = json.optString("appVersion"),
            exportedAtMillis = json.getLong("exportedAtMillis"),
            itemCount = json.getInt("itemCount"),
            outfitCount = json.getInt("outfitCount"),
            wearRecordCount = json.getInt("wearRecordCount"),
            weekPlanCount = json.getInt("weekPlanCount"),
            photoCount = json.getInt("photoCount"),
        )
    } catch (e: JSONException) {
        throw BackupException.Corrupt("备份清单不完整")
    }

    private fun parseItems(array: JSONArray): List<WardrobeItem> =
        (0 until array.length()).map { index ->
            val json = array.optJSONObject(index)
                ?: throw BackupException.Corrupt("单品数据格式不对")
            try {
                WardrobeItem(
                    id = json.getString("id"),
                    name = json.getString("name"),
                    category = enumValue<Category>(json.getString("category")),
                    colorName = json.optNullableString("colorName"),
                    colorHex = json.optNullableString("colorHex"),
                    seasons = json.getJSONArray("seasons").strings()
                        .map { enumValue<Season>(it) },
                    status = enumValue<ItemStatus>(json.getString("status")),
                    photoHash = json.getString("photoHash"),
                    cutoutHash = json.optNullableString("cutoutHash"),
                    tags = json.getJSONArray("tags").strings(),
                    wearCount = json.getInt("wearCount"),
                    lastWornAt = json.optNullableLong("lastWornAt"),
                    storageLocation = json.optNullableString("storageLocation"),
                    note = json.optNullableString("note"),
                    createdAt = json.getLong("createdAt"),
                    updatedAt = json.getLong("updatedAt"),
                    deletedAt = json.optNullableLong("deletedAt"),
                    syncState = enumValue<SyncState>(json.optString("syncState", "SYNCED")),
                )
            } catch (e: JSONException) {
                throw BackupException.Corrupt("单品数据不完整")
            }
        }

    private fun parseOutfits(array: JSONArray): List<Outfit> =
        (0 until array.length()).map { index ->
            val json = array.optJSONObject(index)
                ?: throw BackupException.Corrupt("搭配数据格式不对")
            try {
                Outfit(
                    id = json.getString("id"),
                    name = json.getString("name"),
                    itemIds = json.getJSONArray("itemIds").strings(),
                    lockedItemIds = json.optJSONArray("lockedItemIds")?.strings()
                        ?: emptyList(),
                    aiReason = json.optNullableString("aiReason"),
                    tryOnPhotoHash = json.optNullableString("tryOnPhotoHash"),
                    createdAt = json.getLong("createdAt"),
                    updatedAt = json.getLong("updatedAt"),
                    deletedAt = json.optNullableLong("deletedAt"),
                    syncState = enumValue<SyncState>(json.optString("syncState", "SYNCED")),
                )
            } catch (e: JSONException) {
                throw BackupException.Corrupt("搭配数据不完整")
            }
        }

    private fun parseWear(array: JSONArray): List<WearRecord> =
        (0 until array.length()).map { index ->
            val json = array.optJSONObject(index)
                ?: throw BackupException.Corrupt("穿着记录格式不对")
            try {
                WearRecord(
                    id = json.getString("id"),
                    itemId = json.getString("itemId"),
                    outfitId = json.optNullableString("outfitId"),
                    wornDate = json.getLong("wornDate"),
                    source = enumValue<WearSource>(json.getString("source")),
                    createdAt = json.getLong("createdAt"),
                    updatedAt = json.getLong("updatedAt"),
                    deletedAt = json.optNullableLong("deletedAt"),
                    syncState = enumValue<SyncState>(json.optString("syncState", "SYNCED")),
                )
            } catch (e: JSONException) {
                throw BackupException.Corrupt("穿着记录不完整")
            }
        }

    private fun parsePlans(array: JSONArray): List<WeekPlanEntry> =
        (0 until array.length()).map { index ->
            val json = array.optJSONObject(index)
                ?: throw BackupException.Corrupt("周计划格式不对")
            try {
                WeekPlanEntry(
                    id = json.getString("id"),
                    planDate = json.getLong("planDate"),
                    outfitId = json.getString("outfitId"),
                    status = enumValue<PlanStatus>(json.getString("status")),
                    createdAt = json.getLong("createdAt"),
                    updatedAt = json.getLong("updatedAt"),
                    deletedAt = json.optNullableLong("deletedAt"),
                    syncState = enumValue<SyncState>(json.optString("syncState", "SYNCED")),
                )
            } catch (e: JSONException) {
                throw BackupException.Corrupt("周计划不完整")
            }
        }

    private fun parseSettings(json: JSONObject): BackupSettings {
        val defaults = BackupSettings()
        val settings = BackupSettings(
            appearance = json.optString("appearance", defaults.appearance),
            dailyReminder = json.optBoolean("dailyReminder", defaults.dailyReminder),
            reminderHour = json.optInt("reminderHour", defaults.reminderHour),
            reminderMinute = json.optInt("reminderMinute", defaults.reminderMinute),
            backupReminderInApp = json.optBoolean(
                "backupReminderInApp", defaults.backupReminderInApp,
            ),
            notifyUpdateAvailable = json.optBoolean(
                "notifyUpdateAvailable", defaults.notifyUpdateAvailable,
            ),
            notifyBackup = json.optBoolean("notifyBackup", defaults.notifyBackup),
            reduceMotionManual = json.optBoolean(
                "reduceMotionManual", defaults.reduceMotionManual,
            ),
            bodyHeightCm = json.optNullableInt("bodyHeightCm"),
            bodyWeightKg = json.optNullableInt("bodyWeightKg"),
            likedItemIds = json.optJSONArray("likedItemIds")?.strings()?.toSet()
                ?: emptySet(),
        )
        if (settings.appearance !in setOf("system", "light", "dark") ||
            settings.reminderHour !in 0..23 || settings.reminderMinute !in 0..59 ||
            (settings.bodyHeightCm != null && settings.bodyHeightCm !in 50..250) ||
            (settings.bodyWeightKg != null && settings.bodyWeightKg !in 20..300)
        ) {
            throw BackupException.Corrupt("设置数据不合规")
        }
        return settings
    }

    private inline fun <reified T : Enum<T>> enumValue(name: String): T = try {
        enumValueOf<T>(name)
    } catch (e: IllegalArgumentException) {
        throw BackupException.Corrupt("有不认识的取值 $name")
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (isNull(key)) null else optString(key).takeIf { has(key) }

    private fun JSONObject.optNullableLong(key: String): Long? =
        if (isNull(key) || !has(key)) null else getLong(key)

    private fun JSONObject.optNullableInt(key: String): Int? =
        if (isNull(key) || !has(key)) null else getInt(key)

    private fun JSONArray.strings(): List<String> = (0 until length()).map { index ->
        optString(index).takeIf { !isNull(index) }
            ?: throw BackupException.Corrupt("列表里有空值")
    }

    // ---- 哈希 ----

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

    private fun sha256(file: File): String = file.inputStream().use { sha256(it) }

    private fun sha256(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
        return digest.digest().toHex()
    }

    private fun sha256Copy(input: InputStream, output: OutputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
            output.write(buffer, 0, read)
        }
        return digest.digest().toHex()
    }

    private fun crc32(file: File): Long {
        val crc = java.util.zip.CRC32()
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                crc.update(buffer, 0, read)
            }
        }
        return crc.value
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
