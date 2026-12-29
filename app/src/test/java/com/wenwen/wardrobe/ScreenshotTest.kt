package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.ui.components.SharedComponentsShowcase
import com.wenwen.wardrobe.ui.components.AddEntryDrawerContent
import com.wenwen.wardrobe.ui.components.WenwenBottomBar
import com.wenwen.wardrobe.ui.components.PhotoCacheKey
import com.wenwen.wardrobe.ui.components.PhotoVariant
import com.wenwen.wardrobe.ui.components.SharedPhotoLoader
import com.wenwen.wardrobe.ui.detail.ComboSuggestion
import com.wenwen.wardrobe.ui.detail.ItemDetailData
import com.wenwen.wardrobe.ui.detail.ItemDetailScreen
import com.wenwen.wardrobe.ui.detail.ItemDetailUiState
import com.wenwen.wardrobe.ui.myoutfits.MyOutfitsScreen
import com.wenwen.wardrobe.ui.navigation.SavedOutfitSegment
import com.wenwen.wardrobe.ui.favorites.FavoriteItemThumb
import com.wenwen.wardrobe.ui.favorites.FavoriteOutfitEntry
import com.wenwen.wardrobe.ui.likes.LikesUiState
import com.wenwen.wardrobe.ui.likes.demoLikeEntries
import com.wenwen.wardrobe.ui.favorites.FavoritesUiState
import com.wenwen.wardrobe.ui.favorites.demoFavoriteEntries
import com.wenwen.wardrobe.ui.flowedit.DEMO_MISSING_ITEM_OUTFIT_ID
import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.domain.model.PhotoKind
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.ui.match.FanAction
import com.wenwen.wardrobe.ui.match.FanDirection
import com.wenwen.wardrobe.ui.match.FanMenuOverlay
import com.wenwen.wardrobe.ui.match.FanMenuState
import com.wenwen.wardrobe.ui.match.MatchController
import com.wenwen.wardrobe.ui.match.MatchScreen
import com.wenwen.wardrobe.ui.match.MatchSlot
import com.wenwen.wardrobe.ui.match.MatchUiState
import com.wenwen.wardrobe.ui.match.SaveOutfitResult
import com.wenwen.wardrobe.ui.match.demoMatchController
import com.wenwen.wardrobe.ui.match.toMatchItem
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.navigation.toDetailData
import com.wenwen.wardrobe.ui.navigation.WenwenShell
import com.wenwen.wardrobe.ui.navigation.TodayRouteContent
import com.wenwen.wardrobe.ui.today.demoTodayOutfits
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Waistline
import com.wenwen.wardrobe.domain.model.Subcategory
import com.wenwen.wardrobe.domain.model.StyleTag
import com.wenwen.wardrobe.domain.model.Silhouette
import com.wenwen.wardrobe.domain.model.Pattern
import com.wenwen.wardrobe.domain.model.Occasion
import com.wenwen.wardrobe.domain.model.MaterialLook
import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.domain.model.ColorFamily
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.ui.flowedit.EditItemScreen
import com.wenwen.wardrobe.ui.flowedit.EditUiState
import com.wenwen.wardrobe.ui.flowedit.EditableItem
import com.wenwen.wardrobe.ui.flowimport.demoPendingParams
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.today.TodayItem
import com.wenwen.wardrobe.ui.today.TodayOutfit
import com.wenwen.wardrobe.ui.wardrobe.WardrobeBottomBarController
import com.wenwen.wardrobe.ui.wardrobe.WardrobeBottomBarState
import com.wenwen.wardrobe.ui.wardrobe.WardrobeEntry
import com.wenwen.wardrobe.ui.wardrobe.WardrobeFilter
import com.wenwen.wardrobe.ui.category.CategoryDetailScreen
import com.wenwen.wardrobe.ui.category.WardrobeCategory
import com.wenwen.wardrobe.ui.category.demoCategoryItems
import com.wenwen.wardrobe.ui.category.wardrobeCategoryCounts
import com.wenwen.wardrobe.ui.wardrobe.WardrobeFilterDrawerContent
import com.wenwen.wardrobe.ui.wardrobe.WardrobeParamFilter
import com.wenwen.wardrobe.ui.wardrobe.WardrobeSort
import com.wenwen.wardrobe.ui.wardrobe.WardrobeScreen
import com.wenwen.wardrobe.ui.tagparams.ParamOptionSheet
import com.wenwen.wardrobe.ui.tagparams.ParamOptionSheetContent
import com.wenwen.wardrobe.ui.tagparams.paramSpec
import com.wenwen.wardrobe.ui.wardrobe.WardrobeUiState
import com.wenwen.wardrobe.ui.wardrobe.demoWardrobeEntries
import com.wenwen.wardrobe.ui.navigation.WenwenApp
import com.wenwen.wardrobe.data.tryon.SecretCipher
import com.wenwen.wardrobe.data.tryon.TryOnConfigImport
import com.wenwen.wardrobe.data.tryon.TryOnSemiAuto
import com.wenwen.wardrobe.data.tryon.TryOnQueueStore
import com.wenwen.wardrobe.data.tryon.TryOnPagePhase
import com.wenwen.wardrobe.data.tryon.TryOnPageState
import com.wenwen.wardrobe.data.tryon.TryOnRemoteRecord
import com.wenwen.wardrobe.data.tryon.TryOnRemoteState
import com.wenwen.wardrobe.data.tryon.TryOnSemiAutoStore
import com.wenwen.wardrobe.ui.settingsdetail.AboutSettingsScreen
import com.wenwen.wardrobe.ui.settingsdetail.BackupSettingsScreen
import com.wenwen.wardrobe.ui.settingsdetail.PrivacySettingsScreen
import com.wenwen.wardrobe.ui.settingsdetail.SettingsDetailState
import com.wenwen.wardrobe.ui.settingsdetail.ThemeSettingsScreen
import com.wenwen.wardrobe.ui.settingsdetail.TryOnSettingsScreen
import com.wenwen.wardrobe.ui.settingsdetail.UpdateChangelogScreen
import com.wenwen.wardrobe.ui.settingsdetail.UpdateSettingsScreen
import com.wenwen.wardrobe.ui.settingsdetail.demoSettingsDetailState
import com.wenwen.wardrobe.ui.settingsdetail.UpdatePhase
import com.wenwen.wardrobe.ui.tryon.TryOnConsentScreenshotContent
import com.wenwen.wardrobe.ui.tryon.TryOnNotificationAskScreenshotContent
import com.wenwen.wardrobe.ui.notice.TopNoticeController
import com.wenwen.wardrobe.ui.notice.TopNoticeHost
import com.wenwen.wardrobe.ui.notice.TopNoticeKind
import com.wenwen.wardrobe.ui.tryon.TryOnGenerationState
import com.wenwen.wardrobe.ui.tryon.TryOnOptimisticState
import com.wenwen.wardrobe.ui.tryon.TryOnImportConfirmDialog
import com.wenwen.wardrobe.ui.tryon.TryOnImportFailureDialog
import com.wenwen.wardrobe.ui.tryon.TryOnQueueConfigCard
import com.wenwen.wardrobe.ui.tryon.TryOnQrScanScreenshotContent
import com.wenwen.wardrobe.ui.tryon.TryOnShortCodeScreenshotContent
import com.wenwen.wardrobe.ui.tryon.TryOnSemiAutoController
import com.wenwen.wardrobe.ui.tryon.TryOnScreen
import com.wenwen.wardrobe.ui.tryon.TryOnUiState
import com.wenwen.wardrobe.ui.shuffle.ShuffleController
import com.wenwen.wardrobe.ui.shuffle.ShuffleScreen
import com.wenwen.wardrobe.ui.shuffle.ShuffleUiState
import com.wenwen.wardrobe.ui.shuffle.demoShuffleOutfits
import com.wenwen.wardrobe.ui.flowselector.ItemSelectorScreen
import com.wenwen.wardrobe.ui.flowselector.SelectorUiState
import com.wenwen.wardrobe.ui.flowselector.selectorFiltersFor
import com.wenwen.wardrobe.ui.flowselector.toSelectorItem
import com.wenwen.wardrobe.ui.settings.SettingsScreen
import com.wenwen.wardrobe.ui.settings.SettingsScreenshotFixture
import com.wenwen.wardrobe.ui.flowimport.CaptureFlowScreen
import com.wenwen.wardrobe.ui.flowimport.demoCaptureNearDuplicateState
import com.wenwen.wardrobe.ui.flowimport.demoCaptureQualityWarningState
import com.wenwen.wardrobe.ui.flowimport.demoCaptureState
import com.wenwen.wardrobe.ui.flowimport.demoPendingMultiState
import com.wenwen.wardrobe.ui.flowimport.demoPendingState
import com.wenwen.wardrobe.ui.flowimport.PendingConfirmScreen
import com.wenwen.wardrobe.ui.flowimport.PhotoCropRotateContent
import com.wenwen.wardrobe.ui.flowimport.PendingUiState
import com.wenwen.wardrobe.ui.flowimport.CaptureSource
import com.wenwen.wardrobe.data.photo.ImportedPhoto
import com.wenwen.wardrobe.ui.flowimport.MockClothingRecognizer
import com.wenwen.wardrobe.data.photo.PhotoTier
import com.wenwen.wardrobe.ui.flowimport.manualPendingItem
import com.wenwen.wardrobe.ui.flowimport.MuseImportFailure
import com.wenwen.wardrobe.ui.flowimport.MuseImportState
import com.wenwen.wardrobe.ui.flowimport.MuseImportSummary
import com.wenwen.wardrobe.ui.imports.ImportScreen
import com.wenwen.wardrobe.ui.imports.ImportUiState
import com.wenwen.wardrobe.ui.imports.demoImportState
import com.wenwen.wardrobe.ui.style.StyleScreen
import com.wenwen.wardrobe.ui.style.StyleUiState
import com.wenwen.wardrobe.ui.style.demoStyleProfile
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.update.UpdateDialog
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 截图测试：所有页面固定 361x800 视口（w361dp-h800dp），亮暗双份，不截全页长图。
 * scaffold 是今日页完整页面加底栏，components 是共享组件展示，同样包满 361x800。
 * 今日页和衣橱页的内容、空、加载、失败状态分开截，全部同一视口。
 * 衣橱页内容态从 App 点衣橱 Tab 截，搜索无结果单独截。
 * 基准图尺寸必须为 361x800，规范见 docs/ENGINEERING-SPECS.md 固定视口节。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [ScreenshotBaselineEnvironment.SDK],
    qualifiers = ScreenshotBaselineEnvironment.QUALIFIERS,
    fontScale = ScreenshotBaselineEnvironment.FONT_SCALE,
)
class ScreenshotTest {
    @get:Rule val composeRule = createComposeRule()

    // Issue #387：渲染前固定并断言冻结环境，漂移先红不静默改图。
    @Before fun pinScreenshotEnvironment() = ScreenshotBaselineEnvironment.pinAndAssert()

    @After fun restoreScreenshotEnvironment() = ScreenshotBaselineEnvironment.restore()

