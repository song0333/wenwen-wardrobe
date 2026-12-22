package com.wenwen.wardrobe.ui.flowimport

import com.wenwen.wardrobe.data.imports.muse.MusePackage
import com.wenwen.wardrobe.data.imports.muse.MusePackageItem
import com.wenwen.wardrobe.data.imports.muse.MusePackageResult
import com.wenwen.wardrobe.data.imports.muse.parseMusePackage
import com.wenwen.wardrobe.data.params.TagParamsCodec
import com.wenwen.wardrobe.data.photo.ImportedPhoto
import com.wenwen.wardrobe.data.photo.PhotoTier
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ColorFamily
import com.wenwen.wardrobe.domain.model.GarmentLength
import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.domain.model.Lightness
import com.wenwen.wardrobe.domain.model.MaterialLook
import com.wenwen.wardrobe.domain.model.Occasion
import com.wenwen.wardrobe.domain.model.ParamSource
import com.wenwen.wardrobe.domain.model.PhotoKind
import com.wenwen.wardrobe.domain.model.Pattern
import com.wenwen.wardrobe.domain.model.PatternIntensity
import com.wenwen.wardrobe.domain.model.Saturation
import com.wenwen.wardrobe.domain.model.Silhouette
import com.wenwen.wardrobe.domain.model.SleeveLength
import com.wenwen.wardrobe.domain.model.StyleTag
import com.wenwen.wardrobe.domain.model.Subcategory
import com.wenwen.wardrobe.domain.model.TagParamField
import com.wenwen.wardrobe.domain.model.TemperatureTone
import com.wenwen.wardrobe.domain.model.Texture
import com.wenwen.wardrobe.domain.model.Thickness
import com.wenwen.wardrobe.domain.model.IdGenerator
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.repository.ItemRepository
import java.io.File
import java.io.IOException
import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 录入/识别适配层（Refs #57 线 C）。
 *
 * 照片三档复制压缩走 data/photo 的 PhotoStore（主 1600、列表 600、缩略 200，
 * 全部 WebP，内容哈希命名）。本文件负责照片落盘之后的部分：
 * 识别（当前模拟、带演示标签，真 AI 服务后续替换同一接口）、
 * 待确认队列与录入草稿的本机持久化、结束汇总入队与确认入库写 Room。
 *
 * 批次语义按 docs/FLOW-DESIGN-SPEC.md 16 节：连拍过程只复制照片和识别，
 * 拍完进汇总分流（Issue #300）：识别结果一律进待确认总览，
 * 高置信也不直入库、总览一键批量确认，失败单列。
 * 汇总前移除一件只是不录这一件，不动衣橱已有数据。
 */

/** 识别结果。pending 是待确认表单的预填，confidence 决定汇总分流。 */
data class RecognitionOutcome(
    val pending: PendingItem,
    val confidence: Float,
)

/** 识别接口。真 AI 服务接线时换实现，界面和分流逻辑不变。 */
interface ClothingRecognizer {
    suspend fun recognize(photo: ImportedPhoto, source: CaptureSource): RecognitionOutcome
}

/**
 * 模拟识别：按照片内容哈希确定性选模板，同一张照片每次结果一致。
 * 置信度由哈希派生，一部分达到高置信门槛，一部分标请核对原因。
 * 结果一律带演示标签，不冒充真 AI。必填预填品类、名称、季节三项（Issue #144），
 * 结构化参数一并预填供胶囊核对，不进必填校验。真模型接入前参数来源记 MODEL
 * 但 isDemoRecognition 明示演示，不冒充真 AI。
 */
class MockClothingRecognizer : ClothingRecognizer {
    override suspend fun recognize(
        photo: ImportedPhoto,
        source: CaptureSource,
    ): RecognitionOutcome {
        val hash = photo.photoHash
        val seed = hash.fold(0) { acc, c -> acc * 31 + c.code }
        val template = TEMPLATES[Math.floorMod(seed, TEMPLATES.size)]
        // 置信度 0.72..0.97：哈希决定，约四成达到 0.90 高置信门槛。
        val confidence = 0.72f + Math.floorMod(seed / 7, 26) / 100f
        val percent = (confidence * 100).toInt()
        val high = confidence >= FlowImportController.HIGH_CONFIDENCE
        val uncertain = if (high) {
            emptySet()
        } else {
            setOf(template.uncertainField)
        }
        val reason = if (high) {
            null
        } else {
            "演示识别：${template.uncertainField.reasonText}，请核对"
        }
        val pending = PendingItem(
            id = "pending-${hash.take(16)}",
            name = template.name,
            aiLine = if (source == CaptureSource.WORN_SINGLE) {
                "演示识别：上身照生成一件待确认"
            } else {
                "演示识别：${template.name}，${template.seasonLine}"
            },
            confidencePercent = percent,
            categoryLabel = template.categoryLabel,
            category = template.category,
            seasons = template.seasons,
            uncertainFields = uncertain,
            photoHash = hash,
            photoPath = photo.files[PhotoTier.LIST]?.absolutePath,
            lowConfidenceReason = reason,
            isDemoRecognition = true,
            colorName = template.colorName,
            colorHex = template.colorHex,
            tags = template.tags,
            tagParams = template.params.copy(
                photoHash = hash,
                confidence = mapOf(
                    TagParamField.CATEGORY to confidence.toDouble(),
                    TagParamField.WARMTH to (confidence - 0.18f).coerceAtLeast(0.3f).toDouble(),
                ),
                uncertainFields = if (high) {
                    emptySet()
                } else {
                    setOf(TagParamField.WARMTH)
                },
                source = mapOf(
                    TagParamField.CATEGORY to ParamSource.MODEL,
                    TagParamField.SUBCATEGORY to ParamSource.MODEL,
                    TagParamField.PATTERN to ParamSource.MODEL,
                    TagParamField.LENGTH to ParamSource.MODEL,
                    TagParamField.WARMTH to ParamSource.MODEL,
                    TagParamField.STYLE_TAGS to ParamSource.MODEL,
                ),
                modelVersion = "demo-recognizer",
            ),
        )
        return RecognitionOutcome(pending = pending, confidence = confidence)
    }

    private data class Template(
        val name: String,
        val category: Category,
        val categoryLabel: String,
        val seasons: Set<Season>,
        val seasonLine: String,
        val colorName: String,
        val colorHex: String,
        val tags: List<String>,
        val uncertainField: PendingField,
        val params: ItemTagParams,
    )

    private companion object {
        val TEMPLATES = listOf(
            Template(
                "米白针织开衫", Category.TOP, "上衣 · 针织衫",
                setOf(Season.SPRING, Season.AUTUMN), "春秋可穿",
                "米白", "#E8DFD2", listOf("针织"), PendingField.SEASON,
                ItemTagParams(
                    subcategory = Subcategory.CARDIGAN,
                    colorFamily = ColorFamily.BEIGE_BROWN,
                    lightness = Lightness.LIGHT, temperature = TemperatureTone.WARM,
                    saturation = Saturation.LOW,
                    pattern = Pattern.SOLID, patternIntensity = PatternIntensity.NONE,
                    silhouette = Silhouette.FITTED, length = GarmentLength.REGULAR,
                    sleeveLength = SleeveLength.LONG_SLEEVE,
                    materialLook = MaterialLook.KNIT,
                    texture = listOf(Texture.SOFT, Texture.MATTE),
                    thickness = Thickness.MEDIUM, warmth = 2,
                    styleTags = listOf(StyleTag.GENTLE, StyleTag.CASUAL),
                    occasions = listOf(Occasion.DAILY, Occasion.WORK),
                    formality = 2, canLayerOuter = true,
                ),
            ),
            Template(
                "黑色直筒裤", Category.BOTTOM, "下装 · 长裤",
                setOf(Season.SPRING, Season.AUTUMN, Season.WINTER), "春秋冬可穿",
                "黑色", "#232323", listOf("直筒"), PendingField.CATEGORY,
                ItemTagParams(
                    subcategory = Subcategory.TROUSERS,
                    colorFamily = ColorFamily.NEUTRAL,
                    lightness = Lightness.DARK, temperature = TemperatureTone.NEUTRAL,
                    saturation = Saturation.LOW,
                    pattern = Pattern.SOLID, patternIntensity = PatternIntensity.NONE,
                    silhouette = Silhouette.STRAIGHT, length = GarmentLength.LONG,
                    thickness = Thickness.MEDIUM, warmth = 2,
                    styleTags = listOf(StyleTag.COMMUTE, StyleTag.SHARP),
                    occasions = listOf(Occasion.WORK, Occasion.DAILY),
                    formality = 3,
                ),
            ),
            Template(
                "碎花连衣裙", Category.DRESS, "连衣裙",
                setOf(Season.SUMMER), "夏季可穿",
                "碎花", "#E9C7C7", listOf("碎花"), PendingField.SEASON,
                ItemTagParams(
                    subcategory = Subcategory.DRESS,
                    colorFamily = ColorFamily.PINK,
                    lightness = Lightness.LIGHT, temperature = TemperatureTone.WARM,
                    saturation = Saturation.MEDIUM,
                    pattern = Pattern.FLORAL, patternIntensity = PatternIntensity.MEDIUM,
                    silhouette = Silhouette.A_LINE, length = GarmentLength.MIDI,
                    materialLook = MaterialLook.CHIFFON,
                    texture = listOf(Texture.DRAPEY, Texture.BREATHABLE),
                    thickness = Thickness.THIN, warmth = 1,
                    styleTags = listOf(StyleTag.SWEET, StyleTag.ROMANTIC),
                    occasions = listOf(Occasion.DATE, Occasion.DAILY),
                    formality = 2,
                ),
            ),
            Template(
                "驼色长大衣", Category.OUTERWEAR, "外套 · 大衣",
                setOf(Season.WINTER), "冬季可穿",
                "驼色", "#B98A5E", listOf("长款"), PendingField.SEASON,
                ItemTagParams(
                    subcategory = Subcategory.COAT,
                    colorFamily = ColorFamily.BEIGE_BROWN,
                    lightness = Lightness.MEDIUM, temperature = TemperatureTone.WARM,
                    saturation = Saturation.LOW,
                    pattern = Pattern.SOLID, patternIntensity = PatternIntensity.NONE,
                    silhouette = Silhouette.STRAIGHT, length = GarmentLength.LONG,
                    sleeveLength = SleeveLength.LONG_SLEEVE,
                    thickness = Thickness.THICK, warmth = 4,
                    styleTags = listOf(StyleTag.COMMUTE, StyleTag.SHARP),
                    occasions = listOf(Occasion.WORK, Occasion.DAILY),
                    formality = 4, canLayerOuter = true,
                ),
            ),
            Template(
                "白色运动鞋", Category.SHOES, "鞋子",
                setOf(Season.ALL_SEASON), "四季可穿",
                "白色", "#F5F5F5", listOf("运动"), PendingField.CATEGORY,
                ItemTagParams(
                    subcategory = Subcategory.SNEAKERS,
                    colorFamily = ColorFamily.NEUTRAL,
                    lightness = Lightness.LIGHT, temperature = TemperatureTone.NEUTRAL,
                    saturation = Saturation.LOW,
                    pattern = Pattern.SOLID, patternIntensity = PatternIntensity.NONE,
                    styleTags = listOf(StyleTag.CASUAL, StyleTag.SPORTY),
                    occasions = listOf(Occasion.DAILY, Occasion.SPORT),
                    formality = 1,
                ),
            ),
            Template(
                "浅蓝牛仔外套", Category.OUTERWEAR, "外套 · 牛仔",
                setOf(Season.SPRING, Season.AUTUMN), "春秋可穿",
                "浅蓝", "#A9C3DE", listOf("牛仔"), PendingField.SEASON,
                ItemTagParams(
                    subcategory = Subcategory.DENIM_JACKET,
                    colorFamily = ColorFamily.BLUE,
                    lightness = Lightness.LIGHT, temperature = TemperatureTone.COLD,
                    saturation = Saturation.MEDIUM,
                    pattern = Pattern.SOLID, patternIntensity = PatternIntensity.NONE,
                    silhouette = Silhouette.FITTED, length = GarmentLength.REGULAR,
                    sleeveLength = SleeveLength.LONG_SLEEVE,
                    materialLook = MaterialLook.DENIM,
                    texture = listOf(Texture.STRUCTURED),
                    thickness = Thickness.MEDIUM, warmth = 2,
                    styleTags = listOf(StyleTag.CASUAL, StyleTag.RETRO),
                    occasions = listOf(Occasion.DAILY, Occasion.TRAVEL),
                    formality = 2, canLayerOuter = true,
                ),
            ),
        )
    }
}

