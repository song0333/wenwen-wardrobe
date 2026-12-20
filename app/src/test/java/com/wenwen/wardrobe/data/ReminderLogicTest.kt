package com.wenwen.wardrobe.data

import com.wenwen.wardrobe.data.settings.NotificationOpenRoute
import com.wenwen.wardrobe.data.settings.ReminderContent
import com.wenwen.wardrobe.data.settings.ReminderLogic
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 提醒调度纯逻辑：下次触发、每天一条、备份每月一条。 */
class ReminderLogicTest {
    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    @Test
    fun nextTriggerTodayWhenTimeNotPassed() {
        val now = ZonedDateTime.of(2026, 12, 18, 6, 0, 0, 0, zone)
            .toInstant().toEpochMilli()
        val next = ReminderLogic.nextTriggerMillis(now, 7, 30, zone)
        val expected = ZonedDateTime.of(2026, 12, 18, 7, 30, 0, 0, zone)
            .toInstant().toEpochMilli()
        assertEquals(expected, next)
    }

    @Test
    fun nextTriggerTomorrowWhenTimePassed() {
        val now = ZonedDateTime.of(2026, 12, 18, 8, 0, 0, 0, zone)
            .toInstant().toEpochMilli()
        val next = ReminderLogic.nextTriggerMillis(now, 7, 30, zone)
        val expected = ZonedDateTime.of(2026, 12, 19, 7, 30, 0, 0, zone)
            .toInstant().toEpochMilli()
        assertEquals(expected, next)
    }

    @Test
    fun dailyGateBlocksSecondNotificationSameDay() {
        val today = LocalDate.of(2026, 12, 18)
        assertTrue(ReminderLogic.canSendToday(null, today))
        assertTrue(ReminderLogic.canSendToday("2026-12-17", today))
        assertFalse(ReminderLogic.canSendToday("2026-12-18", today))
    }

    @Test
    fun backupOverdueWinsOncePerMonth() {
        val today = LocalDate.of(2026, 12, 18)
        assertEquals(
            ReminderContent.BACKUP_OVERDUE,
            ReminderLogic.chooseDailyContent(
                dailyReminder = true,
                notifyBackup = true,
                backupOverdue = true,
                lastBackupNotifyMonth = "2026-11",
                today = today,
            ),
        )
        assertEquals(
            ReminderContent.DAILY_OUTFIT,
            ReminderLogic.chooseDailyContent(
                dailyReminder = true,
                notifyBackup = true,
                backupOverdue = true,
                lastBackupNotifyMonth = "2026-12",
                today = today,
            ),
        )
        assertEquals(
            ReminderContent.NONE,
            ReminderLogic.chooseDailyContent(
                dailyReminder = false,
                notifyBackup = false,
                backupOverdue = true,
                lastBackupNotifyMonth = null,
                today = today,
            ),
        )
    }

    @Test
    fun backupPushOverdueNeedsLastBackupOverThirtyDays() {
        val now = 100L * 24 * 60 * 60 * 1000
        assertFalse(ReminderLogic.backupOverdueForPush(null, now))
        assertFalse(
            ReminderLogic.backupOverdueForPush(now - 29L * 24 * 60 * 60 * 1000, now),
        )
        assertTrue(
            ReminderLogic.backupOverdueForPush(now - 31L * 24 * 60 * 60 * 1000, now),
        )
    }

    @Test
    fun updateNotificationRouteParsesOnlyKnownRoute() {
        // Issue #238：更新通知直达更新页；日报/备份无路由、未知值不跳转。
        assertEquals("update", NotificationOpenRoute.parse(NotificationOpenRoute.UPDATE))
        assertEquals(null, NotificationOpenRoute.parse(null))
        assertEquals(null, NotificationOpenRoute.parse(""))
        assertEquals(null, NotificationOpenRoute.parse("today"))
    }
}
