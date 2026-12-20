package com.wenwen.wardrobe.data.imports.muse

import com.wenwen.wardrobe.domain.model.PhotoKind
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

/** Issue #271：Muse 结果包 v2 多图解析、限额与整包拒绝，v1 兼容。 */
@RunWith(RobolectricTestRunner::class)
class MusePackageParserV2Test {

    private val packageId = "3f6b0f5e-2c1a-4b8d-9e7f-1a2b3c4d5e6f"

    private fun sha256(data: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(data)
            .joinToString("") { "%02x".format(it) }

    private fun jpeg(seed: Int) =
        byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), seed.toByte(), 2, 3)

    private fun photoJson(
        id: String,
        index: Int,
        sortOrder: Int = index - 1,
        isCover: Boolean = index == 1,
        caption: String? = "角度$index",
        kind: String? = "FLAT",
    ): JSONObject {
        val obj = JSONObject()
            .put("file", "photos/$id-%02d.jpg".format(index))
            .put("sortOrder", sortOrder)
            .put("isCover", isCover)
        if (caption != null) obj.put("caption", caption)
        if (kind != null) obj.put("kind", kind)
        return obj
    }

    private fun itemJson(id: String, photoCount: Int = 2): JSONObject = JSONObject()
        .put("id", id)
        .put("photos", JSONArray((1..photoCount).map { photoJson(id, it) }))
        .put("name", "黑色皮鞋")
        .put("category", "SHOES")
        .put("seasons", JSONArray(listOf("SPRING", "AUTUMN")))
        .put("params", JSONObject())
        .put(
            "confidence",
            JSONObject().put("name", 0.95).put("category", 0.98).put("seasons", 0.95),
        )

    private fun photosOf(id: String, count: Int, seedBase: Int): Map<String, ByteArray> =
        (1..count).associate { "photos/$id-%02d.jpg".format(it) to jpeg(seedBase + it) }

    private fun buildPackage(
        formatVersion: Int = 2,
        items: List<JSONObject> = listOf(itemJson("item-001")),
        photos: Map<String, ByteArray> = photosOf("item-001", 2, 0),
    ): ByteArray {
        val manifest = JSONObject()
            .put("format", "wenwen-muse-import")
            .put("formatVersion", formatVersion)
            .put("packageId", packageId)
            .put("createdAt", "2026-12-20T14:36:46+08:00")
            .put("producer", JSONObject().put("name", "muse").put("version", "test-2"))
            .put("itemCount", items.size)
            .put("tagSchemaVersion", 1)
        val files = linkedMapOf<String, ByteArray>()
        files["manifest.json"] = manifest.toString().toByteArray()
        files["labels.json"] = JSONObject()
            .put("items", JSONArray(items)).toString().toByteArray()
        files.putAll(photos)
        val checksums = JSONObject().put("algorithm", "sha256").put(
            "files",
            JSONObject().apply { files.forEach { (n, d) -> put(n, sha256(d)) } },
        )
        val checksumsBytes = checksums.toString().toByteArray()
        val signature = JSONObject()
            .put("algorithm", "sha256-integrity")
            .put("source", "muse")
            .put("packageId", packageId)
            .put("checksumsSha256", sha256(checksumsBytes))
            .put("createdAt", "2026-12-20T14:36:46+08:00")
        files["checksums.json"] = checksumsBytes
        files["signature.json"] = signature.toString().toByteArray()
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

    private fun success(bytes: ByteArray): MusePackage {
        val result = parseMusePackage(bytes)
        assertTrue("expected success, got $result", result is MusePackageResult.Success)
        return (result as MusePackageResult.Success).pkg
    }

    private fun failure(bytes: ByteArray): MusePackageResult.Failure {
        val result = parseMusePackage(bytes)
        assertTrue("expected failure, got $result", result is MusePackageResult.Failure)
        return result as MusePackageResult.Failure
    }

    @Test fun v2MultiPhotoParsesCoverCaptionKind() {
        val item = itemJson("item-001", 3)
        // 封面不在第一张、数组顺序与 sortOrder 不一致，解析后按 sortOrder 排。
        val photos = item.getJSONArray("photos")
        photos.getJSONObject(0).put("isCover", false)
        photos.getJSONObject(1).put("isCover", true).put("caption", "侧面")
            .put("kind", "WORN")
        val pkg = success(buildPackage(items = listOf(item), photos = photosOf("item-001", 3, 0)))
        assertEquals(2, pkg.formatVersion)
        assertEquals(3, pkg.photoCount)
        val parsed = pkg.items.single()
        assertEquals(listOf(0, 1, 2), parsed.photos.map { it.sortOrder })
        assertEquals("photos/item-001-02.jpg", parsed.photoEntry)
        assertEquals(sha256(jpeg(2)), parsed.photoSha256)
        val cover = parsed.photos.first { it.isCover }
        assertEquals("侧面", cover.caption)
        assertEquals(PhotoKind.WORN, cover.kind)
    }

    @Test fun sampleScale54Items108PhotosParses() {
        // 样本口径：54 件 108 图（1 张 14 件、2 张 34 件、4 张 4 件、5 张 2 件）。
        val counts = List(14) { 1 } + List(34) { 2 } + List(4) { 4 } + List(2) { 5 }
        val items = counts.mapIndexed { i, count -> itemJson("item-%03d".format(i + 1), count) }
        val photos = counts.flatMapIndexed { i, count ->
            photosOf("item-%03d".format(i + 1), count, i * 10).entries
        }.associate { it.key to it.value }
        val pkg = success(buildPackage(items = items, photos = photos))
        assertEquals(54, pkg.items.size)
        assertEquals(108, pkg.photoCount)
        assertEquals(54, pkg.items.count { item -> item.photos.count { it.isCover } == 1 })
    }

    @Test fun perItemNineOkTenRejected() {
        val nine = success(
            buildPackage(
                items = listOf(itemJson("item-001", 9)),
                photos = photosOf("item-001", 9, 0),
            ),
        )
        assertEquals(9, nine.photoCount)
        assertEquals(
            MusePackageFailure.LIMIT_EXCEEDED,
            failure(
                buildPackage(
                    items = listOf(itemJson("item-001", 10)),
                    photos = photosOf("item-001", 10, 0),
                ),
            ).reason,
        )
    }

    @Test fun totalPhotos300Ok301Rejected() {
        fun pack(totalItems: Int, lastCount: Int): ByteArray {
            val counts = List(totalItems - 1) { 3 } + listOf(lastCount)
            val items = counts.mapIndexed { i, c -> itemJson("item-%03d".format(i + 1), c) }
            val photos = counts.flatMapIndexed { i, c ->
                photosOf("item-%03d".format(i + 1), c, i * 3).entries
            }.associate { it.key to it.value }
            return buildPackage(items = items, photos = photos)
        }
        // 99 件各 3 张加 1 件 3 张 = 100 件 300 图，条目 304 边界。
        val ok = success(pack(100, 3))
        assertEquals(100, ok.items.size)
        assertEquals(300, ok.photoCount)
        // 301 图：条目 305 先撞条目上限，同样整包拒绝。
        assertEquals(
            MusePackageFailure.LIMIT_EXCEEDED,
            failure(pack(100, 4)).reason,
        )
    }

    @Test fun coverMissingOrDoubleRejected() {
        val none = itemJson("item-001")
        none.getJSONArray("photos").getJSONObject(0).put("isCover", false)
        assertEquals(
            MusePackageFailure.INVALID_LABELS,
            failure(buildPackage(items = listOf(none))).reason,
        )
        val double = itemJson("item-001")
        double.getJSONArray("photos").getJSONObject(1).put("isCover", true)
        assertEquals(
            MusePackageFailure.INVALID_LABELS,
            failure(buildPackage(items = listOf(double))).reason,
        )
        val missing = itemJson("item-001")
        missing.getJSONArray("photos").getJSONObject(0).remove("isCover")
        assertEquals(
            MusePackageFailure.INVALID_LABELS,
            failure(buildPackage(items = listOf(missing))).reason,
        )
    }

    @Test fun sortOrderDuplicateCaptionTooLongKindUnknownRejected() {
        val dupSort = itemJson("item-001")
        dupSort.getJSONArray("photos").getJSONObject(1).put("sortOrder", 0)
        assertEquals(
            MusePackageFailure.INVALID_LABELS,
            failure(buildPackage(items = listOf(dupSort))).reason,
        )
        val longCaption = itemJson("item-001")
        longCaption.getJSONArray("photos").getJSONObject(0)
            .put("caption", "长".repeat(31))
        assertEquals(
            MusePackageFailure.INVALID_LABELS,
            failure(buildPackage(items = listOf(longCaption))).reason,
        )
        val badKind = itemJson("item-001")
        badKind.getJSONArray("photos").getJSONObject(0).put("kind", "SIDE")
        assertEquals(
            MusePackageFailure.UNKNOWN_ENUM,
            failure(buildPackage(items = listOf(badKind))).reason,
        )
    }

    @Test fun duplicateReferenceAndSameItemDuplicateHashRejected() {
        val dupRef = itemJson("item-001")
        dupRef.getJSONArray("photos").getJSONObject(1)
            .put("file", "photos/item-001-01.jpg")
        assertEquals(
            MusePackageFailure.PHOTO_MISMATCH,
            failure(buildPackage(items = listOf(dupRef))).reason,
        )
        val sameBytes = mapOf(
            "photos/item-001-01.jpg" to jpeg(1),
            "photos/item-001-02.jpg" to jpeg(1),
        )
        assertEquals(
            MusePackageFailure.PHOTO_MISMATCH,
            failure(buildPackage(photos = sameBytes)).reason,
        )
        // 有图没标签、标签指向不存在的图都整包拒绝。
        val extra = photosOf("item-001", 2, 0) + ("photos/item-001-03.jpg" to jpeg(9))
        assertEquals(
            MusePackageFailure.PHOTO_MISMATCH,
            failure(buildPackage(photos = extra)).reason,
        )
    }

    @Test fun v1CompatAndVersionFieldMismatchRejected() {
        val v1Item = JSONObject()
            .put("id", "item-001")
            .put("photo", "photos/item-001.jpg")
            .put("name", "粉色针织开衫")
            .put("category", "TOP")
            .put("seasons", JSONArray(listOf("SPRING")))
            .put("params", JSONObject())
        val pkg = success(
            buildPackage(
                formatVersion = 1,
                items = listOf(v1Item),
                photos = mapOf("photos/item-001.jpg" to jpeg(1)),
            ),
        )
        assertEquals(1, pkg.formatVersion)
        assertEquals(1, pkg.photoCount)
        assertTrue(pkg.items.single().photos.single().isCover)
        // v2 带单 photo 字段、v1 带 photos 数组都拒绝，口径不混。
        val v2WithPhoto = itemJson("item-001").put("photo", "photos/item-001-01.jpg")
        assertEquals(
            MusePackageFailure.INVALID_LABELS,
            failure(buildPackage(items = listOf(v2WithPhoto))).reason,
        )
        val v1WithPhotos = JSONObject(v1Item.toString())
            .put("photos", JSONArray().put(photoJson("item-001", 1)))
        assertEquals(
            MusePackageFailure.INVALID_LABELS,
            failure(
                buildPackage(
                    formatVersion = 1,
                    items = listOf(v1WithPhotos),
                    photos = mapOf("photos/item-001.jpg" to jpeg(1)),
                ),
            ).reason,
        )
    }
}
