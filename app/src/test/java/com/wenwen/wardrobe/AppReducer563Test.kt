package com.wenwen.wardrobe

import com.wenwen.wardrobe.coordination.AppEffect
import com.wenwen.wardrobe.coordination.AppEvent
import com.wenwen.wardrobe.coordination.AppReducer
import com.wenwen.wardrobe.coordination.AppState
import com.wenwen.wardrobe.data.settings.NotificationOpenRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Issue #563 B3 纯 reducer：跨页决策与行为契约
 * docs/B3-HOST-BEHAVIOR-CONTRACT.md 逐条对应。断言同时覆盖
 * 结果状态、副作用顺序与边界（重复序号、未知路由、闸门拒绝）。
 */
class AppReducer563Test {

    @Test
    fun `update external route consumes sequence and opens update settings`() {
        val result = AppReducer.reduce(
            AppState(consumedExternalRequestId = 3L),
            AppEvent.ExternalRouteReceived(4L, NotificationOpenRoute.UPDATE),
        )
        assertEquals(4L, result.state.consumedExternalRequestId)
        assertNull(result.state.pendingTryOnRequestId)
        assertEquals(listOf(AppEffect.OpenUpdateSettings), result.effects)
    }

    @Test
    fun `tryon external route registers pending without navigating`() {
        val result = AppReducer.reduce(
            AppState(),
            AppEvent.ExternalRouteReceived(9L, NotificationOpenRoute.TRYON),
        )
        assertEquals(9L, result.state.consumedExternalRequestId)
        assertEquals(9L, result.state.pendingTryOnRequestId)
        assertEquals(
            listOf(AppEffect.RegisterPendingTryOn(9L)),
            result.effects,
        )
    }

    @Test
    fun `duplicate and stale external routes are ignored entirely`() {
        val state = AppState(
            consumedExternalRequestId = 9L,
            pendingTryOnRequestId = 9L,
        )
        for (id in listOf(9L, 8L, 0L, -1L)) {
            val result = AppReducer.reduce(
                state,
                AppEvent.ExternalRouteReceived(
                    id,
                    NotificationOpenRoute.UPDATE,
                ),
            )
            assertEquals(state, result.state)
            assertEquals(emptyList<AppEffect>(), result.effects)
        }
    }

    @Test
    fun `unknown external route is consumed without navigation`() {
        val result = AppReducer.reduce(
            AppState(consumedExternalRequestId = 1L),
            AppEvent.ExternalRouteReceived(2L, "daily-report"),
        )
        assertEquals(2L, result.state.consumedExternalRequestId)
        assertNull(result.state.pendingTryOnRequestId)
        assertEquals(emptyList<AppEffect>(), result.effects)
    }

    @Test
    fun `newer tryon request replaces pending registration`() {
        val first = AppReducer.reduce(
            AppState(),
            AppEvent.ExternalRouteReceived(5L, NotificationOpenRoute.TRYON),
        )
        val second = AppReducer.reduce(
            first.state,
            AppEvent.ExternalRouteReceived(6L, NotificationOpenRoute.TRYON),
        )
        assertEquals(6L, second.state.pendingTryOnRequestId)
        assertEquals(
            listOf(AppEffect.RegisterPendingTryOn(6L)),
            second.effects,
        )
    }

    @Test
    fun `resolution started clears pending and keeps consumed sequence`() {
        val result = AppReducer.reduce(
            AppState(
                consumedExternalRequestId = 9L,
                pendingTryOnRequestId = 9L,
            ),
            AppEvent.TryOnDeepLinkResolutionStarted,
        )
        assertEquals(9L, result.state.consumedExternalRequestId)
        assertNull(result.state.pendingTryOnRequestId)
        assertEquals(emptyList<AppEffect>(), result.effects)
    }

    @Test
    fun `pending confirm refreshes queue only in real intake mode`() {
        val real = AppReducer.reduce(
            AppState(),
            AppEvent.NavigateRequested("PendingConfirm", intakeReal = true),
        )
        assertEquals(listOf(AppEffect.OpenPendingQueue), real.effects)

        val demo = AppReducer.reduce(
            AppState(),
            AppEvent.NavigateRequested("PendingConfirm", intakeReal = false),
        )
        assertEquals(
            listOf(AppEffect.Navigate("PendingConfirm")),
            demo.effects,
        )
    }

