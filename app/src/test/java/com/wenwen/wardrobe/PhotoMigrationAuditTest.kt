package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.components.localFileIdentity
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #190 照片迁移一门禁：今日、连拍、待确认、试穿展示路径
 * 不许组合期同步解码；三处路径图必须走共享异步入口。
 * WenwenApp 的导入校验器是非组合期校验，不在本审计范围。
 */
class PhotoMigrationAuditTest {

    private fun uiSourceRoot(): File {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        repeat(5) {
            val fromRoot = File(dir, "app/src/main/java/com/wenwen/wardrobe/ui")
            if (fromRoot.isDirectory) return fromRoot
            val fromModule = File(dir, "src/main/java/com/wenwen/wardrobe/ui")
            if (fromModule.isDirectory) return fromModule
            dir = dir?.parentFile
        }
        error("找不到 ui 源码目录，user.dir=${System.getProperty("user.dir")}")
    }

    @Test fun migratedScreensHaveNoSynchronousDecode() {
        val root = uiSourceRoot()
        val files = listOf(
            "today/TodayScreen.kt",
            "flowimport/CaptureFlowScreen.kt",
            "flowimport/PendingConfirmScreen.kt",
            "tryon/TryOnScreen.kt",
        )
        val failures = files.filter { rel ->
            val source = File(root, rel).readLines()
                .joinToString("\n") { it.substringBefore("//") }
            "decodeFile" in source || "BitmapFactory" in source
        }
        assertTrue("仍有同步解码残留：$failures", failures.isEmpty())
    }

    @Test fun pathPhotosUseSharedAsyncEntry() {
        val root = uiSourceRoot()
        val expectations = mapOf(
            "flowimport/CaptureFlowScreen.kt" to "PhotoVariant.Thumbnail200",
            "flowimport/PendingConfirmScreen.kt" to "PhotoVariant.List600",
            "tryon/TryOnScreen.kt" to "PhotoVariant.List600",
        )
        for ((rel, variant) in expectations) {
            val source = File(root, rel).readText()
            assertTrue("$rel 未走 rememberAsyncPhotoByFile", "rememberAsyncPhotoByFile(" in source)
            assertTrue("$rel 档位应为 $variant", variant in source)
        }
        val tryOn = File(root, "tryon/TryOnScreen.kt").readText()
        assertTrue("试穿结果图须固定 72dp 槽位防跳行", ".size(72.dp)" in tryOn)
        // 今日页治假阶段已走共享缓存：锁住入口不退回其他加载实现。
        val today = File(root, "today/TodayScreen.kt").readText()
        assertTrue("今日页未走 rememberItemPhoto 共享入口", "rememberItemPhoto(" in today)
        val itemPhoto = File(root, "components/ItemPhoto.kt").readText()
        assertTrue(
            "rememberItemPhoto 未转发 rememberAsyncItemPhoto 共享缓存",
            "rememberAsyncItemPhoto(" in itemPhoto,
        )
    }

    @Test fun localFileIdentityChangesWithFileVersion() {
        val file = File.createTempFile("tryon-result", ".webp")
        try {
            file.writeBytes(byteArrayOf(1, 2, 3))
            file.setLastModified(1_700_000_000_000L)
            val first = localFileIdentity(file)
            assertEquals(first, localFileIdentity(file))
            file.writeBytes(byteArrayOf(1, 2, 3, 4))
            file.setLastModified(1_700_000_060_000L)
            assertNotEquals(first, localFileIdentity(file))
        } finally {
            file.delete()
        }
    }
}