    private fun capture(filePath: String) {
        // 顶部浮层兜底 Popup 会建第二根，截图取主根。
        composeRule.onAllNodes(androidx.compose.ui.test.isRoot())[0].captureRoboImage(
            filePath = filePath,
            roborazziOptions = RoborazziOptions(
                compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0f),
            ),
        )
    }

    @Test fun scaffoldLight() {
        composeRule.setContent { WenwenWardrobeTheme(darkTheme = false) { WenwenApp(demoSession = true, dateLine = ScreenshotBaselineEnvironment.SCAFFOLD_DATE_LINE) } }
        capture("src/test/screenshots/scaffold-light.png")
    }

    @Test fun scaffoldDark() {
        composeRule.setContent { WenwenWardrobeTheme(darkTheme = true) { WenwenApp(demoSession = true, dateLine = ScreenshotBaselineEnvironment.SCAFFOLD_DATE_LINE) } }
        capture("src/test/screenshots/scaffold-dark.png")
    }

    @Test fun itemDetailLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { ItemDetailScreen(onBack = {}, onNavigate = {}, initialState = ItemDetailUiState.Content(ItemDetailData()), isDemo = true) }
        }
        capture("src/test/screenshots/item-detail-light.png")
    }

    @Test fun itemDetailDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { ItemDetailScreen(onBack = {}, onNavigate = {}, initialState = ItemDetailUiState.Content(ItemDetailData()), isDemo = true) }
        }
        capture("src/test/screenshots/item-detail-dark.png")
    }

    // Issue #239：详情真实态大图真照片、常搭已保存搭配真数据，无演示徽标。
    @Test fun itemDetailRealLight() {
        setItemDetailReal(darkTheme = false)
        capture("src/test/screenshots/item-detail-real-light.png")
    }

    @Test fun itemDetailRealDark() {
        setItemDetailReal(darkTheme = true)
        capture("src/test/screenshots/item-detail-real-dark.png")
    }

    // 方案 A 展开态：滚动到更多参数并展开，361x800 亮暗证据。
    @Test fun itemDetailRealExpandedLight() {
        setItemDetailReal(darkTheme = false)
        composeRule.onNodeWithContentDescription("展开更多参数")
            .performScrollTo().performClick()
        capture("src/test/screenshots/item-detail-real-expanded-light.png")
    }

    @Test fun itemDetailRealExpandedDark() {
        setItemDetailReal(darkTheme = true)
        composeRule.onNodeWithContentDescription("展开更多参数")
            .performScrollTo().performClick()
        capture("src/test/screenshots/item-detail-real-expanded-dark.png")
    }

    private fun setItemDetailReal(darkTheme: Boolean) {
        val photoFile = java.io.File.createTempFile("detail-real-shot", ".png")
        val bitmap = android.graphics.Bitmap.createBitmap(
            240, 300, android.graphics.Bitmap.Config.ARGB_8888,
        )
        bitmap.eraseColor(android.graphics.Color.rgb(185, 138, 94))
        photoFile.outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                ItemDetailScreen(
                    onBack = {}, onNavigate = {},
                    initialState = ItemDetailUiState.Content(
                        // 方案 A：真实单品映射出核心表格与更多参数。
                        WardrobeItem(
                            id = "real-pants", name = "黑色直筒裤",
                            category = Category.BOTTOM, colorName = "黑色",
                            seasons = listOf(Season.SPRING, Season.AUTUMN),
                            photoHash = "hash-coat",
                            tagParams = ItemTagParams(
                                subcategory = Subcategory.TROUSERS,
                                silhouette = Silhouette.STRAIGHT,
                                pattern = Pattern.SOLID,
                                waistline = Waistline.HIGH_WAIST,
                                materialLook = MaterialLook.COTTON,
                                warmth = 2,
                                styleTags = listOf(StyleTag.COMMUTE),
                                occasions = listOf(Occasion.WORK, Occasion.DAILY),
                            ),
                        ).toDetailData().copy(
                            combos = listOf(
                                ComboSuggestion(
                                    label = "周末搭配", outfitId = "o1",
                                    photoHashA = "hash-coat", isFavorite = true,
                                ),
                            ),
                        ),
                    ),
                    isDemo = false,
                    photoFileFor = { hash ->
                        if (hash == "hash-coat") photoFile else null
                    },
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription("黑色直筒裤")
                .fetchSemanticsNodes().isNotEmpty()
        }
    }


    // Issue #270：详情多图轮播、编辑角度图条、衣橱张数角标，361x800 亮暗。
    private fun multiPhotoFiles(): Map<String, java.io.File> {
        fun file(r: Int, g: Int, b: Int): java.io.File {
            val f = java.io.File.createTempFile("multi-shot", ".png")
            val bitmap = android.graphics.Bitmap.createBitmap(
                240, 300, android.graphics.Bitmap.Config.ARGB_8888,
            )
            bitmap.eraseColor(android.graphics.Color.rgb(r, g, b))
            f.outputStream().use {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            return f
        }
        return mapOf(
            "hash-front" to file(185, 138, 94),
            "hash-side" to file(120, 140, 160),
            "hash-detail" to file(90, 90, 90),
        )
    }

    private fun multiPhotos() = listOf(
        ItemPhoto(
            id = "p1", itemId = "real-pants", photoHash = "hash-front",
            sortOrder = 1000, isCover = true, caption = "平铺正面",
            kind = PhotoKind.FLAT,
        ),
        ItemPhoto(
            id = "p2", itemId = "real-pants", photoHash = "hash-side",
            sortOrder = 2000, caption = "侧面", kind = PhotoKind.FLAT,
        ),
        ItemPhoto(
            id = "p3", itemId = "real-pants", photoHash = "hash-detail",
            sortOrder = 3000, caption = "细节", kind = PhotoKind.DETAIL,
        ),
    )

    private fun setItemDetailMulti(darkTheme: Boolean) {
        val files = multiPhotoFiles()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                ItemDetailScreen(
                    onBack = {}, onNavigate = {},
                    initialState = ItemDetailUiState.Content(
                        WardrobeItem(
                            id = "real-pants", name = "黑色直筒裤",
                            category = Category.BOTTOM, colorName = "黑色",
                            seasons = listOf(Season.SPRING, Season.AUTUMN),
                            photoHash = "hash-front",
                        ).toDetailData().copy(photos = multiPhotos()),
                    ),
                    isDemo = false,
                    photoFileFor = { hash -> files[hash] },
                    onSetCoverPhoto = {},
                    onRemovePhoto = { null },
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("1/3").fetchSemanticsNodes().isNotEmpty()
        }
    }

    // Issue #314：详情删单品确认框与已删除撤销态亮暗证据，
    // 弹窗按内容 wrap 不进 361x800 基准目录，与 privacy 弹窗同口径。
    @Test fun detailDeleteConfirmLight() {
        setDetailDeleteConfirm(darkTheme = false)
        captureDialog("../docs/pr-evidence/detail-delete-confirm-light.png")
    }

    @Test fun detailDeleteConfirmDark() {
        setDetailDeleteConfirm(darkTheme = true)
        captureDialog("../docs/pr-evidence/detail-delete-confirm-dark.png")
    }

    private fun setDetailDeleteConfirm(darkTheme: Boolean) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                ItemDetailScreen(
                    onBack = {}, onNavigate = {},
                    initialState = ItemDetailUiState.Content(ItemDetailData()),
                    isDemo = true,
                )
            }
        }
        composeRule.onNodeWithContentDescription("更多").performClick()
        composeRule.onNodeWithContentDescription("删除单品").performClick()
        composeRule.onNodeWithText("删除后可撤销", substring = true)
            .assertIsDisplayed()
    }

    @Test fun detailDeletedUndoLight() {
        setDetailDeletedUndo(darkTheme = false)
        capture("../docs/pr-evidence/detail-deleted-undo-light.png")
    }

    @Test fun detailDeletedUndoDark() {
        setDetailDeletedUndo(darkTheme = true)
        capture("../docs/pr-evidence/detail-deleted-undo-dark.png")
    }

    private fun setDetailDeletedUndo(darkTheme: Boolean) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                ItemDetailScreen(
                    onBack = {}, onNavigate = {},
                    initialState = ItemDetailUiState.Content(ItemDetailData()),
                    isDemo = true,
                )
            }
        }
        composeRule.onNodeWithContentDescription("更多").performClick()
        composeRule.onNodeWithContentDescription("删除单品").performClick()
        composeRule.onNodeWithText("删除").performClick()
        composeRule.onNodeWithText("已删除", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText("撤销删除").assertIsDisplayed()
    }

    // Issue #339：详情更多菜单「复制一件」亮暗证据，菜单展开态
    // 不进 361x800 基准目录，与删单品确认框同口径只作 PR 证据。
    @Test fun detailCloneMenuLight() {
        setDetailCloneMenu(darkTheme = false)
        capture("../docs/pr-evidence/detail-clone-menu-light.png")
    }

    @Test fun detailCloneMenuDark() {
        setDetailCloneMenu(darkTheme = true)
        capture("../docs/pr-evidence/detail-clone-menu-dark.png")
    }

    private fun setDetailCloneMenu(darkTheme: Boolean) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                ItemDetailScreen(
                    onBack = {}, onNavigate = {},
                    initialState = ItemDetailUiState.Content(ItemDetailData()),
                    isDemo = false,
                    onClone = { true },
                )
            }
        }
        composeRule.onNodeWithContentDescription("更多").performClick()
        composeRule.onNodeWithContentDescription("复制一件").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("删除单品").assertIsDisplayed()
    }

    @Test fun itemDetailMultiLight() {
        setItemDetailMulti(darkTheme = false)
        capture("src/test/screenshots/item-detail-multi-light.png")
    }

    @Test fun itemDetailMultiDark() {
        setItemDetailMulti(darkTheme = true)
        capture("src/test/screenshots/item-detail-multi-dark.png")
    }

    private fun setEditItemMulti(darkTheme: Boolean) {
        val files = multiPhotoFiles()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                EditItemScreen(
                    onBack = {},
                    initialState = EditUiState.Content(
                        EditableItem(
                            id = "real-pants",
                            name = "黑色直筒裤",
                            categoryLabel = "下装 · 直筒裤",
                            seasonLabel = "春季、秋季",
                            photoLabel = "已录入照片",
                            category = Category.BOTTOM,
                            seasons = setOf(Season.SPRING, Season.AUTUMN),
                            photoHash = "hash-front",
                            hasPhoto = true,
                            photos = multiPhotos(),
                            hasPhotos = true,
                        ),
                    ),
                    photoFileFor = { hash -> files[hash] },
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("3/9 张，长按照片可设封面")
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun editItemMultiLight() {
        setEditItemMulti(darkTheme = false)
        capture("src/test/screenshots/edit-item-multi-light.png")
    }

    @Test fun editItemMultiDark() {
        setEditItemMulti(darkTheme = true)
        capture("src/test/screenshots/edit-item-multi-dark.png")
    }

    private fun setWardrobeBadge(darkTheme: Boolean) {
        val entries = demoWardrobeEntries.mapIndexed { index, entry ->
            if (index == 0) entry.copy(photoCount = 4) else entry
        }
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                Scaffold(
                    bottomBar = {
                        WenwenBottomBar(
                            selectedTab = WenwenRoute.Wardrobe, onSelectTab = {},
                        )
                    },
                ) { padding ->
                    WardrobeScreen(
                        onNavigate = {},
                        state = WardrobeUiState.Content(entries),
                        isDemo = true,
                        modifier = Modifier.padding(padding),
                    )
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("4 张").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun wardrobeBadgeLight() {
        setWardrobeBadge(darkTheme = false)
        capture("src/test/screenshots/wardrobe-badge-light.png")
    }

    @Test fun wardrobeBadgeDark() {
        setWardrobeBadge(darkTheme = true)
        capture("src/test/screenshots/wardrobe-badge-dark.png")
    }


    /** 我的搭配合并页截图入口（Issue #294）：双分段同一页面。 */
    @Composable
    private fun MyOutfitsShot(
        segment: SavedOutfitSegment,
        favoritesState: FavoritesUiState =
            FavoritesUiState.Content(demoFavoriteEntries),
        likesState: LikesUiState = LikesUiState.Content(demoLikeEntries),
        isDemo: Boolean = true,
        photoFileFor: (String) -> java.io.File? = { null },
    ) {
        MyOutfitsScreen(
            segment = segment,
            onSegmentChange = {},
            onBack = {},
            onNavigate = {},
            favoritesState = favoritesState,
            likesState = likesState,
            onRemoveFavorite = {},
            onRemoveLike = {},
            onOpenFavorite = {},
            onOpenLike = {},
            onRetryFavorites = {},
            onRetryLikes = {},
            onUndoRemoveFavorite = {},
            onUndoRemoveLike = {},
            isDemo = isDemo,
            photoFileFor = photoFileFor,
        )
    }

    @Test fun likesLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { MyOutfitsShot(SavedOutfitSegment.Likes) }
        }
        capture("src/test/screenshots/likes-light.png")
    }

    @Test fun likesDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { MyOutfitsShot(SavedOutfitSegment.Likes) }
        }
        capture("src/test/screenshots/likes-dark.png")
    }


    // 收藏内容态基准显式注入演示条目（Issue #167）：生产宿主已接 Room
    // 真实收藏，截图基准仍是同一套演示卡加演示徽标，定义不变。
    @Test fun favoritesLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
MyOutfitsShot(SavedOutfitSegment.Favorites)
            }
        }
        capture("src/test/screenshots/favorites-light.png")
    }

    @Test fun favoritesDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
MyOutfitsShot(SavedOutfitSegment.Favorites)
            }
        }
        capture("src/test/screenshots/favorites-dark.png")
    }

    /** 生产真实态（Issue #167）：真实搭配名和照片、无演示徽标，缺图占位。 */
    private fun setFavoritesReal(darkTheme: Boolean) {
        val photoFile = java.io.File.createTempFile("favorites-real-shot", ".png")
        val bitmap = android.graphics.Bitmap.createBitmap(
            240, 300, android.graphics.Bitmap.Config.ARGB_8888,
        )
        bitmap.eraseColor(android.graphics.Color.rgb(185, 138, 94))
        photoFile.outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        val entries = listOf(
            FavoriteOutfitEntry(
                id = "real-fav-1",
                name = "我的搭配",
                dateLabel = "12月19日",
                detailLine = "我的针织衫 · 我的直筒裤 · 我的大衣 · 我的乐福鞋",
                coverPhotoHash = "hash-real-outer",
                items = listOf(
                    FavoriteItemThumb("real-top", "我的针织衫", photoHash = "hash-real-top"),
                    FavoriteItemThumb("real-bottom", "我的直筒裤", photoHash = "hash-real-bottom"),
                    FavoriteItemThumb("real-outer", "我的大衣", photoHash = "hash-real-outer"),
                    FavoriteItemThumb("real-shoes", "我的乐福鞋", photoHash = "hash-real-shoes"),
                ),
            ),
            FavoriteOutfitEntry(
                id = "real-fav-2",
                name = "周末轻松",
                dateLabel = "12月18日",
                detailLine = "我的针织衫 · 我的直筒裤",
                coverPhotoHash = "hash-missing-photo",
                items = listOf(
                    FavoriteItemThumb("real-top", "我的针织衫", photoHash = "hash-real-top"),
                    FavoriteItemThumb("real-bottom", "我的直筒裤", photoHash = "hash-real-bottom"),
                ),
                missingItemCount = 1,
            ),
        )
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
MyOutfitsShot(
                    segment = SavedOutfitSegment.Favorites,
                    favoritesState = FavoritesUiState.Content(entries),
                    likesState = LikesUiState.Empty,
                    isDemo = false,
                    photoFileFor = { hash ->
                        if (hash == "hash-missing-photo") null else photoFile
                    },
                )
            }
        }
    }

    @Test fun favoritesRealLight() {
        setFavoritesReal(darkTheme = false)
        capture("src/test/screenshots/favorites-real-light.png")
    }

    @Test fun favoritesRealDark() {
        setFavoritesReal(darkTheme = true)
        capture("src/test/screenshots/favorites-real-dark.png")
    }

    @Test fun favoritesEmptyLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
MyOutfitsShot(
                    segment = SavedOutfitSegment.Favorites,
                    favoritesState = FavoritesUiState.Empty,
                    likesState = LikesUiState.Empty,
                    isDemo = false,
                )
            }
        }
        capture("src/test/screenshots/favorites-empty-light.png")
    }

    @Test fun favoritesEmptyDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
