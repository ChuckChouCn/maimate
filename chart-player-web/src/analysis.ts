import {
  type Chart,
  type Note,
  TimingTimeline,
  isTapNote,
  isHoldStartNote,
  isHoldEndNote,
  isSlideNote,
  isTouchNote,
  isTouchHoldStartNote,
} from "@lxns-network/maimai-chart-engine";

export interface SubdivisionStats {
  label: string;
  count: number;
  ratio: number;
}

export interface MeasureDensity {
  measure: number;
  startBeat: number;
  endBeat: number;
  startMs: number;
  endMs: number;
  count: number;
  nps: number;
  breakCount: number;
  unprotectedBreakCount: number;
  dominantSubdiv: string;
}

export interface PeakSection {
  startMeasure: number;
  endMeasure: number;
  startBeat: number;
  endBeat: number;
  peakNps: number;
  avgNps: number;
  noteCount: number;
  breakCount: number;
}

export interface BpmChangeInfo {
  measure: number;
  beat: number;
  bpm: number;
}

/**
 * 连续相同节奏型的一段。count 为击打点数量（16分 ×4 表示 4 个点、3 个间隔）。
 * gap / hold 段不是节奏型，count 固定为 0。
 */
export interface RhythmRun {
  /** rhythm = 可命名的节奏型；gap = 空隙；hold = Hold/Slide 覆盖的长条段。 */
  kind: "rhythm" | "gap" | "hold";
  label: string;
  detail: string;
  count: number;
  startBeat: number;
  endBeat: number;
  startMs: number;
  endMs: number;
  hasEach: boolean;
  breakCount: number;
  hasSlide: boolean;
  noteCount: number;
}

export interface ChartAnalysis {
  title: string;
  artist: string;
  designer: string;
  bpm: number;
  measures: number;
  totalDurationMs: number;
  totalCombo: number;
  counts: {
    tap: number;
    hold: number;
    slide: number;
    touch: number;
    touchHold: number;
    simultaneous: number;
    exTotal: number;
    breakTotal: number;
    breakUnprotected: number;
  };
  bpmChanges: BpmChangeInfo[];
  subdivisions: SubdivisionStats[];
  measureDensities: MeasureDensity[];
  peakSections: PeakSection[];
  rhythmRuns: RhythmRun[];
  patterns: string[];
  rawInote: string;
}

export interface LiveProgressCounters {
  comboHit: number;
  breakHit: number;
  unprotectedBreakHit: number;
}

export function isComboNote(note: Note): boolean {
  return !isHoldEndNote(note) && note.type !== "touch-hold-end";
}

export function noteBreakStats(note: Note): { total: number; unprotected: number } {
  if (note.type === "break") {
    return { total: 1, unprotected: note.isEx ? 0 : 1 };
  }
  if (isHoldStartNote(note) && note.isBreakHold) {
    return { total: 1, unprotected: note.isEx ? 0 : 1 };
  }
  if (isSlideNote(note)) {
    let total = 0;
    let unprotected = 0;
    if (note.isStartBreak) {
      total += 1;
      if (!note.isEx) unprotected += 1;
    }
    if (note.allSlideBreaks && note.allSlideBreaks.length > 0) {
      for (const b of note.allSlideBreaks) {
        if (b) {
          total += 1;
          unprotected += 1;
        }
      }
    }
    return { total, unprotected };
  }
  return { total: 0, unprotected: 0 };
}

export function classifyBeatDelta(deltaBeats: number): string {
  if (deltaBeats >= 0.88) return "4分及以下";
  if (deltaBeats >= 0.44 && deltaBeats <= 0.56) return "8分";
  if (deltaBeats >= 0.29 && deltaBeats <= 0.37) return "12分(三连音)";
  if (deltaBeats >= 0.21 && deltaBeats <= 0.28) return "16分";
  if (deltaBeats >= 0.14 && deltaBeats <= 0.19) return "24分";
  if (deltaBeats < 0.14) return "32分+";
  return "切分/复合";
}

interface RhythmClass {
  label: string;
  detail: string;
}

/**
 * 把相邻击打间隔归类为可命名的节奏型。
 * 只接受标准细分；超过约一个四分音符的间隔返回 null，由调用方当作空隙处理。
 */
