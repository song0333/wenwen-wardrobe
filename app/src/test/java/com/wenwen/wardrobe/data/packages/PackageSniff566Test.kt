package com.wenwen.wardrobe.data.packages

import com.wenwen.wardrobe.data.backup.BackupArchive
import com.wenwen.wardrobe.data.backup.BackupException
import com.wenwen.wardrobe.data.backup.BackupSettings
import com.wenwen.wardrobe.data.backup.WardrobeData
import com.wenwen.wardrobe.data.imports.muse.MusePackageFailure
import com.wenwen.wardrobe.data.imports.muse.MusePackageResult
import com.wenwen.wardrobe.data.imports.muse.parseMusePackage
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Issue #566：备份包误入 Muse 标签包入口先报「文件太多」的回归。
 * 统一嗅探在条目上限之前认包，双向误选给精确指引；改扩展名不影响
 * （判定只看包内容）；304 边界口径不变；损坏包不误判、不留半导入
 * （两入口都是整包校验先行，拒绝零副作用）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PackageSniff566Test {
    @get:Rule val temp = TemporaryFolder()

    private fun zipOf(files: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            files.forEach { (name, data) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun sha256(data: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }

    /** 54 件真实备份量级：330 条目，超 Muse 解析器 304 上限。 */
    private fun bigBackupBytes(): ByteArray {
        val files = linkedMapOf<String, ByteArray>()
        files["manifest.json"] = JSONObject()
            .put("backupFormatVersion", 2)
            .put("itemCount", 54)
            .toString().toByteArray()
        files["data/items.json"] = "[]".toByteArray()
        files["data/outfits.json"] = "[]".toByteArray()
        files["data/wear-records.json"] = "[]".toByteArray()
        files["data/settings.json"] = "{}".toByteArray()
        files["checksums.json"] = "{}".toByteArray()
        repeat(324) { index ->
            files["photos/${"%064x".format(index)}-main.webp"] = byteArrayOf(1, 2, 3)
        }
        assertEquals(330, files.size)
        return zipOf(files)
    }

    private fun validMuseBytes(): ByteArray {
        val packageId = "3f6b0f5e-2c1a-4b8d-9e7f-1a2b3c4d5e6f"
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1, 2, 3)
        val manifest = JSONObject()
            .put("format", "wenwen-muse-import")
            .put("formatVersion", 1)
            .put("packageId", packageId)
            .put("createdAt", "2026-12-19T22:00:00+08:00")
            .put("producer", JSONObject().put("name", "muse").put("version", "test-1"))
            .put("itemCount", 1)
            .put("tagSchemaVersion", 1)
        val item = JSONObject()
            .put("id", "item-001")
            .put("photo", "photos/item-001.jpg")
            .put("name", "粉色针织开衫")
            .put("category", "TOP")
            .put("seasons", JSONArray(listOf("SPRING", "AUTUMN")))
            .put(
                "params",
                JSONObject()
                    .put("subcategory", "CARDIGAN")
                    .put("colorFamily", "PINK")
                    .put("warmth", 3)
                    .put("styleTags", JSONArray(listOf("GENTLE"))),
            )
            .put("confidence", JSONObject().put("category", 0.98).put("seasons", 0.85))
        val files = linkedMapOf<String, ByteArray>()
        files["manifest.json"] = manifest.toString().toByteArray()
        files["labels.json"] = JSONObject()
            .put("items", JSONArray().put(item)).toString().toByteArray()
        files["photos/item-001.jpg"] = jpeg
        val checksums = JSONObject().put("algorithm", "sha256").put(
            "files",
            JSONObject().apply { files.forEach { (name, data) -> put(name, sha256(data)) } },
        )
        val checksumsBytes = checksums.toString().toByteArray()
        files["checksums.json"] = checksumsBytes
        files["signature.json"] = JSONObject()
            .put("algorithm", "sha256-integrity")
            .put("source", "muse")
            .put("packageId", packageId)
            .put("checksumsSha256", sha256(checksumsBytes))
            .put("createdAt", "2026-12-19T22:00:00+08:00")
            .toString().toByteArray()
        return zipOf(files)
    }

    @Test fun bigBackupInMuseEntryGuidedToRestoreNotTooManyFiles() {
        val bytes = bigBackupBytes()
        assertEquals(WardrobePackageKind.BACKUP_PACKAGE, PackageSniffer.sniff(bytes))
        val result = parseMusePackage(bytes)
        assertTrue(result is MusePackageResult.Failure)
        val failure = result as MusePackageResult.Failure
        assertEquals(MusePackageFailure.WRONG_PACKAGE, failure.reason)
        assertTrue(failure.message.contains("这是备份包"))
        assertTrue(failure.message.contains("设置 → 备份与恢复 → 从备份恢复"))
        assertFalse(failure.message.contains("文件太多"))
    }

    @Test fun musePackageInBackupEntryGuidedToDrawer() {
        val bytes = validMuseBytes()
        assertEquals(WardrobePackageKind.MUSE_LABEL_PACKAGE, PackageSniffer.sniff(bytes))
        // 改扩展名冒充备份包：判定只看内容，照样认出来。
        val renamed = File(temp.root, "renamed.wenwen-backup").apply { writeBytes(bytes) }
        assertEquals(WardrobePackageKind.MUSE_LABEL_PACKAGE, PackageSniffer.sniff(renamed))
        val error = assertThrows(BackupException.WrongPackage::class.java) {
            BackupArchive.read(renamed)
        }
        assertTrue(error.message!!.contains("这是 Muse 标签包"))
        assertTrue(error.message!!.contains("中间加号"))
        assertTrue(error.message!!.contains("原数据没有动"))
    }

    @Test fun renamedBackupStillRecognizedByContent() {
        val renamed = File(temp.root, "labels.wenwen-muse").apply {
            writeBytes(bigBackupBytes())
        }
        assertEquals(WardrobePackageKind.BACKUP_PACKAGE, PackageSniffer.sniff(renamed))
        val failure = parseMusePackage(renamed.readBytes()) as MusePackageResult.Failure
        assertEquals(MusePackageFailure.WRONG_PACKAGE, failure.reason)
    }

    @Test fun correctEntriesNotMisjudged() {
        // 真备份包进恢复入口照常校验通过；真标签包进标签入口照常解析。
        val backupFile = File(temp.root, "real.wenwen-backup")
        backupFile.outputStream().use { output ->
            BackupArchive.write(
                output,
                WardrobeData(),
                BackupSettings(),
                temp.newFolder("photos"),
                appVersion = "test",
                exportedAtMillis = 1000L,
            )
        }
        assertEquals(WardrobePackageKind.BACKUP_PACKAGE, PackageSniffer.sniff(backupFile))
        val parsed = BackupArchive.read(backupFile)
        assertEquals(0, parsed.data.items.size)
        // 同一真备份包误入标签入口：指引恢复，不报文件太多。
        val failure = parseMusePackage(backupFile.readBytes()) as MusePackageResult.Failure
        assertEquals(MusePackageFailure.WRONG_PACKAGE, failure.reason)

        assertTrue(parseMusePackage(validMuseBytes()) is MusePackageResult.Success)
    }

    @Test fun entryLimitBoundaryUnchangedForMusePackages() {
        fun museShaped(photoCount: Int): ByteArray {
            val files = linkedMapOf<String, ByteArray>()
            files["manifest.json"] = "{}".toByteArray()
            files["labels.json"] = "{}".toByteArray()
            files["checksums.json"] = "{}".toByteArray()
            files["signature.json"] = "{}".toByteArray()
            repeat(photoCount) { index ->
                files["photos/item-%03d.jpg".format(index)] = byteArrayOf(1)
            }
            return zipOf(files)
        }
        // 恰好 304 条目：过条目上限，败在 manifest 校验，不是文件太多。
        val atLimit = parseMusePackage(museShaped(300)) as MusePackageResult.Failure
        assertFalse(atLimit.reason == MusePackageFailure.LIMIT_EXCEEDED)
        // 305 条目真标签包形态：仍报文件太多，上限口径不变。
        val overLimit = parseMusePackage(museShaped(301)) as MusePackageResult.Failure
        assertEquals(MusePackageFailure.LIMIT_EXCEEDED, overLimit.reason)
        assertTrue(overLimit.message.contains("文件太多"))
    }

    @Test fun corruptAndHybridPackagesNotMisjudged() {
        val garbage = byteArrayOf(1, 2, 3, 4, 5)
        assertEquals(WardrobePackageKind.UNKNOWN, PackageSniffer.sniff(garbage))
        val museFailure = parseMusePackage(garbage) as MusePackageResult.Failure
        assertEquals(MusePackageFailure.NOT_A_PACKAGE, museFailure.reason)

        val corruptFile = File(temp.root, "corrupt.wenwen-backup").apply {
            writeBytes(garbage)
        }
        assertThrows(BackupException.Corrupt::class.java) { BackupArchive.read(corruptFile) }

        // 两侧标记都有的混合包：不定性，交各入口原校验拒绝。
        val hybrid = zipOf(
            mapOf(
                "manifest.json" to JSONObject()
                    .put("backupFormatVersion", 2)
                    .put("format", "wenwen-muse-import")
                    .toString().toByteArray(),
                "data/items.json" to "[]".toByteArray(),
                "labels.json" to "{}".toByteArray(),
                "signature.json" to "{}".toByteArray(),
            ),
        )
        assertEquals(WardrobePackageKind.UNKNOWN, PackageSniffer.sniff(hybrid))
        val hybridFailure = parseMusePackage(hybrid) as MusePackageResult.Failure
        assertFalse(hybridFailure.reason == MusePackageFailure.WRONG_PACKAGE)
    }

    @Test fun classifyMarkers() {
        assertEquals(
            WardrobePackageKind.BACKUP_PACKAGE,
            PackageSniffer.classify(setOf("manifest.json", "data/items.json"), null),
        )
        assertEquals(
            WardrobePackageKind.BACKUP_PACKAGE,
            PackageSniffer.classify(
                setOf("manifest.json"),
                JSONObject().put("backupFormatVersion", 1),
            ),
        )
        assertEquals(
            WardrobePackageKind.MUSE_LABEL_PACKAGE,
            PackageSniffer.classify(setOf("labels.json", "signature.json"), null),
        )
        assertEquals(
            WardrobePackageKind.UNKNOWN,
            PackageSniffer.classify(setOf("labels.json"), null),
        )
        assertEquals(
            WardrobePackageKind.UNKNOWN,
            PackageSniffer.classify(emptySet(), null),
        )
    }
}
