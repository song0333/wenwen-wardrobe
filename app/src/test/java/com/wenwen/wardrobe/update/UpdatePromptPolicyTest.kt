package com.wenwen.wardrobe.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 升级弹窗判定（Issue #157）：标题口径与稍后防骚扰。 */
class UpdatePromptPolicyTest {
    @Test
    fun titleAddsVersionPrefixOnce() {
        assertEquals("v0.1.0-test.21", UpdatePromptPolicy.title("0.1.0-test.21"))
        assertEquals("v0.1.0", UpdatePromptPolicy.title("v0.1.0"))
        assertEquals("v0.1.0", UpdatePromptPolicy.title(" 0.1.0 "))
    }

    @Test
    fun newerVersionPromptsWhenNothingDismissed() {
        assertTrue(
            UpdatePromptPolicy.shouldPrompt(
                manifestVersionCode = 100210,
                currentVersionCode = 100200,
                dismissedVersionCode = 0,
            ),
        )
    }

    @Test
    fun sameOrOlderVersionNeverPrompts() {
        assertFalse(
            UpdatePromptPolicy.shouldPrompt(
                manifestVersionCode = 100200,
                currentVersionCode = 100200,
                dismissedVersionCode = 0,
            ),
        )
        assertFalse(
            UpdatePromptPolicy.shouldPrompt(
                manifestVersionCode = 100190,
                currentVersionCode = 100200,
                dismissedVersionCode = 0,
            ),
        )
    }

    @Test
    fun dismissedVersionStaysQuietUntilNewerArrives() {
        // 点了稍后：同一版本每次启动都不再弹。
        assertFalse(
            UpdatePromptPolicy.shouldPrompt(
                manifestVersionCode = 100210,
                currentVersionCode = 100200,
                dismissedVersionCode = 100210,
            ),
        )
        // 更新的版本出现：重新弹。
        assertTrue(
            UpdatePromptPolicy.shouldPrompt(
                manifestVersionCode = 100220,
                currentVersionCode = 100200,
                dismissedVersionCode = 100210,
            ),
        )
        // 已装上忽略过的版本之后，清单同版本不弹。
        assertFalse(
            UpdatePromptPolicy.shouldPrompt(
                manifestVersionCode = 100210,
                currentVersionCode = 100210,
                dismissedVersionCode = 100210,
            ),
        )
    }
}
