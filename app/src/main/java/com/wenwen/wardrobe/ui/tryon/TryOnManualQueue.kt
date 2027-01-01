package com.wenwen.wardrobe.ui.tryon

import java.security.SecureRandom

/**
* 试穿手动队列纯逻辑（Issue #134）。
*
* 生成走 Marley 生图，不接百炼和任何生图 API。App 只做三件事：
* 建带 id 的请求记录并分享换装指令、导入结果图按 id 对号、记录频率。
* Marley 不在线时请求停在 pending 排队中，文案如实，不假装生成中。
* 规范见 docs/TRYON-MANUAL-QUEUE.md。
*/
enum class TryOnRequestStatus(val wireName: String, val label: String) {
PENDING("pending", "排队中"),
DONE("done", "已完成"),
FAILED("failed", "失败"),
;

companion object {
fun fromWireName(name: String): TryOnRequestStatus? =
entries.firstOrNull { it.wireName == name}
}
}

/** 一条试穿请求记录。照片文件单独放，记录只引用结果图相对路径。 */
data class TryOnRequest(
val id: String,
val createdAtMillis: Long,
/** 搭配标识，导入结果靠它挂回对应搭配。 */
val outfitId: String,
/** 单品清单，写进换装指令文本。 */
val itemNames: List<String>,
/**
* 单品 id 快照（Issue #309）：导入回写 tryOnPhotoHash 时，
* 搭配行尚不存在就靠它建行，不从名称猜 id。旧记录没有
* 这个字段，解码为空表，回写时明说没挂上。
*/
val itemIds: List<String> = emptyList(),
/**
* 不穿的部位（Issue #684）：空槽部位名，指令文本明示不要
* 生成这些部位；旧记录没有这个字段，解码为空表。
*/
val omittedSlotLabels: List<String> = emptyList(),
val status: TryOnRequestStatus = TryOnRequestStatus.PENDING,
/** 结果图在 App 私有目录里的相对路径，done 时才有。 */
val resultPath: String? = null,
val failureReason: String? = null,
)

