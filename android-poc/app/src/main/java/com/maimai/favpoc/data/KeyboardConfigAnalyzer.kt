package com.maimai.favpoc.data

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min

data class KeyboardConfigSegment(
    val configId: String,
    val startBeat: Double,
    val endBeat: Double,
    val startMeasure: Int,
    val endMeasure: Int,
    val inputCount: Int,
    val detail: String,
    val durationMs: Double = 0.0,
)

/**
 * 键盘类配置的谱面识别器。
 *
 * 输入就是谱面预览使用的 maidata（`&inote_n=` 记录）；只解析按键 / Touch 的落点、时刻和
 * 长条时长，不做滑条几何。识别规则优先采用社区叫法对应的可复现几何特征，边界模糊的词条
 * 明确按启发式或模板规则处理，结果用于配置大全的段落推荐，暂不写入谱面预览。
 */
object KeyboardConfigAnalyzer {

    val keyboardConfigIds: List<String> = listOf(
        "stair_trill",
        "anchor_trill",
        "anchor_triangle",
        "fixed_track_trill",
        "steering_wheel_trill",
        "jump_beat_hand",
        "jack",
        "single_double",
        "double_press",
        "double_shift",
        "double_sweep",
        "key_sweep",
        "scatter",
        "beat_locked",
        "offbeat",
        "hold_tap",
        "touch_interleave",
    )

    fun analyzeMaidata(maidata: String, difficulty: Int): List<KeyboardConfigSegment> {
        val parsed = SimaiMaidataParser.parseChart(maidata, difficulty) ?: return emptyList()
        return analyze(parsed)
    }

    internal fun analyze(parsed: SimaiMaidataParser.ParsedChart): List<KeyboardConfigSegment> {
        val groups = groupOnsets(parsed.notes)
        if (groups.size < 2) return emptyList()

        val out = ArrayList<KeyboardConfigSegment>()
        detectDirectionalRuns(groups, out)
        detectAnchored(groups, out)
        detectFixedTrack(groups, out)
        detectJumpBeat(groups, out)
        detectJack(groups, out)
        detectSingleDouble(groups, out)
        detectDoublePress(groups, out)
        detectDoubleShift(groups, out)
        detectDoubleSweep(groups, out)
        detectScatter(groups, out)
        detectBeatLocked(groups, out)
        detectOffbeat(groups, out)
        detectHoldTap(groups, out)
        detectTouchInterleave(groups, out)
        return out
    }

    // ------------------------------------------------------------------
    // 交互 / 位移
    // ------------------------------------------------------------------

    private fun detectDirectionalRuns(
        groups: List<OnsetGroup>,
        out: MutableList<KeyboardConfigSegment>,
    ) {
        var i = 0
        while (i < groups.size - 1) {
            val g0 = groups[i]
            val g1 = groups[i + 1]
            if (!g0.isSingleButton || !g1.isSingleButton) {
                i++
                continue
            }
            val p0 = g0.buttonNotes[0].position!!
            val p1 = g1.buttonNotes[0].position!!
            val dir = adjacentDirection(p0, p1)
            if (dir == null) {
                i++
                continue
            }
            val gap = g1.timing - g0.timing
            if (!isGapInRange(g0, g1, maxBeats = 1.0, maxMs = 1000.0)) {
                i++
                continue
            }
            var j = i + 2
            while (j < groups.size) {
                val prev = groups[j - 1]
                val g = groups[j]
                if (!g.isSingleButton) break
                val prevPos = prev.buttonNotes[0].position!!
                val pos = g.buttonNotes[0].position!!
                if (adjacentDirection(prevPos, pos) != dir) break
                if (!isGapInRange(prev, g, maxBeats = 1.0, maxMs = 1000.0)) break
                if (!closeGap(g.timing - prev.timing, gap)) break
                j++
            }
            val length = j - i
            if (length >= 4) {
                val positions = (i until j).map { groups[it].buttonNotes[0].position!! }
                val distinct = positions.toSet().size
                // 只走完一遍 8 键还不算绕圈；至少跨过一圈回到起点附近才是方向盘。
                val isPerimeter = length >= 9 && distinct == 8
                val isDenseSweep = length >= 4 && (i until j - 1).all { k ->
                    isGapInRange(groups[k], groups[k + 1], maxBeats = 0.25, maxMs = 600.0)
                }
                if (isPerimeter) {
                    val dirLabel = if (dir > 0) "顺时针" else "逆时针"
                    out += segment(
                        configId = "steering_wheel_trill",
                        start = groups[i],
                        end = groups[j - 1],
                        inputCount = length,
                        detail = "${dirLabel}绕圈 ×$length",
                    )
                } else {
                    out += segment(
                        configId = "stair_trill",
                        start = groups[i],
                        end = groups[j - 1],
                        inputCount = length,
                        detail = "相邻 ${positions.first()}→${positions.last()} ×$length",
                    )
                }
                if (isDenseSweep) {
                    out += segment(
                        configId = "key_sweep",
                        start = groups[i],
                        end = groups[j - 1],
                        inputCount = length,
                        detail = "快速扫键 ${positions.first()}→${positions.last()} ×$length",
                    )
                }
                i = j
            } else {
                i++
            }
        }
    }