private val PendingField.reasonText: String
    get() = when (this) {
        PendingField.CATEGORY -> "品类拿不准"
        PendingField.NAME -> "名称拿不准"
        PendingField.SEASON -> "季节拿不准"
    }

/** 待确认一件转衣橱单品。必填没齐或没有照片哈希时返回 null，不许入库。 */
fun PendingItem.toWardrobeItem(): WardrobeItem? {
    val hash = photoHash?.takeIf { it.isNotBlank() } ?: return null
    val cat = category ?: return null
    if (seasons.isEmpty()) return null
    val trimmedName = name.trim().take(30)
    if (trimmedName.isEmpty()) return null
    return WardrobeItem(
        id = itemId ?: "",
        name = trimmedName,
        category = cat,
        colorName = colorName,
        colorHex = colorHex,
        seasons = seasons.toList(),
        photoHash = hash,
        // 克隆草稿承载的抠图与备注确认时带回新单品（Issue #339），
        // 普通录入两项为空，不受影响。
        cutoutHash = cutoutHash,
        tags = tags.filter { it.isNotBlank() && !it.contains(',') }.distinct().take(3),
        note = note,
        // 参数照片哈希以当前封面为准：换过照片不保留旧哈希
        // （Issue #339 克隆换照片，普通重拍同理）。
        tagParams = tagParams?.copy(photoHash = hash),
        // 多图整组带入（Issue #271）：upsertItem 单事务写全部照片行与封面缓存。
        // 封面标记以 photoHash 为准归一，排序按 sortOrder，入库时重写步进。
        photos = photos.sortedBy { it.sortOrder }
            // 重拍换了封面哈希而照片组还是旧的：封面行换新哈希，
            // 与角度图撞哈希时去掉重复行，保证恰好一张封面。
            .map { photo ->
                if (photo.isCover && photos.none { it.hash == hash }) {
                    photo.copy(hash = hash)
                } else {
                    photo
                }
            }
            .distinctBy { it.hash }
            .map { photo ->
                ItemPhoto(
                    itemId = itemId ?: "",
                    photoHash = photo.hash,
                    sortOrder = photo.sortOrder,
                    isCover = photo.hash == hash,
                    caption = photo.caption,
                    kind = photo.kind,
                )
            },
    )
}

/**
 * 待确认队列与录入草稿的本机存储。
 *
 * 队列不进 Room 新表：本线文件所有权不含共享数据库迁移，队列和草稿存
 * app 私有文件作为队列的唯一数据源，衣橱单品仍以 Room 为唯一数据源；
 * 后续可把队列迁入 Room 表，接口不变。照片三档已在应用目录，队列只存
 * 哈希与表单选择，杀应用、重启后队列和草稿都在，确认后才写 Room。
 * 照片路径只是显示缓存，读取时按哈希重新解析，不依赖旧绝对路径。
 * 文件损坏时 load 抛错，调用方明示错误且不覆盖原文件，不静默丢队列。
 */
interface IntakeQueueStore {
    fun loadPending(): List<PendingItem>
    fun savePending(items: List<PendingItem>)
    fun loadDraft(): List<CapturedShot>
    fun saveDraft(shots: List<CapturedShot>)

    /** 汇总提交状态登记：shot id 到提交状态，重启对账靠它，不迁 Room。 */
    fun loadCommitStates(): Map<String, ShotCommitState>
    fun saveCommitStates(states: Map<String, ShotCommitState>)

    /** Muse 结果包导入记录（Issue #220）。不支持的存储实现明示抛错，不静默丢记录。 */
    fun loadMuseImports(): List<MuseImportRecord> =
        throw UnsupportedOperationException("这个存储不支持 Muse 结果包导入记录")

    fun saveMuseImports(records: List<MuseImportRecord>): Unit =
        throw UnsupportedOperationException("这个存储不支持 Muse 结果包导入记录")

    /** 已从待确认队列移除的 Muse 件 id（确认或移除都算），续导不复活。 */
    fun loadMuseRemovedPendingIds(): Set<String> = emptySet()
}

/** Muse 结果包导入状态（契约 docs/MUSE-IMPORT-SPEC.md 判重与幂等节）。 */
enum class MuseImportState { STARTED, PARTIAL, COMPLETED, REJECTED }

/** 包内单件处理结果。QUEUED 后朋友确认或移除都算已处理，续导不复活。 */
enum class MuseItemOutcome { QUEUED, SKIPPED_DUPLICATE, FAILED }

data class MuseImportItemRecord(
    val itemId: String,
    val outcome: MuseItemOutcome,
    val pendingId: String? = null,
    val failureReason: String? = null,
)

/**
 * 一个结果包的导入记录。contentIdentity 是 signature 的 checksumsSha256，
 * 同 packageId 内容不一致整包拒绝。汇总计数随记录持久化，
 * completed 重导直接返回上次汇总。
 */
data class MuseImportRecord(
    val packageId: String,
    val contentIdentity: String,
    val state: MuseImportState,
    val items: List<MuseImportItemRecord> = emptyList(),
    val queuedCount: Int = 0,
    val skippedDuplicateCount: Int = 0,
    val failedCount: Int = 0,
    val updatedAt: Long = 0,
)

/**
 * 标签包导入过程三阶段（Issue #239）：先整包校验，再逐件导入，
 * 最后落盘收尾。界面只报阶段和件数，不报百分比。
 */
enum class MuseImportStage { VALIDATING, IMPORTING, FINISHING }

/**
 * 导入进度回调值。total 是包内总件数，校验阶段还不知道总件数记 0，
 * 界面此时只显示正在校验，不显示 0 件。processed 是本轮已定结果的件数，
 * 续导跳过的已处理件、重复件、失败件都算已定结果；queued、
 * skippedDuplicates、failed 是本轮新增口径，与汇总的包累计口径分开。
 * 恒等式：processed = 本轮排队 + 本轮重复 + 本轮失败 + 续导跳过。
 */
data class MuseImportProgress(
    val stage: MuseImportStage,
    val processed: Int = 0,
    val total: Int = 0,
    val queued: Int = 0,
    val skippedDuplicates: Int = 0,
    val failed: Int = 0,
)

/** 失败详情一件：包内 id、衣服名、给朋友看的原因，界面照此列出并给重新选择入口。 */
data class MuseImportFailure(
    val itemId: String,
    val itemName: String,
    val reason: String,
)

/**
 * 一次导入的汇总，界面照此明示。rejected 时 message 是整包拒绝原因。
 * totalItems 与 queued、skippedDuplicates、failed 一起就是包详情，
 * 只报件数不报百分比；failures 是包内当前全部失败件的详情，
 * failedItemIds 保留旧口径，只含本轮新失败的件。
 */
data class MuseImportSummary(
    val packageId: String?,
    val state: MuseImportState,
    val queued: Int = 0,
    val skippedDuplicates: Int = 0,
    val failed: Int = 0,
    val alreadyImported: Boolean = false,
    val message: String? = null,
    val failedItemIds: List<String> = emptyList(),
    val totalItems: Int = 0,
    val failures: List<MuseImportFailure> = emptyList(),
)

/**
 * 汇总提交状态。COMMITTING 是写去向之前先登记的意向，中途被杀后
 * 重提交续完去向；COMMITTED 是去向已落定，旧草稿再提交不复活、
 * 不覆盖用户之后纠正确认的结果。
 */
enum class ShotCommitState { COMMITTING, COMMITTED }

class FileIntakeQueueStore(private val dir: File) : IntakeQueueStore {
    override fun loadPending(): List<PendingItem> =
        readLines(File(dir, PENDING_FILE))
            .filterNot { it.startsWith(MUSE_REMOVED_PREFIX) }
            .map { IntakeCodec.decodePending(it) }

    override fun savePending(items: List<PendingItem>) {
        // Muse 件从队列移除（确认或删除）留墓碑行：队列先落盘、导入记录
        // 后落盘之间被杀，朋友重启后移除该件，续导靠墓碑识别已处理，
        // 不复活。墓碑与队列同文件同一次原子写，没有跨文件窗口。
        val file = File(dir, PENDING_FILE)
        val oldLines = readLines(file)
        val tombstones = oldLines
            .filter { it.startsWith(MUSE_REMOVED_PREFIX) }
            .toMutableSet()
        val newIds = items.map { it.id }.toSet()
        oldLines.filterNot { it.startsWith(MUSE_REMOVED_PREFIX) }
            .map { IntakeCodec.decodePending(it).id }
            .filter { it.startsWith("pending-muse-") && it !in newIds }
            .forEach { tombstones += MUSE_REMOVED_PREFIX + it }
        writeLines(
            file,
            items.map { IntakeCodec.encodePending(it) } + tombstones.sorted(),
        )
    }

