package com.wenwen.wardrobe.data

import com.wenwen.wardrobe.data.backup.BackupArchive
import com.wenwen.wardrobe.data.backup.BackupException
import com.wenwen.wardrobe.data.backup.BackupSettings
import com.wenwen.wardrobe.data.backup.WardrobeData
import com.wenwen.wardrobe.domain.model.Category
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
            ),
            WardrobeItem(
                id = "item-2",
                name = "删掉的裤子",
                category = Category.BOTTOM,
                photoHash = hash,
                createdAt = 1000L,
                updatedAt = 3000L,
                deletedAt = 3000L,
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
        val dir = temp.newFolder("photos")
        listOf("main", "list", "thumb").forEach { tier ->
            File(dir, "$hash-$tier.webp").writeBytes(byteArrayOf(1, 2, 3, 4))
        }
        return dir
    }

    private fun writePackage(
        data: WardrobeData = sampleData(),
        settings: BackupSettings = BackupSettings(bodyHeightCm = 165, bodyWeightKg = 52),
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
        assertEquals(165, parsed.settings.bodyHeightCm)
        assertEquals(52, parsed.settings.bodyWeightKg)
        assertEquals(3, parsed.photoNames.size)
        assertEquals(5000L, parsed.manifest.exportedAtMillis)
        assertTrue(File(staging, "$hash-main.webp").isFile)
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
            .replace("\"backupFormatVersion\":1", "\"backupFormatVersion\":99")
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
