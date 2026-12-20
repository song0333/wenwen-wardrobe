package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.domain.model.PhotoKind
import com.wenwen.wardrobe.ui.flowedit.EditItemController
import com.wenwen.wardrobe.ui.flowedit.EditableItem
import com.wenwen.wardrobe.ui.flowedit.label
import com.wenwen.wardrobe.ui.flowedit.isPhotoGroupConflict
import com.wenwen.wardrobe.ui.flowedit.photoDisplayName
import com.wenwen.wardrobe.ui.flowedit.photoGroupSignature
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 20 编辑多图纯逻辑（Issue #270）：加删排序设封面改角度、撤销整组恢复。 */
class FlowEditMultiPhotoControllerTest {

    private fun photo(id: String, hash: String, cover: Boolean = false) = ItemPhoto(
        id = id, itemId = "item-1", photoHash = hash,
        sortOrder = 1000, isCover = cover,
    )

    private fun item(photos: List<ItemPhoto>) = EditableItem(
        id = "item-1",
        name = "黑色直筒裤",
        categoryLabel = "下装",
        seasonLabel = "秋季",
        photoHash = photos.firstOrNull { it.isCover }?.photoHash,
        hasPhoto = true,
        photos = photos,
        hasPhotos = true,
    )

    private fun threePhotos() = listOf(
        photo("p1", "hash-front", cover = true),
        photo("p2", "hash-side"),
        photo("p3", "hash-detail"),
    )

    @Test fun addPhotosAppendsWithoutStealingCover() {
        val controller = EditItemController(item(threePhotos()))
        assertEquals(2, controller.addPhotos(listOf("hash-a", "hash-b")))
        assertEquals(5, controller.item.photos.size)
        assertEquals("hash-front", controller.item.photoHash)
        assertTrue(controller.item.photosDirty)
        assertEquals(
            listOf(1000, 2000, 3000, 4000, 5000),
            controller.item.photos.map { it.sortOrder },
        )
    }

    @Test fun addPhotosSkipsDuplicatesAndCapsAtNine() {
        val controller = EditItemController(item(threePhotos()))
        assertEquals(0, controller.addPhotos(listOf("hash-side")))
        assertTrue(controller.message!!.contains("已经在这件里"))
        val many = (1..10).map { "hash-new-$it" }
        assertEquals(6, controller.addPhotos(many))
        assertEquals(9, controller.item.photos.size)
        assertTrue(controller.message!!.contains("超出 9 张"))
        assertEquals(0, controller.addPhotos(listOf("hash-more")))
        assertTrue(controller.message!!.contains("最多 9 张"))
    }

    @Test fun setCoverSyncsPhotoHashAndUndoRestoresGroup() {
        val controller = EditItemController(item(threePhotos()))
        assertTrue(controller.setCover("p2"))
        assertEquals("hash-side", controller.item.photoHash)
        assertEquals(1, controller.item.photos.count { it.isCover })
        assertTrue(controller.undo())
        assertEquals("hash-front", controller.item.photoHash)
        // 撤销照片改动必须整组回写，不能只改界面（Issue #270）。
        assertTrue(controller.item.photosDirty)
    }

    @Test fun removeCoverPromotesNextAndNamesIt() {
        val photos = threePhotos().map {
            if (it.id == "p2") it.copy(caption = "侧面") else it
        }
        val controller = EditItemController(item(photos))
        assertTrue(controller.removePhoto("p1"))
        assertEquals(listOf("p2", "p3"), controller.item.photos.map { it.id })
        assertTrue(controller.item.photos.first().isCover)
        assertEquals("hash-side", controller.item.photoHash)
        assertTrue(controller.message!!.contains("新封面是「侧面」"))
    }

    @Test fun removeLastPhotoBlocked() {
        val controller = EditItemController(
            item(listOf(photo("p1", "hash-front", cover = true))),
        )
        assertFalse(controller.removePhoto("p1"))
        assertEquals(1, controller.item.photos.size)
        assertTrue(controller.message!!.contains("最后一张照片不能删"))
        assertFalse(controller.canUndo)
    }

    @Test fun movePhotoReordersAndStopsAtEdges() {
        val controller = EditItemController(item(threePhotos()))
        assertFalse(controller.movePhoto("p1", -1))
        assertTrue(controller.message!!.contains("第一张"))
        assertTrue(controller.movePhoto("p3", -1))
        assertEquals(
            listOf("p1", "p3", "p2"), controller.item.photos.map { it.id },
        )
        assertEquals("hash-front", controller.item.photoHash)
    }

    @Test fun updateCaptionTrimsAndRejectsOverlong() {
        val controller = EditItemController(item(threePhotos()))
        assertTrue(controller.updateCaption("p2", "  侧面  ", PhotoKind.FLAT))
        val updated = controller.item.photos.first { it.id == "p2" }
        assertEquals("侧面", updated.caption)
        assertEquals(PhotoKind.FLAT, updated.kind)
        assertFalse(
            controller.updateCaption("p2", "字".repeat(31), PhotoKind.FLAT),
        )
        assertEquals(
            "侧面",
            controller.item.photos.first { it.id == "p2" }.caption,
        )
        assertTrue(controller.updateCaption("p2", " ", PhotoKind.UNKNOWN))
        assertEquals(
            null, controller.item.photos.first { it.id == "p2" }.caption,
        )
    }

