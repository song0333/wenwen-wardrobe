package com.wenwen.wardrobe

import com.wenwen.wardrobe.coordination.AppEffect
import com.wenwen.wardrobe.coordination.NavigationAdapter
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Issue #563 B3 导航适配判定：holder 差集、延迟清理与返回
 * effect 与契约三、六对应，切 Tab 不清状态。
 */
class NavigationAdapter563Test {

    @Test
    fun `removed keys are old minus new`() {
        assertEquals(
            setOf("detail-1"),
            NavigationAdapter.removedHolderKeys(
                oldKeys = setOf("today", "detail-1", "wardrobe"),
                newKeys = setOf("today", "wardrobe"),
            ),
        )
    }

    @Test
    fun `tab switch removes nothing`() {
        val keys = setOf("today", "wardrobe", "match", "settings")
        assertEquals(
            emptySet<String>(),
            NavigationAdapter.removedHolderKeys(keys, keys),
        )
    }

    @Test
    fun `push removes nothing and pop removes popped page`() {
        assertEquals(
            emptySet<String>(),
            NavigationAdapter.removedHolderKeys(
                setOf("match"),
                setOf("match", "selector"),
            ),
        )
        assertEquals(
            setOf("selector"),
            NavigationAdapter.removedHolderKeys(
                setOf("match", "selector"),
                setOf("match"),
            ),
        )
    }

    @Test
    fun `no cleanup while transition running`() {
        assertEquals(
            emptySet<String>(),
            NavigationAdapter.removableKeys(
                pendingRemoval = setOf("detail-1"),
                currentKeys = setOf("today"),
                transitionRunning = true,
            ),
        )
        assertEquals(
            setOf("detail-1"),
            NavigationAdapter.pendingAfterCleanup(
                pendingRemoval = setOf("detail-1"),
                transitionRunning = true,
            ),
        )
    }

    @Test
    fun `cleanup after transition only removes keys outside current stacks`() {
        assertEquals(
            setOf("detail-1"),
            NavigationAdapter.removableKeys(
                pendingRemoval = setOf("detail-1", "wardrobe"),
                currentKeys = setOf("today", "wardrobe"),
                transitionRunning = false,
            ),
        )
        assertEquals(
            emptySet<String>(),
            NavigationAdapter.pendingAfterCleanup(
                pendingRemoval = setOf("detail-1", "wardrobe"),
                transitionRunning = false,
            ),
        )
    }

    @Test
    fun `back from selector clears context before going back`() {
        assertEquals(
            listOf(AppEffect.ClearSelectorContext, AppEffect.GoBack),
            NavigationAdapter.backEffects("ItemSelector", true),
        )
    }

    @Test
    fun `back from other route only goes back`() {
        assertEquals(
            listOf(AppEffect.GoBack),
            NavigationAdapter.backEffects("ItemDetail", true),
        )
    }

    @Test
    fun `guard rejected back does nothing`() {
        assertEquals(
            emptyList<AppEffect>(),
            NavigationAdapter.backEffects("ItemSelector", false),
        )
    }
}
