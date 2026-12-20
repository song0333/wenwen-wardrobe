package com.wenwen.wardrobe.ui.imports

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.ui.wardrobe.WardrobeFilter

/**
 * 06 录入页状态与纯逻辑。数据先模拟，接口形状按真服务预留：
 * 连拍不打断、批量逐张进度、必填标签不超过 3 个、低置信度进待确认、
 * 相机权限被拒时给相册批量替代入口、录满 30 件给完成反馈。
 */
enum class ImportEntry(val title: String, val line1: String, val line2: String) {
    BURST("连拍", "连续拍摄多件衣服", "快速批量录入"),
    ALBUM("相册批量", "从相册选择多张图片", "一次导入多件"),
    OUTFIT_PHOTO("拍今日穿搭", "拍下上身效果", "拍完逐件核对"),
    PENDING("待确认", "标签待核对", "确认后加入衣橱"),
}

sealed interface ImportUiState {
    data object Loading : ImportUiState

    /** 首次进入，一件还没录：进度为 0，先录常穿的，不用一次录完。 */
    data object Empty : ImportUiState

    data class Error(val message: String) : ImportUiState

    /** 相机权限被拒：说明用途，并给相册批量替代入口。 */
    data object CameraDenied : ImportUiState

    data class Content(
        val importedCount: Int,
        val pendingCount: Int = 0,
        /** 品类分布（Issue #237）：与衣橱筛选同一映射，点胶囊跳衣橱对应筛选。 */
        val categoryCounts: Map<WardrobeFilter, Int> = emptyMap(),
    ) : ImportUiState
}

class ImportController(
    importedCount: Int,
    pendingCount: Int = 0,
) {
    var importedCount: Int = importedCount.coerceAtLeast(0)
        private set
    var pendingCount: Int = pendingCount.coerceAtLeast(0)
        private set

    /** 批量处理进度：已处理 / 总数，未开始时为 null。 */
    var batchDone: Int? = null
        private set
    var batchTotal: Int = 0
        private set

    val targetCount: Int = TARGET_COUNT
    val percent: Int get() = (importedCount * 100 / TARGET_COUNT).coerceAtMost(100)
    val isComplete: Boolean get() = importedCount >= TARGET_COUNT

    /** 识别准确的直接入库，拿不准的进待确认并计数，不打断连拍。 */
    fun recordRecognized(confident: Boolean) {
        if (confident) importedCount++ else pendingCount++
    }

    /** 待确认核对通过一件：从待确认移到已录入。 */
    fun confirmPending(): Boolean {
        if (pendingCount == 0) return false
        pendingCount--
        importedCount++
        return true
    }

    fun startBatch(total: Int) {
        require(total > 0) { "批量总数必须大于 0" }
        batchTotal = total
        batchDone = 0
    }

    /** 逐张推进批量进度，返回是否全部处理完。 */
    fun advanceBatch(confident: Boolean): Boolean {
        val done = batchDone ?: return true
        if (done >= batchTotal) return true
        recordRecognized(confident)
        batchDone = done + 1
        return batchDone == batchTotal
    }

    companion object {
        const val TARGET_COUNT = 30

        /** 必填标签不超过 3 个，超了在界面先拦。 */
        const val MAX_REQUIRED_TAGS = 3

        fun validateRequiredTags(tags: List<String>): Boolean =
            tags.size <= MAX_REQUIRED_TAGS && tags.all { it.isNotBlank() } &&
                tags.distinct().size == tags.size
    }
}

/**
 * 品类分布计数（Issue #237）：复用衣橱筛选映射（裙装归下装、鞋包合并、
 * 其余归配饰），分布数字与点进衣橱看到的件数同一口径，不另写一套。
 */
fun categoryCountsOf(categories: List<Category>): Map<WardrobeFilter, Int> =
    WardrobeFilter.entries
        .filter { it != WardrobeFilter.ALL }
        .associateWith { filter ->
            categories.count { it in (filter.categories ?: emptySet()) }
        }

/** 设计图 06 演示数据：共 24 件，品类分布合计 24。 */
val demoImportState = ImportUiState.Content(
    importedCount = 24,
    pendingCount = 0,
    categoryCounts = mapOf(
        WardrobeFilter.TOP to 9,
        WardrobeFilter.BOTTOM to 6,
        WardrobeFilter.OUTERWEAR to 3,
        WardrobeFilter.SHOES_BAG to 4,
        WardrobeFilter.ACCESSORY to 2,
    ),
)