    override fun loadMuseRemovedPendingIds(): Set<String> =
        readLines(File(dir, PENDING_FILE))
            .filter { it.startsWith(MUSE_REMOVED_PREFIX) }
            .map { it.removePrefix(MUSE_REMOVED_PREFIX) }
            .toSet()

    override fun loadDraft(): List<CapturedShot> =
        readLines(File(dir, DRAFT_FILE)).map { IntakeCodec.decodeShot(it) }

    override fun saveDraft(shots: List<CapturedShot>) =
        writeLines(File(dir, DRAFT_FILE), shots.map { IntakeCodec.encodeShot(it) })

    override fun loadCommitStates(): Map<String, ShotCommitState> =
        readLines(File(dir, COMMIT_FILE)).associate { IntakeCodec.decodeCommitState(it) }

    override fun saveCommitStates(states: Map<String, ShotCommitState>) =
        writeLines(
            File(dir, COMMIT_FILE),
            states.entries.sortedBy { it.key }
                .map { IntakeCodec.encodeCommitState(it.key, it.value) },
        )

    override fun loadMuseImports(): List<MuseImportRecord> =
        readLines(File(dir, MUSE_IMPORT_FILE)).map { IntakeCodec.decodeMuseImport(it) }

    override fun saveMuseImports(records: List<MuseImportRecord>) =
        writeLines(
            File(dir, MUSE_IMPORT_FILE),
            records.map { IntakeCodec.encodeMuseImport(it) },
        )

    private fun readLines(file: File): List<String> {
        if (!file.isFile) return emptyList()
        val lines = file.readLines(Charsets.UTF_8).filter { it.isNotBlank() }
        require(lines.isNotEmpty()) { "录入队列文件损坏：${file.name} 为空" }
        require(lines.first() == HEADER) { "录入队列文件格式不对" }
        return lines.drop(1)
    }

    /** 先写临时文件再改名，进程中途被杀不留写一半的队列。 */
    private fun writeLines(file: File, lines: List<String>) {
        if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) {
            throw IOException("建不了录入队列目录")
        }
        val temp = File(dir, ".tmp-${file.name}-${System.nanoTime()}")
        try {
            temp.writeText((listOf(HEADER) + lines).joinToString("\n") + "\n", Charsets.UTF_8)
            // 原子替换，绝不先删旧文件：删除与替换之间被杀会丢队列和墓碑。
            try {
                java.nio.file.Files.move(
                    temp.toPath(),
                    file.toPath(),
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (e: java.nio.file.AtomicMoveNotSupportedException) {
                java.nio.file.Files.move(
                    temp.toPath(),
                    file.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                )
            }
        } finally {
            if (temp.isFile) temp.delete()
        }
    }

    companion object {
        const val HEADER = "wenwen-intake-v1"
        const val PENDING_FILE = "pending-queue.txt"
        const val DRAFT_FILE = "capture-draft.txt"
        const val COMMIT_FILE = "commit-states.txt"
        const val MUSE_IMPORT_FILE = "muse-imports.txt"
        const val MUSE_REMOVED_PREFIX = "muse-removed:"
    }
}

/** 字段逐个 Base64 编码后用点连接，中文、逗号、换行都不会串字段。 */
object IntakeCodec {
    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder = Base64.getUrlDecoder()

    private fun enc(value: String?): String =
        if (value == null) "" else encoder.encodeToString(value.toByteArray(Charsets.UTF_8))

    private fun dec(value: String): String? =
        if (value.isEmpty()) null else String(decoder.decode(value), Charsets.UTF_8)

    private fun encList(values: Collection<String>): String =
        enc(values.joinToString(","))

    private fun decList(value: String): List<String> =
        dec(value)?.split(",")?.filter { it.isNotEmpty() } ?: emptyList()

    fun encodePending(item: PendingItem): String = listOf(
        enc(item.id),
        enc(item.name),
        enc(item.aiLine),
        enc(item.confidencePercent.toString()),
        enc(item.categoryLabel),
        enc(item.category?.name),
        encList(item.seasons.map { it.name }),
        encList(item.uncertainFields.map { it.name }),
        enc(item.photoHash),
        enc(item.photoPath),
        enc(item.lowConfidenceReason),
        enc(item.isDemoRecognition.toString()),
        enc(item.itemId),
        enc(item.colorName),
        enc(item.colorHex),
        encList(item.tags),
        // 第 17、18 字段（Issue #144）：结构化参数 JSON 与参数结构版本。
        // 旧 16 字段、减法前 17 字段记录照常恢复，参数留空。
        enc(TagParamsCodec.encode(item.tagParams)),
        enc((item.tagParams?.schemaVersion ?: 0).toString()),
        // 第 19、20 字段（Issue #271）：角度图组与封面来源。
        // 逐图字段逐个编码后用 | 连接、图间换行，整段再编码，旧记录无此二字段。
        enc(
            item.photos.joinToString("\n") { photo ->
                listOf(
                    enc(photo.hash),
                    enc(photo.sortOrder.toString()),
                    enc(photo.isCover.toString()),
                    enc(photo.caption),
                    enc(photo.kind.name),
                ).joinToString("|")
            },
        ),
        enc(item.coverSource?.name),
        // 第 21 字段（Issue #271 终审）：封面选择时间，两份 USER 快照取较新。
        enc(item.coverEditedAt.toString()),
        // 第 22、23、24 字段（Issue #339）：克隆来源、备注、抠图哈希。
        // 旧记录无此三字段，恢复时留空，普通录入不受影响。
        enc(item.cloneOfItemId),
        enc(item.note),
        enc(item.cutoutHash),
    ).joinToString(".")

    fun decodePending(line: String): PendingItem {
        val f = line.split(".")
        // 17 字段是减法前旧队列（第 8 个是已删的单品状态，Issue #132），
        // 升级后照常恢复、状态丢弃不带回；新记录写 16 字段。
        require(
            f.size == 16 || f.size == 17 || f.size == 18 || f.size == 20 ||
                f.size == 21 || f.size == 24,
        ) {
            "待确认记录字段数不对"
        }
        val o = if (f.size == 17) 1 else 0
        return PendingItem(
            id = dec(f[0]) ?: throw IllegalArgumentException("待确认记录缺 id"),
            name = dec(f[1]) ?: "",
            aiLine = dec(f[2]) ?: "",
            confidencePercent = dec(f[3])?.toIntOrNull() ?: 0,
            categoryLabel = dec(f[4]) ?: "",
            category = dec(f[5])?.let { Category.valueOf(it) },
            seasons = decList(f[6]).map { Season.valueOf(it) }.toSet(),
            // 旧记录不确定字段可能含已删的 STATUS，过滤掉不带回。
            uncertainFields = decList(f[7 + o])
                .mapNotNull { runCatching { PendingField.valueOf(it) }.getOrNull() }
                .toSet(),
            photoHash = dec(f[8 + o]),
            photoPath = dec(f[9 + o]),
            lowConfidenceReason = dec(f[10 + o]),
            isDemoRecognition = dec(f[11 + o]) == "true",
            itemId = dec(f[12 + o]),
            colorName = dec(f[13 + o]),
            colorHex = dec(f[14 + o]),
            tags = decList(f[15 + o]),
            tagParams = if (f.size == 18 || f.size >= 20) {
                TagParamsCodec.decode(dec(f[16]))
            } else {
                null
            },
            photos = if (f.size >= 20) decodePendingPhotos(dec(f[18])) else emptyList(),
            coverSource = if (f.size >= 20) {
                dec(f[19])?.let { runCatching { ParamSource.valueOf(it) }.getOrNull() }
            } else {
                null
            },
            coverEditedAt = if (f.size >= 21) dec(f[20])?.toLongOrNull() ?: 0L else 0L,
            cloneOfItemId = if (f.size == 24) dec(f[21]) else null,
            note = if (f.size == 24) dec(f[22]) else null,
            cutoutHash = if (f.size == 24) dec(f[23]) else null,
        )
    }

    private fun decodePendingPhotos(text: String?): List<PendingPhoto> {
        if (text.isNullOrEmpty()) return emptyList()
        return text.split("\n").map { row ->
            val p = row.split("|")
            require(p.size == 5) { "待确认照片记录字段数不对" }
            PendingPhoto(
                hash = dec(p[0]) ?: throw IllegalArgumentException("待确认照片缺哈希"),
                sortOrder = dec(p[1])?.toIntOrNull() ?: 0,
                isCover = dec(p[2]) == "true",
                caption = dec(p[3]),
                kind = dec(p[4])?.let {
                    runCatching { PhotoKind.valueOf(it) }.getOrDefault(PhotoKind.UNKNOWN)
                } ?: PhotoKind.UNKNOWN,
            )
        }
    }

    fun encodeShot(shot: CapturedShot): String = listOf(
        enc(shot.id),
        enc(shot.label),
        enc(shot.status.name),
        enc(shot.confidence?.toString()),
        enc(shot.failureReason),
        enc(shot.photoHash),
        enc(shot.thumbPath),
        enc(shot.itemId),
        enc(shot.recognition?.let { encodePending(it) }),
        enc(shot.sourceUri),
        enc(shot.qualityWarning),
        enc(shot.qualityHardFailure.toString()),
        enc(shot.nearDuplicateWarning),
    ).joinToString(".")

    fun decodeShot(line: String): CapturedShot {
        val f = line.split(".")
        // 9 字段是加来源 Uri 之前的旧草稿，10 字段是加质检字段之前的，
        // 12 字段是加近似提示之前的，升级后照常恢复，缺的字段取默认值。
        // 13 字段是现行格式。
        require(f.size == 9 || f.size == 10 || f.size == 12 || f.size == 13) {
            "录入草稿记录字段数不对"
        }
        return CapturedShot(
            id = dec(f[0]) ?: throw IllegalArgumentException("录入草稿缺 id"),
            label = dec(f[1]) ?: "",
            status = ShotStatus.valueOf(dec(f[2]) ?: ShotStatus.FAILED.name),
            confidence = dec(f[3])?.toFloatOrNull(),
            failureReason = dec(f[4]),
            photoHash = dec(f[5]),
            thumbPath = dec(f[6]),
            itemId = dec(f[7]),
            recognition = dec(f[8])?.let { decodePending(it) },
            sourceUri = if (f.size >= 10) dec(f[9]) else null,
            qualityWarning = if (f.size >= 12) dec(f[10]) else null,
            qualityHardFailure = f.size >= 12 && dec(f[11]) == "true",
            nearDuplicateWarning = if (f.size == 13) dec(f[12]) else null,
        )
    }

