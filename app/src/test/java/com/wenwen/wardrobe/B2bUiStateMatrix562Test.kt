package com.wenwen.wardrobe

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.data.tryon.TryOnSemiAuto
import com.wenwen.wardrobe.ui.navigation.TodayRouteContent
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.shuffle.ShuffleUiState
import com.wenwen.wardrobe.ui.shuffle.demoShuffleOutfits
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.today.TodayOutfit
import com.wenwen.wardrobe.ui.today.drawGarment
import com.wenwen.wardrobe.ui.today.garmentColor
import com.wenwen.wardrobe.ui.tryon.TryOnConsentDialog
import com.wenwen.wardrobe.ui.tryon.TryOnConsentScreenshotContent
import com.wenwen.wardrobe.ui.tryon.TryOnNotificationAskDialog
import com.wenwen.wardrobe.ui.tryon.TryOnNotificationAskScreenshotContent
import com.wenwen.wardrobe.ui.tryon.TryOnQueueConfigScreenshotContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * B2B 关键 UI 状态矩阵（Issue #562）：试穿半自动三弹窗
 * （同意 / 队列配置 / 通知说明）此前整块零覆盖，本文件按
 * 空、非法、不完整、完整、已有配置、清空、同意、拒绝逐态
 * 断言语义节点与事件；今日页补加载、错误重试、空态入口与
 * 喜欢偏好信号；Artwork 只测输入契约（配色分档与五类单品
 * 绘制入口），不追绘制行数。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class B2bUiStateMatrix562Test {
    @get:Rule val composeRule = createComposeRule()

    // ---- 试穿同意弹窗 ----

    @Test fun consentDialogAgreeAndDismissFireSeparately() {
        var agreed = 0
        var dismissed = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TryOnConsentDialog(onAgree = { agreed++ }, onDismiss = { dismissed++ })
            }
        }
        composeRule.onNodeWithText("上传照片前先确认").assertIsDisplayed()
        // 同意全文必须整段在场，不许截断成摘要
        composeRule.onNodeWithText(TryOnSemiAuto.CONSENT_TEXT).assertExists()
        composeRule.onNodeWithText("先不发").performClick()
        assertEquals(0, agreed)
        assertEquals(1, dismissed)
        composeRule.onNodeWithText("同意并发送").performClick()
        assertEquals(1, agreed)
        assertEquals(1, dismissed)
    }

    @Test fun consentScreenshotContentButtonsFire() {
        var agreed = 0
        var dismissed = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TryOnConsentScreenshotContent(
                    onAgree = { agreed++ },
                    onDismiss = { dismissed++ },
                )
            }
        }
        composeRule.onNodeWithText("同意并发送").performClick()
        composeRule.onNodeWithText("先不发").performClick()
        assertEquals(1, agreed)
        assertEquals(1, dismissed)
    }

    // ---- 试穿队列配置弹窗 ----

    @Test fun queueConfigEmptyCannotSaveAndHasNoClear() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TryOnQueueConfigScreenshotContent(
                    initialBaseUrl = "",
                    hasToken = false,
                    onSave = { _, _ -> error("空配置不许保存") },
                    onClear = { error("无配置不许清空") },
                    onDismiss = {},
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(2_000)
        composeRule.onNodeWithText("试穿服务设置").assertIsDisplayed()
        composeRule.onNodeWithText("保存").assertIsNotEnabled()
        composeRule.onNodeWithText("清空配置").assertDoesNotExist()
        composeRule.onNodeWithText("App 令牌").assertIsDisplayed()
    }

    @Test fun queueConfigInvalidUrlShowsHonestErrorAndBlocksSave() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TryOnQueueConfigScreenshotContent(
                    initialBaseUrl = "http://queue.example.com",
                    hasToken = true,
                    onSave = { _, _ -> error("非法地址不许保存") },
                    onClear = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(2_000)
        composeRule.onNodeWithText("服务地址必须以 https:// 开头").assertIsDisplayed()
        composeRule.onNodeWithText("保存").assertIsNotEnabled()
    }

    @Test fun queueConfigValidUrlWithoutTokenStaysDisabledUntilTokenTyped() {
        var saved: Pair<String, String>? = null
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TryOnQueueConfigScreenshotContent(
                    initialBaseUrl = "https://queue.example.com",
                    hasToken = false,
                    onSave = { url, token -> saved = url to token },
                    onClear = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(2_000)
        // 地址合法但没令牌：不完整态，保存禁用
        composeRule.onNodeWithText("保存").assertIsNotEnabled()
        composeRule.onNodeWithText("App 令牌").performTextInput("tok-123")
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.onNodeWithText("保存").assertIsEnabled().performClick()
        assertEquals("https://queue.example.com" to "tok-123", saved)
    }

    @Test fun queueConfigExistingTokenAllowsBlankTokenSaveAndClear() {
        var saved: Pair<String, String>? = null
        var cleared = 0
        var dismissed = 0
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TryOnQueueConfigScreenshotContent(
                    initialBaseUrl = "https://queue.example.com/",
                    hasToken = true,
                    onSave = { url, token -> saved = url to token },
                    onClear = { cleared++ },
                    onDismiss = { dismissed++ },
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(2_000)
        composeRule.onNodeWithText("App 令牌（已保存，留空不改）").assertIsDisplayed()
        // 已有令牌时留空保存合法，空串表示不改令牌
        composeRule.onNodeWithText("保存").assertIsEnabled().performClick()
        assertEquals("https://queue.example.com/" to "", saved)
        composeRule.onNodeWithText("清空配置").performClick()
        assertEquals(1, cleared)
        composeRule.onNodeWithText("取消").performClick()
        assertEquals(1, dismissed)
    }

    // ---- 通知说明弹窗 ----

    @Test fun notificationAskBothPathsContinueGeneration() {
        var allowed = 0
        var skipped = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TryOnNotificationAskDialog(
                    onAllow = { allowed++ },
                    onSkip = { skipped++ },
                )
            }
        }
        composeRule.onNodeWithText("生成好后通知你").assertIsDisplayed()
        composeRule.onNodeWithText("继续但不通知").performClick()
        assertEquals(0, allowed)
        assertEquals(1, skipped)
        composeRule.onNodeWithText("允许通知并继续").performClick()
        assertEquals(1, allowed)
    }

    @Test fun notificationAskScreenshotContentButtonsFire() {
        var allowed = 0
        var skipped = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TryOnNotificationAskScreenshotContent(
                    onAllow = { allowed++ },
                    onSkip = { skipped++ },
                )
            }
        }
        composeRule.onNodeWithText("允许通知并继续").performClick()
        composeRule.onNodeWithText("继续但不通知").performClick()
        assertEquals(1, allowed)
        assertEquals(1, skipped)
    }

    // ---- 今日页状态 ----

    @Test fun todayLoadingStateShowsShufflingWithoutDeckActions() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayRouteContent(
                    onNavigate = {},
                    onSelectTab = {},
                    shuffleState = ShuffleUiState.Loading,
                    dateLine = "12月25日 星期五",
                )
            }
        }
        composeRule.onNodeWithText("正在洗牌…").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("跳过这套").assertDoesNotExist()
        composeRule.onNodeWithText("试穿这套").assertDoesNotExist()
    }

    @Test fun todayErrorStateRetryAndWardrobeEntryFire() {
        var retries = 0
        val routes = mutableListOf<WenwenRoute>()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayRouteContent(
                    onNavigate = { routes += it },
                    onSelectTab = {},
                    shuffleState = ShuffleUiState.Error("读取失败"),
                    dateLine = "12月25日 星期五",
                    onRetry = { retries++ },
                )
            }
        }
        composeRule.onNodeWithText("洗牌没读出来").assertIsDisplayed()
        composeRule.onNodeWithText("重新读取").performClick()
        assertEquals(1, retries)
        composeRule.onNodeWithText("去衣橱看看").performClick()
        assertEquals(listOf(WenwenRoute.Wardrobe), routes)
    }

    @Test fun todayEmptyStateEntriesNavigateToImportAndWardrobe() {
        val routes = mutableListOf<WenwenRoute>()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayRouteContent(
                    onNavigate = { routes += it },
                    onSelectTab = {},
                    shuffleState = ShuffleUiState.Empty(availableCount = 0),
                    dateLine = "12月25日 星期五",
                )
            }
        }
        composeRule.onNodeWithText("衣服还不够凑一套").assertIsDisplayed()
        composeRule.onNodeWithText("去录入衣服").performClick()
        composeRule.onNodeWithText("去衣橱看看").performClick()
        assertEquals(listOf(WenwenRoute.Import, WenwenRoute.Wardrobe), routes)
    }

    @Test fun todayHeartTogglesStayAndNextIsNeutral() {
        val preferences = mutableListOf<Pair<String, Boolean>>()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayRouteContent(
                    onNavigate = {},
                    onSelectTab = {},
                    shuffleState = ShuffleUiState.Content(demoShuffleOutfits),
                    isDemo = true,
                    dateLine = "12月25日 星期五",
                    onPreference = { outfit: TodayOutfit, liked: Boolean ->
                        preferences += outfit.id to liked
                    },
                )
            }
        }
        // 爱心只切换喜欢并停留（Issue #601），不记喜好信号、不切卡
        composeRule
            .onNodeWithContentDescription("喜欢这套搭配")
            .performClick()
        composeRule.waitForIdle()
        composeRule
            .onNodeWithContentDescription("已喜欢，点按取消喜欢")
            .assertIsDisplayed()
        assertTrue(preferences.isEmpty())
        // 下一套只中性切卡，同样不记信号
        composeRule
            .onNodeWithContentDescription("下一套，只换一套看，不记喜欢或跳过")
            .performClick()
        composeRule.waitForIdle()
        assertTrue(preferences.isEmpty())
    }

    // ---- Artwork 输入契约 ----

    @Test fun garmentColorTiersMapToTokensAndFallbackIsStable() {
        val photo = WenwenTokens.IllustrationColors
        assertEquals(photo.white, garmentColor(1))
        assertEquals(photo.gray, garmentColor(2))
        assertEquals(photo.ink, garmentColor(3))
        assertEquals(photo.pink, garmentColor(4))
        // 越界分档统一回退驼色，不抛错、不随机
        assertEquals(photo.camel, garmentColor(0))
        assertEquals(photo.camel, garmentColor(5))
        assertEquals(photo.camel, garmentColor(-1))
        val tiers = (1..4).map { garmentColor(it) }.toSet()
        assertEquals(4, tiers.size)
    }

    @Test fun drawGarmentAcceptsEveryKind() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                GarmentKind.entries.forEach { kind ->
                    Canvas(
                        modifier = Modifier.size(48.dp).testTag("garment-${kind.name}"),
                    ) {
                        drawGarment(kind, Color.Red)
                    }
                }
            }
        }
        GarmentKind.entries.forEach { kind ->
            composeRule.onNodeWithTag("garment-${kind.name}").assertIsDisplayed()
        }
    }

    @Test fun darkThemeConsentRender() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                TryOnConsentScreenshotContent()
            }
        }
        composeRule.onNodeWithText("上传照片前先确认").assertIsDisplayed()
        composeRule.onNodeWithText("同意并发送").assertIsDisplayed()
    }
}
