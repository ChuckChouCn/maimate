import {
  type Chart,
  type Note,
  TimingTimeline,
  isSlideNote,
} from "@lxns-network/maimai-chart-engine";
import {
  isComboNote,
  noteBreakStats,
  type RhythmGap,
  type RhythmRun,
  type RhythmSingle,
} from "./analysis";

export interface StripGroup {
  timing: number;
  timingMs: number;
  notes: Note[];
  hasEach: boolean;
  hasBreak: boolean;
  hasUnprotectedBreak: boolean;
  hasEx: boolean;
  hasSlide: boolean;
  /** 星星真正开始滑动的时刻（拍）；非滑条与 timing 相同 */
  slideStartBeat: number;
  /** 星星滑行结束时刻（拍） */
  slideEndBeat: number;
  equiv16thBpm: number;
}

/** 把秒数格式化为 m:ss（负数按 0 处理）。 */
export function formatClock(seconds: number): string {
  const total = Math.max(0, Math.floor(seconds));
  const m = Math.floor(total / 60);
  const s = total % 60;
  return `${m}:${s.toString().padStart(2, "0")}`;
}


export class TaikoRhythmStrip {
  private canvas: HTMLCanvasElement;
  private ctx: CanvasRenderingContext2D;
  private groups: StripGroup[] = [];
  /** 只保留有可见滑条带的组，用于每帧只遍历可见滑条。 */
  private slideGroups: StripGroup[] = [];
  /** 最长滑条带的拍跨度，用于快速排除视口左边的滑条。 */
  private slideMaxSpanBeats = 0;
  private chart: Chart | null = null;
  private timeline: TimingTimeline | null = null;
  /** 下方节奏轨的节奏型，与上方谱面共用同一条时间轴和缩放。 */
  private rhythmRuns: RhythmRun[] = [];
  /** 每个节奏标签所在行（0/1），按缩放后的宽度预先排好，避免滚动时跳行。 */
  private rhythmRows: number[] = [];
  /** 未进入节奏型的单个击打点（孤立 Tap/单点）。 */
  private rhythmSingles: RhythmSingle[] = [];
  private rhythmSingleRows: number[] = [];
  /** 未归入节奏型的单个击打间隔，用于显示两串之间的 8分/空拍 等。 */
  private rhythmGaps: RhythmGap[] = [];
  /** 间隔标签所在行（0/1），-1 表示当前缩放宽度放不下文字。 */
  private rhythmGapRows: number[] = [];
  private zoom = 1.0;
  private loopStartBeat: number | null = null;
  private loopEndBeat: number | null = null;
  private audioPeaks: Float32Array | null = null;
  private audioBucketsPerSec = 100;
  private secFromBeatFn: ((beat: number) => number) | null = null;
  private timeSecFromBeatFn: ((beat: number) => number) | null = null;

  private isDragging = false;
  private dragStartX = 0;
  private dragStartY = 0;
  private dragStartBeat = 0;
  private dragMoved = false;
  private currentBeatSnapshot = 0;
  private onScrubStart?: () => void;
  private onScrubMove?: (beat: number) => void;
  private onScrubEnd?: (beat: number) => void;

  private readonly leftWidth = 74;
  private readonly hitOffset = 38;
  private readonly basePxPerBeat = 56;
  private readonly rhythmLaneHeight = 52;

  constructor(
    canvas: HTMLCanvasElement,
    callbacks: {
      onScrubStart?: () => void;
      onScrubMove?: (beat: number) => void;
      onScrubEnd?: (beat: number) => void;
    }
  ) {
    this.canvas = canvas;
    const ctx = canvas.getContext("2d");
    if (!ctx) throw new Error("2D context unavailable");
    this.ctx = ctx;
    this.onScrubStart = callbacks.onScrubStart;
    this.onScrubMove = callbacks.onScrubMove;
    this.onScrubEnd = callbacks.onScrubEnd;
    this.bindPointer();
    this.resize();
  }

  setZoom(zoom: number) {
    this.zoom = Math.max(0.6, Math.min(2.5, zoom));
    this.layoutRhythmRows();
  }

  getZoom(): number {
    return this.zoom;
  }

  setLoopRange(startBeat: number | null, endBeat: number | null) {
    this.loopStartBeat = startBeat;
    this.loopEndBeat = endBeat;
  }

  setRhythmRuns(runs: RhythmRun[]) {
    this.rhythmRuns = runs;
    this.layoutRhythmRows();
  }

  setRhythmSingles(singles: RhythmSingle[]) {
    this.rhythmSingles = singles;
    this.layoutRhythmRows();
  }

  setRhythmGaps(gaps: RhythmGap[]) {
    this.rhythmGaps = gaps;
    this.layoutRhythmRows();
  }

