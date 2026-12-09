/**
 * Lightweight real-time WSOLA pitch-preserving AudioWorklet player.
 * Used in Intensive Listening mode when playbackSpeed != 1.0 and preservePitch is enabled.
 */

const WSOLA_WORKLET_CODE = `
class WsolaProcessor extends AudioWorkletProcessor {
  constructor() {
    super();
    this.winSize = 2048;
    this.hopOut = 1024;
    this.searchRadius = 256;
    this.hann = new Float32Array(this.winSize);
    for (let i = 0; i < this.winSize; i++) {
      this.hann[i] = 0.5 * (1 - Math.cos((2 * Math.PI * i) / this.winSize));
    }
    this.outL = new Float32Array(this.winSize);
    this.outR = new Float32Array(this.winSize);
    this.outRead = 0;

    this.left = null;
    this.right = null;
    this.srcRate = 44100;
    this.playing = false;
    this.speed = 1.0;
    this.idealInPos = 0;
    this.prevBestInPos = 0;
    this.delaySamples = 0;

    this.port.onmessage = (e) => {
      const msg = e.data;
      if (!msg) return;
      if (msg.type === "buffer") {
        this.left = msg.left;
        this.right = msg.right || msg.left;
        this.srcRate = msg.sampleRate || sampleRate;
      } else if (msg.type === "start") {
        this.speed = Math.max(0.25, Math.min(2.0, msg.speed || 1.0));
        const startSec = Math.max(0, msg.startSec || 0);
        this.delaySamples = Math.max(0, Math.round((msg.delaySec || 0) * sampleRate));
        this.idealInPos = startSec * this.srcRate;
        this.prevBestInPos = Math.round(this.idealInPos);
        this.outL.fill(0);
        this.outR.fill(0);
        this.outRead = 0;
        this.playing = Boolean(this.left && this.left.length > this.winSize);
        if (this.playing) {
          this.synthFirstFrame();
        }
      } else if (msg.type === "speed") {
        this.speed = Math.max(0.25, Math.min(2.0, msg.speed || 1.0));
      } else if (msg.type === "stop") {
        this.playing = false;
        this.outL.fill(0);
        this.outR.fill(0);
      }
    };
  }

  synthFirstFrame() {
    const maxStart = this.left.length - this.winSize - 1;
    const pos = Math.max(0, Math.min(maxStart, Math.round(this.idealInPos)));
    for (let k = 0; k < this.winSize; k++) {
      const w = this.hann[k];
      this.outL[k] += this.left[pos + k] * w;
      this.outR[k] += this.right[pos + k] * w;
    }
    this.prevBestInPos = pos;
    this.idealInPos += this.hopOut * (this.speed * (this.srcRate / sampleRate));
  }

  findBestOffset(idealPos, natPos) {
    const L = this.left;
    const len = L.length;
    const half = this.hopOut;
    const maxStart = len - this.winSize - 1;
    if (natPos < 0 || natPos + half >= len) {
      return Math.max(0, Math.min(maxStart, Math.round(idealPos)));
    }

    const scoreAt = (cand) => {
      if (cand < 0 || cand > maxStart) return -2;
      let dot = 0;
      let eA = 1e-9;
      let eB = 1e-9;
      for (let i = 0; i < half; i += 4) {
        const a = L[cand + i];
        const b = L[natPos + i];
        dot += a * b;
        eA += a * a;
        eB += b * b;
      }
      return dot / Math.sqrt(eA * eB);
    };

    const center = Math.round(idealPos);
    let bestPos = Math.max(0, Math.min(maxStart, center));
    let bestScore = -2;

    for (let d = -this.searchRadius; d <= this.searchRadius; d += 4) {
      const cand = center + d;
      const s = scoreAt(cand);
      if (s > bestScore) {
        bestScore = s;
        bestPos = cand;
      }
    }
    const coarse = bestPos;
    for (let d = -3; d <= 3; d++) {
      const cand = coarse + d;
      const s = scoreAt(cand);
      if (s > bestScore) {
        bestScore = s;
        bestPos = cand;
      }
    }
    return Math.max(0, Math.min(maxStart, bestPos));
  }

  synthNextHop() {
    const hop = this.hopOut;
    for (let i = 0; i < hop; i++) {
      this.outL[i] = this.outL[i + hop];
      this.outR[i] = this.outR[i + hop];
      this.outL[i + hop] = 0;
      this.outR[i + hop] = 0;
    }
    this.outRead = 0;

    if (!this.left || this.idealInPos >= this.left.length - this.winSize - 1) {
      this.playing = false;
      return;
    }

    const natPos = this.prevBestInPos + hop;
    const bestPos = this.findBestOffset(this.idealInPos, natPos);
    for (let k = 0; k < this.winSize; k++) {
      const w = this.hann[k];
      this.outL[k] += this.left[bestPos + k] * w;
      this.outR[k] += this.right[bestPos + k] * w;
    }
    this.prevBestInPos = bestPos;
    this.idealInPos += hop * (this.speed * (this.srcRate / sampleRate));
  }

  process(_inputs, outputs) {
    const out = outputs[0];
    if (!out || out.length === 0) return true;
    const chL = out[0];
    const chR = out.length > 1 ? out[1] : null;
    const n = chL.length;

    if (!this.playing || !this.left) {
      chL.fill(0);
      if (chR) chR.fill(0);
      return true;
    }

    for (let i = 0; i < n; i++) {
      if (this.delaySamples > 0) {
        this.delaySamples--;
        chL[i] = 0;
        if (chR) chR[i] = 0;
        continue;
      }
      if (!this.playing) {
        chL[i] = 0;
        if (chR) chR[i] = 0;
        continue;
      }
      if (this.outRead >= this.hopOut) {
        this.synthNextHop();
      }
      chL[i] = this.outL[this.outRead];
      if (chR) chR[i] = this.outR[this.outRead];
      this.outRead++;
    }
    return true;
  }
}

registerProcessor("wsola-player", WsolaProcessor);
`;

