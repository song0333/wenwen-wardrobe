package com.wenwen.wardrobe

import com.wenwen.wardrobe.data.tryon.TryOnPagePhase
import com.wenwen.wardrobe.data.tryon.TryOnPageState
import com.wenwen.wardrobe.ui.tryon.tryOnCanCancel
import com.wenwen.wardrobe.ui.tryon.tryOnPrimaryAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #420 片 2：主按钮文案只认片 1 状态契约，
 * 状态区映射见 #438，取消只在已发送与生成中。
 */
class TryOnPageRedesign420Test {

    private fun state(phase: TryOnPagePhase) = TryOnPageState(phase = phase)

    @Test fun primaryLabelsByPhase() {
        assertEquals("开始试穿", tryOnPrimaryAction(null).label)
        assertEquals("生成上身效果图", tryOnPrimaryAction(state(TryOnPagePhase.READY)).subtitle) // Issue #654 去口语化
        assertEquals("去配置", tryOnPrimaryAction(state(TryOnPagePhase.NOT_CONFIGURED)).label)
        assertEquals("更新配置", tryOnPrimaryAction(state(TryOnPagePhase.CONFIG_EXPIRED)).label)
        assertEquals("添加人物照", tryOnPrimaryAction(state(TryOnPagePhase.NO_PERSON_PHOTO)).label)
        assertEquals(
            "先看清照片会发到哪里",
            tryOnPrimaryAction(state(TryOnPagePhase.NOT_CONSENTED)).subtitle,
        )
        assertEquals("再试一次", tryOnPrimaryAction(state(TryOnPagePhase.FAILED)).label)
        assertEquals("重新生成", tryOnPrimaryAction(state(TryOnPagePhase.RESULT_READY)).label)
        assertEquals("开始试穿", tryOnPrimaryAction(state(TryOnPagePhase.CANCELLED)).label)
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

    @Test fun cancelVisibility() {
        assertTrue(tryOnCanCancel(state(TryOnPagePhase.QUEUED)))
        assertTrue(tryOnCanCancel(state(TryOnPagePhase.GENERATING)))
        assertFalse(tryOnCanCancel(state(TryOnPagePhase.RESULT_READY)))
        assertFalse(tryOnCanCancel(state(TryOnPagePhase.READY)))
        assertFalse(tryOnCanCancel(null))
    }
}
