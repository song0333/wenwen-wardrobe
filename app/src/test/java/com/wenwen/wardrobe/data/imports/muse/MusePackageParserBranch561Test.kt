package com.wenwen.wardrobe.data.imports.muse

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.PhotoKind
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Issue #561（B2A）：Muse 标签包解析拒绝契约补分支。
 * 每条变体断言失败原因与文案关键词；成功变体断言解析结果与副作用字段。
 * 整包拒绝、零部分成功是契约，任何一处放宽都应在这里变红。
 */
@RunWith(RobolectricTestRunner::class)
class MusePackageParserBranch561Test {

    private val packageId = "3f6b0f5e-2c1a-4b8d-9e7f-1a2b3c4d5e6f"
    private val createdAt = "2026-12-19T22:00:00+08:00"
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1, 2, 3)

    private fun sha256(data: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(data)
            .joinToString("") { "%02x".format(it) }

    private fun manifest(version: Int = 1, itemCount: Int = 1): JSONObject = JSONObject()
        .put("format", "wenwen-muse-import")
        .put("formatVersion", version)
        .put("packageId", packageId)
        .put("createdAt", createdAt)
        .put("producer", JSONObject().put("name", "muse").put("version", "test-1"))
        .put("itemCount", itemCount)
        .put("tagSchemaVersion", 1)

    private fun item(id: String = "item-001"): JSONObject = JSONObject()
        .put("id", id)
        .put("photo", "photos/$id.jpg")
        .put("name", "粉色针织开衫")
        .put("category", "TOP")
        .put("seasons", JSONArray(listOf("SPRING", "AUTUMN")))
        .put("params", JSONObject().put("subcategory", "CARDIGAN").put("warmth", 3))

    private fun photoJson(
        id: String = "item-001",
        index: Int = 1,
        sortOrder: Any = index - 1,
        isCover: Any = index == 1,
    ): JSONObject = JSONObject()
        .put("file", "photos/$id-%02d.jpg".format(index))
        .put("sortOrder", sortOrder)
        .put("isCover", isCover)

    private fun itemV2(id: String = "item-001", photoCount: Int = 2): JSONObject = JSONObject()
        .put("id", id)
        .put("photos", JSONArray((1..photoCount).map { photoJson(id, it) }))
        .put("name", "黑色皮鞋")
        .put("category", "SHOES")
        .put("seasons", JSONArray(listOf("SPRING")))
        .put("params", JSONObject())

    private fun photosV2(id: String = "item-001", count: Int = 2): Map<String, ByteArray> =
        (1..count).associate {
            "photos/$id-%02d.jpg".format(it) to
                byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), it.toByte(), 9)
        }

    /**
     * 组包：checksums/signature 按最终 JSON 字节重算，mutate 钩子在重算后改校验表本身；
     * rawOverrides 在最后替换条目字节（解析在校验之前拒绝的场景用）。
     */
    private fun build(
        manifestJson: JSONObject = manifest(),
        labelsJson: JSONObject = JSONObject().put("items", JSONArray().put(item())),
        photos: Map<String, ByteArray> = mapOf("photos/item-001.jpg" to jpeg),
        checksumsMutate: (JSONObject) -> Unit = {},
        signatureMutate: (JSONObject) -> Unit = {},
        rawOverrides: Map<String, ByteArray> = emptyMap(),
        extraEntries: Map<String, ByteArray> = emptyMap(),
        omitEntries: Set<String> = emptySet(),
    ): ByteArray {
        val files = linkedMapOf<String, ByteArray>()
        files["manifest.json"] = manifestJson.toString().toByteArray()
        files["labels.json"] = labelsJson.toString().toByteArray()
        files.putAll(photos)
        val checksums = JSONObject().put("algorithm", "sha256").put(
            "files",
            JSONObject().apply { files.forEach { (n, d) -> put(n, sha256(d)) } },
        )
        checksumsMutate(checksums)
        val checksumsBytes = checksums.toString().toByteArray()
        val signature = JSONObject()
            .put("algorithm", "sha256-integrity")
            .put("source", "muse")
            .put("packageId", packageId)
            .put("checksumsSha256", sha256(checksumsBytes))
            .put("createdAt", createdAt)
        signatureMutate(signature)
        files["checksums.json"] = checksumsBytes
        files["signature.json"] = signature.toString().toByteArray()
        files.putAll(extraEntries)
        files.putAll(rawOverrides)
        omitEntries.forEach { files.remove(it) }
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

    private fun expectFailure(
        bytes: ByteArray,
        reason: MusePackageFailure,
        messagePart: String,
    ) {
        val result = parseMusePackage(bytes)
        assertTrue("expected failure $reason, got $result", result is MusePackageResult.Failure)
        val failure = result as MusePackageResult.Failure
        assertEquals(reason, failure.reason)
        assertTrue(
            "message '${failure.message}' should contain '$messagePart'",
            failure.message.contains(messagePart),
        )
    }

    private fun expectSuccess(bytes: ByteArray): MusePackage {
        val result = parseMusePackage(bytes)
        assertTrue("expected success, got $result", result is MusePackageResult.Success)
        return (result as MusePackageResult.Success).pkg
    }

    private fun labelsOf(vararg items: JSONObject): JSONObject =
        JSONObject().put("items", JSONArray(items.toList()))

    // ---- 身份相等语义 ----

    @Test fun photoAndItemEqualityByIdentityFieldsOnly() {
        val a = MusePackagePhoto("photos/a.jpg", jpeg, "aa", 0, true)
        val sameIdentity = MusePackagePhoto("photos/a.jpg", byteArrayOf(9), "aa", 3, false)
        val diffEntry = MusePackagePhoto("photos/b.jpg", jpeg, "aa", 0, true)
        val diffSha = MusePackagePhoto("photos/a.jpg", jpeg, "bb", 0, true)
        assertEquals(a, sameIdentity)
        assertEquals(a.hashCode(), sameIdentity.hashCode())
        assertFalse(a == diffEntry)
        assertFalse(a == diffSha)
        assertFalse(a.equals("photos/a.jpg"))
        assertFalse(a.equals(null))

        fun pkgItem(id: String, sha: String) = MusePackageItem(
            id = id, photoEntry = "photos/$id.jpg", photoBytes = jpeg,
            photoSha256 = sha, photos = listOf(a), name = "x",
            category = Category.TOP, seasons = emptySet(),
            params = com.wenwen.wardrobe.domain.model.ItemTagParams(),
            confidence = emptyMap(), ignoredUnknownParamFields = 0,
        )
        assertEquals(pkgItem("i1", "aa"), pkgItem("i1", "aa"))
        assertEquals(pkgItem("i1", "aa").hashCode(), pkgItem("i1", "aa").hashCode())
        assertFalse(pkgItem("i1", "aa") == pkgItem("i2", "aa"))
        assertFalse(pkgItem("i1", "aa") == pkgItem("i1", "bb"))
        assertFalse(pkgItem("i1", "aa").equals(42))
    }

    // ---- manifest 拒绝矩阵 ----

    @Test fun manifestRejections() {
        val cases: List<Triple<(JSONObject) -> Unit, MusePackageFailure, String>> = listOf(
            Triple({ it.put("format", "other") }, MusePackageFailure.INVALID_MANIFEST, "这不是"),
            Triple({ it.put("format", 3) }, MusePackageFailure.INVALID_MANIFEST, "format"),
            Triple({ it.put("format", "  ") }, MusePackageFailure.INVALID_MANIFEST, "format"),
            Triple({ it.remove("format") }, MusePackageFailure.INVALID_MANIFEST, "format"),
            Triple({ it.put("formatVersion", 0) }, MusePackageFailure.INVALID_MANIFEST, "版本不合法"),
            Triple({ it.put("formatVersion", -1) }, MusePackageFailure.INVALID_MANIFEST, "版本不合法"),
            Triple({ it.put("formatVersion", "1") }, MusePackageFailure.INVALID_MANIFEST, "formatVersion"),
            Triple({ it.put("formatVersion", 1.5) }, MusePackageFailure.INVALID_MANIFEST, "formatVersion"),
            Triple(
                { it.put("formatVersion", 3_000_000_000L) },
                MusePackageFailure.INVALID_MANIFEST, "formatVersion",
            ),
            Triple({ it.put("tagSchemaVersion", 0) }, MusePackageFailure.INVALID_MANIFEST, "标签版本不合法"),
            Triple({ it.put("tagSchemaVersion", 2) }, MusePackageFailure.VERSION_TOO_NEW, "标签版本太新"),
            Triple({ it.put("packageId", "not-a-uuid") }, MusePackageFailure.INVALID_MANIFEST, "包编号"),
            Triple({ it.put("createdAt", "2026-13-40") }, MusePackageFailure.INVALID_MANIFEST, "时间格式"),
            Triple({ it.remove("producer") }, MusePackageFailure.INVALID_MANIFEST, "产包信息"),
            Triple(
                { it.put("producer", JSONObject().put("name", "other").put("version", "1")) },
                MusePackageFailure.INVALID_MANIFEST, "产包来源",
            ),
            Triple(
                { it.put("producer", JSONObject().put("name", "muse").put("version", " ")) },
                MusePackageFailure.INVALID_MANIFEST, "version",
            ),
            Triple({ it.put("itemCount", 0) }, MusePackageFailure.LIMIT_EXCEEDED, "单品数量"),
            Triple({ it.put("itemCount", 101) }, MusePackageFailure.LIMIT_EXCEEDED, "单品数量"),
            Triple({ it.put("modelVersion", JSONObject.NULL) }, MusePackageFailure.INVALID_MANIFEST, "不能为 null"),
            Triple({ it.put("modelVersion", 7) }, MusePackageFailure.INVALID_MANIFEST, "modelVersion"),
            Triple({ it.put("promptVersion", JSONObject.NULL) }, MusePackageFailure.INVALID_MANIFEST, "不能为 null"),
            Triple({ it.put("promptVersion", true) }, MusePackageFailure.INVALID_MANIFEST, "promptVersion"),
        )
        cases.forEach { (mutate, reason, part) ->
            val m = manifest().also(mutate)
            expectFailure(build(manifestJson = m), reason, part)
        }
        // model/prompt 版本齐全时原样透传到包结果。
        val pkg = expectSuccess(
            build(manifestJson = manifest().put("modelVersion", "m1").put("promptVersion", "p1")),
        )
        assertEquals("m1", pkg.modelVersion)
        assertEquals("p1", pkg.promptVersion)
        assertEquals(1, pkg.formatVersion)
        assertEquals(1, pkg.photoCount)
    }

    // ---- labels / item 拒绝矩阵 ----

    @Test fun labelsAndItemRejections() {
        expectFailure(
            build(labelsJson = JSONObject()),
            MusePackageFailure.INVALID_LABELS, "缺少标签列表",
        )
        expectFailure(
            build(labelsJson = JSONObject().put("items", "x")),
            MusePackageFailure.INVALID_LABELS, "缺少标签列表",
        )
        expectFailure(
            build(labelsJson = JSONObject().put("items", JSONArray().put("x"))),
            MusePackageFailure.INVALID_LABELS, "标签不合法",
        )
        val itemCases: List<Triple<(JSONObject) -> Unit, MusePackageFailure, String>> = listOf(
            Triple({ it.put("id", "bad id!") }, MusePackageFailure.INVALID_LABELS, "单品编号不合法"),
            Triple({ it.put("id", "x".repeat(65)) }, MusePackageFailure.INVALID_LABELS, "单品编号不合法"),
            Triple({ it.put("name", "长".repeat(31)) }, MusePackageFailure.INVALID_LABELS, "名称最长"),
            Triple({ it.put("category", "HAT") }, MusePackageFailure.UNKNOWN_ENUM, "不认识的标签值"),
            Triple({ it.put("params", JSONObject.NULL) }, MusePackageFailure.INVALID_LABELS, "参数不能为 null"),
            Triple({ it.put("params", "x") }, MusePackageFailure.INVALID_LABELS, "参数不合法"),
            Triple({ it.put("photos", JSONArray()) }, MusePackageFailure.INVALID_LABELS, "旧版结果包"),
            Triple({ it.put("photo", "photos/item-001.gif") }, MusePackageFailure.PHOTO_MISMATCH, "照片路径不合法"),
            Triple({ it.put("photo", "photos/other.jpg") }, MusePackageFailure.PHOTO_MISMATCH, "照片和标签对不上"),
            Triple({ it.put("seasons", JSONArray()) }, MusePackageFailure.INVALID_LABELS, "季节应在"),
            Triple(
                { it.put("seasons", JSONArray(listOf("SPRING", "SUMMER", "AUTUMN", "WINTER", "SPRING"))) },
                MusePackageFailure.INVALID_LABELS, "季节应在",
            ),
            Triple({ it.put("seasons", JSONArray().put(3)) }, MusePackageFailure.INVALID_LABELS, "季节不合法"),
            Triple(
                { it.put("seasons", JSONArray(listOf("SPRING", "SPRING"))) },
                MusePackageFailure.INVALID_LABELS, "季节不能重复",
            ),
            Triple({ it.remove("seasons") }, MusePackageFailure.INVALID_LABELS, "缺少季节"),
        )
        itemCases.forEach { (mutate, reason, part) ->
            expectFailure(build(labelsJson = labelsOf(item().also(mutate))), reason, part)
        }
        // 编号重复：两件同 id（照片各一份）整包拒绝。
        expectFailure(
            build(
                manifestJson = manifest(itemCount = 2),
                labelsJson = labelsOf(item(), item()),
                photos = mapOf(
                    "photos/item-001.jpg" to jpeg,
                    "photos/item-002.jpg" to jpeg,
                ),
            ),
            MusePackageFailure.INVALID_LABELS, "单品编号重复",
        )
        // params 缺席合法，置信度只剩身份三键且默认 0.5。
        val noParams = item().also { it.remove("params") }
        val pkg = expectSuccess(build(labelsJson = labelsOf(noParams)))
        assertEquals(setOf("category", "name", "seasons"), pkg.items.single().confidence.keys)
        assertTrue(pkg.items.single().confidence.values.all { it == 0.5 })
    }

    // ---- 照片魔数各格式 ----

    @Test fun photoMagicPerExtension() {
        fun pkgWith(ext: String, bytes: ByteArray): ByteArray {
            val it = item().put("photo", "photos/item-001.$ext")
            return build(labelsJson = labelsOf(it), photos = mapOf("photos/item-001.$ext" to bytes))
        }
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1)
        val webp = "RIFFxxxxWEBPyy".toByteArray(Charsets.US_ASCII)
        val heic = "xxxxftypheiczz".toByteArray(Charsets.US_ASCII)
        val heif = "xxxxftypmif1zz".toByteArray(Charsets.US_ASCII)
        assertEquals(1, expectSuccess(pkgWith("png", png)).items.size)
        assertEquals(1, expectSuccess(pkgWith("webp", webp)).items.size)
        assertEquals(1, expectSuccess(pkgWith("heic", heic)).items.size)
        assertEquals(1, expectSuccess(pkgWith("heif", heif)).items.size)
        assertEquals(1, expectSuccess(pkgWith("jpeg", jpeg)).items.size)
        val bad = listOf(
            "jpg" to byteArrayOf(0xFF.toByte(), 0xD8.toByte()),
            "png" to byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x00),
            "webp" to "RIFXxxxxWEBPyy".toByteArray(Charsets.US_ASCII),
            "webp" to "RIFFxxxxWEBQyy".toByteArray(Charsets.US_ASCII),
            "webp" to "RIFF".toByteArray(Charsets.US_ASCII),
            "heic" to "xxxxftyqheiczz".toByteArray(Charsets.US_ASCII),
            "heic" to "xxxxftypzzzzzz".toByteArray(Charsets.US_ASCII),
            "heic" to "xxxxftyp".toByteArray(Charsets.US_ASCII),
        )
        bad.forEach { (ext, bytes) ->
            expectFailure(pkgWith(ext, bytes), MusePackageFailure.PHOTO_MISMATCH, "格式对不上")
        }
    }

    // ---- v2 多图拒绝矩阵 ----

    @Test fun v2PhotoRejections() {
        fun v2(
            mutateItem: (JSONObject) -> Unit = {},
            photos: Map<String, ByteArray> = photosV2(),
        ): ByteArray {
            val it = itemV2().also(mutateItem)
            return build(
                manifestJson = manifest(version = 2),
                labelsJson = labelsOf(it),
                photos = photos,
            )
        }
        val cases: List<Triple<(JSONObject) -> Unit, MusePackageFailure, String>> = listOf(
            Triple({ it.put("photo", "photos/item-001.jpg") }, MusePackageFailure.INVALID_LABELS, "不要再写单图字段"),
            Triple({ it.remove("photos") }, MusePackageFailure.INVALID_LABELS, "缺少照片列表"),
            Triple({ it.put("photos", JSONArray()) }, MusePackageFailure.LIMIT_EXCEEDED, "每件照片应在"),
            Triple(
                { it.put("photos", JSONArray((1..10).map { i -> photoJson(index = i) })) },
                MusePackageFailure.LIMIT_EXCEEDED, "每件照片应在",
            ),
            Triple(
                { it.put("photos", JSONArray().put("x").put(photoJson(index = 2))) },
                MusePackageFailure.INVALID_LABELS, "照片不合法",
            ),
            Triple(
                {
                    it.getJSONArray("photos").getJSONObject(0).put("extra", 1)
                },
                MusePackageFailure.INVALID_LABELS, "照片字段不认识",
            ),
            Triple(
                { it.getJSONArray("photos").getJSONObject(0).put("file", "photos/item-001-1.jpg") },
                MusePackageFailure.PHOTO_MISMATCH, "照片和标签对不上",
            ),
            Triple(
                { it.getJSONArray("photos").getJSONObject(0).put("file", "photos/item-001-0a.jpg") },
                MusePackageFailure.PHOTO_MISMATCH, "照片和标签对不上",
            ),
            Triple(
                { it.getJSONArray("photos").getJSONObject(0).put("file", "photos/other-01.jpg") },
                MusePackageFailure.PHOTO_MISMATCH, "照片和标签对不上",
            ),
            Triple(
                { it.getJSONArray("photos").getJSONObject(0).put("file", "photos/item-001-99.jpg") },
                MusePackageFailure.PHOTO_MISMATCH, "照片和标签对不上",
            ),
            Triple(
                { it.getJSONArray("photos").getJSONObject(0).put("file", "photos/item-001-01.gif") },
                MusePackageFailure.PHOTO_MISMATCH, "照片路径不合法",
            ),
            Triple(
                {
                    val arr = it.getJSONArray("photos")
                    arr.getJSONObject(1).put("file", "photos/item-001-01.jpg")
                },
                MusePackageFailure.PHOTO_MISMATCH, "照片被重复引用",
            ),
            Triple(
                { it.getJSONArray("photos").getJSONObject(0).remove("sortOrder") },
                MusePackageFailure.INVALID_LABELS, "缺少排序",
            ),
            Triple(
                { it.getJSONArray("photos").getJSONObject(0).put("sortOrder", JSONObject.NULL) },
                MusePackageFailure.INVALID_LABELS, "缺少排序",
            ),
            Triple(
                { it.getJSONArray("photos").getJSONObject(0).put("sortOrder", -1) },
                MusePackageFailure.INVALID_LABELS, "排序不合法",
            ),
            Triple(
                { it.getJSONArray("photos").getJSONObject(0).put("sortOrder", 10000) },
                MusePackageFailure.INVALID_LABELS, "排序不合法",
            ),
            Triple(
                { it.getJSONArray("photos").getJSONObject(1).put("sortOrder", 0) },
                MusePackageFailure.INVALID_LABELS, "排序不能重复",
            ),
            Triple(
                { it.getJSONArray("photos").getJSONObject(0).remove("isCover") },
                MusePackageFailure.INVALID_LABELS, "封面标记",
            ),
            Triple(
                { it.getJSONArray("photos").getJSONObject(0).put("isCover", "yes") },
                MusePackageFailure.INVALID_LABELS, "封面标记",
            ),
            Triple(
                { it.getJSONArray("photos").getJSONObject(0).put("caption", JSONObject.NULL) },
                MusePackageFailure.INVALID_LABELS, "角度说明不能为 null",
            ),
            Triple(
                { it.getJSONArray("photos").getJSONObject(0).put("caption", " ") },
                MusePackageFailure.INVALID_LABELS, "角度说明最长",
            ),
            Triple(
                { it.getJSONArray("photos").getJSONObject(0).put("caption", "长".repeat(31)) },
                MusePackageFailure.INVALID_LABELS, "角度说明最长",
            ),
            Triple(
                { it.getJSONArray("photos").getJSONObject(0).put("caption", 5) },
                MusePackageFailure.INVALID_LABELS, "角度说明最长",
            ),
            Triple(
                { it.getJSONArray("photos").getJSONObject(0).put("kind", JSONObject.NULL) },
                MusePackageFailure.INVALID_LABELS, "照片种类不能为 null",
            ),
            Triple(
                { it.getJSONArray("photos").getJSONObject(0).put("kind", 5) },
                MusePackageFailure.INVALID_LABELS, "照片种类不合法",
            ),
            Triple(
                { it.getJSONArray("photos").getJSONObject(0).put("kind", "AERIAL") },
                MusePackageFailure.UNKNOWN_ENUM, "不认识的标签值",
            ),
            Triple(
                { it.getJSONArray("photos").getJSONObject(0).put("isCover", false) },
                MusePackageFailure.INVALID_LABELS, "恰好有一张封面图",
            ),
            Triple(
                { it.getJSONArray("photos").getJSONObject(1).put("isCover", true) },
                MusePackageFailure.INVALID_LABELS, "恰好有一张封面图",
            ),
        )
        cases.forEach { (mutate, reason, part) -> expectFailure(v2(mutate), reason, part) }
        // 同件两图字节相同（哈希重复）拒绝。
        val dupHash = photosV2().toMutableMap()
        dupHash["photos/item-001-02.jpg"] = dupHash.getValue("photos/item-001-01.jpg")
        expectFailure(v2(photos = dupHash), MusePackageFailure.PHOTO_MISMATCH, "重复照片")
        // caption/kind 缺席合法，kind 回退 UNKNOWN、caption 为 null。
        val pkg = expectSuccess(v2())
        assertEquals(2, pkg.photoCount)
        assertTrue(pkg.items.single().photos.all { it.caption == null })
        assertTrue(pkg.items.single().photos.all { it.kind == PhotoKind.UNKNOWN })
        assertEquals("photos/item-001-01.jpg", pkg.items.single().photoEntry)
    }

    // ---- params 拒绝矩阵 ----

    @Test fun paramsRejections() {
        fun withParams(params: JSONObject, category: String = "TOP"): ByteArray {
            val it = item().put("category", category).put("params", params)
            return build(labelsJson = labelsOf(it))
        }
        val cases: List<Triple<JSONObject, MusePackageFailure, String>> = listOf(
            Triple(JSONObject().put("colorFamily", 3), MusePackageFailure.INVALID_LABELS, "colorFamily"),
            Triple(JSONObject().put("colorFamily", "PINKISH"), MusePackageFailure.UNKNOWN_ENUM, "不认识"),
            Triple(JSONObject().put("details", "POCKET"), MusePackageFailure.INVALID_LABELS, "details"),
            Triple(
                JSONObject().put("details", JSONArray((1..6).map { "D$it" })),
                MusePackageFailure.INVALID_LABELS, "超过上限",
            ),
            Triple(
                JSONObject().put("details", JSONArray().put(3)),
                MusePackageFailure.INVALID_LABELS, "details",
            ),
            Triple(
                JSONObject().put("details", JSONArray(listOf("POCKET", "POCKET"))),
                MusePackageFailure.INVALID_LABELS, "不能重复",
            ),
            Triple(
                JSONObject().put("details", JSONArray(listOf("WINGS"))),
                MusePackageFailure.UNKNOWN_ENUM, "不认识",
            ),
            Triple(JSONObject().put("warmth", 0), MusePackageFailure.INVALID_LABELS, "超出范围"),
            Triple(JSONObject().put("warmth", 6), MusePackageFailure.INVALID_LABELS, "超出范围"),
            Triple(JSONObject().put("formality", 9), MusePackageFailure.INVALID_LABELS, "超出范围"),
            Triple(JSONObject().put("canLayerInner", "yes"), MusePackageFailure.INVALID_LABELS, "canLayerInner"),
            Triple(
                JSONObject().put("secondaryColors", "pink"),
                MusePackageFailure.INVALID_LABELS, "辅色不合法",
            ),
            Triple(
                JSONObject().put(
                    "secondaryColors",
                    JSONArray((1..4).map { JSONObject().put("name", "色$it").put("hex", "#FFC0CB") }),
                ),
                MusePackageFailure.INVALID_LABELS, "辅色最多",
            ),
            Triple(
                JSONObject().put("secondaryColors", JSONArray().put("pink")),
                MusePackageFailure.INVALID_LABELS, "辅色不合法",
            ),
            Triple(
                JSONObject().put(
                    "secondaryColors",
                    JSONArray().put(JSONObject().put("name", "粉").put("hex", "#FFC0CB").put("x", 1)),
                ),
                MusePackageFailure.INVALID_LABELS, "辅色字段不认识",
            ),
            Triple(
                JSONObject().put(
                    "secondaryColors",
                    JSONArray().put(JSONObject().put("name", "粉").put("hex", "pink")),
                ),
                MusePackageFailure.INVALID_LABELS, "色值格式",
            ),
            Triple(JSONObject().put("tempRange", "warm"), MusePackageFailure.INVALID_LABELS, "温度区间不合法"),
            Triple(
                JSONObject().put("tempRange", JSONObject().put("minC", 5).put("maxC", 9).put("x", 1)),
                MusePackageFailure.INVALID_LABELS, "温度区间字段不认识",
            ),
            Triple(
                JSONObject().put("tempRange", JSONObject().put("maxC", 9)),
                MusePackageFailure.INVALID_LABELS, "minC",
            ),
            Triple(
                JSONObject().put("tempRange", JSONObject().put("minC", 20).put("maxC", 9)),
                MusePackageFailure.INVALID_LABELS, "下限不能大于上限",
            ),
            Triple(JSONObject().put("stylingTips", "tip"), MusePackageFailure.INVALID_LABELS, "穿法提示不合法"),
            Triple(
                JSONObject().put("stylingTips", JSONArray(listOf("a", "b", "c"))),
                MusePackageFailure.INVALID_LABELS, "穿法提示最多",
            ),
            Triple(
                JSONObject().put("stylingTips", JSONArray().put(" ")),
                MusePackageFailure.INVALID_LABELS, "穿法提示每条最长",
            ),
            Triple(
                JSONObject().put("stylingTips", JSONArray().put("长".repeat(31))),
                MusePackageFailure.INVALID_LABELS, "穿法提示每条最长",
            ),
            Triple(
                JSONObject().put("stylingTips", JSONArray().put(3)),
                MusePackageFailure.INVALID_LABELS, "穿法提示每条最长",
            ),
            Triple(
                JSONObject().put("warmth", JSONObject.NULL),
                MusePackageFailure.INVALID_LABELS, "不能为 null",
            ),
        )
        cases.forEach { (params, reason, part) ->
            expectFailure(withParams(params), reason, part)
        }
        // 不适用品类的参数逐字段拒绝（鞋类带上装/下装/包字段等）。
        val inapplicable = listOf(
            "sleeveLength", "sleeveShape", "neckline", "closure", "waistline",
            "bottomShape", "bagShape", "bagSize", "sheerness", "pairsWithBottom",
            "pairsWithTopLength",
        )
        inapplicable.forEach { field ->
            expectFailure(
                withParams(JSONObject().put(field, "X"), category = "SHOES"),
                MusePackageFailure.INVALID_LABELS, "不适用于该品类",
            )
        }
        expectFailure(
            withParams(JSONObject().put("shoeShape", "X"), category = "TOP"),
            MusePackageFailure.INVALID_LABELS, "不适用于该品类",
        )
        // 未知与退役字段只计数忽略，不拒绝；计数透传到件与包两层。
        val pkg = expectSuccess(
            withParams(
                JSONObject().put("warmth", 3).put("unknownField", 1)
                    .put("confidence", 0.5).put("photoHash", "abc"),
            ),
        )
        assertEquals(3, pkg.items.single().ignoredUnknownParamFields)
        assertEquals(3, pkg.ignoredUnknownParamFields)
    }

    @Test fun fullParamsSuccessCoversPresentBranches() {
        val params = JSONObject()
            .put("subcategory", "CARDIGAN")
            .put(
                "secondaryColors",
                JSONArray().put(JSONObject().put("name", "粉").put("hex", "#FFC0CB")),
            )
            .put("colorFamily", "PINK").put("lightness", "LIGHT")
            .put("temperature", "WARM").put("saturation", "LOW")
            .put("pattern", "SOLID").put("patternIntensity", "NONE")
            .put("silhouette", "LOOSE").put("length", "REGULAR")
            .put("sleeveLength", "LONG_SLEEVE").put("sleeveShape", "REGULAR")
            .put("neckline", "V_NECK").put("closure", "BUTTONS")
            .put("details", JSONArray(listOf("POCKET")))
            .put("materialLook", "KNIT").put("texture", JSONArray(listOf("SOFT")))
            .put("thickness", "MEDIUM").put("warmth", 3).put("sheerness", "OPAQUE")
            .put("tempRange", JSONObject().put("minC", 10).put("maxC", 20))
            .put("traits", JSONArray(listOf("HOME")))
            .put("styleTags", JSONArray(listOf("GENTLE")))
            .put("occasions", JSONArray(listOf("DAILY")))
            .put("formality", 2).put("prominence", "NORMAL")
            .put("canLayerInner", true).put("canLayerOuter", false)
            .put("needsWaistDefinition", false)
            .put("stylingTips", JSONArray(listOf("配白裤子")))
        val pkg = expectSuccess(build(labelsJson = labelsOf(item().put("params", params))))
        val parsed = pkg.items.single().params
        assertEquals(3, parsed.warmth)
        assertEquals(1, parsed.secondaryColors.size)
        assertEquals(10, parsed.tempRange?.minC)
        assertEquals(listOf("配白裤子"), parsed.stylingTips)
        // 有值字段全部有置信度条目（默认 0.5），来源标记为模型。
        assertTrue(pkg.items.single().confidence.containsKey("stylingTips"))
        assertTrue(parsed.source.values.all { it.name == "MODEL" })
    }

    // ---- confidence 拒绝矩阵 ----

    @Test fun confidenceRejections() {
        fun withConfidence(conf: Any): ByteArray =
            build(labelsJson = labelsOf(item().put("confidence", conf)))
        expectFailure(
            withConfidence(JSONObject.NULL),
            MusePackageFailure.INVALID_LABELS, "置信度不能为 null",
        )
        expectFailure(withConfidence("high"), MusePackageFailure.INVALID_LABELS, "置信度不合法")
        expectFailure(
            withConfidence(JSONObject().put("category", "high")),
            MusePackageFailure.INVALID_LABELS, "置信度不合法",
        )
        expectFailure(
            withConfidence(JSONObject().put("category", -0.1)),
            MusePackageFailure.CONFIDENCE_OUT_OF_RANGE, "0 到 1",
        )
        expectFailure(
            withConfidence(JSONObject().put("category", 1.1)),
            MusePackageFailure.CONFIDENCE_OUT_OF_RANGE, "0 到 1",
        )
        expectFailure(
            withConfidence(JSONObject().put("unknownKey", 0.5)),
            MusePackageFailure.INVALID_LABELS, "置信度字段不认识",
        )
        // 参数没给值却给该字段置信度，同样拒绝。
        expectFailure(
            withConfidence(JSONObject().put("colorFamily", 0.5)),
            MusePackageFailure.INVALID_LABELS, "置信度字段不认识",
        )
        // 边界值 0 与 1 合法并原样保留。
        val pkg = expectSuccess(
            withConfidence(JSONObject().put("category", 0).put("name", 1)),
        )
        assertEquals(0.0, pkg.items.single().confidence["category"]!!, 0.0)
        assertEquals(1.0, pkg.items.single().confidence["name"]!!, 0.0)
    }

    // ---- checksums / signature 拒绝矩阵 ----

    @Test fun checksumAndSignatureRejections() {
        expectFailure(
            build(checksumsMutate = { it.put("algorithm", "md5") }),
            MusePackageFailure.CHECKSUM_MISMATCH, "校验方式不合法",
        )
        expectFailure(
            build(checksumsMutate = { it.remove("files") }),
            MusePackageFailure.CHECKSUM_MISMATCH, "缺少文件校验表",
        )
        expectFailure(
            build(checksumsMutate = { it.getJSONObject("files").put("ghost.json", "0".repeat(64)) }),
            MusePackageFailure.CHECKSUM_MISMATCH, "对不上",
        )
        expectFailure(
            build(checksumsMutate = { it.getJSONObject("files").remove("labels.json") }),
            MusePackageFailure.CHECKSUM_MISMATCH, "对不上",
        )
        expectFailure(
            build(checksumsMutate = { it.getJSONObject("files").put("labels.json", 42) }),
            MusePackageFailure.CHECKSUM_MISMATCH, "校验值不合法",
        )
        expectFailure(
            build(checksumsMutate = { it.getJSONObject("files").put("labels.json", "XYZ") }),
            MusePackageFailure.CHECKSUM_MISMATCH, "校验值不合法",
        )
        expectFailure(
            build(signatureMutate = { it.put("algorithm", "none") }),
            MusePackageFailure.SIGNATURE_MISMATCH, "完整性校验方式不合法",
        )
        expectFailure(
            build(signatureMutate = { it.put("source", "other") }),
            MusePackageFailure.SIGNATURE_MISMATCH, "来源标记不合法",
        )
        expectFailure(
            build(
                signatureMutate = {
                    it.put("packageId", "3f6b0f5e-2c1a-4b8d-9e7f-1a2b3c4d5e60")
                },
            ),
            MusePackageFailure.SIGNATURE_MISMATCH, "包编号对不上",
        )
        expectFailure(
            build(signatureMutate = { it.put("checksumsSha256", "XYZ") }),
            MusePackageFailure.SIGNATURE_MISMATCH, "完整性校验对不上",
        )
        expectFailure(
            build(signatureMutate = { it.put("createdAt", "not-a-time") }),
            MusePackageFailure.SIGNATURE_MISMATCH, "时间格式不合法",
        )
        expectFailure(
            build(signatureMutate = { it.put("createdAt", "2026-12-19T22:00:01+08:00") }),
            MusePackageFailure.SIGNATURE_MISMATCH, "包时间对不上",
        )
    }

    // ---- ZIP 形态与 JSON 词法 ----

    @Test fun zipShapeRejections() {
        expectFailure(ByteArray(0), MusePackageFailure.NOT_A_PACKAGE, "不是完整")
        expectFailure(ByteArray(21), MusePackageFailure.NOT_A_PACKAGE, "不是完整")
        expectFailure(ByteArray(100) { 0x41 }, MusePackageFailure.NOT_A_PACKAGE, "不是完整")
        val good = build()
        // 截断中央目录。
        expectFailure(
            good.copyOf(good.size - 10),
            MusePackageFailure.NOT_A_PACKAGE, "不是完整",
        )
        // 中央目录签名损坏。
        val badCentral = good.copyOf()
        val centralPos = indexOf(badCentral, byteArrayOf(0x50, 0x4B, 0x01, 0x02))
        assertTrue(centralPos > 0)
        badCentral[centralPos + 3] = 0x09
        expectFailure(badCentral, MusePackageFailure.NOT_A_PACKAGE, "不是完整")
        // 中央目录条目名与本地条目不一致（改中央目录里的名字一字节）。
        val renamed = good.copyOf()
        val namePos = indexOf(renamed, "manifest.json".toByteArray(), from = centralPos)
        assertTrue(namePos > centralPos)
        renamed[namePos] = 'x'.code.toByte()
        expectFailure(renamed, MusePackageFailure.NOT_A_PACKAGE, "不是完整")
        // 缺任一必需 JSON 都报缺条目。
        listOf("manifest.json", "labels.json", "checksums.json", "signature.json")
            .forEach { missing ->
                expectFailure(
                    build(omitEntries = setOf(missing)),
                    MusePackageFailure.MISSING_ENTRY, missing,
                )
            }
        // 不认识的条目与目录条目拒绝。
        expectFailure(
            build(extraEntries = mapOf("notes.txt" to byteArrayOf(1))),
            MusePackageFailure.UNSAFE_ENTRY, "不认识的文件",
        )
        expectFailure(
            build(extraEntries = mapOf("photos/" to ByteArray(0))),
            MusePackageFailure.UNSAFE_ENTRY, "不认识的文件",
        )
        // 孤儿照片：v1 照片数与件数对不上。
        expectFailure(
            build(
                photos = mapOf(
                    "photos/item-001.jpg" to jpeg,
                    "photos/item-002.jpg" to jpeg,
                ),
            ),
            MusePackageFailure.PHOTO_MISMATCH, "照片数量",
        )
    }

    @Test fun duplicateJsonKeyLexicalVariants() {
        fun rawManifest(text: String): ByteArray =
            build(rawOverrides = mapOf("manifest.json" to text.toByteArray()))
        val base = manifest().toString()
        // unicode 转义与原键同名也算重复。
        expectFailure(
            rawManifest(base.replaceFirst("{", "{\"form\\u0061t\":\"x\",")),
            MusePackageFailure.NOT_A_PACKAGE, "重复字段",
        )
        // 转义引号在字符串值里不误判为键，包仍可解析到 manifest 校验。
        val withEscapedQuote = base.replace(
            "\"wenwen-muse-import\"",
            "\"wenwen-\\\"muse\\\"-import\"",
        )
        expectFailure(
            rawManifest(withEscapedQuote),
            MusePackageFailure.INVALID_MANIFEST, "这不是",
        )
        // 各种转义序列出现在值里不崩溃、不误判重复键。
        val escapes = manifest()
        escapes.getJSONObject("producer").put("version", "a\u0008b\u000Cc\nd\re\tf\\g/h")
        expectSuccess(build(manifestJson = escapes))
        // 非法 unicode 转义不崩溃（按问号处理），随后 JSON 解析拒绝。
        expectFailure(
            rawManifest(base.replace("\"test-1\"", "\"\\uZZZZ\"")),
            MusePackageFailure.NOT_A_PACKAGE, "不是合法 JSON",
        )
        // 未闭合字符串拒绝。
        expectFailure(
            rawManifest("{\"format\":\"wenwen"),
            MusePackageFailure.NOT_A_PACKAGE, "不是合法 JSON",
        )
        // 嵌套对象/数组里的同名键不算重复（不同对象作用域）。
        val nested = manifest()
            .put("extra", JSONObject().put("format", "nested"))
            .put("list", JSONArray().put(JSONObject().put("format", "in-array")))
        expectSuccess(build(manifestJson = nested))
        // 值是带冒号的字符串不误判为键。
        val colonValue = manifest().put("modelVersion", "a:b:c")
        assertEquals("a:b:c", expectSuccess(build(manifestJson = colonValue)).modelVersion)
    }

    private fun indexOf(haystack: ByteArray, needle: ByteArray, from: Int = 0): Int {
        outer@ for (i in from..haystack.size - needle.size) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }
}
