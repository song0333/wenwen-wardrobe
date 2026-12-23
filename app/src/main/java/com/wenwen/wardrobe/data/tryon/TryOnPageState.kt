package com.wenwen.wardrobe.data.tryon

/**
 * 试穿页状态机口径（Issue #420 片 1）：页面只认这一份状态契约，
 * 不再自己拼配置、同意、人物照和队列记录。片 2 改版按 phase
 * 决定主按钮文案与状态行，片 1 先把判定与等待时长定死并测住。
 *
 * 口径要点：
 * - 未配置、配置过期、未同意、无人物照四态不建单、不发照片，
 *   主按钮分别去配置、更新配置、走同意全文、添加人物照。
 * - 同一套搭配已有活动请求（排队、生成中、结果取回中，或取消
 *   删除未确认、ack 未确认）时，状态以该单为准，再点只展示
 *   该单状态，不建新单。活动单优先于配置类门禁展示，因为
 *   已建单的轮询、取消、ack 不被配置过期阻断（Issue #402）。
 * - 失败给人话原因和「再试一次」，重试是新尝试号，失败记录保留。
 * - 结果就绪给「重新生成」，旧结果默认保留到新结果就绪再替换，
 *   hasPreviousResult 让页面在生成期间继续展示旧结果。
 * - 等待时长按入队时间算「已等待约 X 分钟」，不做假百分比。
 */
enum class TryOnPagePhase {
    /** 还没配置队列地址或令牌：主按钮去隐私与数据配置，不建单。 */
    NOT_CONFIGURED,

    /** 导入配置已过期：主按钮更新配置，不发照片。 */
    CONFIG_EXPIRED,

    /** 还没同意上传：走同意全文流程，不绕过。 */
    NOT_CONSENTED,

    /** 还没有人物照：主按钮添加人物照。 */
    NO_PERSON_PHOTO,

    /** 可以发单：主按钮开始试穿。 */
    READY,

    /** 已发送排队中（含还没发出去的本地待发送）：只展示状态。 */
    QUEUED,

    /** Marley 已领取生成中：只展示状态，可取消。 */
    GENERATING,

    /** 这次没生成成功或等太久过期：人话原因加再试一次。 */
    FAILED,

    /** 结果就绪（含正在取回）：重新生成，旧结果保留到新结果就绪。 */
    RESULT_READY,

    /** 已取消：可以重新发单，旧结果如有仍保留展示。 */
    CANCELLED,
}

data class TryOnPageState(
    val phase: TryOnPagePhase,
    /** 本套搭配当前要展示的那条远程记录，没有发过单时为空。 */
    val record: TryOnRemoteRecord? = null,
    /** 活动单已等待分钟数，按入队时间算；非活动态为空。 */
    val waitingMinutes: Long? = null,
    /** 失败时给朋友看的人话原因。 */
    val failureReason: String? = null,
    /** 本套已有旧试穿结果，重新生成期间默认保留展示。 */
    val hasPreviousResult: Boolean = false,
) {
    /**
     * 现在点主按钮会不会新建一单。活动单期间为假，只展示状态；
     * 取消删除或 ack 还没确认时 phase 已是终态口径，同样不许建新单，
     * 免得旧单照片还没删干净就和新单在队列里撞上。
     */
    val canSubmitNew: Boolean
        get() = phase in setOf(
            TryOnPagePhase.READY,
            TryOnPagePhase.FAILED,
            TryOnPagePhase.RESULT_READY,
            TryOnPagePhase.CANCELLED,
        ) && record?.let { !TryOnPageStates.isBlocking(it) } != false

    /** 「已等待约 X 分钟」，不到一分钟如实说不到一分钟，不编百分比。 */
    val waitingLabel: String?
        get() = waitingMinutes?.let { TryOnPageStates.waitingLabel(it) }

    /**
     * 状态区人话（Issue #438）：只说用户能懂的状态，不出现领取、
     * 请求编号、队列等后端词；远程状态 label 只留诊断与日志。
     */
    val statusLabel: String
        get() = when (phase) {
            TryOnPagePhase.NOT_CONFIGURED -> "还没配置好，配好就能生成试穿图"
            TryOnPagePhase.CONFIG_EXPIRED -> "配置已过期，照片不会发出去"
            TryOnPagePhase.NOT_CONSENTED -> "发送前先确认上传同意"
            TryOnPagePhase.NO_PERSON_PHOTO -> "先添加一张人物照"
            TryOnPagePhase.READY -> "可以生成这套的上身效果"
            TryOnPagePhase.QUEUED -> if (
                record?.state == TryOnRemoteState.LOCAL_PENDING
            ) {
                "还没发出去，联网后可以重试"
            } else {
                listOfNotNull("已发送，排队中", waitingLabel)
                    .joinToString(" · ")
            }
            TryOnPagePhase.GENERATING ->
                listOfNotNull("生成中", waitingLabel).joinToString(" · ")
            TryOnPagePhase.FAILED ->
                TryOnPageStates.humanFailureReason(failureReason)
            TryOnPagePhase.RESULT_READY ->
                if (record?.state == TryOnRemoteState.RESULT_READY) {
                    "试穿图好了，正在取回来"
                } else {
                    "试穿图好了"
                }
            TryOnPagePhase.CANCELLED -> if (record?.cancelUnconfirmed == true) {
                "已取消，照片删除确认中"
            } else {
                "已取消"
            }
        }
}

object TryOnPageStates {
    /**
     * 已等待分钟数：按入队时间算，向下取整，时钟回拨或入队时间
     * 缺失（旧记录）时不给负数。只在状态刷新时重算，不做假进度。
     */
    fun waitingMinutes(enqueuedAtMillis: Long, nowMillis: Long): Long {
        if (enqueuedAtMillis <= 0L || nowMillis <= enqueuedAtMillis) return 0L
        return (nowMillis - enqueuedAtMillis) / 60_000L
    }

