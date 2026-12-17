package com.wenwen.wardrobe.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UpdateNotesTest {
    @Test
    fun summarySkipsHeadingAndBullet() {
        val notes = "多了什么：\n- 设置页可以看更新日志。\n\n改好了什么：\n- 失败时显示缓存。"
        assertEquals("设置页可以看更新日志。", UpdateNotes.summary(notes))
        assertTrue(UpdateNotes.hasMore(notes))
    }

    @Test
    fun summaryTruncatesAndBlankHasNoMore() {
        assertEquals("12345…", UpdateNotes.summary("123456789", maxLength = 5))
        assertEquals("", UpdateNotes.summary(""))
        assertFalse(UpdateNotes.hasMore(""))
    }

    @Test
    fun cachedNotesRoundTripAndChannelGuard() {
        val cached = CachedUpdateNotes("test", "0.1.0-test.6", "说明")
        assertEquals(cached, CachedUpdateNotes.decode(cached.encode(), UpdateChannel.Test))
        assertNull(CachedUpdateNotes.decode(cached.encode(), UpdateChannel.Stable))
        assertNull(CachedUpdateNotes.decode("bad", UpdateChannel.Test))
    }
}
