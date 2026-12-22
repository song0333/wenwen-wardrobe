package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.tryon.TryOnEntryState
import com.wenwen.wardrobe.ui.tryon.TryOnViewMode
import com.wenwen.wardrobe.ui.tryon.isSuspectedScreenshotName
import com.wenwen.wardrobe.ui.tryon.tryOnEntryState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Issue #437：入口三态 label 与落地 tab 一致，截图疑似提示。 */
class TryOnEntry437Test {
    @Test fun entryStatesLabelAndLandingMatch() {
        assertEquals(
            TryOnEntryState.TRY_THIS,
            tryOnEntryState(hasResult = false, hasActiveRecord = false),
        )
        assertEquals("试穿这套", TryOnEntryState.TRY_THIS.label)
        assertEquals(TryOnViewMode.EXPLODED, TryOnEntryState.TRY_THIS.landing)
        assertEquals(
            TryOnEntryState.GENERATING,
            tryOnEntryState(hasResult = false, hasActiveRecord = true),
        )
        assertEquals("生成中·看进度", TryOnEntryState.GENERATING.label)
        assertEquals(TryOnViewMode.EXPLODED, TryOnEntryState.GENERATING.landing)
        assertEquals(
            TryOnEntryState.VIEW_RESULT,
            tryOnEntryState(hasResult = true, hasActiveRecord = false),
        )
        assertEquals("看上身效果", TryOnEntryState.VIEW_RESULT.label)
        assertEquals(TryOnViewMode.ON_BODY, TryOnEntryState.VIEW_RESULT.landing)
        // 重新生成中即使有旧结果也先看进度，不冒充新结果已好。
        assertEquals(
            TryOnEntryState.GENERATING,
            tryOnEntryState(hasResult = true, hasActiveRecord = true),
        )
    }

    @Test fun suspectedScreenshotNames() {
        assertTrue(isSuspectedScreenshotName("Screenshot_20261222.png"))
        assertTrue(isSuspectedScreenshotName("截图_001.jpg"))
        assertTrue(isSuspectedScreenshotName("截屏2026.png"))
        assertFalse(isSuspectedScreenshotName("IMG_20261222.jpg"))
        assertFalse(isSuspectedScreenshotName(null))
    }
}
