package com.maimai.favpoc.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartVersionTest {

    private fun song(
        songVersion: String,
        songNew: Boolean,
        sdVersion: String? = null,
        dxVersion: String? = null,
        sdNew: Boolean? = null,
        dxNew: Boolean? = null,
    ): Song = Song(
        id = 1,
        title = "test",
        artist = "",
        genre = "舞萌",
        bpm = 120,
        version = songVersion,
        isNew = songNew,
        charts = buildMap {
            if (sdVersion != null) {
                put(
                    ChartType.SD,
                    listOf(ChartMeta("5", 5.0, "-", emptyList(), version = sdVersion, isNew = sdNew)),
                )
            }
            if (dxVersion != null) {
                put(
                    ChartType.DX,
                    listOf(ChartMeta("5", 5.0, "-", emptyList(), version = dxVersion, isNew = dxNew)),
                )
            }
        },
        aliases = emptyList(),
        searchText = "test",
    )

    @Test
    fun `sd and dx keep their own versions`() {
        val song = song(
            songVersion = "maimai",
            songNew = false,
            sdVersion = "maimai",
            dxVersion = "舞萌DX 2026",
            sdNew = false,
            dxNew = true,
        )
        assertEquals("maimai", song.chartVersion(ChartType.SD))
        assertEquals("舞萌DX 2026", song.chartVersion(ChartType.DX))
        assertEquals(listOf("maimai", "舞萌DX 2026"), song.chartVersions())

        val options = chartOptions(song).associateBy { it.type }
        assertEquals("maimai", options.getValue(ChartType.SD).version)
        assertFalse(options.getValue(ChartType.SD).isNew)
        assertEquals("舞萌DX 2026", options.getValue(ChartType.DX).version)
        assertTrue(options.getValue(ChartType.DX).isNew)

        assertFalse(isChartNew(song, ChartType.SD))
        assertTrue(isChartNew(song, ChartType.DX))
    }

    @Test
    fun `chart without explicit version falls back to song version`() {
        val song = song(songVersion = "GreeN", songNew = false)
        assertEquals("GreeN", song.chartVersion(ChartType.SD))
        assertEquals("GreeN", song.chartVersion(ChartType.DX))
    }

    @Test
    fun `chart without explicit new flag falls back to song flag`() {
        val song = song(songVersion = "GreeN", songNew = true, dxVersion = "GreeN")
        assertTrue(isChartNew(song, ChartType.DX))
    }

    @Test
    fun `b15 pool includes previous version charts and respects per-level flags`() {
        val song2026 = Song(
            id = 1,
            title = "2026 song",
            artist = "",
            genre = "舞萌",
            bpm = 120,
            version = "舞萌DX 2026",
            isNew = true,
            charts = mapOf(
                ChartType.SD to emptyList(),
                ChartType.DX to listOf(
                    ChartMeta("5", 5.0, "-", emptyList()),
                    ChartMeta("13", 13.0, "-", emptyList()),
                ),
            ),
            aliases = emptyList(),
            searchText = "2026 song",
        )
        assertTrue(isChartNew(song2026, ChartType.DX, 0))
        assertTrue(isChartNew(song2026, ChartType.DX, 1))

        // 老歌只补了 MASTER 谱面（谱面级 isNew=true），低难谱面仍属旧曲。
        val mixed = Song(
            id = 2,
            title = "mixed",
            artist = "",
            genre = "舞萌",
            bpm = 120,
            version = "GreeN",
            isNew = true,
            charts = mapOf(
                ChartType.SD to emptyList(),
                ChartType.DX to listOf(
                    ChartMeta("5", 5.0, "-", emptyList(), isNew = false),
                    ChartMeta("13", 13.0, "-", emptyList(), isNew = true),
                ),
            ),
            aliases = emptyList(),
            searchText = "mixed",
        )
        assertFalse(isChartNew(mixed, ChartType.DX, 0))
        assertTrue(isChartNew(mixed, ChartType.DX, 1))
        assertTrue(hasNewChart(mixed, ChartType.DX))
        assertTrue(hasOldChart(mixed, ChartType.DX))
    }

    @Test
    fun `computeB50 reclassifies stale stored flags using current catalog`() {
        val song2026 = Song(
            id = 3,
            title = "carry over",
            artist = "",
            genre = "舞萌",
            bpm = 120,
            version = "舞萌DX 2026",
            isNew = true,
            charts = mapOf(
                ChartType.SD to emptyList(),
                ChartType.DX to listOf(
                    ChartMeta("13", 13.0, "-", emptyList()),
                ),
            ),
            aliases = emptyList(),
            searchText = "carry over",
        )
        val rating = calcChartRating(13.0, 100.5)
        val staleScore = ScoreRow(
            key = scoreKey(3, ChartType.DX, 0),
            songId = 3,
            chartType = ChartType.DX,
            levelIndex = 0,
            achievements = 100.5,
            dxRating = rating,
            dxScore = 2000,
            rate = "sssp",
            fc = "ap",
            fs = null,
            isB35 = true,
        )
        val summary = computeB50(listOf(staleScore), mapOf(3 to song2026))
        assertEquals(0, summary.b35.size)
        assertEquals(1, summary.b15.size)
        assertEquals(rating + 1, summary.b15Sum)
    }
}
