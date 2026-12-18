package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.weekplan.DayPlan
import com.wenwen.wardrobe.ui.weekplan.DayPlanState
import com.wenwen.wardrobe.ui.weekplan.WeekPlanController
import com.wenwen.wardrobe.ui.weekplan.WeekPlanScreen
import com.wenwen.wardrobe.ui.weekplan.WeekPlanUiState
import com.wenwen.wardrobe.ui.weekplan.demoAiCandidates
import com.wenwen.wardrobe.ui.weekplan.demoWeekPlanState
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 07 周计划页：日期条、计划卡、今天确认、AI 排满，361x800 同截图定义。演示数据显式注入。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class WeekPlanScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun designContentAndTodayConfirm() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WeekPlanScreen(
                    onBack = {}, onNavigate = {}, onOpenInvalidOutfit = {},
                    initialState = demoWeekPlanState, aiCandidates = demoAiCandidates,
                )
            }
        }
        composeRule.onNodeWithText("本周计划").assertIsDisplayed()
        composeRule.onNodeWithText("12月15日 - 12月21日").assertIsDisplayed()
        composeRule.onNodeWithText("周三 · 今天").assertIsDisplayed()
        composeRule.onNodeWithText("就穿这套").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("周五，未安排，点这里排一套").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("周三，今天，羊绒大衣 + 针织打底，就穿这套")
            .performClick()
        composeRule.onNodeWithText("已记为已穿").assertIsDisplayed()
    }

    @Test fun aiFillWeekFillsUnplanned() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                WeekPlanScreen(
                    onBack = {}, onNavigate = {}, onOpenInvalidOutfit = {},
                    initialState = demoWeekPlanState, aiCandidates = demoAiCandidates,
                )
            }
        }
        composeRule.onNodeWithText("AI 排满本周").performClick()
        composeRule.onNodeWithText("已排满 3 天，只用可穿单品").assertIsDisplayed()
    }

    @Test fun futureUnplannedGoesToMatch() {
        var navigated: WenwenRoute? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WeekPlanScreen(
                    onBack = {}, onNavigate = { navigated = it },
                    onOpenInvalidOutfit = {},
                    initialState = demoWeekPlanState, aiCandidates = demoAiCandidates,
                )
            }
        }
        composeRule.onNodeWithContentDescription("周五，未安排，点这里排一套").performClick()
        assertEquals(WenwenRoute.Match, navigated)
    }

    @Test fun weekendTodayConfirmsInsteadOfTryOn() {
        var navigated: WenwenRoute? = null
        val saturday = LocalDate.of(2025, 12, 20)
        val state = WeekPlanUiState.Content(
            today = saturday,
            days = WeekPlanController.weekDates(saturday).map { date ->
                if (date == saturday) {
                    DayPlan(date, "针织开衫 + 乐福鞋", DayPlanState.TODAY)
                } else {
                    DayPlan(date, null, DayPlanState.UNPLANNED)
                }
            },
        )
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WeekPlanScreen(onBack = {}, onNavigate = { navigated = it }, onOpenInvalidOutfit = {}, initialState = state)
            }
        }
        composeRule.onNodeWithContentDescription("周六，今天，针织开衫 + 乐福鞋，就穿这套")
            .performScrollTo().performClick()
        composeRule.onNodeWithText("已记为已穿").assertIsDisplayed()
        assertNull(navigated)
    }

    @Test fun aiFillZeroDoesNotClaimWeekFull() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WeekPlanScreen(onBack = {}, onNavigate = {}, onOpenInvalidOutfit = {}, initialState = demoWeekPlanState, aiCandidates = emptyList())
            }
        }
        composeRule.onNodeWithText("AI 排满本周").performClick()
        composeRule.onNodeWithText("没有可穿搭配可排").assertIsDisplayed()
    }

    @Test fun productionDefaultIsRealWeekEmpty() {
        val today = LocalDate.now()
        val week = WeekPlanController.weekDates(today)
        val range = "${week.first().monthValue}月${week.first().dayOfMonth}日 - " +
            "${week.last().monthValue}月${week.last().dayOfMonth}日"
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { WeekPlanScreen(onBack = {}, onNavigate = {}, onOpenInvalidOutfit = {}) }
        }
        composeRule.onNodeWithText(range).assertIsDisplayed()
        composeRule.onNodeWithText("这一周还没安排，排好后每天早上直接确认。").assertIsDisplayed()
    }

    @Test fun invalidDayCardOpensInvalidEvenWhenPast() {
        var opened: String? = null
        val today = LocalDate.of(2025, 12, 17)
        val monday = LocalDate.of(2025, 12, 15)
        val state = WeekPlanUiState.Content(
            today = today,
            days = WeekPlanController.weekDates(today).map { date ->
                if (date == monday) {
                    DayPlan(
                        date, "驼色大衣 + 白衬衫", DayPlanState.WORN,
                        outfitId = "outfit-coat-commute", outfitInvalid = true,
                    )
                } else {
                    DayPlan(date, null, DayPlanState.UNPLANNED)
                }
            },
        )
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WeekPlanScreen(
                    onBack = {}, onNavigate = {},
                    onOpenInvalidOutfit = { opened = it },
                    initialState = state,
                )
            }
        }
        composeRule.onNodeWithText("需要调整").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("周一，驼色大衣 + 白衬衫，需要调整，点按处理")
            .performClick()
        assertEquals("outfit-coat-commute", opened)
    }
}
