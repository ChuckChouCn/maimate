import type { RhythmRun } from "./analysis";

const WINDOW_SIZE = 4;

/**
 * 滚动长条的“文字版”：当前节奏型 + 后面 3 个，随播放位置整排轮动。
 * 只读取预先算好的 RhythmRun，不在每帧做谱面分析。
 */
export class RhythmTicker {
  private el: HTMLElement;
  private runs: RhythmRun[] = [];
  private lastIndex = -2;
  private progressFill: HTMLElement | null = null;

  constructor(el: HTMLElement) {
    this.el = el;
  }

  setRuns(runs: RhythmRun[]) {
    this.runs = runs;
    this.lastIndex = -2;
    this.progressFill = null;
    this.render(0, true);
  }

  render(currentBeats: number, force = false) {
    if (this.runs.length === 0) {
      if (force || this.el.childElementCount > 0) {
        this.el.innerHTML = "";
        this.progressFill = null;
      }
      this.lastIndex = -1;
      return;
    }

    const index = this.findIndex(currentBeats);
    if (force || index !== this.lastIndex) {
      this.lastIndex = index;
      this.renderWindow(index);
    }

    const run = index >= 0 ? this.runs[index] : null;
    if (this.progressFill) {
      const span = run ? run.endBeat - run.startBeat : 0;
      const progress =
        run && span > 0.0001
          ? Math.max(0, Math.min(1, (currentBeats - run.startBeat) / span))
          : 0;
      this.progressFill.style.transform = `scaleX(${progress})`;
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

  private renderWindow(index: number) {
    const start = Math.max(0, index);
    const items = this.runs.slice(start, start + WINDOW_SIZE);
    this.el.innerHTML = "";
    this.progressFill = null;

    for (let i = 0; i < WINDOW_SIZE; i++) {
      const run = items[i];
      const item = document.createElement("div");
      item.className = "ticker-item";
      if (!run) {
        item.style.visibility = "hidden";
        this.el.appendChild(item);
        continue;
      }
      if (i === 0 && index >= 0) item.classList.add("current");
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

      item.appendChild(label);
      item.appendChild(detail);

      if (i === 0 && index >= 0) {
        const progress = document.createElement("div");
        progress.className = "ticker-progress";
        const fill = document.createElement("i");
        progress.appendChild(fill);
        item.appendChild(progress);
        this.progressFill = fill;
      }

      this.el.appendChild(item);
    }
  }
}