    private fun detectAnchored(groups: List<OnsetGroup>, out: MutableList<KeyboardConfigSegment>) {
        var i = 0
        while (i < groups.size - 2) {
            val g0 = groups[i]
            val g1 = groups[i + 1]
            if (!g0.isSingleButton || !g1.isSingleButton) {
                i++
                continue
            }
            val anchor = g0.buttonNotes[0].position!!
            val firstMoving = g1.buttonNotes[0].position!!
            if (anchor == firstMoving) {
                i++
                continue
            }
            val gap = g1.timing - g0.timing
            if (!isGapInRange(g0, g1, maxBeats = 0.5, maxMs = 1000.0)) {
                i++
                continue
            }
            val movingCounts = LinkedHashMap<Int, Int>()
            movingCounts[firstMoving] = 1
            var j = i + 2
            while (j < groups.size) {
                val g = groups[j]
                val prev = groups[j - 1]
                if (!g.isSingleButton) break
                val pos = g.buttonNotes[0].position!!
                val shouldBeAnchor = (j - i) % 2 == 0
                if (shouldBeAnchor) {
                    if (pos != anchor) break
                } else {
                    if (pos == anchor) break
                    movingCounts[pos] = (movingCounts[pos] ?: 0) + 1
                }
                if (!isGapInRange(prev, g, maxBeats = 0.5, maxMs = 1000.0)) break
                if (!closeGap(g.timing - prev.timing, gap)) break
                j++
            }
            val length = j - i
            when {
                length >= 6 && movingCounts.size == 1 -> {
                    out += segment(
                        configId = "anchor_trill",
                        start = groups[i],
                        end = groups[j - 1],
                        inputCount = length,
                        detail = "轴 $anchor + 移动点 ${movingCounts.keys.first()} ×$length",
                    )
                    i = j
                }
                length >= 8 && movingCounts.size >= 2 && movingCounts.values.all { it >= 2 } -> {
                    out += segment(
                        configId = "anchor_triangle",
                        start = groups[i],
                        end = groups[j - 1],
                        inputCount = length,
                        detail = "轴 $anchor + 移动点 ${movingCounts.keys.joinToString("/")} ×$length",
                    )
                    i = j
                }
                else -> i++
            }
        }
    }

    private fun detectFixedTrack(groups: List<OnsetGroup>, out: MutableList<KeyboardConfigSegment>) {
        var i = 0
        while (i < groups.size - 1) {
            val g0 = groups[i]
            val g1 = groups[i + 1]
            if (!g0.isSingleButton || !g1.isSingleButton) {
                i++
                continue
            }
            val gap = g1.timing - g0.timing
            if (!isGapInRange(g0, g1, maxBeats = 0.5, maxMs = 1000.0)) {
                i++
                continue
            }
            var runEnd = i + 2
            while (runEnd < groups.size) {
                val prev = groups[runEnd - 1]
                val g = groups[runEnd]
                if (!g.isSingleButton) break
                if (!isGapInRange(prev, g, maxBeats = 0.5, maxMs = 1000.0)) break
                if (!closeGap(g.timing - prev.timing, gap)) break
                runEnd++
            }
            var s = i
            while (s + 9 <= runEnd) {
                var matched = false
                for (period in 3..4) {
                    val minLength = period * 3
                    if (s + minLength > runEnd) continue
                    val route = (0 until period).map { groups[s + it].buttonNotes[0].position!! }
                    if (route.toSet().size < 3) continue
                    // 固定轨每一步都应换键，不能混入同键连打。
                    if (route.indices.any { route[it] == route[(it + 1) % period] }) continue
                    // 轴交互 / 轴三角的固定轴会在奇偶位重复，优先交给锚定识别。
                    if (period == 4 && (route[0] == route[2] || route[1] == route[3])) continue
                    var periodic = true
                    for (k in period until minLength) {
                        val a = groups[s + k].buttonNotes[0].position!!
                        val b = groups[s + k - period].buttonNotes[0].position!!
                        if (a != b) {
                            periodic = false
                            break
                        }
                    }
                    if (!periodic) continue
                    var e = s + minLength
                    while (e < runEnd) {
                        val pos = groups[e].buttonNotes[0].position!!
                        val expected = groups[e - period].buttonNotes[0].position!!
                        if (pos != expected) break
                        e++
                    }
                    out += segment(
                        configId = "fixed_track_trill",
                        start = groups[s],
                        end = groups[e - 1],
                        inputCount = e - s,
                        detail = "固定顺序 ${route.joinToString("→")} 循环 ×${e - s}",
                    )
                    s = e
                    matched = true
                    break
                }
                if (!matched) s++
            }
            i = runEnd
        }
    }

