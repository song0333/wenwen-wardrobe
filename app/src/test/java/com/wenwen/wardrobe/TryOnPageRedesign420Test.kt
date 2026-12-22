package com.wenwen.wardrobe

import com.wenwen.wardrobe.data.tryon.TryOnPagePhase
import com.wenwen.wardrobe.data.tryon.TryOnPageState
import com.wenwen.wardrobe.ui.tryon.tryOnCanCancel
import com.wenwen.wardrobe.ui.tryon.tryOnPrimaryAction
import com.wenwen.wardrobe.ui.tryon.tryOnProgressStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #420 片 2：主按钮文案只认片 1 状态契约，
 * 三步进度不编百分比，取消只在已发送与生成中。
 */
class TryOnPageRedesign420Test {

    private fun state(phase: TryOnPagePhase) = TryOnPageState(phase = phase)

    @Test fun primaryLabelsByPhase() {
        assertEquals("上身试穿", tryOnPrimaryAction(null).label)
        assertEquals("走队列生成，约几分钟", tryOnPrimaryAction(state(TryOnPagePhase.READY)).subtitle)
        assertEquals("去隐私与数据配置", tryOnPrimaryAction(state(TryOnPagePhase.NOT_CONFIGURED)).label)
        assertEquals("更新配置", tryOnPrimaryAction(state(TryOnPagePhase.CONFIG_EXPIRED)).label)
        assertEquals("添加人物照", tryOnPrimaryAction(state(TryOnPagePhase.NO_PERSON_PHOTO)).label)
        assertEquals(
            "发送前先确认上传同意",
            tryOnPrimaryAction(state(TryOnPagePhase.NOT_CONSENTED)).subtitle,
        )
        assertEquals("再试一次", tryOnPrimaryAction(state(TryOnPagePhase.FAILED)).label)
        assertEquals("重新生成", tryOnPrimaryAction(state(TryOnPagePhase.RESULT_READY)).label)
        assertEquals("上身试穿", tryOnPrimaryAction(state(TryOnPagePhase.CANCELLED)).label)
    }

    @Test fun activePhasesDisablePrimary() {
        assertFalse(tryOnPrimaryAction(state(TryOnPagePhase.QUEUED)).enabled)
        assertEquals("排队中…", tryOnPrimaryAction(state(TryOnPagePhase.QUEUED)).label)
        assertFalse(tryOnPrimaryAction(state(TryOnPagePhase.GENERATING)).enabled)
        assertEquals("生成中…", tryOnPrimaryAction(state(TryOnPagePhase.GENERATING)).label)
        // 门禁态可点去处理，不建单由片 1 控制器保证。
        assertTrue(tryOnPrimaryAction(state(TryOnPagePhase.NOT_CONFIGURED)).enabled)
        assertTrue(tryOnPrimaryAction(state(TryOnPagePhase.NO_PERSON_PHOTO)).enabled)
    }

    @Test fun progressStepsAndCancelVisibility() {
        assertEquals(0, tryOnProgressStep(state(TryOnPagePhase.QUEUED)))
        assertEquals(1, tryOnProgressStep(state(TryOnPagePhase.GENERATING)))
        assertEquals(2, tryOnProgressStep(state(TryOnPagePhase.RESULT_READY)))
        assertNull(tryOnProgressStep(state(TryOnPagePhase.READY)))
        assertNull(tryOnProgressStep(null))
        assertTrue(tryOnCanCancel(state(TryOnPagePhase.QUEUED)))
        assertTrue(tryOnCanCancel(state(TryOnPagePhase.GENERATING)))
        assertFalse(tryOnCanCancel(state(TryOnPagePhase.RESULT_READY)))
        assertFalse(tryOnCanCancel(state(TryOnPagePhase.READY)))
        assertFalse(tryOnCanCancel(null))
    }
}