  /** 预排下轨标签行（节奏型 + 单点 + 间隔）：被挡住时自动换到另一行。 */
  private layoutRhythmRows() {
    const runs = this.rhythmRuns;
    const singles = this.rhythmSingles;
    const gaps = this.rhythmGaps;
    const runRows = new Array<number>(runs.length).fill(0);
    const singleRows = new Array<number>(singles.length).fill(0);
    const gapRows = new Array<number>(gaps.length).fill(-1);
    const pxPerBeat = this.basePxPerBeat * this.zoom;
    const ctx = this.ctx;
    ctx.save();
    const rowRight = [-Infinity, -Infinity];
    const rowBoxes: Array<Array<{ left: number; right: number }>> = [[], []];
    let ri = 0;
    let si = 0;
    while (ri < runs.length || si < singles.length) {
      const takeRun =
        si >= singles.length ||
        (ri < runs.length && runs[ri].startBeat <= singles[si].beat);
      let left: number;
      let right: number;
      let row = 0;
      if (takeRun) {
        const run = runs[ri];
        ctx.font = "800 10px system-ui, sans-serif";
        const textWidth = ctx.measureText(`${run.label}×${run.count}`).width;
        const span = Math.max(0, run.endBeat - run.startBeat) * pxPerBeat;
        const boxW = Math.max(span, textWidth + 10);
        const center = ((run.startBeat + run.endBeat) / 2) * pxPerBeat;
        left = center - boxW / 2;
        right = center + boxW / 2;
        row = this.pickLaneRow(left, rowRight);
        runRows[ri] = row;
        ri++;
      } else {
        const single = singles[si];
        ctx.font = "700 10px system-ui, sans-serif";
        const textWidth = ctx.measureText("单点").width;
        const boxW = textWidth + 10;
        const center = single.beat * pxPerBeat;
        left = center - boxW / 2;
        right = center + boxW / 2;
        row = this.pickLaneRow(left, rowRight);
        singleRows[si] = row;
        si++;
      }
      if (right > rowRight[row]) rowRight[row] = right;
      rowBoxes[row].push({ left, right });
    }

    // 间隔文字也参与两行排布：默认放第一行，被节奏型/单点或别的间隔挡住时去第二行。
    ctx.font = "700 9px system-ui, sans-serif";
    for (let gi = 0; gi < gaps.length; gi++) {
      const gap = gaps[gi];
      const textWidth = ctx.measureText(gap.label).width;
      const spanPx = Math.max(0, gap.endBeat - gap.startBeat) * pxPerBeat;
      if (spanPx < textWidth + 8) {
        gapRows[gi] = -1;
        continue;
      }
      const boxW = textWidth + 8;
      const center = ((gap.startBeat + gap.endBeat) / 2) * pxPerBeat;
      const left = center - boxW / 2;
      const right = center + boxW / 2;
      const overlap0 = this.rowOverlap(rowBoxes[0], left, right);
      const overlap1 = this.rowOverlap(rowBoxes[1], left, right);
      let row: number;
      if (overlap0 <= 0) row = 0;
      else if (overlap1 <= 0) row = 1;
      else row = overlap0 <= overlap1 ? 0 : 1;
      gapRows[gi] = row;
      rowBoxes[row].push({ left, right });
    }
    ctx.restore();
    this.rhythmRows = runRows;
    this.rhythmSingleRows = singleRows;
    this.rhythmGapRows = gapRows;
  }

  private rowOverlap(
    boxes: Array<{ left: number; right: number }>,
    left: number,
    right: number
  ): number {
    let amount = 0;
    for (const box of boxes) {
      if (box.right <= left + 1 || box.left >= right - 1) continue;
      amount += Math.min(box.right, right) - Math.max(box.left, left);
    }
    return amount;
  }

  private pickLaneRow(left: number, rowRight: number[]): number {
    if (left >= rowRight[0] - 1) return 0;
    if (left >= rowRight[1] - 1) return 1;
    return rowRight[0] <= rowRight[1] ? 0 : 1;
  }

  setAudioEnvelope(
    peaks: Float32Array | null,
    bucketsPerSec: number,
    secFromBeat: ((beat: number) => number) | null
  ) {
    this.audioPeaks = peaks;
    this.audioBucketsPerSec = bucketsPerSec;
    this.secFromBeatFn = secFromBeat;
  }

  /** 时间轴使用的时间映射（与音频播放时间对齐，第 1 小节 = 歌曲 0:00）。 */
  setTimeMapper(secFromBeat: ((beat: number) => number) | null) {
    this.timeSecFromBeatFn = secFromBeat;
  }

  stepNoteGroupBeat(currentBeats: number, delta: number): number | null {
    if (this.groups.length === 0) return null;
    if (delta > 0) {
      for (let i = 0; i < this.groups.length; i++) {
        if (this.groups[i].timing > currentBeats + 0.04) {
          return this.groups[i].timing;
        }
      }
      return this.groups[this.groups.length - 1].timing;
    }
    for (let i = this.groups.length - 1; i >= 0; i--) {
      if (this.groups[i].timing < currentBeats - 0.04) {
        return this.groups[i].timing;
      }
    }
    return this.groups[0].timing;
  }

