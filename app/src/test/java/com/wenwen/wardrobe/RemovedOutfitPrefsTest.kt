package com.wenwen.wardrobe

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.wenwen.wardrobe.ui.navigation.RemovedOutfitPrefs
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 收藏/喜欢移除记录本机持久化（Issue #132）：移除后重启不复现，
 * 两列表分开记，移除一处不影响另一处。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RemovedOutfitPrefsTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(RemovedOutfitPrefs.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun removedIdsSurviveReloadAndListsStaySeparate() {
        RemovedOutfitPrefs.saveFavorites(context, setOf("outfit-coat-commute"))
        RemovedOutfitPrefs.saveLikes(context, setOf("outfit-weekend"))

        // 重新读取相当于重启后宿主加载，移除集合还在。
        assertEquals(
            setOf("outfit-coat-commute"),
            RemovedOutfitPrefs.loadFavorites(context),
        )
        assertEquals(setOf("outfit-weekend"), RemovedOutfitPrefs.loadLikes(context))

        // 只改收藏列表，喜欢列表不受影响。
        RemovedOutfitPrefs.saveFavorites(
            context,
            RemovedOutfitPrefs.loadFavorites(context) + "outfit-knit-daily",
        )
        assertEquals(
            setOf("outfit-coat-commute", "outfit-knit-daily"),
            RemovedOutfitPrefs.loadFavorites(context),
        )
        assertEquals(setOf("outfit-weekend"), RemovedOutfitPrefs.loadLikes(context))
    }

    @Test
    fun emptyByDefault() {
        assertEquals(emptySet<String>(), RemovedOutfitPrefs.loadFavorites(context))
        assertEquals(emptySet<String>(), RemovedOutfitPrefs.loadLikes(context))
    }
}