    private fun detectJumpBeat(groups: List<OnsetGroup>, out: MutableList<KeyboardConfigSegment>) {
        var i = 0
        while (i < groups.size - 1) {
            val g0 = groups[i]
            if (!g0.isSingleButton) {
                i++
                continue
            }
            var j = i + 1
            var offGridCount = if (isOffGrid16th(g0.timing)) 1 else 0
            var bigJumps = 0
            while (j < groups.size) {
                val prev = groups[j - 1]
                val g = groups[j]
                if (!g.isSingleButton) break
                if (!isGapInRange(prev, g, maxBeats = 1.0, maxMs = 1000.0)) break
                if (isOffGrid16th(g.timing)) offGridCount++
                val p0 = prev.buttonNotes[0].position!!
                val p1 = g.buttonNotes[0].position!!
                if (circularDistance(p0, p1) >= 3) bigJumps++
                j++
            }
            val length = j - i
            if (length >= 6 && offGridCount * 2 >= length && bigJumps >= 2) {
                out += segment(
                    configId = "jump_beat_hand",
                    start = groups[i],
                    end = groups[j - 1],
                    inputCount = length,
                    detail = "启发式：跳拍相位 + 大跨度换位 ×$length",
                )
            }
            i = j
        }
    }

    private fun detectJack(groups: List<OnsetGroup>, out: MutableList<KeyboardConfigSegment>) {
        var i = 0
        while (i < groups.size - 2) {
            val g0 = groups[i]
            if (!g0.isSingleButton) {
                i++
                continue
            }
            val pos = g0.buttonNotes[0].position!!
            var j = i + 1
            while (j < groups.size) {
                val prev = groups[j - 1]
                val g = groups[j]
                if (!g.isSingleButton || g.buttonNotes[0].position != pos) break
                if (!isGapInRange(prev, g, maxBeats = 0.5, maxMs = 800.0)) break
                j++
            }
            val length = j - i
            if (length >= 3) {
                out += segment(
                    configId = "jack",
                    start = groups[i],
                    end = groups[j - 1],
                    inputCount = length,
                    detail = "同键 $pos 纵连 ×$length",
                )
                i = j
            } else {
                i++
            }
        }
    }

    // ------------------------------------------------------------------
    // 押类
    // ------------------------------------------------------------------

    private fun detectSingleDouble(groups: List<OnsetGroup>, out: MutableList<KeyboardConfigSegment>) {
        var i = 0
        while (i < groups.size - 3) {
            val g0 = groups[i]
            if (!g0.isPlainButtonGroup || g0.buttonCount !in 1..2) {
                i++
                continue
            }
            val startSize = g0.buttonCount
            val second = groups.getOrNull(i + 1) ?: break
            if (!second.isPlainButtonGroup || second.buttonCount !in 1..2 || second.buttonCount == startSize) {
                i++
                continue
            }
            val gap = second.timing - g0.timing
            if (!isGapInRange(g0, second, maxBeats = 1.0, maxMs = 1000.0)) {
                i++
                continue
            }
            var j = i + 2
            while (j < groups.size) {
                val prev = groups[j - 1]
                val g = groups[j]
                if (!g.isPlainButtonGroup || g.buttonCount !in 1..2) break
                val expected = if ((j - i) % 2 == 0) startSize else 3 - startSize
                if (g.buttonCount != expected) break
                if (!isGapInRange(prev, g, maxBeats = 1.0, maxMs = 1000.0)) break
                if (!closeGap(g.timing - prev.timing, gap)) break
                j++
            }
            val length = j - i
            if (length >= 6) {
                out += segment(
                    configId = "single_double",
                    start = groups[i],
                    end = groups[j - 1],
                    inputCount = length,
                    detail = if (startSize == 1) "单→双→单→双 ×$length" else "双→单→双→单 ×$length",
                )
                i = j
            } else {
                i++
            }
        }
    }

    private fun detectDoublePress(groups: List<OnsetGroup>, out: MutableList<KeyboardConfigSegment>) {
        var i = 0
        while (i < groups.size) {
            if (groups[i].buttonCount < 2) {
                i++
                continue
            }
            var j = i + 1
            while (j < groups.size) {
                val prev = groups[j - 1]
                val g = groups[j]
                if (g.buttonCount < 2) break
                if (!isGapInRange(prev, g, maxBeats = 1.0, maxMs = 1000.0)) break
                j++
            }
            val runGroups = j - i
            if (runGroups >= 2) {
                val totalInputs = (i until j).sumOf { groups[it].buttonCount }
                out += segment(
                    configId = "double_press",
                    start = groups[i],
                    end = groups[j - 1],
                    inputCount = totalInputs,
                    detail = "双押 ×$runGroups 组 / $totalInputs 键",
                )
                i = j
            } else {
                i++
            }
        }
    }

