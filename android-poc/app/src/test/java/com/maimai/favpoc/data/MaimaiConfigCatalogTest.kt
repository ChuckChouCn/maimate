package com.maimai.favpoc.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MaimaiConfigCatalogTest {

    @Test
    fun catalogHasThreePopulatedCategoriesAndUniqueIds() {
        val entries = MaimaiConfigCatalog.entries
        assertTrue(entries.isNotEmpty())
        assertEquals(entries.size, entries.map { it.id }.toSet().size)
        MaimaiConfigCategory.entries.forEach { category ->
            assertTrue(
                "category ${category.label} should have entries",
                entries.any { it.category == category },
            )
            assertEquals(
                entries.count { it.category == category },
                MaimaiConfigCatalog.categoryCounts[category],
            )
        }
        entries.forEach { entry ->
            assertTrue(entry.name.isNotBlank())
            assertTrue(entry.summary.isNotBlank())
            assertTrue("${entry.id} should have recognition points", entry.points.isNotEmpty())
        }
    }

    @Test
    fun searchMatchesNamesAliasesAndHonorsCategoryFilter() {
        assertEquals("through_center", MaimaiConfigCatalog.search("滑穿心").first().id)
        assertEquals("double_press", MaimaiConfigCatalog.search("双压").first().id)
        assertEquals("outlaw", MaimaiConfigCatalog.search("如龙").first().id)
        assertEquals("death_scythe", MaimaiConfigCatalog.search("死镰").first().id)
        assertEquals("offbeat", MaimaiConfigCatalog.search("错位拍").first().id)
        assertEquals("wifi_star", MaimaiConfigCatalog.search("wifi").first().id)
    }

    @Test
    fun categoryFilterRestrictsResultsAndEmptyQueryReturnsWholeCategory() {
        val slideEntries = MaimaiConfigCatalog.search("", MaimaiConfigCategory.SLIDE)
        assertTrue(slideEntries.isNotEmpty())
        assertTrue(slideEntries.all { it.category == MaimaiConfigCategory.SLIDE })
        assertEquals(
            MaimaiConfigCatalog.categoryCounts[MaimaiConfigCategory.SLIDE],
            slideEntries.size,
        )

        val keyboardOnly = MaimaiConfigCatalog.search("错位", MaimaiConfigCategory.KEYBOARD)
        assertTrue(keyboardOnly.all { it.category == MaimaiConfigCategory.KEYBOARD })
        assertTrue(keyboardOnly.any { it.id == "offbeat" })

        assertTrue(MaimaiConfigCatalog.search("不存在的配置xyz").isEmpty())
        assertNotNull(MaimaiConfigCatalog.entries.firstOrNull { it.id == "lock_hand_slide" })
    }
}