  setChart(chart: Chart | null, timeline: TimingTimeline | null) {
    this.chart = chart;
    this.timeline = timeline;
    this.rhythmRuns = [];
    this.rhythmRows = [];
    this.rhythmSingles = [];
    this.rhythmSingleRows = [];
    this.rhythmGaps = [];
    this.rhythmGapRows = [];
    this.groups = [];
    this.slideGroups = [];
    this.slideMaxSpanBeats = 0;
    if (!chart || !timeline) return;

    const comboNotes = chart.notes
      .filter(isComboNote)
      .slice()
      .sort((a, b) => a.timingMs - b.timingMs);

    const rawGroups: StripGroup[] = [];
    for (const n of comboNotes) {
      const brk = noteBreakStats(n);
      const isEx = ("isEx" in n && Boolean(n.isEx)) || false;

      let slideStartBeat = n.timing;
      let slideEndBeat = n.timing;
      if (isSlideNote(n)) {
        const delays =
          n.allDelayMs && n.allDelayMs.length > 0 ? n.allDelayMs : [n.delayMs ?? 0];
        const durations =
          n.allDurationMs && n.allDurationMs.length > 0 ? n.allDurationMs : [n.durationMs];
        const pathCount = Math.max(delays.length, durations.length);
        let minDelayMs = Infinity;
        let maxEndMs = -Infinity;
        for (let i = 0; i < pathCount; i++) {
          const delayMs = delays[i] ?? n.delayMs ?? 0;
          const durationMs = durations[i] ?? n.durationMs ?? 0;
          minDelayMs = Math.min(minDelayMs, delayMs);
          maxEndMs = Math.max(maxEndMs, n.timingMs + delayMs + durationMs);
        }
        if (!Number.isFinite(minDelayMs)) minDelayMs = n.delayMs ?? 0;
        if (!Number.isFinite(maxEndMs)) {
          maxEndMs = n.timingMs + (n.delayMs ?? 0) + (n.durationMs ?? 0);
        }
        slideStartBeat = timeline.beatFromMs(n.timingMs + minDelayMs);
        slideEndBeat = timeline.beatFromMs(Math.max(n.timingMs, maxEndMs));
        slideStartBeat = Math.max(n.timing, slideStartBeat);
        slideEndBeat = Math.max(slideStartBeat, slideEndBeat);
      }

      const last = rawGroups[rawGroups.length - 1];
      if (last && Math.abs(n.timingMs - last.timingMs) <= 1.5) {
        last.notes.push(n);
        last.hasEach = true;
        last.hasBreak = last.hasBreak || brk.total > 0;
        last.hasUnprotectedBreak = last.hasUnprotectedBreak || brk.unprotected > 0;
        last.hasEx = last.hasEx || isEx;
        if (isSlideNote(n)) {
          if (last.hasSlide) {
            last.slideStartBeat = Math.min(last.slideStartBeat, slideStartBeat);
            last.slideEndBeat = Math.max(last.slideEndBeat, slideEndBeat);
          } else {
            last.slideStartBeat = slideStartBeat;
            last.slideEndBeat = slideEndBeat;
          }
          last.hasSlide = true;
        }
      } else {
        rawGroups.push({
          timing: n.timing,
          timingMs: n.timingMs,
          notes: [n],
          hasEach: false,
          hasBreak: brk.total > 0,
          hasUnprotectedBreak: brk.unprotected > 0,
          hasEx: isEx,
          hasSlide: isSlideNote(n),
          slideStartBeat,
          slideEndBeat,
          equiv16thBpm: n.bpm / 4,
        });
      }
    }

    // Compute 16th-equivalent tempo per group based on nearest neighbor gap
    for (let i = 0; i < rawGroups.length; i++) {
      const curr = rawGroups[i];
      const next = rawGroups[i + 1];
      const prev = rawGroups[i - 1];
      const dNext = next ? next.timing - curr.timing : Infinity;
      const dPrev = prev ? curr.timing - prev.timing : Infinity;
      const delta = Math.min(dNext, dPrev);
      const bpm = timeline.bpmAtBeat(curr.timing);
      if (Number.isFinite(delta) && delta > 0.02 && delta <= 2.0) {
        curr.equiv16thBpm = (bpm * 0.25) / delta;
      } else {
        curr.equiv16thBpm = bpm / 4;
      }
    }

    this.groups = rawGroups;
    const slides = rawGroups.filter(
      (g) => g.hasSlide && g.slideEndBeat > g.slideStartBeat + 0.02
    );
    slides.sort((a, b) => a.slideStartBeat - b.slideStartBeat);
    let maxSpan = 0;
    for (const g of slides) {
      const span = g.slideEndBeat - g.slideStartBeat;
      if (span > maxSpan) maxSpan = span;
    }
    this.slideGroups = slides;
    this.slideMaxSpanBeats = maxSpan;
    this.resize();
  }

  resize() {
    const rect = this.canvas.getBoundingClientRect();
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    const w = Math.max(1, Math.round(rect.width * dpr));
    const h = Math.max(1, Math.round(rect.height * dpr));
    if (this.canvas.width !== w || this.canvas.height !== h) {
      this.canvas.width = w;
      this.canvas.height = h;
    }
  }

