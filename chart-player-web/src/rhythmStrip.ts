import {
  type Chart,
  type Note,
  TimingTimeline,
  isSlideNote,
} from "@lxns-network/maimai-chart-engine";
import { isComboNote, noteBreakStats } from "./analysis";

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
  /** 只保留有可见滑条带的组，避免每帧扫描整张谱面。 */
  private slideGroups: StripGroup[] = [];
  private chart: Chart | null = null;
  private timeline: TimingTimeline | null = null;
  private zoom = 1.0;
  private loopStartBeat: number | null = null;
  private loopEndBeat: number | null = null;
  private audioPeaks: Float32Array | null = null;
  private audioBucketsPerSec = 100;
  private secFromBeatFn: ((beat: number) => number) | null = null;
  private timeSecFromBeatFn: ((beat: number) => number) | null = null;

  private isDragging = false;
  private dragStartX = 0;
  private dragStartBeat = 0;
  private currentBeatSnapshot = 0;
  private onScrubStart?: () => void;
  private onScrubMove?: (beat: number) => void;
  private onScrubEnd?: (beat: number) => void;

  private readonly leftWidth = 74;
  private readonly hitOffset = 38;
  private readonly basePxPerBeat = 56;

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
  }

  getZoom(): number {
    return this.zoom;
  }

  setLoopRange(startBeat: number | null, endBeat: number | null) {
    this.loopStartBeat = startBeat;
    this.loopEndBeat = endBeat;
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
    this.groups = [];
    this.slideGroups = [];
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
    this.slideGroups = rawGroups.filter(
      (g) => g.hasSlide && g.slideEndBeat > g.slideStartBeat + 0.02
    );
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
    const centerY = height * 0.52;

    // Clip track region (right of left panel)
    ctx.save();
    ctx.beginPath();
    ctx.rect(this.leftWidth, 0, width - this.leftWidth, height);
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
    const rulerBottom = height - 14;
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
          ctx.fillText(formatClock(this.timeSecFromBeatFn(b)), x, height - 3);
        }
      }
    }

    // Slide lane: light-blue band from slide start to slide end
    for (const g of this.slideGroups) {
      if (g.slideEndBeat < minVisibleBeat || g.slideStartBeat > maxVisibleBeat) continue;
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
    ctx.lineTo(hitX, height - 6);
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

    // Left panel: BPM & 16th Equivalent
    ctx.fillStyle = "#0B0E17";
    ctx.fillRect(0, 0, this.leftWidth, height);

    // Subtle chevron divider like v.awmc.cc
    ctx.strokeStyle = "rgba(255, 255, 255, 0.22)";
    ctx.lineWidth = 2;
    ctx.beginPath();
    ctx.moveTo(this.leftWidth - 5, 4);
    ctx.lineTo(this.leftWidth + 3, centerY);
    ctx.lineTo(this.leftWidth - 5, height - 4);
    ctx.stroke();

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
      this.dragStartBeat = this.currentBeatSnapshot;
      this.onScrubStart?.();
    });

    this.canvas.addEventListener("pointermove", (e) => {
      if (!this.isDragging || e.pointerId !== activePointerId) return;
      const dx = e.clientX - this.dragStartX;
      // Dragging left moves chart forward in time; dragging right rewinds
      const nextBeat = Math.max(0, Math.min(maxBeat(), this.dragStartBeat - dx / pxPerBeat()));
      this.onScrubMove?.(nextBeat);
    });

    const endDrag = (e: PointerEvent) => {
      if (!this.isDragging || e.pointerId !== activePointerId) return;
      const dx = e.clientX - this.dragStartX;
      const finalBeat = Math.max(0, Math.min(maxBeat(), this.dragStartBeat - dx / pxPerBeat()));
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
