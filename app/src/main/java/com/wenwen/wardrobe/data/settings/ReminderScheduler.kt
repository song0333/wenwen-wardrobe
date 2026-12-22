package com.wenwen.wardrobe.data.settings

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.wenwen.wardrobe.MainActivity
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.data.backup.BackupService
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 23 提醒 / 28 通知的真实调度（Issue #88）。
 *
 * 口径：全部推送合计每天最多一条，三类共用同一日期闸门；
 * 每日搭配与备份提醒由同一个每日闹钟触发（备份提醒每月最多一条，
 * 优先于当天的每日搭配）；更新可用在检查到新版时尝试发送，
 * 当天已发过任何一条就只在应用内显示。
 * 闹钟用不精确的 setAndAllowWhileIdle，不申请精确闹钟权限；
 * 触发后重排下一次，开机后按偏好重排。
 */

enum class ReminderContent { DAILY_OUTFIT, BACKUP_OVERDUE, NONE }

/**
 * 通知点击直达（Issue #238、#446）：更新通知直达应用更新页，
 * 试穿完成通知带请求与搭配标识直达试穿上身页；日报与备份通知
 * 不带路由，仍只打开 App。未知值一律不跳转，不造假落点。
 */
object NotificationOpenRoute {
    const val EXTRA_OPEN_ROUTE = "open-route"
    const val EXTRA_REQUEST_ID = "open-route-request-id"
    const val EXTRA_TRYON_RECORD_ID = "open-route-tryon-record-id"
    const val EXTRA_TRYON_OUTFIT_ID = "open-route-tryon-outfit-id"
    const val UPDATE = "update"
    const val TRYON = "tryon"

    fun parse(value: String?): String? =
        value?.takeIf { it == UPDATE || it == TRYON }
}

/**
 * 一次通知直达请求：序号防重放，路由定落点，试穿完成通知另带
 * 请求与搭配标识供宿主解析上身页（Issue #446）。
 */
data class ExternalOpenRouteRequest(
    val requestId: Long,
    val route: String,
    val tryOnRecordId: String? = null,
    val tryOnOutfitId: String? = null,
)

object ReminderLogic {
    /** 下一次触发时刻：今天的时间还没到就今天，过了就明天。 */
    fun nextTriggerMillis(
        nowMillis: Long,
        hour: Int,
        minute: Int,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val now = LocalDateTime.ofInstant(
            java.time.Instant.ofEpochMilli(nowMillis), zone,
        )
        val todayAt = LocalDateTime.of(now.toLocalDate(), LocalTime.of(hour, minute))
        val next = if (todayAt.isAfter(now)) todayAt else todayAt.plusDays(1)
        return next.atZone(zone).toInstant().toEpochMilli()
    }

    /** 每天最多一条：今天已发过任何一类就不再发。 */
    fun canSendToday(lastSentDate: String?, today: LocalDate): Boolean =
        lastSentDate != today.toString()

    /**
     * 每日闹钟触发时发什么。备份超期且备份推送开且本月没发过，
     * 发备份提醒（每月最多一条）；否则每日搭配开就发每日搭配。
     */
    fun chooseDailyContent(
        dailyReminder: Boolean,
        notifyBackup: Boolean,
        backupOverdue: Boolean,
        lastBackupNotifyMonth: String?,
        today: LocalDate,
    ): ReminderContent {
        val month = today.format(DateTimeFormatter.ofPattern("yyyy-MM"))
        return when {
            notifyBackup && backupOverdue && lastBackupNotifyMonth != month ->
                ReminderContent.BACKUP_OVERDUE
            dailyReminder -> ReminderContent.DAILY_OUTFIT
            else -> ReminderContent.NONE
        }
    }

    /** 距上次备份超过 30 天算超期；从没备份过走站内提示，不推送催。 */
    fun backupOverdueForPush(lastBackupAtMillis: Long?, nowMillis: Long): Boolean =
        lastBackupAtMillis != null &&
            nowMillis - lastBackupAtMillis > 30L * 24 * 60 * 60 * 1000
}

object ReminderScheduler {
    private const val CHANNEL_ID = "wenwen-reminders"
    private const val REQUEST_CODE = 2301
    // 更新通知独立 requestCode 与 data：PendingIntent 身份不含 extras，
    // 只靠 extra 区分会被日报/备份通知覆盖点击意图（Issue #238）。
    private const val UPDATE_REQUEST_CODE = 2302
    private const val NOTIFICATION_ID = 2301
    const val ACTION_REMINDER = "com.wenwen.wardrobe.action.DAILY_REMINDER"

    private const val GATE_PREFS = "notification-gate"
    private const val KEY_LAST_SENT_DATE = "last-sent-date"
    private const val KEY_LAST_BACKUP_MONTH = "last-backup-notify-month"