    @Test
    fun `ordinary route navigates directly in both modes`() {
        for (real in listOf(true, false)) {
            val result = AppReducer.reduce(
                AppState(),
                AppEvent.NavigateRequested("Wardrobe", intakeReal = real),
            )
            assertEquals(
                listOf(AppEffect.Navigate("Wardrobe")),
                result.effects,
            )
            assertEquals(AppState(), result.state)
        }
    }

    @Test
    fun `add entry import and pending dispatch`() {
        assertEquals(
            listOf(AppEffect.Navigate("Import")),
            AppReducer.reduce(
                AppState(),
                AppEvent.AddEntrySelected("Import", intakeReal = true),
            ).effects,
        )
        assertEquals(
            listOf(AppEffect.OpenPendingQueue),
            AppReducer.reduce(
                AppState(),
                AppEvent.AddEntrySelected("Pending", intakeReal = false),
            ).effects,
        )
    }

    @Test
    fun `add entry muse navigates before launching picker only when real`() {
        assertEquals(
            listOf(AppEffect.Navigate("Import"), AppEffect.LaunchMusePicker),
            AppReducer.reduce(
                AppState(),
                AppEvent.AddEntrySelected("Muse", intakeReal = true),
            ).effects,
        )
        assertEquals(
            listOf(AppEffect.Navigate("Import")),
            AppReducer.reduce(
                AppState(),
                AppEvent.AddEntrySelected("Muse", intakeReal = false),
            ).effects,
        )
    }

    @Test
    fun `add entry burst and album set capture source before picker`() {
        assertEquals(
            listOf(AppEffect.OpenCaptureFlow("BURST")),
            AppReducer.reduce(
                AppState(),
                AppEvent.AddEntrySelected("Burst", intakeReal = true),
            ).effects,
        )
        assertEquals(
            listOf(
                AppEffect.OpenCaptureFlow("ALBUM"),
                AppEffect.LaunchAlbumPicker,
            ),
            AppReducer.reduce(
                AppState(),
                AppEvent.AddEntrySelected("Album", intakeReal = true),
            ).effects,
        )
        assertEquals(
            listOf(AppEffect.OpenCaptureFlow("ALBUM")),
            AppReducer.reduce(
                AppState(),
                AppEvent.AddEntrySelected("Album", intakeReal = false),
            ).effects,
        )
    }

    @Test
    fun `unknown add entry does nothing`() {
        val state = AppState(consumedExternalRequestId = 7L)
        val result = AppReducer.reduce(
            state,
            AppEvent.AddEntrySelected("Community", intakeReal = true),
        )
        assertEquals(state, result.state)
        assertEquals(emptyList<AppEffect>(), result.effects)
    }

    @Test
    fun `back from selector clears context before going back`() {
        val result = AppReducer.reduce(
            AppState(),
            AppEvent.BackRequested("ItemSelector", guardAccepted = true),
        )
        assertEquals(
            listOf(AppEffect.ClearSelectorContext, AppEffect.GoBack),
            result.effects,
        )
    }

    @Test
    fun `back from other routes only goes back`() {
        for (route in listOf("Today", "Wardrobe", "Match", "ItemDetail")) {
            val result = AppReducer.reduce(
                AppState(),
                AppEvent.BackRequested(route, guardAccepted = true),
            )
            assertEquals(listOf(AppEffect.GoBack), result.effects)
        }
    }

    @Test
    fun `guard rejected back does nothing even from selector`() {
        val state = AppState(pendingTryOnRequestId = 3L)
        val result = AppReducer.reduce(
            state,
            AppEvent.BackRequested("ItemSelector", guardAccepted = false),
        )
        assertEquals(state, result.state)
        assertEquals(emptyList<AppEffect>(), result.effects)
    }

    @Test
    fun `tryon selection kept on four related routes`() {
        for (route in listOf("TryOn", "MyOutfits", "Finalize", "ItemDetail")) {
            val result = AppReducer.reduce(
                AppState(),
                AppEvent.RouteChanged(route),
            )
            assertEquals(emptyList<AppEffect>(), result.effects)
        }
    }

    @Test
    fun `tryon selection cleared outside related routes`() {
        for (route in listOf("Today", "Wardrobe", "Match", "Settings")) {
            val result = AppReducer.reduce(
                AppState(),
                AppEvent.RouteChanged(route),
            )
            assertEquals(
                listOf(AppEffect.ClearTryOnSelection),
                result.effects,
            )
        }
    }
}
