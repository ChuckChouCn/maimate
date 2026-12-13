import type { RhythmRun } from "./analysis";

/** 当前节奏型左边距（与 index.html 中的播放头和左内边距保持一致）。 */
const ANCHOR_X = 12;
/** 手动滚动后，多久恢复自动跟随。 */
const MANUAL_RESUME_MS = 3500;

/**
 * 横向滚动的节奏型长条。
 * - 播放时当前项固定在播放头处，并随该段进度向左滚走；
 * - 可以手动横向拖动查看后面的节奏型；
 * - 点击任意一项跳到该节奏型的起点。
 */
export class RhythmTicker {
  private el: HTMLElement;
  private runs: RhythmRun[] = [];
  private items: HTMLDivElement[] = [];
  private fills: HTMLElement[] = [];
  /** 每个 item 的 offsetLeft，setRuns 后缓存，避免每帧读布局。 */
  private offsets: number[] = [];
  private lastIndex = -2;
  private lastFollowIndex = -2;
  private lastFollowTs = 0;
  private onSeek?: (beat: number) => void;

  private manualScrollUntil = 0;
  private pointerDownX = 0;
  private pointerDownScrollLeft = 0;
  private pointerMoved = false;

  constructor(el: HTMLElement, callbacks?: { onSeek?: (beat: number) => void }) {
    this.el = el;
    this.onSeek = callbacks?.onSeek;
    this.bindPointer();
  }

  private bindPointer() {
    this.el.addEventListener("pointerdown", (e) => {
      this.pointerDownX = e.clientX;
      this.pointerDownScrollLeft = this.el.scrollLeft;
      this.pointerMoved = false;
      // 手指按下时先停住自动跟随，避免点击/拖动时画面还在动
      this.manualScrollUntil = performance.now() + MANUAL_RESUME_MS;
    });

    this.el.addEventListener("pointermove", (e) => {
      if (Math.abs(e.clientX - this.pointerDownX) > 6) {
        this.pointerMoved = true;
        this.manualScrollUntil = performance.now() + MANUAL_RESUME_MS;
      }
    });

    const endDrag = () => {
      if (this.pointerMoved) {
        this.manualScrollUntil = performance.now() + MANUAL_RESUME_MS;
      }
    };
    this.el.addEventListener("pointerup", endDrag);
    this.el.addEventListener("pointercancel", endDrag);

    // 点空白处也恢复自动跟随
    this.el.addEventListener("click", () => {
      if (!this.pointerMoved) this.manualScrollUntil = 0;
    });

    this.el.addEventListener(
      "wheel",
      (e) => {
        if (Math.abs(e.deltaX) >= Math.abs(e.deltaY)) {
          this.manualScrollUntil = performance.now() + MANUAL_RESUME_MS;
        }
      },
      { passive: true }
    );
  }

  setRuns(runs: RhythmRun[]) {
    this.runs = runs;
    this.items = [];
    this.fills = [];
    this.offsets = [];
    this.lastIndex = -2;
    this.lastFollowIndex = -2;
    this.lastFollowTs = 0;
    this.manualScrollUntil = 0;
    this.el.innerHTML = "";

    for (const run of runs) {
      const item = document.createElement("div");
      item.className = "ticker-item";
      if (run.kind !== "rhythm") item.classList.add(run.kind);

      const label = document.createElement("div");
      label.className = "ticker-label";
      label.textContent = run.label;
      if (run.kind === "rhythm") {
        const count = document.createElement("span");
        count.className = "count";
        count.textContent = `×${run.count}`;
        label.appendChild(count);
      }

      const detail = document.createElement("div");
      detail.className = "ticker-detail";
      detail.textContent = run.detail;

      const progress = document.createElement("div");
      progress.className = "ticker-progress";
      const fill = document.createElement("i");
      progress.appendChild(fill);

      item.appendChild(label);
      item.appendChild(detail);
      item.appendChild(progress);

      item.addEventListener("click", () => {
        if (this.pointerMoved) return;
        if (Math.abs(this.el.scrollLeft - this.pointerDownScrollLeft) > 4) return;
        this.manualScrollUntil = 0;
        this.onSeek?.(run.startBeat);
      });

      this.el.appendChild(item);
      this.items.push(item);
      this.fills.push(fill);
    }

    // 读取一次布局并缓存，之后滚动不再每帧触发布局计算。
    this.offsets = this.items.map((item) => item.offsetLeft);
  }

