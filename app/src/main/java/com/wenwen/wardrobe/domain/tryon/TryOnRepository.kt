package com.wenwen.wardrobe.domain.tryon

/**
 * 自动试穿生成接口（Issue #170）。
 *
 * 生产目前没有自动生成服务，手动队列才是真实生成路径：发给 Marley
 * 建排队请求，导入结果图校验后才完成。本接口只留形状，重试必须
 * 重新调用它，不许延迟后假成功。
 */
data class TryOnGenerationRequest(
    val outfitId: String,
    val itemIds: List<String>,
    val personPhotoHash: String? = null,
    /** 空槽不穿部位（Issue #684）：不送照片也要明示不要补上。 */
    val omittedSlotLabels: List<String> = emptyList(),
) {
    /** 旧通道最终生成指令：不穿说明与半自动/手动同口径。 */
    val generationInstruction: String
        get() = if (omittedSlotLabels.isEmpty()) {
            ""
        } else {
            "不穿" + omittedSlotLabels.joinToString("、") +
                "，不要生成这些部位，也不要用其他衣服补上。"
        }
}

enum class TryOnFailureReason {
    UNAVAILABLE,
    TIMEOUT,
    NETWORK,
    INVALID_INPUT,
    UNKNOWN,
}

sealed interface TryOnGenerationResult {
    data class Success(val photoHash: String) : TryOnGenerationResult

    data class Failure(
        val reason: TryOnFailureReason,
        val message: String,
    ) : TryOnGenerationResult
}

interface TryOnRepository {
    /**
     * 生成实现必须把 request.generationInstruction 拼入
     * 最终提示词（Issue #684）：空槽不送照片不等于不穿，
     * 不拼指令生成端会自行补衣。生产实现目前未接通
     * （UnavailableTryOnRepository 诚实失败，无传输层），
     * 接通时此契约即消费端验收口径。
     */
    suspend fun generate(request: TryOnGenerationRequest): TryOnGenerationResult
}

/** 自动生成未接通时的生产实现：立即诚实失败，不等待、不冒充成功。 */
object UnavailableTryOnRepository : TryOnRepository {
    override suspend fun generate(
        request: TryOnGenerationRequest,
    ): TryOnGenerationResult = TryOnGenerationResult.Failure(
        reason = TryOnFailureReason.UNAVAILABLE,
        message = "这次没生成成功，先看本套单品。可以用开始试穿发到队列，或手动发给 Marley 生成。",
    )
}
