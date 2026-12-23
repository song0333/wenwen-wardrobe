package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.repository.WearRecordRepository
import com.wenwen.wardrobe.ui.navigation.WenwenApp
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 生产宿主接线实证（Issue #132/#521）：今日根页只洗牌后，今日首卡是
 * 洗牌牌组第一套；穿着记录仍被宿主观察供搭配信号，但不再重排
 * 今日首卡（每日推荐展示随旧今日页退役，见 SPEC-CHANGELOG #521）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class RecommendationHostScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private class FakeWearRecordRepository : WearRecordRepository {
        private val records = MutableStateFlow<List<WearRecord>>(emptyList())

        override fun observeWearRecords(itemId: String): Flow<List<WearRecord>> =
            records.map { list -> list.filter { it.itemId == itemId } }

        override fun observeAllWearRecords(): Flow<List<WearRecord>> = records

        override suspend fun addWearRecord(record: WearRecord): WearRecord =
            addWearRecords(listOf(record)).first()

        override suspend fun addWearRecords(
            records: List<WearRecord>,
        ): List<WearRecord> {
            this.records.value = this.records.value + records
            return records
        }

        override suspend fun deleteWearRecord(id: String) = deleteWearRecords(listOf(id))

        override suspend fun deleteWearRecords(ids: List<String>) {
            records.value = records.value.filterNot { it.id in ids }
        }
    }

    @Test fun recordingWearKeepsTodayShuffleFirstCardInHost() {
        val wears = FakeWearRecordRepository()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WenwenApp(demoSession = true, wearRecordRepository = wears)
            }
        }
        composeRule.onNodeWithText("奶油开衫").assertIsDisplayed()

        runBlocking {
            wears.addWearRecord(WearRecord(itemId = "top-knit", wornDate = 20_000L))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("奶油开衫").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("条纹衬衫")
                .fetchSemanticsNodes().isEmpty(),
        )
    }
}