    private fun detectDoubleShift(groups: List<OnsetGroup>, out: MutableList<KeyboardConfigSegment>) {
        var i = 0
        while (i < groups.size - 2) {
            val g0 = groups[i]
            if (!g0.isDoubleChord) {
                i++
                continue
            }
            val g1 = groups[i + 1]
            if (!g1.isDoubleChord) {
                i++
                continue
            }
            val d0 = chordShiftDirection(g0.positions, g1.positions, step = 1)
            if (d0 == null) {
                i++
                continue
            }
            val gap = g1.timing - g0.timing
            if (!isGapInRange(g0, g1, maxBeats = 1.0, maxMs = 1000.0)) {
                i++
                continue
            }
            var j = i + 2
            while (j < groups.size) {
                val prev = groups[j - 1]
                val g = groups[j]
                if (!g.isDoubleChord) break
                val dir = chordShiftDirection(prev.positions, g.positions, step = 1) ?: break
                if (dir != d0) break
                if (!isGapInRange(prev, g, maxBeats = 1.0, maxMs = 1000.0)) break
                if (!closeGap(g.timing - prev.timing, gap)) break
                j++
            }
            val length = j - i
            if (length >= 3) {
                val pStart = groups[i].positions.sorted().joinToString("/")
                val pEnd = groups[j - 1].positions.sorted().joinToString("/")
                out += segment(
                    configId = "double_shift",
                    start = groups[i],
                    end = groups[j - 1],
                    inputCount = length * 2,
                    detail = "双押位移 $pStart→$pEnd ×$length 组",
                )
                i = j
            } else {
                i++
            }
        }
    }

    private fun detectDoubleSweep(groups: List<OnsetGroup>, out: MutableList<KeyboardConfigSegment>) {
        var i = 0
        while (i < groups.size - 3) {
            val g0 = groups[i]
            val g1 = groups[i + 1]
            if (!g0.isDoubleChord || !g1.isDoubleChord) {
                i++
                continue
            }
            val firstMove = findUniformChordMove(g0.positions, g1.positions)
            if (firstMove == null) {
                i++
                continue
            }
            if (!isGapInRange(g0, g1, maxBeats = 0.5, maxMs = 1000.0)) {
                i++
                continue
            }
            var j = i + 2
            while (j < groups.size) {
                val prev = groups[j - 1]
                val g = groups[j]
                if (!g.isDoubleChord) break
                val move = findUniformChordMove(prev.positions, g.positions) ?: break
                if (move != firstMove) break
                if (!isGapInRange(prev, g, maxBeats = 0.5, maxMs = 1000.0)) break
                j++
            }
            val length = j - i
            if (length >= 4) {
                val pStart = groups[i].positions.sorted().joinToString("/")
                val pEnd = groups[j - 1].positions.sorted().joinToString("/")
                out += segment(
                    configId = "double_sweep",
                    start = groups[i],
                    end = groups[j - 1],
                    inputCount = length * 2,
                    detail = "双押扫段 $pStart→$pEnd ×$length 组",
                )
                i = j
            } else {
                i++
            }
        }
    }

    // ------------------------------------------------------------------
    // 位移 / 节奏
    // ------------------------------------------------------------------

    private fun detectScatter(groups: List<OnsetGroup>, out: MutableList<KeyboardConfigSegment>) {
        var i = 0
        while (i < groups.size - 7) {
            val g0 = groups[i]
            if (!g0.isSingleButton) {
                i++
                continue
            }
            val next = groups[i + 1]
            if (!next.isSingleButton) {
                i++
                continue
            }
            val gap = next.timing - g0.timing
            if (!isGapInRange(g0, next, maxBeats = 0.5, maxMs = 1000.0)) {
                i++
                continue
            }
            var j = i + 2
            while (j < groups.size) {
                val prev = groups[j - 1]
                val g = groups[j]
                if (!g.isSingleButton) break
                if (!isGapInRange(prev, g, maxBeats = 0.5, maxMs = 1000.0)) break
                if (!closeGap(g.timing - prev.timing, gap)) break
                j++
            }
            val length = j - i
            if (length >= 8) {
                val positions = (i until j).map { groups[it].buttonNotes[0].position!! }
                val distinct = positions.toSet().size
                val jumps = positions.zipWithNext().count { (a, b) -> circularDistance(a, b) >= 2 }
                if (distinct >= 4 && jumps >= 3) {
                    out += segment(
                        configId = "scatter",
                        start = groups[i],
                        end = groups[j - 1],
                        inputCount = length,
                        detail = "散点 $length 键 · $jumps 次跳位",
                    )
                }
            }
            i = j
        }
    }