    fun hasPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    /** 按当前偏好重排或取消每日闹钟。开关/时间变更、开机后调用。 */
    fun reschedule(context: Context) {
        val prefs = context.getSharedPreferences(
            BackupService.SETTINGS_PREFS, Context.MODE_PRIVATE,
        )
        val daily = prefs.getBoolean(BackupService.KEY_REMINDER, true)
        val notifyBackup = prefs.getBoolean(BackupService.KEY_NOTIFY_BACKUP, false)
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = reminderPendingIntent(context)
        if (!daily && !notifyBackup) {
            alarmManager.cancel(pendingIntent)
            return
        }
        val hour = prefs.getInt(BackupService.KEY_REMINDER_HOUR, 7)
        val minute = prefs.getInt(BackupService.KEY_REMINDER_MINUTE, 30)
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            ReminderLogic.nextTriggerMillis(System.currentTimeMillis(), hour, minute),
            pendingIntent,
        )
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        alarmManager.cancel(reminderPendingIntent(context))
    }

    /** 检查到新版时尝试发一条；开关关、无权限、当天已发过都不发。 */
    fun notifyUpdateAvailable(context: Context, versionName: String): Boolean {
        val prefs = context.getSharedPreferences(
            BackupService.SETTINGS_PREFS, Context.MODE_PRIVATE,
        )
        if (!prefs.getBoolean(BackupService.KEY_NOTIFY_UPDATE, true)) return false
        return postIfGateOpen(
            context,
            title = "文文衣橱有新版",
            text = "$versionName 可以更新了，点开去更新。",
            openRoute = NotificationOpenRoute.UPDATE,
        )
    }

    internal fun onDailyAlarm(context: Context) {
        val prefs = context.getSharedPreferences(
            BackupService.SETTINGS_PREFS, Context.MODE_PRIVATE,
        )
        val meta = context.getSharedPreferences(
            BackupService.META_PREFS, Context.MODE_PRIVATE,
        )
        val gate = context.getSharedPreferences(GATE_PREFS, Context.MODE_PRIVATE)
        val today = LocalDate.now()
        val content = ReminderLogic.chooseDailyContent(
            dailyReminder = prefs.getBoolean(BackupService.KEY_REMINDER, true),
            notifyBackup = prefs.getBoolean(BackupService.KEY_NOTIFY_BACKUP, false),
            backupOverdue = ReminderLogic.backupOverdueForPush(
                meta.getLong(BackupService.KEY_LAST_BACKUP_AT, 0L).takeIf { it > 0L },
                System.currentTimeMillis(),
            ),
            lastBackupNotifyMonth = gate.getString(KEY_LAST_BACKUP_MONTH, null),
            today = today,
        )
        when (content) {
            ReminderContent.DAILY_OUTFIT -> postIfGateOpen(
                context,
                title = "今日搭配",
                text = "打开文文衣橱，看看今天穿什么。",
            )
            ReminderContent.BACKUP_OVERDUE -> {
                val sent = postIfGateOpen(
                    context,
                    title = "备份一下衣橱",
                    text = "距上次备份超过一个月了，备份一下，换手机不丢。",
                )
                if (sent) {
                    gate.edit()
                        .putString(
                            KEY_LAST_BACKUP_MONTH,
                            today.format(DateTimeFormatter.ofPattern("yyyy-MM")),
                        )
                        .apply()
                }
            }
            ReminderContent.NONE -> Unit
        }
        reschedule(context)
    }

    private val gateLock = Any()

    /** 闸门内发送并记账；无权限或当天已发返回 false 不记账。锁内读-判-写防并发双发。 */
    internal fun postIfGateOpen(
        context: Context,
        title: String,
        text: String,
        openRoute: String? = null,
    ): Boolean =
        synchronized(gateLock) { postIfGateOpenLocked(context, title, text, openRoute) }

    private fun postIfGateOpenLocked(
        context: Context,
        title: String,
        text: String,
        openRoute: String?,
    ): Boolean {
        if (!hasPermission(context)) return false
        val gate = context.getSharedPreferences(GATE_PREFS, Context.MODE_PRIVATE)
        val today = LocalDate.now()
        if (!ReminderLogic.canSendToday(gate.getString(KEY_LAST_SENT_DATE, null), today)) {
            return false
        }
        val manager = context.getSystemService(NotificationManager::class.java)
            ?: return false
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID, "搭配与备份提醒", NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = "每天最多一条" },
        )
        val route = NotificationOpenRoute.parse(openRoute)
        val openApp = PendingIntent.getActivity(
            context,
            if (route != null) UPDATE_REQUEST_CODE else REQUEST_CODE,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .apply {
                    if (route != null) {
                        data = Uri.parse("wenwen://open/$route")
                        putExtra(NotificationOpenRoute.EXTRA_OPEN_ROUTE, route)
                        // 请求标识在发通知时定死：Activity 重建重读同一
                        // Intent 标识不变，宿主已消费不重放。
                        putExtra(
                            NotificationOpenRoute.EXTRA_REQUEST_ID,
                            System.currentTimeMillis(),
                        )
                    }
                },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_today)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
        gate.edit().putString(KEY_LAST_SENT_DATE, today.toString()).apply()
        return true
    }

    /** 清空全部数据时清发送闸门记账。 */
    fun clearGate(context: Context) {
        context.getSharedPreferences(GATE_PREFS, Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    private fun reminderPendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_REMINDER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> ReminderScheduler.reschedule(context)
            ReminderScheduler.ACTION_REMINDER -> ReminderScheduler.onDailyAlarm(context)
        }
    }
}
