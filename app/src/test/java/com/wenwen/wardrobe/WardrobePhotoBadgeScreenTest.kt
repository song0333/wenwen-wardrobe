package com.wenwen.wardrobe

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.ui.wardrobe.wardrobeUiState
import org.junit.Assert.assertEquals
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.wardrobe.WardrobeEntry
import com.wenwen.wardrobe.ui.wardrobe.WardrobeScreen
import com.wenwen.wardrobe.ui.wardrobe.WardrobeUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 02 衣橱多图张数角标（Issue #270）：多图显张数，单图不显。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class WardrobePhotoBadgeScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private fun entry(id: String, name: String, count: Int) = WardrobeEntry(
        id = id, name = name, colorName = "黑色", category = Category.BOTTOM,
        kind = GarmentKind.BOTTOM, photoHash = "hash-$id", photoCount = count,
    )

    @Test fun multiPhotoEntryShowsCountBadgeSingleDoesNot() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeScreen(
                    onNavigate = {},
                    state = WardrobeUiState.Content(
                        listOf(
                            entry("a", "黑色直筒裤", 4),
                            entry("b", "白色衬衫", 1),
                        ),
                    ),
                )
            }
        }
        composeRule.onNodeWithText("4 张").assertExists()
        composeRule.onNodeWithText("1 张").assertDoesNotExist()
    }
    @Test fun wardrobeUiStateMapsPhotoCounts() {
        val items = listOf(
            WardrobeItem(
                id = "a", name = "黑色直筒裤", category = Category.BOTTOM,
                photoHash = "hash-a",
            ),
            WardrobeItem(
                id = "b", name = "白色衬衫", category = Category.TOP,
                photoHash = "hash-b",
            ),
        )
        val state = wardrobeUiState(
            items, loadFailed = false, refreshing = false,
            photoCounts = mapOf("a" to 4),
        ) as WardrobeUiState.Content
        assertEquals(4, state.entries[0].photoCount)
        assertEquals(1, state.entries[1].photoCount)
        val warning = wardrobeUiState(
            items, loadFailed = true, refreshing = false,
            photoCounts = mapOf("b" to 2),
        ) as WardrobeUiState.Content
        assertEquals(2, warning.entries[1].photoCount)
        val refreshing = wardrobeUiState(
            items, loadFailed = false, refreshing = true,
            photoCounts = mapOf("a" to 3),
        ) as WardrobeUiState.Content
        assertEquals(3, refreshing.entries[0].photoCount)
    }
}
