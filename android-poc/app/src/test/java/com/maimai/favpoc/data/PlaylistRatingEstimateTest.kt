package com.maimai.favpoc.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistRatingEstimateTest {

    private fun makeSong(
        id: Int,
        ds: Double,
        isNew: Boolean = false,
        hasSd: Boolean = false,
        hasDx: Boolean = true,
        version: String = if (isNew) "PRiSM" else "BUDDiES",
    ): Song {
        val charts = buildMap {
            if (hasSd) {
                put(
                    ChartType.SD,
                    listOf(
                        ChartMeta("5", 5.0, "-", emptyList()),
                        ChartMeta("8", 8.0, "-", emptyList()),
                        ChartMeta("11", 11.0, "-", emptyList()),
                        ChartMeta("14", ds, "charter", emptyList()),
                    ),
                )
            }
            if (hasDx) {
                put(
                    ChartType.DX,
                    listOf(
                        ChartMeta("5", 5.0, "-", emptyList()),
                        ChartMeta("8", 8.0, "-", emptyList()),
                        ChartMeta("11", 11.0, "-", emptyList()),
                        ChartMeta("14", ds, "charter", emptyList()),
                    ),
                )
            }
        }
        return Song(
            id = id,
            title = "Song $id",
            artist = "Artist",
            genre = "舞萌",
            bpm = 180,
            version = version,
            isNew = isNew,
            charts = charts,
            aliases = emptyList(),
            searchText = "song $id",
        )
    }

    private fun makeScore(
        songId: Int,
        ds: Double,
        achievements: Double,
        chartType: ChartType = ChartType.DX,
        levelIndex: Int = 3,
    ): ScoreRow {
        val rating = calcChartRating(ds, achievements)
        return ScoreRow(
            key = scoreKey(songId, chartType, levelIndex),
            songId = songId,
            chartType = chartType,
            levelIndex = levelIndex,
            achievements = achievements,
            dxRating = rating,
            dxScore = 2000,
            rate = getCoefficient(achievements).rank,
            fc = null,
            fs = null,
        )
    }

    private fun makePlaylistItem(
        id: String,
        songId: Int,
        targetAchievement: Double,
        chartType: ChartType = ChartType.DX,
        levelIndex: Int = 3,
    ): PlaylistItemRow = PlaylistItemRow(
        id = id,
        playlistId = "pl1",
        songId = songId,
        chartType = chartType,
        levelIndex = levelIndex,
        targetAchievement = targetAchievement,
        sortOrder = 0,
        createdAt = "2026-12-08T00:00:00Z",
    )

    @Test
    fun singleSongPlaylistMatchesSingleSongPushMetrics() {
        // B35 full with 35 songs: ds=14.0 at 100.0% (rating 302) .. ds=13.0 at 100.0% (rating 280)
        val songs = (1..40).associateWith { id ->
            val ds = if (id <= 35) 14.0 else 14.5
            makeSong(id, ds = ds, isNew = false)
        }
        // Build 35 B35 scores with decreasing ratings: 33 * 302, #34 = 295, #35 = 290
        val scores = buildList {
            for (id in 1..33) {
                add(makeScore(id, ds = 14.0, achievements = 100.0)) // 302
            }
            add(ScoreRow(scoreKey(34, ChartType.DX, 3), 34, ChartType.DX, 3, 99.5, 295, 2000, "ssp", null, null))
            add(ScoreRow(scoreKey(35, ChartType.DX, 3), 35, ChartType.DX, 3, 99.0, 290, 2000, "ss", null, null))
        }
        val floors = computeEffectiveFloors(scores, songs, prober = null)

        val newItem = makePlaylistItem("item1", songId = 36, targetAchievement = 100.5)
        val singleNew = computePushMetrics(songs[36], ChartType.DX, 3, 100.5, null, null, floors)
        val estNew = estimatePlaylistRatingGain(listOf(newItem), songs, scores)
        assertEquals(singleNew.gainVsFloor, estNew.totalGain)

        val existingItem = makePlaylistItem("item2", songId = 34, targetAchievement = 100.5)
        val score34 = scores.first { it.songId == 34 }
        val singleExisting = computePushMetrics(songs[34], ChartType.DX, 3, 100.5, score34, null, floors)
        val estExisting = estimatePlaylistRatingGain(listOf(existingItem), songs, scores)
        assertEquals(singleExisting.gainVsFloor, estExisting.totalGain)
    }

    @Test
    fun risingFloorReducesCumulativeGainAcrossMultipleSongs() {
        // 35 existing B35 scores: #1..#33 = 320, #34 = 302, #35 = 300 (floor = 300)
        val songs = buildMap {
            for (id in 1..35) put(id, makeSong(id, ds = 14.3, isNew = false))
            // Song 36: 13.7 @ 100.0% => floor(21.6 * 13.7 * 1.0) = 295? Wait: 21.6 * 14.2 = 306.72 -> 306
            put(36, makeSong(36, ds = 14.2, isNew = false))
            // Song 37: 14.1 @ 100.0% => floor(21.6 * 14.1) = 304
            put(37, makeSong(37, ds = 14.1, isNew = false))
        }
        val scores = buildList {
            for (id in 1..33) add(ScoreRow(scoreKey(id, ChartType.DX, 3), id, ChartType.DX, 3, 100.5, 320, 2000, "sssp", null, null))
            add(ScoreRow(scoreKey(34, ChartType.DX, 3), 34, ChartType.DX, 3, 99.6, 302, 2000, "ssp", null, null))
            add(ScoreRow(scoreKey(35, ChartType.DX, 3), 35, ChartType.DX, 3, 99.5, 300, 2000, "ssp", null, null))
        }
        val items = listOf(
            // #34 improved from 302 -> 310 (+8 individually)
            makePlaylistItem("i1", songId = 34, targetAchievement = 100.0), // 21.6 * 14.3 * 1.0 = 308 (wait: 308)
            // Song 36 -> 306 (+6 individually vs 300)
            makePlaylistItem("i2", songId = 36, targetAchievement = 100.0),
            // Song 37 -> 304 (+4 individually vs 300)
            makePlaylistItem("i3", songId = 37, targetAchievement = 100.0),
        )
        // Verify exact target ratings:
        // #34: floor(21.6 * 14.3) = 308
        // #36: floor(21.6 * 14.2) = 306
        // #37: floor(21.6 * 14.1) = 304
        // Naive sum of single-song gains vs floor(300): (308 - 302) + (306 - 300) + (304 - 300) = 6 + 6 + 4 = 16.
        // Actual B35 after all 3: #1..#33(320), #34(308), #36(306). #37(304) < new floor(306) so #37 enters nothing!
        // Actual gain = (308 - 302) + (306 - 300) = 12, and new floor = 306.
        val estimate = estimatePlaylistRatingGain(items, songs, scores)
        assertEquals(12, estimate.totalGain)
        assertEquals(12, estimate.b35Gain)
        assertEquals(0, estimate.b15Gain)
        assertEquals(306, estimate.afterB35Floor)
    }

    @Test
    fun improvingFloorSongDoesNotFreeB50Slot() {
        // #1..#33 = 320, #34 = 302, #35 = 300.
        // Playlist improves #35 -> 308 and adds Song 36 -> 306.
        // Naive single-song gains: (308 - 300) + (306 - 300) = 14.
        // Reality: #35 stays in B35 (300 -> 308), so Song 36 (306) pushes out #34 (302)!
        // Actual gain = (308 - 300) + (306 - 302) = 12.
        val songs = buildMap {
            for (id in 1..35) put(id, makeSong(id, ds = 14.3, isNew = false))
            put(36, makeSong(36, ds = 14.2, isNew = false))
        }
        val scores = buildList {
            for (id in 1..33) add(ScoreRow(scoreKey(id, ChartType.DX, 3), id, ChartType.DX, 3, 100.5, 320, 2000, "sssp", null, null))
            add(ScoreRow(scoreKey(34, ChartType.DX, 3), 34, ChartType.DX, 3, 99.6, 302, 2000, "ssp", null, null))
            add(ScoreRow(scoreKey(35, ChartType.DX, 3), 35, ChartType.DX, 3, 99.5, 300, 2000, "ssp", null, null))
        }
        val items = listOf(
            makePlaylistItem("i1", songId = 35, targetAchievement = 100.0), // 308
            makePlaylistItem("i2", songId = 36, targetAchievement = 100.0), // 306
        )

        val estimate = estimatePlaylistRatingGain(items, songs, scores)
        assertEquals(12, estimate.totalGain)
        assertEquals(306, estimate.afterB35Floor)
    }

    @Test
    fun partialB15CapsAtFifteenSlotsAndSeparatesFromB35() {
        // Player currently has 10 B15 scores (rating 250 each) and 0 B35 scores.
        // Playlist has 8 new (B15) songs targeting 300 each, and 2 old (B35) songs targeting 280 each.
        // B15 has only 5 empty slots: 5 songs add 300 each (+1500), remaining 3 songs replace 3 of the 250s (+50 each = +150).
        // Total B15 gain = 1650 (naive sum with floor=0 would have been 8 * 300 = 2400!).
        // Total B35 gain = 2 * 280 = 560.
        val songs = buildMap {
            for (id in 1..20) put(id, makeSong(id, ds = 13.4, isNew = true)) // 13.4 @ 100.5 = floor(22.4 * 13.4 * 1.005) = 301
            put(101, makeSong(101, ds = 13.0, isNew = false)) // 13.0 @ 100.0 = floor(21.6 * 13.0) = 280
            put(102, makeSong(102, ds = 13.0, isNew = false))
        }
        val scores = (1..10).map { id ->
            ScoreRow(scoreKey(id, ChartType.DX, 3), id, ChartType.DX, 3, 97.0, 250, 2000, "s", null, null)
        }
        val items = buildList {
            for (id in 11..18) add(makePlaylistItem("b15_$id", songId = id, targetAchievement = 100.5))
            add(makePlaylistItem("b35_101", songId = 101, targetAchievement = 100.0))
            add(makePlaylistItem("b35_102", songId = 102, targetAchievement = 100.0))
        }

        val targetB15 = calcChartRating(13.4, 100.5) // 301
        val targetB35 = calcChartRating(13.0, 100.0) // 280
        val expectedB15Gain = 5 * targetB15 + 3 * (targetB15 - 250)
        val expectedB35Gain = 2 * targetB35

        val estimate = estimatePlaylistRatingGain(items, songs, scores)
        assertEquals(expectedB15Gain, estimate.b15Gain)
        assertEquals(expectedB35Gain, estimate.b35Gain)
        assertEquals(expectedB15Gain + expectedB35Gain, estimate.totalGain)
        assertEquals(250, estimate.afterB15Floor)
        assertEquals(0, estimate.afterB35Floor)
    }

    @Test
    fun alreadyExceededTargetsDoNotReduceRating() {
        val songs = mapOf(1 to makeSong(1, ds = 14.0, isNew = false))
        val scores = listOf(makeScore(1, ds = 14.0, achievements = 100.5))
        val items = listOf(makePlaylistItem("i1", songId = 1, targetAchievement = 99.0))

        val estimate = estimatePlaylistRatingGain(items, songs, scores)
        assertEquals(0, estimate.totalGain)
        assertEquals(estimate.beforeTotal, estimate.afterTotal)
    }

    @Test
    fun rechartedOldSongSdGoesToB35AndDxGoesToB15() {
        // Song 1 is an old song that got a DX chart in PRiSM, so isNew=true, version="BUDDiES", hasSd=true, hasDx=true.
        // SD chart belongs to B35; DX chart belongs to B15.
        val song = makeSong(1, ds = 14.0, isNew = true, hasSd = true, hasDx = true, version = "BUDDiES")
        val songs = mapOf(1 to song)
        val items = listOf(
            makePlaylistItem("sd", songId = 1, targetAchievement = 100.0, chartType = ChartType.SD),
            makePlaylistItem("dx", songId = 1, targetAchievement = 100.5, chartType = ChartType.DX),
        )
        val estimate = estimatePlaylistRatingGain(items, songs, emptyList())
        assertEquals(calcChartRating(14.0, 100.0), estimate.b35Gain)
        assertEquals(calcChartRating(14.0, 100.5), estimate.b15Gain)
        assertEquals(estimate.b35Gain + estimate.b15Gain, estimate.totalGain)
    }
}
