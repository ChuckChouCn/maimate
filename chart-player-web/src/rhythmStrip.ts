import {
  type Chart,
  type Note,
  TimingTimeline,
  isHoldStartNote,
  isSlideNote,
  isTouchNote,
  isTouchHoldStartNote,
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
  hasHold: boolean;
  hasTouch: boolean;
  sustainEndBeat: number;
  equiv16thBpm: number;
}

export class TaikoRhythmStrip {
  private canvas: HTMLCanvasElement;
  private ctx: CanvasRenderingContext2D;
  private groups: StripGroup[] = [];
  private chart: Chart | null = null;
  private timeline: TimingTimeline | null = null;
  private zoom = 1.0;
  private loopStartBeat: number | null = null;
  private loopEndBeat: number | null = null;
  private audioPeaks: Float32Array | null = null;
  private audioBucketsPerSec = 100;
  private secFromBeatFn: ((beat: number) => number) | null = null;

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
    if (!chart || !timeline) return;

    const comboNotes = chart.notes
      .filter(isComboNote)
      .slice()
      .sort((a, b) => a.timingMs - b.timingMs);

    const rawGroups: StripGroup[] = [];
    for (const n of comboNotes) {
      const brk = noteBreakStats(n);
      let sustainEndBeat = n.timing;
      if (isHoldStartNote(n)) {
        sustainEndBeat = Math.max(sustainEndBeat, n.timing + n.duration);
      } else if (isTouchHoldStartNote(n)) {
        sustainEndBeat = Math.max(sustainEndBeat, n.timing + n.duration);
      } else if (isSlideNote(n)) {
        const delayMs = n.delayMs ?? 0;
        const endMs = n.timingMs + delayMs + n.durationMs;
        sustainEndBeat = Math.max(sustainEndBeat, timeline.beatFromMs(endMs));
      }

      const isEx =
        ("isEx" in n && Boolean(n.isEx)) || false;

      const last = rawGroups[rawGroups.length - 1];
      if (last && Math.abs(n.timingMs - last.timingMs) <= 1.5) {
        last.notes.push(n);
        last.hasEach = true;
        last.hasBreak = last.hasBreak || brk.total > 0;
        last.hasUnprotectedBreak = last.hasUnprotectedBreak || brk.unprotected > 0;
        last.hasEx = last.hasEx || isEx;
        last.hasSlide = last.hasSlide || isSlideNote(n);
        last.hasHold = last.hasHold || isHoldStartNote(n) || isTouchHoldStartNote(n);
        last.hasTouch = last.hasTouch || isTouchNote(n) || isTouchHoldStartNote(n);
        last.sustainEndBeat = Math.max(last.sustainEndBeat, sustainEndBeat);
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
          hasHold: isHoldStartNote(n) || isTouchHoldStartNote(n),
          hasTouch: isTouchNote(n) || isTouchHoldStartNote(n),
          sustainEndBeat,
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
    this.resize();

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

    // Beat & measure gridlines
    const firstBeat = Math.max(0, Math.floor(minVisibleBeat));
    const lastBeat = Math.ceil(maxVisibleBeat);
    ctx.textAlign = "center";
    ctx.font = "700 9px system-ui, sans-serif";
    for (let b = firstBeat; b <= lastBeat; b++) {
      const x = hitX + (b - currentBeats) * pxPerBeat;
      const isMeasure = b % 4 === 0 && b >= 4;
      ctx.strokeStyle = isMeasure ? "rgba(255, 255, 255, 0.28)" : "rgba(255, 255, 255, 0.07)";
      ctx.lineWidth = isMeasure ? 1.3 : 1;
      ctx.beginPath();
      ctx.moveTo(x, isMeasure ? 14 : 20);
      ctx.lineTo(x, height - 6);
      ctx.stroke();
      if (isMeasure) {
        const measureNum = Math.floor(b / 4);
        ctx.fillStyle = "rgba(255, 255, 255, 0.5)";
        ctx.fillText(String(measureNum), x, 11);
      }
    }

    // Draw sustain bars (behind note heads)
    for (const g of this.groups) {
      if (g.sustainEndBeat <= g.timing + 0.05) continue;
      if (g.sustainEndBeat < minVisibleBeat || g.timing > maxVisibleBeat) continue;
      const x1 = hitX + (g.timing - currentBeats) * pxPerBeat;
      const x2 = hitX + (g.sustainEndBeat - currentBeats) * pxPerBeat;
      const barH = 10;
      ctx.fillStyle = g.hasSlide
        ? "rgba(56, 189, 248, 0.35)"
        : g.hasBreak
        ? "rgba(249, 115, 22, 0.38)"
        : "rgba(168, 85, 247, 0.42)";
      ctx.strokeStyle = g.hasSlide
        ? "rgba(56, 189, 248, 0.8)"
        : g.hasBreak
        ? "rgba(249, 115, 22, 0.85)"
        : "rgba(192, 132, 252, 0.85)";
      ctx.lineWidth = 1.2;
      this.roundRect(ctx, x1, centerY - barH / 2, Math.max(6, x2 - x1), barH, 5);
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

    // Draw notes right-to-left (so earlier notes sit on top near hitX)
    for (let i = this.groups.length - 1; i >= 0; i--) {
      const g = this.groups[i];
      if (g.timing < minVisibleBeat || g.timing > maxVisibleBeat) continue;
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
    const r = g.hasBreak ? 12.5 : g.hasEach ? 11.5 : 10.5;

    // EX glow aura
    if (g.hasEx) {
      ctx.strokeStyle = "rgba(186, 230, 253, 0.7)";
      ctx.lineWidth = 2.5;
      ctx.beginPath();
      ctx.arc(x, y, r + 4, 0, Math.PI * 2);
      ctx.stroke();
    }

    // EACH / Simultaneous golden ring
    if (g.hasEach) {
      ctx.strokeStyle = "#FACC15";
      ctx.lineWidth = 2.6;
      ctx.beginPath();
      ctx.arc(x, y, r + 2, 0, Math.PI * 2);
      ctx.stroke();
    }

    // Core fill color
    let fill = "#2563EB"; // Tap blue
    if (g.hasBreak) {
      fill = "#F97316"; // Break orange-red
    } else if (g.hasSlide) {
      fill = "#EC4899"; // Slide star pink
    } else if (g.hasTouch && !g.hasHold) {
      fill = "#06B6D4"; // Touch cyan
    } else if (g.hasHold) {
      fill = "#A855F7"; // Hold purple
    }

    if (g.hasTouch && !g.hasBreak && !g.hasSlide && !g.hasEach) {
      // Diamond for touch
      ctx.save();
      ctx.translate(x, y);
      ctx.rotate(Math.PI / 4);
      ctx.fillStyle = fill;
      ctx.strokeStyle = "#FFFFFF";
      ctx.lineWidth = 1.8;
      this.roundRect(ctx, -8.5, -8.5, 17, 17, 3);
      ctx.fill();
      ctx.stroke();
      ctx.restore();
      return;
    }

    ctx.fillStyle = fill;
    ctx.strokeStyle = "#FFFFFF";
    ctx.lineWidth = 1.8;
    ctx.beginPath();
    ctx.arc(x, y, r, 0, Math.PI * 2);
    ctx.fill();
    ctx.stroke();

    // Inner symbol for quick reading (like v.awmc.cc)
    ctx.strokeStyle = "#FFFFFF";
    ctx.fillStyle = "#FFFFFF";
    ctx.lineWidth = 1.6;
    if (g.hasUnprotectedBreak) {
      // Exclamation / bold ring for unprotected break
      ctx.fillStyle = "#FEF08A";
      ctx.font = "900 11px system-ui, sans-serif";
      ctx.textAlign = "center";
      ctx.textBaseline = "middle";
      ctx.fillText("!", x, y + 0.5);
      ctx.textBaseline = "alphabetic";
    } else if (g.hasSlide) {
      // Star dot
      ctx.beginPath();
      ctx.arc(x, y, 3.2, 0, Math.PI * 2);
      ctx.fill();
    } else if (g.hasEach) {
      // Cross "+"
      ctx.beginPath();
      ctx.moveTo(x - 4, y);
      ctx.lineTo(x + 4, y);
      ctx.moveTo(x, y - 4);
      ctx.lineTo(x, y + 4);
      ctx.stroke();
    } else {
      // Dash "-"
      ctx.beginPath();
      ctx.moveTo(x - 4, y);
      ctx.lineTo(x + 4, y);
      ctx.stroke();
    }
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
