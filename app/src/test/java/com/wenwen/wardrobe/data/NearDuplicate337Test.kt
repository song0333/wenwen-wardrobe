package com.wenwen.wardrobe.data

import android.graphics.Bitmap
import android.graphics.Color
import com.wenwen.wardrobe.data.photo.nearDuplicateWarningFor
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.WardrobeItem
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 近似图提示接线（Issue #337 片 2）：已有单品缩略图近似时
 * 返回提示，已删除单品不参与，缺图跳过不拦录入。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class NearDuplicate337Test {

    @get:Rule val temp = TemporaryFolder()

    private fun patternFile(name: String, width: Int, height: Int): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val base = when {
                    y < height / 3 -> 200
                    x < width / 2 -> 80
                    else -> 140
                }
                val v = (base + x * 40 / width + y * 20 / height)
                    .coerceIn(0, 255)
                bitmap.setPixel(x, y, Color.rgb(v, v, v))
            }
        }
        val file = File(temp.root, name)
        file.outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        bitmap.recycle()
        return file
    }

    private fun item(name: String, hash: String, deletedAt: Long? = null) =
        WardrobeItem(
            id = hash,
            name = name,
            category = Category.OUTERWEAR,
            photoHash = hash,
            deletedAt = deletedAt,
        )

    @Test fun nearExistingItemWarns() {
        val existing = patternFile("coat-thumb.png", 128, 96)
        val newThumb = patternFile("new-thumb.png", 256, 192)
        val warning = nearDuplicateWarningFor(
            newThumb = newThumb,
            existingItems = listOf(item("羊绒大衣", "coat")),
            thumbFileFor = { existing },
        )
        assertTrue(warning!!.contains("羊绒大衣"))
        assertTrue(warning.contains("不会覆盖"))
    }

    @Test fun deletedItemAndMissingFileSkipped() {
        val newThumb = patternFile("new-thumb.png", 128, 96)
        assertNull(
            nearDuplicateWarningFor(
                newThumb = newThumb,
                existingItems = listOf(item("旧大衣", "coat", deletedAt = 1L)),
                thumbFileFor = { newThumb },
            ),
        )
        assertNull(
            nearDuplicateWarningFor(
                newThumb = newThumb,
                existingItems = listOf(item("羊绒大衣", "coat")),
                thumbFileFor = { File(temp.root, "missing.png") },
            ),
        )
        assertEquals(
            null,
            nearDuplicateWarningFor(null, emptyList()) { newThumb },
        )
    }
}
