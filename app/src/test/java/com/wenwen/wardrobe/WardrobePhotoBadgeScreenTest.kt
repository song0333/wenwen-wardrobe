package com.wenwen.wardrobe

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.wenwen.wardrobe.domain.model.Category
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
}
