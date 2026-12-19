package com.wenwen.wardrobe.data

import com.wenwen.wardrobe.data.imports.ZipImportLimits
import com.wenwen.wardrobe.data.imports.importZipPhotos
import com.wenwen.wardrobe.data.photo.PhotoHash
import com.wenwen.wardrobe.data.photo.PhotoImportException
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Issue #144 PR2：zip 逐张解压、去重、坏图隔离与上限。 */
class ZipPhotoImportTest {

    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun import(
        zip: ByteArray,
        known: Set<String> = emptySet(),
        limits: ZipImportLimits = ZipImportLimits(),
        failOn: (ByteArray) -> Exception? = { null },
    ) = kotlinx.coroutines.runBlocking {
        importZipPhotos(ByteArrayInputStream(zip), known, limits) { bytes ->
            failOn(bytes)?.let { throw it }
            PhotoHash.of(bytes)
        }
    }

    @Test fun importsImagesAndSkipsNonImages() {
        val zip = zipOf(
            "a.jpg" to byteArrayOf(1, 2, 3),
            "notes.txt" to byteArrayOf(4),
            "sub/b.PNG" to byteArrayOf(5, 6),
            "__MACOSX/._a.jpg" to byteArrayOf(1, 2, 3),
            ".hidden.jpg" to byteArrayOf(7),
        )
        val summary = import(zip)
        assertEquals(2, summary.importedCount)
        assertEquals(3, summary.skippedNonImage)
        assertEquals(0, summary.duplicates)
    }

    @Test fun dedupesWithinPackageAndAgainstKnown() {
        val photo = byteArrayOf(9, 9, 9)
        val knownPhoto = byteArrayOf(8, 8)
        val zip = zipOf(
            "a.jpg" to photo,
            "copy/a.jpg" to photo,
            "old.jpg" to knownPhoto,
            "b.jpg" to byteArrayOf(7),
        )
        val summary = import(zip, known = setOf(PhotoHash.of(knownPhoto)))
        assertEquals(2, summary.importedCount)
        assertEquals(2, summary.duplicates)
    }

    @Test fun badImageSkippedNotWholePackage() {
        val bad = byteArrayOf(0, 0, 0)
        val zip = zipOf(
            "bad.jpg" to bad,
            "good.jpg" to byteArrayOf(1),
            "empty.jpg" to ByteArray(0),
        )
        val summary = import(zip) { bytes ->
            if (bytes.contentEquals(bad)) {
                PhotoImportException.Undecodable()
            } else {
                null
            }
        }
        assertEquals(1, summary.importedCount)
        assertEquals(2, summary.badImages)
    }

    @Test fun traversalNamesNeverBecomePathsAndStillImportByContent() {
        val zip = zipOf(
            "../../evil.jpg" to byteArrayOf(1),
            "/abs/path.jpg" to byteArrayOf(2),
        )
        val summary = import(zip)
        assertEquals(2, summary.importedCount)
    }

    @Test fun oversizedEntrySkippedByActualBytes() {
        val zip = zipOf(
            "big.jpg" to ByteArray(2048) { 1 },
            "small.jpg" to byteArrayOf(2),
        )
        val summary = import(
            zip,
            limits = ZipImportLimits(maxEntryBytes = 1024),
        )
        assertEquals(1, summary.importedCount)
        assertEquals(1, summary.tooLarge)
    }

    @Test fun entryAndImportCapsTruncate() {
        val zip = zipOf(
            "a.jpg" to byteArrayOf(1),
            "b.jpg" to byteArrayOf(2),
            "c.jpg" to byteArrayOf(3),
        )
        val byEntries = import(zip, limits = ZipImportLimits(maxEntries = 2))
        assertTrue(byEntries.truncated)
        assertEquals(2, byEntries.importedCount)
        val byImported = import(zip, limits = ZipImportLimits(maxImported = 1))
        assertTrue(byImported.truncated)
        assertEquals(1, byImported.importedCount)
    }

    @Test fun totalBytesCapTruncates() {
        val zip = zipOf(
            "a.jpg" to ByteArray(600) { 1 },
            "b.jpg" to ByteArray(600) { 2 },
        )
        val summary = import(
            zip,
            limits = ZipImportLimits(maxTotalBytes = 1000),
        )
        assertTrue(summary.truncated)
        assertEquals(1, summary.importedCount)
    }

    @Test fun storageFullAbortsKeepingImported() {
        val zip = zipOf(
            "a.jpg" to byteArrayOf(1),
            "b.jpg" to byteArrayOf(2),
            "c.jpg" to byteArrayOf(3),
        )
        var calls = 0
        val summary = kotlinx.coroutines.runBlocking {
            importZipPhotos(ByteArrayInputStream(zip), emptySet()) { bytes ->
            calls++
                if (calls == 2) throw PhotoImportException.StorageFull(10, 0)
                PhotoHash.of(bytes)
            }
        }
        assertEquals(1, summary.importedCount)
        assertEquals(0, summary.badImages)
        assertTrue(summary.fatalMessage!!.contains("已导入 1 张"))
    }

    @Test fun nonZipAndEmptyZipReported() {
        val notZip = import("hello".toByteArray())
        assertTrue(notZip.fatalMessage!!.contains("不是压缩包"))
        val empty = import(zipOf())
        assertTrue(empty.fatalMessage!!.contains("没有可导入"))
    }

    @Test fun truncatedZipKeepsImportedPart() {
        val random = kotlin.random.Random(42)
        val full = zipOf(
            "a.jpg" to random.nextBytes(2000),
            "b.jpg" to random.nextBytes(2000),
        )
        val cut = full.copyOf(full.size * 2 / 5)
        val summary = import(cut)
        // 截断可能在第一张内或第二张内：不整包崩溃，汇总如实。
        assertTrue(summary.importedCount <= 1)
        assertTrue(
            summary.fatalMessage != null || summary.badImages > 0 ||
                summary.importedCount == 1,
        )
    }

    @Test fun summaryMessageCounts() {
        val zip = zipOf(
            "a.jpg" to byteArrayOf(1),
            "a2.jpg" to byteArrayOf(1),
            "x.txt" to byteArrayOf(2),
        )
        val message = import(zip).message()
        assertTrue(message.contains("导入 1 张"))
        assertTrue(message.contains("重复跳过 1 张"))
        assertTrue(message.contains("后台演示识别"))
    }

    @Test fun hugeNonImageCountsTowardTotalBudget() {
        val random = kotlin.random.Random(7)
        val zip = zipOf(
            "big.bin" to random.nextBytes(3000),
            "a.jpg" to byteArrayOf(1),
        )
        val summary = import(zip, limits = ZipImportLimits(maxTotalBytes = 2000))
        assertTrue(summary.truncated)
        assertEquals(0, summary.importedCount)
        assertEquals(1, summary.skippedNonImage)
    }

    @Test fun encodeFailureIsBadImageNotFatal() {
        val zip = zipOf(
            "bad.jpg" to byteArrayOf(0),
            "good.jpg" to byteArrayOf(1),
        )
        val summary = import(zip) { bytes ->
            if (bytes[0] == 0.toByte()) {
                PhotoImportException.EncodeFailed(
                    com.wenwen.wardrobe.data.photo.PhotoTier.LIST,
                )
            } else {
                null
            }
        }
        assertEquals(1, summary.importedCount)
        assertEquals(1, summary.badImages)
        assertEquals(null, summary.fatalMessage)
    }
}