export class WsolaPlayer {
  private ctx: AudioContext;
  private node: AudioWorkletNode | null = null;
  private readyPromise: Promise<boolean> | null = null;
  private available = false;
  private loadedBuffer: AudioBuffer | null = null;

  constructor(ctx: AudioContext) {
    this.ctx = ctx;
  }

  async init(outputNode: AudioNode): Promise<boolean> {
    if (this.readyPromise) return this.readyPromise;
    this.readyPromise = (async () => {
      if (!this.ctx.audioWorklet) return false;
      try {
        const blob = new Blob([WSOLA_WORKLET_CODE], { type: "application/javascript" });
        const url = URL.createObjectURL(blob);
        try {
          await this.ctx.audioWorklet.addModule(url);
        } finally {
          URL.revokeObjectURL(url);
        }
        this.node = new AudioWorkletNode(this.ctx, "wsola-player", {
          numberOfInputs: 0,
          numberOfOutputs: 1,
          outputChannelCount: [2],
        });
        this.node.connect(outputNode);
        this.available = true;
        if (this.loadedBuffer) {
          this.uploadBuffer(this.loadedBuffer);
        }
        return true;
      } catch {
        this.available = false;
        return false;
      }
    })();
    return this.readyPromise;
  }

  isAvailable(): boolean {
    return this.available && this.node !== null;
  }

  setBuffer(buffer: AudioBuffer | null) {
    this.loadedBuffer = buffer;
    if (buffer && this.node) {
      this.uploadBuffer(buffer);
    } else if (!buffer && this.node) {
      this.node.port.postMessage({ type: "stop" });
    }
  }

  private uploadBuffer(buffer: AudioBuffer) {
    if (!this.node) return;
    const left = new Float32Array(buffer.getChannelData(0));
    const right = buffer.numberOfChannels > 1 ? new Float32Array(buffer.getChannelData(1)) : left;
    const transfers: Transferable[] = [left.buffer];
    if (right !== left) transfers.push(right.buffer);
    this.node.port.postMessage(
      {
        type: "buffer",
        left,
        right,
        sampleRate: buffer.sampleRate,
      },
      transfers
    );
  }

  start(startSec: number, delaySec: number, speed: number) {
    this.node?.port.postMessage({
      type: "start",
      startSec,
      delaySec,
      speed,
    });
  }

  setSpeed(speed: number) {
    this.node?.port.postMessage({ type: "speed", speed });
  }

  stop() {
    this.node?.port.postMessage({ type: "stop" });
  }
}
