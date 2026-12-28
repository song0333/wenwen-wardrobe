package com.wenwen.wardrobe.data.tryon

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.wenwen.wardrobe.MainActivity
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.data.settings.NotificationOpenRoute
import java.util.concurrent.atomic.AtomicLong

/**
 * 试穿完成本地通知 v1（Issue #446，专题 #435）。
 *
 * 口径：App 进程存活期间，离开试穿页后宿主 watcher 约 5 秒一查、
 * 单次监听窗口 10 分钟；完成且结果已落本机才发本地通知，点击深链
 * 试穿上身页。进程被系统冻结或杀掉不保证送达，回 App 靠未读红点
 * 与就绪横幅兜底，文案不假装必达。FCM 推送是 v2，只登记不实现，
 * 不绑卡、不新建付费服务。
 *
 * 完成通知是用户主动发起生成的结果回执，不受每日提醒「每天最多
 * 一条」闸门限制（同日多单各弹各的，靠 recordId 去重）；提醒类
 * 通知的每日闸门不变。通知不含照片与单品名，锁屏只说试穿图好了。
 */
object TryOnCompletionLogic {
    /** 离开试穿页后的完成发现间隔，约 5 秒（Issue #446）。 */
    const val POLL_INTERVAL_MILLIS: Long = 5_000L

    /** 单次监听窗口上限 10 分钟，超时停查不耗电空转。 */
    const val WATCH_WINDOW_MILLIS: Long = 10L * 60L * 1000L

    /** 连续查失败的退避上限，窗口内不无限拉长。 */
    const val MAX_FAILURE_DELAY_MILLIS: Long = 60_000L

    const val TITLE: String = "试穿图好了"
    const val TEXT: String = "点开看上身效果"

    /**
     * 就绪横幅的新鲜窗口（Issue #628）：首次发现完成超过
     * 72 小时的旧未查看单不再弹横幅，只留入口红点。
     */
    const val BANNER_MAX_AGE_MILLIS: Long = 72L * 60L * 60L * 1000L

    /**
     * 回 App 就绪横幅候选（Issue #628）：已完成、未查看、
     * 横幅从未展示过（落盘去重，重启不复弹）、首次发现
     * 在 72 小时内、结果图已在本机。发现时间未知（旧格式
     * 残留，记 0）不弹只留红点；发现时间在未来按时钟
     * 回拨处理为刚发现，不因回拨吞掉新完成提示。
     */
    fun readyBannerCandidate(
        records: List<TryOnRemoteRecord>,
        unseenAtMillis: Map<String, Long>,
        bannerShownIds: Set<String>,
        nowMillis: Long,
        hasLocalResult: (String) -> Boolean,
    ): TryOnRemoteRecord? = records.firstOrNull { record ->
        val discoveredAt = unseenAtMillis[record.id] ?: return@firstOrNull false
        record.state == TryOnRemoteState.DONE &&
            record.id !in bannerShownIds &&
            discoveredAt > 0L &&
            nowMillis - discoveredAt <= BANNER_MAX_AGE_MILLIS &&
            hasLocalResult(record.id)
    }

    /**
     * 在心动搭配/搭配详情打开上身图时可清的未查看标记
     * （Issue #628）：身份绑定与试穿页一致且更严——记录须
     * 已完成、仍未查看、属于打开的这套搭配，且记录的
     * 结果哈希与实际打开的封面哈希一致（封面回退到单品图
     * 或挂的是旧结果时不清新单）。调用方还须确认打开的
     * 哈希确是该搭配的 tryOnPhotoHash 且文件在本机。
     */
    fun unseenIdsToClearOnView(
        records: List<TryOnRemoteRecord>,
        unseenIds: Set<String>,
        outfitId: String,
        viewedPhotoHash: String?,
        outfitIdForRecord: (TryOnRemoteRecord) -> String?,
    ): List<String> {
        if (outfitId.isBlank() || viewedPhotoHash.isNullOrBlank()) {
            return emptyList()
        }
        return records.filter { record ->
            record.state == TryOnRemoteState.DONE &&
                record.id in unseenIds &&
                record.resultSha256 == viewedPhotoHash &&
                outfitIdForRecord(record) == outfitId
        }.map { it.id }
    }

    /**
     * 本轮新完成、值得弹通知的记录：状态 DONE、未读标记是本轮
     * 新出现的（页内完成或回 App 前已完成的旧未读不补弹，靠红点
     * 与横幅兜底）、从未弹过、结果图已在本机可打开。取消、失败、
     * 过期不是 DONE，天然不弹；结果未落库不弹。
     */
    fun newlyCompleted(
        unseenBefore: Set<String>,
        records: List<TryOnRemoteRecord>,
        unseenAfter: Set<String>,
        notifiedIds: Set<String>,
        hasLocalResult: (String) -> Boolean,
    ): List<TryOnRemoteRecord> = records.filter { record ->
        record.state == TryOnRemoteState.DONE &&
            record.id in unseenAfter &&
            record.id !in unseenBefore &&
            record.id !in notifiedIds &&
            hasLocalResult(record.id)
    }

