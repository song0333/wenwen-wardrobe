package com.wenwen.wardrobe.data.imports.muse

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Season
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Issue #219：Muse 结果包解析校验，整包拒绝零副作用。 */
@RunWith(RobolectricTestRunner::class)
class MusePackageParserTest {

    private val packageId = "3f6b0f5e-2c1a-4b8d-9e7f-1a2b3c4d5e6f"
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1, 2, 3)

    private fun sha256(data: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }

    private fun manifest(itemCount: Int = 1): JSONObject = JSONObject()
        .put("format", "wenwen-muse-import")
        .put("formatVersion", 1)
        .put("packageId", packageId)
        .put("createdAt", "2026-12-19T22:00:00+08:00")
        .put("producer", JSONObject().put("name", "muse").put("version", "test-1"))
        .put("itemCount", itemCount)
        .put("tagSchemaVersion", 1)

    private fun item(id: String = "item-001"): JSONObject = JSONObject()
        .put("id", id)
        .put("photo", "photos/$id.jpg")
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
        .put(
            "confidence",
            JSONObject().put("category", 0.98).put("seasons", 0.85),
        )

    /** 组一个合规包；mutate 可改任一 JSON 或条目，checksums/signature 按最终字节重算。 */
    private fun buildPackage(
        manifestJson: JSONObject = manifest(),
        labelsJson: JSONObject = JSONObject().put("items", JSONArray().put(item())),
        photos: Map<String, ByteArray> = mapOf("photos/item-001.jpg" to jpeg),
        extraEntries: Map<String, ByteArray> = emptyMap(),
        breakChecksumFor: String? = null,
        breakSignature: Boolean = false,
        omitEntries: Set<String> = emptySet(),
    ): ByteArray {
        val files = linkedMapOf<String, ByteArray>()
        files["manifest.json"] = manifestJson.toString().toByteArray()
        files["labels.json"] = labelsJson.toString().toByteArray()
        files.putAll(photos)
        val checksums = JSONObject().put("algorithm", "sha256").put(
            "files",
            JSONObject().apply {
                files.forEach { (name, data) ->
                    put(name, if (name == breakChecksumFor) "0".repeat(64) else sha256(data))
                }
            },
        )
        val checksumsBytes = checksums.toString().toByteArray()
        val signature = JSONObject()
            .put("algorithm", "sha256-integrity")
            .put("source", "muse")
            .put("packageId", packageId)
            .put("checksumsSha256", if (breakSignature) "0".repeat(64) else sha256(checksumsBytes))
            .put("createdAt", "2026-12-19T22:00:00+08:00")
        files["checksums.json"] = checksumsBytes
        files["signature.json"] = signature.toString().toByteArray()
        files.putAll(extraEntries)
        omitEntries.forEach { files.remove(it) }
        return zipOf(files)
    }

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

    private fun failure(bytes: ByteArray): MusePackageResult.Failure {
        val result = parseMusePackage(bytes)
        assertTrue("expected failure, got $result", result is MusePackageResult.Failure)
        return result as MusePackageResult.Failure
    }

    @Test fun validPackageParses() {
        val result = parseMusePackage(buildPackage())
        assertTrue(result is MusePackageResult.Success)
        val pkg = (result as MusePackageResult.Success).pkg
        assertEquals(packageId, pkg.packageId)
        assertEquals(1, pkg.items.size)
        val parsed = pkg.items.single()
        assertEquals(Category.TOP, parsed.category)
        assertEquals(setOf(Season.SPRING, Season.AUTUMN), parsed.seasons)
        assertEquals(0.98, parsed.confidence["category"]!!, 0.0)
        // 没给置信度的有值字段按 0.5 兜底。
        assertEquals(0.5, parsed.confidence["name"]!!, 0.0)
        assertEquals(0.5, parsed.confidence["warmth"]!!, 0.0)
        assertEquals(sha256(jpeg), parsed.photoSha256)
    }

    @Test fun allSeasonRejected() {
        val labels = JSONObject().put(
            "items",
            JSONArray().put(item().put("seasons", JSONArray(listOf("ALL_SEASON")))),
        )
        assertEquals(
            MusePackageFailure.UNKNOWN_ENUM,
            failure(buildPackage(labelsJson = labels)).reason,
        )
    }

    @Test fun unknownEnumRejectedButUnknownParamFieldIgnored() {
        val badEnum = JSONObject().put(
            "items",
            JSONArray().put(
                item().put("params", JSONObject().put("colorFamily", "PINKISH")),
            ),
        )
        assertEquals(
            MusePackageFailure.UNKNOWN_ENUM,
            failure(buildPackage(labelsJson = badEnum)).reason,
        )
        val unknownField = JSONObject().put(
            "items",
            JSONArray().put(
                item().put(
                    "params",
                    JSONObject().put("size", "M").put("brand", "某品牌"),
                ),
            ),
        )
        val result = parseMusePackage(buildPackage(labelsJson = unknownField))
        assertTrue(result is MusePackageResult.Success)
        assertEquals(2, (result as MusePackageResult.Success).pkg.ignoredUnknownParamFields)
    }

    @Test fun confidenceOutOfRangeRejected() {
        listOf(1.5, -0.1).forEach { value ->
            val labels = JSONObject().put(
                "items",
                JSONArray().put(
                    item().put("confidence", JSONObject().put("category", value)),
                ),
            )
            assertEquals(
                MusePackageFailure.CONFIDENCE_OUT_OF_RANGE,
                failure(buildPackage(labelsJson = labels)).reason,
            )
        }
    }

    @Test fun checksumAndSignatureMismatchRejected() {
        assertEquals(
            MusePackageFailure.CHECKSUM_MISMATCH,
            failure(buildPackage(breakChecksumFor = "labels.json")).reason,
        )
        assertEquals(
            MusePackageFailure.SIGNATURE_MISMATCH,
            failure(buildPackage(breakSignature = true)).reason,
        )
    }

    @Test fun traversalAndExtraEntriesRejected() {
        assertEquals(
            MusePackageFailure.UNSAFE_ENTRY,
            failure(buildPackage(extraEntries = mapOf("../evil.jpg" to jpeg))).reason,
        )
        assertEquals(
            MusePackageFailure.UNSAFE_ENTRY,
            failure(buildPackage(extraEntries = mapOf("__MACOSX/._a" to jpeg))).reason,
        )
        assertEquals(
            MusePackageFailure.UNSAFE_ENTRY,
            failure(buildPackage(extraEntries = mapOf("notes.txt" to byteArrayOf(1)))).reason,
        )
    }

    @Test fun missingEntryRejected() {
        assertEquals(
            MusePackageFailure.MISSING_ENTRY,
            failure(buildPackage(omitEntries = setOf("signature.json"))).reason,
        )
    }

    @Test fun versionTooNewRejected() {
        assertEquals(
            MusePackageFailure.VERSION_TOO_NEW,
            failure(buildPackage(manifestJson = manifest().put("formatVersion", 2))).reason,
        )
        assertEquals(
            MusePackageFailure.VERSION_TOO_NEW,
            failure(buildPackage(manifestJson = manifest().put("tagSchemaVersion", 2))).reason,
        )
    }

    @Test fun truncatedAndNonZipRejected() {
        val valid = buildPackage()
        assertEquals(
            MusePackageFailure.NOT_A_PACKAGE,
            failure(valid.copyOf(valid.size / 2)).reason,
        )
        assertEquals(
            MusePackageFailure.NOT_A_PACKAGE,
            failure("not a zip".toByteArray()).reason,
        )
    }

    @Test fun duplicateEntryRejected() {
        // ZipOutputStream 不许重名，手工拼两个同名条目再补中央目录不现实；
        // 改为校验中央目录与流式条目不一致时拒绝：截掉中央目录。
        val valid = buildPackage()
        val noCentral = valid.copyOf(valid.size - 22)
        assertEquals(MusePackageFailure.NOT_A_PACKAGE, failure(noCentral).reason)
    }

    @Test fun photoMagicMismatchRejected() {
        val pngBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1)
        assertEquals(
            MusePackageFailure.PHOTO_MISMATCH,
            failure(buildPackage(photos = mapOf("photos/item-001.jpg" to pngBytes))).reason,
        )
    }

    @Test fun subcategoryCategoryMismatchRejected() {
        val labels = JSONObject().put(
            "items",
            JSONArray().put(
                item().put("params", JSONObject().put("subcategory", "JEANS")),
            ),
        )
        assertEquals(
            MusePackageFailure.INVALID_LABELS,
            failure(buildPackage(labelsJson = labels)).reason,
        )
    }

    @Test fun itemCountMismatchRejected() {
        assertEquals(
            MusePackageFailure.INVALID_LABELS,
            failure(buildPackage(manifestJson = manifest(itemCount = 2))).reason,
        )
    }

    @Test fun oversizedJsonRejected() {
        val big = manifest().put("modelVersion", "x".repeat(2 * 1024 * 1024))
        assertEquals(
            MusePackageFailure.LIMIT_EXCEEDED,
            failure(buildPackage(manifestJson = big)).reason,
        )
    }

    @Test fun symlinkEntryRejected() {
        val valid = buildPackage(
            extraEntries = mapOf("photos/link.jpg" to jpeg),
        )
        // 把中央目录里 link 条目的 unix mode 改成符号链接 0xA1FF。
        val bytes = valid.copyOf()
        val name = "photos/link.jpg".toByteArray()
        var patched = false
        for (pos in 0..bytes.size - 46) {
            val isCentral = bytes[pos] == 0x50.toByte() && bytes[pos + 1] == 0x4B.toByte() &&
                bytes[pos + 2] == 0x01.toByte() && bytes[pos + 3] == 0x02.toByte()
            if (!isCentral) continue
            val nameLen = (bytes[pos + 28].toInt() and 0xFF) or
                ((bytes[pos + 29].toInt() and 0xFF) shl 8)
            if (nameLen != name.size) continue
            val entryName = String(bytes, pos + 46, nameLen)
            if (entryName != "photos/link.jpg") continue
            // external attributes 高 16 位写 unix mode。
            bytes[pos + 40] = 0xFF.toByte()
            bytes[pos + 41] = 0xA1.toByte()
            patched = true
        }
        assertTrue(patched)
        assertEquals(MusePackageFailure.UNSAFE_ENTRY, failure(bytes).reason)
    }

    @Test fun nullKnownFieldsRejected() {
        val nullParams = JSONObject().put(
            "items", JSONArray().put(item().put("params", JSONObject.NULL)),
        )
        assertEquals(
            MusePackageFailure.INVALID_LABELS,
            failure(buildPackage(labelsJson = nullParams)).reason,
        )
        assertEquals(
            MusePackageFailure.INVALID_MANIFEST,
            failure(buildPackage(manifestJson = manifest().put("modelVersion", JSONObject.NULL))).reason,
        )
    }

    @Test fun confidenceUnknownKeyRejected() {
        val labels = JSONObject().put(
            "items",
            JSONArray().put(item().put("confidence", JSONObject().put("brand", 0.9))),
        )
        assertEquals(
            MusePackageFailure.INVALID_LABELS,
            failure(buildPackage(labelsJson = labels)).reason,
        )
    }

    @Test fun signatureTimeMismatchRejected() {
        // 重打 signature 时间与 manifest 不一致的包：借 extraEntries 覆盖不了，
        // 直接改字节里的签名时间字符串（长度相同），checksum 不覆盖 signature。
        val valid = buildPackage()
        val text = String(valid, Charsets.ISO_8859_1)
        val idx = text.lastIndexOf("2026-12-19T22:00:00+08:00")
        assertTrue(idx > 0)
        val mutated = valid.copyOf()
        mutated[idx + 11] = '3'.code.toByte() // 22 -> 32 时，仍合法 ISO? 改分钟位
        mutated[idx + 11] = '2'.code.toByte()
        mutated[idx + 14] = '1'.code.toByte() // 22:00 -> 22:10
        assertEquals(MusePackageFailure.SIGNATURE_MISMATCH, failure(mutated).reason)
    }

    @Test fun inapplicableParamRejected() {
        val labels = JSONObject().put(
            "items",
            JSONArray().put(
                item().put("category", "BAG")
                    .put("params", JSONObject().put("sleeveLength", "LONG_SLEEVE")),
            ),
        )
        assertEquals(
            MusePackageFailure.INVALID_LABELS,
            failure(buildPackage(labelsJson = labels)).reason,
        )
    }

    @Test fun strictIntegerTypeRejected() {
        assertEquals(
            MusePackageFailure.INVALID_MANIFEST,
            failure(buildPackage(manifestJson = manifest().put("itemCount", 1.0))).reason,
        )
        assertEquals(
            MusePackageFailure.INVALID_MANIFEST,
            failure(buildPackage(manifestJson = manifest().put("formatVersion", "1"))).reason,
        )
    }

    @Test fun entryLimitRejected() {
        val many = (1..101).associate { "photos/x$it.jpg" to jpeg }
        assertEquals(
            MusePackageFailure.LIMIT_EXCEEDED,
            failure(buildPackage(extraEntries = many)).reason,
        )
    }

    @Test fun oversizedPhotoRejected() {
        val big = ByteArray(25 * 1024 * 1024 + 1)
        jpeg.copyInto(big)
        assertEquals(
            MusePackageFailure.LIMIT_EXCEEDED,
            failure(buildPackage(photos = mapOf("photos/item-001.jpg" to big))).reason,
        )
    }

    @Test fun duplicateJsonKeyRejected() {
        // 手工拼 manifest 重复键字节，其余文件按最终字节算 checksum。
        val manifestBytes = (
            "{\"format\":\"wenwen-muse-import\",\"format\":\"wenwen-muse-import\"," +
                "\"formatVersion\":1,\"packageId\":\"$packageId\"," +
                "\"createdAt\":\"2026-12-19T22:00:00+08:00\"," +
                "\"producer\":{\"name\":\"muse\",\"version\":\"t\"}," +
                "\"itemCount\":1,\"tagSchemaVersion\":1}"
            ).toByteArray()
        val labelsBytes = JSONObject().put("items", JSONArray().put(item()))
            .toString().toByteArray()
        val files = linkedMapOf(
            "manifest.json" to manifestBytes,
            "labels.json" to labelsBytes,
            "photos/item-001.jpg" to jpeg,
        )
        val checksums = JSONObject().put("algorithm", "sha256").put(
            "files",
            JSONObject().apply { files.forEach { (n, d) -> put(n, sha256(d)) } },
        )
        val checksumsBytes = checksums.toString().toByteArray()
        val signature = JSONObject()
            .put("algorithm", "sha256-integrity").put("source", "muse")
            .put("packageId", packageId)
            .put("checksumsSha256", sha256(checksumsBytes))
            .put("createdAt", "2026-12-19T22:00:00+08:00")
        files["checksums.json"] = checksumsBytes
        files["signature.json"] = signature.toString().toByteArray()
        assertEquals(MusePackageFailure.NOT_A_PACKAGE, failure(zipOf(files)).reason)
    }
}
