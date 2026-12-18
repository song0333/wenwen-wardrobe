package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.style.StyleController
import com.wenwen.wardrobe.ui.style.demoStyleProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StyleControllerTest {

    @Test fun demoProfileMatchesDesign13() {
        assertEquals(
            listOf("温柔", "通勤", "休闲", "简约", "法式", "甜酷"),
            demoStyleProfile.tags.map { it.label },
        )
        assertEquals(setOf("gentle", "commute"), demoStyleProfile.selectedTagIds)
        assertEquals(
            listOf("奶白", "驼色", "浅灰", "蜜桃粉", "黑色"),
            demoStyleProfile.colors.map { it.name },
        )
        assertEquals(listOf(86, 72, 64, 48), demoStyleProfile.categories.map { it.percent })
    }

    @Test fun toggleIsMultiSelectAndImmediate() {
        val controller = StyleController(
            demoStyleProfile.selectedTagIds,
            demoStyleProfile.tags.map { it.id }.toSet(),
        )
        assertTrue(controller.toggle("casual"))
        assertEquals(setOf("gentle", "commute", "casual"), controller.selectedTagIds)
        assertTrue(controller.toggle("gentle"))
        assertFalse(controller.isSelected("gentle"))
        assertTrue(controller.isSelected("commute"))
    }

    @Test fun unknownTagDoesNotChangeSelection() {
        val controller = StyleController(setOf("gentle"), setOf("gentle", "casual"))
        assertFalse(controller.toggle("unknown"))
        assertEquals(setOf("gentle"), controller.selectedTagIds)
    }

    @Test(expected = IllegalArgumentException::class)
    fun categoryPercentOutOfRangeRejected() {
        com.wenwen.wardrobe.ui.style.StyleCategory("针织", 101)
    }
}