    private fun detectBeatLocked(groups: List<OnsetGroup>, out: MutableList<KeyboardConfigSegment>) {
        var i = 0
        while (i < groups.size - 7) {
            val g0 = groups[i]
            val g1 = groups[i + 1]
            val gap = g1.timing - g0.timing
            if (!isGapInRange(g0, g1, maxBeats = 1.0, maxMs = 1000.0)) {
                i++
                continue
            }
            var j = i + 2
            while (j < groups.size) {
                val prev = groups[j - 1]
                val g = groups[j]
                if (!isGapInRange(prev, g, maxBeats = 1.0, maxMs = 1000.0)) break
                if (!closeGap(g.timing - prev.timing, gap)) break
                j++
            }
            val subdivision = standardSubdivision(gap)
            val length = j - i
            if (length >= 8 && subdivision != null) {
                out += segment(
                    configId = "beat_locked",
                    start = groups[i],
                    end = groups[j - 1],
                    inputCount = length,
                    detail = "${subdivision} ×$length 稳定等间隔",
                )
            }
            i = j
        }
    }

    private fun detectOffbeat(groups: List<OnsetGroup>, out: MutableList<KeyboardConfigSegment>) {
        var i = 0
        while (i < groups.size - 3) {
            val g0 = groups[i]
            if (!g0.isSingleButton || !isHalfBeatPhase(g0.timing)) {
                i++
                continue
            }
            var j = i + 1
            while (j < groups.size) {
                val prev = groups[j - 1]
                val g = groups[j]
                if (!g.isSingleButton || !isHalfBeatPhase(g.timing)) break
                val gap = g.timing - prev.timing
                if (!closeGap(gap, 1.0)) break
                if (!isGapInRange(prev, g, maxBeats = 1.0, maxMs = 2000.0)) break
                j++
            }
            val length = j - i
            if (length >= 4) {
                out += segment(
                    configId = "offbeat",
                    start = groups[i],
                    end = groups[j - 1],
                    inputCount = length,
                    detail = "半拍起音 ×$length",
                )
                i = j
            } else {
                i++
            }
        }
    }

    // ------------------------------------------------------------------
    // 长条 / Touch
    // ------------------------------------------------------------------

    private fun detectHoldTap(groups: List<OnsetGroup>, out: MutableList<KeyboardConfigSegment>) {
        val taps = groups.flatMap { g ->
            g.notes.filter { it.position != null && it.kind in setOf(SimaiNoteKind.TAP, SimaiNoteKind.BREAK) }
        }
        for (g in groups) {
            for (note in g.notes) {
                if (note.kind != SimaiNoteKind.HOLD || note.durationBeats <= 0.0) continue
                val start = note.timing
                val end = note.timing + note.durationBeats
                val inside = taps.count { tap ->
                    tap.timing > start + 1e-4 && tap.timing < end - 1e-4
                }
                if (inside > 0) {
                    out += KeyboardConfigSegment(
                        configId = "hold_tap",
                        startBeat = start,
                        endBeat = end,
                        startMeasure = measureOf(start),
                        endMeasure = measureOf(end),
                        inputCount = inside,
                        detail = "Hold 内夹 $inside 个 Tap",
                        durationMs = note.durationMs,
                    )
                }
            }
        }
    }

    private fun detectTouchInterleave(groups: List<OnsetGroup>, out: MutableList<KeyboardConfigSegment>) {
        var i = 0
        while (i < groups.size - 3) {
            val g0 = groups[i]
            if (g0.notes.size != 1) {
                i++
                continue
            }
            val firstIsTouch = g0.notes[0].isTouchKind
            var j = i + 1
            while (j < groups.size) {
                val prev = groups[j - 1]
                val g = groups[j]
                if (g.notes.size != 1) break
                val isTouch = g.notes[0].isTouchKind
                val expected = if ((j - i) % 2 == 0) firstIsTouch else !firstIsTouch
                if (isTouch != expected) break
                if (!isGapInRange(prev, g, maxBeats = 0.5, maxMs = 1000.0)) break
                j++
            }
            val length = j - i
            if (length >= 4) {
                out += segment(
                    configId = "touch_interleave",
                    start = groups[i],
                    end = groups[j - 1],
                    inputCount = length,
                    detail = "Touch↔按键 ×$length",
                )
                i = j
            } else {
                i++
            }
        }
    }

    // ------------------------------------------------------------------
    // 几何 / 分组辅助
    // ------------------------------------------------------------------

