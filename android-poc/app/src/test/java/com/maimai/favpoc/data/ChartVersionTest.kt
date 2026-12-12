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
}
