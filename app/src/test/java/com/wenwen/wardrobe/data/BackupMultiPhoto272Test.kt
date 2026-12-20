package com.wenwen.wardrobe.data

import com.wenwen.wardrobe.data.backup.BackupArchive
import com.wenwen.wardrobe.data.backup.BackupException
import com.wenwen.wardrobe.data.backup.BackupMerge
import com.wenwen.wardrobe.data.backup.BackupSettings
import com.wenwen.wardrobe.data.backup.WardrobeData
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.domain.model.PhotoKind
import com.wenwen.wardrobe.domain.model.WardrobeItem
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 段4备份多图（Issue #272）：升版、旧包回填、不变量、旧包合并保角度图。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupMultiPhoto272Test {
    @get:Rule val temp = TemporaryFolder()

    private val coverHash = "a".repeat(64)
    private val detailHash = "b".repeat(64)

    private fun multiItem(updatedAt: Long = 2000L) = WardrobeItem(
        id = "item-1", name = "开衫", category = Category.TOP,
        photoHash = coverHash, createdAt = 1000L, updatedAt = updatedAt,
        photos = listOf(
            ItemPhoto(
                id = "p1", itemId = "item-1", photoHash = coverHash,
                sortOrder = 1000, isCover = true, caption = "正面",
                kind = PhotoKind.FLAT, createdAt = 1000L, updatedAt = updatedAt,
            ),
            ItemPhoto(
                id = "p2", itemId = "item-1", photoHash = detailHash,
                sortOrder = 2000, caption = "侧面", kind = PhotoKind.DETAIL,
                createdAt = 1000L, updatedAt = updatedAt,
            ),
        ),
    )

    private fun writePackage(data: WardrobeData): File {
        val dir = temp.newFolder("photos-${System.nanoTime()}")
        listOf(coverHash, detailHash).forEach { hash ->
            listOf("main", "list", "thumb").forEach { tier ->
                File(dir, "$hash-$tier.webp").writeBytes(byteArrayOf(1, 2, 3))
            }
        }
        val file = File(temp.root, "pkg-${System.nanoTime()}.zip")
        file.outputStream().use {
            BackupArchive.write(it, data, BackupSettings(), dir, "test.31", 5000L)
        }
        return file
    }

    /** 改包内 JSON 并重算校验和，单独验结构门禁。 */
    private fun rebuild(
        source: File,
        transform: (MutableMap<String, ByteArray>) -> Unit,
    ): File {
        val entries = linkedMapOf<String, ByteArray>()
        ZipFile(source).use { zip ->
            zip.entries().toList().forEach {
                entries[it.name] = zip.getInputStream(it).readBytes()
            }
        }
        transform(entries)
        val checksums = JSONObject()
        entries.keys.filter { it != "checksums.json" }.forEach { name ->
            checksums.put(
                name,
                MessageDigest.getInstance("SHA-256").digest(entries.getValue(name))
                    .joinToString("") { "%02x".format(it) },
            )
        }
        entries["checksums.json"] = checksums.toString().toByteArray()
        val out = File(temp.root, "rebuilt-${System.nanoTime()}.zip")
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
    fun formatVersionIs2AndMultiPhotoRoundTrips() {
        val parsed = BackupArchive.read(
            writePackage(WardrobeData(items = listOf(multiItem()))),
        )
        assertEquals(2, parsed.manifest.formatVersion)
        assertEquals(multiItem(), parsed.data.items.single())
    }

    @Test
    fun legacyV1PackageBackfillsCoverRow() {
        val legacy = rebuild(writePackage(WardrobeData(items = listOf(multiItem())))) {
            val manifest = JSONObject(String(it.getValue("manifest.json")))
            manifest.put("backupFormatVersion", 1)
            manifest.put("photoCount", 3)
            it["manifest.json"] = manifest.toString().toByteArray()
            val items = JSONArray(String(it.getValue("data/items.json")))
            items.getJSONObject(0).remove("photos")
            it["data/items.json"] = items.toString().toByteArray()
            listOf("main", "list", "thumb").forEach { tier ->
                it.remove("photos/$detailHash-$tier.webp")
            }
        }
        val parsed = BackupArchive.read(legacy)
        val photos = parsed.data.items.single().photos
        assertEquals(1, photos.size)
        assertTrue(photos.single().isCover)
        assertEquals(coverHash, photos.single().photoHash)
        assertEquals("photo-item-1", photos.single().id)
    }

    @Test
    fun writeSynthesizesCoverRowForItemWithoutPhotos() {
        // 无照片行旧单品写 v2 包补封面行，自校验能读回不整包拒绝。
        val item = multiItem().copy(photos = emptyList())
        val parsed = BackupArchive.read(
            writePackage(WardrobeData(items = listOf(item))),
        )
        val photos = parsed.data.items.single().photos
        assertEquals(1, photos.size)
        assertTrue(photos.single().isCover)
        assertEquals(coverHash, photos.single().photoHash)
        // 本机空照片组与备份合成封面不误报冲突。
        assertTrue(
            BackupMerge.conflicts(
                WardrobeData(items = listOf(item)), parsed.data,
            ).isEmpty(),
        )
    }

    @Test
    fun doubleCoverRejected() {
        val bad = multiItem().let { item ->
            item.copy(photos = item.photos.map { it.copy(isCover = true) })
        }
        assertThrows(BackupException.Corrupt::class.java) {
            BackupArchive.read(writePackage(WardrobeData(items = listOf(bad))))
        }
    }

    @Test
    fun coverHashMismatchRejected() {
        val bad = multiItem().copy(photoHash = detailHash)
        assertThrows(BackupException.Corrupt::class.java) {
            BackupArchive.read(writePackage(WardrobeData(items = listOf(bad))))
        }
    }

    @Test
    fun duplicateAliveHashRejected() {
        val bad = multiItem().let { item ->
            item.copy(
                photos = item.photos.mapIndexed { index, photo ->
                    if (index == 1) photo.copy(photoHash = coverHash) else photo
                },
            )
        }
        assertThrows(BackupException.Corrupt::class.java) {
            BackupArchive.read(writePackage(WardrobeData(items = listOf(bad))))
        }
    }

    @Test
    fun captionTooLongAndDuplicatePhotoIdRejected() {
        val longCaption = multiItem().let { item ->
            item.copy(
                photos = item.photos.mapIndexed { index, photo ->
                    if (index == 1) photo.copy(caption = "长".repeat(31)) else photo
                },
            )
        }
        assertThrows(BackupException.Corrupt::class.java) {
            BackupArchive.read(
                writePackage(WardrobeData(items = listOf(longCaption))),
            )
        }
        val dupId = multiItem().let { item ->
            item.copy(
                photos = item.photos.mapIndexed { index, photo ->
                    if (index == 1) photo.copy(id = "p1") else photo
                },
            )
        }
        assertThrows(BackupException.Corrupt::class.java) {
            BackupArchive.read(writePackage(WardrobeData(items = listOf(dupId))))
        }
    }

    @Test
    fun unknownKindRejected() {
        val bad = rebuild(writePackage(WardrobeData(items = listOf(multiItem())))) {
            val items = JSONArray(String(it.getValue("data/items.json")))
            items.getJSONObject(0).getJSONArray("photos")
                .getJSONObject(1).put("kind", "SIDEWAYS")
            it["data/items.json"] = items.toString().toByteArray()
        }
        assertThrows(BackupException.Corrupt::class.java) { BackupArchive.read(bad) }
    }

    @Test
    fun mergeUnionsAnglePhotosAndTombstoneWins() {
        val local = WardrobeData(items = listOf(multiItem(updatedAt = 1000L)))
        val backupItem = multiItem(updatedAt = 3000L).copy(
            photos = listOf(
                multiItem().photos[0],
                // 备份侧删了侧面图（墓碑），另加一张上身图。
                multiItem().photos[1].copy(deletedAt = 3000L, updatedAt = 3000L),
                ItemPhoto(
                    id = "p3", itemId = "item-1", photoHash = "c".repeat(64),
                    sortOrder = 3000, kind = PhotoKind.WORN,
                    createdAt = 1000L, updatedAt = 3000L,
                ),
            ),
        )
        val merged = BackupMerge.merge(
            local, WardrobeData(items = listOf(backupItem)),
        )
        val photos = merged.items.single().photos
        assertEquals(setOf("p1", "p2", "p3"), photos.map { it.id }.toSet())
        assertTrue(photos.first { it.id == "p2" }.deletedAt != null)
        assertTrue(photos.first { it.id == "p1" }.isCover)
    }

    @Test
    fun legacyMergeKeepsLocalAnglePhotosWhenBackupWins() {
        val local = WardrobeData(items = listOf(multiItem(updatedAt = 1000L)))
        val backupItem = multiItem(updatedAt = 3000L).copy(
            name = "备份新名",
            photos = listOf(
                ItemPhoto(
                    id = "photo-item-1", itemId = "item-1",
                    photoHash = coverHash, sortOrder = 1000, isCover = true,
                    createdAt = 1000L, updatedAt = 3000L,
                ),
            ),
        )
        val merged = BackupMerge.merge(
            local, WardrobeData(items = listOf(backupItem)),
            backupFormatVersion = 1,
        )
        val item = merged.items.single()
        assertEquals("备份新名", item.name)
        assertEquals(2, item.photos.size)
        assertEquals(
            detailHash,
            item.photos.first { !it.isCover }.photoHash,
        )
        // 只差照片组不误报冲突。
        assertTrue(
            BackupMerge.conflicts(
                local,
                WardrobeData(
                    items = listOf(backupItem.copy(name = "开衫", updatedAt = 1000L)),
                ),
                backupFormatVersion = 1,
            ).isEmpty(),
        )
    }
}