  /** 视口或字体尺寸变化后重新读取布局。 */
  resize() {
    if (this.items.length === 0) return;
    this.offsets = this.items.map((item) => item.offsetLeft);
    // 布局变化后立即按新偏移重新对齐一次。
    this.lastFollowTs = 0;
  }

  render(currentBeats: number, force = false) {
    if (this.runs.length === 0) {
      if (force || this.el.childElementCount > 0) {
        this.el.innerHTML = "";
        this.items = [];
        this.fills = [];
        this.lastIndex = -1;
      }
      return;
    }

    const index = this.findIndex(currentBeats);
    const run = index >= 0 ? this.runs[index] : null;
    const span = run ? run.endBeat - run.startBeat : 0;
    const progress =
      run && span > 0.0001
        ? Math.max(0, Math.min(1, (currentBeats - run.startBeat) / span))
        : 0;

    if (force || index !== this.lastIndex) {
      this.updateCurrent(index);
      this.lastIndex = index;
    }

    if (index >= 0 && this.fills[index]) {
      this.fills[index].style.transform = `scaleX(${progress})`;
    }

    if (performance.now() >= this.manualScrollUntil) {
      const now = performance.now();
      // 播放时每帧写 scrollLeft 在 Android WebView 上很贵；30fps 足够平滑，
      // 切歌/跳转时仍然立即对齐。
      if (index !== this.lastFollowIndex || now - this.lastFollowTs >= 32) {
        this.lastFollowIndex = index;
        this.lastFollowTs = now;
        this.follow(index, progress);
      }
    }
  }

  /** 当前项随播放进度从播放头向左滚走，下一项逐渐滑入播放头。 */
  private follow(index: number, progress: number) {
    if (index < 0) {
      if (this.el.scrollLeft !== 0) this.el.scrollLeft = 0;
      return;
    }
    const item = this.items[index];
    if (!item) return;
    const itemLeft = this.offsets[index] ?? item.offsetLeft;
    const nextLeft = this.offsets[index + 1] ?? itemLeft;
    const target = Math.max(0, itemLeft + (nextLeft - itemLeft) * progress - ANCHOR_X);
    if (Math.abs(this.el.scrollLeft - target) > 1.0) {
      this.el.scrollLeft = target;
    }
  }

  private updateCurrent(index: number) {
    const prev = this.lastIndex;
    const lo = Math.max(0, Math.min(prev, index));
    const hi = Math.min(this.items.length - 1, Math.max(prev, index));
    for (let i = lo; i <= hi; i++) {
      const item = this.items[i];
      const isCurrent = i === index;
      const isPassed = i < index;
      item.classList.toggle("current", isCurrent);
      item.classList.toggle("passed", isPassed);
      if (this.fills[i]) {
        if (isPassed) this.fills[i].style.transform = "scaleX(1)";
        else if (!isCurrent) this.fills[i].style.transform = "scaleX(0)";
      }
    }
  }

  private findIndex(beats: number): number {
    const runs = this.runs;
    let lo = 0;
    let hi = runs.length - 1;
    let found = -1;
    while (lo <= hi) {
      const mid = (lo + hi) >> 1;
      if (runs[mid].startBeat <= beats + 1e-6) {
        found = mid;
        lo = mid + 1;
      } else {
        hi = mid - 1;
      }
    }
    return found;
  }
}
