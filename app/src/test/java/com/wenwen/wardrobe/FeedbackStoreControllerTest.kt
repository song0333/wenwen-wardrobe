package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.settingsdetail.FeedbackStore
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Issue #239 反馈本机记录：追加、中文多行、空白拒绝、写失败抛错。 */
class FeedbackStoreControllerTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun recordAppendsWithVersionAndTimestamp() {
        val dir = File(temp.newFolder("feedback"), "nested")
        val store = FeedbackStore(dir)
        val file = store.record("第一行\n第二行", "0.1.0-test.26", 1_700_000_000_000L)
        store.record("第二条反馈", "0.1.0-test.26", 1_700_000_060_000L)
        val text = file.readText(Charsets.UTF_8)
        assertTrue(text.contains("版本 0.1.0-test.26"))
        assertTrue(text.contains("第一行\n第二行"))
        assertTrue(text.contains("第二条反馈"))
        assertEquals(FeedbackStore.FILE_NAME, file.name)
    }

    @Test fun blankFeedbackRejectedAndNotWritten() {
        val dir = temp.newFolder("feedback-blank")
        assertThrows(IllegalArgumentException::class.java) {
            FeedbackStore(dir).record("   ", "0.1.0", 0L)
        }
        assertTrue(!File(dir, FeedbackStore.FILE_NAME).exists())
    }

    /** Issue #239：写失败真抛错，宿主据此明示可重试，不假装记录成功。 */
    @Test fun writeFailureThrows() {
        val notDir = temp.newFile("feedback-not-dir")
        assertThrows(Exception::class.java) {
            FeedbackStore(notDir).record("写不进去", "0.1.0", 0L)
        }
    }
}