    fun encodeCommitState(shotId: String, state: ShotCommitState): String =
        listOf(enc(shotId), enc(state.name)).joinToString(".")

    fun decodeCommitState(line: String): Pair<String, ShotCommitState> {
        val f = line.split(".")
        require(f.size == 2) { "提交状态记录字段数不对" }
        val id = dec(f[0]) ?: throw IllegalArgumentException("提交状态缺 shot id")
        return id to ShotCommitState.valueOf(
            dec(f[1]) ?: throw IllegalArgumentException("提交状态缺状态"),
        )
    }

    fun encodeMuseImport(record: MuseImportRecord): String = listOf(
        enc(record.packageId),
        enc(record.contentIdentity),
        enc(record.state.name),
        enc(record.queuedCount.toString()),
        enc(record.skippedDuplicateCount.toString()),
        enc(record.failedCount.toString()),
        enc(record.updatedAt.toString()),
        // 逐件结果先拼成一段再整体编码，件内字段用 | 分隔并逐个编码。
        enc(
            record.items.joinToString("\n") { item ->
                listOf(
                    enc(item.itemId),
                    enc(item.outcome.name),
                    enc(item.pendingId),
                    enc(item.failureReason),
                ).joinToString("|")
            },
        ),
    ).joinToString(".")

    fun decodeMuseImport(line: String): MuseImportRecord {
        val f = line.split(".")
        require(f.size == 8) { "Muse 导入记录字段数不对" }
        val itemsText = dec(f[7]).orEmpty()
        return MuseImportRecord(
            packageId = dec(f[0]) ?: throw IllegalArgumentException("Muse 导入记录缺包编号"),
            contentIdentity = dec(f[1])
                ?: throw IllegalArgumentException("Muse 导入记录缺内容身份"),
            state = MuseImportState.valueOf(
                dec(f[2]) ?: throw IllegalArgumentException("Muse 导入记录缺状态"),
            ),
            queuedCount = dec(f[3])?.toIntOrNull() ?: 0,
            skippedDuplicateCount = dec(f[4])?.toIntOrNull() ?: 0,
            failedCount = dec(f[5])?.toIntOrNull() ?: 0,
            updatedAt = dec(f[6])?.toLongOrNull() ?: 0,
            items = if (itemsText.isEmpty()) {
                emptyList()
            } else {
                itemsText.split("\n").map { row ->
                    val p = row.split("|")
                    require(p.size == 4) { "Muse 导入逐件记录字段数不对" }
                    MuseImportItemRecord(
                        itemId = dec(p[0])
                            ?: throw IllegalArgumentException("Muse 导入逐件记录缺件编号"),
                        outcome = MuseItemOutcome.valueOf(
                            dec(p[1])
                                ?: throw IllegalArgumentException("Muse 导入逐件记录缺结果"),
                        ),
                        pendingId = dec(p[2]),
                        failureReason = dec(p[3]),
                    )
                }
            },
        )
    }
}

/**
 * 启动恢复门禁：草稿和队列读完之前到达的新输入先暂存，恢复完成后
 * 按到达顺序放行。新输入不许基于空列表整表保存覆盖旧草稿，
 * 恢复也不许因为内存已有新输入就放弃旧草稿。
 */
class IntakeRestoreBuffer<E> {
    private val buffered = mutableListOf<E>()

    var restored: Boolean = false
        private set

    /** 恢复完成前暂存返回 true；恢复后返回 false，调用方直接处理。 */
    fun offer(event: E): Boolean {
        if (restored) return false
        buffered += event
        return true
    }