  render(currentBeats: number) {
    this.currentBeatSnapshot = currentBeats;

    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    const width = this.canvas.width / dpr;
    const height = this.canvas.height / dpr;
    const ctx = this.ctx;

    ctx.save();
    ctx.scale(dpr, dpr);

    // Track background
    ctx.fillStyle = "#111622";
    ctx.fillRect(0, 0, width, height);

    const pxPerBeat = this.basePxPerBeat * this.zoom;
    const hitX = this.leftWidth + this.hitOffset;
    const upperHeight = Math.max(60, height - this.rhythmLaneHeight);
    const centerY = upperHeight * 0.52;

    // Clip upper chart region (right of left panel, above the rhythm lane)
    ctx.save();
    ctx.beginPath();
    ctx.rect(this.leftWidth, 0, width - this.leftWidth, upperHeight);
    ctx.clip();

    const minVisibleBeat = currentBeats - (hitX - this.leftWidth + 40) / pxPerBeat;
    const maxVisibleBeat = currentBeats + (width - hitX + 40) / pxPerBeat;

    // AB Loop band
    if (
      this.loopStartBeat !== null &&
      this.loopEndBeat !== null &&
      this.loopEndBeat > this.loopStartBeat
    ) {
      const lx1 = hitX + (this.loopStartBeat - currentBeats) * pxPerBeat;
      const lx2 = hitX + (this.loopEndBeat - currentBeats) * pxPerBeat;
      ctx.fillStyle = "rgba(255, 77, 147, 0.14)";
      ctx.fillRect(lx1, 0, lx2 - lx1, height);
      ctx.strokeStyle = "rgba(255, 77, 147, 0.7)";
      ctx.lineWidth = 1.5;
      ctx.beginPath();
      ctx.moveTo(lx1, 0);
      ctx.lineTo(lx1, height);
      ctx.moveTo(lx2, 0);
      ctx.lineTo(lx2, height);
      ctx.stroke();
    }

    // Subtle audio waveform backdrop so players can visually see quiet gaps vs sound peaks
    if (this.audioPeaks && this.secFromBeatFn) {
      const peaks = this.audioPeaks;
      const maxAmpH = height * 0.34;
      ctx.fillStyle = "rgba(56, 189, 248, 0.18)";
      const stepPx = 4;
      for (let x = this.leftWidth; x < width; x += stepPx) {
        const beat = currentBeats + (x - hitX) / pxPerBeat;
        if (beat < 0) continue;
        const sec = this.secFromBeatFn(beat);
        if (sec < 0) continue;
        const idx = Math.floor(sec * this.audioBucketsPerSec);
        if (idx < 0 || idx >= peaks.length) continue;
        const amp = peaks[idx];
        if (amp <= 0.02) continue;
        const barH = Math.max(2, amp * maxAmpH);
        ctx.fillRect(x, centerY - barH, 2.5, barH * 2);
      }
    }

    // Center guide rail
    ctx.strokeStyle = "rgba(255, 255, 255, 0.08)";
    ctx.lineWidth = 1;
    ctx.beginPath();
    ctx.moveTo(this.leftWidth, centerY);
    ctx.lineTo(width, centerY);
    ctx.stroke();

    // Beat & measure gridlines, plus a measure + time ruler
    const firstBeat = Math.max(0, Math.floor(minVisibleBeat));
    const lastBeat = Math.ceil(maxVisibleBeat);
    const rulerBottom = upperHeight - 14;
    ctx.textAlign = "center";
    for (let b = firstBeat; b <= lastBeat; b++) {
      const x = hitX + (b - currentBeats) * pxPerBeat;
      const isMeasure = b % 4 === 0 && b >= 4;
      ctx.strokeStyle = isMeasure ? "rgba(255, 255, 255, 0.28)" : "rgba(255, 255, 255, 0.07)";
      ctx.lineWidth = isMeasure ? 1.3 : 1;
      ctx.beginPath();
      ctx.moveTo(x, isMeasure ? 14 : 20);
      ctx.lineTo(x, rulerBottom);
      ctx.stroke();
      if (isMeasure) {
        const measureNum = Math.floor(b / 4);
        ctx.fillStyle = "rgba(255, 255, 255, 0.5)";
        ctx.font = "700 9px system-ui, sans-serif";
        ctx.fillText(String(measureNum), x, 11);
        if (this.timeSecFromBeatFn) {
          ctx.fillStyle = "rgba(148, 163, 184, 0.95)";
          ctx.font = "700 8px system-ui, sans-serif";
          ctx.fillText(formatClock(this.timeSecFromBeatFn(b)), x, upperHeight - 3);
        }
      }
    }

    // Slide lane: light-blue band from slide start to slide end
    const slideLo = this.lowerBoundSlideBeat(
      minVisibleBeat - this.slideMaxSpanBeats
    );
    for (let si = slideLo; si < this.slideGroups.length; si++) {
      const g = this.slideGroups[si];
      if (g.slideStartBeat > maxVisibleBeat) break;
      if (g.slideEndBeat < minVisibleBeat) continue;
      const x1 = hitX + (g.slideStartBeat - currentBeats) * pxPerBeat;
      const x2 = hitX + (g.slideEndBeat - currentBeats) * pxPerBeat;
      const barH = 12;
      ctx.fillStyle = "rgba(56, 189, 248, 0.20)";
      ctx.strokeStyle = "rgba(56, 189, 248, 0.75)";
      ctx.lineWidth = 1.2;
      this.roundRect(ctx, x1, centerY - barH / 2, Math.max(6, x2 - x1), barH, 6);
      ctx.fill();
      ctx.stroke();

      // Light-blue circle marking the slide start beat. Drawn larger than a hit
      // note and underneath it, so the circle stays visible even when another
      // hit lands on the same beat.
      const startX = hitX + (g.slideStartBeat - currentBeats) * pxPerBeat;
      ctx.fillStyle = "rgba(125, 211, 252, 0.55)";
      ctx.strokeStyle = "rgba(186, 230, 253, 0.95)";
      ctx.lineWidth = 2;
      ctx.beginPath();
      ctx.arc(startX, centerY, 13.5, 0, Math.PI * 2);
      ctx.fill();
      ctx.stroke();
    }

    // Judgment target circle at hitX
    ctx.strokeStyle = "rgba(255, 255, 255, 0.72)";
    ctx.lineWidth = 2;
    ctx.beginPath();
    ctx.arc(hitX, centerY, 16, 0, Math.PI * 2);
    ctx.stroke();

    ctx.strokeStyle = "rgba(255, 255, 255, 0.35)";
    ctx.lineWidth = 1.2;
    ctx.beginPath();
    ctx.moveTo(hitX, 6);
    ctx.lineTo(hitX, upperHeight - 6);
    ctx.stroke();

    // Draw notes right-to-left (so earlier notes sit on top near hitX).
    // 只遍历可见区间，避免每帧扫描整张谱面。
    const drawLo = this.lowerBoundGroupBeat(minVisibleBeat);
    const drawHi = this.lowerBoundGroupBeat(maxVisibleBeat + 1e-6);
    for (let i = drawHi - 1; i >= drawLo; i--) {
      const g = this.groups[i];
      const x = hitX + (g.timing - currentBeats) * pxPerBeat;
      this.drawGroupGlyph(ctx, x, centerY, g);
    }

    ctx.restore();

    // Lower rhythm lane: same time axis / playhead / zoom as the chart above.
    this.drawRhythmLane(ctx, width, height, currentBeats, pxPerBeat, hitX, upperHeight);

    // Left panel: BPM & 16th Equivalent
    ctx.fillStyle = "#0B0E17";
    ctx.fillRect(0, 0, this.leftWidth, height);

    // Subtle chevron divider like v.awmc.cc
    ctx.strokeStyle = "rgba(255, 255, 255, 0.22)";
    ctx.lineWidth = 2;
    ctx.beginPath();
    ctx.moveTo(this.leftWidth - 5, 4);
    ctx.lineTo(this.leftWidth + 3, centerY);
    ctx.lineTo(this.leftWidth - 5, upperHeight - 4);
    ctx.stroke();

    // Rhythm lane separator + label in the left panel
    ctx.strokeStyle = "rgba(255, 255, 255, 0.08)";
    ctx.lineWidth = 1;
    ctx.beginPath();
    ctx.moveTo(0, upperHeight + 0.5);
    ctx.lineTo(this.leftWidth, upperHeight + 0.5);
    ctx.stroke();
    ctx.fillStyle = "rgba(148, 163, 184, 0.9)";
    ctx.font = "700 9px system-ui, sans-serif";
    ctx.textAlign = "center";
    ctx.textBaseline = "alphabetic";
    ctx.fillText("节奏", (this.leftWidth - 4) / 2, upperHeight + (height - upperHeight) / 2 + 3);

    const liveBpm = this.timeline ? this.timeline.bpmAtBeat(currentBeats) : this.chart?.bpm ?? 120;
    const activeGroup = this.findNearestGroup(currentBeats);
    const equiv16 = activeGroup ? activeGroup.equiv16thBpm : liveBpm / 4;

    ctx.textAlign = "center";
    const lx = (this.leftWidth - 4) / 2;

    ctx.fillStyle = "rgba(148, 163, 184, 0.9)";
    ctx.font = "700 8.5px system-ui, sans-serif";
    ctx.fillText("BPM", lx, 14);

    ctx.fillStyle = "#F8FAFC";
    ctx.font = "900 17px system-ui, sans-serif";
    ctx.fillText(String(Math.round(liveBpm * 10) / 10), lx, 32);

    ctx.fillStyle = "rgba(148, 163, 184, 0.9)";
    ctx.font = "700 7.5px system-ui, sans-serif";
    ctx.fillText("16TH EQUIV", lx, 47);

    ctx.fillStyle = "#38BDF8";
    ctx.font = "800 13px system-ui, sans-serif";
    ctx.fillText(equiv16.toFixed(1), lx, 62);

    ctx.restore();
  }