MyOutfitsShot(
                    segment = SavedOutfitSegment.Favorites,
                    favoritesState = FavoritesUiState.Empty,
                    likesState = LikesUiState.Empty,
                    isDemo = false,
                )
            }
        }
        capture("src/test/screenshots/favorites-empty-dark.png")
    }

    // 设置已升底栏第 4 个 Tab（Issue #291）：根页带底栏、无返回箭头，
    // 与生产宿主同一脚手架，待确认 3 件显粉点。
    @Test fun settingsLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WenwenShell(
                    showsBottomBar = true,
                    selectedTab = WenwenRoute.Settings,
                    onSelectTab = {},
                    pendingCount = 3,
                ) {
                    SettingsScreen(
                        screenshotFixture = SettingsScreenshotFixture.Design09,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        capture("src/test/screenshots/settings-light.png")
    }

    @Test fun settingsDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                WenwenShell(
                    showsBottomBar = true,
                    selectedTab = WenwenRoute.Settings,
                    onSelectTab = {},
                    pendingCount = 3,
                ) {
                    SettingsScreen(
                        screenshotFixture = SettingsScreenshotFixture.Design09,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        capture("src/test/screenshots/settings-dark.png")
    }

    // 备份与存储页（Issue #566）：从备份恢复行直达选文件，361x800 亮暗证据。
    @Test fun backupRestoreEntryLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                BackupSettingsScreen(onBack = {}, initialState = SettingsDetailState())
            }
        }
        capture("../docs/pr-evidence/566-backup-restore-light.png")
    }

    @Test fun backupRestoreEntryDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                BackupSettingsScreen(onBack = {}, initialState = SettingsDetailState())
            }
        }
        capture("../docs/pr-evidence/566-backup-restore-dark.png")
    }

    // 加号抽屉打开态（Issue #291）：衣橱根页点中间加号，
    // 五入口加待确认件数，亮暗双份 361x800。
    private fun setAddDrawer(darkTheme: Boolean) {
        // 模态抽屉是独立窗口根，整屏截图截不到；同一根里渲染
        // 衣橱根页加遮罩加抽屉内容本体，与生产模态同一份内容。
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                Box(Modifier.fillMaxSize()) {
                    WenwenShell(
                        showsBottomBar = true,
                        selectedTab = WenwenRoute.Wardrobe,
                        onSelectTab = {},
                        pendingCount = 3,
                    ) {
                        WardrobeScreen(
                            onNavigate = {},
                            state = WardrobeUiState.Content(demoWardrobeEntries),
                            isDemo = true,
                            pendingCount = 3,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Box(
                        Modifier.fillMaxSize()
                            .background(LocalWenwenColors.current.drawerScrim),
                    )
                    AddEntryDrawerContent(
                        pendingCount = 3,
                        onEntrySelected = {},
                        onDismiss = {},
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test fun addDrawerLight() {
        setAddDrawer(darkTheme = false)
        capture("src/test/screenshots/add-drawer-light.png")
    }

    @Test fun addDrawerDark() {
        setAddDrawer(darkTheme = true)
        capture("src/test/screenshots/add-drawer-dark.png")
    }

    // 衣橱页内容态：从 App 启动点衣橱 Tab，和改前占位图同一定义截。

    // 内容态基准显式注入演示数据（Issue #164）：生产宿主已接 Room 真实数据，
    // 截图基准仍是同一套演示条目加底栏，定义不变。
    @Test fun wardrobeContentLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeWithBottomBar(
                    WardrobeUiState.Content(demoWardrobeEntries),
                    isDemo = true,
                )
            }
        }
        capture("src/test/screenshots/wardrobe-content-light.png")
    }

    @Test fun wardrobeContentDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                WardrobeWithBottomBar(
                    WardrobeUiState.Content(demoWardrobeEntries),
                    isDemo = true,
                )
            }
        }
        capture("src/test/screenshots/wardrobe-content-dark.png")
    }

    // 类别二级页 A2（Issue #651）：大图封面与介绍页，361x800 亮暗基准。
    @Test fun wardrobeCategoryLight() {
        categoryShot(false, 0L)
        capture("src/test/screenshots/wardrobe-category-light.png")
    }
    @Test fun wardrobeCategoryDark() {
        categoryShot(true, 0L)
        capture("src/test/screenshots/wardrobe-category-dark.png")
    }
    @Test fun wardrobeCategoryIntroLight() {
        categoryShot(false, 1L)
        capture("src/test/screenshots/wardrobe-category-intro-light.png")
    }
    @Test fun wardrobeCategoryIntroDark() {
        categoryShot(true, 1L)
        capture("src/test/screenshots/wardrobe-category-intro-dark.png")
    }

    private fun categoryShot(darkTheme: Boolean, introToken: Long) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                CategoryDetailScreen(
                    category = WardrobeCategory.TOP,
                    items = demoCategoryItems(),
                    focusItemId = "demo-knit",
                    isDemo = true,
                    reduceMotion = true,
                    returnIntroToken = introToken,
                )
            }
        }
    }

    // 双图标收起态（Issue #361）：标题行搜索加筛选并排，筛选带已应用
    // 角标 2（季节加色系），已选胶囊随网格滚；展开态沿用 wardrobe-content。
    @Test fun wardrobeContentCollapsedLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeWithBottomBar(
                    WardrobeUiState.Content(demoWardrobeEntries),
                    isDemo = true,
                    initialSearchCollapsed = true,
                    initialParamFilter = WardrobeParamFilter(
                        seasons = setOf(Season.SPRING),
                        colorFamily = ColorFamily.BEIGE_BROWN,
                    ),
                )
            }
        }
        capture("src/test/screenshots/wardrobe-content-collapsed-light.png")
    }

    @Test fun wardrobeContentCollapsedDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                WardrobeWithBottomBar(
                    WardrobeUiState.Content(demoWardrobeEntries),
                    isDemo = true,
                    initialSearchCollapsed = true,
                    initialParamFilter = WardrobeParamFilter(
                        seasons = setOf(Season.SPRING),
                        colorFamily = ColorFamily.BEIGE_BROWN,
                    ),
                )
            }
        }
        capture("src/test/screenshots/wardrobe-content-collapsed-dark.png")
    }

    // 搜索胶囊飞行中间帧（Issue #549）：进度 0.5 注入，提示半透明、
    // 筛选钮单图标飞行中段、灰底尾段插值，交接闪帧回归基准。
    @Test fun wardrobeSearchMidflightLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeWithBottomBar(
                    WardrobeUiState.Content(demoWardrobeEntries),
                    isDemo = true,
                    initialSearchProgress = 0.5f,
                    initialParamFilter = WardrobeParamFilter(
                        seasons = setOf(Season.SPRING),
                        colorFamily = ColorFamily.BEIGE_BROWN,
                    ),
                )
            }
        }
        capture("src/test/screenshots/wardrobe-search-midflight-light.png")
    }

    @Test fun wardrobeSearchMidflightDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                WardrobeWithBottomBar(
                    WardrobeUiState.Content(demoWardrobeEntries),
                    isDemo = true,
                    initialSearchProgress = 0.5f,
                    initialParamFilter = WardrobeParamFilter(
                        seasons = setOf(Season.SPRING),
                        colorFamily = ColorFamily.BEIGE_BROWN,
                    ),
                )
            }
        }
        capture("src/test/screenshots/wardrobe-search-midflight-dark.png")
    }

    // 底栏隐藏态（Issue #627）：下滑隐藏后底栏整体滑出，
    // 内容 92dp 留白保留，搜索收起双图标不回归。
    @Test fun wardrobeBottomBarHiddenLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeWithBottomBar(
                    WardrobeUiState.Content(demoWardrobeEntries),
                    isDemo = true,
                    initialSearchCollapsed = true,
                    bottomBarState = WardrobeBottomBarState(
                        visible = false,
                        atTop = false,
                    ),
                )
            }
        }
        capture("src/test/screenshots/wardrobe-bottombar-hidden-light.png")
    }

    @Test fun wardrobeBottomBarHiddenDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                WardrobeWithBottomBar(
                    WardrobeUiState.Content(demoWardrobeEntries),
                    isDemo = true,
                    initialSearchCollapsed = true,
                    bottomBarState = WardrobeBottomBarState(
                        visible = false,
                        atTop = false,
                    ),
                )
            }
        }
        capture("src/test/screenshots/wardrobe-bottombar-hidden-dark.png")
    }

    // 底栏回顶态（Issue #627/#639）：上滑显示，衣橱图标变 B 半圆
    // 代钩、可见标签保持「衣橱」，选中胶囊罩图标加文字不变。
    @Test fun wardrobeBottomBarBackToTopLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeWithBottomBar(
                    WardrobeUiState.Content(demoWardrobeEntries),
                    isDemo = true,
                    initialSearchCollapsed = true,
                    bottomBarState = WardrobeBottomBarState(
                        visible = true,
                        backToTop = true,
                        atTop = false,
                    ),
                )
            }
        }
        capture("src/test/screenshots/wardrobe-bottombar-backtotop-light.png")
    }

    @Test fun wardrobeBottomBarBackToTopDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                WardrobeWithBottomBar(
                    WardrobeUiState.Content(demoWardrobeEntries),
                    isDemo = true,
                    initialSearchCollapsed = true,
                    bottomBarState = WardrobeBottomBarState(
                        visible = true,
                        backToTop = true,
                        atTop = false,
                    ),
                )
            }
        }
        capture("src/test/screenshots/wardrobe-bottombar-backtotop-dark.png")
    }

    // 生产真实态（Issue #164）：真实条目加照片文件、缺图占位，无演示徽标。
    @Test fun wardrobeRealLight() {
        setWardrobeReal(darkTheme = false)
        capture("src/test/screenshots/wardrobe-real-light.png")
    }

    @Test fun wardrobeRealDark() {
        setWardrobeReal(darkTheme = true)
        capture("src/test/screenshots/wardrobe-real-dark.png")
    }

    // Issue #292：衣橱长按预览浮层 361x800 亮暗基准。
    @Test fun wardrobeLongPressPreviewLight() {
        setWardrobeLongPressPreview(darkTheme = false)
        capture("src/test/screenshots/wardrobe-longpress-preview-light.png")
    }

    @Test fun wardrobeLongPressPreviewDark() {
        setWardrobeLongPressPreview(darkTheme = true)
        capture("src/test/screenshots/wardrobe-longpress-preview-dark.png")
    }

    private fun setWardrobeLongPressPreview(darkTheme: Boolean) {
        val photoFile = java.io.File.createTempFile("preview-shot", ".png")
        val bitmap = android.graphics.Bitmap.createBitmap(
            240, 300, android.graphics.Bitmap.Config.ARGB_8888,
        )
        bitmap.eraseColor(android.graphics.Color.rgb(168, 196, 222))
        photoFile.outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        val entry = WardrobeEntry(
            id = "preview-coat", name = "浅蓝长款连帽羽绒服",
            colorName = "浅蓝", category = Category.OUTERWEAR,
            tags = listOf("连帽", "长款", "保暖"),
            kind = GarmentKind.COAT, photoHash = "hash-preview",
            seasons = setOf(Season.WINTER), photoCount = 2,
        )
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                com.wenwen.wardrobe.ui.wardrobe.WardrobeLongPressPreview(
                    entry = entry,
                    photos = listOf(
                        ItemPhoto(
                            id = "pp1", itemId = entry.id,
                            photoHash = "hash-preview",
                            sortOrder = 0, isCover = true, caption = "正面",
                        ),
                        ItemPhoto(
                            id = "pp2", itemId = entry.id,
                            photoHash = "hash-preview-2",
                            sortOrder = 1, caption = "侧面",
                        ),
                    ),
                    photosLoaded = true,
                    isDemo = false,
                    reduceMotion = false,
                    photoFileFor = { photoFile },
                    onDismiss = {},
                    onOpenDetail = {},
                    onEdit = {},
                    onUseInOutfit = {},
                    onDelete = {},
                    embeddedForScreenshot = true,
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun setWardrobeReal(darkTheme: Boolean) {
        val photoFile = java.io.File.createTempFile("wardrobe-real-shot", ".png")
        val bitmap = android.graphics.Bitmap.createBitmap(
            240, 300, android.graphics.Bitmap.Config.ARGB_8888,
        )
        bitmap.eraseColor(android.graphics.Color.rgb(185, 138, 94))
        photoFile.outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        val entries = listOf(
            WardrobeEntry(
                id = "real-coat", name = "我的大衣", colorName = "驼色",
                category = Category.OUTERWEAR, kind = GarmentKind.COAT,
                photoHash = "hash-coat",
            ),
            WardrobeEntry(
                id = "real-shirt", name = "我的衬衫", colorName = "白色",
                category = Category.TOP, kind = GarmentKind.TOP,
                photoHash = "hash-missing",
            ),
            WardrobeEntry(
                id = "real-skirt", name = "我的长裙", colorName = "黑色",
                category = Category.DRESS, kind = GarmentKind.DRESS,
                photoHash = null,
            ),
        )
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                WardrobeWithBottomBar(
                    WardrobeUiState.Content(entries),
                    isDemo = false,
                    photoFileFor = { hash ->
                        if (hash == "hash-coat") photoFile else null
                    },
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription("我的大衣的照片")
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Composable
    private fun WardrobeWithBottomBar(
        state: WardrobeUiState,
        initialQuery: String = "",
        isDemo: Boolean = false,
        photoFileFor: (String) -> java.io.File? = { null },
        initialSearchCollapsed: Boolean = false,
        initialParamFilter: WardrobeParamFilter = WardrobeParamFilter(),
        initialSearchProgress: Float? = null,
        bottomBarState: WardrobeBottomBarState? = null,
    ) {
        // 底栏三态基准（Issue #627）：注入控制器初态，减少动效
        // 直接落位；收起搜索使整页非顶部，位置报告不复位初态。
        val bottomBarController = androidx.compose.runtime.remember(
            bottomBarState,
        ) {
            bottomBarState?.let { preset ->
                WardrobeBottomBarController().apply {
                    presetStateForTest(preset)
                }
            }
        }
        // 与生产宿主同一脚手架：底栏悬浮叠加，内容铺满整屏（Issue #164）。
        WenwenShell(
            showsBottomBar = true,
            selectedTab = WenwenRoute.Wardrobe,
            onSelectTab = {},
            reduceMotion = bottomBarState != null,
            wardrobeBottomBarController = bottomBarController,
        ) {
            WardrobeScreen(
                onNavigate = {},
                state = state,
                initialQuery = initialQuery,
                initialParamFilter = initialParamFilter,
                isDemo = isDemo,
                photoFileFor = photoFileFor,
                // 收起态/中间帧基准直接落注入进度，不依赖动画时序。
                reduceMotion = initialSearchCollapsed ||
                    initialSearchProgress != null,
                initialSearchCollapsed = initialSearchCollapsed,
                initialSearchProgress = initialSearchProgress,
                bottomBarController = bottomBarController,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test fun wardrobeEmptyLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeWithBottomBar(WardrobeUiState.Empty)
            }
        }
        capture("src/test/screenshots/wardrobe-empty-light.png")
    }

    @Test fun wardrobeEmptyDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                WardrobeWithBottomBar(WardrobeUiState.Empty)
            }
        }
        capture("src/test/screenshots/wardrobe-empty-dark.png")
    }

    @Test fun wardrobeLoadingLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeWithBottomBar(WardrobeUiState.Loading)
            }
        }
        capture("src/test/screenshots/wardrobe-loading-light.png")
    }

    @Test fun wardrobeLoadingDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                WardrobeWithBottomBar(WardrobeUiState.Loading)
            }
        }
        capture("src/test/screenshots/wardrobe-loading-dark.png")
    }

    @Test fun wardrobeErrorLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeWithBottomBar(
                    WardrobeUiState.Error("衣服还在手机里，先重新读取一次。"),
                )
            }
        }
        capture("src/test/screenshots/wardrobe-error-light.png")
    }

    @Test fun wardrobeErrorDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                WardrobeWithBottomBar(
                    WardrobeUiState.Error("衣服还在手机里，先重新读取一次。"),
                )
            }
        }
        capture("src/test/screenshots/wardrobe-error-dark.png")
    }

    @Test fun wardrobeNoResultLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeWithBottomBar(
                    WardrobeUiState.Content(
                        demoWardrobeEntries,
                    ),
                    initialQuery = "不存在的词",
                    isDemo = true,
                )
            }
        }
        capture("src/test/screenshots/wardrobe-noresult-light.png")
    }

    @Test fun wardrobeNoResultDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                WardrobeWithBottomBar(
                    WardrobeUiState.Content(
                        demoWardrobeEntries,
                    ),
                    initialQuery = "不存在的词",
                    isDemo = true,
                )
            }
        }
        capture("src/test/screenshots/wardrobe-noresult-dark.png")
    }

    @Test fun componentsLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                ) { SharedComponentsShowcase() }
            }
        }
        capture("src/test/screenshots/components-light.png")
    }

    @Test fun componentsDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                ) { SharedComponentsShowcase() }
            }
        }
        capture("src/test/screenshots/components-dark.png")
    }

    // 默认容器角色弹层（Issue #124）：不传 containerColor，真实走
    // surfaceContainerHigh / surfaceContainer 映射，亮暗各一份。
    @Test fun defaultAlertDialogLight() {
        setDefaultAlertDialog(darkTheme = false)
        captureDialog("../docs/pr-evidence/default-alert-dialog-light.png")
    }

    @Test fun defaultAlertDialogDark() {
        setDefaultAlertDialog(darkTheme = true)
        captureDialog("../docs/pr-evidence/default-alert-dialog-dark.png")
    }

    private fun setDefaultAlertDialog(darkTheme: Boolean) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                Box(
                    Modifier.fillMaxSize()
                        .background(LocalWenwenColors.current.pageBackground),
                )
                AlertDialog(
                    onDismissRequest = {},
                    title = { Text("删除这件衣服？") },
                    text = { Text("删除后搭配里引用它的地方会提示移除。") },
                    confirmButton = {
                        TextButton(onClick = {}) { Text("删除") }
                    },
                    dismissButton = {
                        TextButton(onClick = {}) { Text("取消") }
                    },
                )
            }
        }
    }

    // 今日只洗牌（Issue #521）：今日组走正式组装入口 TodayRouteContent，
    // 洗牌内容加底栏同屏，361x800 亮暗。
    @Composable
    private fun TodayWithBottomBar(
        state: ShuffleUiState,
        isDemo: Boolean = true,
        controller: ShuffleController? = null,
        initialNotice: String? = null,
        bottomBarStyle: com.wenwen.wardrobe.ui.theme.BottomBarStyle =
            com.wenwen.wardrobe.ui.theme.BottomBarStyle.Solid,
    ) {
        TodayRouteContent(
            onNavigate = {},
            onSelectTab = {},
            shuffleState = state,
            isDemo = isDemo,
            shuffleController = controller,
            dateLine = ScreenshotBaselineEnvironment.FIXED_DATE_LINE,
            initialNotice = initialNotice,
            bottomBarStyle = bottomBarStyle,
        )
    }

    // 选中加锁定态（Issue #536）：描边表选中、锁角标表锁定共存。
    private fun lockedSelectedController(): ShuffleController =
        ShuffleController(demoShuffleOutfits).also {
            it.selectSlot(1)
            it.toggleLockSlot(1)
            it.toggleLockSlot(3)
        }

    @Test fun todayLockedSelectedLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayWithBottomBar(
                    ShuffleUiState.Content(demoShuffleOutfits),
                    controller = lockedSelectedController(),
                )
            }
        }
        capture("src/test/screenshots/today-locked-selected-light.png")
    }

    @Test fun todayLockedSelectedDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                TodayWithBottomBar(
                    ShuffleUiState.Content(demoShuffleOutfits),
                    controller = lockedSelectedController(),
                )
            }
        }
        capture("src/test/screenshots/today-locked-selected-dark.png")
    }

    // 状态浮层态（Issue #536）：浮岛上方短暂浮层，不录动画中间帧。
    @Test fun todayNoticeLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayWithBottomBar(
                    ShuffleUiState.Content(demoShuffleOutfits),
                    initialNotice = "已锁定奶油开衫，洗牌时保留它，其余继续换。",
                )
            }
        }
        capture("src/test/screenshots/today-notice-light.png")
    }

    @Test fun todayNoticeDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                TodayWithBottomBar(
                    ShuffleUiState.Content(demoShuffleOutfits),
                    initialNotice = "已锁定奶油开衫，洗牌时保留它，其余继续换。",
                )
            }
        }
        capture("src/test/screenshots/today-notice-dark.png")
    }

    @Test fun todayContentLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayWithBottomBar(ShuffleUiState.Content(demoShuffleOutfits))
            }
        }
        capture("src/test/screenshots/today-content-light.png")
    }

    @Test fun todayContentDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                TodayWithBottomBar(ShuffleUiState.Content(demoShuffleOutfits))
            }
        }
        capture("src/test/screenshots/today-content-dark.png")
    }

    // 毛玻璃材质基准（Issue #613）：默认实心后另录毛玻璃亮暗，
    // 与 today-content 实心亮暗凑四态同屏核对。
    @Test fun todayGlassLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayWithBottomBar(
                    ShuffleUiState.Content(demoShuffleOutfits),
                    bottomBarStyle =
                        com.wenwen.wardrobe.ui.theme.BottomBarStyle.Glass,
                )
            }
        }
        capture("src/test/screenshots/today-glass-light.png")
    }

    @Test fun todayGlassDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                TodayWithBottomBar(
                    ShuffleUiState.Content(demoShuffleOutfits),
                    bottomBarStyle =
                        com.wenwen.wardrobe.ui.theme.BottomBarStyle.Glass,
                )
            }
        }
        capture("src/test/screenshots/today-glass-dark.png")
    }

    @Test fun todayEmptyLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayWithBottomBar(ShuffleUiState.Empty(availableCount = 12), isDemo = false)
            }
        }
        capture("src/test/screenshots/today-empty-light.png")
    }

    @Test fun todayEmptyDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                TodayWithBottomBar(ShuffleUiState.Empty(availableCount = 12), isDemo = false)
            }
        }
        capture("src/test/screenshots/today-empty-dark.png")
    }

    @Test fun todayLoadingLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayWithBottomBar(ShuffleUiState.Loading, isDemo = false)
            }
        }
        capture("src/test/screenshots/today-loading-light.png")
    }

    @Test fun todayLoadingDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                TodayWithBottomBar(ShuffleUiState.Loading, isDemo = false)
            }
        }
        capture("src/test/screenshots/today-loading-dark.png")
    }

    @Test fun todayErrorLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayWithBottomBar(
                    ShuffleUiState.Error(message = "衣橱没读出来，请再试一次。"),
                    isDemo = false,
                )
            }
        }
        capture("src/test/screenshots/today-error-light.png")
    }

    @Test fun todayErrorDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                TodayWithBottomBar(
                    ShuffleUiState.Error(message = "衣橱没读出来，请再试一次。"),
                    isDemo = false,
                )
            }
        }
        capture("src/test/screenshots/today-error-dark.png")
    }

    @Test fun todayRealLight() {
        setTodayReal(darkTheme = false)
        capture("src/test/screenshots/today-real-light.png")
    }

    @Test fun todayRealDark() {
        setTodayReal(darkTheme = true)
        capture("src/test/screenshots/today-real-dark.png")
    }

    /** 生产真实态（Issue #169）：五件真照片拼图加缺图占位，无演示徽标。 */
    private fun setTodayReal(darkTheme: Boolean) {
        val photoFile = java.io.File.createTempFile("today-real-shot", ".png")
        val bitmap = android.graphics.Bitmap.createBitmap(
            240, 300, android.graphics.Bitmap.Config.ARGB_8888,
        )
        bitmap.eraseColor(android.graphics.Color.rgb(185, 138, 94))
        photoFile.outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        val outfit = TodayOutfit(
            id = "recommended-real",
            weatherLine = "",
            reason = "我的大衣配直筒裤，保暖又利落。",
            items = listOf(
                TodayItem("我的大衣", "驼色", GarmentKind.COAT, id = "r-outer", photoHash = "hash-outer"),
                TodayItem("我的针织衫", "奶白", GarmentKind.TOP, id = "r-top", photoHash = "hash-top"),
                TodayItem("我的直筒裤", "浅灰", GarmentKind.BOTTOM, id = "r-bottom"),
                TodayItem("我的乐福鞋", "黑色", GarmentKind.SHOES, id = "r-shoes", photoHash = "hash-shoes"),
                TodayItem("我的托特包", "燕麦棕", GarmentKind.BAG, id = "r-bag"),
            ),
        )
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                TodayRouteContent(
                    onNavigate = {},
                    onSelectTab = {},
                    shuffleState = ShuffleUiState.Content(listOf(outfit)),
                    isDemo = false,
                    dateLine = ScreenshotBaselineEnvironment.FIXED_DATE_LINE,
                    photoFileFor = { photoFile },
                    photoHashForItem = { id ->
                        outfit.items.firstOrNull { it.id == id }?.photoHash
                    },
                    onToggleLikeOutfit = { _, _ -> true },
                )
            }
        }
        // 三件有照片 IO 解码完成再截（下装/包无照片，大卡加横条共 4 处占位），避免占位竞态
        composeRule.waitUntil(timeoutMillis = 30_000) {
            composeRule.onAllNodesWithText("暂无照片", useUnmergedTree = true).fetchSemanticsNodes().size <= 4
        }
    }

    // isDemo 无默认值：每个截图调用点必须显式声明演示或真实，
    // 防演示套被默认塞进真实口径（Issue #560 诚实失败门禁）。
    @Composable
    private fun TryOn(
        state: TryOnUiState,
        isDemo: Boolean,
        pageState: TryOnPageState? = null,
        optimistic: TryOnOptimisticState? = null,
    ) {
        TryOnScreen(
            onBack = {},
            onNavigate = {},
            initialState = state,
            isDemo = isDemo,
            previewPageState = pageState,
            previewOptimistic = optimistic,
        )
    }

    /** 状态区五态摆拍记录（Issue #438）：已等待固定约 3 分钟。 */
    private fun tryOnShotState(
        phase: TryOnPagePhase,
        remote: TryOnRemoteState,
        failureReason: String? = null,
        outfitId: String = "demo-1",
    ): TryOnPageState {
        val start = System.currentTimeMillis() - 181_500L // 蒙版计时 3:01 稳定窗（Issue #654）
        return TryOnPageState(
            phase = phase,
            record = TryOnRemoteRecord(
                id = "shot-1",
                state = remote,
                outfitId = outfitId,
                enqueuedAtMillis = start,
                updatedAtMillis = start,
            ),
            failureReason = failureReason,
            hasPreviousResult = remote == TryOnRemoteState.DONE,
        )
    }

    @Test fun tryOnContentLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { TryOn(TryOnUiState.Content(demoTodayOutfits), isDemo = true) }
        }
        capture("src/test/screenshots/tryon-content-light.png")
    }

    @Test fun tryOnContentDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { TryOn(TryOnUiState.Content(demoTodayOutfits), isDemo = true) }
        }
        capture("src/test/screenshots/tryon-content-dark.png")
    }

    // Issue #525 单线确认段：无结果图非演示套，人物照占位加底部单品条。
    @Test fun tryOnConfirmLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TryOn(TryOnUiState.Content(tryOnConfirmOutfits()), isDemo = false)
            }
        }
        capture("src/test/screenshots/tryon-confirm-light.png")
    }

    @Test fun tryOnConfirmDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                TryOn(TryOnUiState.Content(tryOnConfirmOutfits()), isDemo = false)
            }
        }
        capture("src/test/screenshots/tryon-confirm-dark.png")
    }

    // Issue #368 用户截图同套回归数据：4 件乱序，单品条按品类外到内排。
    private fun tryOnConfirmOutfits() = listOf(
        com.wenwen.wardrobe.ui.today.TodayOutfit(
            id = "confirm-525",
            weatherLine = "",
            reason = "",
            items = listOf(
                com.wenwen.wardrobe.ui.today.TodayItem(
                    "浅蓝条纹长袖衬衫", "浅蓝",
                    com.wenwen.wardrobe.ui.today.GarmentKind.TOP,
                    id = "shirt", category = com.wenwen.wardrobe.domain.model.Category.TOP,
                ),
                com.wenwen.wardrobe.ui.today.TodayItem(
                    "深蓝阔腿牛仔长裤", "深蓝",
                    com.wenwen.wardrobe.ui.today.GarmentKind.BOTTOM,
                    id = "jeans", category = com.wenwen.wardrobe.domain.model.Category.BOTTOM,
                ),
                com.wenwen.wardrobe.ui.today.TodayItem(
                    "蓝灰长款连帽羽绒服", "蓝灰",
                    com.wenwen.wardrobe.ui.today.GarmentKind.COAT,
                    id = "down", category = com.wenwen.wardrobe.domain.model.Category.OUTERWEAR,
                    warmth = 5,
                ),
                com.wenwen.wardrobe.ui.today.TodayItem(
                    "黑色乐福鞋", "黑色",
                    com.wenwen.wardrobe.ui.today.GarmentKind.SHOES,
                    id = "loafers", category = com.wenwen.wardrobe.domain.model.Category.SHOES,
                ),
            ),
        ),
    )

    @Test fun tryOnGeneratingLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TryOn(
                    TryOnUiState.Content(tryOnConfirmOutfits()),
                    isDemo = false,
                    pageState = tryOnShotState(
                        TryOnPagePhase.GENERATING,
                        TryOnRemoteState.CLAIMED,
                        outfitId = "confirm-525",
                    ),
                )
            }
        }
        capture("src/test/screenshots/tryon-generating-light.png")
    }

    @Test fun tryOnGeneratingDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                TryOn(
                    TryOnUiState.Content(tryOnConfirmOutfits()),
                    isDemo = false,
                    pageState = tryOnShotState(
                        TryOnPagePhase.GENERATING,
                        TryOnRemoteState.CLAIMED,
                        outfitId = "confirm-525",
                    ),
                )
            }
        }
        capture("src/test/screenshots/tryon-generating-dark.png")
    }

    @Test fun tryOnFailedLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TryOn(
                    TryOnUiState.Content(tryOnConfirmOutfits()),
                    isDemo = false,
                    pageState = tryOnShotState(
                        TryOnPagePhase.FAILED,
                        TryOnRemoteState.FAILED,
                        failureReason = "生成超时，先看本套单品，稍后再重试。",
                        outfitId = "confirm-525",
                    ),
                )
            }
        }
        capture("src/test/screenshots/tryon-failed-light.png")
    }

    @Test fun tryOnFailedDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                TryOn(
                    TryOnUiState.Content(tryOnConfirmOutfits()),
                    isDemo = false,
                    pageState = tryOnShotState(
                        TryOnPagePhase.FAILED,
                        TryOnRemoteState.FAILED,
                        failureReason = "生成超时，先看本套单品，稍后再重试。",
                        outfitId = "confirm-525",
                    ),
                )
            }
        }
        capture("src/test/screenshots/tryon-failed-dark.png")
    }

    @Test fun tryOnSendingLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TryOn(
                    TryOnUiState.Content(tryOnConfirmOutfits()),
                    isDemo = false,
                    pageState = tryOnShotState(
                        TryOnPagePhase.READY,
                        TryOnRemoteState.LOCAL_PENDING,
                        outfitId = "confirm-525",
                    ),
                    optimistic = TryOnOptimisticState.SENDING,
                )
            }
        }
        capture("src/test/screenshots/tryon-sending-light.png")
    }

    @Test fun tryOnSendingDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                TryOn(
                    TryOnUiState.Content(tryOnConfirmOutfits()),
                    isDemo = false,
                    pageState = tryOnShotState(
                        TryOnPagePhase.READY,
                        TryOnRemoteState.LOCAL_PENDING,
                        outfitId = "confirm-525",
                    ),
                    optimistic = TryOnOptimisticState.SENDING,
                )
            }
        }
        capture("src/test/screenshots/tryon-sending-dark.png")
    }

    @Test fun tryOnQueuedLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TryOn(
                    TryOnUiState.Content(tryOnConfirmOutfits()),
                    isDemo = false,
                    pageState = tryOnShotState(
                        TryOnPagePhase.QUEUED,
                        TryOnRemoteState.QUEUED,
                        outfitId = "confirm-525",
                    ),
                )
            }
        }
        capture("src/test/screenshots/tryon-queued-light.png")
    }

    @Test fun tryOnQueuedDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                TryOn(
                    TryOnUiState.Content(tryOnConfirmOutfits()),
                    isDemo = false,
                    pageState = tryOnShotState(
                        TryOnPagePhase.QUEUED,
                        TryOnRemoteState.QUEUED,
                        outfitId = "confirm-525",
                    ),
                )
            }
        }
        capture("src/test/screenshots/tryon-queued-dark.png")
    }

    @Test fun tryOnDoneLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TryOn(
                    TryOnUiState.Content(demoTodayOutfits),
                    isDemo = true,
                    pageState = tryOnShotState(
                        TryOnPagePhase.RESULT_READY,
                        TryOnRemoteState.DONE,
                    ),
                )
            }
        }
        capture("src/test/screenshots/tryon-done-light.png")
    }

    @Test fun tryOnDoneDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                TryOn(
                    TryOnUiState.Content(demoTodayOutfits),
                    isDemo = true,
                    pageState = tryOnShotState(
                        TryOnPagePhase.RESULT_READY,
                        TryOnRemoteState.DONE,
                    ),
                )
            }
        }
        capture("src/test/screenshots/tryon-done-dark.png")
    }

    // Issue #439：走正式入口点右上角全屏按钮进黑底全屏，
    // 演示图保存分享禁用并明示，不摆拍注入。
    @Test fun tryOnFullscreenLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TryOn(
                    TryOnUiState.Content(demoTodayOutfits),
                    isDemo = true,
                    pageState = tryOnShotState(
                        TryOnPagePhase.RESULT_READY,
                        TryOnRemoteState.DONE,
                    ),
                )
            }
        }
        composeRule.onNodeWithContentDescription("全屏查看结果图")
            .performClick()
        composeRule.onNodeWithText("保存到相册").assertIsDisplayed()
        composeRule.onNodeWithText("分享").assertIsDisplayed()
        capture("src/test/screenshots/tryon-fullscreen-light.png")
    }

    @Test fun tryOnFullscreenDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                TryOn(
                    TryOnUiState.Content(demoTodayOutfits),
                    isDemo = true,
                    pageState = tryOnShotState(
                        TryOnPagePhase.RESULT_READY,
                        TryOnRemoteState.DONE,
                    ),
                )
            }
        }
        composeRule.onNodeWithContentDescription("全屏查看结果图")
            .performClick()
        composeRule.onNodeWithText("保存到相册").assertIsDisplayed()
        composeRule.onNodeWithText("分享").assertIsDisplayed()
        capture("src/test/screenshots/tryon-fullscreen-dark.png")
    }

    @Test fun tryOnEmptyLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { TryOn(TryOnUiState.Empty, isDemo = true) }
        }
        capture("src/test/screenshots/tryon-empty-light.png")
    }

    @Test fun tryOnEmptyDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { TryOn(TryOnUiState.Empty, isDemo = true) }
        }
        capture("src/test/screenshots/tryon-empty-dark.png")
    }

    @Composable
    private fun Shuffle(
        state: ShuffleUiState = ShuffleUiState.Content(demoShuffleOutfits),
        finished: Boolean = false,
        isDemo: Boolean = true,
    ) {
        // 设计图 05 无底栏，玻璃浮岛三按钮首屏全露（Issue #536）；
        // 演示显式标演示
        ShuffleScreen(
            onBack = {},
            onNavigate = {},
            initialState = state,
            isDemo = isDemo,
            initialFinished = finished,
            onOpenTryOn = {},
        )
    }

    @Test fun shuffleContentLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { Shuffle() }
        }
        capture("src/test/screenshots/shuffle-content-light.png")
    }

    @Test fun shuffleContentDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { Shuffle() }
        }
        capture("src/test/screenshots/shuffle-content-dark.png")
    }

    @Test fun shuffleFinishedLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { Shuffle(finished = true) }
        }
        capture("src/test/screenshots/shuffle-finished-light.png")
    }

    @Test fun shuffleFinishedDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { Shuffle(finished = true) }
        }
        capture("src/test/screenshots/shuffle-finished-dark.png")
    }

    @Test fun shuffleEmptyLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                Shuffle(state = ShuffleUiState.Empty(availableCount = 3), isDemo = false)
            }
        }
        capture("src/test/screenshots/shuffle-empty-light.png")
    }

    @Test fun shuffleEmptyDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                Shuffle(state = ShuffleUiState.Empty(availableCount = 3), isDemo = false)
            }
        }
        capture("src/test/screenshots/shuffle-empty-dark.png")
    }

    /** 生产真实态（Issue #166）：真实单品与照片、无演示徽标。 */
    private fun realPhotoFile(): java.io.File {
        val photoFile = java.io.File.createTempFile("selector-real-shot", ".png")
        val bitmap = android.graphics.Bitmap.createBitmap(
            240, 300, android.graphics.Bitmap.Config.ARGB_8888,
        )
        bitmap.eraseColor(android.graphics.Color.rgb(185, 138, 94))
        photoFile.outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        return photoFile
    }

    private fun realWardrobeItems() = listOf(
        WardrobeItem(
            id = "real-top", name = "我的针织衫", category = Category.TOP,
            colorName = "奶白", seasons = listOf(Season.AUTUMN, Season.WINTER),
            photoHash = "hash-real-top", createdAt = 1L, updatedAt = 1L,
        ),
        WardrobeItem(
            id = "real-top-2", name = "我的衬衫", category = Category.TOP,
            colorName = "白色", seasons = listOf(Season.SPRING),
            photoHash = "hash-real-top-2", createdAt = 1L, updatedAt = 1L,
        ),
        WardrobeItem(
            id = "real-bottom", name = "我的直筒裤", category = Category.BOTTOM,
            colorName = "浅灰", seasons = listOf(Season.ALL_SEASON),
            photoHash = "hash-real-bottom", createdAt = 1L, updatedAt = 1L,
        ),
        WardrobeItem(
            id = "real-dress", name = "我的连衣裙", category = Category.DRESS,
            colorName = "蜜桃粉", seasons = listOf(Season.SUMMER),
            photoHash = "hash-real-dress", createdAt = 1L, updatedAt = 1L,
        ),
        WardrobeItem(
            id = "real-outer", name = "我的大衣", category = Category.OUTERWEAR,
            colorName = "驼色", seasons = listOf(Season.WINTER),
            photoHash = "hash-real-outer", createdAt = 1L, updatedAt = 1L,
        ),
        WardrobeItem(
            id = "real-shoes", name = "我的乐福鞋", category = Category.SHOES,
            colorName = "黑色", seasons = listOf(Season.ALL_SEASON),
            photoHash = "hash-real-shoes", createdAt = 1L, updatedAt = 1L,
        ),
        WardrobeItem(
            id = "real-bag", name = "我的托特包", category = Category.BAG,
            colorName = "燕麦棕", seasons = listOf(Season.ALL_SEASON),
            photoHash = "hash-real-bag", createdAt = 1L, updatedAt = 1L,
        ),
    )

    private fun setSelectorReal(darkTheme: Boolean) {
        val photoFile = realPhotoFile()
        val items = realWardrobeItems().map(WardrobeItem::toSelectorItem)
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                ItemSelectorScreen(
                    onBack = {},
                    initialState = SelectorUiState.Content(items),
                    targetSlotLabel = "上衣",
                    // 锁态行进基准（Issue #550）：已锁定态独立行
                    targetLocked = true,
                    onToggleTargetLock = { true },
                    initialSelectedId = "real-top",
                    filters = selectorFiltersFor(items, "上衣"),
                    isDemo = false,
                    photoFileFor = { hash ->
                        if (hash == "hash-real-top") photoFile else null
                    },
                    // 搭配上下文特殊格（Issue #441）进基准：留空/AI 挑第一行
                    onLeaveEmpty = { true },
                    onAiPick = {
                        com.wenwen.wardrobe.ui.flowselector.SelectorAiPickResult(
                            itemId = "real-top",
                            reason = "按这套的风格，AI 挑了「我的针织衫」。",
                        )
                    },
                )
            }
        }
        // 真实照片 IO 解码完成再截（Issue #388 双遍复录实测 pass1 占位竞态）：
        // 等共享缓存命中 List600 档位，再等组合空闲，基准不随解码时机抖动。
        composeRule.waitUntil(timeoutMillis = 30_000) {
            SharedPhotoLoader.loader.peek(
                PhotoCacheKey("hash-real-top", PhotoVariant.List600),
            ) != null
        }
        composeRule.waitForIdle()
    }

    @Test fun selectorRealLight() {
        setSelectorReal(darkTheme = false)
        capture("src/test/screenshots/selector-real-light.png")
    }

    @Test fun selectorRealDark() {
        setSelectorReal(darkTheme = true)
        capture("src/test/screenshots/selector-real-dark.png")
    }

    @Test fun selectorEmptyLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ItemSelectorScreen(onBack = {}, isDemo = false)
            }
        }
        capture("src/test/screenshots/selector-empty-light.png")
    }

    @Test fun selectorEmptyDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                ItemSelectorScreen(onBack = {}, isDemo = false)
            }
        }
        capture("src/test/screenshots/selector-empty-dark.png")
    }

    private fun setShuffleReal(darkTheme: Boolean) {
        val photoFile = realPhotoFile()
        val outfit = TodayOutfit(
            id = "real-shuffle-1",
            weatherLine = "",
            reason = "我的大衣配针织衫，温柔又利落。",
            items = listOf(
                TodayItem("我的大衣", "驼色", GarmentKind.COAT, id = "real-outer"),
                TodayItem("我的针织衫", "奶白", GarmentKind.TOP, id = "real-top"),
                TodayItem("我的直筒裤", "浅灰", GarmentKind.BOTTOM, id = "real-bottom"),
                TodayItem("我的乐福鞋", "黑色", GarmentKind.SHOES, id = "real-shoes"),
                TodayItem("我的托特包", "燕麦棕", GarmentKind.BAG, id = "real-bag"),
            ),
        )
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                ShuffleScreen(
                    onBack = {},
                    onNavigate = {},
                    initialState = ShuffleUiState.Content(listOf(outfit)),
                    isDemo = false,
                    photoFileFor = { hash ->
                        if (hash == "hash-real-outer") photoFile else null
                    },
                    photoHashForItem = { id -> "hash-$id" },
                    onToggleLikeOutfit = { _, _ -> true },
                )
            }
        }
    }

    @Test fun shuffleRealLight() {
        setShuffleReal(darkTheme = false)
        capture("src/test/screenshots/shuffle-real-light.png")
    }

    @Test fun shuffleRealDark() {
        setShuffleReal(darkTheme = true)
        capture("src/test/screenshots/shuffle-real-dark.png")
    }

    @Composable
    private fun MatchWithBottomBar(
        state: MatchUiState,
        emptySlot: MatchSlot? = null,
        controller: com.wenwen.wardrobe.ui.match.MatchController =
            demoMatchController(emptySlot = emptySlot),
    ) {
        // 与 WenwenApp 一致：页面铺满整屏，底栏悬浮叠加，不用 Scaffold 预留高度。
        Box(Modifier.fillMaxSize()) {
            MatchScreen(
                onNavigate = {},
                state = state,
                controller = controller,
                isDemo = true,
                onSaveOutfit = {
                    SaveOutfitResult.Failure("演示数据不能保存。")
                },
                modifier = Modifier.fillMaxSize(),
            )
            WenwenBottomBar(
                selectedTab = WenwenRoute.Match,
                onSelectTab = {},
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }

    // Issue #313 证据：详情「用它搭一套」把本件换进搭配并锁定。
    // 外套位先空着，再用 selectAndLock 换进演示外套并锁定，截锁定态。
    private fun setMatchDetailLocked(darkTheme: Boolean) {
        val controller = demoMatchController(emptySlot = MatchSlot.OUTERWEAR)
        val coat = controller.poolItems.first { it.slot == MatchSlot.OUTERWEAR }
        check(controller.selectAndLock(coat)) { "selectAndLock 应成功" }
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                MatchWithBottomBar(MatchUiState.Content(), controller = controller)
            }
        }
    }

    @Test fun matchDetailLockedLight() {
        setMatchDetailLocked(darkTheme = false)
        capture("../docs/pr-evidence/detail-lock-match-light.png")
    }

    @Test fun matchDetailLockedDark() {
        setMatchDetailLocked(darkTheme = true)
        capture("../docs/pr-evidence/detail-lock-match-dark.png")
    }

    @Test fun matchContentLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { MatchWithBottomBar(MatchUiState.Content()) }
        }
        capture("src/test/screenshots/match-content-light.png")
    }

    @Test fun matchContentDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { MatchWithBottomBar(MatchUiState.Content()) }
        }
        capture("src/test/screenshots/match-content-dark.png")
    }

    @Test fun matchEmptySlotLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                MatchWithBottomBar(MatchUiState.Content(), emptySlot = MatchSlot.OUTERWEAR)
            }
        }
        capture("src/test/screenshots/match-empty-light.png")
    }

    @Test fun matchEmptySlotDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                MatchWithBottomBar(MatchUiState.Content(), emptySlot = MatchSlot.OUTERWEAR)
            }
        }
        capture("src/test/screenshots/match-empty-dark.png")
    }

    @Test fun matchLoadingLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { MatchWithBottomBar(MatchUiState.Loading) }
        }
        capture("src/test/screenshots/match-loading-light.png")
    }

    @Test fun matchLoadingDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { MatchWithBottomBar(MatchUiState.Loading) }
        }
        capture("src/test/screenshots/match-loading-dark.png")
    }

    @Test fun matchErrorLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                MatchWithBottomBar(
                    MatchUiState.Error("请再试一次，已选的单品不会丢。"),
                )
            }
        }
        capture("src/test/screenshots/match-error-light.png")
    }

    @Test fun matchErrorDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                MatchWithBottomBar(
                    MatchUiState.Error("请再试一次，已选的单品不会丢。"),
                )
            }
        }
        capture("src/test/screenshots/match-error-dark.png")
    }

    @Test fun matchRealLight() {
        setMatchReal(darkTheme = false)
        capture("src/test/screenshots/match-real-light.png")
    }

    @Test fun matchRealDark() {
        setMatchReal(darkTheme = true)
        capture("src/test/screenshots/match-real-dark.png")
    }

    /** 生产真实态（Issue #165）：真实单品名和照片、无演示徽标，缺图占位。 */
    private fun setMatchReal(darkTheme: Boolean) {
        val photoFile = java.io.File.createTempFile("match-real-shot", ".png")
        val bitmap = android.graphics.Bitmap.createBitmap(
            240, 300, android.graphics.Bitmap.Config.ARGB_8888,
        )
        bitmap.eraseColor(android.graphics.Color.rgb(185, 138, 94))
        photoFile.outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        fun realItem(id: String, category: Category, name: String, color: String) =
            WardrobeItem(
                id = id, name = name, category = category, colorName = color,
                photoHash = "hash-$id", createdAt = 1L, updatedAt = 1L,
            )
        val pool = listOf(
            realItem("real-top", Category.TOP, "我的针织衫", "奶白"),
            realItem("real-bottom", Category.BOTTOM, "我的直筒裤", "浅灰"),
            realItem("real-outer", Category.OUTERWEAR, "我的大衣", "驼色"),
            realItem("real-shoes", Category.SHOES, "我的乐福鞋", "黑色"),
            realItem("real-bag", Category.BAG, "我的托特包", "燕麦棕"),
        ).map(WardrobeItem::toMatchItem)
        val controller = MatchController(emptyList())
        controller.reconcilePool(pool)
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                Box(Modifier.fillMaxSize()) {
                    MatchScreen(
                        onNavigate = {},
                        state = MatchUiState.Content(),
                        controller = controller,
                        isDemo = false,
                        photoFileFor = { hash ->
                            if (hash == "hash-real-outer") photoFile else null
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                    WenwenBottomBar(
                        selectedTab = WenwenRoute.Match,
                        onSelectTab = {},
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription("我的大衣的照片")
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun matchEmptyWardrobeLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize()) {
                    MatchScreen(
                        onNavigate = {},
                        state = MatchUiState.EmptyWardrobe,
                        controller = MatchController(emptyList()),
                        isDemo = false,
                        modifier = Modifier.fillMaxSize(),
                    )
                    WenwenBottomBar(
                        selectedTab = WenwenRoute.Match,
                        onSelectTab = {},
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
        capture("src/test/screenshots/match-empty-wardrobe-light.png")
    }

    @Test fun matchEmptyWardrobeDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    MatchScreen(
                        onNavigate = {},
                        state = MatchUiState.EmptyWardrobe,
                        controller = MatchController(emptyList()),
                        isDemo = false,
                        modifier = Modifier.fillMaxSize(),
                    )
                    WenwenBottomBar(
                        selectedTab = WenwenRoute.Match,
                        onSelectTab = {},
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
        capture("src/test/screenshots/match-empty-wardrobe-dark.png")
    }


    // Issue #534 扇形展开态：纯展示 overlay 摆在搭配页上录制，
    // 锚点贴下装卡上沿（#598 四带权重后下装卡上沿 376dp）、
    // 高亮锁定、标签外置药丸，亮暗同定义。
    private fun setMatchFan(darkTheme: Boolean) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                Box(Modifier.fillMaxSize()) {
                    MatchWithBottomBar(MatchUiState.Content())
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    FanMenuOverlay(
                        state = FanMenuState(
                            slot = MatchSlot.BOTTOM,
                            anchor = androidx.compose.ui.geometry.Offset(
                                with(density) { 180.dp.toPx() },
                                with(density) { 376.dp.toPx() },
                            ),
                            direction = FanDirection.UP,
                            highlighted = FanAction.LOCK,
                        ),
                        locked = false,
                    )
                }
            }
        }
    }

    @Test fun matchFanLight() {
        setMatchFan(darkTheme = false)
        capture("src/test/screenshots/match-fan-light.png")
    }

    @Test fun matchFanDark() {
        setMatchFan(darkTheme = true)
        capture("src/test/screenshots/match-fan-dark.png")
    }

    @Test fun flowImportCaptureLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { CaptureFlowScreen(onBack = {}, initialState = demoCaptureState) }
        }
        capture("src/test/screenshots/flow-import-capture-light.png")
    }

    @Test fun flowImportCaptureDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { CaptureFlowScreen(onBack = {}, initialState = demoCaptureState) }
        }
        capture("src/test/screenshots/flow-import-capture-dark.png")
    }

    // 相机被拒降级（Issue #312）：已拍 3 件不隐藏，横幅非阻断。
    @Test fun flowImportCaptureDeniedLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                CaptureFlowScreen(
                    onBack = {},
                    initialState = demoCaptureState,
                    cameraDenied = true,
                    showRetryCamera = true,
                )
            }
        }
        capture("src/test/screenshots/flow-import-capture-denied-light.png")
    }

    @Test fun flowImportCaptureDeniedDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                CaptureFlowScreen(
                    onBack = {},
                    initialState = demoCaptureState,
                    cameraDenied = true,
                    showRetryCamera = true,
                )
            }
        }
        capture("src/test/screenshots/flow-import-capture-denied-dark.png")
    }

    // 质检软提示（Issue #336）：第2件过暗提示卡，可继续或移除换图。
    @Test fun flowImportCaptureQualityWarningLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                CaptureFlowScreen(onBack = {}, initialState = demoCaptureQualityWarningState)
            }
        }
        capture("src/test/screenshots/flow-import-capture-quality-warning-light.png")
    }

    @Test fun flowImportCaptureQualityWarningDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                CaptureFlowScreen(onBack = {}, initialState = demoCaptureQualityWarningState)
            }
        }
        capture("src/test/screenshots/flow-import-capture-quality-warning-dark.png")
    }

    // 近似图提示（Issue #337）：第2件可能同一件，继续录入或移除这张。
    @Test fun flowImportCaptureNearDuplicateLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                CaptureFlowScreen(onBack = {}, initialState = demoCaptureNearDuplicateState)
            }
        }
        capture("src/test/screenshots/flow-import-capture-near-duplicate-light.png")
    }

    @Test fun flowImportCaptureNearDuplicateDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                CaptureFlowScreen(onBack = {}, initialState = demoCaptureNearDuplicateState)
            }
        }
        capture("src/test/screenshots/flow-import-capture-near-duplicate-dark.png")
    }

    // 手动添加质检软提示（Issue #336）：入队后待确认页 notice 明示，可继续填或换图。
    @Test fun flowImportPendingQualityWarningLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = demoPendingState,
                    qualityNotice = "这张照片有点暗，可能看不清颜色和细节，可以继续，也可以换一张亮一点的",
                    qualityNoticeItemId = "pending-1",
                )
            }
        }
        capture("src/test/screenshots/flow-import-pending-quality-warning-light.png")
    }

    @Test fun flowImportPendingQualityWarningDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = demoPendingState,
                    qualityNotice = "这张照片有点暗，可能看不清颜色和细节，可以继续，也可以换一张亮一点的",
                    qualityNoticeItemId = "pending-1",
                )
            }
        }
        capture("src/test/screenshots/flow-import-pending-quality-warning-dark.png")
    }

    // 裁剪旋转编辑器（Issue #338）：合成位图 fixture，亮暗双份。
    @Test fun flowImportCropRotateLight() {
        setCropRotate(darkTheme = false)
        capture("src/test/screenshots/flow-import-crop-rotate-light.png")
    }

    @Test fun flowImportCropRotateDark() {
        setCropRotate(darkTheme = true)
        capture("src/test/screenshots/flow-import-crop-rotate-dark.png")
    }

    private fun setCropRotate(darkTheme: Boolean) {
        // 横图进 3:4 竖框，裁剪效果在基线图上看得见。
        val bitmap = android.graphics.Bitmap.createBitmap(
            800, 600, android.graphics.Bitmap.Config.ARGB_8888,
        )
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint()
        paint.color = android.graphics.Color.rgb(232, 216, 200)
        canvas.drawRect(0f, 0f, 800f, 600f, paint)
        paint.color = android.graphics.Color.rgb(214, 150, 160)
        canvas.drawRect(250f, 80f, 550f, 520f, paint)
        paint.color = android.graphics.Color.rgb(120, 90, 70)
        canvas.drawCircle(400f, 240f, 90f, paint)
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                Box(
                    Modifier.fillMaxSize()
                        .background(LocalWenwenColors.current.pageBackground)
                        .padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    PhotoCropRotateContent(
                        itemName = "米白针织开衫",
                        editorKey = "screenshot-crop",
                        bitmap = bitmap.asImageBitmap(),
                        processing = false,
                        errorText = null,
                        onCancel = {},
                        onConfirm = {},
                    )
                }
            }
        }
        composeRule.onNodeWithText("裁剪旋转").assertIsDisplayed()
        composeRule.onNodeWithText("用这张").assertIsDisplayed()
    }

    @Test fun flowImportPendingLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { PendingConfirmScreen(onBack = {}, initialState = demoPendingState) }
        }
        capture("src/test/screenshots/flow-import-pending-light.png")
    }

    @Test fun flowImportPendingDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { PendingConfirmScreen(onBack = {}, initialState = demoPendingState) }
        }
        capture("src/test/screenshots/flow-import-pending-dark.png")
    }

    @Test fun flowImportPendingDetailLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { PendingConfirmScreen(onBack = {}, initialState = demoPendingState) }
        }
        composeRule.onNodeWithContentDescription("米白针织开衫，上衣 · 针织衫，春秋 · 米棕 · 温柔/休闲，点开核对")
            .performClick()
        capture("src/test/screenshots/flow-import-pending-detail-light.png")
    }

    @Test fun flowImportPendingDetailDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { PendingConfirmScreen(onBack = {}, initialState = demoPendingState) }
        }
        composeRule.onNodeWithContentDescription("米白针织开衫，上衣 · 针织衫，春秋 · 米棕 · 温柔/休闲，点开核对")
            .performClick()
        capture("src/test/screenshots/flow-import-pending-detail-dark.png")
    }

    // 信任批 P0-5（Issue #311）：上身照识别行降承诺，待确认详情亮暗基准。
    // 待确认件由真实模拟识别管线生成，识别行文案不写死在夹具里。
    private fun wornSinglePendingState(): PendingUiState.Content {
        val hash = "b".repeat(64)
        val photo = ImportedPhoto(
            photoHash = hash,
            cutoutHash = null,
            files = PhotoTier.REQUIRED.associateWith { java.io.File("/tmp/$hash-${it.suffix}.webp") },
            deduplicated = false,
            totalBytes = 3,
        )
        val pending = kotlinx.coroutines.runBlocking {
            MockClothingRecognizer().recognize(photo, CaptureSource.WORN_SINGLE).pending
        }
        return PendingUiState.Content(listOf(pending))
    }

    @Test fun flowImportPendingWornSingleLight() {
        val state = wornSinglePendingState()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(onBack = {}, initialState = state, initialDetailItemId = state.items[0].id)
            }
        }
        composeRule.onNodeWithText("演示识别：上身照生成一件待确认").assertIsDisplayed()
        capture("src/test/screenshots/flow-import-pending-worn-single-light.png")
    }

    @Test fun flowImportPendingWornSingleDark() {
        val state = wornSinglePendingState()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                PendingConfirmScreen(onBack = {}, initialState = state, initialDetailItemId = state.items[0].id)
            }
        }
        composeRule.onNodeWithText("演示识别：上身照生成一件待确认").assertIsDisplayed()
        capture("src/test/screenshots/flow-import-pending-worn-single-dark.png")
    }

    @Test fun flowImportPendingMultiLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { PendingConfirmScreen(onBack = {}, initialState = demoPendingMultiState) }
        }
        composeRule.onNodeWithContentDescription("黑色皮鞋，鞋子，春秋，点开核对")
            .performClick()
        capture("src/test/screenshots/flow-import-pending-multi-light.png")
    }

    @Test fun flowImportPendingMultiDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { PendingConfirmScreen(onBack = {}, initialState = demoPendingMultiState) }
        }
        composeRule.onNodeWithContentDescription("黑色皮鞋，鞋子，春秋，点开核对")
            .performClick()
        capture("src/test/screenshots/flow-import-pending-multi-dark.png")
    }

    @Test fun manualEmptyFormLight() {
        val manual = manualPendingItem("pending-manual-shot", "f".repeat(64))
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = PendingUiState.Content(listOf(manual)),
                    initialDetailItemId = manual.id,
                )
            }
        }
        capture("src/test/screenshots/manual-empty-form-light.png")
    }

    @Test fun manualEmptyFormDark() {
        val manual = manualPendingItem("pending-manual-shot", "f".repeat(64))
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = PendingUiState.Content(listOf(manual)),
                    initialDetailItemId = manual.id,
                )
            }
        }
        capture("src/test/screenshots/manual-empty-form-dark.png")
    }

    @Test fun flowImportPendingBatchSeasonLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { PendingConfirmScreen(onBack = {}, initialState = demoPendingState) }
        }
        composeRule.onNodeWithContentDescription("批量处理").performClick()
        composeRule.onNodeWithContentDescription("全选").performClick()
        composeRule.onNodeWithContentDescription("批量改季节").performClick()
        composeRule.onNodeWithContentDescription("目标季节冬").performClick()
        captureDialog("src/test/screenshots/flow-import-pending-batch-season-light.png")
    }

    @Test fun flowImportPendingBatchSeasonDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { PendingConfirmScreen(onBack = {}, initialState = demoPendingState) }
        }
        composeRule.onNodeWithContentDescription("批量处理").performClick()
        composeRule.onNodeWithContentDescription("全选").performClick()
        composeRule.onNodeWithContentDescription("批量改季节").performClick()
        composeRule.onNodeWithContentDescription("目标季节冬").performClick()
        captureDialog("src/test/screenshots/flow-import-pending-batch-season-dark.png")
    }

    @Test fun flowImportPendingBatchUndoLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { PendingConfirmScreen(onBack = {}, initialState = demoPendingState) }
        }
        composeRule.onNodeWithContentDescription("批量处理").performClick()
        composeRule.onNodeWithContentDescription("全选").performClick()
        composeRule.onNodeWithContentDescription("确认可直接入库的 1 件").performClick()
        capture("src/test/screenshots/flow-import-pending-batch-undo-light.png")
    }

    @Test fun flowImportPendingBatchUndoDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { PendingConfirmScreen(onBack = {}, initialState = demoPendingState) }
        }
        composeRule.onNodeWithContentDescription("批量处理").performClick()
        composeRule.onNodeWithContentDescription("全选").performClick()
        composeRule.onNodeWithContentDescription("确认可直接入库的 1 件").performClick()
        capture("src/test/screenshots/flow-import-pending-batch-undo-dark.png")
    }

    @Test fun importMuseSummaryLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ImportScreen(
                    onBack = {},
                    initialState = demoImportState,
                    onMuseImport = {},
                    museSummary = MuseImportSummary(
                        packageId = "pkg-1",
                        state = MuseImportState.PARTIAL,
                        queued = 8,
                        skippedDuplicates = 1,
                        failed = 1,
                        totalItems = 10,
                        failures = listOf(
                            MuseImportFailure(
                                itemId = "item-002",
                                itemName = "黑色长裤",
                                reason = "这一件没存上，清出空间后重新导入这个包就能续上",
                            ),
                        ),
                    ),
                    onDismissMuseSummary = {},
                    onMuseSummaryGoPending = {},
                )
            }
        }
        captureDialog("src/test/screenshots/import-muse-summary-light.png")
    }

    @Test fun importMuseSummaryDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                ImportScreen(
                    onBack = {},
                    initialState = demoImportState,
                    onMuseImport = {},
                    museSummary = MuseImportSummary(
                        packageId = "pkg-1",
                        state = MuseImportState.PARTIAL,
                        queued = 8,
                        skippedDuplicates = 1,
                        failed = 1,
                        totalItems = 10,
                        failures = listOf(
                            MuseImportFailure(
                                itemId = "item-002",
                                itemName = "黑色长裤",
                                reason = "这一件没存上，清出空间后重新导入这个包就能续上",
                            ),
                        ),
                    ),
                    onDismissMuseSummary = {},
                    onMuseSummaryGoPending = {},
                )
            }
        }
        captureDialog("src/test/screenshots/import-muse-summary-dark.png")
    }

    @Test fun importContentLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { ImportScreen(onBack = {}, initialState = demoImportState) }
        }
        capture("src/test/screenshots/import-content-light.png")
    }

    @Test fun importContentDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { ImportScreen(onBack = {}, initialState = demoImportState) }
        }
        capture("src/test/screenshots/import-content-dark.png")
    }

    @Test fun importManualEntryLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { ImportScreen(onBack = {}, initialState = demoImportState) }
        }
        composeRule.onNodeWithContentDescription("手动添加 · 拍一张").performScrollTo()
        capture("src/test/screenshots/import-manual-entry-light.png")
    }

    @Test fun importManualEntryDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { ImportScreen(onBack = {}, initialState = demoImportState) }
        }
        composeRule.onNodeWithContentDescription("手动添加 · 拍一张").performScrollTo()
        capture("src/test/screenshots/import-manual-entry-dark.png")
    }

    @Test fun importEmptyLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ImportScreen(onBack = {}, initialState = ImportUiState.Empty)
            }
        }
        capture("src/test/screenshots/import-empty-light.png")
    }

    // Issue #387 补欠基准：import-empty 此前只有 light，补 dark 双份齐全。
    @Test fun importEmptyDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                ImportScreen(onBack = {}, initialState = ImportUiState.Empty)
            }
        }
        capture("src/test/screenshots/import-empty-dark.png")
    }

    @Test fun importCameraDeniedLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ImportScreen(onBack = {}, initialState = ImportUiState.CameraDenied)
            }
        }
        capture("src/test/screenshots/import-camera-denied-light.png")
    }

    // 录入页被拒有内容（Issue #312）：横幅置顶，品类与待确认照常可达。
    @Test fun importDeniedContentLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ImportScreen(
                    onBack = {},
                    initialState = demoImportState.copy(pendingCount = 3),
                    cameraDenied = true,
                    onAlbumImport = {},
                    onRetryOpenCamera = {},
                )
            }
        }
        capture("src/test/screenshots/import-denied-content-light.png")
    }

    @Test fun importDeniedContentDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                ImportScreen(
                    onBack = {},
                    initialState = demoImportState.copy(pendingCount = 3),
                    cameraDenied = true,
                    onAlbumImport = {},
                    onRetryOpenCamera = {},
                )
            }
        }
        capture("src/test/screenshots/import-denied-content-dark.png")
    }

    @Test fun importCameraDeniedDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                ImportScreen(onBack = {}, initialState = ImportUiState.CameraDenied)
            }
        }
        capture("src/test/screenshots/import-camera-denied-dark.png")
    }

    @Test fun styleContentLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { StyleScreen(onBack = {}, initialState = StyleUiState.Content(demoStyleProfile)) }
        }
        capture("src/test/screenshots/style-content-light.png")
    }

    @Test fun styleContentDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { StyleScreen(onBack = {}, initialState = StyleUiState.Content(demoStyleProfile)) }
        }
        capture("src/test/screenshots/style-content-dark.png")
    }

    @Test fun styleInsufficientLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                StyleScreen(onBack = {}, initialState = StyleUiState.Insufficient)
            }
        }
        capture("src/test/screenshots/style-insufficient-light.png")
    }

    @Test fun styleInsufficientDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                StyleScreen(onBack = {}, initialState = StyleUiState.Insufficient)
            }
        }
        capture("src/test/screenshots/style-insufficient-dark.png")
    }

    // Issue #144：20 编辑共用参数组件，02 筛选已选态。
    @Test fun editItemLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { EditItemScreenshotContent() }
        }
        capture("src/test/screenshots/edit-item-light.png")
    }

    @Test fun editItemDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { EditItemScreenshotContent() }
        }
        capture("src/test/screenshots/edit-item-dark.png")
    }

    // Issue #239：编辑真实态显真照片，换照片入口在照片旁。
    @Test fun editItemRealLight() {
        setEditItemReal(darkTheme = false)
        capture("src/test/screenshots/edit-item-real-light.png")
    }

    @Test fun editItemRealDark() {
        setEditItemReal(darkTheme = true)
        capture("src/test/screenshots/edit-item-real-dark.png")
    }

    private fun setEditItemReal(darkTheme: Boolean) {
        val photoFile = java.io.File.createTempFile("edit-real-shot", ".png")
        val bitmap = android.graphics.Bitmap.createBitmap(
            240, 300, android.graphics.Bitmap.Config.ARGB_8888,
        )
        bitmap.eraseColor(android.graphics.Color.rgb(185, 138, 94))
        photoFile.outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                EditItemScreen(
                    onBack = {},
                    initialState = EditUiState.Content(
                        EditableItem(
                            id = "real-cardigan",
                            name = "米白针织开衫",
                            categoryLabel = "上衣 · 针织开衫",
                            seasonLabel = "春季、秋季",
                            photoLabel = "已录入照片",
                            category = Category.TOP,
                            seasons = setOf(Season.SPRING, Season.AUTUMN),
                            photoHash = "hash-cardigan",
                            hasPhoto = true,
                        ),
                    ),
                    photoFileFor = { hash ->
                        if (hash == "hash-cardigan") photoFile else null
                    },
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("已录入照片")
                .fetchSemanticsNodes().isEmpty()
        }
    }

    @Composable
    private fun EditItemScreenshotContent() {
        EditItemScreen(
            onBack = {},
            initialState = EditUiState.Content(
                EditableItem(
                    id = "demo-cardigan",
                    name = "米白针织开衫",
                    categoryLabel = "上衣 · 针织开衫",
                    seasonLabel = "春季、秋季",
                    category = Category.TOP,
                    seasons = setOf(Season.SPRING, Season.AUTUMN),
                    tagParams = demoPendingParams(),
                ),
            ),
        )
    }

    @Test fun wardrobeFilterLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { WardrobeFilterScreenshotContent() }
        }
        capture("src/test/screenshots/wardrobe-filter-light.png")
    }

    @Test fun wardrobeFilterDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { WardrobeFilterScreenshotContent() }
        }
        capture("src/test/screenshots/wardrobe-filter-dark.png")
    }

    // 筛选抽屉展开态（Issue #361/#651）：即时生效含品类件数、季节、色系与非默认排序，
    // 361x800 亮暗基准，截抽屉内容贴底，与展开、收起三态成组。
    @Test fun wardrobeFilterDrawerLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeFilterDrawerScreenshotContent()
            }
        }
        capture("src/test/screenshots/wardrobe-filter-drawer-light.png")
    }

    @Test fun wardrobeFilterDrawerDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                WardrobeFilterDrawerScreenshotContent()
            }
        }
        capture("src/test/screenshots/wardrobe-filter-drawer-dark.png")
    }

    @Composable
    private fun WardrobeFilterDrawerScreenshotContent() {
        Box(
            Modifier.fillMaxSize()
                .background(LocalWenwenColors.current.pageBackground),
            contentAlignment = Alignment.BottomCenter,
        ) {
            WardrobeFilterDrawerContent(
                category = WardrobeFilter.TOP,
                paramFilter = WardrobeParamFilter(
                    seasons = setOf(Season.SPRING),
                    colorFamily = ColorFamily.BEIGE_BROWN,
                ),
                sort = WardrobeSort.NAME,
                categoryCounts = wardrobeCategoryCounts(
                    demoWardrobeEntries.map { it.category },
                ),
                onCommit = { _, _, _ -> },
                onReset = {},
            )
        }
    }

    // 参数选择抽屉四态（Issue #365）：展开已选 2、已选满 3、未选满 1、
    // 选满再点提示，361x800 亮暗基准，截抽屉内容贴底。
    @Test fun paramSheetExpandedLight() { paramSheetShot(false, 2, "expanded") }
    @Test fun paramSheetExpandedDark() { paramSheetShot(true, 2, "expanded") }
    @Test fun paramSheetFullLight() { paramSheetShot(false, 3, "full") }
    @Test fun paramSheetFullDark() { paramSheetShot(true, 3, "full") }
    @Test fun paramSheetNotFullLight() { paramSheetShot(false, 1, "notfull") }
    @Test fun paramSheetNotFullDark() { paramSheetShot(true, 1, "notfull") }
    @Test fun paramSheetHintLight() { paramSheetShot(false, 3, "hint") }
    @Test fun paramSheetHintDark() { paramSheetShot(true, 3, "hint") }

    private fun paramSheetShot(darkTheme: Boolean, selectedCount: Int, state: String) {
        val spec = paramSpec(com.wenwen.wardrobe.domain.model.TagParamField.OCCASIONS)
        val keys = listOf(Occasion.DAILY, Occasion.WORK, Occasion.DATE)
            .take(selectedCount).map { it.name }.toSet()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                Box(
                    Modifier.fillMaxSize()
                        .background(LocalWenwenColors.current.pageBackground),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    ParamOptionSheetContent(
                        title = spec.title,
                        options = spec.options,
                        selectedKeys = keys,
                        multi = spec.multi,
                        maxSelect = spec.maxSelect,
                        onConfirm = {},
                        onDismiss = {},
                    )
                }
            }
        }
        if (state == "hint") {
            composeRule.onNodeWithContentDescription("聚会").performClick()
            composeRule.onNodeWithText("最多选择 3 个场合").assertIsDisplayed()
        }
        capture(
            "src/test/screenshots/param-sheet-$state-" +
                if (darkTheme) "dark.png" else "light.png",
        )
    }

    // 参数抽屉改后整抽屉证据（Issue #365）：与改前 main 同定义截
    // ModalBottomSheet 全屏遮罩加抽屉，拼 docs/pr-evidence/365-compare。
    @Test fun paramSheetAfterLight() { paramSheetAfter(false) }
    @Test fun paramSheetAfterDark() { paramSheetAfter(true) }

    private fun paramSheetAfter(darkTheme: Boolean) {
        val spec = paramSpec(com.wenwen.wardrobe.domain.model.TagParamField.OCCASIONS)
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                Box(
                    Modifier.fillMaxSize()
                        .background(LocalWenwenColors.current.pageBackground),
                )
                ParamOptionSheet(
                    title = spec.title,
                    options = spec.options,
                    selectedKeys = setOf(
                        Occasion.DAILY.name, Occasion.WORK.name, Occasion.DATE.name,
                    ),
                    multi = spec.multi,
                    maxSelect = spec.maxSelect,
                    onConfirm = {},
                    onDismiss = {},
                )
            }
        }
        captureDialog(
            "../docs/pr-evidence/365-after-" +
                if (darkTheme) "dark.png" else "light.png",
        )
    }

    // 升级弹窗（Issue #157）：标题版本号，正文升级详情，361x800 亮暗。
    // 截真实弹窗窗口（全屏遮罩加卡片），取最后一个 root。
    @Test fun updateDialogLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { UpdateDialogScreenshotContent() }
        }
        captureDialog("src/test/screenshots/update-dialog-light.png")
    }

    @Test fun updateDialogDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { UpdateDialogScreenshotContent() }
        }
        captureDialog("src/test/screenshots/update-dialog-dark.png")
    }

    // 更新日志二级页（Issue #400 方案 A）：长日志独立滚动，
    // 无底栏无悬浮按钮，361x800 亮暗。固定长文夹具不依赖真实缓存。
    private fun setUpdateChangelog(darkTheme: Boolean) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                UpdateChangelogScreen(
                    onBack = {},
                    initialState = SettingsDetailState(
                        versionName = "0.1.0-test.34",
                        channelLabel = "测试版 · 点按切换",
                        updatePhase = UpdatePhase.UpToDate("刚刚"),
                        changelogVersion = "0.1.0-test.34",
                        changelogCachedLabel = "刚刚",
                        changelogFull = "多了什么：\n" +
                            "- 更新日志改到独立页面查看，长文自己滚动，底部按钮不再压住文字。\n" +
                            "- 界面顶栏统一，四个主页和二级页的标题位置一致。\n" +
                            "- 天气入口换新图标，点按还是打开本地天气。\n\n" +
                            "改好了什么：\n" +
                            "- 试穿配置可以导入文件，不用再手填长令牌。\n" +
                            "- 字体大小滑杆在设置里调整后，各页面同步生效。\n" +
                            "- 滑动换一套的手感更跟手，锁定抽屉不再跳动。\n\n" +
                            "使用说明：\n" +
                            "在应用更新页点更新日志就能看这一版的全部变化，返回后渠道、更新源和检查状态都保留。\n" +
                            "下载校验失败会保留旧版，可以重新下载；安装需要系统确认。\n\n" +
                            "这一版还调整了这些地方：\n" +
                            "- 今日页天气入口只留图标，点按打开本地天气，找不到时明说。\n" +
                            "- 衣橱搜索和筛选收成一行，列表能多看一排衣服。\n" +
                            "- 搭配页预览占满宽度，锁定和替换的操作行更紧凑。\n" +
                            "- 录入时先看待确认总览，不确定的再逐件确认。\n" +
                            "- 单品详情可以左右滑看多张照片，封面单独标记。\n" +
                            "- 设置页更新日志入口显示缓存时间，没有缓存时如实说明。\n" +
                            "- 主题外观支持跟随系统、亮色、暗色三选，照片不随暗色变暗。\n" +
                            "- 字体大小从百分之八十到百分之一百四十可调，只影响内容区。\n\n" +
                            "- 备份提醒只在站内提示，不发推送打扰。\n" +
                            "- 通知权限被关时明示原因，可去系统设置开启。\n" +
                            "- 隐私页导出不含凭据，清空全部二次确认。\n" +
                            "- 关于页版本渠道明示，反馈记录在本机。\n" +
                            "- 提醒时间用步进选择，取消不改值。\n" +
                            "- 更新源三选弹窗保存前校验，旧配置不提前写入。\n\n" +
                            "- 收藏和喜欢分开列，引用已删单品时本页提示可移除。\n" +
                            "- 洗牌和启动动画保留，换一套只换不记态度。\n" +
                            "- 喜欢、收藏、就穿这套三意图分开，滑动可撤销。\n" +
                            "- 每日推荐十套，真实组合不足时如实显示实际套数。\n" +
                            "- 照片录入复制压缩进应用目录，相册原图删除不影响。\n\n" +
                            "- 录入必填标签不超过三个，必填项明示。\n" +
                            "- 真人试穿只在定版时生成，不提前消耗。\n" +
                            "- 推送每天最多一条，不用愧疚话术。\n" +
                            "- 搭配保留锁定和替换，保存允许不满五件。\n" +
                            "- 数据默认只存本机，无账号无登录。\n\n" +
                            "最后一行：长日志滚到这里完整可见，没有按钮压住文字。",
                    ),
                )
            }
        }
    }

    // 应用更新与关于页（Issue #675 片2 删假功能后补基准）：361x800 亮暗。
    @Test fun updateSettingsLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                UpdateSettingsScreen(onBack = {}, initialState = demoSettingsDetailState)
            }
        }
        capture("src/test/screenshots/update-settings-light.png")
    }

    @Test fun updateSettingsDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                UpdateSettingsScreen(onBack = {}, initialState = demoSettingsDetailState)
            }
        }
        capture("src/test/screenshots/update-settings-dark.png")
    }

    @Test fun aboutSettingsLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                AboutSettingsScreen(onBack = {}, initialState = demoSettingsDetailState)
            }
        }
        capture("src/test/screenshots/about-settings-light.png")
    }

    @Test fun aboutSettingsDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                AboutSettingsScreen(onBack = {}, initialState = demoSettingsDetailState)
            }
        }
        capture("src/test/screenshots/about-settings-dark.png")
    }

    @Test fun updateChangelogLight() {
        setUpdateChangelog(darkTheme = false)
        capture("src/test/screenshots/update-changelog-light.png")
    }

    @Test fun updateChangelogDark() {
        setUpdateChangelog(darkTheme = true)
        capture("src/test/screenshots/update-changelog-dark.png")
    }

    // 半自动队列同意弹窗（Issue #264）：361x800 亮暗，文案 v1 全文。
    @Test fun tryOnConsentDialogLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                Box(
                    Modifier.fillMaxSize()
                        .background(LocalWenwenColors.current.pageBackground),
                )
                TryOnConsentScreenshotContent()
            }
        }
        capture("src/test/screenshots/tryon-consent-light.png")
    }

    @Test fun tryOnConsentDialogDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                Box(
                    Modifier.fillMaxSize()
                        .background(LocalWenwenColors.current.pageBackground),
                )
                TryOnConsentScreenshotContent()
            }
        }
        capture("src/test/screenshots/tryon-consent-dark.png")
    }

    // 完成通知权限说明（Issue #446）：首次点生成出现一次，361x800 亮暗。
    @Test fun tryOnNotificationAskLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                Box(
                    Modifier.fillMaxSize()
                        .background(LocalWenwenColors.current.pageBackground),
                )
                TryOnNotificationAskScreenshotContent()
            }
        }
        capture("src/test/screenshots/tryon-notification-ask-light.png")
    }

    @Test fun tryOnNotificationAskDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                Box(
                    Modifier.fillMaxSize()
                        .background(LocalWenwenColors.current.pageBackground),
                )
                TryOnNotificationAskScreenshotContent()
            }
        }
        capture("src/test/screenshots/tryon-notification-ask-dark.png")
    }

    // 试穿就绪顶部浮层（#446 并入 #547）：带查看动作，361x800 亮暗。
    @Test fun tryOnReadyBannerLight() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                Box(
                    Modifier.fillMaxSize()
                        .background(LocalWenwenColors.current.pageBackground),
                ) {
                    TopNoticeHost(
                        remember {
                            TopNoticeController().also {
                                it.show(
                                    "试穿图好了，点开看上身效果",
                                    TopNoticeKind.SUCCESS,
                                    actionLabel = "查看",
                                ) {}
                            }
                        },
                    )
                }
            }
        }
        capture("src/test/screenshots/tryon-ready-banner-light.png")
    }

    @Test fun tryOnReadyBannerDark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                Box(
                    Modifier.fillMaxSize()
                        .background(LocalWenwenColors.current.pageBackground),
                ) {
                    TopNoticeHost(
                        remember {
                            TopNoticeController().also {
                                it.show(
                                    "试穿图好了，点开看上身效果",
                                    TopNoticeKind.SUCCESS,
                                    actionLabel = "查看",
                                ) {}
                            }
                        },
                    )
                }
            }
        }
        capture("src/test/screenshots/tryon-ready-banner-dark.png")
    }

    // 顶部浮层四档语义徽章（#631）：成功/错误/信息/进度，361x800 亮暗。
    private fun setTopNoticeKind(kind: TopNoticeKind, darkTheme: Boolean) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                Box(
                    Modifier.fillMaxSize()
                        .background(LocalWenwenColors.current.pageBackground),
                ) {
                    TopNoticeHost(
                        remember {
                            TopNoticeController().also {
                                when (kind) {
                                    TopNoticeKind.SUCCESS ->
                                        it.show("已添加 12 件", kind, actionLabel = "撤销") {}
                                    TopNoticeKind.ERROR ->
                                        it.show("导入失败，换个文件试试", kind)
                                    TopNoticeKind.INFO -> it.show("已收藏", kind)
                                    TopNoticeKind.PROGRESS -> it.showProgress("试穿生成中")
                                }
                            }
                        },
                    )
                }
            }
        }
    }

    @Test fun topNoticeSuccessLight() {
        setTopNoticeKind(TopNoticeKind.SUCCESS, false)
        capture("src/test/screenshots/top-notice-success-light.png")
    }

    @Test fun topNoticeSuccessDark() {
        setTopNoticeKind(TopNoticeKind.SUCCESS, true)
        capture("src/test/screenshots/top-notice-success-dark.png")
    }

    @Test fun topNoticeErrorLight() {
        setTopNoticeKind(TopNoticeKind.ERROR, false)
        capture("src/test/screenshots/top-notice-error-light.png")
    }

    @Test fun topNoticeErrorDark() {
        setTopNoticeKind(TopNoticeKind.ERROR, true)
        capture("src/test/screenshots/top-notice-error-dark.png")
    }

    @Test fun topNoticeInfoLight() {
        setTopNoticeKind(TopNoticeKind.INFO, false)
        capture("src/test/screenshots/top-notice-info-light.png")
    }

    @Test fun topNoticeInfoDark() {
        setTopNoticeKind(TopNoticeKind.INFO, true)
        capture("src/test/screenshots/top-notice-info-dark.png")
    }

    @Test fun topNoticeProgressLight() {
        setTopNoticeKind(TopNoticeKind.PROGRESS, false)
        capture("src/test/screenshots/top-notice-progress-light.png")
    }

    @Test fun topNoticeProgressDark() {
        setTopNoticeKind(TopNoticeKind.PROGRESS, true)
        capture("src/test/screenshots/top-notice-progress-dark.png")
    }

    // 试穿设置页（Issue #675 从隐私页拆出）：未配置默认关闭，361x800 亮暗。
    @Test fun tryOnSettingsLight() {
        setTryOnSettings(darkTheme = false)
        capture("src/test/screenshots/tryon-settings-light.png")
    }

    @Test fun tryOnSettingsDark() {
        setTryOnSettings(darkTheme = true)
        capture("src/test/screenshots/tryon-settings-dark.png")
    }

    // 试穿配置已配置卡加连通性三步（Issue #402 四屏之三），361x800 亮暗。
    @Test fun privacyTryOnConfiguredLight() {
        setTryOnConfigured(darkTheme = false)
        capture("src/test/screenshots/privacy-tryon-configured-light.png")
    }

    @Test fun privacyTryOnConfiguredDark() {
        setTryOnConfigured(darkTheme = true)
        capture("src/test/screenshots/privacy-tryon-configured-dark.png")
    }

    private fun setTryOnConfigured(darkTheme: Boolean) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                Box(
                    Modifier.fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(16.dp),
                ) {
                    TryOnQueueConfigCard(
                        config = TryOnSemiAuto.Config(
                            baseUrl = "https://tryon.example.com",
                            token = "demo-token-0123456789-8F3A",
                            // 2027-03-21T00:00:00Z，基准环境时区 UTC。
                            expiresAtMillis = 1805587200000L,
                            keyId = "tryon-config-2026-12-a",
                            issuer = TryOnConfigImport.ISSUER,
                        ),
                        freshness = TryOnConfigImport.ConfigFreshness.ACTIVE,
                        health = TryOnConfigImport.HealthResult(
                            listOf(true, true, true), null,
                        ),
                        busy = false,
                        onImport = {},
                        onScan = {},
                        onShortCode = {},
                        onManual = {},
                        onRetest = {},
                        onClear = {},
                    )
                }
            }
        }
    }

    // 输入短码整屏形态（Issue #645 片 2）：假码 1234 5678 只作排版
    // 证据，不是真码；361x800 亮暗进基准目录。
    @Test fun privacyTryOnShortCodeLight() {
        setTryOnShortCode(darkTheme = false)
        capture("src/test/screenshots/privacy-tryon-short-code-light.png")
    }

    @Test fun privacyTryOnShortCodeDark() {
        setTryOnShortCode(darkTheme = true)
        capture("src/test/screenshots/privacy-tryon-short-code-dark.png")
    }

    private fun setTryOnShortCode(darkTheme: Boolean) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                Box(
                    Modifier.fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    TryOnShortCodeScreenshotContent(
                        initialCode = "12345678",
                        onRedeem = {},
                        onDismiss = {},
                    )
                }
            }
        }
    }

    // 短码兑换失败弹窗（Issue #645 终审 P1）：兑换类失败与文件导入
    // 共用失败弹窗，旧配置保留说明加重试与改用手动填写出口都在
    // 弹窗里；361x800 亮暗进基准目录，已有旧配置形态。
    @Test fun privacyTryOnShortCodeFailureLight() {
        setTryOnShortCodeFailure(darkTheme = false)
        captureDialog(
            "src/test/screenshots/privacy-tryon-short-code-failure-light.png",
        )
    }

    @Test fun privacyTryOnShortCodeFailureDark() {
        setTryOnShortCodeFailure(darkTheme = true)
        captureDialog(
            "src/test/screenshots/privacy-tryon-short-code-failure-dark.png",
        )
    }

    private fun setTryOnShortCodeFailure(darkTheme: Boolean) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                Box(
                    Modifier.fillMaxSize()
                        .background(LocalWenwenColors.current.pageBackground),
                )
                TryOnImportFailureDialog(
                    failure = TryOnConfigImport.Failure.CODE_INVALID,
                    hadConfig = true,
                    onRetry = {},
                    onManual = {},
                    onDismiss = {},
                )
            }
        }
    }

    // 扫码导入整屏形态（Issue #645 片 3）：相册主路径加拍照入口，
    // 基准不放真二维码图；361x800 亮暗进基准目录。
    @Test fun privacyTryOnQrScanLight() {
        setTryOnQrScan(darkTheme = false, failure = null)
        capture("src/test/screenshots/privacy-tryon-qr-scan-light.png")
    }

    @Test fun privacyTryOnQrScanDark() {
        setTryOnQrScan(darkTheme = true, failure = null)
        capture("src/test/screenshots/privacy-tryon-qr-scan-dark.png")
    }

    // 扫码解码失败态（Issue #645 片 3）：没找到二维码明说，
    // 相册、输入短码、导入配置文件出口都在；361x800 亮暗。
    @Test fun privacyTryOnQrScanFailureLight() {
        setTryOnQrScan(
            darkTheme = false,
            failure = TryOnConfigImport.Failure.QR_NOT_FOUND,
        )
        capture("src/test/screenshots/privacy-tryon-qr-scan-failure-light.png")
    }

    @Test fun privacyTryOnQrScanFailureDark() {
        setTryOnQrScan(
            darkTheme = true,
            failure = TryOnConfigImport.Failure.QR_NOT_FOUND,
        )
        capture("src/test/screenshots/privacy-tryon-qr-scan-failure-dark.png")
    }

    private fun setTryOnQrScan(
        darkTheme: Boolean,
        failure: TryOnConfigImport.Failure?,
    ) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                Box(
                    Modifier.fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    TryOnQrScanScreenshotContent(
                        failure = failure,
                        onDismiss = {},
                    )
                }
            }
        }
    }

    // 确认导入与导入失败弹窗证据（Issue #402 四屏之二、四）：
    // AlertDialog 窗口按内容 wrap，不进 361x800 基准目录。
    @Test fun tryOnImportConfirmDialogLight() {
        setTryOnImportConfirm(darkTheme = false)
        captureDialog("../docs/pr-evidence/tryon-import-confirm-light.png")
    }

    @Test fun tryOnImportConfirmDialogDark() {
        setTryOnImportConfirm(darkTheme = true)
        captureDialog("../docs/pr-evidence/tryon-import-confirm-dark.png")
    }

    private fun setTryOnImportConfirm(darkTheme: Boolean) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                TryOnImportConfirmDialog(
                    staged = TryOnConfigImport.StagedConfig(
                        issuer = TryOnConfigImport.ISSUER,
                        keyId = "tryon-config-2026-12-a",
                        queueUrl = "https://tryon.example.com",
                        token = "demo-token-0123456789-8F3A",
                        expiresAtMillis = 1805587200000L,
                    ),
                    oldHostLabel = "old.example.com",
                    busy = false,
                    onConfirm = {},
                    onDismiss = {},
                )
            }
        }
    }

    @Test fun tryOnImportFailureDialogLight() {
        setTryOnImportFailure(darkTheme = false)
        captureDialog("../docs/pr-evidence/tryon-import-failure-light.png")
    }

    @Test fun tryOnImportFailureDialogDark() {
        setTryOnImportFailure(darkTheme = true)
        captureDialog("../docs/pr-evidence/tryon-import-failure-dark.png")
    }

    private fun setTryOnImportFailure(darkTheme: Boolean) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                TryOnImportFailureDialog(
                    failure = TryOnConfigImport.Failure.TOKEN_INVALID,
                    hadConfig = true,
                    onRetry = {},
                    onManual = {},
                    onDismiss = {},
                )
            }
        }
    }

    // 隐私页导出确认弹窗（Issue #315）：点导出行打开弹窗，截弹窗窗口亮暗。
    // AlertDialog 窗口按内容 wrap，不进 361x800 基准目录，证据图放 docs/pr-evidence。
    @Test fun privacyExportDialogLight() {
        setPrivacyExportDialog(darkTheme = false)
        captureDialog("../docs/pr-evidence/privacy-export-dialog-light.png")
    }

    @Test fun privacyExportDialogDark() {
        setPrivacyExportDialog(darkTheme = true)
        captureDialog("../docs/pr-evidence/privacy-export-dialog-dark.png")
    }

    private fun setPrivacyExportDialog(darkTheme: Boolean) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                PrivacySettingsScreen(onBack = {})
            }
        }
        composeRule.onNodeWithContentDescription("导出我的数据，把数据文件存到别处")
            .performScrollTo().performClick()
        composeRule.onNodeWithText("把衣橱、记录、设置和衣服照片存成一个文件", substring = true)
            .assertIsDisplayed()
    }

    private fun setTryOnSettings(darkTheme: Boolean) {
        val filesDir = java.nio.file.Files.createTempDirectory("tryon-semi").toFile()
        val cipher = object : SecretCipher {
            override fun encrypt(plain: String): String = plain
            override fun decrypt(cipherText: String): String = cipherText
        }
        val controller = TryOnSemiAutoController(
            store = TryOnSemiAutoStore(filesDir, cipher),
            queueStore = TryOnQueueStore(filesDir),
        )
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme) {
                TryOnSettingsScreen(onBack = {}, semiAuto = controller)
            }
        }
    }

    // 27 主题外观内容字体滑杆（Issue #122）：361x800 亮暗，100% 与 140% 两档。
    @Test fun themeFontLight100() {
        setThemeFont(darkTheme = false, percent = 100)
        capture("src/test/screenshots/theme-font-light-100.png")
    }

    @Test fun themeFontDark100() {
        setThemeFont(darkTheme = true, percent = 100)
        capture("src/test/screenshots/theme-font-dark-100.png")
    }

    @Test fun themeFontLight140() {
        setThemeFont(darkTheme = false, percent = 140)
        capture("src/test/screenshots/theme-font-light-140.png")
    }

    @Test fun themeFontDark140() {
        setThemeFont(darkTheme = true, percent = 140)
        capture("src/test/screenshots/theme-font-dark-140.png")
    }

    // Issue #122a：补 80% 主题页基准，三档 80/100/140 齐全。
    @Test fun themeFontLight80() {
        setThemeFont(darkTheme = false, percent = 80)
        capture("src/test/screenshots/theme-font-light-80.png")
    }

    @Test fun themeFontDark80() {
        setThemeFont(darkTheme = true, percent = 80)
        capture("src/test/screenshots/theme-font-dark-80.png")
    }

    // Issue #122a：内容页 140% 截断/换行基准（今日/衣橱/搭配/详情，361x800 亮暗）。
    // 与各页 100% 内容态同一夹具，只改 contentFontScalePercent，底栏不缩放。
    @Test fun todayFont140Light() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false, contentFontScalePercent = 140) {
                TodayWithBottomBar(ShuffleUiState.Content(demoShuffleOutfits))
            }
        }
        capture("src/test/screenshots/today-font140-light.png")
    }

    @Test fun todayFont140Dark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true, contentFontScalePercent = 140) {
                TodayWithBottomBar(ShuffleUiState.Content(demoShuffleOutfits))
            }
        }
        capture("src/test/screenshots/today-font140-dark.png")
    }

    @Test fun wardrobeFont140Light() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false, contentFontScalePercent = 140) {
                WardrobeWithBottomBar(
                    WardrobeUiState.Content(demoWardrobeEntries),
                    isDemo = true,
                )
            }
        }
        capture("src/test/screenshots/wardrobe-font140-light.png")
    }

    @Test fun wardrobeFont140Dark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true, contentFontScalePercent = 140) {
                WardrobeWithBottomBar(
                    WardrobeUiState.Content(demoWardrobeEntries),
                    isDemo = true,
                )
            }
        }
        capture("src/test/screenshots/wardrobe-font140-dark.png")
    }

    @Test fun matchFont140Light() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false, contentFontScalePercent = 140) {
                MatchWithBottomBar(MatchUiState.Content())
            }
        }
        capture("src/test/screenshots/match-font140-light.png")
    }

    @Test fun matchFont140Dark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true, contentFontScalePercent = 140) {
                MatchWithBottomBar(MatchUiState.Content())
            }
        }
        capture("src/test/screenshots/match-font140-dark.png")
    }

    @Test fun wardrobeCategoryFont140Light() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false, contentFontScalePercent = 140) {
                CategoryDetailScreen(
                    category = WardrobeCategory.TOP,
                    items = demoCategoryItems(),
                    focusItemId = "demo-knit",
                    isDemo = true,
                    reduceMotion = true,
                    returnIntroToken = 1L,
                )
            }
        }
        capture("src/test/screenshots/wardrobe-category-font140-light.png")
    }

    @Test fun wardrobeCategoryFont140Dark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true, contentFontScalePercent = 140) {
                CategoryDetailScreen(
                    category = WardrobeCategory.TOP,
                    items = demoCategoryItems(),
                    focusItemId = "demo-knit",
                    isDemo = true,
                    reduceMotion = true,
                    returnIntroToken = 1L,
                )
            }
        }
        capture("src/test/screenshots/wardrobe-category-font140-dark.png")
    }

    @Test fun itemDetailFont140Light() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false, contentFontScalePercent = 140) {
                ItemDetailScreen(onBack = {}, onNavigate = {}, initialState = ItemDetailUiState.Content(ItemDetailData()), isDemo = true)
            }
        }
        capture("src/test/screenshots/item-detail-font140-light.png")
    }

    @Test fun itemDetailFont140Dark() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true, contentFontScalePercent = 140) {
                ItemDetailScreen(onBack = {}, onNavigate = {}, initialState = ItemDetailUiState.Content(ItemDetailData()), isDemo = true)
            }
        }
        capture("src/test/screenshots/item-detail-font140-dark.png")
    }

    private fun setThemeFont(darkTheme: Boolean, percent: Int) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = darkTheme, contentFontScalePercent = percent) {
                ThemeSettingsScreen(
                    onBack = {},
                    initialState = SettingsDetailState(contentFontScalePercent = percent),
                )
            }
        }
    }

    private fun captureDialog(filePath: String) {
        val roots = composeRule.onAllNodes(isRoot())
        roots[roots.fetchSemanticsNodes().lastIndex].captureRoboImage(
            filePath = filePath,
            roborazziOptions = RoborazziOptions(
                compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0f),
            ),
        )
    }

    @Composable
    private fun UpdateDialogScreenshotContent() {
        Box(
            Modifier.fillMaxSize()
                .background(LocalWenwenColors.current.pageBackground),
        )
        UpdateDialog(
            versionName = "0.1.0-test.21",
            channelLabel = "测试版",
            releaseNotes = "多了什么：\n" +
                "- 有新版本时打开 App 会弹窗告诉你，标题就是版本号，" +
                "弹窗里能看完这个版本改了什么。点立即更新就开始下载，" +
                "点稍后这个版本不再反复弹。\n\n" +
                "改好了什么：\n" +
                "- 以前新版提示藏在设置页里，不进设置页就不知道有新版。\n\n" +
                "装的时候注意：\n" +
                "- 先在荣耀验收机上升级看弹窗，荣耀没过不推朋友的一加。",
            onUpdateNow = {},
            onLater = {},
        )
    }

    @Composable
    private fun WardrobeFilterScreenshotContent() {
        Scaffold(
            bottomBar = { WenwenBottomBar(selectedTab = WenwenRoute.Wardrobe, onSelectTab = {}) },
        ) { padding ->
            WardrobeScreen(
                onNavigate = {},
                state = WardrobeUiState.Content(demoWardrobeEntries),
                isDemo = true,
                initialParamFilter = WardrobeParamFilter(
                    seasons = setOf(Season.SPRING),
                    colorFamily = ColorFamily.BEIGE_BROWN,
                ),
                modifier = Modifier.padding(padding),
            )
        }
    }
}
