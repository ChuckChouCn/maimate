package com.maimai.favpoc.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardConfigAnalyzerTest {

    private fun maidata(body: String, bpm: String = "120"): String =
        "&title=Test\n&artist=Test\n&bpm=$bpm\n&inote_5=\n$body"

    private fun ids(body: String): List<String> =
        KeyboardConfigAnalyzer.analyzeMaidata(maidata(body), 5).map { it.configId }

    @Test
    fun analyzerCoverageMatchesKeyboardCatalog() {
        val keyboardIds = MaimaiConfigCatalog.entries
            .filter { it.category == MaimaiConfigCategory.KEYBOARD }
            .map { it.id }
            .toSet()
        assertEquals(keyboardIds, KeyboardConfigAnalyzer.keyboardConfigIds.toSet())
        assertFalse("keyboard_style should be removed", "keyboard_style" in keyboardIds)
    }

    @Test
    fun detectsAnchoredVariants() {
        assertFalse("trill" in KeyboardConfigAnalyzer.keyboardConfigIds)
        assertTrue("anchor_trill" in ids("{8}1,2,1,2,1,2,"))
        assertTrue("anchor_triangle" in ids("{8}1,2,1,3,1,2,1,3,"))
        assertTrue("fixed_track_trill" in ids("{16}1,3,5,1,3,5,1,3,5,"))
        assertFalse("fixed_track_trill" in ids("{8}1,2,1,3,1,2,1,3,"))
        assertTrue("anchor_triangle" in ids("{8}1,2,1,3,1,2,1,3,"))
    }

    @Test
    fun detectsStairSweepAndSteeringWheel() {
        val stair = ids("{16}1,2,3,4,5,6,")
        assertTrue("stair_trill" in stair)
        assertTrue("key_sweep" in stair)

        val wheel = ids("{16}1,2,3,4,5,6,7,8,1,")
        assertTrue("steering_wheel_trill" in wheel)
        assertTrue("key_sweep" in wheel)
        assertFalse("stair_trill" in wheel)
    }

    @Test
    fun detectsJumpBeatHeuristic() {
        val found = ids("{16},1,,4,,8,,3,,6,,2,")
        assertTrue("jump_beat_hand" in found)
    }

    @Test
    fun detectsJackAndPressFamilies() {
        assertTrue("jack" in ids("{8}1,1,1,1,"))
        assertTrue("single_double" in ids("{8}1,2/3,4,5/6,1,2/3,"))
        assertTrue("double_press" in ids("{8}1/2,3/4,"))
        assertTrue("double_shift" in ids("{8}1/2,2/3,3/4,4/5,"))
        assertTrue("double_sweep" in ids("{16}1/2,2/3,3/4,4/5,"))
    }

    @Test
    fun detectsScatterPositioningAndRhythmAttributes() {
        assertTrue("scatter" in ids("{16}1,4,8,2,6,3,7,5,"))
        assertTrue("beat_locked" in ids("{8}1,2,3,4,5,6,7,8,"))
        assertTrue("offbeat" in ids("{8},1,,2,,3,,4,"))
    }

    @Test
    fun detectsHoldTapAndTouchInterleave() {
        val holdSegments = KeyboardConfigAnalyzer.analyzeMaidata(
            maidata("{8}1h[4:1],2,3,"),
            5,
        ).filter { it.configId == "hold_tap" }
        assertTrue(holdSegments.isNotEmpty())
        assertEquals(1, holdSegments.first().inputCount)

        assertTrue("touch_interleave" in ids("{8}B1,1,A2,2,B3,3,"))
    }

    @Test
    fun recordsUsefulSegmentDuration() {
        val segment = KeyboardConfigAnalyzer.analyzeMaidata(
            maidata("{8}1,2,1,2,1,2,", bpm = "120"),
            5,
        ).firstOrNull { it.configId == "anchor_trill" }
        assertTrue(segment != null && segment.durationMs > 1000.0)
        val hold = KeyboardConfigAnalyzer.analyzeMaidata(
            maidata("{8}1h[4:1],2,3,", bpm = "120"),
            5,
        ).firstOrNull { it.configId == "hold_tap" }
        assertTrue(hold != null && hold.durationMs > 0.0)
    }

    @Test
    fun parsesBpmChangesAndIgnoresOtherDifficulties() {
        val text = """
            &title=Test
            &bpm=120
            &inote_4=
            (120){8}1,2,1,2,1,2,
            &inote_5=
            (120){8}1,2,1,2,1,2,
        """.trimIndent()
        val expert = KeyboardConfigAnalyzer.analyzeMaidata(text, 4)
        val master = KeyboardConfigAnalyzer.analyzeMaidata(text, 5)
        assertTrue(expert.any { it.configId == "anchor_trill" })
        assertTrue(master.any { it.configId == "anchor_trill" })
        assertTrue(KeyboardConfigAnalyzer.analyzeMaidata(text, 2).isEmpty())
    }
}