  /** 画下方节奏轨：标签的时间位置与上方击打点严格对应。 */
  private drawRhythmLane(
    ctx: CanvasRenderingContext2D,
    width: number,
    height: number,
    currentBeats: number,
    pxPerBeat: number,
    hitX: number,
    laneTop: number
  ) {
    if (width <= this.leftWidth) return;
    const laneH = height - laneTop;
    if (laneH <= 0) return;

    ctx.save();
    ctx.beginPath();
    ctx.rect(this.leftWidth, laneTop, width - this.leftWidth, laneH);
    ctx.clip();

    ctx.fillStyle = "#0D111C";
    ctx.fillRect(this.leftWidth, laneTop, width - this.leftWidth, laneH);

    ctx.strokeStyle = "rgba(255, 255, 255, 0.08)";
    ctx.lineWidth = 1;
    ctx.beginPath();
    ctx.moveTo(this.leftWidth, laneTop + 0.5);
    ctx.lineTo(width, laneTop + 0.5);
    ctx.stroke();

    // 与上方同一个播放头位置
    ctx.strokeStyle = "rgba(255, 255, 255, 0.20)";
    ctx.beginPath();
    ctx.moveTo(hitX, laneTop);
    ctx.lineTo(hitX, height);
    ctx.stroke();

    if (this.rhythmRuns.length === 0 && this.rhythmSingles.length === 0) {
      ctx.restore();
      return;
    }

    const visibleMin = currentBeats - (hitX - this.leftWidth + 90) / pxPerBeat;
    const visibleMax = currentBeats + (width - hitX + 90) / pxPerBeat;
    const activeIndex = this.findActiveRunIndex(currentBeats);
    const lo = this.lowerBoundRunEndBeat(visibleMin);
    const boxH = 22;
    const rowGap = 4;
    const rowsTop = laneTop + (laneH - (boxH * 2 + rowGap)) / 2;
    const laneMidY = laneTop + laneH / 2;

    // 未归入节奏型的单个击打间隔：落在下轨真实空隙里，画淡虚线并标出 8分 / 空X拍。
    ctx.textAlign = "center";
    ctx.textBaseline = "middle";
    if (this.rhythmGaps.length > 0) {
      const gapLo = this.lowerBoundGapEndBeat(visibleMin);
      for (let i = gapLo; i < this.rhythmGaps.length; i++) {
        const gap = this.rhythmGaps[i];
        if (gap.startBeat > visibleMax) break;
        if (gap.endBeat < visibleMin) continue;
        const gx1 = hitX + (gap.startBeat - currentBeats) * pxPerBeat;
        const gx2 = hitX + (gap.endBeat - currentBeats) * pxPerBeat;
        if (gx2 < this.leftWidth || gx1 > width) continue;

        ctx.strokeStyle = "rgba(148, 163, 184, 0.30)";
        ctx.lineWidth = 1;
        ctx.setLineDash([3, 3]);
        ctx.beginPath();
        ctx.moveTo(Math.max(gx1 + 2, this.leftWidth), laneMidY);
        ctx.lineTo(Math.min(gx2 - 2, width), laneMidY);
        ctx.stroke();
        ctx.setLineDash([]);

        const gapRow = this.rhythmGapRows[i] ?? -1;
        if (gapRow < 0) continue;
        ctx.font = "700 9px system-ui, sans-serif";
        const gapTextW = ctx.measureText(gap.label).width;
        const visibleGapLeft = Math.max(gx1, this.leftWidth + 4);
        const visibleGapRight = Math.min(gx2, width - 4);
        if (visibleGapRight - visibleGapLeft >= gapTextW + 8) {
          const gapCenter = Math.min(
            Math.max((gx1 + gx2) / 2, visibleGapLeft + gapTextW / 2 + 2),
            visibleGapRight - gapTextW / 2 - 2
          );
          const gapY = rowsTop + gapRow * (boxH + rowGap) + boxH / 2;
          ctx.fillStyle = "#0D111C";
          ctx.fillRect(gapCenter - gapTextW / 2 - 3, gapY - 6, gapTextW + 6, 12);
          ctx.fillStyle = gap.isRest
            ? "rgba(148, 163, 184, 0.78)"
            : "rgba(148, 163, 184, 0.68)";
          ctx.fillText(gap.label, gapCenter, gapY + 0.5);
        }
      }
    }

    ctx.textAlign = "center";
    ctx.textBaseline = "middle";
    for (let i = lo; i < this.rhythmRuns.length; i++) {
      const run = this.rhythmRuns[i];
      if (run.startBeat > visibleMax) break;
      if (run.endBeat < visibleMin) continue;

      const x1 = hitX + (run.startBeat - currentBeats) * pxPerBeat;
      const x2 = hitX + (run.endBeat - currentBeats) * pxPerBeat;
      const text = `${run.label}×${run.count}`;
      ctx.font = "800 10px system-ui, sans-serif";
      const textWidth = ctx.measureText(text).width;
      const actualWidth = Math.max(0, x2 - x1);
      const boxW = Math.max(actualWidth, textWidth + 10);
      const centerX = (x1 + x2) / 2;
      const left = centerX - boxW / 2;
      const right = left + boxW;
      if (right < this.leftWidth || left > width) continue;
      // 标签只露出很窄一截时先不画，避免出现没有文字的空白框。
      const visibleLeft = Math.max(left, this.leftWidth + 3);
      const visibleRight = Math.min(right, width - 3);
      if (visibleRight - visibleLeft < textWidth + 6) continue;
      const row = this.rhythmRows[i] ?? 0;
      const top = rowsTop + row * (boxH + rowGap);
      const isCurrent = i === activeIndex;
      const isPassed =
        activeIndex >= 0 ? i < activeIndex : run.endBeat < currentBeats - 0.02;

      ctx.fillStyle = isCurrent
        ? "rgba(255, 77, 147, 0.16)"
        : isPassed
          ? "rgba(255, 255, 255, 0.035)"
          : "rgba(255, 255, 255, 0.06)";
      this.roundRect(ctx, left, top, boxW, boxH, 7);
      ctx.fill();

      if (isCurrent) {
        const span = run.endBeat - run.startBeat;
        const progress =
          span > 1e-4
            ? Math.max(0, Math.min(1, (currentBeats - run.startBeat) / span))
            : 0;
        if (progress > 0) {
          ctx.save();
          this.roundRect(ctx, left, top, boxW, boxH, 7);
          ctx.clip();
          const grad = ctx.createLinearGradient(left, 0, left + boxW, 0);
          grad.addColorStop(0, "rgba(244, 114, 182, 0.42)");
          grad.addColorStop(1, "rgba(244, 114, 182, 0.68)");
          ctx.fillStyle = grad;
          ctx.fillRect(left, top, boxW * progress, boxH);
          ctx.restore();
        }
      }

      ctx.strokeStyle = isCurrent
        ? "rgba(255, 77, 147, 0.9)"
        : isPassed
          ? "rgba(148, 163, 184, 0.16)"
          : "rgba(148, 163, 184, 0.30)";
      ctx.lineWidth = isCurrent ? 1.4 : 1;
      this.roundRect(ctx, left, top, boxW, boxH, 7);
      ctx.stroke();

      ctx.fillStyle = isCurrent
        ? "#ffffff"
        : isPassed
          ? "rgba(148, 163, 184, 0.45)"
          : "#cbd5e1";
      ctx.font = "800 10px system-ui, sans-serif";
      // 长节奏型跨出视口时，把标签固定在可见部分内，保证期间始终能看到“几分×几”。
      const labelX = Math.max(
        visibleLeft + textWidth / 2 + 3,
        Math.min(centerX, visibleRight - textWidth / 2 - 3)
      );
      ctx.fillText(text, labelX, top + boxH / 2 + 0.5);
    }

    // 没有进入节奏型的孤立单点也标出来，不能被间隔虚线覆盖掉。
    const singleLo = this.lowerBoundSingleBeat(visibleMin);
    for (let i = singleLo; i < this.rhythmSingles.length; i++) {
      const single = this.rhythmSingles[i];
      if (single.beat > visibleMax) break;
      const x = hitX + (single.beat - currentBeats) * pxPerBeat;
      const text = "单点";
      ctx.font = "700 10px system-ui, sans-serif";
      const textWidth = ctx.measureText(text).width;
      const boxW = textWidth + 10;
      const left = x - boxW / 2;
      const right = left + boxW;
      if (right < this.leftWidth || left > width) continue;
      const visibleLeft = Math.max(left, this.leftWidth + 3);
      const visibleRight = Math.min(right, width - 3);
      if (visibleRight - visibleLeft < textWidth + 6) continue;
      const row = this.rhythmSingleRows[i] ?? 0;
      const top = rowsTop + row * (boxH + rowGap);
      const isPassed = single.beat < currentBeats - 0.02;
      const isHot = !isPassed && currentBeats >= single.beat - 0.08;
      // 单点命中位置画实心竖线，把相邻两段虚线明确断开。
      ctx.strokeStyle = isHot
        ? "rgba(255, 255, 255, 0.9)"
        : isPassed
          ? "rgba(148, 163, 184, 0.28)"
          : "rgba(203, 213, 225, 0.72)";
      ctx.lineWidth = isHot ? 2 : 1.5;
      ctx.beginPath();
      ctx.moveTo(x, laneTop + 6);
      ctx.lineTo(x, laneTop + laneH - 6);
      ctx.stroke();
      // 实心底色盖住后方虚线，避免虚线从单点标签下面穿过去。
      ctx.fillStyle = isHot ? "#2A3142" : "#141B2C";
      this.roundRect(ctx, left, top, boxW, boxH, 7);
      ctx.fill();
      ctx.strokeStyle = isHot
        ? "rgba(255, 255, 255, 0.75)"
        : isPassed
          ? "rgba(148, 163, 184, 0.16)"
          : "rgba(148, 163, 184, 0.38)";
      ctx.lineWidth = isHot ? 1.4 : 1;
      this.roundRect(ctx, left, top, boxW, boxH, 7);
      ctx.stroke();
      ctx.fillStyle = isPassed
        ? "rgba(148, 163, 184, 0.42)"
        : isHot
          ? "#ffffff"
          : "#cbd5e1";
      ctx.font = "700 10px system-ui, sans-serif";
      const labelX = Math.max(
        visibleLeft + textWidth / 2 + 3,
        Math.min(x, visibleRight - textWidth / 2 - 3)
      );
      ctx.fillText(text, labelX, top + boxH / 2 + 0.5);
    }

    ctx.restore();
  }

