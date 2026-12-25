package com.wenwen.wardrobe

import com.wenwen.wardrobe.coordination.AppEffect
import com.wenwen.wardrobe.coordination.CrossPageIntentRouter
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Issue #563 B3 跨页意图路由器：effect 分发顺序与契约一、二一致，
 * 用记录型假宿主断言命令序列，不只断言不抛错。
 */
class CrossPageIntentRouter563Test {

    private class FakeHost {
        val calls = mutableListOf<String>()
        val router = CrossPageIntentRouter(
            CrossPageIntentRouter.Handlers(
                navigate = { calls += "navigate:$it" },
                openPendingQueue = { calls += "openPendingQueue" },
                launchMusePicker = { calls += "launchMusePicker" },
                launchAlbumPicker = { calls += "launchAlbumPicker" },
                openCaptureFlow = { calls += "openCaptureFlow:$it" },
            ),
        )
    }

    @Test
    fun `navigate pending confirm refreshes only when intake real`() {
        val real = FakeHost()
        real.router.navigateRoute("PendingConfirm", intakeReal = true)
        assertEquals(listOf("openPendingQueue"), real.calls)

        val demo = FakeHost()
        demo.router.navigateRoute("PendingConfirm", intakeReal = false)
        assertEquals(listOf("navigate:PendingConfirm"), demo.calls)
    }

    @Test
    fun `navigate ordinary route goes direct`() {
        val host = FakeHost()
        host.router.navigateRoute("Match", intakeReal = true)
        assertEquals(listOf("navigate:Match"), host.calls)
    }

    @Test
    fun `add entry five entries dispatch in contract order`() {
        val host = FakeHost()
        host.router.addEntry("Import", intakeReal = true)
        host.router.addEntry("Muse", intakeReal = true)
        host.router.addEntry("Burst", intakeReal = true)
        host.router.addEntry("Album", intakeReal = true)
        host.router.addEntry("Pending", intakeReal = true)
        assertEquals(
            listOf(
                "navigate:Import",
                "navigate:Import",
                "launchMusePicker",
                "openCaptureFlow:BURST",
                "openCaptureFlow:ALBUM",
                "launchAlbumPicker",
                "openPendingQueue",
            ),
            host.calls,
        )
    }

    @Test
    fun `add entry demo mode launches no picker`() {
        val host = FakeHost()
        host.router.addEntry("Muse", intakeReal = false)
        host.router.addEntry("Album", intakeReal = false)
        assertEquals(
            listOf("navigate:Import", "openCaptureFlow:ALBUM"),
            host.calls,
        )
    }

    @Test
    fun `unknown add entry dispatches nothing`() {
        val host = FakeHost()
        host.router.addEntry("Community", intakeReal = true)
        assertEquals(emptyList<String>(), host.calls)
    }

    @Test
    fun `dispatch ignores effects owned by other coordination axes`() {
        val host = FakeHost()
        host.router.dispatch(
            listOf(
                AppEffect.OpenUpdateSettings,
                AppEffect.RegisterPendingTryOn(7L),
                AppEffect.ClearSelectorContext,
                AppEffect.GoBack,
                AppEffect.ClearTryOnSelection,
                AppEffect.Navigate("Today"),
            ),
        )
        assertEquals(listOf("navigate:Today"), host.calls)
    }
}
