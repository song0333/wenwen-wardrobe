package com.wenwen.wardrobe

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.ui.components.WenwenPrimaryButton
import com.wenwen.wardrobe.ui.components.WenwenSecondaryButton
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Issue #124 Material 3 第一批：令牌映射与共享按钮契约。
 * 弹层容器角色走 surface 令牌；主按钮 56/52/48dp、次按钮 48dp，
 * 禁用与 loading 不回调，读屏描述与原自绘实现一致。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class MaterialThemeScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun containerRolesMapToSurfaceTokenLight() = assertContainerRoles(dark = false)

    @Test fun containerRolesMapToSurfaceTokenDark() = assertContainerRoles(dark = true)

    private fun assertContainerRoles(dark: Boolean) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = dark) {
                val scheme = MaterialTheme.colorScheme
                val tokens = LocalWenwenColors.current
                assertEquals(tokens.surface, scheme.surfaceContainerLow)
                assertEquals(tokens.surfaceRaised, scheme.surfaceContainer)
                assertEquals(tokens.surfaceRaised, scheme.surfaceContainerHigh)
                assertEquals(tokens.surface, scheme.surfaceTint)
                assertEquals(tokens.primaryButton, scheme.primary)
                assertEquals(tokens.pageBackground, scheme.background)
                assertEquals(tokens.accentStrong, scheme.secondary)
                assertEquals(tokens.accentSoft, scheme.tertiary)
                assertEquals(tokens.danger, scheme.error)
                assertEquals(tokens.pageBackground, scheme.onError) // #612 片4：暗奶油对 danger 仅 1.57，onError 改页底
                assertEquals(tokens.dangerContainer, scheme.errorContainer)
                assertEquals(tokens.onDangerContainer, scheme.onErrorContainer)
            }
        }
    }

    @Test fun primaryButtonHeightsAndClickContract() {
        var clicks = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                Column(Modifier.width(321.dp)) {
                    WenwenPrimaryButton(text = "就穿这套", onClick = { clicks++ })
                    WenwenPrimaryButton(
                        text = "确认入库",
                        onClick = { clicks++ },
                        height = 52.dp,
                        contentPadding = PaddingValues(horizontal = 20.dp),
                    )
                    WenwenPrimaryButton(
                        text = "保存搭配",
                        onClick = { clicks++ },
                        height = 48.dp,
                        enabled = false,
                    )
                    WenwenPrimaryButton(
                        text = "正在生成",
                        onClick = { clicks++ },
                        loading = true,
                    )
                }
            }
        }
        composeRule.onNodeWithContentDescription("就穿这套")
            .assertHeightIsEqualTo(WenwenTokens.Size.primaryButtonHeight)
            .assertIsEnabled()
            .performClick()
        composeRule.onNodeWithContentDescription("确认入库")
            .assertHeightIsEqualTo(52.dp)
            .performClick()
        composeRule.onNodeWithContentDescription("保存搭配")
            .assertHeightIsEqualTo(48.dp)
            .assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("正在生成，正在处理")
            .assertIsNotEnabled()
        assertEquals(2, clicks)
    }

    @Test fun secondaryButtonHeightDisabledAndDescription() {
        var clicks = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                Column(Modifier.width(321.dp)) {
                    WenwenSecondaryButton(
                        text = "换一套",
                        onClick = { clicks++ },
                        contentDescription = "换一套",
                    )
                    WenwenSecondaryButton(
                        text = "稍后再说",
                        onClick = { clicks++ },
                        enabled = false,
                    )
                }
            }
        }
        composeRule.onNodeWithContentDescription("换一套")
            .assertHeightIsEqualTo(WenwenTokens.Size.secondaryButtonHeight)
            .performClick()
        composeRule.onNodeWithText("稍后再说").assertIsNotEnabled()
        assertEquals(1, clicks)
    }
}