  private lowerBoundSingleBeat(beats: number): number {
    let lo = 0;
    let hi = this.rhythmSingles.length;
    while (lo < hi) {
      const mid = (lo + hi) >> 1;
      if (this.rhythmSingles[mid].beat < beats) lo = mid + 1;
      else hi = mid;
    }
    return lo;
  }

  private findSingleAtBeat(beats: number): RhythmSingle | null {
    const singles = this.rhythmSingles;
    if (singles.length === 0) return null;
    const idx = this.lowerBoundSingleBeat(beats - 0.12);
    for (let i = idx; i < singles.length; i++) {
      const s = singles[i];
      if (s.beat > beats + 0.12) break;
      if (Math.abs(s.beat - beats) <= 0.12) return s;
    }
    return null;
  }

  private findActiveRunIndex(beats: number): number {
    const runs = this.rhythmRuns;
    if (runs.length === 0) return -1;
    let lo = 0;
    let hi = runs.length;
    while (lo < hi) {
      const mid = (lo + hi) >> 1;
      if (runs[mid].startBeat <= beats + 1e-6) lo = mid + 1;
      else hi = mid;
    }
    const idx = lo - 1;
    if (idx < 0) return -1;
    return beats <= runs[idx].endBeat + 0.02 ? idx : -1;
  }

