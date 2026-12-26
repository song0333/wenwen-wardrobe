package com.wenwen.wardrobe.data

import com.wenwen.wardrobe.data.backup.BackupArchive
import com.wenwen.wardrobe.data.backup.BackupException
import com.wenwen.wardrobe.data.backup.BackupSettings
import com.wenwen.wardrobe.data.backup.WardrobeData
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.domain.model.PhotoKind
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 备份包格式与校验：往返一致、损坏整包拒绝、版本过高拒绝、
 * 路径穿越与未知文件拒绝、引用照片缺失拒绝。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupArchiveTest {
    @get:Rule val temp = TemporaryFolder()

    private val hash = "b".repeat(64)

    private fun sampleData() = WardrobeData(
        items = listOf(
            WardrobeItem(
                id = "item-1",
                name = "米白针织开衫",
                category = Category.TOP,
                seasons = listOf(com.wenwen.wardrobe.domain.model.Season.AUTUMN),
                photoHash = hash,
                tags = listOf("常穿"),
                createdAt = 1000L,
                updatedAt = 2000L,
                photos = listOf(
                    ItemPhoto(
                        id = "photo-1", itemId = "item-1", photoHash = hash,
                        sortOrder = 1000, isCover = true, caption = "正面",
                        kind = PhotoKind.FLAT, createdAt = 1000L, updatedAt = 2000L,
                    ),
                    ItemPhoto(
                        id = "photo-2", itemId = "item-1", photoHash = "d".repeat(64),
                        sortOrder = 2000, caption = "侧面", kind = PhotoKind.DETAIL,
                        createdAt = 1000L, updatedAt = 2000L,
                    ),
                ),
            ),
            WardrobeItem(
                id = "item-2",
                name = "删掉的裤子",
                category = Category.BOTTOM,
                photoHash = hash,
                createdAt = 1000L,
                updatedAt = 3000L,
                deletedAt = 3000L,
                photos = listOf(
                    ItemPhoto(
                        id = "photo-item-2", itemId = "item-2", photoHash = hash,
                        sortOrder = 1000, isCover = true,
                        createdAt = 1000L, updatedAt = 3000L, deletedAt = 3000L,
                    ),
                ),
            ),
        ),
        outfits = listOf(
            Outfit(
                id = "outfit-1",
                name = "通勤套装",
                itemIds = listOf("item-1"),
                createdAt = 1000L,
                updatedAt = 2000L,
            ),
        ),
    )

    private fun photoDir(): File {
        val dir = temp.newFolder("photos-${System.nanoTime()}")
        listOf(hash, "d".repeat(64)).forEach { h ->
            listOf("main", "list", "thumb").forEach { tier ->
                File(dir, "$h-$tier.webp").writeBytes(byteArrayOf(1, 2, 3, 4))
            }
        }
        return dir
    }

    private fun writePackage(
        data: WardrobeData = sampleData(),
        settings: BackupSettings = BackupSettings(likedItemIds = setOf("item-1")),
    ): File {
        val file = File(temp.root, "backup.${BackupArchive.FILE_EXTENSION}")
        file.outputStream().use { output ->
            BackupArchive.write(output, data, settings, photoDir(), "test.15", 5000L)
        }
        return file
    }

    /** 改包内一个条目内容后重打包，校验和保持旧值，模拟损坏。 */
    private fun tamper(source: File, entryName: String, transform: (ByteArray) -> ByteArray): File {
        val out = File(temp.root, "tampered-${System.nanoTime()}.zip")
        ZipFile(source).use { zip ->
            ZipOutputStream(out.outputStream()).use { zipOut ->
                zip.entries().toList().forEach { entry ->
                    val bytes = zip.getInputStream(entry).readBytes()
                    zipOut.putNextEntry(ZipEntry(entry.name))
                    zipOut.write(if (entry.name == entryName) transform(bytes) else bytes)
                    zipOut.closeEntry()
                }
            }
        }
        return out
    }

    @Test
    fun roundTripPreservesDataSettingsAndPhotos() {
        val file = writePackage()
        val staging = File(temp.root, "staging")
        val parsed = BackupArchive.read(file, staging)
        assertEquals(sampleData(), parsed.data)
        assertEquals(setOf("item-1"), parsed.settings.likedItemIds)
        assertEquals(6, parsed.photoNames.size)
        assertEquals(5000L, parsed.manifest.exportedAtMillis)
        assertTrue(File(staging, "$hash-main.webp").isFile)
    }

    @Test
    fun legacyPackageRetiredFieldsAreIgnored() {
        val file = writePackage()
        val entries = mutableMapOf<String, ByteArray>()
        ZipFile(file).use { zip ->
            zip.entries().toList().forEach { entry ->
                entries[entry.name] = zip.getInputStream(entry).readBytes()
            }
        }
        // 旧包：清单含 weekPlanCount、单品含展示字段、设置含身体信息、
        // 穿着记录来源 PLAN_AUTO、另有 week-plans.json。恢复时全部忽略，
        // PLAN_AUTO 转 MANUAL，其余数据照常。
        val manifest = org.json.JSONObject(String(entries.getValue("manifest.json")))
        manifest.put("weekPlanCount", 1)
        manifest.put("wearRecordCount", 1)
        entries["manifest.json"] = manifest.toString().toByteArray()
        val items = org.json.JSONArray(String(entries.getValue("data/items.json")))
        items.getJSONObject(0)
            .put("status", "WASHING").put("wearCount", 3)
            .put("lastWornAt", 4000L).put("storageLocation", "衣柜")
        entries["data/items.json"] = items.toString().toByteArray()
        val settings = org.json.JSONObject(String(entries.getValue("data/settings.json")))
        settings.put("bodyHeightCm", 165).put("bodyWeightKg", 52)
        entries["data/settings.json"] = settings.toString().toByteArray()
        entries["data/wear-records.json"] = org.json.JSONArray()
            .put(
                org.json.JSONObject()
                    .put("id", "wear-1").put("itemId", "item-1")
                    .put("outfitId", org.json.JSONObject.NULL)
                    .put("wornDate", 4000L).put("source", "PLAN_AUTO")
                    .put("createdAt", 4000L).put("updatedAt", 4000L)
                    .put("deletedAt", org.json.JSONObject.NULL)
                    .put("syncState", "SYNCED"),
            ).toString().toByteArray()
        entries["data/week-plans.json"] = "[]".toByteArray()
        val checksums = org.json.JSONObject()
        entries.keys.filter { it != "checksums.json" }.forEach { name ->
            checksums.put(
                name,
                java.security.MessageDigest.getInstance("SHA-256")
                    .digest(entries.getValue(name))
                    .joinToString("") { "%02x".format(it) },
            )
        }
        entries["checksums.json"] = checksums.toString().toByteArray()
        val out = File(temp.root, "legacy.zip")
        ZipOutputStream(out.outputStream()).use { zipOut ->
            entries.forEach { (name, bytes) ->
                zipOut.putNextEntry(ZipEntry(name))
                zipOut.write(bytes)
                zipOut.closeEntry()
            }
        }
        val parsed = BackupArchive.read(out)
        assertEquals(2, parsed.data.items.size)
        assertEquals(1, parsed.data.wearRecords.size)
        assertEquals(
            com.wenwen.wardrobe.domain.model.WearSource.MANUAL,
            parsed.data.wearRecords.single().source,
        )
        assertEquals(setOf("item-1"), parsed.settings.likedItemIds)

        // 未知穿着来源仍整包拒绝，不因旧包兼容放宽校验。
        val wear = org.json.JSONArray(String(entries.getValue("data/wear-records.json")))
        wear.getJSONObject(0).put("source", "NOPE")
        entries["data/wear-records.json"] = wear.toString().toByteArray()
        val checksums2 = org.json.JSONObject()
        entries.keys.filter { it != "checksums.json" }.forEach { name ->
            checksums2.put(
                name,
                java.security.MessageDigest.getInstance("SHA-256")
                    .digest(entries.getValue(name))
                    .joinToString("") { "%02x".format(it) },
            )
        }
        entries["checksums.json"] = checksums2.toString().toByteArray()
        val bad = File(temp.root, "legacy-bad-source.zip")
        ZipOutputStream(bad.outputStream()).use { zipOut ->
            entries.forEach { (name, bytes) ->
                zipOut.putNextEntry(ZipEntry(name))
                zipOut.write(bytes)
                zipOut.closeEntry()
            }
        }
        assertThrows(BackupException.Corrupt::class.java) { BackupArchive.read(bad) }
    }

    /** 改 items.json 后重算校验和重打包，模拟合法来源的旧包或新包。 */
    private fun repackItems(
        source: File,
        transform: (org.json.JSONArray) -> Unit,
    ): File = repackJsonArray(source, "data/items.json", transform)

    private fun repackJsonArray(
        source: File,
        entryName: String,
        transform: (org.json.JSONArray) -> Unit,
    ): File {
        val entries = mutableMapOf<String, ByteArray>()
        ZipFile(source).use { zip ->
            zip.entries().toList().forEach { entry ->
                entries[entry.name] = zip.getInputStream(entry).readBytes()
            }
        }
        val array = org.json.JSONArray(String(entries.getValue(entryName)))
        transform(array)
        entries[entryName] = array.toString().toByteArray()
        val checksums = org.json.JSONObject()
        entries.keys.filter { it != "checksums.json" }.forEach { name ->
            checksums.put(
                name,
                java.security.MessageDigest.getInstance("SHA-256")
                    .digest(entries.getValue(name))
                    .joinToString("") { "%02x".format(it) },
            )
        }
        entries["checksums.json"] = checksums.toString().toByteArray()
        val out = File(temp.root, "repacked-${System.nanoTime()}.zip")
        ZipOutputStream(out.outputStream()).use { zipOut ->
            entries.forEach { (name, bytes) ->
                zipOut.putNextEntry(ZipEntry(name))
                zipOut.write(bytes)
                zipOut.closeEntry()
            }
        }
        return out
    }

    @Test
    fun tagParamsRoundTripAndLegacyPackageLeavesEmpty() {
        val params = com.wenwen.wardrobe.domain.model.ItemTagParams(
            subcategory = com.wenwen.wardrobe.domain.model.Subcategory.CARDIGAN,
            pattern = com.wenwen.wardrobe.domain.model.Pattern.SOLID,
            warmth = 2,
            styleTags = listOf(com.wenwen.wardrobe.domain.model.StyleTag.GENTLE),
            source = mapOf(
                "pattern" to com.wenwen.wardrobe.domain.model.ParamSource.USER,
            ),
        )
        val data = sampleData().let { base ->
            base.copy(
                items = base.items.mapIndexed { index, item ->
                    if (index == 0) item.copy(tagParams = params) else item
                },
            )
        }
        val parsed = BackupArchive.read(writePackage(data))
        assertEquals(params, parsed.data.items[0].tagParams)
        assertEquals(null, parsed.data.items[1].tagParams)

        // 旧备份没有 tagParams 键：恢复留空，单品照常打开。
        val legacy = repackItems(writePackage(data)) { items ->
            for (i in 0 until items.length()) items.getJSONObject(i).remove("tagParams")
        }
        val legacyParsed = BackupArchive.read(legacy)
        assertEquals(2, legacyParsed.data.items.size)
        assertTrue(legacyParsed.data.items.all { it.tagParams == null })
    }

    @Test
    fun outfitFavoriteLikeRoundTripAndLegacyPackageDefaultsFalse() {
        val data = sampleData().let { base ->
            base.copy(
                outfits = base.outfits.map {
                    it.copy(isFavorite = true, isLiked = false)
                },
            )
        }
        val parsed = BackupArchive.read(writePackage(data))
        assertEquals(true, parsed.data.outfits.single().isFavorite)
        assertEquals(false, parsed.data.outfits.single().isLiked)

        // 旧备份没有两键：恢复为否，搭配照常打开。
        val legacy = repackJsonArray(writePackage(data), "data/outfits.json") { outfits ->
            for (i in 0 until outfits.length()) {
                outfits.getJSONObject(i).remove("isFavorite")
                outfits.getJSONObject(i).remove("isLiked")
            }
        }
        val legacyParsed = BackupArchive.read(legacy)
        assertEquals(1, legacyParsed.data.outfits.size)
        assertEquals(false, legacyParsed.data.outfits.single().isFavorite)
        assertEquals(false, legacyParsed.data.outfits.single().isLiked)
    }

    @Test
    fun excludeFromRecommendationRoundTripAndLegacyDefaultsFalse() {
        val data = sampleData().let { base ->
            base.copy(
                items = base.items.mapIndexed { index, item ->
                    if (index == 0) {
                        item.copy(excludeFromRecommendation = true)
                    } else {
                        item
                    }
                },
            )
        }
        val parsed = BackupArchive.read(writePackage(data))
        assertEquals(true, parsed.data.items[0].excludeFromRecommendation)
        assertEquals(false, parsed.data.items[1].excludeFromRecommendation)

        // 旧备份没有该键：恢复为参与推荐，单品照常打开（Issue #342）。
        val legacy = repackItems(writePackage(data)) { items ->
            for (i in 0 until items.length()) {
                items.getJSONObject(i).remove("excludeFromRecommendation")
            }
        }
        val legacyParsed = BackupArchive.read(legacy)
        assertTrue(
            legacyParsed.data.items.all { !it.excludeFromRecommendation },
        )
    }

    @Test
    fun badParamEnumDegradesNotRejectWholePackage() {
        val file = repackItems(writePackage()) { items ->
            items.getJSONObject(0).put(
                "tagParams",
                org.json.JSONObject()
                    .put("schemaVersion", 1)
                    .put("pattern", "UNKNOWN_PATTERN")
                    .put("warmth", 3),
            )
        }
        val parsed = BackupArchive.read(file)
        val params = parsed.data.items[0].tagParams!!
        assertEquals(null, params.pattern)
        assertEquals(3, params.warmth)
        assertTrue("pattern" in params.uncertainFields)
    }

    @Test
    fun newerParamSchemaRejectsWholePackage() {
        val file = repackItems(writePackage()) { items ->
            items.getJSONObject(0).put(
                "tagParams",
                org.json.JSONObject().put("schemaVersion", 99),
            )
        }
        assertThrows(BackupException.TooNew::class.java) { BackupArchive.read(file) }
    }

    @Test
    fun manualWearSourceRoundTrips() {
        val data = sampleData().copy(
            wearRecords = listOf(
                com.wenwen.wardrobe.domain.model.WearRecord(
                    id = "wear-1", itemId = "item-1", wornDate = 4000L,
                    createdAt = 4000L, updatedAt = 4000L,
                ),
            ),
        )
        val parsed = BackupArchive.read(writePackage(data))
        assertEquals(data, parsed.data)
    }

    @Test
    fun invalidSettingsValuesAreRejected() {
        listOf(
            BackupSettings(appearance = "nope"),
            BackupSettings(reminderHour = 24),
            BackupSettings(reminderMinute = 60),
            BackupSettings(reminderHour = -1),
            BackupSettings(reminderMinute = -1),
            BackupSettings(bottomBarStyle = "neon"),
        ).forEach { settings ->
            assertThrows(BackupException.Corrupt::class.java) {
                BackupArchive.read(writePackage(settings = settings))
            }
        }
        // 合法边界值照常恢复。
        val parsed = BackupArchive.read(
            writePackage(
                settings = BackupSettings(
                    appearance = "dark", reminderHour = 23, reminderMinute = 59,
                ),
            ),
        )
        assertEquals("dark", parsed.settings.appearance)
        assertEquals(23, parsed.settings.reminderHour)
        assertEquals(59, parsed.settings.reminderMinute)
        // 底栏材质随备份走（Issue #613）；旧备份缺字段为 null，
        // 恢复保留本机值（applySettings 只在非空时写偏好）。
        val withStyle = BackupArchive.read(
            writePackage(settings = BackupSettings(bottomBarStyle = "glass")),
        )
        assertEquals("glass", withStyle.settings.bottomBarStyle)
        val legacy = BackupArchive.read(writePackage(settings = BackupSettings()))
        assertEquals(null, legacy.settings.bottomBarStyle)
    }

    @Test
    fun checksumMismatchIsRejected() {
        val file = writePackage()
        val tampered = tamper(file, "data/items.json") { bytes ->
            bytes.copyOf().also { it[10] = (it[10] + 1).toByte() }
        }
        assertThrows(BackupException.Corrupt::class.java) {
            BackupArchive.read(tampered)
        }
    }

    @Test
    fun newerFormatVersionIsRejected() {
        val file = writePackage()
        // 改清单并同步改校验和，单独验版本门禁。
        val entries = mutableMapOf<String, ByteArray>()
        ZipFile(file).use { zip ->
            zip.entries().toList().forEach { entry ->
                entries[entry.name] = zip.getInputStream(entry).readBytes()
            }
        }
        val manifest = String(entries.getValue("manifest.json"))
            .replace("\"backupFormatVersion\":2", "\"backupFormatVersion\":99")
        entries["manifest.json"] = manifest.toByteArray()
        val checksums = org.json.JSONObject(String(entries.getValue("checksums.json")))
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(entries.getValue("manifest.json"))
            .joinToString("") { "%02x".format(it) }
        checksums.put("manifest.json", digest)
        entries["checksums.json"] = checksums.toString().toByteArray()
        val out = File(temp.root, "newer.zip")
        ZipOutputStream(out.outputStream()).use { zipOut ->
            entries.forEach { (name, bytes) ->
                zipOut.putNextEntry(ZipEntry(name))
                zipOut.write(bytes)
                zipOut.closeEntry()
            }
        }
        assertThrows(BackupException.TooNew::class.java) { BackupArchive.read(out) }
    }

    @Test
    fun unknownEntryAndPathTraversalAreRejected() {
        val file = writePackage()
        listOf("../evil.txt", "photos/../../evil.webp", "random.txt").forEach { evil ->
            val out = File(temp.root, "evil-${evil.hashCode()}.zip")
            ZipFile(file).use { zip ->
                ZipOutputStream(out.outputStream()).use { zipOut ->
                    zip.entries().toList().forEach { entry ->
                        zipOut.putNextEntry(ZipEntry(entry.name))
                        zipOut.write(zip.getInputStream(entry).readBytes())
                        zipOut.closeEntry()
                    }
                    zipOut.putNextEntry(ZipEntry(evil))
                    zipOut.write(byteArrayOf(1))
                    zipOut.closeEntry()
                }
            }
            assertThrows(BackupException.Corrupt::class.java) {
                BackupArchive.read(out)
            }
        }
    }

    @Test
    fun missingReferencedPhotoIsRejected() {
        val data = sampleData()
        val file = File(temp.root, "nophoto.zip")
        // 只数据包冒充用户恢复包：照片缺失必须拒绝。
        file.outputStream().use { output ->
            BackupArchive.write(output, data, BackupSettings(), null, "test.15", 5000L)
        }
        assertThrows(BackupException.Corrupt::class.java) { BackupArchive.read(file) }
        // 内部快照读取允许无照片。
        val parsed = BackupArchive.readInternal(file)
        assertEquals(data, parsed.data)
    }

    @Test
    fun exportFailsWhenReferencedPhotoMissingOnDisk() {
        val emptyDir = temp.newFolder("empty-photos")
        val file = File(temp.root, "should-fail.zip")
        assertThrows(BackupException.IoFailed::class.java) {
            file.outputStream().use { output ->
                BackupArchive.write(
                    output, sampleData(), BackupSettings(), emptyDir, "test.15", 5000L,
                )
            }
        }
    }

    @Test
    fun garbageFileIsRejected() {
        val file = File(temp.root, "garbage.zip")
        file.writeBytes(byteArrayOf(9, 9, 9, 9))
        assertThrows(BackupException.Corrupt::class.java) { BackupArchive.read(file) }
    }
}
