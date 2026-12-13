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

/** 连续相同节奏型的一段。count 为击打点数量（16分 ×4 表示 4 个点、3 个间隔）。 */
export interface RhythmRun {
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

/** 第一版朴素节奏分类：只按相邻击打间隔归类，不做附点/反拍/休止识别。 */
function classifyRhythmDelta(deltaBeats: number): RhythmClass | null {
  if (deltaBeats <= 0.001) return null;
  if (deltaBeats >= 0.88) return { label: "4分及以下", detail: "≥1拍" };
  if (deltaBeats >= 0.44 && deltaBeats <= 0.56) return { label: "8分", detail: "每拍2下" };
  if (deltaBeats >= 0.29 && deltaBeats <= 0.37) return { label: "12分", detail: "每拍3下" };
  if (deltaBeats >= 0.21 && deltaBeats <= 0.28) return { label: "16分", detail: "每拍4下" };
  if (deltaBeats >= 0.14 && deltaBeats <= 0.19) return { label: "24分", detail: "每拍6下" };
  if (deltaBeats >= 0.02 && deltaBeats <= 0.135) {
    return { label: "32分+", detail: "每拍8下以上" };
  }
  return { label: "切分", detail: "不规则" };
}

interface BeatGroup {
  timing: number;
  timingMs: number;
  measure: number;
  notes: Note[];
}

function groupBreakCount(notes: Note[]): number {
  let total = 0;
  for (const n of notes) total += noteBreakStats(n).total;
  return total;
}

/**
 * 把相邻击打间隔压成连续节奏型。count 按击打点计：
 * 4 个连续 16 分点 → 16分 ×4（3 个 16 分间隔）。
 */
export function buildRhythmRuns(beatGroups: BeatGroup[]): RhythmRun[] {
  if (beatGroups.length < 2) return [];

  const runs: RhythmRun[] = [];
  let current: RhythmRun | null = null;

  for (let i = 1; i < beatGroups.length; i++) {
    const prev = beatGroups[i - 1];
    const curr = beatGroups[i];
    const delta = curr.timing - prev.timing;
    if (delta <= 0.001) continue;
    const cls = classifyRhythmDelta(delta);
    if (!cls) continue;

    if (current && current.label === cls.label) {
      current.count += 1;
      current.endBeat = curr.timing;
      current.endMs = curr.timingMs;
      current.hasEach = current.hasEach || curr.notes.length >= 2;
      current.breakCount += groupBreakCount(curr.notes);
      current.hasSlide = current.hasSlide || curr.notes.some(isSlideNote);
      current.noteCount += curr.notes.length;
    } else {
      if (current) runs.push(current);
      current = {
        label: cls.label,
        detail: cls.detail,
        count: 2,
        startBeat: prev.timing,
        startMs: prev.timingMs,
        endBeat: curr.timing,
        endMs: curr.timingMs,
        hasEach: prev.notes.length >= 2 || curr.notes.length >= 2,
        breakCount: groupBreakCount(prev.notes) + groupBreakCount(curr.notes),
        hasSlide: prev.notes.some(isSlideNote) || curr.notes.some(isSlideNote),
        noteCount: prev.notes.length + curr.notes.length,
      };
    }
  }
  if (current) runs.push(current);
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
      });
    }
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

export function countProgressAtMs(chart: Chart, currentMs: number): LiveProgressCounters {
  let comboHit = 0;
  let breakHit = 0;
  let unprotectedBreakHit = 0;
  for (const n of chart.notes) {
    if (!isComboNote(n)) continue;
    if (n.timingMs <= currentMs) {
      comboHit++;
      const b = noteBreakStats(n);
      breakHit += b.total;
      unprotectedBreakHit += b.unprotected;
    }
  }
  return { comboHit, breakHit, unprotectedBreakHit };
}