    /**
     * 通知权限索取时机：首次点生成、尚未授予、从未问过才问一次；
     * 问过（无论同意拒绝）永不自动再弹，拒绝退页内状态加入口红点。
     * 与设置页提醒权限问询分开记账，互不冒充。
     */
    fun shouldAskPermission(granted: Boolean, askedBefore: Boolean): Boolean =
        !granted && !askedBefore

    /** 监听窗口是否已到期：到期停查，红点兜底。 */
    fun watchExpired(startedAtMillis: Long, nowMillis: Long): Boolean =
        nowMillis - startedAtMillis >= WATCH_WINDOW_MILLIS

    /**
     * 下一轮等待：成功或状态变化回 5 秒；连续失败翻倍封顶 60 秒；
     * 服务端限流下限（Retry-After）优先，不查得比它更密。
     */
    fun nextDelayMillis(failureStreak: Int, rateLimitFloorMillis: Long): Long {
        var delay = POLL_INTERVAL_MILLIS
        repeat(failureStreak.coerceIn(0, 10)) {
            delay = (delay * 2).coerceAtMost(MAX_FAILURE_DELAY_MILLIS)
        }
        return maxOf(delay, rateLimitFloorMillis)
    }

    /**
     * 通知身份靠 tag=recordId 区分多单（同 id 不同 tag 互不覆盖），
     * 不靠哈希截断，任意两条记录都不会撞。id 固定，重复发送同一
     * 记录只更新自己那条。
     */
    const val NOTIFICATION_ID: Int = 446_001

    /** PendingIntent 身份靠 data URI 按记录区分，请求码只作辅助。 */
    fun requestCode(recordId: String): Int = recordId.hashCode()

    /**
     * 深链请求序号：同毫秒多条通知也严格递增，不被宿主已消费
     * 序号误判丢弃；进程重启后以当前时间为种子，只增不减。
     */
    private val requestSeq = AtomicLong(0L)

    fun nextRequestId(nowMillis: Long): Long =
        requestSeq.updateAndGet { previous -> maxOf(previous + 1, nowMillis) }

    /**
     * 深链落点判定：已保存搭配还在就用它；搭配已删除回搭配页
     * 靠红点，不拿手动队列记录重拼已删搭配；从未保存过的今日套
     * 才允许按请求单品组装。
     */
    fun shouldReconstructOutfit(
        savedOutfitExists: Boolean,
        deletedOutfitExists: Boolean,
    ): Boolean = !savedOutfitExists && !deletedOutfitExists
}

/**
 * 完成通知埋点接口（Issue #446 预留、#445 接线）：无参入口保留
 * 兼容，无任务关联的通知不进任务级点击率分母；任务级入口只在
 * 通知确实带记录 id 时调用，shown 口径为本地通知已发出
 * （notify 成功返回，非 OS 展示确认），见 docs/TRYON-TELEMETRY.md。
 */
interface TryOnNotificationAnalytics {
    fun onShown()
    fun onClicked()
    fun onShown(recordId: String, attempt: Int) = onShown()
    fun onClicked(recordId: String, attempt: Int) = onClicked()

    companion object {
        val NONE: TryOnNotificationAnalytics = object : TryOnNotificationAnalytics {
            override fun onShown() = Unit
            override fun onClicked() = Unit
        }
    }
}

object TryOnCompletionNotifier {
    private const val CHANNEL_ID = "tryon-completion"

    fun hasPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * 发一条完成通知。无权限返回 false 不记账（红点与横幅兜底）；
     * 文案固定不带照片、单品名与搭配名，锁屏公开版只说试穿图好了。
     */
    fun post(context: Context, recordId: String, outfitId: String?): Boolean {
        if (!hasPermission(context)) return false
        val manager = context.getSystemService(NotificationManager::class.java)
            ?: return false
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID, "试穿完成", NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = "试穿图生成好后提醒你看上身效果" },
        )
        val openTryOn = PendingIntent.getActivity(
            context,
            TryOnCompletionLogic.requestCode(recordId),
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .apply {
                    // PendingIntent 身份不含 extras，data 按记录区分，
                    // 多单通知的点击意图互不覆盖。
                    data = Uri.parse("wenwen://open/tryon/$recordId")
                    putExtra(NotificationOpenRoute.EXTRA_OPEN_ROUTE, NotificationOpenRoute.TRYON)
                    putExtra(NotificationOpenRoute.EXTRA_TRYON_RECORD_ID, recordId)
                    putExtra(NotificationOpenRoute.EXTRA_TRYON_OUTFIT_ID, outfitId)
                    // 请求标识发通知时定死：Activity 重建重读同一
                    // Intent 不重放，新通知不被已消费序号丢弃。
                    putExtra(
                        NotificationOpenRoute.EXTRA_REQUEST_ID,
                        TryOnCompletionLogic.nextRequestId(
                            System.currentTimeMillis(),
                        ),
                    )
                },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val publicVersion = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_dress)
            .setContentTitle(TryOnCompletionLogic.TITLE)
            .build()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_dress)
            .setContentTitle(TryOnCompletionLogic.TITLE)
            .setContentText(TryOnCompletionLogic.TEXT)
            .setContentIntent(openTryOn)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setCategory(Notification.CATEGORY_STATUS)
            .build()
        manager.notify(
            recordId,
            TryOnCompletionLogic.NOTIFICATION_ID,
            notification,
        )
        return true
    }
}
