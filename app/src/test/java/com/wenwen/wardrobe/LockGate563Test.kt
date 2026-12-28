package com.wenwen.wardrobe

import com.wenwen.wardrobe.coordination.LockGate
import com.wenwen.wardrobe.coordination.LockGate.EntrySource
import com.wenwen.wardrobe.coordination.LockGate.PreLockDecision
import com.wenwen.wardrobe.coordination.LockGate.SelectorSubmitDecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #563 B3 锁态跨页门：预锁定与选择器写回判定与契约五对应，
 * 文案逐字锁定，不打通今日锁与搭配部位锁。
 */
class LockGate563Test {

    @Test
    fun `wardrobe around attempt fills around slot`() {
        assertEquals(
            PreLockDecision.Attempt(fillAroundSlot = true),
            LockGate.preLockAttempt(EntrySource.WardrobeAround, true),
        )
    }

    @Test
    fun `category use attempt fills around slot for direct try on`() {
        // Issue #669：类别二级页锁定本件并补空位后直达试穿。
        assertEquals(
            PreLockDecision.Attempt(fillAroundSlot = true),
            LockGate.preLockAttempt(EntrySource.CategoryUse, true),
        )
        assertEquals(
            PreLockDecision.NotInMatch("包和配饰不进搭配页了，衣橱里照常能看。"),
            LockGate.preLockAttempt(
                EntrySource.CategoryUse, true, inMatchSlots = false,
            ),
        )
    }

    @Test
    fun `detail use attempt does not fill around slot`() {
        assertEquals(
            PreLockDecision.Attempt(fillAroundSlot = false),
            LockGate.preLockAttempt(EntrySource.DetailUse, true),
        )
    }

    @Test
    fun `unresolved item stays with not synced message both entries`() {
        for (source in EntrySource.entries) {
            assertEquals(
                PreLockDecision.NotSynced("这件衣服还没同步好，稍后再试。"),
                LockGate.preLockAttempt(source, false),
            )
        }
    }

    @Test
    fun `pre lock success notice names item and unlock path`() {
        assertEquals(
            PreLockDecision.Locked(
                "已锁定白衬衫，洗牌和 AI 补全不会动它，点锁角标可解锁。",
            ),
            LockGate.preLockResult("白衬衫", true),
        )
    }

    @Test
    fun `pre lock failure stays with saving message`() {
        assertEquals(
            PreLockDecision.SavingBlocked(
                "搭配正在保存，这件没能换上，稍后再试。",
            ),
            LockGate.preLockResult("白衬衫", false),
        )
    }

    @Test
    fun `selector submit proceeds when lock set matches and item present`() {
        assertEquals(
            SelectorSubmitDecision.Proceed,
            LockGate.selectorSubmit(
                submittedLockedItemIds = setOf("a"),
                currentLockedItemIds = setOf("a"),
                itemResolved = true,
                demoSession = false,
                stillInWardrobe = true,
            ),
        )
    }

    @Test
    fun `selector submit rejects changed lock set first`() {
        assertEquals(
            SelectorSubmitDecision.Reject(
                SelectorSubmitDecision.Reason.LockSetChanged,
            ),
            LockGate.selectorSubmit(
                submittedLockedItemIds = setOf("a"),
                currentLockedItemIds = setOf("a", "b"),
                itemResolved = false,
                demoSession = false,
                stillInWardrobe = false,
            ),
        )
    }

    @Test
    fun `selector submit rejects missing item`() {
        assertEquals(
            SelectorSubmitDecision.Reject(
                SelectorSubmitDecision.Reason.ItemMissing,
            ),
            LockGate.selectorSubmit(
                submittedLockedItemIds = emptySet(),
                currentLockedItemIds = emptySet(),
                itemResolved = false,
                demoSession = false,
                stillInWardrobe = true,
            ),
        )
    }

    @Test
    fun `selector submit rejects deleted item only in production`() {
        assertEquals(
            SelectorSubmitDecision.Reject(
                SelectorSubmitDecision.Reason.ItemDeleted,
            ),
            LockGate.selectorSubmit(
                submittedLockedItemIds = emptySet(),
                currentLockedItemIds = emptySet(),
                itemResolved = true,
                demoSession = false,
                stillInWardrobe = false,
            ),
        )
        assertEquals(
            SelectorSubmitDecision.Proceed,
            LockGate.selectorSubmit(
                submittedLockedItemIds = emptySet(),
                currentLockedItemIds = emptySet(),
                itemResolved = true,
                demoSession = true,
                stillInWardrobe = false,
            ),
        )
    }

    @Test
    fun `target lock available with item or explicit empty only`() {
        assertTrue(LockGate.targetLockAvailable(true, false))
        assertTrue(LockGate.targetLockAvailable(false, true))
        assertTrue(LockGate.targetLockAvailable(true, true))
        assertFalse(LockGate.targetLockAvailable(false, false))
    }

    @Test
    fun `replace notice only when still locked`() {
        assertEquals(
            "已换上牛仔裤，下装仍锁定，点锁角标可解锁。",
            LockGate.replaceNotice("牛仔裤", "下装", true),
        )
        assertNull(LockGate.replaceNotice("牛仔裤", "下装", false))
    }

    @Test
    fun `leave empty notice only when still locked`() {
        assertEquals(
            "已留空，配饰仍锁定，AI 补全不会填，点锁角标可解锁。",
            LockGate.leaveEmptyNotice("配饰", true),
        )
        assertNull(LockGate.leaveEmptyNotice("配饰", false))
    }
}
