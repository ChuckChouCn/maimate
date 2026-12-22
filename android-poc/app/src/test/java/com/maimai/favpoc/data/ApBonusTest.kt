package com.maimai.favpoc.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApBonusTest {

    private fun song(id: Int, isNew: Boolean = false): Song = Song(
        id = id,
        title = "Song $id",
        artist = "Artist",
        genre = "舞萌",
        bpm = 180,
        version = if (isNew) "舞萌DX 2026" else "BUDDiES",
        isNew = isNew,
        charts = mapOf(
            ChartType.DX to listOf(
                ChartMeta("5", 5.0, "-", emptyList()),
                ChartMeta("8", 8.0, "-", emptyList()),
                ChartMeta("11", 11.0, "-", emptyList()),
                ChartMeta("14", 13.5, "charter", emptyList()),
            ),
        ),
        aliases = emptyList(),
        searchText = "song $id",
    )

    private fun score(
        songId: Int,
        rating: Int,
        achievements: Double = 100.0,
        fc: String? = null,
        isNew: Boolean = false,
    ): ScoreRow = ScoreRow(
        key = scoreKey(songId, ChartType.DX, 3),
        songId = songId,
        chartType = ChartType.DX,
        levelIndex = 3,
        achievements = achievements,
        dxRating = rating,
        dxScore = 2000,
        rate = getCoefficient(achievements).rank,
        fc = fc,
        fs = null,
        isB15 = isNew,
        isB35 = !isNew,
    )

    @Test
    fun apAndApPlusAddOneAfterFlooring() {
        val base = calcChartRating(13.5, 100.0)
        val basePlus = calcChartRating(13.5, 100.5)
        assertEquals(291, base)
        assertEquals(303, basePlus)

        assertEquals(292, calcChartRating(13.5, 100.0, "ap"))
        assertEquals(292, calcChartRating(13.5, 100.0, "app"))
        assertEquals(304, calcChartRating(13.5, 100.5, "AP+"))
        assertEquals(304, calcChartRating(13.5, 100.5, "AP"))
        assertEquals(base, calcChartRating(13.5, 100.0, "fc"))
        assertEquals(base, calcChartRating(13.5, 100.0, "fcp"))

        assertTrue(isApCombo("ap"))
        assertTrue(isApCombo("app"))
        assertTrue(isApCombo("ap+"))
        assertFalse(isApCombo("fc"))
        assertEquals(1, apRatingBonus("AP+"))
        assertEquals(0, apRatingBonus("fcp"))
        assertEquals("AP+", formatFcLabel("ap+"))
        assertEquals("AP+", formatFcLabel("app"))
        assertEquals("292", score(1, base, fc = "ap").displayRating().toString())
        assertEquals(0, ratingWithApBonus(0, "ap"))
    }

    @Test
    fun b50SelectionAndFloorUseBaseRatingWhileSumsIncludeSelectedBonus() {
        val songs = buildMap {
            for (id in 1..36) put(id, song(id, isNew = false))
            put(101, song(101, isNew = true))
            put(102, song(102, isNew = true))
        }
        val scores = buildList {
            for (id in 1..35) {
                val fc = when (id) {
                    1 -> "ap"
                    2 -> "app"
                    3 -> "fc"
                    else -> null
                }
                add(score(id, 300, achievements = 100.0, fc = fc))
            }
            // Base 300 + AP bonus = 301 should not displace an existing base-300 score.
            add(score(36, 300, achievements = 99.5, fc = "ap"))
            add(score(101, 300, achievements = 100.0, fc = "ap", isNew = true))
            add(score(102, 300, achievements = 100.0, fc = "fcp", isNew = true))
        }

        val summary = computeB50(scores, songs)
        assertEquals(35, summary.b35.size)
        assertFalse(summary.b35.any { it.songId == 36 })
        // 35 * 300 base + 2 selected AP/AP+ bonuses.
        assertEquals(35 * 300 + 2, summary.b35Sum)
        assertEquals(300, summary.b35Floor)
        assertEquals(2, summary.b15.size)
        assertEquals(300 + 301, summary.b15Sum)
        assertEquals(300, summary.b15Floor)
        assertEquals(35 * 300 + 2 + 601, summary.totalRating)
    }

    @Test
    fun playlistBaselineCountsExistingApBonusAndPreservesItOnImprovement() {
        val songs = mapOf(1 to song(1, isNew = false), 2 to song(2, isNew = false))
        val base100 = calcChartRating(13.5, 100.0)
        val base1005 = calcChartRating(13.5, 100.5)
        val scores = listOf(score(1, base100, achievements = 100.0, fc = "ap"))

        val improved = estimatePlaylistRatingGain(
            items = listOf(
                PlaylistItemRow(
                    id = "i1",
                    playlistId = "p",
                    songId = 1,
                    chartType = ChartType.DX,
                    levelIndex = 3,
                    targetAchievement = 100.5,
                    sortOrder = 0,
                    createdAt = "",
                ),
            ),
            songsById = songs,
            scores = scores,
        )
        assertEquals(base100 + 1, improved.beforeTotal)
        assertEquals(base1005 + 1, improved.afterTotal)
        assertEquals(base1005 - base100, improved.totalGain)

        // A brand-new song's target does not assume AP/AP+.
        val fresh = estimatePlaylistRatingGain(
            items = listOf(
                PlaylistItemRow(
                    id = "i2",
                    playlistId = "p",
                    songId = 2,
                    chartType = ChartType.DX,
                    levelIndex = 3,
                    targetAchievement = 100.5,
                    sortOrder = 0,
                    createdAt = "",
                ),
            ),
            songsById = songs,
            scores = emptyList(),
        )
        assertEquals(0, fresh.beforeTotal)
        assertEquals(base1005, fresh.afterTotal)
    }

    @Test
    fun imaginaryB50CountsApBonusForSelectedRowsOnly() {
        val songs = mapOf(
            1 to song(1, isNew = false),
            2 to song(2, isNew = false),
            3 to song(3, isNew = false),
        )
        val entries = listOf(
            ImaginaryEntry(1, ChartType.DX, 3, 100.0, fc = "ap"),
            ImaginaryEntry(2, ChartType.DX, 3, 100.5, fc = "app"),
            ImaginaryEntry(3, ChartType.DX, 3, 100.5, fc = "fc"),
        )
        val computed = ImaginaryB50Engine.compute(entries, songs)
        val base100 = calcChartRating(13.5, 100.0)
        val base1005 = calcChartRating(13.5, 100.5)
        assertEquals(3, computed.summary.b35.size)
        assertEquals((base100 + 1) + (base1005 + 1) + base1005, computed.summary.b35Sum)
        assertEquals(base100, computed.summary.b35Floor)
        assertEquals(computed.summary.b35Sum, computed.summary.totalRating)
    }
}