    private fun groupOnsets(notes: List<SimaiNote>): List<OnsetGroup> {
        if (notes.isEmpty()) return emptyList()
        val sorted = notes.sortedBy { it.timing }
        val groups = ArrayList<OnsetGroup>()
        var current = ArrayList<SimaiNote>()
        var currentTiming = sorted.first().timing
        for (note in sorted) {
            if (abs(note.timing - currentTiming) > 1e-4) {
                groups += OnsetGroup(currentTiming, current.first().timingMs, current)
                current = ArrayList()
                currentTiming = note.timing
            }
            current.add(note)
        }
        if (current.isNotEmpty()) {
            groups += OnsetGroup(currentTiming, current.first().timingMs, current)
        }
        return groups
    }

    private fun segment(
        configId: String,
        start: OnsetGroup,
        end: OnsetGroup,
        inputCount: Int,
        detail: String,
    ): KeyboardConfigSegment = KeyboardConfigSegment(
        configId = configId,
        startBeat = start.timing,
        endBeat = end.timing,
        startMeasure = measureOf(start.timing),
        endMeasure = measureOf(end.timing),
        inputCount = inputCount,
        detail = detail,
        durationMs = (end.timingMs - start.timingMs).coerceAtLeast(0.0),
    )

    private fun measureOf(beat: Double): Int = floor(beat / 4.0).toInt() + 1

    private fun isGapInRange(
        a: OnsetGroup,
        b: OnsetGroup,
        maxBeats: Double,
        maxMs: Double,
    ): Boolean {
        val db = b.timing - a.timing
        val dm = b.timingMs - a.timingMs
        return db > 1e-4 && db <= maxBeats + 0.02 && dm > 0.0 && dm <= maxMs + 1.0
    }

    private fun closeGap(a: Double, b: Double): Boolean =
        abs(a - b) <= 0.012 + abs(b) * 0.01

    private fun circularDistance(a: Int, b: Int): Int {
        val d = abs(a - b) % 8
        return min(d, 8 - d)
    }

    /** 相邻按键的环绕方向：+1 顺时针，-1 逆时针；非相邻返回 null。 */
    private fun adjacentDirection(from: Int, to: Int): Int? {
        val d = ((to - from) % 8 + 8) % 8
        return when (d) {
            1 -> 1
            7 -> -1
            else -> null
        }
    }

    private fun wrapPosition(position: Int, delta: Int): Int =
        ((position - 1 + delta) % 8 + 8) % 8 + 1

    private fun chordShiftDirection(a: List<Int>, b: List<Int>, step: Int): Int? {
        if (a.size != 2 || b.size != 2) return null
        for (dir in listOf(1, -1)) {
            val moved = a.map { wrapPosition(it, dir * step) }.sorted()
            if (moved == b.sorted()) return dir
        }
        return null
    }

    private fun findUniformChordMove(a: List<Int>, b: List<Int>): Int? {
        if (a.size != 2 || b.size != 2) return null
        for (step in listOf(1, -1, 2, -2)) {
            val moved = a.map { wrapPosition(it, step) }.sorted()
            if (moved == b.sorted()) return step
        }
        return null
    }

    private fun standardSubdivision(gap: Double): String? {
        val candidates = listOf(
            1.0 / 12.0 to "48分",
            1.0 / 6.0 to "24分",
            1.0 / 3.0 to "12分",
            0.25 to "16分",
            0.5 to "8分",
            1.0 to "4分",
        )
        return candidates.firstOrNull { (value, _) -> abs(gap - value) <= 0.02 }?.second
    }

    private fun isHalfBeatPhase(timing: Double): Boolean {
        val frac = timing - floor(timing)
        return abs(frac - 0.5) <= 0.05
    }

    private fun isOffGrid16th(timing: Double): Boolean {
        val phase = timing - floor(timing / 0.5) * 0.5
        return phase in 0.15..0.35
    }

    private data class OnsetGroup(
        val timing: Double,
        val timingMs: Double,
        val notes: List<SimaiNote>,
    ) {
        val buttonNotes: List<SimaiNote> = notes.filter { it.position != null }
        val positions: List<Int> = buttonNotes.map { it.position!! }
        val buttonCount: Int = buttonNotes.size
        val isSingleButton: Boolean = notes.size == 1 && notes[0].position != null
        val isPlainButtonGroup: Boolean = notes.isNotEmpty() && notes.all { it.position != null }
        val isDoubleChord: Boolean = isPlainButtonGroup && positions.size == 2 && positions[0] != positions[1]
    }
}

internal enum class SimaiNoteKind {
    TAP,
    BREAK,
    HOLD,
    SLIDE,
    TOUCH,
    TOUCH_HOLD,
}

