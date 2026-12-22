package com.maimai.favpoc.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CollectibleCatalogTest {

    private val catalog = CollectibleCatalog.fromJson(
        """
        {
          "format": "maimate-collectibles",
          "updatedAt": "2026-12-22T00:00:00Z",
          "icons": [
            {"id": 101, "name": "でらっくま", "description": "でらっくまを1回覚醒", "genre": "はじまりのちほー", "releaseDate": "2019-12-05"},
            {"id": 2, "name": "从整体中随机选择", "description": "每次游戏随机设置", "genre": "随机", "releaseDate": "2019-12-05"},
            {"id": 659512, "name": "廃墟キャンペーン", "description": "サークルポイント報酬", "genre": "実績", "releaseDate": "2026-12-16"}
          ],
          "plates": [
            {"id": 1, "name": "デフォルト", "description": "はじめから所持", "genre": "デフォルト", "releaseDate": "2019-12-05"}
          ],
          "frames": [
            {"id": 100101, "name": "しゅわしゅわちほー", "description": "complete", "genre": "オリジナルちほー", "release_date": "2023-06-08"}
          ]
        }
        """.trimIndent(),
    )

    @Test
    fun parsesCatalogAndFallsBackToSnakeCaseReleaseDate() {
        assertEquals("2026-12-22T00:00:00Z", catalog.updatedAt)
        assertEquals(3, catalog.icons.size)
        assertEquals(1, catalog.plates.size)
        assertEquals(1, catalog.frames.size)
        assertEquals(5, catalog.totalCount)
        assertEquals("2023-06-08", catalog.frames.single().releaseDate)
        assertEquals(CollectibleItem(2, "从整体中随机选择", "每次游戏随机设置", "随机", "2019-12-05"), catalog.icons[1])
    }

    @Test
    fun searchMatchesNameDescriptionGenreAndId() {
        assertEquals(listOf(101), catalog.search(CollectibleKind.ICON, "覚醒").map { it.id })
        assertEquals(listOf(659512), catalog.search(CollectibleKind.ICON, "659512").map { it.id })
        assertEquals(listOf(2), catalog.search(CollectibleKind.ICON, "随机").map { it.id })
        assertTrue(catalog.search(CollectibleKind.PLATE, "でらっくま").isEmpty())
        assertTrue(catalog.search(CollectibleKind.FRAME, "しゅわ").any { it.id == 100101 })
    }

    @Test
    fun genreFilterAndSortingWork() {
        assertEquals(listOf("随机" to 1, "はじまりのちほー" to 1, "実績" to 1).map { it.first }.toSet(),
            catalog.genres(CollectibleKind.ICON).map { it.first }.toSet())

        val newest = catalog.search(CollectibleKind.ICON, sort = CollectibleSort.NEWEST)
        assertEquals(listOf(659512, 101, 2), newest.map { it.id })

        val byId = catalog.search(CollectibleKind.ICON, sort = CollectibleSort.ID)
        assertEquals(listOf(2, 101, 659512), byId.map { it.id })

        val filtered = catalog.search(CollectibleKind.ICON, genre = "はじまりのちほー")
        assertEquals(listOf(101), filtered.map { it.id })
    }

    @Test
    fun jsonRoundTripPreservesCatalog() {
        val parsed = CollectibleCatalog.fromJson(catalog.toJson().toString())
        assertEquals(catalog.updatedAt, parsed.updatedAt)
        assertEquals(catalog.icons, parsed.icons)
        assertEquals(catalog.plates, parsed.plates)
        assertEquals(catalog.frames, parsed.frames)
        assertFalse(parsed.isEmpty)
        assertTrue(CollectibleCatalog.EMPTY.isEmpty)
    }
}
