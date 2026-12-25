package com.wenwen.wardrobe

import androidx.test.core.app.ApplicationProvider
import com.wenwen.wardrobe.data.analytics.AnalyticsEventName
import com.wenwen.wardrobe.data.analytics.AnalyticsProps
import com.wenwen.wardrobe.data.analytics.TryOnTelemetryIds
import com.wenwen.wardrobe.data.backup.BackupConflictChoice
import com.wenwen.wardrobe.data.backup.BackupMerge
import com.wenwen.wardrobe.data.backup.WardrobeData
import com.wenwen.wardrobe.data.photo.DecodedPhotoSample
import com.wenwen.wardrobe.data.photo.PerceptualHash
import com.wenwen.wardrobe.data.photo.PhotoCropRect
import com.wenwen.wardrobe.data.photo.PhotoEditSpec
import com.wenwen.wardrobe.data.photo.PhotoHash
import com.wenwen.wardrobe.data.photo.PhotoOrientation
import com.wenwen.wardrobe.data.photo.PhotoQualityChecker
import com.wenwen.wardrobe.data.photo.PhotoQualityIssueKind
import com.wenwen.wardrobe.data.photo.PhotoSizing
import com.wenwen.wardrobe.data.photo.PhotoTier
import com.wenwen.wardrobe.data.photo.nearDuplicateWarningFor
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.update.UpdateChannel
import com.wenwen.wardrobe.update.UpdateChannelConfig
import com.wenwen.wardrobe.update.UpdateManifest
import com.wenwen.wardrobe.update.UpdatePromptPolicy
import java.io.ByteArrayInputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Issue #561（B2A）：剩余逻辑补分支，冲逻辑总体分支 80%。
 * 主流程对应备份恢复、录入（照片质检与近似图）、试穿埋点隐私、
 * 应用内升级判定。断言结果与副作用，不真联网。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RemainingBranch561Test {

    private fun item(
        id: String,
        name: String = "单品$id",
        updatedAt: Long = 100,
        deletedAt: Long? = null,
        photoHash: String = "hash-$id",
        photos: List<ItemPhoto> = emptyList(),
    ) = WardrobeItem(
        id = id, name = name, category = Category.TOP, photoHash = photoHash,
        createdAt = 1, updatedAt = updatedAt, deletedAt = deletedAt, photos = photos,
    )

    private fun photo(
        id: String,
        hash: String,
        cover: Boolean = false,
        sort: Int = 0,
        updatedAt: Long = 100,
        deletedAt: Long? = null,
    ) = ItemPhoto(
        id = id, itemId = "i1", photoHash = hash, sortOrder = sort,
        isCover = cover, createdAt = 1, updatedAt = updatedAt, deletedAt = deletedAt,
    )

    @Test fun backupMergeConflictsAndChoices() {
        val local = WardrobeData(
            items = listOf(
                item("i1", name = "本机开衫", updatedAt = 200),
                item("i2", updatedAt = 100),
                item("i3", updatedAt = 100, deletedAt = 150),
            ),
            outfits = listOf(
                Outfit(id = "o1", name = "本机套", itemIds = listOf("i1"), updatedAt = 100),
            ),
            wearRecords = listOf(
                WearRecord(id = "w1", itemId = "i1", wornDate = 10, updatedAt = 100),
            ),
        )
        val backup = WardrobeData(
            items = listOf(
                item("i1", name = "备份开衫", updatedAt = 300),
                item("i2", updatedAt = 100),
                item("i3", updatedAt = 100),
                item("i4", updatedAt = 100),
            ),
            outfits = listOf(
                Outfit(id = "o1", name = "备份套", itemIds = listOf("i1"), updatedAt = 100),
                Outfit(id = "o2", name = "新套", itemIds = listOf("i4"), updatedAt = 100),
            ),
            wearRecords = listOf(
                WearRecord(id = "w1", itemId = "i1", wornDate = 11, updatedAt = 50),
            ),
        )
        assertEquals(2, local.aliveItemCount)
        assertEquals(1, local.deletedItemCount)
        val conflicts = BackupMerge.conflicts(local, backup)
        assertEquals(
            setOf("item:i1", "item:i3", "outfit:o1", "wear:w1"),
            conflicts.map { it.key }.toSet(),
        )
        val byKey = conflicts.associateBy { it.key }
        assertEquals(BackupConflictChoice.USE_BACKUP, byKey["item:i1"]!!.defaultChoice)
        // 平局墓碑胜：本机已删不被备份复活。
        assertEquals(BackupConflictChoice.KEEP_LOCAL, byKey["item:i3"]!!.defaultChoice)
        assertTrue(byKey["item:i3"]!!.localDeleted)
        assertFalse(byKey["item:i3"]!!.backupDeleted)
        assertEquals(BackupConflictChoice.KEEP_LOCAL, byKey["outfit:o1"]!!.defaultChoice)
        assertEquals(BackupConflictChoice.KEEP_LOCAL, byKey["wear:w1"]!!.defaultChoice)
        assertTrue(byKey["outfit:o1"]!!.label.contains("搭配"))

        val merged = BackupMerge.merge(local, backup)
        assertEquals(listOf("i1", "i2", "i3", "i4"), merged.items.map { it.id })
        assertEquals("备份开衫", merged.items[0].name)
        assertTrue(merged.items[2].deletedAt != null)
        assertEquals(listOf("o1", "o2"), merged.outfits.map { it.id })
        assertEquals("本机套", merged.outfits[0].name)
        assertEquals(10L, merged.wearRecords.single().wornDate)
        // 用户逐项选择覆盖默认。
        val chosen = BackupMerge.merge(
            local, backup,
            choices = mapOf(
                "item:i1" to BackupConflictChoice.KEEP_LOCAL,
                "outfit:o1" to BackupConflictChoice.USE_BACKUP,
                "wear:w1" to BackupConflictChoice.USE_BACKUP,
            ),
        )
        assertEquals("本机开衫", chosen.items[0].name)
        assertEquals("备份套", chosen.outfits[0].name)
        assertEquals(11L, chosen.wearRecords.single().wornDate)
        // defaultChoice 全矩阵。
        assertEquals(
            BackupConflictChoice.USE_BACKUP,
            BackupMerge.defaultChoice(100, 100, localDeleted = false, backupDeleted = true),
        )
        assertEquals(
            BackupConflictChoice.KEEP_LOCAL,
            BackupMerge.defaultChoice(100, 100, localDeleted = true, backupDeleted = true),
        )
    }

    @Test fun backupMergePhotoUnionAndOldFormat() {
        val localItem = item(
            "i1", updatedAt = 200, photoHash = "cover-a",
            photos = listOf(
                photo("p1", "cover-a", cover = true),
                photo("p2", "detail-a", sort = 1),
                photo("p3", "gone", sort = 2, deletedAt = 150),
            ),
        )
        val backupItem = item(
            "i1", updatedAt = 300, photoHash = "cover-b",
            photos = listOf(
                photo("p1", "cover-a", cover = false, updatedAt = 300),
                photo("p2", "detail-a", sort = 1, deletedAt = 250),
                photo("p4", "detail-b", sort = 3),
                photo("p5", "detail-b", sort = 4),
            ),
        )
        val merged = BackupMerge.merge(
            WardrobeData(items = listOf(localItem)),
            WardrobeData(items = listOf(backupItem)),
        ).items.single()
        assertEquals("cover-b", merged.photoHash)
        val alive = merged.photos.filter { it.deletedAt == null }
        // 同哈希活图只留一张，封面跟胜出记录 photoHash 对齐（无此哈希行时改封面行）。
        assertEquals(1, alive.count { it.photoHash == "detail-b" })
        assertEquals(1, alive.count { it.isCover })
        assertEquals("cover-b", alive.single { it.isCover }.photoHash)
        // 墓碑照片行保留防复活。
        assertTrue(merged.photos.any { it.id == "p3" && it.deletedAt != null })
        assertTrue(merged.photos.any { it.id == "p2" && it.deletedAt != null })

        // 旧备份格式不带角度图：不误报冲突，合并保留本机照片组。
        val oldBackup = WardrobeData(
            items = listOf(item("i1", updatedAt = 200, photoHash = "cover-a")),
        )
        assertTrue(
            BackupMerge.conflicts(
                WardrobeData(items = listOf(localItem)), oldBackup,
                backupFormatVersion = 1,
            ).isEmpty(),
        )
        val oldMerged = BackupMerge.merge(
            WardrobeData(items = listOf(localItem)), oldBackup,
            backupFormatVersion = 1,
        ).items.single()
        assertEquals(3, oldMerged.photos.size)
        // 本机无照片行、备份补封面行时归一比较不误报。
        val noPhotos = item("i9", updatedAt = 100, photoHash = "h9")
        val withCover = noPhotos.copy(
            photos = listOf(
                ItemPhoto(
                    id = "photo-i9", itemId = "i9", photoHash = "h9",
                    sortOrder = 1000, isCover = true, createdAt = 1, updatedAt = 100,
                ),
            ),
        )
        assertTrue(
            BackupMerge.conflicts(
                WardrobeData(items = listOf(noPhotos)),
                WardrobeData(items = listOf(withCover)),
            ).isEmpty(),
        )
        // 胜出记录已删：活照片不标封面（除胜出哈希外）。
        val deletedWinner = BackupMerge.merge(
            WardrobeData(
                items = listOf(
                    item(
                        "i1", updatedAt = 100, photoHash = "cover-a",
                        photos = listOf(photo("p1", "cover-a", cover = true)),
                    ),
                ),
            ),
            WardrobeData(
                items = listOf(
                    item(
                        "i1", updatedAt = 300, deletedAt = 300, photoHash = "cover-a",
                        photos = listOf(photo("p2", "detail-a", cover = true)),
                    ),
                ),
            ),
        ).items.single()
        assertTrue(deletedWinner.deletedAt != null)
        assertFalse(deletedWinner.photos.any { it.isCover && it.photoHash == "detail-a" })
    }

    @Test fun photoTransformQualityTierAndHash() {
        // 变换规格校验与钳制。
        listOf(
            { PhotoEditSpec(rotationQuarterTurns = 4) },
            { PhotoEditSpec(aspectWidth = 0) },
            { PhotoEditSpec(zoom = Float.NaN) },
            { PhotoEditSpec(panX = Float.POSITIVE_INFINITY) },
        ).forEach { make ->
            try {
                make()
                fail("invalid spec should throw")
            } catch (e: IllegalArgumentException) {
                assertTrue((e.message ?: "").isNotBlank())
            }
        }
        assertEquals(400 to 300, PhotoEditSpec(1).rotatedSize(300, 400))
        assertEquals(300 to 400, PhotoEditSpec(2).rotatedSize(300, 400))
        val clamped = PhotoEditSpec(zoom = 99f, panX = 99f, panY = -99f)
            .clamped(3000, 4000)
        assertEquals(PhotoEditSpec.MAX_ZOOM, clamped.zoom)
        assertTrue(clamped.panX.isFinite() && clamped.panX < 99f)
        assertTrue(clamped.panY.isFinite() && clamped.panY > -99f)
        assertTrue(clamped.cropRectInOriginal(3000, 4000).fitsIn(3000, 4000))
        assertEquals(1f, PhotoEditSpec(zoom = 0.1f).clamped(300, 400).zoom)
        try {
            PhotoEditSpec().clamped(0, 400)
            fail("bad size should throw")
        } catch (e: IllegalArgumentException) {
            assertTrue((e.message ?: "").contains("尺寸"))
        }
        // 四个旋转方向裁剪矩形都在图内且非空。
        for (turns in 0..3) {
            val rect = PhotoEditSpec(turns, zoom = 2f, panX = 0.1f, panY = -0.1f)
                .cropRectInOriginal(3000, 4000)
            assertTrue(rect.fitsIn(3000, 4000))
            assertTrue(rect.width > 0 && rect.height > 0)
            val (ow, oh) = rect.outputSize(turns)
            if (turns % 2 == 1) {
                assertEquals(rect.height, ow)
                assertEquals(rect.width, oh)
            } else {
                assertEquals(rect.width, ow)
                assertEquals(rect.height, oh)
            }
        }
        assertTrue(PhotoEditSpec(0, 3, 4).isIdentityFor(300, 400))
        assertFalse(PhotoEditSpec(1, 3, 4).isIdentityFor(300, 400))
        assertFalse(PhotoCropRect(0, 0, 301, 400).fitsIn(300, 400))
        try {
            PhotoCropRect(-1, 0, 10, 10)
            fail("bad rect should throw")
        } catch (e: IllegalArgumentException) {
            assertTrue((e.message ?: "").isNotBlank())
        }

        // 质检：解码失败、太小、过暗、过亮、模糊、通过、采样无效。
        assertTrue(PhotoQualityChecker.check(null).hardFailure)
        fun sample(
            w: Int = 1000, h: Int = 1000, gw: Int = 16, gh: Int = 16,
            gray: IntArray = IntArray(256) { if (it % 2 == 0) 0 else 255 },
        ) = DecodedPhotoSample(w, h, gw, gh, gray)
        assertEquals(
            PhotoQualityIssueKind.TOO_SMALL,
            PhotoQualityChecker.check(sample(w = 100)).issues.single().kind,
        )
        val dark = PhotoQualityChecker.check(sample(gray = IntArray(256) { 10 }))
        assertTrue(dark.canContinue)
        assertTrue(dark.issues.any { it.kind == PhotoQualityIssueKind.BRIGHTNESS })
        assertTrue(dark.issues.any { it.kind == PhotoQualityIssueKind.BLUR })
        val bright = PhotoQualityChecker.check(sample(gray = IntArray(256) { 250 }))
        assertTrue(bright.issues.any { it.message.contains("有点亮") })
        val ok = PhotoQualityChecker.check(sample())
        assertTrue(ok.passed)
        assertTrue(ok.meanLuminance!! in 120.0..135.0)
        assertTrue(
            PhotoQualityChecker.check(sample(gray = IntArray(10))).hardFailure,
        )
        assertTrue(
            PhotoQualityChecker.check(
                sample(gray = IntArray(256) { 300 }),
            ).hardFailure,
        )
        assertNull(PhotoQualityChecker.laplacianVariance(IntArray(4), 2, 2))
        assertEquals(sample(), sample())
        assertEquals(sample().hashCode(), sample().hashCode())
        assertFalse(sample().equals("x"))
        assertFalse(sample() == sample(w = 999))

        // 档位、哈希、采样、方向。
        assertEquals(1600 to 800, PhotoTier.MAIN.scaledSize(3200, 1600))
        assertEquals(800 to 600, PhotoTier.MAIN.scaledSize(800, 600))
        assertEquals(1 to 200, PhotoTier.THUMB.scaledSize(10, 10000))
        assertEquals(3, PhotoTier.REQUIRED.size)
        assertTrue(PhotoTier.CUTOUT.preservesAlpha)
        val hash = PhotoHash.of("abc".toByteArray())
        assertTrue(PhotoHash.isValid(hash))
        assertEquals(hash, PhotoHash.of(ByteArrayInputStream("abc".toByteArray())))
        assertFalse(PhotoHash.isValid("xyz"))
        assertEquals("$hash-main.webp", PhotoTier.MAIN.fileName(hash))
        try {
            PhotoTier.MAIN.fileName("bad")
            fail("bad hash should throw")
        } catch (e: IllegalArgumentException) {
            assertTrue((e.message ?: "").contains("哈希"))
        }
        assertEquals(4, PhotoSizing.sampleSize(6400, 4800, 1600, 1600))
        assertEquals(1, PhotoSizing.sampleSize(800, 600, 1600, 1600))
        for (exif in 1..9) {
            val t = PhotoOrientation.transformFor(exif)
            assertEquals(exif in setOf(5, 6, 7, 8), t.swapsDimensions)
        }
        assertTrue(PhotoOrientation.transformFor(2).flipAfterRotate)
        assertEquals(180, PhotoOrientation.transformFor(3).rotationDegrees)
    }

    @Test fun perceptualHashAndNearDuplicate() {
        val gradient = IntArray(64 * 64) { (it % 64) * 4 }
        val hash = PerceptualHash.compute(gradient, 64, 64)!!
        assertEquals(hash, PerceptualHash.compute(gradient.copyOf(), 64, 64))
        val brighter = IntArray(64 * 64) { ((it % 64) * 4 + 20).coerceAtMost(255) }
        val brightHash = PerceptualHash.compute(brighter, 64, 64)!!
        assertTrue(PerceptualHash.isNearDuplicate(hash, brightHash))
        assertEquals(0, PerceptualHash.hammingDistance(hash, hash))
        assertNull(PerceptualHash.compute(gradient, 4, 64))
        assertNull(PerceptualHash.compute(IntArray(10), 64, 64))
        assertEquals(hash, PerceptualHash.nearestCandidate(hash, listOf(hash, 0L)))
        assertNull(PerceptualHash.nearestCandidate(hash, listOf(hash.inv())))
        assertNull(PerceptualHash.nearestCandidate(hash, emptyList()))
        // 无新图、无已有单品时不提示。
        assertNull(nearDuplicateWarningFor(null, emptyList()) { File(it) })
        assertNull(
            nearDuplicateWarningFor(File("/nonexistent/thumb.webp"), emptyList()) {
                File(it)
            },
        )
    }

    @Test fun updateManifestValidateParseAndPrompt() {
        val sha = "a".repeat(64)
        fun manifest(
            schema: Int = 1,
            pkg: String = UpdateChannelConfig.PACKAGE_NAME,
            channel: String = "test",
            versionName: String = "0.1.0-test.99",
            versionCode: Long = 100990,
            minSdk: Int = 33,
            apkUrl: String = "https://github.com/song0333/" +
                "wenwen-wardrobe-updates/releases/download/v1/app.apk",
            apkSize: Long = 1000,
            sha256: String = sha,
        ) = UpdateManifest(
            schema, pkg, channel, versionName, versionCode, minSdk,
            apkUrl, apkSize, sha256, "notes", "2026-12-25", false,
        )
        manifest().validate(
            UpdateChannelConfig.PACKAGE_NAME, UpdateChannel.Test, deviceSdk = 34,
        )
        assertTrue(manifest().isNewerThan(100989))
        assertFalse(manifest().isNewerThan(100990))
        listOf(
            manifest(schema = 2),
            manifest(pkg = "other.pkg"),
            manifest(channel = "stable"),
            manifest(versionName = " "),
            manifest(versionCode = 0),
            manifest(minSdk = 99),
            manifest(minSdk = 0),
            manifest(apkSize = 0),
            manifest(sha256 = "xyz"),
            manifest(apkUrl = "http://github.com/song0333/" +
                "wenwen-wardrobe-updates/releases/download/v1/app.apk"),
            manifest(apkUrl = "https://example.com/app.apk"),
            manifest(apkUrl = "https://github.com/other/repo/releases/download/v1/app.apk"),
        ).forEach { bad ->
            try {
                bad.validate(
                    UpdateChannelConfig.PACKAGE_NAME, UpdateChannel.Test, 34,
                )
                fail("invalid manifest should throw: $bad")
            } catch (e: IllegalArgumentException) {
                assertTrue((e.message ?: "").isNotBlank())
            }
        }
        val parsed = UpdateManifest.parse(
            (
                "{\"schemaVersion\":1,\"packageName\":\"com.wenwen.wardrobe\"," +
                    "\"channel\":\"stable\",\"versionName\":\"1.0\",\"versionCode\":10," +
                    "\"minSdk\":33,\"apkUrl\":\"https://github.com/x\",\"apkSize\":5," +
                    "\"sha256\":\"${"A".repeat(64)}\"}"
                ).toByteArray(),
        )
        assertEquals(sha, parsed.sha256)
        assertEquals("", parsed.releaseNotes)
        assertFalse(parsed.mandatory)
        assertEquals(UpdateChannel.Stable, UpdateChannel.fromId("stable"))
        assertEquals(UpdateChannel.Test, UpdateChannel.fromId("test"))
        assertEquals(UpdateChannel.Stable, UpdateChannel.fromId("unknown"))
        val manifestUrl = UpdateChannelConfig.manifestUrl(UpdateChannel.Test)
        assertTrue(manifestUrl.startsWith("https://"))
        assertTrue(
            manifestUrl.endsWith(
                "/song0333/wenwen-wardrobe-updates/main/channels/test/manifest.json",
            ),
        )
        assertEquals(
            "$manifestUrl.sig",
            UpdateChannelConfig.signatureUrl(UpdateChannel.Test),
        )
        assertEquals("v1.0", UpdatePromptPolicy.title("1.0"))
        assertEquals("v1.0", UpdatePromptPolicy.title(" v1.0 "))
        assertEquals("V1.0", UpdatePromptPolicy.title("V1.0"))
        assertTrue(UpdatePromptPolicy.shouldPrompt(10, 9, 9))
        assertFalse(UpdatePromptPolicy.shouldPrompt(10, 10, 0))
        assertFalse(UpdatePromptPolicy.shouldPrompt(10, 9, 10))
        assertTrue(
            UpdatePromptPolicy.dismissedVersionCodeKey(UpdateChannel.Test)
                .contains("test"),
        )
    }

    @Test fun analyticsPropsWhitelistAndTelemetryIds() {
        val taskId = "123e4567-e89b-12d3-a456-426614174000"
        val ok = AnalyticsProps.encode(
            AnalyticsEventName.TRYON_CLICK,
            mapOf(
                "task_id" to taskId, "attempt" to 1,
                "source" to "manual", "result_code" to "ok",
                "photo_count" to 3, "byte_count" to 123456L,
                "cache_hit" to true, "trigger" to "click",
            ),
        )
        assertTrue(ok!!.contains(taskId))
        // 禁字段、未知字段、缺必填、坏枚举、越界数值、错类型整事件丢弃。
        val base = mapOf<String, Any?>(
            "task_id" to taskId, "attempt" to 1,
            "source" to "manual", "result_code" to "ok",
        )
        listOf(
            base + ("item_name" to "开衫"),
            base + ("unknown_field" to 1),
            base - "task_id",
            base + ("source" to "camera"),
            base + ("attempt" to 0),
            base + ("attempt" to 101),
            base + ("attempt" to "1"),
            base + ("task_id" to "record-123"),
            base + ("photo_count" to -1),
            base + ("photo_count" to 10001),
            base + ("byte_count" to -1L),
            base + ("cache_hit" to "yes"),
        ).forEach { props ->
            assertNull(
                props.toString(),
                AnalyticsProps.encode(AnalyticsEventName.TRYON_CLICK, props),
            )
        }
        assertTrue(
            AnalyticsProps.encode(
                AnalyticsEventName.SESSION_STARTED, mapOf("entry" to "launcher"),
            )!!.contains("launcher"),
        )
        assertNull(
            AnalyticsProps.encode(
                AnalyticsEventName.SESSION_STARTED, mapOf("entry" to "free text"),
            ),
        )
        assertTrue("token" in AnalyticsProps.forbiddenFields)

        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertNull(TryOnTelemetryIds.taskIdFor(context, " "))
        val first = TryOnTelemetryIds.taskIdFor(context, "record-a", nowMillis = 1000)!!
        assertEquals(
            first, TryOnTelemetryIds.taskIdFor(context, "record-a", nowMillis = 2000),
        )
        assertEquals(
            first, TryOnTelemetryIds.existingTaskId(context, "record-a", nowMillis = 3000),
        )
        assertNull(
            TryOnTelemetryIds.existingTaskId(context, "record-missing", nowMillis = 3000),
        )
        assertNull(TryOnTelemetryIds.existingTaskId(context, " ", nowMillis = 3000))
        // 过保留期映射失效并删除，不新造关联。
        assertNull(
            TryOnTelemetryIds.existingTaskId(
                context, "record-a",
                nowMillis = 1000 + TryOnTelemetryIds.RETENTION_MS + 1,
            ),
        )
        assertNull(
            TryOnTelemetryIds.existingTaskId(context, "record-a", nowMillis = 4000),
        )
    }
}