internal data class SimaiNote(
    val timing: Double,
    val timingMs: Double,
    val position: Int?,
    val kind: SimaiNoteKind,
    val durationBeats: Double = 0.0,
    val durationMs: Double = 0.0,
) {
    val isTouchKind: Boolean
        get() = kind == SimaiNoteKind.TOUCH || kind == SimaiNoteKind.TOUCH_HOLD
}

internal object SimaiMaidataParser {
    data class ParsedChart(
        val initialBpm: Double,
        val notes: List<SimaiNote>,
    )

    private val inoteHeaderRegex = Regex("^&inote_(\\d)=(.*)$", RegexOption.IGNORE_CASE)
    private val bpmMarkerRegex = Regex("^\\((\\d+(?:\\.\\d+)?)\\)")
    private val divisorMarkerRegex = Regex("^\\{(\\d+(?:\\.\\d+)?)\\}")
    private val hsMarkerRegex = Regex("^<HS\\*[-+]?\\d*\\.?\\d+>", RegexOption.IGNORE_CASE)
    private val holdRegex = Regex("^(\\d+)[hbx]{1,3}\\[(?:([\\d.]+):([\\d.]+)|#([\\d.]+))\\][bx]*$", RegexOption.IGNORE_CASE)
    private val slideRegex = Regex("^(\\d+)[bx?!@]*[-<>^vpqszVw*].*$", RegexOption.IGNORE_CASE)
    private val touchRegex = Regex("^([ABCDE])(\\d*)([hbfx]*)(?:\\[([\\d.]+):([\\d.]+)|#([\\d.]+)\\])?$", RegexOption.IGNORE_CASE)
    private val tapRegex = Regex("^(\\d+)([bx$]*)$", RegexOption.IGNORE_CASE)

    fun parseChart(maidata: String, difficulty: Int): ParsedChart? {
        val normalized = maidata.replace("\r", "")
        var initialBpm = Double.NaN
        val inotes = HashMap<Int, StringBuilder>()
        var currentDifficulty: Int? = null

        for (line in normalized.split('\n')) {
            val trimmed = line.trim()
            val inoteMatch = inoteHeaderRegex.matchEntire(trimmed)
            if (inoteMatch != null) {
                val diff = inoteMatch.groupValues[1].toIntOrNull()
                val rest = inoteMatch.groupValues[2]
                if (diff != null) {
                    val builder = StringBuilder()
                    if (rest.isNotEmpty()) builder.append(rest)
                    inotes[diff] = builder
                    currentDifficulty = diff
                }
                continue
            }
            if (trimmed.startsWith("&")) {
                currentDifficulty = null
                if (trimmed.startsWith("&bpm=", ignoreCase = true)) {
                    initialBpm = trimmed.substringAfter('=').trim().toDoubleOrNull() ?: initialBpm
                }
                continue
            }
            currentDifficulty?.let { diff ->
                inotes[diff]?.append('\n')?.append(line)
            }
        }

        if (initialBpm.isNaN()) return null
        val body = inotes[difficulty]?.toString() ?: return null
        if (body.isBlank()) return null
        val notes = parseNotes(body, initialBpm)
        return ParsedChart(initialBpm = initialBpm, notes = notes)
    }

    private fun parseNotes(chartBody: String, initialBpm: Double): List<SimaiNote> {
        val notes = ArrayList<SimaiNote>()
        var currentBpm = initialBpm
        var divisor = 4.0
        var currentBeat = 0.0
        var currentMs = 0.0
        var pos = 0

        while (pos < chartBody.length) {
            while (pos < chartBody.length && chartBody[pos].isWhitespace()) pos++
            if (pos >= chartBody.length) break

            val content = StringBuilder()
            val startPos = pos
            while (pos < chartBody.length && chartBody[pos] != ',') {
                val ch = chartBody[pos]
                if (ch.isWhitespace()) {
                    pos++
                    continue
                }
                if (ch == '(') {
                    val rest = chartBody.substring(pos)
                    val m = bpmMarkerRegex.find(rest)
                    if (m != null) {
                        m.groupValues[1].toDoubleOrNull()?.let { currentBpm = it }
                        pos += m.value.length
                        continue
                    }
                }
                if (ch == '{') {
                    val rest = chartBody.substring(pos)
                    val m = divisorMarkerRegex.find(rest)
                    if (m != null) {
                        m.groupValues[1].toDoubleOrNull()?.takeIf { it > 0.0 }?.let { divisor = it }
                        pos += m.value.length
                        continue
                    }
                }
                if (ch == '<') {
                    val rest = chartBody.substring(pos)
                    val m = hsMarkerRegex.find(rest)
                    if (m != null) {
                        pos += m.value.length
                        continue
                    }
                }
                content.append(ch)
                pos++
            }
            if (pos == startPos && pos < chartBody.length && chartBody[pos] != ',') {
                pos++
                continue
            }

            val beatIncrement = 4.0 / divisor
            val slotContent = content.toString()
            if (slotContent.isNotBlank()) {
                val noteGroups = splitGroups(slotContent)
                for (group in noteGroups) {
                    val trimmed = group.trim()
                    if (trimmed.isEmpty()) continue
                    val noteStr = trimmed.removePrefix("`")
                    if (noteStr.isEmpty()) continue
                    notes += parseNoteString(noteStr, currentBeat, currentMs, currentBpm)
                }
            }

            currentBeat += beatIncrement
            currentMs += 60000.0 * beatIncrement / currentBpm
            if (pos < chartBody.length && chartBody[pos] == ',') pos++
        }
        return notes
    }