    /** 标记恢复完成并按顺序交出暂存输入，只交一次。 */
    fun markRestored(): List<E> {
        restored = true
        val drained = buffered.toList()
        buffered.clear()
        return drained
    }
}

/**
 * 恢复屏障：合并草稿的保存可等待，保存完成（成功或已明示失败）
 * 之前不标记恢复完成、不放行暂存输入。保存等待期间到达的新输入
 * 继续暂存，放行后的写任务序号都比恢复写任务大，旧合并快照
 * 不可能覆盖放行后写入的新快照，不依赖调度器队列顺序。
 * 保存失败仍放行：错误已由调用方明示，放行输入的后续保存带
 * 更大序号整表重试，暂存输入不许永久堵在门禁里。
 */
suspend fun <E> IntakeRestoreBuffer<E>.drainAfterPersist(
    persistMerged: suspend () -> Boolean,
    handle: (E) -> Unit,
): Boolean {
    val persisted = persistMerged()
    markRestored().forEach(handle)
    return persisted
}

/** 清理来源原图的结果：删了、保存失败没删、或落盘草稿仍引用来源没删。 */
enum class SourceCleanupResult { DELETED, PERSIST_FAILED, SOURCE_STILL_REFERENCED }

/**
 * 草稿整表保存的序号门禁。每次快照在生成时领一个递增序号，
 * 真正写盘在互斥锁内串行：序号不大于已成功落盘序号的旧快照
 * 直接跳过，异步保存乱序完成也不会让旧快照覆盖新快照。
 * 保存失败不推进已落盘序号并返回 false。
 *
 * 序号分配、持久化完成/失败/取消、删除判定走同一套
 * pending-sequence 协议，状态都由同一把状态锁保护：
 * nextSequence 在锁内领号并登记为 issued-but-unresolved，
 * persist 成功、被更新快照取代、保存失败、协程取消或调用方
 * 主动 abandonSequence 都在锁内把序号解除 pending。
 * persistAndDeleteSource 的删除判定与删除回调也在状态锁内
 * 执行，判定和删除之间另一线程领不到更高序号，不存在
 * 「检查时没有更新快照、删除前却领了更高序号准备保存带
 * sourceUri 快照」的窗口。删除前确认没有高于已落盘序号的
 * issued-but-unresolved 序号；失败或取消的序号已解除
 * pending，不永久阻塞后续清理。
 *
 * 注意 persist 返回 true 只表示这份或更新的快照已落盘，
 * 更新的快照里对应 shot 可能仍带 sourceUri（例如失败恢复
 * 把来源引用加了回来），也可能已移除这一件或清掉来源。
 * 删相机缓存原图不许只看这个 true，必须走
 * persistAndDeleteSource 按实际落盘快照确认；开始复制导入
 * 前确认来源引用已落盘不许只看这个 true，必须走
 * persistAndConfirmSourceReference 按实际落盘快照确认。
 */
class IntakeDraftPersister(
    private val save: (List<CapturedShot>) -> Unit,
) {
    /** 写盘串行锁：同一时刻只有一份快照在真正写文件。 */
    private val mutex = Mutex()

    /**
     * pending-sequence 状态锁：序号计数、pending 集合、已落盘
     * 序号与快照、删除判定都只在这把锁内读写。nextSequence
     * 是普通函数不能挂起，所以用普通监视器锁不用协程 Mutex；
     * 锁内只做状态变更和删除回调，写文件本身不在锁内，
     * 领号不会被整段写盘堵住，只会被删除判定那一瞬间堵住。
     * 锁顺序固定为 mutex 在外、状态锁在内，领号只拿状态锁，
     * 不反过来拿 mutex，不死锁。
     */
    private val stateLock = Any()
    private var issuedSequence = 0L
    private val pendingSequences = mutableSetOf<Long>()
    private var lastPersistedSequence = 0L

    /** 实际成功落盘的最新快照，删来源和导入门禁都以它为准。 */
    private var lastPersistedShots: List<CapturedShot>? = null

    /**
     * 快照生成时领序号并登记 pending，序号顺序即状态新旧顺序。
     * 领了号就必须让它解除 pending：调用 persist /
     * persistAndDeleteSource / persistAndConfirmSourceReference
     * 任一完成、失败或取消都会解除；任务在调用保存之前就被
     * 取消或放弃时，调用方必须 abandonSequence，否则这个
     * 序号会一直按「内容未知可能引用来源」阻塞删除清理。
     */
    fun nextSequence(): Long = synchronized(stateLock) {
        val sequence = ++issuedSequence
        pendingSequences += sequence
        sequence
    }

    /**
     * 解除一个序号的 pending：保存任务在真正调用保存之前被
     * 取消、或调用方决定放弃这份快照时调用。已解除的序号
     * 重复调用无副作用。放弃后不许再拿这个序号保存，
     * 要保存重新领号，快照内容按放弃之后的状态重新生成。
     */
    fun abandonSequence(sequence: Long) {
        synchronized(stateLock) { pendingSequences.remove(sequence) }
    }

    private fun resolveSequence(sequence: Long) = abandonSequence(sequence)

    /**
     * 可等待地保存一份快照。返回 true 表示这份或更新的快照
     * 已确认落盘；返回 false 表示保存失败，磁盘仍是旧草稿。
     * 成功、被更新快照取代、保存失败、等待写盘锁时被取消，
     * 四条路径都解除这个序号的 pending。
     */
    suspend fun persist(sequence: Long, shots: List<CapturedShot>): Boolean =
        try {
            mutex.withLock { persistLocked(sequence, shots) }
        } catch (e: CancellationException) {
            // 等锁期间被取消时 persistLocked 没机会执行，
            // 在这里解除 pending，取消的序号不阻塞清理。
            resolveSequence(sequence)
            throw e
        }

    /** 调用方已持 mutex。写盘在状态锁外，状态变更在状态锁内。 */
    private fun persistLocked(sequence: Long, shots: List<CapturedShot>): Boolean {
        synchronized(stateLock) {
            if (sequence <= lastPersistedSequence) {
                // 已被更新快照取代落盘：这份旧快照不写盘，
                // 序号到此解除 pending。
                pendingSequences.remove(sequence)
                return true
            }
        }
        try {
            save(shots)
        } catch (e: CancellationException) {
            resolveSequence(sequence)
            throw e
        } catch (e: Exception) {
            // 保存失败解除 pending：失败快照不会落盘，
            // 不永久阻塞删除清理，磁盘仍是旧草稿。
            resolveSequence(sequence)
            return false
        }
        synchronized(stateLock) {
            // 写盘由 mutex 串行，期间已落盘序号不会被别的
            // 保存推进，这里直接登记为实际落盘的最新快照。
            lastPersistedSequence = sequence
            lastPersistedShots = shots
            pendingSequences.remove(sequence)
        }
        return true
    }

    /**
     * 保存快照并确认实际落盘的最新快照里 [shotId] 仍带
     * [sourceUri] 来源引用，确认后才许开始复制导入。
     *
     * 不能只看 persist 的 true：本份快照被更新快照取代时
     * persist 也返回 true，但更新快照可能已移除这一件或清掉
     * sourceUri，此时开始导入、复制中途进程被杀，重启没有
     * 来源引用可恢复，唯一原图失联。本方法在状态锁内按实际
     * 落盘快照逐项校验：这一件存在且 sourceUri 与待导入的
     * 来源一致才返回 true；保存失败、这一件不存在、来源已清
     * 或已换成别的来源都返回 false，调用方不导入、留可重试。
     * retrySourceUri 是派生字段（无哈希时等于 sourceUri），
     * 不是独立持久化字段，sourceUri 对上即恢复引用对上。
     */
    suspend fun persistAndConfirmSourceReference(
        sequence: Long,
        shots: List<CapturedShot>,
        shotId: String,
        sourceUri: String,
    ): Boolean = try {
        mutex.withLock {
            if (!persistLocked(sequence, shots)) {
                false
            } else {
                synchronized(stateLock) {
                    lastPersistedShots
                        ?.firstOrNull { it.id == shotId }
                        ?.sourceUri == sourceUri
                }
            }
        }
    } catch (e: CancellationException) {
        resolveSequence(sequence)
        throw e
    }

    /**
     * 保存快照并在确认可删后执行 [onSourceSafeToDelete]（删除相机缓存原图）。
     *
     * 删除判定与删除回调都在状态锁内原子执行：判定期间另一
     * 线程领不到新序号，检查与删除之间不插入 issued-but-
     * unresolved 的更新快照。删除条件：本次保存成功（或已被
     * 更新快照取代落盘）、实际落盘的最新快照里 [shotId]
     * 不存在或 sourceUri 与 retrySourceUri 都已清、且没有
     * 高于已落盘序号的 issued-but-unresolved 序号（它的内容
     * 未知，可能仍引用来源；不高于已落盘序号的 pending 是
     * 旧快照，执行时只会被取代跳过，不阻塞）。任一条件不
     * 满足都不删：保存失败返回 PERSIST_FAILED，落盘草稿仍
     * 引用或有未解除的更新序号返回 SOURCE_STILL_REFERENCED，
     * 来源文件与引用都保留，调用方把来源引用恢复回内存并
     * 重新持久化，内存与磁盘不分叉。失败或取消的序号已解除
     * pending，不会让清理永久被拦。宁可缓存文件多留一会儿，
     * 不留指向已删文件的恢复引用。
     * 回调在状态锁内执行，必须快且不许反过来调用本 persister。
     * retrySourceUri 是派生字段（无哈希时等于 sourceUri），
     * 不是独立持久化字段；判定同时检查它，恢复引用口径与
     * 重试入口一致，哪天它变成独立字段也不会漏删。
     */
    suspend fun persistAndDeleteSource(
        sequence: Long,
        shots: List<CapturedShot>,
        shotId: String,
        onSourceSafeToDelete: () -> Unit,
    ): SourceCleanupResult = try {
        mutex.withLock {
            if (!persistLocked(sequence, shots)) {
                SourceCleanupResult.PERSIST_FAILED
            } else {
                synchronized(stateLock) {
                    val latest = lastPersistedShots
                    val persistedShot = latest?.firstOrNull { it.id == shotId }
                    val stillReferenced = latest == null ||
                        persistedShot?.sourceUri != null ||
                        persistedShot?.retrySourceUri != null
                    val newerSequencePending = pendingSequences
                        .any { it > lastPersistedSequence }
                    if (stillReferenced || newerSequencePending) {
                        SourceCleanupResult.SOURCE_STILL_REFERENCED
                    } else {
                        onSourceSafeToDelete()
                        SourceCleanupResult.DELETED
                    }
                }
            }
        }
    } catch (e: CancellationException) {
        resolveSequence(sequence)
        throw e
    }
}

/**
 * 导入门禁：带来源 Uri 的初始草稿确认落盘后才开始复制导入。
 * [persistSourceDraft] 必须走带 shot 校验的
 * IntakeDraftPersister.persistAndConfirmSourceReference，
 * 按实际落盘快照确认这一件仍带待导入的来源引用，不许只看
 * persist 的 Boolean——更新快照已移除这一件或清掉来源时
 * persist 仍返回 true，照常导入会在杀进程后无恢复引用。
 * 确认失败时不导入，调用 [onPersistFailed] 把这一件留在可重试
 * 状态并明示——先导入再补保存的话，复制中途进程被回收，
 * 重启没有来源引用可恢复，唯一原图可能就此失联。
 */
suspend fun <T> importAfterSourcePersisted(
    persistSourceDraft: suspend () -> Boolean,
    onPersistFailed: () -> Unit,
    import: suspend () -> T,
): T? {
    if (!persistSourceDraft()) {
        onPersistFailed()
        return null
    }
    return import()
}

/**
 * 恢复草稿与内存新输入按 id 合并：旧草稿顺序保留，同 id 以内存
 * 新状态为准，新输入追加在后。任一边都不整表覆盖另一边。
 */
fun mergeDraftShots(
    restored: List<CapturedShot>,
    current: List<CapturedShot>,
): List<CapturedShot> {
    val currentById = current.associateBy { it.id }
    val restoredIds = restored.map { it.id }.toSet()
    return restored.map { currentById[it.id] ?: it } +
        current.filter { it.id !in restoredIds }
}

/** 汇总提交结果：每件的去向与失败原因，失败件照片和识别结果保留可重试。 */
data class IntakeCommitResult(
    val pending: List<CapturedShot>,
    val failed: List<CapturedShot>,
)

/**
 * 整批撤销确认结果（Issue #239）：逐件报去向，不整批假报成功。
 * restoredIds 已回待确认队列且 Room 行已删；failedIds 没撤销成，
 * 还在衣橱里（或队列与衣橱各一份），可原样重试。
 */
data class BatchConfirmUndoResult(
    val restoredIds: List<String>,
    val failedIds: List<String>,
)

/**
 * 录入提交服务：汇总分流一律入待确认队列，17 页确认才写 Room。
 * 所有写操作失败都抛错或记入 failed，绝不先出队再写库。
 */
/**
 * 队列编辑合并：以落盘最新队列为准按 id 合并页面编辑。
 * 页面快照生成后新入队的件保留，已确认出队的件不回队列，
 * 编辑件的相对顺序（跳过）保留。整表快照不许无条件覆盖。
 */
fun mergePendingQueue(
    latest: List<PendingItem>,
    edited: List<PendingItem>,
    confirmedIds: Set<String>,
    deletedIds: Set<String> = emptySet(),
): List<PendingItem> {
    val latestById = latest.associateBy { it.id }
    val merged = edited
        .filter { it.id !in confirmedIds && it.id !in deletedIds }
        .map { item ->
            // 编辑件不在最新队列且未确认：可能是纠正新入队，保留；
            // 在最新队列的用编辑版（用户选择优先）。例外：落盘件封面是
            // 朋友改的（USER）而编辑快照不是时，旧快照不许把封面改回去
            // （Issue #271 封面保护），其余字段仍用编辑版。时间相等时
            // 以落盘队列为准，规则确定不靠运气。
            val latestItem = latestById[item.id]
            if (latestItem != null && latestItem.coverSource == ParamSource.USER &&
                (item.coverSource != ParamSource.USER ||
                    latestItem.coverEditedAt >= item.coverEditedAt &&
                        latestItem.photoHash != item.photoHash)
            ) {
                item.copy(
                    photos = latestItem.photos,
                    photoHash = latestItem.photoHash,
                    coverSource = ParamSource.USER,
                    coverEditedAt = latestItem.coverEditedAt,
                )
            } else {
                item
            }
        }
        .toMutableList()
    val mergedIds = merged.map { it.id }.toSet()
    // 已删除件不许从落盘队列复活（Issue #234 删除单件）：
    // 页面快照里没有它、落盘里还有它时，靠 deletedIds 区分删除与新入队。
    latest.filter { it.id !in mergedIds && it.id !in confirmedIds && it.id !in deletedIds }
        .forEach { merged += it }
    return merged
}

class IntakeService(
    private val itemRepository: ItemRepository,
    private val queueStore: IntakeQueueStore,
) {
    // 提交、确认、纠正、队列编辑与启动对账在 service 内串行：
    // 不依赖宿主调用方有没有持锁，两个入口并发也不会读改写交错。
    private val serviceMutex = Mutex()

    /**
     * 拍完汇总提交（Issue #300 分流口径）：识别结果一律进待确认
     * 队列并落盘，高置信也不直入库、到总览一键批量确认；
     * 识别失败的单列。提交状态登记见 ShotCommitState：已分流
     * 落定的旧草稿重提交只报去向，不再入队、不复活已确认件。
     * 旧版已直入库且提交中断的件凭 Room 证据认作已分流，
     * 不再补入队列造重复件。
     */
    suspend fun commitSummary(shots: List<CapturedShot>): IntakeCommitResult =
        serviceMutex.withLock { commitSummaryLocked(shots) }

    private suspend fun commitSummaryLocked(shots: List<CapturedShot>): IntakeCommitResult {
        // 照片哈希只做文件复用，不当单品唯一键：同一张照片可以录成两件。
        // 幂等靠 shot 自带 id：重试同一 shot 复用已生成的单品 id，不重复建行。
        // 提交状态先登记 COMMITTING 再写去向，全部落定后登记 COMMITTED：
        // 队列保存后、草稿清理前被杀，重启对账和旧草稿重提交都靠登记
        // 判断已分流，不复活已确认件、不覆盖纠正结果。
        val states = queueStore.loadCommitStates().toMutableMap()
        val submitting = shots.filter { it.status != ShotStatus.FAILED }
        var statesChanged = false
        for (shot in submitting) {
            if (states[shot.id] == null) {
                states[shot.id] = ShotCommitState.COMMITTING
                statesChanged = true
            }
        }
        if (statesChanged) queueStore.saveCommitStates(states)

        val queue = queueStore.loadPending().toMutableList()
        val queuedIds = queue.map { it.id }.toMutableSet()
        val pending = mutableListOf<CapturedShot>()
        val failed = mutableListOf<CapturedShot>()
        val divertedIds = mutableSetOf<String>()

        for (shot in shots) {
            val alreadyCommitted = states[shot.id] == ShotCommitState.COMMITTED
            when {
                shot.status == ShotStatus.FAILED -> failed += shot
                states[shot.id] == ShotCommitState.COMMITTING &&
                    shot.isHighConfidence &&
                    shot.recognition?.canConfirm == true &&
                    itemRepository.getItem(
                        shot.itemId?.takeIf { it.isNotBlank() }
                            ?: shot.recognition.itemId?.takeIf { it.isNotBlank() }
                            ?: "item-${shot.id}",
                    ) != null -> {
                    // 旧版直入库写库后、登记落定前被杀：单品已在
                    // Room，认作已分流，不补入队列造重复件，
                    // 也不再报待确认（Issue #300 历史对账）。
                    divertedIds += shot.id
                }
                else -> {
                    val recognition = shot.recognition
                    val pendingItem = recognition ?: PendingItem(
                        // 识别还没出结果：照片已落盘，先进队列等核对，不丢件。
                        id = "pending-${shot.id}",
                        name = shot.label,
                        aiLine = "识别还没完成，先核对三项",
                        confidencePercent = 0,
                        categoryLabel = "请选择品类",
                        uncertainFields = PendingField.entries.toSet(),
                        photoHash = shot.photoHash,
                        photoPath = shot.thumbPath,
                        lowConfidenceReason = "识别还没完成，请核对三项",
                        isDemoRecognition = true,
                    )
                    if (!alreadyCommitted && queuedIds.add(pendingItem.id)) {
                        // COMMITTING 续提交时队列里没有就补入队；已在队列的
                        // 保留队列里那份，用户已改的选择不被旧草稿覆盖。
                        // COMMITTED 的旧草稿不补入队，已确认出队的件不复活。
                        queue += pendingItem
                    }
                    // 回执只报真在队列里的件：已分流且已确认出队的
                    // 旧草稿重提交不再报待确认，汇总件数与队列一致。
                    if (pendingItem.id in queuedIds) {
                        pending += shot.copy(recognition = pendingItem)
                    }
                    divertedIds += shot.id
                }
            }
        }
        queueStore.savePending(queue)
        // 去向全部落定后才登记 COMMITTED。保存队列抛错时登记停在
        // COMMITTING，重提交按上面规则续完，不重复建行、不重复排队。
        var finalized = false
        for (id in divertedIds) {
            if (states[id] != ShotCommitState.COMMITTED) {
                states[id] = ShotCommitState.COMMITTED
                finalized = true
            }
        }
        if (finalized) queueStore.saveCommitStates(states)
        return IntakeCommitResult(pending, failed)
    }

    /**
     * 启动对账：草稿里已分流的件不再作为可提交输入恢复。
     * COMMITTED 直接剔除；COMMITTING 且去向已有证据（待确认队列里
     * 有这一件，或旧版直入库单品已在 Room）登记为 COMMITTED 后剔除；
     * COMMITTING 无证据保留，重提交时续完去向。没有登记但队列里
     * 已有这一件的旧草稿（登记机制上线前的中断）同样剔除并补登记。
     * 返回仍可继续录入的草稿，调用方把结果写回草稿文件。
     */
    suspend fun reconcileDraft(draft: List<CapturedShot>): List<CapturedShot> =
        serviceMutex.withLock { reconcileDraftLocked(draft) }

    private suspend fun reconcileDraftLocked(draft: List<CapturedShot>): List<CapturedShot> {
        if (draft.isEmpty()) return draft
        val states = queueStore.loadCommitStates().toMutableMap()
        // 队列文件损坏不挡草稿恢复：登记表仍能剔除已分流件，
        // 队列证据缺失时 COMMITTING 件保留待重提交续完。
        val queuedIds = runCatching { queueStore.loadPending() }
            .getOrDefault(emptyList()).map { it.id }.toSet()
        var statesChanged = false
        val kept = mutableListOf<CapturedShot>()
        for (shot in draft) {
            val pendingId = shot.recognition?.id ?: "pending-${shot.id}"
            val diverted = when (states[shot.id]) {
                ShotCommitState.COMMITTED -> true
                ShotCommitState.COMMITTING, null -> {
                    val inQueue = pendingId in queuedIds
                    val legacyItemId = shot.itemId?.takeIf { it.isNotBlank() }
                        ?: shot.recognition?.itemId?.takeIf { it.isNotBlank() }
                        ?: "item-${shot.id}"
                    val inRoom = shot.isHighConfidence &&
                        itemRepository.getItem(legacyItemId) != null
                    if (inQueue || inRoom) {
                        states[shot.id] = ShotCommitState.COMMITTED
                        statesChanged = true
                        true
                    } else {
                        false
                    }
                }
            }
            if (!diverted) kept += shot
        }
        if (statesChanged) queueStore.saveCommitStates(states)
        return kept
    }

    /**
     * Muse 结果包导入（Issue #220，契约 docs/MUSE-IMPORT-SPEC.md）。
     * 整包校验先行，任一项不过整包拒绝且零副作用；解析失败拿不到可信
     * 包身份，不写导入记录，改好同号重试照常整包校验。结果一律进待确认，
     * 高置信也不直入衣橱。落盘顺序先队列后导入记录：两文件之间被杀，
     * 续导按确定性 pendingId 采纳队列现件，不重复建、不覆盖朋友编辑。
     * 已排队件之后被确认或移除都算已处理，续导不复活。
     * [importPhoto] 由入口接线传 PhotoStore 三档落盘，本线不碰宿主。
     */
    suspend fun importMusePackage(
        bytes: ByteArray,
        importPhoto: (ByteArray) -> ImportedPhoto,
        now: Long = System.currentTimeMillis(),
        onProgress: (MuseImportProgress) -> Unit = {},
    ): MuseImportSummary = serviceMutex.withLock {
        importMusePackageLocked(bytes, importPhoto, now, onProgress)
    }

    private suspend fun importMusePackageLocked(
        bytes: ByteArray,
        importPhoto: (ByteArray) -> ImportedPhoto,
        now: Long,
        onProgress: (MuseImportProgress) -> Unit,
    ): MuseImportSummary {
        // 阶段一整包校验：总件数还不知道，只报阶段不报件数。
        onProgress(MuseImportProgress(stage = MuseImportStage.VALIDATING))
        val pkg = when (val result = parseMusePackage(bytes)) {
            is MusePackageResult.Failure -> return MuseImportSummary(
                packageId = null,
                state = MuseImportState.REJECTED,
                message = result.message,
            )
            is MusePackageResult.Success -> result.pkg
        }
        val total = pkg.items.size
        val records = queueStore.loadMuseImports().toMutableList()
        val existing = records.firstOrNull { it.packageId == pkg.packageId }
        if (existing != null && existing.state != MuseImportState.REJECTED &&
            existing.contentIdentity != pkg.checksumsSha256
        ) {
            return MuseImportSummary(
                packageId = pkg.packageId,
                state = MuseImportState.REJECTED,
                message = "这个包编号已经导入过别的内容，请重新出包再导入",
                totalItems = total,
            )
        }
        if (existing?.state == MuseImportState.COMPLETED) {
            return MuseImportSummary(
                packageId = pkg.packageId,
                state = MuseImportState.COMPLETED,
                queued = existing.queuedCount,
                skippedDuplicates = existing.skippedDuplicateCount,
                failed = existing.failedCount,
                alreadyImported = true,
                message = "这个标签包已经导入过了",
                totalItems = total,
            )
        }
        // 先记 started 再逐件处理，中途被杀靠记录续上。
        val baseRecord = existing?.takeIf { it.state != MuseImportState.REJECTED }
            ?: MuseImportRecord(
                packageId = pkg.packageId,
                contentIdentity = pkg.checksumsSha256,
                state = MuseImportState.STARTED,
                updatedAt = now,
            )
        if (existing == null || existing.state == MuseImportState.REJECTED) {
            records.removeAll { it.packageId == pkg.packageId }
            records += baseRecord
            queueStore.saveMuseImports(records)
        }

        val queue = queueStore.loadPending()
        val queuedIds = queue.map { it.id }.toSet()
        val removedIds = queueStore.loadMuseRemovedPendingIds()
        val knownHashes = (
            itemRepository.observeItems().first().mapNotNull { it.photoHash } +
                queue.mapNotNull { it.photoHash } +
                queueStore.loadDraft().mapNotNull { it.photoHash }
            ).toMutableSet()
        val outcomes = baseRecord.items.associateBy { it.itemId }.toMutableMap()
        val newPending = mutableListOf<PendingItem>()
        val failedIds = mutableListOf<String>()
        // 阶段二逐件导入：本轮计数与汇总的包累计口径分开报。
        var processed = 0
        var runQueued = 0
        var runSkipped = 0
        var runFailed = 0
        fun reportImporting() = onProgress(
            MuseImportProgress(
                stage = MuseImportStage.IMPORTING,
                processed = processed,
                total = total,
                queued = runQueued,
                skippedDuplicates = runSkipped,
                failed = runFailed,
            ),
        )
        reportImporting()

        for (item in pkg.items) {
            val previous = outcomes[item.id]
            if (previous?.outcome == MuseItemOutcome.QUEUED ||
                previous?.outcome == MuseItemOutcome.SKIPPED_DUPLICATE
            ) {
                // 续导跳过已处理件也算本轮已定结果，件数才对得上总件数。
                processed++
                reportImporting()
                continue
            }
            val pendingId = musePendingId(pkg, item)
            when {
                // 队列已落盘、记录没来得及更新就被杀：采纳现件，编辑不覆盖。
                // 已被朋友确认或移除的件有墓碑，同样算已处理不复活。
                pendingId in queuedIds || pendingId in removedIds ->
                    outcomes[item.id] = MuseImportItemRecord(
                    item.id, MuseItemOutcome.QUEUED, pendingId,
                )
                // 判重只按封面哈希（Issue #271）：角度图跨件共用不跳整件，
                // 封面相同才算同一件重复。knownHashes 只收各件封面。
                item.photoSha256 in knownHashes -> outcomes[item.id] =
                    MuseImportItemRecord(item.id, MuseItemOutcome.SKIPPED_DUPLICATE)
                else -> try {
                    // 全部角度图逐张落盘验哈希，任一张失败整件 FAILED 续导重试，
                    // 已落盘的哈希文件复用不重复存。
                    val importedByEntry = item.photos.associate { photo ->
                        val imported = importPhoto(photo.bytes)
                        require(imported.photoHash == photo.sha256) { "照片哈希对不上" }
                        photo.entry to imported
                    }
                    val coverImported = importedByEntry.getValue(item.photoEntry)
                    newPending += musePendingItem(
                        pkg, item, pendingId, coverImported, now,
                    )
                    knownHashes += item.photoSha256
                    outcomes[item.id] = MuseImportItemRecord(
                        item.id, MuseItemOutcome.QUEUED, pendingId,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    outcomes[item.id] = MuseImportItemRecord(
                        item.id,
                        MuseItemOutcome.FAILED,
                        failureReason = "这一件没存上，清出空间后重新导入这个包就能续上",
                    )
                    failedIds += item.id
                }
            }
            processed++
            when (outcomes[item.id]?.outcome) {
                MuseItemOutcome.QUEUED -> runQueued++
                MuseItemOutcome.SKIPPED_DUPLICATE -> runSkipped++
                MuseItemOutcome.FAILED -> runFailed++
                null -> Unit
            }
            reportImporting()
        }

        // 阶段三落盘收尾：队列和导入记录都写完才返回汇总，不提前宣称成功。
        onProgress(
            MuseImportProgress(
                stage = MuseImportStage.FINISHING,
                processed = processed,
                total = total,
                queued = runQueued,
                skippedDuplicates = runSkipped,
                failed = runFailed,
            ),
        )
        if (newPending.isNotEmpty()) {
            // 拿不准的件置顶，其余保持包内顺序；已有队列顺序不动。
            val sorted = newPending.sortedBy { it.confidencePercent }
            queueStore.savePending(sorted + queue)
        }
        val queuedCount = outcomes.values.count { it.outcome == MuseItemOutcome.QUEUED }
        val skippedCount = outcomes.values.count {
            it.outcome == MuseItemOutcome.SKIPPED_DUPLICATE
        }
        val failedCount = outcomes.values.count { it.outcome == MuseItemOutcome.FAILED }
        val state = if (failedCount > 0) {
            MuseImportState.PARTIAL
        } else {
            MuseImportState.COMPLETED
        }
        val record = baseRecord.copy(
            state = state,
            items = pkg.items.mapNotNull { outcomes[it.id] },
            queuedCount = queuedCount,
            skippedDuplicateCount = skippedCount,
            failedCount = failedCount,
            updatedAt = now,
        )
        records.removeAll { it.packageId == pkg.packageId }
        records += record
        queueStore.saveMuseImports(records)
        return MuseImportSummary(
            packageId = pkg.packageId,
            state = state,
            queued = queuedCount,
            skippedDuplicates = skippedCount,
            failed = failedCount,
            message = if (failedCount > 0) {
                "有 $failedCount 件没存上，清出空间后重新导入这个包就能续上"
            } else {
                null
            },
            failedItemIds = failedIds,
            totalItems = total,
            failures = pkg.items.mapNotNull { item ->
                val outcome = outcomes[item.id]
                if (outcome?.outcome == MuseItemOutcome.FAILED) {
                    MuseImportFailure(
                        itemId = item.id,
                        itemName = item.name,
                        reason = outcome.failureReason
                            ?: "这一件没存上，清出空间后重新导入这个包就能续上",
                    )
                } else {
                    null
                }
            },
        )
    }

    /**
     * 17 页确认入库：先写 Room，成功后才从队列移除并落盘。
     * 写库失败抛错，队列和用户已填选择原样保留。纠正件带 itemId，
     * 同 id 更新，不重复建行。
     */
    suspend fun confirmPending(item: PendingItem): WardrobeItem =
        serviceMutex.withLock { confirmPendingLocked(item) }

    private suspend fun confirmPendingLocked(rawItem: PendingItem): WardrobeItem {
        // 落盘队列里朋友改的封面（USER）优先于页面旧对象（Issue #271）。
        val queued = queueStore.loadPending().firstOrNull { it.id == rawItem.id }
        val item = if (queued != null && queued.coverSource == ParamSource.USER &&
            (rawItem.coverSource != ParamSource.USER ||
                queued.coverEditedAt >= rawItem.coverEditedAt &&
                    queued.photoHash != rawItem.photoHash)
        ) {
            rawItem.copy(
                photos = queued.photos,
                photoHash = queued.photoHash,
                coverSource = ParamSource.USER,
                coverEditedAt = queued.coverEditedAt,
                // 队列里换封面时已清空抠图（Issue #339），确认合并
                // 较新封面时一并带上，不让页面旧对象的旧抠图入库。
                cutoutHash = queued.cutoutHash,
                photoPath = queued.photoPath,
            )
        } else {
            rawItem
        }
        val wardrobeItem = item.toWardrobeItem()
            ?: throw IllegalStateException("品类、季节填完并有照片才能入库")
        // 先把单品 id 写回队列再写 Room：中途失败重试同 id 更新，不重复建行；
        // 写 Room 成功后才出队，失败时队列和已填选择原样保留。页面重试传的
        // 可能是旧对象，先复用队列里已落盘的 id，再用待确认 id 确定性派生。
        val queuedItemId = queueStore.loadPending()
            .firstOrNull { it.id == item.id }?.itemId
        val resolvedId = wardrobeItem.id.ifBlank { queuedItemId ?: "item-${item.id}" }
        val withId = wardrobeItem.copy(
            id = resolvedId,
            // 照片行绑定最终单品 id（Issue #271 终审），不带空 id 进仓库。
            photos = wardrobeItem.photos.map { it.copy(itemId = resolvedId) },
        )
        if (item.itemId != withId.id) {
            val queue = queueStore.loadPending().map {
                if (it.id == item.id) it.copy(itemId = withId.id) else it
            }
            queueStore.savePending(queue)
        }
        // 整批撤销确认是软删 Room 行（Issue #239）：重新确认时只清
        // 本件确定性 id、或队列件明示携带的纠正目标 id 那行的删除
        // 标记；不带目标 id 的件不复活别的已删单品。朋友确认纠正
        // 件即明示要留这件，撤销后原行已被删也能重新确认收敛。
        if (withId.id == "item-${item.id}" || withId.id == item.itemId) {
            itemRepository.restoreItem(withId.id)
        }
        val saved = itemRepository.upsertItem(withId)
        val queue = queueStore.loadPending().filterNot { it.id == item.id }
        queueStore.savePending(queue)
        return saved
    }

    /**
     * 整批撤销确认入库（Issue #239）：逐件先恢复待确认队列落盘，
     * 再删本批新建的 Room 行（软删进回收站，不真删行）；确认前
     * 就存在的纠正件原行保留，只回队列重新核对。
     * 队列落盘失败该件 Room 不动；Room 删除失败该件队列与衣橱各一份，
     * 记 failed 明示可重试。已在队列、Room 已无此行都算已撤销，
     * 重复调用不重复入队、不重复删，幂等。单件失败不拖整批。
     */
    suspend fun undoConfirmBatch(
        items: List<PendingItem>,
        confirmedSinceMillis: Long? = null,
    ): BatchConfirmUndoResult =
        serviceMutex.withLock {
            val restored = mutableListOf<String>()
            val failed = mutableListOf<String>()
            for (item in items.distinctBy { it.id }) {
                try {
                    val queue = queueStore.loadPending()
                    val queued = queue.firstOrNull { it.id == item.id }
                    val wardrobeId = item.itemId?.takeIf { it.isNotBlank() }
                        ?: queued?.itemId?.takeIf { it.isNotBlank() }
                        ?: "item-${item.id}"
                    if (queued == null) {
                        queueStore.savePending(queue + item.copy(itemId = wardrobeId))
                    }
                    val existing = itemRepository.getItem(wardrobeId)
                    // 只删本批新建的行：快照带 itemId 的是纠正件，
                    // 原行一律保留，只把件放回待确认重新核对，不靠
                    // 时间戳猜归属误删真实衣橱数据。快照无 itemId
                    // 的新件再用本批起始时间兜底：同 id 旧行不删；
                    // 没给本批起始时间时保守不删行。
                    val createdInBatch = existing != null &&
                        item.itemId.isNullOrBlank() &&
                        confirmedSinceMillis != null &&
                        existing.createdAt >= confirmedSinceMillis
                    if (createdInBatch) {
                        itemRepository.deleteItem(wardrobeId)
                        check(itemRepository.getItem(wardrobeId) == null) {
                            "衣橱里这件没删掉"
                        }
                    }
                    restored += item.id
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    failed += item.id
                }
            }
            BatchConfirmUndoResult(restoredIds = restored, failedIds = failed)
        }

    /** 纠正已入库件：放回待确认队首，确认时同 id 更新。 */
    suspend fun enqueueCorrection(item: PendingItem): List<PendingItem> =
        serviceMutex.withLock {
            val queue = queueStore.loadPending().filterNot { it.id == item.id }
            val next = listOf(item) + queue
            queueStore.savePending(next)
            next
        }

    /**
     * B 手动添加入队（Issue #299）：空表单件进同一待确认队列，
     * 与识别件同库同推荐。必须有照片，无哈希拒绝建件。去重：
     * 同一张照片已在队列返回那件打开继续填，已在衣橱
     * （[wardrobePhotoHashes] 含封面与角度图哈希）不建第二件。
     * 队列读改写在 service 互斥内，落盘后才报已入队。
     */
    suspend fun enqueueManual(
        item: PendingItem,
        wardrobePhotoHashes: Set<String>,
    ): ManualEnqueueResult = serviceMutex.withLock {
        val hash = item.photoHash
        require(!hash.isNullOrBlank()) { "手动添加必须先有一张照片" }
        if (hash in wardrobePhotoHashes) {
            return@withLock ManualEnqueueResult.AlreadyInWardrobe
        }
        val queue = queueStore.loadPending()
        val existing = pendingItemWithPhoto(queue, hash)
        if (existing != null) {
            return@withLock ManualEnqueueResult.AlreadyPending(queue, existing)
        }
        val next = queue + item
        queueStore.savePending(next)
        ManualEnqueueResult.Enqueued(next, item)
    }

    /**
     * 克隆草稿入队（Issue #339）：详情「复制一件」有意与原品共用
     * 照片哈希，不走手动添加的同照片去重；每次独立点击建一份
     * 新草稿，连点由页面忙状态拦同一次操作。草稿必须带克隆来源、
     * 不带确认目标 id，确认入库派生独立新 id，不更新原品。
     * 队列读改写在 service 互斥内，落盘后才报已入队；同 pending
     * id 重试返回队列里已有那件，不重复建草稿。
     */
    suspend fun enqueueClone(item: PendingItem): CloneEnqueueResult =
        serviceMutex.withLock {
            require(!item.cloneOfItemId.isNullOrBlank()) { "克隆草稿必须记来源单品" }
            require(item.itemId == null) { "克隆草稿不能带确认目标" }
            require(!item.photoHash.isNullOrBlank()) { "克隆草稿必须有照片" }
            val queue = queueStore.loadPending()
            queue.firstOrNull { it.id == item.id }?.let { existing ->
                return@withLock CloneEnqueueResult(queue, existing)
            }
            val next = queue + item
            queueStore.savePending(next)
            CloneEnqueueResult(next, item)
        }

    /** 队列编辑/跳过后落盘，顺序和选择都保留。 */
    suspend fun saveQueue(items: List<PendingItem>) {
        serviceMutex.withLock { queueStore.savePending(items) }
    }

    /**
     * 读队列也在 service 互斥内：与提交、确认、编辑串行，
     * 不读到写一半的队列，也不拿旧快照覆盖期间的新更新。
     */
    suspend fun loadQueue(): List<PendingItem> =
        serviceMutex.withLock { queueStore.loadPending() }

    /**
     * 队列原子编辑：互斥内以落盘最新队列为准读改写并返回落盘结果。
     * 页面编辑合并走这里，不在锁外 load 再 save，
     * 并发编辑不互相覆盖丢更新。[transform] 在锁内执行，必须快。
     */
    suspend fun editQueue(
        transform: (List<PendingItem>) -> List<PendingItem>,
    ): List<PendingItem> = serviceMutex.withLock {
        val next = transform(queueStore.loadPending())
        queueStore.savePending(next)
        next
    }

    companion object {
        fun newShotId(): String = "shot-${IdGenerator.newId()}"
    }
}

/** 确定性待确认 id：同包同件续导靠它对账，不重复建。 */
internal fun musePendingId(pkg: MusePackage, item: MusePackageItem): String =
    "pending-muse-${pkg.packageId.replace("-", "")}-${item.id}"

private val MUSE_CATEGORY_LABELS = mapOf(
    Category.TOP to "上衣",
    Category.BOTTOM to "下装",
    Category.DRESS to "连衣裙",
    Category.OUTERWEAR to "外套",
    Category.SHOES to "鞋子",
    Category.BAG to "包",
    Category.ACCESSORY to "配饰",
    Category.OTHER to "其他",
)

private val MUSE_SEASON_LABELS = mapOf(
    Season.SPRING to "春",
    Season.SUMMER to "夏",
    Season.AUTUMN to "秋",
    Season.WINTER to "冬",
)

/**
 * 包内一件转待确认件，按置信三档预填（门槛 0.9/0.7，用户裁决）：
 * 不低于 0.9 预填不标警告；0.7 到 0.9 预填标请核对；低于 0.7 身份层
 * 留空、参数清值，包里的猜测只在说明里作建议展示。来源只标 Muse
 * 标签包，不写已验证来源。朋友改过后来源记 USER，续导不覆盖队列现件。
 */
internal fun musePendingItem(
    pkg: MusePackage,
    item: MusePackageItem,
    pendingId: String,
    imported: ImportedPhoto,
    now: Long,
): PendingItem {
    fun conf(field: String): Double = item.confidence[field] ?: 0.5
    val nameConf = conf(TagParamField.NAME)
    val categoryConf = conf(TagParamField.CATEGORY)
    val seasonsConf = conf(TagParamField.SEASONS)
    val uncertainIdentity = buildSet {
        if (categoryConf < 0.9) add(PendingField.CATEGORY)
        if (nameConf < 0.9) add(PendingField.NAME)
        if (seasonsConf < 0.9) add(PendingField.SEASON)
    }
    val lowFields = item.confidence.filterValues { it < 0.7 }.keys
    var params = item.params
    for (field in lowFields) params = clearParamField(params, field)
    if (categoryConf < 0.7) params = params.copy(subcategory = null)
    val prefilledFields = item.confidence.filterValues { it >= 0.7 }.keys
    params = params.copy(
        confidence = item.confidence,
        uncertainFields = item.confidence.filterValues { it < 0.9 }.keys,
        source = prefilledFields.associateWith { ParamSource.MODEL },
        modelVersion = pkg.modelVersion,
        promptVersion = pkg.promptVersion,
        photoHash = item.photoSha256,
        lastRecognizedAt = now,
    )
    val category = item.category.takeIf { categoryConf >= 0.7 }
    val subcategory = params.subcategory
    val categoryLabel = when {
        category == null -> "请选择品类"
        subcategory != null -> "${MUSE_CATEGORY_LABELS[category]} · ${subcategory.label}"
        else -> MUSE_CATEGORY_LABELS.getValue(category)
    }
    val suggestion = buildList {
        if (nameConf < 0.7) add("名称可能是「${item.name}」")
        if (categoryConf < 0.7) add("品类可能是${MUSE_CATEGORY_LABELS[item.category]}")
        if (seasonsConf < 0.7) {
            add("季节可能是${item.seasons.joinToString("") { MUSE_SEASON_LABELS[it] ?: "" }}")
        }
    }
    val anyUncertain = item.confidence.values.any { it < 0.9 }
    val firstColor = params.secondaryColors.firstOrNull()
        ?.takeIf { conf(TagParamField.SECONDARY_COLORS) >= 0.7 }
    return PendingItem(
        id = pendingId,
        name = if (nameConf >= 0.7) item.name else "",
        aiLine = if (suggestion.isEmpty()) {
            "Muse 标签包：${item.name}"
        } else {
            "Muse 标签包建议：${suggestion.joinToString("，")}，请核对"
        },
        // 按全部字段最低置信排序：任一字段低于 0.7 的件置顶（契约置信节）。
        confidencePercent = ((item.confidence.values.minOrNull() ?: 0.5) * 100).toInt(),
        categoryLabel = categoryLabel,
        category = category,
        seasons = if (seasonsConf >= 0.7) item.seasons else emptySet(),
        uncertainFields = uncertainIdentity,
        photoHash = imported.photoHash,
        photoPath = imported.files[PhotoTier.LIST]?.absolutePath,
        photos = item.photos.map { photo ->
            PendingPhoto(
                hash = photo.sha256,
                sortOrder = photo.sortOrder,
                isCover = photo.isCover,
                caption = photo.caption,
                kind = photo.kind,
            )
        },
        coverSource = ParamSource.MODEL,
        coverEditedAt = now,
        lowConfidenceReason = if (anyUncertain) "Muse 标签有拿不准的字段，请核对" else null,
        isDemoRecognition = false,
        colorName = firstColor?.name,
        colorHex = firstColor?.hex,
        tagParams = params,
    )
}

/** 低于 0.7 的参数字段清值，只留不确定标记等朋友手填。 */
private fun clearParamField(params: ItemTagParams, field: String): ItemTagParams =
    when (field) {
        TagParamField.SUBCATEGORY -> params.copy(subcategory = null)
        TagParamField.SECONDARY_COLORS -> params.copy(secondaryColors = emptyList())
        TagParamField.COLOR_FAMILY -> params.copy(colorFamily = null)
        TagParamField.LIGHTNESS -> params.copy(lightness = null)
        TagParamField.TEMPERATURE -> params.copy(temperature = null)
        TagParamField.SATURATION -> params.copy(saturation = null)
        TagParamField.PATTERN -> params.copy(pattern = null)
        TagParamField.PATTERN_INTENSITY -> params.copy(patternIntensity = null)
        TagParamField.SILHOUETTE -> params.copy(silhouette = null)
        TagParamField.LENGTH -> params.copy(length = null)
        TagParamField.SLEEVE_LENGTH -> params.copy(sleeveLength = null)
        TagParamField.SLEEVE_SHAPE -> params.copy(sleeveShape = null)
        TagParamField.NECKLINE -> params.copy(neckline = null)
        TagParamField.WAISTLINE -> params.copy(waistline = null)
        TagParamField.BOTTOM_SHAPE -> params.copy(bottomShape = null)
        TagParamField.CLOSURE -> params.copy(closure = null)
        TagParamField.DETAILS -> params.copy(details = emptyList())
        TagParamField.SHOE_SHAPE -> params.copy(shoeShape = null)
        TagParamField.BAG_SHAPE -> params.copy(bagShape = null)
        TagParamField.BAG_SIZE -> params.copy(bagSize = null)
        TagParamField.MATERIAL_LOOK -> params.copy(materialLook = null)
        TagParamField.TEXTURE -> params.copy(texture = emptyList())
        TagParamField.THICKNESS -> params.copy(thickness = null)
        TagParamField.WARMTH -> params.copy(warmth = null)
        TagParamField.SHEERNESS -> params.copy(sheerness = null)
        TagParamField.TEMP_RANGE -> params.copy(tempRange = null)
        TagParamField.TRAITS -> params.copy(traits = emptyList())
        TagParamField.STYLE_TAGS -> params.copy(styleTags = emptyList())
        TagParamField.OCCASIONS -> params.copy(occasions = emptyList())
        TagParamField.FORMALITY -> params.copy(formality = null)
        TagParamField.PROMINENCE -> params.copy(prominence = null)
        TagParamField.LAYER_ROLES -> params.copy(layerRoles = emptyList())
        TagParamField.CAN_LAYER_INNER -> params.copy(canLayerInner = null)
        TagParamField.CAN_LAYER_OUTER -> params.copy(canLayerOuter = null)
        TagParamField.PAIRS_WITH_BOTTOM -> params.copy(pairsWithBottom = emptyList())
        TagParamField.PAIRS_WITH_TOP_LENGTH -> params.copy(pairsWithTopLength = emptyList())
        TagParamField.PAIRS_WITH_SHOES -> params.copy(pairsWithShoes = emptyList())
        TagParamField.CONFLICT_PATTERNS -> params.copy(conflictPatterns = emptyList())
        TagParamField.CONFLICT_COLOR_FAMILIES ->
            params.copy(conflictColorFamilies = emptyList())
        TagParamField.NEEDS_WAIST_DEFINITION -> params.copy(needsWaistDefinition = null)
        TagParamField.STYLING_TIPS -> params.copy(stylingTips = emptyList())
        else -> params
    }