  private findRunAtBeat(beats: number): RhythmRun | null {
    const runs = this.rhythmRuns;
    if (runs.length === 0) return null;
    let lo = 0;
    let hi = runs.length;
    while (lo < hi) {
      const mid = (lo + hi) >> 1;
      if (runs[mid].endBeat < beats - 0.12) lo = mid + 1;
      else hi = mid;
    }
    for (let i = lo; i < runs.length; i++) {
      const run = runs[i];
      if (run.startBeat > beats + 0.12) break;
      if (beats >= run.startBeat - 0.12 && beats <= run.endBeat + 0.12) return run;
    }
    return null;
  }

  private lowerBoundGapEndBeat(beats: number): number {
    let lo = 0;
    let hi = this.rhythmGaps.length;
    while (lo < hi) {
      const mid = (lo + hi) >> 1;
      if (this.rhythmGaps[mid].endBeat < beats) lo = mid + 1;
      else hi = mid;
    }
    return lo;
  }

  private lowerBoundRunEndBeat(beats: number): number {
    let lo = 0;
    let hi = this.rhythmRuns.length;
    while (lo < hi) {
      const mid = (lo + hi) >> 1;
      if (this.rhythmRuns[mid].endBeat < beats) lo = mid + 1;
      else hi = mid;
    }
    return lo;
  }

  private drawGroupGlyph(
    ctx: CanvasRenderingContext2D,
    x: number,
    y: number,
    g: StripGroup
  ) {
    const r = g.hasBreak || g.hasEach ? 12 : 10.5;

    // EX glow aura
    if (g.hasEx) {
      ctx.strokeStyle = "rgba(186, 230, 253, 0.7)";
      ctx.lineWidth = 2.5;
      ctx.beginPath();
      ctx.arc(x, y, r + 4, 0, Math.PI * 2);
      ctx.stroke();
    }

    // Break + double can overlap. Keep the orange fill for Break and add the
    // yellow double ring so both readings stay visible at the same time.
    if (g.hasBreak && g.hasEach) {
      ctx.strokeStyle = "#FACC15";
      ctx.lineWidth = 2.6;
      ctx.beginPath();
      ctx.arc(x, y, r + 2.5, 0, Math.PI * 2);
      ctx.stroke();
    }

    // Every hit is red by default. Only Break and double press change the fill.
    let fill = "#EF4444";
    if (g.hasBreak) {
      fill = "#F97316"; // 绝赞 / Break
    } else if (g.hasEach) {
      fill = "#FACC15"; // 双压 / 多押
    }

    ctx.fillStyle = fill;
    ctx.strokeStyle = "#FFFFFF";
    ctx.lineWidth = 1.8;
    ctx.beginPath();
    ctx.arc(x, y, r, 0, Math.PI * 2);
    ctx.fill();
    ctx.stroke();

    // Inner symbol for quick reading
    const symbolColor = fill === "#FACC15" ? "#713F12" : "#FFFFFF";
    ctx.fillStyle = symbolColor;
    ctx.strokeStyle = symbolColor;
    ctx.lineWidth = 1.6;
    if (g.hasUnprotectedBreak) {
      // Exclamation for unprotected break
      ctx.font = "900 11px system-ui, sans-serif";
      ctx.textAlign = "center";
      ctx.textBaseline = "middle";
      ctx.fillText("!", x, y + 0.5);
      ctx.textBaseline = "alphabetic";
    } else if (g.hasEach) {
      // Cross "+" for simultaneous presses
      ctx.beginPath();
      ctx.moveTo(x - 4, y);
      ctx.lineTo(x + 4, y);
      ctx.moveTo(x, y - 4);
      ctx.lineTo(x, y + 4);
      ctx.stroke();
    }
  }