function classifyRhythmDelta(deltaBeats: number): RhythmClass | null {
  if (deltaBeats <= 0.001) return null;
  if (deltaBeats >= 0.02 && deltaBeats <= 0.135) {
    return { label: "32分+", detail: "每拍8下以上" };
  }
  if (deltaBeats >= 0.14 && deltaBeats <= 0.19) return { label: "24分", detail: "每拍6下" };
  if (deltaBeats >= 0.21 && deltaBeats <= 0.28) return { label: "16分", detail: "每拍4下" };
  if (deltaBeats >= 0.29 && deltaBeats <= 0.37) return { label: "12分", detail: "每拍3下" };
  if (deltaBeats >= 0.44 && deltaBeats <= 0.56) return { label: "8分", detail: "每拍2下" };
  if (deltaBeats >= 0.88 && deltaBeats <= 1.12) return { label: "4分", detail: "每拍1下" };
  if (deltaBeats <= 1.12) return { label: "切分", detail: "不规则" };
  // 超过四分音符间隔：不是节奏型，是空隙 / 休止
  return null;
}

interface BeatGroup {
  timing: number;
  timingMs: number;
  measure: number;
  notes: Note[];
  /** Hold / Slide / TouchHold 延续到的最晚拍；没有长条时等于 timing。 */
  coveredUntil: number;
}

function groupBreakCount(notes: Note[]): number {
  let total = 0;
  for (const n of notes) total += noteBreakStats(n).total;
  return total;
}

/** Hold / Slide / TouchHold 延续到的最晚拍，用来区分“空隙”与“长条”。 */
function groupCoveredUntilBeat(group: BeatGroup, timeline: TimingTimeline): number {
  let until = group.timing;
  for (const n of group.notes) {
    if (isHoldStartNote(n) || isTouchHoldStartNote(n)) {
      until = Math.max(until, n.timing + n.duration);
    } else if (isSlideNote(n)) {
      const delays = n.allDelayMs && n.allDelayMs.length > 0 ? n.allDelayMs : [n.delayMs ?? 0];
      const durations =
        n.allDurationMs && n.allDurationMs.length > 0 ? n.allDurationMs : [n.durationMs];
      const pathCount = Math.max(delays.length, durations.length);
      for (let i = 0; i < pathCount; i++) {
        const endMs =
          n.timingMs + (delays[i] ?? n.delayMs ?? 0) + (durations[i] ?? n.durationMs);
        until = Math.max(until, timeline.beatFromMs(endMs));
      }
    }
  }
  return until;
}

function formatBeatLength(beats: number): string {
  return `${Number(beats.toFixed(2))}拍`;
}

/** 慢速但重复出现的间隔仍然是一个节奏型（如每 2 拍一下）。 */
function slowRhythmClass(beats: number): RhythmClass {
  const rounded = Number(beats.toFixed(2));
  if (Math.abs(rounded - 1.5) < 0.06) return { label: "附点4分", detail: "每1.5拍1下" };
  if (Math.abs(rounded - 2) < 0.06) return { label: "2分", detail: "每2拍1下" };
  if (Math.abs(rounded - 3) < 0.06) return { label: "附点2分", detail: "每3拍1下" };
  if (Math.abs(rounded - 4) < 0.06) return { label: "全音符", detail: "每4拍1下" };
  return { label: "慢速", detail: `每${formatBeatLength(rounded)}1下` };
}

interface RhythmInterval {
  /** 前一个击打组在 beatGroups 中的下标 */
  from: number;
  /** 后一个击打组在 beatGroups 中的下标 */
  to: number;
  delta: number;
  key: string;
  cls: RhythmClass | null;
  length: number;
  /** 该区间是否被 Hold/Slide/TouchHold 覆盖 */
  covered: boolean;
}

