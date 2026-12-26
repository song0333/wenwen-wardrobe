package com.wenwen.wardrobe.data.backup

import com.wenwen.wardrobe.data.packages.PackageSniffer
import com.wenwen.wardrobe.data.packages.WardrobePackageKind
import com.wenwen.wardrobe.data.params.TagParamsCodec
import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.domain.model.PhotoKind
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.SyncState
import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WardrobeValidation
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.model.WearSource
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
    /**
     * 备份格式版本（Issue #272）：v2 起单品带 photos 照片组全行。
     * v1 旧备份照常恢复并回填封面行；v2 包在旧 App 按 TooNew 拒绝，
     * 不让旧版静默丢角度图。只加字段不删字段，旧备份永远能恢复。
     */
    const val FORMAT_VERSION = 2
    const val FILE_EXTENSION = "wenwen-backup"

    private const val MANIFEST = "manifest.json"
    private const val CHECKSUMS = "checksums.json"
    private const val ITEMS = "data/items.json"
    private const val OUTFITS = "data/outfits.json"
    private const val WEAR = "data/wear-records.json"
    // 旧备份含周计划文件：允许出现并校验哈希，内容忽略，不恢复。
    private const val LEGACY_PLANS = "data/week-plans.json"
    private const val SETTINGS = "data/settings.json"
    private val REQUIRED = listOf(MANIFEST, CHECKSUMS, ITEMS, OUTFITS, WEAR, SETTINGS)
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
            photoCount = photoFiles.size,
        )
        val jsonEntries = linkedMapOf(
            MANIFEST to manifestJson(manifest, photoFiles.sumOf { it.second.length() }),
            ITEMS to itemsJson(data.items),
            OUTFITS to outfitsJson(data.outfits),
            WEAR to wearJson(data.wearRecords),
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
        // 统一包嗅探在形态校验之前（Issue #566）：标签包误入恢复入口
        // 先认出来指引去加号抽屉，不再报「不认识的文件」。
        if (PackageSniffer.sniff(file) == WardrobePackageKind.MUSE_LABEL_PACKAGE) {
            throw BackupException.WrongPackage()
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
                items = parseItems(readJsonArray(zip, ITEMS), manifest.formatVersion),
                outfits = parseOutfits(readJsonArray(zip, OUTFITS)),
                wearRecords = parseWear(readJsonArray(zip, WEAR)),
            )
            val settings = parseSettings(readJson(zip, SETTINGS))
            if (manifest.itemCount != data.items.size ||
                manifest.outfitCount != data.outfits.size ||
                manifest.wearRecordCount != data.wearRecords.size ||
                manifest.photoCount != photoNames.size
            ) {
                throw BackupException.Corrupt("清单条数和实际数据对不上")
            }
            validateData(data, if (requirePhotos) photoNames else null)
            return ParsedBackup(manifest, data, settings, photoNames, photoBytes, stagingPhotoDir)
        }
    }

    private fun isAllowedEntry(name: String): Boolean =
        name in REQUIRED || name == LEGACY_PLANS ||
            (name.startsWith("photos/") && isPhotoName(name.removePrefix("photos/")))

    /** 数据引用的全部照片文件名：单品三档加抠图、搭配试穿图主图。 */
    fun referencedPhotoNames(data: WardrobeData): Set<String> {
        val names = mutableSetOf<String>()
        data.items.forEach { item ->
            (listOf(item.photoHash) + item.photos.map { it.photoHash }).distinct()
                .forEach { hash ->
                    listOf("main", "list", "thumb").forEach { tier ->
                        names += "$hash-$tier.webp"
                    }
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
        uniqueIds(data.items.flatMap { it.photos }, { it.id }, "照片")
        // 照片组不变量（Issue #272）：坏包整包拒绝，不恢复出无封面、
        // 双封面或封面缓存对不上的衣橱。已删单品只要求至多一张封面标记，
        // 回收站恢复后仍能找回封面。
        data.items.forEach { item ->
            val alive = item.photos.filter { it.deletedAt == null }
            if (item.photos.any { it.itemId != item.id }) {
                throw BackupException.Corrupt("照片所属单品对不上")
            }
            if (item.photos.any { it.photoHash.isBlank() }) {
                throw BackupException.Corrupt("照片哈希为空")
            }
            if (item.photos.any { (it.caption?.codePointCount(0, it.caption.length) ?: 0) > 30 }) {
                throw BackupException.Corrupt("角度说明太长")
            }
            if (alive.distinctBy { it.photoHash }.size != alive.size) {
                throw BackupException.Corrupt("同一件有重复照片")
            }
            val covers = alive.filter { it.isCover }
            if (item.deletedAt == null) {
                if (alive.isEmpty()) {
                    throw BackupException.Corrupt("有单品没有照片")
                }
                if (covers.size != 1) {
                    throw BackupException.Corrupt("有单品封面不是恰好一张")
                }
                if (covers.single().photoHash != item.photoHash) {
                    throw BackupException.Corrupt("封面和单品照片对不上")
                }
            } else if (covers.size > 1) {
                throw BackupException.Corrupt("有单品封面不是恰好一张")
            }
        }
        try {
            data.items.forEach { WardrobeValidation.validateItem(it) }
            data.outfits.forEach { WardrobeValidation.validateOutfit(it) }
            data.wearRecords.forEach { WardrobeValidation.validateWearRecord(it) }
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
                    .put("photoHash", item.photoHash)
                    // 一件多图（Issue #269）：可选键，旧备份没有时恢复回填封面行。
                    .put(
                        "photos",
                        JSONArray().apply {
                            // 库里偶有无照片行的旧单品：写包时补封面行，
                            // v2 包不出现空照片组（Issue #272）。
                            val rows = item.photos.ifEmpty {
                                listOf(
                                    ItemPhoto(
                                        id = "photo-" + item.id, itemId = item.id,
                                        photoHash = item.photoHash, sortOrder = 1000,
                                        isCover = true, createdAt = item.createdAt,
                                        updatedAt = item.updatedAt,
                                        deletedAt = item.deletedAt,
                                        syncState = item.syncState,
                                    ),
                                )
                            }
                            rows.forEach { photo ->
                                put(
                                    JSONObject()
                                        .put("id", photo.id)
                                        .put("photoHash", photo.photoHash)
                                        .put("sortOrder", photo.sortOrder)
                                        .put("isCover", photo.isCover)
                                        .put("caption", photo.caption ?: JSONObject.NULL)
                                        .put("kind", photo.kind.name)
                                        .put("createdAt", photo.createdAt)
                                        .put("updatedAt", photo.updatedAt)
                                        .put("deletedAt", photo.deletedAt ?: JSONObject.NULL)
                                        .put("syncState", photo.syncState.name),
                                )
                            }
                        },
                    )
                    .put("cutoutHash", item.cutoutHash ?: JSONObject.NULL)
                    .put("tags", JSONArray(item.tags))
                    .put("note", item.note ?: JSONObject.NULL)
                    // 结构化参数（Issue #144）：可选键，旧备份没有时恢复留空；
                    // 备份格式版本不变，旧实现忽略未知键。
                    .put(
                        "tagParams",
                        item.tagParams?.let { TagParamsCodec.encodeToJson(it) }
                            ?: JSONObject.NULL,
                    )
                    .put("createdAt", item.createdAt)
                    .put("updatedAt", item.updatedAt)
                    .put("deletedAt", item.deletedAt ?: JSONObject.NULL)
                    .put("syncState", item.syncState.name)
                    // 暂不参与推荐（Issue #342）：可选键，旧备份缺省参与。
                    .put(
                        "excludeFromRecommendation",
                        item.excludeFromRecommendation,
                    ),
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
                    // 收藏/喜欢标记（Issue #163）：可选键，旧备份没有时恢复为否；
                    // 备份格式版本不变，旧实现忽略未知键。
                    .put("isFavorite", outfit.isFavorite)
                    .put("isLiked", outfit.isLiked)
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

    private fun settingsJson(settings: BackupSettings) = JSONObject()
        .put("appearance", settings.appearance)
        .put("dailyReminder", settings.dailyReminder)
        .put("reminderHour", settings.reminderHour)
        .put("reminderMinute", settings.reminderMinute)
        .put("backupReminderInApp", settings.backupReminderInApp)
        .put("notifyUpdateAvailable", settings.notifyUpdateAvailable)
        .put("notifyBackup", settings.notifyBackup)
        .put("reduceMotionManual", settings.reduceMotionManual)
        .apply {
            settings.contentFontScalePercent?.let { put("contentFontScalePercent", it) }
            settings.bottomBarStyle?.let { put("bottomBarStyle", it) }
        }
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
            photoCount = json.getInt("photoCount"),
        )
    } catch (e: JSONException) {
        throw BackupException.Corrupt("备份清单不完整")
    }

    private fun parseItems(array: JSONArray, formatVersion: Int): List<WardrobeItem> =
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
                    photoHash = json.getString("photoHash"),
                    cutoutHash = json.optNullableString("cutoutHash"),
                    tags = json.getJSONArray("tags").strings(),
                    note = json.optNullableString("note"),
                    createdAt = json.getLong("createdAt"),
                    updatedAt = json.getLong("updatedAt"),
                    deletedAt = json.optNullableLong("deletedAt"),
                    syncState = enumValue<SyncState>(json.optString("syncState", "SYNCED")),
                    excludeFromRecommendation =
                        json.optBoolean("excludeFromRecommendation", false),
                    tagParams = parseTagParams(json),
                    photos = parseItemPhotos(json).ifEmpty {
                        // v2 显式空照片组是坏包，留空交校验整包拒绝；
                        // 只有 v1 旧包才回填封面行（Issue #272）。
                        if (formatVersion >= 2) {
                            emptyList()
                        } else {
                        // 旧备份（v1）无照片组：解析层回填一行封面，
                        // 合并与覆盖恢复口径一致，不丢封面不变量（Issue #272）。
                        listOf(
                            ItemPhoto(
                                id = "photo-" + json.getString("id"),
                                itemId = json.getString("id"),
                                photoHash = json.getString("photoHash"),
                                sortOrder = 1000,
                                isCover = true,
                                createdAt = json.getLong("createdAt"),
                                updatedAt = json.getLong("updatedAt"),
                                deletedAt = json.optNullableLong("deletedAt"),
                                syncState = enumValue<SyncState>(
                                    json.optString("syncState", "SYNCED"),
                                ),
                            ),
                        )
                        }
                    },
                )
            } catch (e: JSONException) {
                throw BackupException.Corrupt("单品数据不完整")
            }
        }

    /** 一件多图解析（Issue #269）：旧备份无此键留空，恢复时回填封面行。 */
    private fun parseItemPhotos(json: JSONObject): List<ItemPhoto> {
        val array = json.optJSONArray("photos") ?: return emptyList()
        val itemId = json.getString("id")
        return (0 until array.length()).map { index ->
            val photo = array.optJSONObject(index)
                ?: throw BackupException.Corrupt("照片数据格式不对")
            ItemPhoto(
                id = photo.getString("id"),
                itemId = itemId,
                photoHash = photo.getString("photoHash"),
                sortOrder = photo.optInt("sortOrder", (index + 1) * 1000),
                isCover = photo.optBoolean("isCover", false),
                caption = photo.optNullableString("caption"),
                kind = try {
                    PhotoKind.valueOf(photo.optString("kind", "UNKNOWN"))
                } catch (e: IllegalArgumentException) {
                    throw BackupException.Corrupt("照片种类不认识")
                },
                createdAt = photo.optLong("createdAt", 0L),
                updatedAt = photo.optLong("updatedAt", 0L),
                deletedAt = photo.optNullableLong("deletedAt"),
                syncState = enumValue<SyncState>(photo.optString("syncState", "SYNCED")),
            )
        }
    }

    /**
     * 结构化参数解析：旧备份无此键留空；坏枚举等参数层问题由 codec 降级，
     * 不整包拒绝；参数结构版本高于当前整包拒绝，避免恢复时静默丢新字段。
     */
    private fun parseTagParams(json: JSONObject): ItemTagParams? {
        val obj = json.optJSONObject("tagParams") ?: return null
        val params = TagParamsCodec.decodeJson(obj)
        if (params.schemaVersion > ItemTagParams.CURRENT_SCHEMA_VERSION) {
            throw BackupException.TooNew(params.schemaVersion)
        }
        return params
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
                    isFavorite = json.optBoolean("isFavorite", false),
                    isLiked = json.optBoolean("isLiked", false),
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
                    source = if (json.getString("source") == "PLAN_AUTO") {
                        WearSource.MANUAL
                    } else {
                        enumValue<WearSource>(json.getString("source"))
                    },
                    createdAt = json.getLong("createdAt"),
                    updatedAt = json.getLong("updatedAt"),
                    deletedAt = json.optNullableLong("deletedAt"),
                    syncState = enumValue<SyncState>(json.optString("syncState", "SYNCED")),
                )
            } catch (e: JSONException) {
                throw BackupException.Corrupt("穿着记录不完整")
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
            // 旧备份缺字段保留 null（恢复不覆盖本机值）；有字段才读，归一化在应用层。
            contentFontScalePercent = if (json.has("contentFontScalePercent")) {
                json.optInt("contentFontScalePercent", 100)
            } else {
                null
            },
            // 旧备份缺字段保留 null（恢复不覆盖本机材质）；有字段才读，白名单校验在下。
            bottomBarStyle = if (json.has("bottomBarStyle") &&
                !json.isNull("bottomBarStyle")
            ) {
                json.optString("bottomBarStyle")
            } else {
                null
            },
            likedItemIds = json.optJSONArray("likedItemIds")?.strings()?.toSet()
                ?: emptySet(),
        )
        if (settings.appearance !in setOf("system", "light", "dark") ||
            settings.reminderHour !in 0..23 || settings.reminderMinute !in 0..59 ||
            (settings.bottomBarStyle != null &&
                settings.bottomBarStyle !in setOf("glass", "solid"))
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