    private fun splitGroups(slotContent: String): List<String> {
        val groups = ArrayList<String>()
        var current = StringBuilder()
        for (ch in slotContent) {
            when (ch) {
                '`' -> {
                    if (current.isNotBlank()) groups += current.toString()
                    current = StringBuilder("`")
                }
                '/' -> {
                    if (current.isNotBlank()) groups += current.toString()
                    current = StringBuilder()
                }
                else -> current.append(ch)
            }
        }
        if (current.isNotBlank()) groups += current.toString()
        return groups
    }

    private fun parseNoteString(
        noteStr: String,
        timing: Double,
        timingMs: Double,
        bpm: Double,
    ): List<SimaiNote> {
        val s = noteStr.trim()
        if (s.isEmpty()) return emptyList()

        val holdMatch = holdRegex.matchEntire(s)
        if (holdMatch != null) {
            val position = holdMatch.groupValues[1].toIntOrNull()
            if (position == null || position !in 1..8) return emptyList()
            val divisor = holdMatch.groupValues[2].toDoubleOrNull()
            val beats = holdMatch.groupValues[3].toDoubleOrNull()
            val seconds = holdMatch.groupValues[4].toDoubleOrNull()
            val duration = when {
                divisor != null && beats != null && divisor > 0.0 -> (4.0 / divisor) * beats
                seconds != null -> seconds * bpm / 60.0
                else -> 0.0
            }
            val durationMs = when {
                seconds != null && seconds > 0.0 -> seconds * 1000.0
                duration > 0.0 && bpm > 0.0 -> duration * 60000.0 / bpm
                else -> 0.0
            }
            return listOf(
                SimaiNote(
                    timing = timing,
                    timingMs = timingMs,
                    position = position,
                    kind = SimaiNoteKind.HOLD,
                    durationBeats = duration,
                    durationMs = durationMs,
                ),
            )
        }

        if (slideRegex.matches(s)) {
            val position = s.takeWhile { it.isDigit() }.toIntOrNull()
            if (position == null || position !in 1..8) return emptyList()
            return listOf(
                SimaiNote(timing = timing, timingMs = timingMs, position = position, kind = SimaiNoteKind.SLIDE),
            )
        }

        if (s.length >= 2 && s.all { it.isDigit() }) {
            val digits = s.map { it - '0' }
            if (digits.all { it in 1..8 }) {
                return digits.map { pos ->
                    SimaiNote(timing = timing, timingMs = timingMs, position = pos, kind = SimaiNoteKind.TAP)
                }
            }
        }

        val touchMatch = touchRegex.matchEntire(s)
        if (touchMatch != null) {
            val region = touchMatch.groupValues[1].uppercase(Locale.ROOT)
            val sensor = touchMatch.groupValues[2]
            val modifiers = touchMatch.groupValues[3].lowercase(Locale.ROOT)
            val valid = when (region) {
                "C" -> sensor.isEmpty() || sensor == "1" || sensor == "2"
                "A", "B", "D", "E" -> sensor.toIntOrNull() in 1..8
                else -> false
            }
            if (valid) {
                return listOf(
                    SimaiNote(
                        timing = timing,
                        timingMs = timingMs,
                        position = null,
                        kind = if (modifiers.contains('h')) SimaiNoteKind.TOUCH_HOLD else SimaiNoteKind.TOUCH,
                    ),
                )
            }
        }

        val tapMatch = tapRegex.matchEntire(s)
        if (tapMatch != null) {
            val position = tapMatch.groupValues[1].toIntOrNull()
            if (position != null && position in 1..8) {
                val modifiers = tapMatch.groupValues[2].lowercase(Locale.ROOT)
                return listOf(
                    SimaiNote(
                        timing = timing,
                        timingMs = timingMs,
                        position = position,
                        kind = if (modifiers.contains('b')) SimaiNoteKind.BREAK else SimaiNoteKind.TAP,
                    ),
                )
            }
        }
        return emptyList()
    }
}