/**
 * 把相邻击打间隔压成连续节奏型。count 按击打点计：
 * 4 个连续 16 分点 → 16分 ×4（3 个 16 分间隔）。
 *
 * 规则：
 * - 标准细分（4/8/12/16/24/32分）按相同间隔连续合并；
 * - 单个标准间隔本身也是节奏型：两个 Tap 相隔半拍 → 8分 ×2；
 * - 唯一的例外是“连接段”：某个孤立的标准间隔比它前后两个持续节奏型都慢，
 *   说明它只是两个节奏型之间的过渡，记为“间隔”；
 * - 超过一个四分音符的间隔，如果连续重复出现，仍然算慢速节奏型
 *   （例如连续 2 拍一下 → 2分），不会被 Hold 或空隙切断；
 * - 只有“孤立”的长间隔才单独处理：被 Hold/Slide/TouchHold 覆盖记为长条，
 *   否则记为空隙。间隔、空隙和长条都不并入相邻节奏型。
 */
export function buildRhythmRuns(beatGroups: BeatGroup[]): RhythmRun[] {
  if (beatGroups.length < 2) return [];

  const intervals: RhythmInterval[] = [];
  for (let i = 0; i < beatGroups.length - 1; i++) {
    const prev = beatGroups[i];
    const curr = beatGroups[i + 1];
    const delta = curr.timing - prev.timing;
    if (delta <= 0.001) continue;

    const cls = classifyRhythmDelta(delta);
    const length = Number(delta.toFixed(2));
    const covered = prev.coveredUntil >= curr.timing - 0.01;
    const key = cls ? `class:${cls.label}` : `slow:${length}`;
    intervals.push({ from: i, to: i + 1, delta, key, cls, length, covered });
  }

  // 先把 key 相同的连续间隔归成一组，再根据前后组判断单间隔是不是连接段。
  interface IntervalGroup {
    start: number;
    end: number;
    delta: number;
    key: string;
    cls: RhythmClass | null;
    length: number;
  }

  const groups: IntervalGroup[] = [];
  let groupStart = 0;
  for (let i = 0; i < intervals.length; i++) {
    if (i === intervals.length - 1 || intervals[i + 1].key !== intervals[groupStart].key) {
      const first = intervals[groupStart];
      groups.push({
        start: groupStart,
        end: i,
        delta: first.delta,
        key: first.key,
        cls: first.cls,
        length: first.length,
      });
      groupStart = i + 1;
    }
  }

  /** 至少两个连续间隔（3 个击打点）才算“持续节奏型”。 */
  const isSustained = (g: IntervalGroup | undefined) => !!g && g.end > g.start;

  const runs: RhythmRun[] = [];
  for (let gi = 0; gi < groups.length; gi++) {
    const group = groups[gi];
    const first = intervals[group.start];
    const last = intervals[group.end];
    const from = first.from;
    const to = last.to;
    const start = beatGroups[from];
    const end = beatGroups[to];
    const hitGroups = beatGroups.slice(from, to + 1);
    const base = {
      count: to - from + 1,
      startBeat: start.timing,
      startMs: start.timingMs,
      endBeat: end.timing,
      endMs: end.timingMs,
      hasEach: hitGroups.some((g) => g.notes.length >= 2),
      breakCount: hitGroups.reduce((sum, g) => sum + groupBreakCount(g.notes), 0),
      hasSlide: hitGroups.some((g) => g.notes.some(isSlideNote)),
      noteCount: hitGroups.reduce((sum, g) => sum + g.notes.length, 0),
    };

    if (group.key.startsWith("class:")) {
      const cls = group.cls!;
      if (isSustained(group)) {
        runs.push({ kind: "rhythm", label: cls.label, detail: cls.detail, ...base });
        continue;
      }

      // 孤立的标准间隔：只有当它比前后两个持续节奏型都慢时，才只是连接段。
      // 例如 8分群 → 1拍 → 16分群 的中间那一拍记“间隔”；
      // 而两个 Tap 相隔半拍（前后都是单个间隔）仍然记 8分 ×2。
      const prev = groups[gi - 1];
      const next = groups[gi + 1];
      const isConnector =
        isSustained(prev) &&
        isSustained(next) &&
        group.delta > prev!.delta + 0.02 &&
        group.delta > next!.delta + 0.02;
      if (isConnector) {
        runs.push({
          kind: "gap",
          label: "间隔",
          detail: formatBeatLength(group.length),
          ...base,
          count: 0,
        });
      } else {
        runs.push({ kind: "rhythm", label: cls.label, detail: cls.detail, ...base });
      }
    } else if (isSustained(group)) {
      const cls = slowRhythmClass(group.length);
      runs.push({ kind: "rhythm", label: cls.label, detail: cls.detail, ...base });
    } else if (first.covered) {
      // 孤立的长间隔且被长条覆盖
      runs.push({
        kind: "hold",
        label: "长条",
        detail: formatBeatLength(group.length),
        ...base,
        count: 0,
      });
    } else {
      // 孤立的长间隔
      runs.push({
        kind: "gap",
        label: "空隙",
        detail: formatBeatLength(group.length),
        ...base,
        count: 0,
      });
    }
  }

  return runs;
}

