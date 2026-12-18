package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.flowedit.DEMO_FAVORITE_OUTFIT_IDS
import com.wenwen.wardrobe.ui.flowedit.DEMO_LIKE_OUTFIT_IDS
import com.wenwen.wardrobe.ui.flowedit.OutfitSessionStore
import com.wenwen.wardrobe.ui.flowedit.SessionItem
import com.wenwen.wardrobe.ui.flowedit.SessionOutfit
import com.wenwen.wardrobe.ui.flowedit.demoOutfitSessionStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Issue #132：收藏/喜欢引用已删单品只提示移除，不再进失效搭配页。 */
class MissingItemOutfitControllerTest {

    @Test fun deletedOrMissingItemMarksOutfit() {
        val store = OutfitSessionStore(
            items = listOf(
                SessionItem(id = "coat", name = "大衣"),
                SessionItem(id = "shirt", name = "衬衫", deletedAt = 1L),
            ),
            outfits = listOf(
                SessionOutfit(id = "ok", name = "完整套", itemIds = listOf("coat")),
                SessionOutfit(
                    id = "deleted", name = "含已删套",
                    itemIds = listOf("coat", "shirt"),
                ),
                SessionOutfit(
                    id = "missing", name = "含查不到套",
                    itemIds = listOf("coat", "gone"),
                ),
                SessionOutfit(
                    id = "gone-outfit", name = "已删套",
                    itemIds = listOf("coat"), deletedAt = 1L,
                ),
            ),
        )
        assertFalse(store.hasMissingItem("ok"))
        assertTrue(store.hasMissingItem("deleted"))
        assertTrue(store.hasMissingItem("missing"))
        assertTrue(store.hasMissingItem("gone-outfit"))
        assertTrue(store.hasMissingItem("unknown"))
        assertEquals(
            setOf("deleted", "missing"),
            store.missingItemOutfitIds(listOf("ok", "deleted", "missing")),
        )
    }

    @Test fun demoFavoriteAndLikeShareMissingOutfit() {
        val store = demoOutfitSessionStore()
        assertEquals(
            setOf("outfit-coat-commute"),
            store.missingItemOutfitIds(DEMO_FAVORITE_OUTFIT_IDS),
        )
        assertEquals(
            setOf("outfit-coat-commute"),
            store.missingItemOutfitIds(DEMO_LIKE_OUTFIT_IDS),
        )
    }
}