    @Test fun replacePhotoOnlyReplacesCoverRow() {
        val controller = EditItemController(item(threePhotos()))
        controller.replacePhoto("hash-new-cover")
        assertEquals(
            listOf("hash-new-cover", "hash-side", "hash-detail"),
            controller.item.photos.map { it.photoHash },
        )
        assertEquals("hash-new-cover", controller.item.photoHash)
        // 新哈希已是角度图时改设它为封面，不产生重复行。
        controller.replacePhoto("hash-detail")
        assertEquals(3, controller.item.photos.size)
        assertEquals("hash-detail", controller.item.photoHash)
    }

    @Test fun edgeBranchesAreHonest() {
        val controller = EditItemController(item(threePhotos()))
        assertEquals(0, controller.addPhotos(emptyList()))
        assertTrue(controller.message!!.contains("还没选"))
        assertFalse(controller.setCover("p1"))
        assertTrue(controller.message!!.contains("已经是封面"))
        assertFalse(controller.setCover("missing"))
        assertFalse(controller.removePhoto("missing"))
        assertFalse(controller.movePhoto("missing", 1))
        assertFalse(controller.movePhoto("p3", 1))
        assertTrue(controller.message!!.contains("最后一张"))
        assertFalse(controller.updateCaption("missing", "侧面", PhotoKind.FLAT))
        assertTrue(controller.removePhoto("p3"))
        assertTrue(controller.message!!.contains("已删一张"))
        assertTrue(controller.undo())
        assertEquals(3, controller.item.photos.size)
    }

    @Test fun helpersCoverLabelsAndNames() {
        val photos = threePhotos()
        assertEquals("第 2 张", photoDisplayName(photos[1], photos))
        assertEquals(
            "「侧面」",
            photoDisplayName(
                photos[1].copy(caption = "侧面"), photos,
            ),
        )
        assertEquals("平面图", PhotoKind.FLAT.label())
        assertEquals("上身图", PhotoKind.WORN.label())
        assertEquals("细节图", PhotoKind.DETAIL.label())
        assertEquals("未标注", PhotoKind.UNKNOWN.label())
    }

    @Test fun renameDoesNotMarkPhotosDirty() {
        val controller = EditItemController(item(threePhotos()))
        assertTrue(controller.rename("黑色裤子"))
        assertFalse(controller.item.photosDirty)
    }

    @Test fun unknownPhotoOperationsAreHonestNoOps() {
        val photos = threePhotos().map {
            if (it.id == "p2") it.copy(caption = "侧面") else it
        }
        val controller = EditItemController(item(photos))
        assertEquals(0, controller.addPhotos(emptyList()))
        assertFalse(controller.removePhoto("missing"))
        assertEquals(3, controller.item.photos.size)
        assertFalse(controller.setCover("missing"))
        assertEquals("hash-front", controller.item.photoHash)
        assertFalse(controller.movePhoto("missing", 1))
        assertEquals(
            listOf("p1", "p2", "p3"),
            controller.item.photos.map { it.id },
        )
        assertFalse(
            controller.updateCaption("missing", "新说明", PhotoKind.DETAIL),
        )
        assertEquals("侧面", controller.item.photos[1].caption)
        assertFalse(controller.item.photosDirty)
    }

    @Test fun displayNameFallsBackToKindThenIndex() {
        val group = threePhotos().map {
            if (it.id == "p2") it.copy(caption = "侧面") else it
        }
        assertEquals("「侧面」", photoDisplayName(group[1], group))
        assertEquals("第 3 张", photoDisplayName(group[2], group))
        val outsider = photo("pz", "hash-z").copy(caption = "  ")
        assertEquals("这张", photoDisplayName(outsider, group))
        assertEquals("平面图", PhotoKind.FLAT.label())
        assertEquals("未标注", PhotoKind.UNKNOWN.label())
    }

    @Test fun photoGroupConflictWhenExternalChangeEmptiesGroup() {
        // 别处删空整组：基线非空、当前为空，旧快照不许写复活。
        val base = threePhotos()
        assertTrue(
            isPhotoGroupConflict(
                baseSignature = photoGroupSignature(base),
                currentGroup = emptyList(),
                photosToWrite = base,
                lastWrittenSignature = null,
            ),
        )
        // 别处改组（换封面）同样冲突。
        val external = base.map { it.copy(isCover = it.id == "p2") }
        assertTrue(
            isPhotoGroupConflict(
                baseSignature = photoGroupSignature(base),
                currentGroup = external,
                photosToWrite = base,
                lastWrittenSignature = null,
            ),
        )
    }

    @Test fun photoGroupNoConflictForFirstGroupAndOwnWrites() {
        val group = threePhotos()
        // 老单品基线与当前都为空，首次建组照常回写。
        assertFalse(
            isPhotoGroupConflict(
                baseSignature = photoGroupSignature(emptyList()),
                currentGroup = emptyList(),
                photosToWrite = group,
                lastWrittenSignature = null,
            ),
        )
        // 当前组就是本次要写的组，或本会话上一笔自己写的组，不冲突。
        assertFalse(
            isPhotoGroupConflict(
                baseSignature = photoGroupSignature(group.drop(1)),
                currentGroup = group,
                photosToWrite = group,
                lastWrittenSignature = null,
            ),
        )
        assertFalse(
            isPhotoGroupConflict(
                baseSignature = photoGroupSignature(group.drop(1)),
                currentGroup = group,
                photosToWrite = group.dropLast(1),
                lastWrittenSignature = photoGroupSignature(group),
            ),
        )
        // 无基线不判定；当前组与基线一致不冲突。
        assertFalse(
            isPhotoGroupConflict(null, emptyList(), group, null),
        )
        assertFalse(
            isPhotoGroupConflict(
                baseSignature = photoGroupSignature(group),
                currentGroup = group,
                photosToWrite = group.dropLast(1),
                lastWrittenSignature = null,
            ),
        )
    }
}