export function extractRawInote(simaiText: string, difficulty: number): string {
  const key = `&inote_${difficulty}=`;
  const idx = simaiText.indexOf(key);
  if (idx < 0) return "";
  const after = simaiText.slice(idx + key.length);
  const nextField = after.search(/\n&[a-zA-Z0-9_]+=/);
  return (nextField >= 0 ? after.slice(0, nextField) : after).trim();
}

export function analyzeChart(
  chart: Chart,
  timeline: TimingTimeline,
  simaiText: string,
  difficulty: number
): ChartAnalysis {
  let totalCombo = 0;
  let tap = 0;
  let hold = 0;
  let slide = 0;
  let touch = 0;
  let touchHold = 0;
  let exTotal = 0;
  let breakTotal = 0;
  let breakUnprotected = 0;

  const comboNotes: Note[] = [];
  for (const note of chart.notes) {
    if (!isComboNote(note)) continue;
    comboNotes.push(note);
    totalCombo++;

    if (isTapNote(note)) {
      tap++;
      if (note.isEx) exTotal++;
    } else if (isHoldStartNote(note)) {
      hold++;
      if (note.isEx) exTotal++;
    } else if (isSlideNote(note)) {
      slide++;
      if (note.isEx) exTotal++;
    } else if (isTouchNote(note)) {
      touch++;
    } else if (isTouchHoldStartNote(note)) {
      touchHold++;
    }

    const brk = noteBreakStats(note);
    breakTotal += brk.total;
    breakUnprotected += brk.unprotected;
  }

  comboNotes.sort((a, b) => a.timingMs - b.timingMs);

  // Group by simultaneous timing (within 1.5ms)
  const beatGroups: BeatGroup[] = [];
  for (const n of comboNotes) {
    const last = beatGroups[beatGroups.length - 1];
    if (last && Math.abs(n.timingMs - last.timingMs) <= 1.5) {
      last.notes.push(n);
    } else {
      beatGroups.push({
        timing: n.timing,
        timingMs: n.timingMs,
        measure: n.measure,
        notes: [n],
        coveredUntil: n.timing,
      });
    }
  }

  for (const g of beatGroups) {
    g.coveredUntil = groupCoveredUntilBeat(g, timeline);
  }

  let simultaneous = 0;
  for (const g of beatGroups) {
    if (g.notes.length >= 2) simultaneous++;
  }

  const rhythmRuns = buildRhythmRuns(beatGroups);

  // Inter-group beat delta classification
  const subdivCounts = new Map<string, number>();
  const measureSubdivs = new Map<number, Map<string, number>>();
  let totalIntervals = 0;
  for (let i = 1; i < beatGroups.length; i++) {
    const deltaBeats = beatGroups[i].timing - beatGroups[i - 1].timing;
    if (deltaBeats <= 0.001 || deltaBeats > 4.0) continue;
    const label = classifyBeatDelta(deltaBeats);
    subdivCounts.set(label, (subdivCounts.get(label) ?? 0) + 1);
    totalIntervals++;

    const m = beatGroups[i].measure;
    let mMap = measureSubdivs.get(m);
    if (!mMap) {
      mMap = new Map();
      measureSubdivs.set(m, mMap);
    }
    mMap.set(label, (mMap.get(label) ?? 0) + 1);
  }

  const order = ["4分及以下", "8分", "12分(三连音)", "16分", "24分", "32分+", "切分/复合"];
  const subdivisions: SubdivisionStats[] = order
    .map((label) => {
      const count = subdivCounts.get(label) ?? 0;
      return {
        label,
        count,
        ratio: totalIntervals > 0 ? count / totalIntervals : 0,
      };
    })
    .filter((s) => s.count > 0);

  // Per-measure density (measures 1 .. maxRealMeasure)
  const maxMeasure = Math.max(1, chart.measures - 1);
  const notesByMeasure = new Map<number, Note[]>();
  for (const n of comboNotes) {
    const m = Math.max(1, n.measure);
    let arr = notesByMeasure.get(m);
    if (!arr) {
      arr = [];
      notesByMeasure.set(m, arr);
    }
    arr.push(n);
  }

  const measureDensities: MeasureDensity[] = [];
  for (let m = 1; m <= maxMeasure; m++) {
    const startBeat = m * 4;
    const endBeat = (m + 1) * 4;
    const startMs = timeline.msFromBeat(startBeat);
    const endMs = timeline.msFromBeat(endBeat);
    const durSec = Math.max(0.05, (endMs - startMs) / 1000);
    const list = notesByMeasure.get(m) ?? [];
    let brkCount = 0;
    let unprotCount = 0;
    for (const n of list) {
      const b = noteBreakStats(n);
      brkCount += b.total;
      unprotCount += b.unprotected;
    }
    let dom = "—";
    const mMap = measureSubdivs.get(m);
    if (mMap && mMap.size > 0) {
      dom = [...mMap.entries()].sort((a, b) => b[1] - a[1])[0][0];
    }
    measureDensities.push({
      measure: m,
      startBeat,
      endBeat,
      startMs,
      endMs,
      count: list.length,
      nps: Number((list.length / durSec).toFixed(1)),
      breakCount: brkCount,
      unprotectedBreakCount: unprotCount,
      dominantSubdiv: dom,
    });
  }

  // Top 3 non-overlapping 4-measure peak windows
  const windowSize = Math.min(4, measureDensities.length);
  const windows: PeakSection[] = [];
  if (windowSize > 0) {
    for (let i = 0; i <= measureDensities.length - windowSize; i++) {
      const slice = measureDensities.slice(i, i + windowSize);
      const noteCount = slice.reduce((sum, d) => sum + d.count, 0);
      if (noteCount === 0) continue;
      const totalSec = Math.max(0.1, (slice[slice.length - 1].endMs - slice[0].startMs) / 1000);
      const peakNps = Math.max(...slice.map((d) => d.nps));
      const breakCount = slice.reduce((sum, d) => sum + d.breakCount, 0);
      windows.push({
        startMeasure: slice[0].measure,
        endMeasure: slice[slice.length - 1].measure,
        startBeat: slice[0].startBeat,
        endBeat: slice[slice.length - 1].endBeat,
        peakNps: Number(peakNps.toFixed(1)),
        avgNps: Number((noteCount / totalSec).toFixed(1)),
        noteCount,
        breakCount,
      });
    }
  }
  windows.sort((a, b) => b.avgNps - a.avgNps || b.peakNps - a.peakNps);
  const peakSections: PeakSection[] = [];
  for (const w of windows) {
    const overlaps = peakSections.some(
      (p) => !(w.endMeasure < p.startMeasure || w.startMeasure > p.endMeasure)
    );
    if (!overlaps) {
      peakSections.push(w);
      if (peakSections.length >= 3) break;
    }
  }

  // BPM changes (deduped)
  const bpmChanges: BpmChangeInfo[] = [];
  let lastBpm = chart.bpm;
  for (const ev of chart.bpmEvents) {
    if (ev.timing <= 0 && Math.abs(ev.bpm - chart.bpm) < 0.01) continue;
    if (Math.abs(ev.bpm - lastBpm) >= 0.05) {
      bpmChanges.push({
        measure: Math.max(1, Math.floor(ev.timing / 4)),
        beat: Number(ev.timing.toFixed(2)),
        bpm: Number(ev.bpm.toFixed(1)),
      });
      lastBpm = ev.bpm;
    }
  }

  // Pattern tags
  const patterns: string[] = [];
  const maxNps = Math.max(0, ...measureDensities.map((d) => d.nps));
  if (maxNps >= 10) patterns.push(`峰值 ${maxNps.toFixed(1)} NPS`);
  const ratio16 = (subdivCounts.get("16分") ?? 0) / Math.max(1, totalIntervals);
  const ratio12 = (subdivCounts.get("12分(三连音)") ?? 0) / Math.max(1, totalIntervals);
  const ratio24 =
    ((subdivCounts.get("24分") ?? 0) + (subdivCounts.get("32分+") ?? 0)) /
    Math.max(1, totalIntervals);
  if (ratio16 >= 0.22) patterns.push("16分交互较多");
  if (ratio12 >= 0.08) patterns.push("含三连音/12分");
  if (ratio24 >= 0.04) patterns.push("含24分以上高速段");
  if (slide >= Math.max(20, totalCombo * 0.14)) patterns.push("星星/Slide 密集");
  if (touch + touchHold >= Math.max(20, totalCombo * 0.12)) patterns.push("Touch 较多");
  if (breakUnprotected >= Math.max(6, breakTotal * 0.45)) patterns.push("无保护 Break 占比高");
  if (bpmChanges.length > 0) patterns.push(`含 ${bpmChanges.length} 处变速`);
  if (simultaneous >= Math.max(30, beatGroups.length * 0.25)) patterns.push("多押密集");

  const totalDurationMs = Math.max(
    timeline.msFromBeat(chart.measures * 4),
    comboNotes.length > 0 ? comboNotes[comboNotes.length - 1].timingMs + 1500 : 1000
  );

  return {
    title: chart.title,
    artist: chart.artist,
    designer: chart.designer,
    bpm: chart.bpm,
    measures: maxMeasure,
    totalDurationMs,
    totalCombo,
    counts: {
      tap,
      hold,
      slide,
      touch,
      touchHold,
      simultaneous,
      exTotal,
      breakTotal,
      breakUnprotected,
    },
    bpmChanges,
    subdivisions,
    measureDensities,
    peakSections,
    rhythmRuns,
    patterns,
    rawInote: extractRawInote(simaiText, difficulty),
  };
}

