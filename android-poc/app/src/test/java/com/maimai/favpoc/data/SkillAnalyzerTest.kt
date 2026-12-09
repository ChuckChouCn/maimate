package com.maimai.favpoc.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkillAnalyzerTest {

    private fun buildTestCatalog(): ChartTagCatalog {
        val groups = listOf(
            TagGroup(1, "配置", "#7dd3fc"),
            TagGroup(2, "难度", "#a5b4fc"),
            TagGroup(3, "评价", "#f0abfc"),
        )
        val tags = listOf(
            ChartTag(1, 1, "错位", "错位配置"),
            ChartTag(6, 1, "扫键", "扫键"),
            ChartTag(8, 1, "交互", "交互"),
            ChartTag(9, 1, "反手", "反手"),
            ChartTag(11, 2, "水", "定数虚高"),
            ChartTag(13, 2, "诈称谱", "定数偏低"),
            ChartTag(14, 3, "星星谱", "星星多"),
            ChartTag(15, 3, "键盘谱", "键盘多"),
            ChartTag(16, 3, "底力谱", "底力"),
            ChartTag(21, 3, "体力谱", "体力"),
            ChartTag(22, 3, "高物量", "物量"),
        )
        val charts = LinkedHashMap<String, List<Int>>()
        // Songs 1..40: 交互 + 键盘谱 (ds around 13.5)
        for (id in 1..40) {
            charts[scoreKey(id, ChartType.DX, 3)] = listOf(8, 15)
        }
        // Songs 41..80: 错位 + 星星谱 (ds around 13.5)
        for (id in 41..80) {
            charts[scoreKey(id, ChartType.DX, 3)] = listOf(1, 14)
        }
        // Songs 81..110: 扫键 + 底力谱 + 体力谱 + 高物量
        for (id in 81..110) {
            charts[scoreKey(id, ChartType.DX, 3)] = listOf(6, 16, 21, 22)
        }
        // Songs 111..112: rare 反手 tag (only 2 charts in 112-chart pool => expected < 1)
        for (id in 111..112) {
            charts[scoreKey(id, ChartType.DX, 3)] = listOf(9)
        }
        return ChartTagCatalog(
            updatedAt = "2026-12-05T00:00:00Z",
            etag = null,
            groups = groups,
            tags = tags,
            charts = charts,
        )
    }

    private fun buildTestSongs(count: Int = 112): List<Song> {
        return (1..count).map { id ->
            val ds = 13.0 + (id % 9) * 0.1
            Song(
                id = id,
                title = "Song $id",
                artist = "Artist",
                genre = "舞萌",
                bpm = 180,
                version = "BUDDiES",
                isNew = id % 4 == 0,
                charts = mapOf(
                    ChartType.SD to emptyList(),
                    ChartType.DX to listOf(
                        ChartMeta("5", 5.0, "-", emptyList()),
                        ChartMeta("8", 8.0, "-", emptyList()),
                        ChartMeta("11", 11.0, "-", emptyList()),
                        ChartMeta("13+", ds, "charter", emptyList(), fitDs = ds),
                    ),
                ),
                aliases = emptyList(),
                searchText = "song $id",
            )
        }
    }

    private fun makeScore(
        songId: Int,
        ds: Double,
        ach: Double,
        isNew: Boolean,
        inB35: Boolean = false,
        inB15: Boolean = false,
    ): ScoreRow {
        val rating = calcChartRating(ds, ach)
        return ScoreRow(
            key = scoreKey(songId, ChartType.DX, 3),
            songId = songId,
            chartType = ChartType.DX,
            levelIndex = 3,
            achievements = ach,
            dxRating = rating,
            dxScore = 2000,
            rate = getCoefficient(ach).rank,
            fc = if (ach >= 100.0) "fc" else null,
            fs = null,
            isB15 = inB15 && isNew,
            isB35 = inB35 && !isNew,
        )
    }

    @Test
    fun emptyScoresAndEmptyCatalogReturnSafeReport() {
        val report = SkillAnalyzer.analyze(
            songs = buildTestSongs(10),
            scores = emptyList(),
            prober = null,
            catalog = ChartTagCatalog.EMPTY,
            scope = AnalysisScope.COMBINED,
        )
        assertEquals(0, report.b50TotalCount)
        assertEquals(0, report.taggedB50Count)
        assertTrue(report.strengthTags.isEmpty())
        assertTrue(report.weaknessTags.isEmpty())
        assertTrue(report.radarStats.isEmpty())
    }

    @Test
    fun b50OnlyIdentifiesEnrichedStrengthAndHighBaselineWeaknessOnly() {
        val catalog = buildTestCatalog()
        val songs = buildTestSongs()
        val songMap = songs.associateBy { it.id }

        // Put 30 交互 songs (1..30) and 20 扫键 songs (81..100) into B50, zero 错位, zero 反手
        val scores = ArrayList<ScoreRow>()
        for (id in 1..30) {
            val s = songMap[id]!!
            scores.add(makeScore(id, s.chart(ChartType.DX, 3)!!.ds, 100.6, s.isNew, inB35 = !s.isNew, inB15 = s.isNew))
        }
        for (id in 81..100) {
            val s = songMap[id]!!
            scores.add(makeScore(id, s.chart(ChartType.DX, 3)!!.ds, 100.2, s.isNew, inB35 = !s.isNew, inB15 = s.isNew))
        }

        val report = SkillAnalyzer.analyze(
            songs = songs,
            scores = scores,
            prober = null,
            catalog = catalog,
            scope = AnalysisScope.B50_ONLY,
        )

        val trillStat = report.allTagStats.first { it.tag.id == 8 }
        val umiyuriStat = report.allTagStats.first { it.tag.id == 1 }
        val crossHandStat = report.allTagStats.first { it.tag.id == 9 }

        assertTrue("交互 should be > 60, was ${trillStat.abilityIndex}", trillStat.abilityIndex > 60)
        assertTrue("错位 should be < 45, was ${umiyuriStat.abilityIndex}", umiyuriStat.abilityIndex < 45)
        assertTrue("交互 should appear in strengths", report.strengthTags.any { it.tag.id == 8 })
        assertTrue("错位 (high baseline) should appear in weaknesses", report.weaknessTags.any { it.tag.id == 1 })
        assertFalse(
            "Rare 反手 (expected < 1) must NOT be flagged as weakness",
            report.weaknessTags.any { it.tag.id == 9 },
        )
        assertTrue(crossHandStat.expectedB50Count < 1.5)
    }

    @Test
    fun combinedDistinguishesLowScoreStruggleFromUnplayedTag() {
        val catalog = buildTestCatalog()
        val songs = buildTestSongs()
        val songMap = songs.associateBy { it.id }

        val scores = ArrayList<ScoreRow>()
        // 30 交互 songs in B50 with high achievements (~100.5%)
        for (id in 1..30) {
            val s = songMap[id]!!
            scores.add(makeScore(id, s.chart(ChartType.DX, 3)!!.ds, 100.5, s.isNew, inB35 = !s.isNew, inB15 = s.isNew))
        }
        // 20 扫键 songs in B50 with ~100.1%
        for (id in 81..100) {
            val s = songMap[id]!!
            scores.add(makeScore(id, s.chart(ChartType.DX, 3)!!.ds, 100.1, s.isNew, inB35 = !s.isNew, inB15 = s.isNew))
        }
        // 15 错位 songs played OUTSIDE B50 with poor ~96.2%
        for (id in 41..55) {
            val s = songMap[id]!!
            scores.add(makeScore(id, s.chart(ChartType.DX, 3)!!.ds, 96.2, s.isNew))
        }
        // 反手 (111..112) never played!

        val report = SkillAnalyzer.analyze(
            songs = songs,
            scores = scores,
            prober = null,
            catalog = catalog,
            scope = AnalysisScope.COMBINED,
        )

        val trillStat = report.allTagStats.first { it.tag.id == 8 }
        val umiyuriStat = report.allTagStats.first { it.tag.id == 1 }
        val crossHandStat = report.allTagStats.first { it.tag.id == 9 }

        assertTrue("交互 should be strength in COMBINED", report.strengthTags.any { it.tag.id == 8 })
        assertTrue("交互 ability > 60", trillStat.abilityIndex > 60)
        assertTrue("错位 should be weakness in COMBINED", report.weaknessTags.any { it.tag.id == 1 })
        assertTrue("错位 should have struggleCharts", umiyuriStat.struggleCharts.isNotEmpty())
        assertEquals(ConfidenceLevel.NONE, crossHandStat.confidence)
        assertFalse("Unplayed 反手 must NOT be in weaknesses", report.weaknessTags.any { it.tag.id == 9 })
    }

    @Test
    fun combinedAdjustsForDifficultyWithoutPenalizingHarderCharts() {
        val catalog = buildTestCatalog()
        // Build songs where 交互 songs are harder (14.2) at 99.6%, while 错位 songs are easier (13.0) at 99.6%
        val songs = (1..112).map { id ->
            val ds = when (id) {
                in 1..40 -> 14.2
                in 41..80 -> 13.0
                else -> 13.6
            }
            Song(
                id = id,
                title = "Song $id",
                artist = "Artist",
                genre = "舞萌",
                bpm = 180,
                version = "BUDDiES",
                isNew = false,
                charts = mapOf(
                    ChartType.SD to emptyList(),
                    ChartType.DX to listOf(
                        ChartMeta("5", 5.0, "-", emptyList()),
                        ChartMeta("8", 8.0, "-", emptyList()),
                        ChartMeta("11", 11.0, "-", emptyList()),
                        ChartMeta("14", ds, "charter", emptyList(), fitDs = ds),
                    ),
                ),
                aliases = emptyList(),
                searchText = "song $id",
            )
        }
        val scores = ArrayList<ScoreRow>()
        // 15 交互 songs at 14.2 with 99.8% (very high for 14.2, vs some 14.2 peers at 98.0%)
        for (id in 1..15) {
            scores.add(makeScore(id, 14.2, 99.8, isNew = false, inB35 = true))
        }
        for (id in 81..100) {
            // Peer charts at 13.6 with 99.5%, and 14.2-ish peers won't pull 13.0 down
            scores.add(makeScore(id, 13.6, 99.5, isNew = false, inB35 = true))
        }
        // 10 错位 songs at easy 13.0 with only 98.2%
        for (id in 41..50) {
            scores.add(makeScore(id, 13.0, 98.2, isNew = false))
        }

        val report = SkillAnalyzer.analyze(
            songs = songs,
            scores = scores,
            prober = null,
            catalog = catalog,
            scope = AnalysisScope.COMBINED,
        )

        val trillStat = report.allTagStats.first { it.tag.id == 8 }
        val umiyuriStat = report.allTagStats.first { it.tag.id == 1 }
        assertTrue(
            "Harder 14.2 交互 at 99.8% should score significantly higher than 13.0 错位 at 98.2% (trill=${trillStat.abilityIndex}, umi=${umiyuriStat.abilityIndex})",
            trillStat.abilityIndex > umiyuriStat.abilityIndex + 15,
        )
    }

    @Test
    fun radarStatsPreservesFiveDimensionsInFixedOrder() {
        val catalog = buildTestCatalog()
        val songs = buildTestSongs()
        val report = SkillAnalyzer.analyze(
            songs = songs,
            scores = listOf(makeScore(1, 13.1, 100.5, isNew = false, inB35 = true)),
            prober = null,
            catalog = catalog,
            scope = AnalysisScope.B50_ONLY,
        )
        assertEquals(listOf(15, 14, 16, 21, 22), report.radarStats.map { it.tag.id })
    }
}
