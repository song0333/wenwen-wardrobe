package com.wenwen.wardrobe.data.tryon

import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.domain.model.PhotoKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 试穿选图口径（Issue #272）：封面必带、细节优先、超限截断明示。 */
class TryOnPhotoSelectionTest {

    private fun photo(
        id: String,
        hash: String,
        cover: Boolean = false,
        kind: PhotoKind = PhotoKind.UNKNOWN,
        sort: Int = 1000,
        caption: String? = null,
        deletedAt: Long? = null,
    ) = ItemPhoto(
        id = id, itemId = "i1", photoHash = hash, sortOrder = sort,
        isCover = cover, kind = kind, caption = caption, deletedAt = deletedAt,
    )

    private fun input(
        id: String,
        cover: String,
        photos: List<ItemPhoto>,
    ) = TryOnPhotoSelection.ItemInput(id, "单品$id", cover, photos)

    @Test
    fun coverPlusDetailPreferredOverWornAndFlat() {
        val result = TryOnPhotoSelection.select(
            listOf(
                input(
                    "1", "cover",
                    listOf(
                        photo("p1", "cover", cover = true, kind = PhotoKind.FLAT),
                        photo("p2", "worn", kind = PhotoKind.WORN, sort = 2000),
                        photo(
                            "p3", "detail", kind = PhotoKind.DETAIL,
                            sort = 3000, caption = "鞋底",
                        ),
                        photo("p4", "flat2", kind = PhotoKind.FLAT, sort = 4000),
                    ),
                ),
            ),
            maxItemPhotos = 5,
        )
        assertEquals(listOf("cover", "detail"), result.picks.map { it.photoHash })
        assertEquals("鞋底", result.picks[1].label)
        assertEquals(0, result.droppedDetailCount)
    }

    @Test
    fun coversFirstAndDetailsDroppedWhenOverLimit() {
        val items = (1..5).map { n ->
            input(
                "$n", "cover$n",
                listOf(
                    photo("c$n", "cover$n", cover = true),
                    photo("d$n", "detail$n", kind = PhotoKind.DETAIL, sort = 2000),
                ),
            )
        }
        val result = TryOnPhotoSelection.select(items, maxItemPhotos = 5)
        assertEquals(5, result.picks.size)
        assertTrue(result.picks.all { it.isCover })
        assertEquals(5, result.droppedDetailCount)
    }

    @Test
    fun deletedAndUnknownKindNotPickedAsDetail() {
        val result = TryOnPhotoSelection.select(
            listOf(
                input(
                    "1", "cover",
                    listOf(
                        photo("p1", "cover", cover = true),
                        photo(
                            "p2", "gone", kind = PhotoKind.DETAIL,
                            sort = 2000, deletedAt = 1L,
                        ),
                        photo("p3", "mystery", kind = PhotoKind.UNKNOWN, sort = 3000),
                    ),
                ),
            ),
            maxItemPhotos = 5,
        )
        assertEquals(listOf("cover"), result.picks.map { it.photoHash })
    }

    @Test
    fun wornLabelAndCoverCaptionAndDroppedCover() {
        val worn = TryOnPhotoSelection.select(
            listOf(
                input(
                    "1", "cover",
                    listOf(
                        photo(
                            "p1", "cover", cover = true,
                            caption = "平铺正面",
                        ),
                        photo("p2", "worn", kind = PhotoKind.WORN, sort = 2000),
                    ),
                ),
            ),
            maxItemPhotos = 5,
        )
        assertEquals("封面·平铺正面", worn.picks[0].label)
        assertEquals("上身图", worn.picks[1].label)
        val capped = TryOnPhotoSelection.select(
            (1..6).map { input("$it", "cover$it", emptyList()) },
            maxItemPhotos = 5,
        )
        assertEquals(5, capped.picks.size)
        assertEquals(1, capped.droppedCoverCount)
        val blank = TryOnPhotoSelection.select(
            listOf(input("1", "", emptyList())),
            maxItemPhotos = 5,
        )
        assertTrue(blank.picks.isEmpty())
    }

    @Test
    fun noPhotoGroupFallsBackToCoverHash() {
        val result = TryOnPhotoSelection.select(
            listOf(input("1", "cover", emptyList())),
            maxItemPhotos = 5,
        )
        assertEquals(listOf("cover"), result.picks.map { it.photoHash })
        assertEquals("封面", result.picks.single().label)
    }
}