object TryOnManualQueue {
/** 一周超过这个次数，建议考虑上中转队列。 */
const val RELAY_SUGGEST_WEEKLY_LIMIT: Int = 10

private const val DAY_MILLIS: Long = 24L * 60L * 60L * 1000L
private val idPattern = Regex("""tryon-[0-9a-f]{8}""", RegexOption.IGNORE_CASE)
private val secureRandom = SecureRandom()

/** 新请求 id：tryon- 加 8 位小写十六进制。suffix 可注入，方便单测。 */
fun newRequestId(suffix: String = randomSuffix()): String {
require(suffix.matches(Regex("[0-9a-f]{8}"))) { "id 后缀必须是 8 位小写十六进制"}
return "tryon-$suffix"
}

private fun randomSuffix(): String =
(0 until 8).joinToString("") { "0123456789abcdef"[secureRandom.nextInt(16)].toString()}

fun isValidRequestId(id: String): Boolean = id.matches(Regex("""tryon-[0-9a-f]{8}"""))

/** 结果图约定命名：id-result.webp，靠文件名对号。 */
fun resultFileName(requestId: String): String = "$requestId-result.webp"

/**
* 从结果文件名解析请求 id。文件名里出现 tryon-xxxxxxxx 就认，
* 前后可以带别的字；id 后面紧跟十六进制字符时不认，避免截错号。
*/
fun parseRequestId(fileName: String?): String? {
if (fileName.isNullOrBlank()) return null
val match = idPattern.find(fileName)?: return null
val after = fileName.getOrNull(match.range.last + 1)
if (after!= null && after.lowercaseChar() in "0123456789abcdef") return null
return match.value.lowercase()
}

fun newRequest(
outfitId: String,
itemNames: List<String>,
nowMillis: Long,
id: String = newRequestId(),
itemIds: List<String> = emptyList(),
omittedSlotLabels: List<String> = emptyList(),
): TryOnRequest = TryOnRequest(
id = id,
createdAtMillis = nowMillis,
outfitId = outfitId,
itemNames = itemNames,
itemIds = itemIds,
omittedSlotLabels = omittedSlotLabels,
)

/**
* 换装指令文本，走系统分享发出去。含 id、单品清单、结果图命名和
* 转发旁聊说明。没有真实照片文件时明示演示数据，请附人物照和衣服照。
*/
fun instructionText(
request: TryOnRequest,
isDemo: Boolean,
hasRealPhotos: Boolean,
photoNotes: List<String> = emptyList(),
): String {
val items = if (request.itemNames.isEmpty()) {
"（单品清单为空，请在转发时说明要换哪几件）"
} else {
request.itemNames.mapIndexed { index, name -> "${index + 1}. $name"}
.joinToString("\n")
}
val photoLine = when {
hasRealPhotos -> "人物照和衣服照随这条消息一起发，请按照片生成。"
isDemo -> "当前搭配是演示数据，没有真实照片文件。请把人物照和衣服照附在这条消息后面一起发。"
else -> "这条消息没有附照片文件。请把人物照和衣服照附在这条消息后面一起发。"
}
val omittedLine = if (request.omittedSlotLabels.isEmpty()) {
""
} else {
"不穿" + request.omittedSlotLabels.joinToString("、") +
"，不要生成这些部位，也不要用其他衣服补上。\n"
}
return """

请把下面这套衣服换到人物照上，生成一张真人试穿图。
单品清单：
$items
${omittedLine}$photoLine
${if (photoNotes.isEmpty()) "" else "附带照片顺序：" + photoNotes.joinToString("；") + "。封面图看整体，细节图和上身图看材质与穿着效果。\n"}生成后请把结果图命名为 ${resultFileName(request.id)} 发回，我在 App 里点「导入试穿结果」选这张图就能对上号。
转发说明：把这条消息连同照片转发进 Marley 旁聊，Marley 生成后把结果图发回即可。Marley 不在线时请求会停在排队中，不会自己生成。
隐私说明：照片会经过你选的聊天软件发给 Marley 生成，请确认照片里的人知情同意再发。
""".trimIndent()
}

/** 导入匹配结果。匹配不上时明确失败，不把结果图挂到别的搭配上。 */
sealed interface ImportMatch {
/** 匹配到一条排队中的请求。viaFileNameId 为真表示靠文件名 id 对号。 */
data class Matched(val request: TryOnRequest, val viaFileNameId: Boolean): ImportMatch

/** 文件名带 id，但队列里没有这个 id。 */
data class UnknownId(val id: String): ImportMatch

/** 文件名带 id，这条请求已经完成或失败，不重复导入。 */
data class AlreadyFinished(val request: TryOnRequest): ImportMatch

/** 文件名没有 id，队列里也没有排队中的请求。 */
data object NoPending: ImportMatch
}

/**
* 导入匹配：文件名 id 优先；文件名没有 id 时挂最近一条 pending；
* 没有 pending 返回明确失败。文件名 id 对不上任何请求时也明确失败，
* 不猜、不挂到别的搭配上。
*/
fun matchImport(requests: List<TryOnRequest>, fileName: String?): ImportMatch {
val id = parseRequestId(fileName)
if (id!= null) {
val found = requests.firstOrNull { it.id == id}
?: return ImportMatch.UnknownId(id)
return if (found.status == TryOnRequestStatus.PENDING) {
ImportMatch.Matched(found, viaFileNameId = true)
} else {
ImportMatch.AlreadyFinished(found)
}
}
val latestPending = requests
.filter { it.status == TryOnRequestStatus.PENDING}
.maxByOrNull { it.createdAtMillis}
?: return ImportMatch.NoPending
return ImportMatch.Matched(latestPending, viaFileNameId = false)
}

/** 状态流转：只有 pending 能变 done 或 failed，终态不回退。 */
fun markDone(request: TryOnRequest, resultPath: String): TryOnRequest {
check(request.status == TryOnRequestStatus.PENDING) {
"只有排队中的请求能标记完成，当前状态 ${request.status.wireName}"
}
return request.copy(
status = TryOnRequestStatus.DONE,
resultPath = resultPath,
failureReason = null,
)
}

fun markFailed(request: TryOnRequest, reason: String): TryOnRequest {
check(request.status == TryOnRequestStatus.PENDING) {
"只有排队中的请求能标记失败，当前状态 ${request.status.wireName}"
}
return request.copy(status = TryOnRequestStatus.FAILED, failureReason = reason)
}

data class Frequency(
val last7Days: Int,
val last14Days: Int,
/** 近 7 天超过 10 次，建议考虑上中转队列。 */
val suggestRelay: Boolean,
) {
fun summaryText(): String {
val base = "近 7 天已发 $last7Days 次，近 14 天 $last14Days 次"
return if (suggestRelay) {
"$base。一周超过 $RELAY_SUGGEST_WEEKLY_LIMIT 次了，可以考虑上中转队列，省掉手动转发。"
} else {
"$base。"
}
}
}

/**
* 频率统计。窗口是 (now - 天数, now]：正好卡在窗口起点那一刻的
* 请求不计入，未来时间的请求不计入。所有状态都计，失败也算发过。
*/
fun frequency(requests: List<TryOnRequest>, nowMillis: Long): Frequency {
fun countWithin(days: Long): Int = requests.count {
it.createdAtMillis > nowMillis - days * DAY_MILLIS &&
it.createdAtMillis <= nowMillis
}
val last7 = countWithin(7)
return Frequency(
last7Days = last7,
last14Days = countWithin(14),
suggestRelay = last7 > RELAY_SUGGEST_WEEKLY_LIMIT,
)
}

/** 分享载荷判定：有真实照片文件才带图，没有就只发文本。 */
data class SharePayload(
val text: String,
val photoPaths: List<String>,
) {
val hasPhotos: Boolean get() = photoPaths.isNotEmpty()
}

fun sharePayload(
request: TryOnRequest,
isDemo: Boolean,
photoPaths: List<String>,
photoNotes: List<String> = emptyList(),
): SharePayload = SharePayload(
text = instructionText(
request, isDemo = isDemo, hasRealPhotos = photoPaths.isNotEmpty(),
photoNotes = if (photoPaths.isEmpty()) emptyList() else photoNotes,
),
photoPaths = photoPaths,
)
}
