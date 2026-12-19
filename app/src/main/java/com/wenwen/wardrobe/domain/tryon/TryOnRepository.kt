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
)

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
    suspend fun generate(request: TryOnGenerationRequest): TryOnGenerationResult
}

/** 自动生成未接通时的生产实现：立即诚实失败，不等待、不冒充成功。 */
object UnavailableTryOnRepository : TryOnRepository {
    override suspend fun generate(
        request: TryOnGenerationRequest,
    ): TryOnGenerationResult = TryOnGenerationResult.Failure(
        reason = TryOnFailureReason.UNAVAILABLE,
        message = "自动试穿还没接好，先看分解图。可以用更多菜单发给 Marley 生成，导入结果后再看上身效果。",
    )
}
