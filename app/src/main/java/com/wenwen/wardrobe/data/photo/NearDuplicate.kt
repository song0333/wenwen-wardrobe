package com.wenwen.wardrobe.data.photo

import com.wenwen.wardrobe.domain.model.WardrobeItem
import java.io.File

/**
 * 近似图提示判定（Issue #337 片 2）：新图 pHash 与已有单品
 * 缩略图现算比对，近似返回日常话提示，没有返回 null。
 * 只提示不自动合并覆盖，继续录入生成新单品。
 */
fun nearDuplicateWarningFor(
    newThumb: File?,
    existingItems: List<WardrobeItem>,
    thumbFileFor: (String) -> File,
): String? {
    val newHash = newThumb?.let { perceptualHashOfFile(it) } ?: return null
    return existingItems
        .filter { it.deletedAt == null }
        .mapNotNull { item ->
            perceptualHashOfFile(thumbFileFor(item.photoHash))
                ?.let { item.name to PerceptualHash.hammingDistance(newHash, it) }
        }
        .filter { it.second <= PerceptualHash.NEAR_DUPLICATE_MAX_DISTANCE }
        .minByOrNull { it.second }
        ?.let {
            "可能和衣橱里的「${it.first}」是同一件，" +
                "继续录入会新建一件，不会覆盖它"
        }
}