interface ProgressIndex {
  times: Float64Array;
  combo: Int32Array;
  brk: Int32Array;
  unprot: Int32Array;
}

/** 谱面不变时，参与连击统计的音符前缀和只需计算一次。 */
const progressIndexCache = new WeakMap<Chart, ProgressIndex>();

function getProgressIndex(chart: Chart): ProgressIndex {
  let index = progressIndexCache.get(chart);
  if (index) return index;

  const notes = chart.notes
    .filter(isComboNote)
    .slice()
    .sort((a, b) => a.timingMs - b.timingMs);
  const times = new Float64Array(notes.length);
  const combo = new Int32Array(notes.length);
  const brk = new Int32Array(notes.length);
  const unprot = new Int32Array(notes.length);
  let comboCount = 0;
  let breakCount = 0;
  let unprotCount = 0;
  for (let i = 0; i < notes.length; i++) {
    const n = notes[i];
    const b = noteBreakStats(n);
    comboCount++;
    breakCount += b.total;
    unprotCount += b.unprotected;
    times[i] = n.timingMs;
    combo[i] = comboCount;
    brk[i] = breakCount;
    unprot[i] = unprotCount;
  }

  index = { times, combo, brk, unprot };
  progressIndexCache.set(chart, index);
  return index;
}

export function countProgressAtMs(chart: Chart, currentMs: number): LiveProgressCounters {
  const index = getProgressIndex(chart);
  let lo = 0;
  let hi = index.times.length;
  while (lo < hi) {
    const mid = (lo + hi) >> 1;
    if (index.times[mid] <= currentMs) lo = mid + 1;
    else hi = mid;
  }
  if (lo === 0) {
    return { comboHit: 0, breakHit: 0, unprotectedBreakHit: 0 };
  }
  const i = lo - 1;
  return {
    comboHit: index.combo[i],
    breakHit: index.brk[i],
    unprotectedBreakHit: index.unprot[i],
  };
}