  private lowerBoundGroupBeat(beats: number): number {
    let lo = 0;
    let hi = this.groups.length;
    while (lo < hi) {
      const mid = (lo + hi) >> 1;
      if (this.groups[mid].timing < beats) lo = mid + 1;
      else hi = mid;
    }
    return lo;
  }

  private lowerBoundSlideBeat(beats: number): number {
    let lo = 0;
    let hi = this.slideGroups.length;
    while (lo < hi) {
      const mid = (lo + hi) >> 1;
      if (this.slideGroups[mid].slideStartBeat < beats) lo = mid + 1;
      else hi = mid;
    }
    return lo;
  }

  private findNearestGroup(beats: number): StripGroup | null {
    if (this.groups.length === 0) return null;
    let lo = 0;
    let hi = this.groups.length - 1;
    while (lo < hi) {
      const mid = (lo + hi) >> 1;
      if (this.groups[mid].timing < beats) lo = mid + 1;
      else hi = mid;
    }
    const a = this.groups[lo];
    const b = lo > 0 ? this.groups[lo - 1] : null;
    if (!b) return a;
    return Math.abs(a.timing - beats) < Math.abs(b.timing - beats) ? a : b;
  }

  private roundRect(
    ctx: CanvasRenderingContext2D,
    x: number,
    y: number,
    w: number,
    h: number,
    r: number
  ) {
    const rr = Math.min(r, w / 2, h / 2);
    ctx.beginPath();
    ctx.moveTo(x + rr, y);
    ctx.arcTo(x + w, y, x + w, y + h, rr);
    ctx.arcTo(x + w, y + h, x, y + h, rr);
    ctx.arcTo(x, y + h, x, y, rr);
    ctx.arcTo(x, y, x + w, y, rr);
    ctx.closePath();
  }

  private bindPointer() {
    let activePointerId: number | null = null;
    const pxPerBeat = () => this.basePxPerBeat * this.zoom;
    const maxBeat = () => (this.chart ? this.chart.measures * 4 : 4);

    this.canvas.addEventListener("pointerdown", (e) => {
      if (activePointerId !== null) return;
      activePointerId = e.pointerId;
      this.canvas.setPointerCapture(e.pointerId);
      this.isDragging = true;
      this.dragStartX = e.clientX;
      this.dragStartY = e.clientY;
      this.dragStartBeat = this.currentBeatSnapshot;
      this.dragMoved = false;
      this.onScrubStart?.();
    });

    this.canvas.addEventListener("pointermove", (e) => {
      if (!this.isDragging || e.pointerId !== activePointerId) return;
      const dx = e.clientX - this.dragStartX;
      const dy = e.clientY - this.dragStartY;
      if (Math.abs(dx) > 6 || Math.abs(dy) > 6) this.dragMoved = true;
      // Dragging left moves chart forward in time; dragging right rewinds
      const nextBeat = Math.max(0, Math.min(maxBeat(), this.dragStartBeat - dx / pxPerBeat()));
      this.onScrubMove?.(nextBeat);
    });

    const endDrag = (e: PointerEvent) => {
      if (!this.isDragging || e.pointerId !== activePointerId) return;
      const dx = e.clientX - this.dragStartX;
      let finalBeat = Math.max(0, Math.min(maxBeat(), this.dragStartBeat - dx / pxPerBeat()));
      // 轻点下方节奏标签：跳到该节奏型起点
      if (e.type === "pointerup" && !this.dragMoved) {
        const rect = this.canvas.getBoundingClientRect();
        const localX = e.clientX - rect.left;
        const localY = e.clientY - rect.top;
        const laneTop = rect.height - this.rhythmLaneHeight;
        if (localY >= laneTop && localX >= this.leftWidth) {
          const clickBeat =
            this.dragStartBeat +
            (localX - (this.leftWidth + this.hitOffset)) / pxPerBeat();
          const run = this.findRunAtBeat(clickBeat);
          if (run) {
            finalBeat = run.startBeat;
          } else {
            const single = this.findSingleAtBeat(clickBeat);
            if (single) finalBeat = single.beat;
          }
        }
      }
      this.isDragging = false;
      activePointerId = null;
      if (this.canvas.hasPointerCapture(e.pointerId)) {
        this.canvas.releasePointerCapture(e.pointerId);
      }
      this.onScrubEnd?.(finalBeat);
    };

    this.canvas.addEventListener("pointerup", endDrag);
    this.canvas.addEventListener("pointercancel", endDrag);
  }
}