    /** 已等待文案（Issue #438）：总时长不是预计剩余，不画百分比。 */
    fun waitingLabel(minutes: Long): String = when {
        minutes < 1L -> "已等待不到 1 分钟"
        minutes < 60L -> "已等待约 $minutes 分钟"
        minutes % 60L == 0L -> "已等待约 ${minutes / 60L} 小时"
        else -> "已等待约 ${minutes / 60L} 小时 ${minutes % 60L} 分钟"
    }

    /** 按受理时刻算已等待文案，时钟回拨钳零。 */
    fun elapsedLabel(startMillis: Long, nowMillis: Long): String =
        waitingLabel(waitingMinutes(startMillis, nowMillis))

    /**
     * 失败原因人话化（Issue #438）：服务端与控制器原文可能带请求
     * 编号、令牌、队列等后端词，上屏前先按类别映射；已经是人话的
     * 原文保留，命中禁词又分不清类别时换通用句，不原样上屏。
     */
    fun humanFailureReason(raw: String?): String {
        val text = raw?.trim().orEmpty()
        return when {
            text.isEmpty() -> "这次没生成成功，再试一次"
            "等太久" in text -> "等太久了，这次没生成，重新发一次"
            "没连上" in text || "联网" in text || "网络" in text ->
                "没连上网，照片还没发出去，联网后再试"
            "配置" in text || "令牌" in text ->
                "配置需要更新，照片没有发出去"
            "读不出来" in text || "读不出" in text ->
                "有张照片读不出来，换一张再试"
            BANNED_WORDS.any { it in text } -> "这次没生成成功，再试一次"
            else -> text
        }
    }

    /** 主界面禁词（Issue #438）：手动发送动作名与同意全文不在此列。 */
    val BANNED_WORDS: List<String> = listOf(
        "领取", "请求编号", "队列", "令牌", "Marley", "Worker",
        "result_ready", "claimed", "AI 生成示意", "排队服务",
    )

    /** 活动单判定：非终态，或取消删除、ack 还没确认，都不许再建新单。 */
    fun isBlocking(record: TryOnRemoteRecord): Boolean =
        record.state.isActive || record.ackPending || record.cancelUnconfirmed

    /**
     * 纯判定：输入配置新鲜度、同意、人物照、本套最新一条远程记录
     * （活动单优先，其次最近终态，由调用方选好）和旧结果有无。
     */
    fun derive(
        freshness: TryOnConfigImport.ConfigFreshness,
        isConsented: Boolean,
        hasPersonPhoto: Boolean,
        latestRecord: TryOnRemoteRecord?,
        hasPreviousResult: Boolean,
        nowMillis: Long,
    ): TryOnPageState {
        if (latestRecord != null && isBlocking(latestRecord)) {
            val phase = when (latestRecord.state) {
                TryOnRemoteState.CLAIMED -> TryOnPagePhase.GENERATING
                TryOnRemoteState.RESULT_READY -> TryOnPagePhase.RESULT_READY
                // ack 未确认的已完成单仍按结果就绪展示，不许重复建单。
                TryOnRemoteState.DONE -> TryOnPagePhase.RESULT_READY
                // 取消删除未确认仍按已取消展示，不复活成生成中。
                TryOnRemoteState.CANCELLED -> TryOnPagePhase.CANCELLED
                else -> TryOnPagePhase.QUEUED
            }
            return TryOnPageState(
                phase = phase,
                record = latestRecord,
                waitingMinutes = waitingMinutes(
                    latestRecord.enqueuedAtMillis
                        .takeIf { it > 0L } ?: latestRecord.updatedAtMillis,
                    nowMillis,
                ),
                hasPreviousResult = hasPreviousResult,
            )
        }
        val gate = when {
            freshness == TryOnConfigImport.ConfigFreshness.NOT_CONFIGURED ->
                TryOnPagePhase.NOT_CONFIGURED
            freshness == TryOnConfigImport.ConfigFreshness.EXPIRED ->
                TryOnPagePhase.CONFIG_EXPIRED
            !isConsented -> TryOnPagePhase.NOT_CONSENTED
            !hasPersonPhoto -> TryOnPagePhase.NO_PERSON_PHOTO
            else -> null
        }
        if (gate != null) {
            return TryOnPageState(
                phase = gate,
                record = latestRecord,
                failureReason = latestRecord?.failureReason,
                hasPreviousResult = hasPreviousResult,
            )
        }
        return when (latestRecord?.state) {
            TryOnRemoteState.FAILED, TryOnRemoteState.EXPIRED ->
                TryOnPageState(
                    phase = TryOnPagePhase.FAILED,
                    record = latestRecord,
                    failureReason = latestRecord.failureReason
                        ?: latestRecord.state.label,
                    hasPreviousResult = hasPreviousResult,
                )
            TryOnRemoteState.DONE -> TryOnPageState(
                phase = TryOnPagePhase.RESULT_READY,
                record = latestRecord,
                hasPreviousResult = true,
            )
            TryOnRemoteState.CANCELLED -> TryOnPageState(
                phase = TryOnPagePhase.CANCELLED,
                record = latestRecord,
                hasPreviousResult = hasPreviousResult,
            )
            else -> TryOnPageState(
                phase = if (hasPreviousResult) {
                    TryOnPagePhase.RESULT_READY
                } else {
                    TryOnPagePhase.READY
                },
                record = latestRecord,
                hasPreviousResult = hasPreviousResult,
            )
        }
    }
}
