package com.wenwen.wardrobe

import android.provider.MediaStore
import com.wenwen.wardrobe.ui.share.ShareImageSaver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShareImageSaverTest {

    @Test fun fileNameCarriesTimestamp() {
        val cal = Calendar.getInstance(TimeZone.getDefault()).apply {
            set(2026, Calendar.DECEMBER, 17, 18, 39, 5)
        }
        assertEquals("wenwen-outfit-20261217-183905-000.jpg", ShareImageSaver.fileName(cal.timeInMillis))
    }

    @Test fun pendingValuesTargetAlbumFolder() {
        val values = ShareImageSaver.pendingValues("wenwen-outfit-20261217-183905-000.jpg")
        assertEquals("wenwen-outfit-20261217-183905-000.jpg",
            values.getAsString(MediaStore.Images.Media.DISPLAY_NAME))
        assertEquals("image/jpeg", values.getAsString(MediaStore.Images.Media.MIME_TYPE))
        assertEquals("Pictures/文文衣橱",
            values.getAsString(MediaStore.Images.Media.RELATIVE_PATH))
        assertEquals(1, values.getAsInteger(MediaStore.Images.Media.IS_PENDING))
        assertTrue(ShareImageSaver.ALBUM_RELATIVE_PATH.startsWith("Pictures/"))
    }
}
