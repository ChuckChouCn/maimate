package com.maimai.favpoc.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolboxEngineTest {

    private fun makeSong(
        id: Int,
        title: String = "Song $id",
        artist: String = "Artist $id",
        ds: Double = 13.5,
        fitDs: Double? = null,
        isNew: Boolean = false,
        chartType: ChartType = ChartType.DX,
        aliases: List<String> = emptyList(),
    ): Song {
        val charts = mapOf(
            chartType to listOf(
                ChartMeta("5", 5.0, "-", emptyList()),
                ChartMeta("8", 8.0, "-", emptyList()),
                ChartMeta("11", 11.0, "-", emptyList()),
                ChartMeta(ds.toInt().toString(), ds, "charter", emptyList(), fitDs = fitDs),
            ),
        )
        return Song(
            id = id,
            title = title,
            artist = artist,
            genre = "舞萌",
            bpm = 180,
            version = if (isNew) "PRiSM" else "BUDDiES",
            isNew = isNew,
            charts = charts,
            aliases = aliases,
            searchText = buildSearchText(title, artist, id, "舞萌", if (isNew) "PRiSM" else "BUDDiES", aliases),
        )
    }

    @Test
    fun aliasSearchPrioritizesExactAndPrefixMatches() {
        val songs = listOf(
            makeSong(1, title = "真爱之路", aliases = listOf("其他别名")),
            makeSong(2, title = "True Love Song", aliases = listOf("真爱歌", "真爱")),
            makeSong(3, title = "Another", aliases = listOf("超级真爱歌")),
            makeSong(4, title = "No Alias Song", aliases = emptyList()),
        )

        val stats = AliasSearchEngine.stats(songs)
        assertEquals(3, stats.songsWithAliases)
        assertEquals(4, stats.totalSongs)
        assertEquals(4, stats.totalAliases)

        val results = AliasSearchEngine.search(songs, "真爱")
        assertEquals(listOf(2, 3, 1), results.map { it.song.id })
        assertEquals(AliasMatchKind.ALIAS_EXACT, results[0].matchKind)
        assertEquals(listOf("真爱歌", "真爱"), results[0].matchedAliases)
        assertEquals(AliasMatchKind.ALIAS_CONTAINS, results[1].matchKind)
        assertEquals(AliasMatchKind.TITLE_OR_ID, results[2].matchKind)

        val noAliasOnly = AliasSearchEngine.search(songs, "", AliasFilter.WITHOUT_ALIASES)
        assertEquals(listOf(4), noAliasOnly.map { it.song.id })
    }

    @Test
    fun recommenderUnboundSuggestsChartsMeetingTargetPerSlotAndPrefersWaterFit() {
        val songs = listOf(
            // 13.4 at 100.5% = 301, easy fit (fitDs = 13.0)
            makeSong(1, title = "Water Chart", ds = 13.4, fitDs = 13.0),
            // 13.4 at 100.5% = 301, hard fit (fitDs = 13.8)
            makeSong(2, title = "Hard Chart", ds = 13.4, fitDs = 13.8),
            // 12.0 maxes at 270 -> too low for 15000 (targetPerSlot = 300)
            makeSong(3, title = "Too Easy", ds = 12.0, fitDs = 11.8),
        )

        val res = RatingRecommender.recommend(
            targetTotalRating = 15000,
            songs = songs,
            scores = emptyList(),
            prober = null,
        )

        assertFalse(res.hasPlayerBaseline)
        assertEquals(300, res.targetPerSlot)
        assertTrue(res.recommendations.none { it.song.id == 3 })
        assertEquals(1, res.recommendations.first().song.id)
        assertTrue(res.recommendations.first().targetRating >= 300)
    }

    @Test
    fun recommenderManualCurrentRatingEstimatesFloorAndGapWithoutSyncedScores() {
        val songs = listOf(
            makeSong(1, title = "Target Song", ds = 13.8, fitDs = 13.5),
            makeSong(2, title = "Too Low", ds = 11.0, fitDs = 11.0),
        )

        val res = RatingRecommender.recommend(
            targetTotalRating = 15000,
            songs = songs,
            scores = emptyList(),
            prober = null,
            manualCurrentRating = 14000,
        )

        assertTrue(res.hasPlayerBaseline)
        assertTrue(res.usingManualCurrent)
        assertEquals(14000, res.currentTotal)
        assertEquals(1000, res.gap)
        assertEquals(280, res.b35Floor)
        assertEquals(listOf(1), res.recommendations.map { it.song.id })
    }

    @Test
    fun recommenderBoundRespectsFloorsSkipsSssPlusAndSimulatesReach() {
        val songs = buildList {
            for (id in 1..35) {
                add(makeSong(id, ds = 13.0, isNew = false))
            }
            for (id in 36..50) {
                add(makeSong(id, ds = 13.0, isNew = true))
            }
            for (id in 51..55) {
                add(makeSong(id, title = "Push $id", ds = 13.8, fitDs = 13.5, isNew = false))
            }
            add(makeSong(56, title = "Already SSS+", ds = 12.0, isNew = false))
        }

        val scores = buildList {
            for (id in 1..50) {
                val r = calcChartRating(13.0, 100.0) // 280
                add(ScoreRow(scoreKey(id, ChartType.DX, 3), id, ChartType.DX, 3, 100.0, r, 2000, "sss", null, null))
            }
            val sssPlusRating = calcChartRating(12.0, 100.5) // 270
            add(ScoreRow(scoreKey(56, ChartType.DX, 3), 56, ChartType.DX, 3, 100.5, sssPlusRating, 2100, "sssp", null, null))
        }

        val resSssp = RatingRecommender.recommend(
            targetTotalRating = 14120,
            songs = songs,
            scores = scores,
            prober = null,
            targetTier = TargetTierOption.SSSP,
            onlyUnplayed = true,
        )

        assertTrue(resSssp.hasPlayerBaseline)
        assertEquals(14000, resSssp.currentTotal)
        assertEquals(120, resSssp.gap)
        assertTrue(resSssp.recommendations.none { it.song.id == 56 })
        assertTrue(resSssp.recommendations.none { it.song.id in 1..50 })
        assertEquals(4, resSssp.simulation.songsNeededToReachTarget)

        val resAuto = RatingRecommender.recommend(
            targetTotalRating = 14070,
            songs = songs,
            scores = scores,
            prober = null,
            onlyUnplayed = true,
        )
        assertEquals(4, resAuto.simulation.songsNeededToReachTarget)
    }

    @Test
    fun imaginaryB50ComputesB35B15CapsAndSerializesPlans() {
        val songs = buildMap {
            for (id in 1..40) put(id, makeSong(id, ds = 13.5, isNew = false))
            for (id in 101..120) put(id, makeSong(id, ds = 13.8, isNew = true))
        }

        val entries = buildList {
            // 36 old songs -> only top 35 count
            for (id in 1..35) add(ImaginaryEntry(id, ChartType.DX, 3, 100.0, fc = "fc"))
            add(ImaginaryEntry(36, ChartType.DX, 3, 100.5, fc = "ap"))
            // 16 new songs -> only top 15 count
            for (id in 101..115) add(ImaginaryEntry(id, ChartType.DX, 3, 100.0))
            add(ImaginaryEntry(116, ChartType.DX, 3, 100.5))
        }

        val computed = ImaginaryB50Engine.compute(entries, songs)
        assertEquals(36, computed.b35Count)
        assertEquals(16, computed.b15Count)
        assertEquals(35, computed.summary.b35.size)
        assertEquals(15, computed.summary.b15.size)

        val expectedB35 = 34 * calcChartRating(13.5, 100.0) + calcChartRating(13.5, 100.5) + 1 // fc=ap 单曲 Rating +1
        val expectedB15 = 14 * calcChartRating(13.8, 100.0) + calcChartRating(13.8, 100.5)
        assertEquals(expectedB35, computed.summary.b35Sum)
        assertEquals(expectedB15, computed.summary.b15Sum)
        assertEquals(expectedB35 + expectedB15, computed.summary.totalRating)

        val imported = ImaginaryB50Engine.importFromCurrentB50(
            scores = computed.summary.b35 + computed.summary.b15,
            songsById = songs,
        )
        assertEquals(50, imported.size)
        val recomputed = ImaginaryB50Engine.compute(imported, songs)
        assertEquals(computed.summary.totalRating, recomputed.summary.totalRating)
    }
}
