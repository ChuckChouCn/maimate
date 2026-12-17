import {
  AudioManager,
  MainRenderer,
  TimingTimeline,
  getAvailableDifficulties,
  parseSimaiChart,
  prepareAudioEvents,
  type Chart,
  type ChartDifficulty,
  type MirrorMode,
  type PreparedAudioEvent,
} from "@lxns-network/maimai-chart-engine";
import { analyzeChart, countProgressAtMs, type ChartAnalysis } from "./analysis";
import { TaikoRhythmStrip, formatClock } from "./rhythmStrip";
import { WsolaPlayer } from "./wsolaPlayer";

type ListeningFocusMode = "normal" | "vocal" | "drum";

declare global {
  interface Window {
    AndroidBridge?: {
      onChartAnalysis?: (json: string) => void;
      onPlaybackState?: (json: string) => void;
      onAudioStatus?: (json: string) => void;
      onError?: (msg: string) => void;
      prepareNativeAudio?: (musicUrl: string) => boolean;
      nativeAudioPlay?: (targetSec: number, speed: number, volume: number) => void;
      nativeAudioPause?: () => void;
      nativeAudioSeek?: (targetSec: number) => void;
      nativeAudioSetSpeed?: (speed: number) => void;
      nativeAudioSetVolume?: (volume: number) => void;
      getNativeAudioPositionSec?: () => number;
    };
    ChartPlayer?: {
      load: (chartUrl: string, musicUrl: string, difficulty: number) => void;
      loadWithFallback: (
        chartUrl: string,
        musicUrl: string,
        difficulty: number,
        fallbackChartUrl?: string,
        fallbackMusicUrl?: string
      ) => void;
      loadChart: (chartUrl: string, difficulty: number) => void;
      loadAudio: (musicUrl: string) => void;
      reloadAudio: (musicUrl: string) => void;
      retryAudio: () => void;
      play: () => void;
      pause: () => void;
      togglePlay: () => void;
      seekBeat: (beat: number) => void;
      seekProgress: (progress: number) => void;
      stepMeasure: (delta: number) => void;
      stepNote: (delta: number) => void;
      setPlaybackSpeed: (speed: number) => void;
      setPreservePitch: (enabled: boolean) => void;
      setListeningFocus: (mode: ListeningFocusMode) => void;
      setHiSpeed: (hiSpeed: number) => void;
      setMirrorMode: (mode: MirrorMode) => void;
      setVolumes: (musicVol: number, answerVol: number, judgeVol: number) => void;
      setLoopRange: (startBeat: number | null, endBeat: number | null) => void;
    };
  }
}

const stageEl = document.getElementById("stage") as HTMLDivElement;
const chartCanvas = document.getElementById("chart-canvas") as HTMLCanvasElement;
const rhythmCanvas = document.getElementById("rhythm-canvas") as HTMLCanvasElement;
const loadingMask = document.getElementById("loading-mask") as HTMLDivElement;
const loadingText = document.getElementById("loading-text") as HTMLDivElement;
const hudBpm = document.getElementById("hud-bpm") as HTMLDivElement;
const hudBeat = document.getElementById("hud-beat") as HTMLDivElement;
const hudCombo = document.getElementById("hud-combo") as HTMLDivElement;
const hudBreak = document.getElementById("hud-break") as HTMLDivElement;
const hudBreakUnprot = document.getElementById("hud-break-unprot") as HTMLDivElement;
const zoomBtn = document.getElementById("zoom-btn") as HTMLButtonElement;

const renderer = new MainRenderer(chartCanvas, {
  sensorImagePath: "/assets/maimai/chart/sensor.webp",
  showStatistics: false,
});
renderer.setJudgmentLineDesign("simple");
renderer.setHiSpeed(6.5);
renderer.setHighlightExNotes(true);
renderer.setShowFireworks(true);
renderer.setShowHitEffect(true);

let chart: Chart | null = null;
let timeline: TimingTimeline | null = null;
let analysis: ChartAnalysis | null = null;
let audioEvents: PreparedAudioEvent[] = [];

let audioContext: AudioContext | null = null;
let audioManager: AudioManager | null = null;
let wsolaPlayer: WsolaPlayer | null = null;
let musicBuffer: AudioBuffer | null = null;
let musicSourceBus: GainNode | null = null;
let midGainNode: GainNode | null = null;
let sideGainNode: GainNode | null = null;
let hpfFilter: BiquadFilterNode | null = null;
let peakFilter: BiquadFilterNode | null = null;
let lpfFilter: BiquadFilterNode | null = null;
let musicGain: GainNode | null = null;
let sfxGain: GainNode | null = null;
let musicSource: AudioBufferSourceNode | null = null;

let isPlaying = false;
let currentBeats = 0;
let playbackSpeed = 1.0;
let preservePitch = true;
let focusMode: ListeningFocusMode = "normal";
let hiSpeed = 6.5;
let musicVolume = 0.85;
let answerVolume = 0.65;
let judgeVolume = 0.35;
let musicOffset = 0;
let loopStartBeat: number | null = null;
let loopEndBeat: number | null = null;

// Sync state
let ctxZeroTime: number | null = null;
let rafLastTs = 0;
let lastHudUpdateTs = 0;
let lastAudioScheduleTs = 0;
let wasPlayingBeforeScrub = false;
let loadGeneration = 0;
let currentMusicUrl: string | null = null;
let currentFallbackMusicUrl: string | null = null;
let cachedMusicUrl: string | null = null;
let cachedMusicBuffer: AudioBuffer | null = null;
let cachedUseNative = false;
let useNativeAudio = false;
let nativeStarted = false;
/** 原生播放器 seek 完成前先别让画面继续跑，避免 seek 结束后画面回跳。 */
let nativeStartWaitUntil = 0;
/** seek 等待期间暂停打击音调度，否则音效会比音乐提前。 */
let nativeClockHeld = false;
const MEDIA_CACHE_NAME = "maidazi-media-v1";

function applyFocusNodes() {
  if (!midGainNode || !sideGainNode || !hpfFilter || !peakFilter || !lpfFilter) return;
  if (focusMode === "vocal") {
    // Center Mid boost + Side attenuation + vocal presence band (190Hz ~ 6.5kHz)
    midGainNode.gain.value = 1.15;
    sideGainNode.gain.value = 0.2;
    hpfFilter.type = "highpass";
    hpfFilter.frequency.value = 190;
    hpfFilter.Q.value = 0.7;
    peakFilter.type = "peaking";
    peakFilter.frequency.value = 2400;
    peakFilter.Q.value = 0.9;
    peakFilter.gain.value = 4.5;
    lpfFilter.type = "lowpass";
    lpfFilter.frequency.value = 6500;
    lpfFilter.Q.value = 0.7;
  } else if (focusMode === "drum") {
    // Low-end drum skeleton (kick & bass) while attenuating noisy mids/highs
    midGainNode.gain.value = 1.05;
    sideGainNode.gain.value = 0.45;
    hpfFilter.type = "highpass";
    hpfFilter.frequency.value = 35;
    hpfFilter.Q.value = 0.7;
    peakFilter.type = "lowshelf";
    peakFilter.frequency.value = 135;
    peakFilter.gain.value = 5.0;
    lpfFilter.type = "lowpass";
    lpfFilter.frequency.value = 340;
    lpfFilter.Q.value = 0.8;
  } else {
    midGainNode.gain.value = 1.0;
    sideGainNode.gain.value = 1.0;
    hpfFilter.type = "highpass";
    hpfFilter.frequency.value = 12;
    hpfFilter.Q.value = 0.7;
    peakFilter.type = "peaking";
    peakFilter.frequency.value = 1000;
    peakFilter.gain.value = 0;
    lpfFilter.type = "lowpass";
    lpfFilter.frequency.value = 20000;
    lpfFilter.Q.value = 0.7;
  }
}

function ensureAudioContext(): AudioContext {
  if (!audioContext) {
    const Ctx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
    audioContext = new Ctx();

    musicGain = audioContext.createGain();
    musicGain.gain.value = musicVolume;
    musicGain.connect(audioContext.destination);

    // Mid/Side isolation matrix + BiquadFilter chain for Intensive Listening
    musicSourceBus = audioContext.createGain();
    musicSourceBus.gain.value = 1.0;

    const splitter = audioContext.createChannelSplitter(2);
    const merger = audioContext.createChannelMerger(2);

    const midSumL = audioContext.createGain();
    const midSumR = audioContext.createGain();
    midSumL.gain.value = 0.5;
    midSumR.gain.value = 0.5;
    midGainNode = audioContext.createGain();

    const sideSumL = audioContext.createGain();
    const sideSumR = audioContext.createGain();
    sideSumL.gain.value = 0.5;
    sideSumR.gain.value = -0.5;
    sideGainNode = audioContext.createGain();

    const sideInvert = audioContext.createGain();
    sideInvert.gain.value = -1.0;

    hpfFilter = audioContext.createBiquadFilter();
    peakFilter = audioContext.createBiquadFilter();
    lpfFilter = audioContext.createBiquadFilter();

    musicSourceBus.connect(splitter);
    splitter.connect(midSumL, 0);
    splitter.connect(midSumR, 1);
    midSumL.connect(midGainNode);
    midSumR.connect(midGainNode);

    splitter.connect(sideSumL, 0);
    splitter.connect(sideSumR, 1);
    sideSumL.connect(sideGainNode);
    sideSumR.connect(sideGainNode);

    // Reconstruct L = Mid + Side, R = Mid - Side
    midGainNode.connect(merger, 0, 0);
    midGainNode.connect(merger, 0, 1);
    sideGainNode.connect(merger, 0, 0);
    sideGainNode.connect(sideInvert);
    sideInvert.connect(merger, 0, 1);

    merger.connect(hpfFilter);
    hpfFilter.connect(peakFilter);
    peakFilter.connect(lpfFilter);
    lpfFilter.connect(musicGain);
    applyFocusNodes();

    sfxGain = audioContext.createGain();
    sfxGain.gain.value = 1.0;
    sfxGain.connect(audioContext.destination);

    audioManager = new AudioManager({
      audioContext,
      outputNode: sfxGain,
      initialVolume: answerVolume,
    });
    audioManager.setEnabled(true);
    audioManager.setJudgeVolume(judgeVolume);
    void audioManager.init().catch(() => {});

    wsolaPlayer = new WsolaPlayer(audioContext);
    void wsolaPlayer.init(musicSourceBus).then((ok) => {
      if (ok && musicBuffer) {
        wsolaPlayer?.setBuffer(musicBuffer);
      }
    });
  }
  if (audioContext.state === "suspended") {
    void audioContext.resume().catch(() => {});
  }
  return audioContext;
}

function stopMusicSource() {
  if (musicSource) {
    try {
      musicSource.onended = null;
      musicSource.stop();
      musicSource.disconnect();
    } catch {
      // ignore
    }
    musicSource = null;
  }
  wsolaPlayer?.stop();
  if (useNativeAudio) {
    window.AndroidBridge?.nativeAudioPause?.();
  }
  nativeStarted = false;
  nativeStartWaitUntil = 0;
  nativeClockHeld = false;
  ctxZeroTime = null;
}

function getLeadInMs(bpm: number): number {
  return (60000 * 4) / Math.max(1, bpm);
}

function musicSecondsFromBeats(beats: number): number {
  if (!chart || !timeline) return 0;
  const chartMs = timeline.msFromBeat(beats);
  const leadInMs = getLeadInMs(chart.bpm);
  const firstMs = chart.firstMs ?? 0;
  return (chartMs - leadInMs - musicOffset + firstMs) / 1000;
}

function beatsFromMusicSeconds(sec: number): number {
  if (!chart || !timeline) return 0;
  const leadInMs = getLeadInMs(chart.bpm);
  const firstMs = chart.firstMs ?? 0;
  const chartMs = sec * 1000 + leadInMs + musicOffset - firstMs;
  return timeline.beatFromMs(chartMs);
}

function startAudioPlaybackFrom(beat: number) {
  stopMusicSource();
  const ctx = ensureAudioContext();
  const ms = timeline ? timeline.msFromBeat(beat) : 0;
  audioManager?.reset(ms, true);
  lastAudioScheduleTs = 0;

  if (useNativeAudio) {
    ctxZeroTime = null;
    nativeClockHeld = false;
    const targetSec = musicSecondsFromBeats(beat);
    if (targetSec >= 0) {
      nativeStarted = true;
      nativeStartWaitUntil = performance.now() + 400;
      window.AndroidBridge?.nativeAudioPlay?.(targetSec, playbackSpeed, musicVolume);
    } else {
      nativeStarted = false;
      nativeStartWaitUntil = 0;
      window.AndroidBridge?.nativeAudioSeek?.(0);
      window.AndroidBridge?.nativeAudioPause?.();
    }
    return;
  }

  if (!musicBuffer || !musicSourceBus) {
    ctxZeroTime = null;
    return;
  }

  const targetSec = musicSecondsFromBeats(beat);
  const now = ctx.currentTime;
  const startLead = 0.04;
  const shouldUseWsola =
    preservePitch && Math.abs(playbackSpeed - 1.0) > 0.02 && wsolaPlayer?.isAvailable() === true;

  if (shouldUseWsola && wsolaPlayer) {
    if (targetSec < 0) {
      const delaySec = -targetSec / playbackSpeed + startLead;
      wsolaPlayer.start(0, delaySec, playbackSpeed);
      ctxZeroTime = now + delaySec;
    } else if (targetSec < musicBuffer.duration - 0.05) {
      wsolaPlayer.start(targetSec, startLead, playbackSpeed);
      ctxZeroTime = now + startLead - targetSec / playbackSpeed;
    } else {
      ctxZeroTime = null;
    }
    return;
  }

  const src = ctx.createBufferSource();
  src.buffer = musicBuffer;
  src.playbackRate.value = playbackSpeed;
  src.connect(musicSourceBus);

  if (targetSec < 0) {
    // Still inside 4-beat lead-in before MP3 starts
    const delaySec = -targetSec / playbackSpeed + startLead;
    src.start(now + delaySec, 0);
    ctxZeroTime = now + delaySec;
  } else if (targetSec < musicBuffer.duration - 0.05) {
    src.start(now + startLead, targetSec);
    ctxZeroTime = now + startLead - targetSec / playbackSpeed;
  } else {
    ctxZeroTime = null;
  }
  musicSource = src;
}

const strip = new TaikoRhythmStrip(rhythmCanvas, {
  onScrubStart: () => {
    wasPlayingBeforeScrub = isPlaying;
    if (isPlaying) pausePlayback(false);
  },
  onScrubMove: (beat) => {
    currentBeats = beat;
    renderCurrentFrame(true);
    emitPlaybackState(true);
  },
  onScrubEnd: (beat) => {
    currentBeats = beat;
    renderCurrentFrame(true);
    emitPlaybackState(true);
    if (wasPlayingBeforeScrub) {
      startPlayback();
    }
  },
});

const ZOOM_LEVELS = [1.0, 1.5, 2.0, 0.75];
let zoomIdx = 0;
zoomBtn.addEventListener("click", () => {
  zoomIdx = (zoomIdx + 1) % ZOOM_LEVELS.length;
  const z = ZOOM_LEVELS[zoomIdx];
  strip.setZoom(z);
  zoomBtn.textContent = `${z.toFixed(z % 1 === 0 ? 1 : 2)}x`;
  strip.render(currentBeats);
});

const stageWrapEl = stageEl.parentElement as HTMLDivElement;

function resizeCanvases() {
  const wrapRect = stageWrapEl.getBoundingClientRect();
  const size = Math.max(120, Math.floor(Math.min(wrapRect.width, wrapRect.height)));
  stageEl.style.width = `${size}px`;
  stageEl.style.height = `${size}px`;
  const dpr = Math.min(window.devicePixelRatio || 1, 2);
  renderer.resizeToSize(size, dpr);
  strip.resize();
  renderCurrentFrame(true);
}

const ro = new ResizeObserver(() => resizeCanvases());
ro.observe(stageWrapEl);
window.addEventListener("resize", () => resizeCanvases());

const hudCache = {
  bpm: "",
  beat: "",
  combo: "",
  break: "",
  breakUnprot: "",
};
const hudBreakUnprotSpan = hudBreakUnprot.querySelector("span");

function setHudText(key: keyof typeof hudCache, el: Element | null, text: string) {
  if (!el || hudCache[key] === text) return;
  hudCache[key] = text;
  el.textContent = text;
}

function updateHud(force = false) {
  if (!chart || !timeline || !analysis) return;
  const now = performance.now();
  if (!force && now - lastHudUpdateTs < 100) return;
  lastHudUpdateTs = now;
  const currentMs = timeline.msFromBeat(currentBeats);
  const liveBpm = timeline.bpmAtBeat(currentBeats);
  const divisor = timeline.divisorAtBeat(currentBeats);
  const measure = Math.floor(currentBeats / 4);
  const beatInMeasure = (currentBeats - measure * 4).toFixed(2);

  setHudText("bpm", hudBpm, `BPM: ${Math.round(liveBpm * 10) / 10}`);
  setHudText(
    "beat",
    hudBeat,
    `${measure}:${beatInMeasure} [1/${divisor}] · ${formatClock(
      musicSecondsFromBeats(currentBeats)
    )}`
  );

  const progress = countProgressAtMs(chart, currentMs);
  setHudText("combo", hudCombo, `连击: ${progress.comboHit} / ${analysis.totalCombo}`);
  setHudText("break", hudBreak, `BREAK: ${progress.breakHit} / ${analysis.counts.breakTotal}`);
  setHudText(
    "breakUnprot",
    hudBreakUnprotSpan,
    `BREAK: ${progress.unprotectedBreakHit} / ${analysis.counts.breakUnprotected}`
  );
}

function renderCurrentFrame(forceHud = false) {
  if (!chart) {
    renderer.clear();
    renderer.renderJudgmentLine();
    strip.render(0);
    return;
  }
  renderer.setIsPlaying(isPlaying);
  renderer.renderFrame(chart, currentBeats, 4);
  strip.render(currentBeats);
  updateHud(forceHud);
}

let lastEmitPlaying = false;
let lastEmitMeasure = -1;
let lastEmitProgressTs = 0;
const PLAYBACK_PROGRESS_EMIT_MS = 100;

function emitPlaybackState(force = false) {
  const measure = Math.floor(currentBeats / 4);
  const now = performance.now();
  const progressDue = isPlaying && now - lastEmitProgressTs >= PLAYBACK_PROGRESS_EMIT_MS;
  // 状态/小节变化立即回传；播放过程中只按 10Hz 更新时间轴进度，避免逐帧驱动 Compose 重组。
  if (
    !force &&
    isPlaying === lastEmitPlaying &&
    measure === lastEmitMeasure &&
    !progressDue
  ) {
    return;
  }
  lastEmitPlaying = isPlaying;
  lastEmitMeasure = measure;
  lastEmitProgressTs = now;
  const currentMs = timeline ? timeline.msFromBeat(currentBeats) : 0;
  const totalDurationMs = chart && timeline ? timeline.msFromBeat(chart.measures * 4) : 0;
  const payload = {
    isPlaying,
    currentBeats,
    currentMs,
    measure,
    totalBeats: chart ? chart.measures * 4 : 0,
    totalDurationMs,
    playbackSpeed,
    hiSpeed,
  };
  window.AndroidBridge?.onPlaybackState?.(JSON.stringify(payload));
}

let rafPending = false;

function scheduleTick() {
  if (rafPending || !isPlaying) return;
  rafPending = true;
  requestAnimationFrame(tick);
}

function startPlayback() {
  if (!chart || !timeline) return;
  if (loopStartBeat !== null && loopEndBeat !== null && loopEndBeat > loopStartBeat) {
    if (currentBeats < loopStartBeat || currentBeats >= loopEndBeat) {
      currentBeats = loopStartBeat;
    }
  } else if (currentBeats >= chart.measures * 4 - 0.5) {
    currentBeats = 0;
  }
  isPlaying = true;
  rafLastTs = performance.now();
  startAudioPlaybackFrom(currentBeats);
  scheduleTick();
  emitPlaybackState(true);
}

function pausePlayback(emit = true) {
  isPlaying = false;
  stopMusicSource();
  audioManager?.reset(timeline ? timeline.msFromBeat(currentBeats) : 0, true);
  renderCurrentFrame(true);
  if (emit) emitPlaybackState(true);
}

function seekToBeat(beat: number) {
  if (!chart || !timeline) return;
  const maxB = chart.measures * 4;
  currentBeats = Math.max(0, Math.min(maxB, beat));
  if (isPlaying) {
    startAudioPlaybackFrom(currentBeats);
  } else {
    audioManager?.reset(timeline.msFromBeat(currentBeats), true);
  }
  renderCurrentFrame(true);
  emitPlaybackState(true);
}

function tick(ts: number) {
  rafPending = false;
  if (!isPlaying || !chart || !timeline) return;
  scheduleTick();

  if (useNativeAudio) {
    const dtMs = Math.min(250, Math.max(0, ts - rafLastTs));
    if (!nativeStarted) {
      nativeClockHeld = false;
      const currentMs = timeline.msFromBeat(currentBeats) + dtMs * playbackSpeed;
      currentBeats = timeline.beatFromMs(currentMs);
      const sec = musicSecondsFromBeats(currentBeats);
      if (sec >= 0) {
        nativeStarted = true;
        nativeStartWaitUntil = performance.now() + 400;
        window.AndroidBridge?.nativeAudioPlay?.(sec, playbackSpeed, musicVolume);
      }
    } else {
      const nativeSec = window.AndroidBridge?.getNativeAudioPositionSec?.() ?? -1;
      if (nativeSec >= 0) {
        currentBeats = Math.max(0, beatsFromMusicSeconds(nativeSec));
        nativeStartWaitUntil = 0;
        nativeClockHeld = false;
      } else if (performance.now() < nativeStartWaitUntil) {
        // 原生 seek 还没完成：先停在目标拍，等播放器真正开始后再接管时钟。
        nativeClockHeld = true;
      } else {
        nativeClockHeld = false;
        const currentMs = timeline.msFromBeat(currentBeats) + dtMs * playbackSpeed;
        currentBeats = timeline.beatFromMs(currentMs);
      }
    }
  } else if (ctxZeroTime !== null && audioContext && musicBuffer) {
    const musicSec = (audioContext.currentTime - ctxZeroTime) * playbackSpeed;
    currentBeats = Math.max(0, beatsFromMusicSeconds(musicSec));
  } else {
    const dtMs = Math.min(250, Math.max(0, ts - rafLastTs));
    const currentMs = timeline.msFromBeat(currentBeats) + dtMs * playbackSpeed;
    currentBeats = timeline.beatFromMs(currentMs);
  }
  rafLastTs = ts;

  const currentMs = timeline.msFromBeat(currentBeats);
  if (!nativeClockHeld && audioManager && audioEvents.length > 0 && ts - lastAudioScheduleTs >= 33) {
    lastAudioScheduleTs = ts;
    audioManager.schedule(audioEvents, currentMs, playbackSpeed);
  }

  // AB Loop check
  if (loopStartBeat !== null && loopEndBeat !== null && loopEndBeat > loopStartBeat + 0.25) {
    if (currentBeats >= loopEndBeat) {
      seekToBeat(loopStartBeat);
      return;
    }
  }

  const maxBeat = chart.measures * 4;
  if (currentBeats >= maxBeat) {
    currentBeats = maxBeat;
    pausePlayback(true);
    return;
  }

  renderCurrentFrame();
  emitPlaybackState(false);
}

// rAF 只在播放时运行，暂停时不再每帧唤醒 WebView。

async function decodeAudioWithTimeout(
  ctx: AudioContext,
  arr: ArrayBuffer,
  timeoutMs = 20000
): Promise<AudioBuffer> {
  return await new Promise<AudioBuffer>((resolve, reject) => {
    let settled = false;
    const timer = window.setTimeout(() => {
      if (!settled) {
        settled = true;
        reject(new Error("音频解码超时"));
      }
    }, timeoutMs);
    ctx.decodeAudioData(arr).then(
      (decoded) => {
        if (!settled) {
          settled = true;
          window.clearTimeout(timer);
          resolve(decoded);
        }
      },
      (err) => {
        if (!settled) {
          settled = true;
          window.clearTimeout(timer);
          reject(err instanceof Error ? err : new Error(String(err)));
        }
      }
    );
  });
}

function extractAudioEnvelope(buffer: AudioBuffer, bucketsPerSec = 100): Float32Array {
  const ch = buffer.getChannelData(0);
  const totalBuckets = Math.max(1, Math.ceil(buffer.duration * bucketsPerSec));
  const out = new Float32Array(totalBuckets);
  const samplesPerBucket = Math.max(1, Math.floor(buffer.sampleRate / bucketsPerSec));
  let maxPeak = 0.001;
  for (let b = 0; b < totalBuckets; b++) {
    const start = b * samplesPerBucket;
    const end = Math.min(ch.length, start + samplesPerBucket);
    let peak = 0;
    for (let i = start; i < end; i += 4) {
      const a = Math.abs(ch[i]);
      if (a > peak) peak = a;
    }
    out[b] = peak;
    if (peak > maxPeak) maxPeak = peak;
  }
  const inv = 1 / maxPeak;
  for (let b = 0; b < totalBuckets; b++) {
    out[b] = Math.min(1, out[b] * inv);
  }
  return out;
}

function attachMusicBuffer(decoded: AudioBuffer) {
  musicBuffer = decoded;
  wsolaPlayer?.setBuffer(decoded);
  const peaks = extractAudioEnvelope(decoded, 100);
  strip.setAudioEnvelope(peaks, 100, musicSecondsFromBeats);
  renderCurrentFrame(true);
}

async function openMediaCache(): Promise<Cache | null> {
  try {
    if ("caches" in window) {
      return await window.caches.open(MEDIA_CACHE_NAME);
    }
  } catch {
    // ignore
  }
  return null;
}

async function fetchWithTimeout(
  url: string,
  init: RequestInit | undefined,
  timeoutMs: number
): Promise<Response> {
  const controller = new AbortController();
  const timer = window.setTimeout(() => controller.abort(), timeoutMs);
  try {
    return await fetch(url, { ...(init ?? {}), signal: controller.signal });
  } finally {
    window.clearTimeout(timer);
  }
}

async function fetchTextWithCacheAndFallback(primaryUrl: string, fallbackUrl?: string | null): Promise<string> {
  const cache = await openMediaCache();
  if (cache) {
    try {
      const hit = await cache.match(primaryUrl);
      if (hit && hit.ok) {
        return await hit.text();
      }
    } catch {
      // ignore
    }
  }

  let primaryError: unknown = null;
  try {
    const resp = fallbackUrl && fallbackUrl !== primaryUrl
      ? await fetchWithTimeout(primaryUrl, undefined, 6000)
      : await fetch(primaryUrl);
    if (resp.ok) {
      const text = await resp.text();
      if (cache && text.length > 0) {
        void cache.put(primaryUrl, new Response(text, { headers: { "Content-Type": "text/plain; charset=utf-8" } })).catch(() => {});
      }
      return text;
    }
    if (resp.status >= 400 && resp.status < 500) {
      throw new Error(`谱面加载失败 (HTTP ${resp.status})`);
    }
    primaryError = new Error(`HTTP ${resp.status}`);
  } catch (err) {
    if (err instanceof Error && err.message.startsWith("谱面加载失败 (HTTP 4")) {
      throw err;
    }
    primaryError = err;
  }

  if (fallbackUrl && fallbackUrl !== primaryUrl) {
    const fbResp = await fetch(fallbackUrl, { cache: "no-store" });
    if (!fbResp.ok) {
      const detail = await fbResp.text().catch(() => "");
      throw new Error(detail ? `谱面加载失败 (${detail})` : `谱面加载失败 (HTTP ${fbResp.status})`);
    }
    const text = await fbResp.text();
    if (cache && text.length > 0) {
      void cache.put(primaryUrl, new Response(text, { headers: { "Content-Type": "text/plain; charset=utf-8" } })).catch(() => {});
    }
    return text;
  }

  const msg = primaryError instanceof Error ? primaryError.message : String(primaryError ?? "未知错误");
  throw new Error(`谱面加载失败 (${msg})`);
}

async function fetchMusicBufferWithProgress(
  primaryUrl: string,
  fallbackUrl: string | null | undefined,
  gen: number
): Promise<ArrayBuffer> {
  const cache = await openMediaCache();
  if (cache) {
    try {
      const hit = await cache.match(primaryUrl);
      if (hit && hit.ok) {
        return await hit.arrayBuffer();
      }
    } catch {
      // ignore
    }
  }

  const emitProgress = (received: number, total: number, kbps: number) => {
    if (gen !== loadGeneration) return;
    const speedSuffix = kbps > 0 ? ` · ${kbps}K/s` : "";
    let label = "缓冲中…";
    if (total > 0) {
      const pct = Math.min(99, Math.max(0, Math.floor((received * 100) / total)));
      label = `缓冲 ${pct}%${speedSuffix}`;
    } else if (received > 0) {
      label = `缓冲 ${Math.floor(received / 1024)}KB${speedSuffix}`;
    }
    window.AndroidBridge?.onAudioStatus?.(
      JSON.stringify({ status: "loading", progressLabel: label })
    );
  };

  const readStreaming = async (resp: Response): Promise<ArrayBuffer> => {
    const total = Number(resp.headers.get("content-length") || "0") || 0;
    if (!resp.body) {
      return await resp.arrayBuffer();
    }
    const reader = resp.body.getReader();
    const chunks: Uint8Array[] = [];
    let received = 0;
    let lastEmitMs = 0;
    let speedStartMs = performance.now();
    let speedStartBytes = 0;
    let currentKbps = 0;

    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      if (gen !== loadGeneration) {
        try {
          await reader.cancel();
        } catch {
          // ignore
        }
        throw new Error("cancelled");
      }
      if (value && value.byteLength > 0) {
        chunks.push(value);
        received += value.byteLength;
        const now = performance.now();
        const dt = now - speedStartMs;
        if (dt >= 700) {
          currentKbps = Math.round(((received - speedStartBytes) * 1000) / (dt * 1024));
          speedStartMs = now;
          speedStartBytes = received;
        }
        if (now - lastEmitMs >= 150) {
          lastEmitMs = now;
          emitProgress(received, total, currentKbps);
        }
      }
    }

    const merged = new Uint8Array(received);
    let offset = 0;
    for (const c of chunks) {
      merged.set(c, offset);
      offset += c.byteLength;
    }
    if (cache && merged.byteLength > 0) {
      void cache
        .put(primaryUrl, new Response(merged, { headers: { "Content-Type": "audio/mpeg" } }))
        .catch(() => {});
    }
    return merged.buffer;
  };

  let primaryError: unknown = null;
  try {
    emitProgress(0, 0, 0);
    const resp = fallbackUrl && fallbackUrl !== primaryUrl
      ? await fetchWithTimeout(primaryUrl, undefined, 6000)
      : await fetch(primaryUrl);
    if (resp.ok) {
      return await readStreaming(resp);
    }
    if (resp.status >= 400 && resp.status < 500) {
      throw new Error(`音频 HTTP ${resp.status}`);
    }
    primaryError = new Error(`HTTP ${resp.status}`);
  } catch (err) {
    if (err instanceof Error && (err.message === "cancelled" || err.message.startsWith("音频 HTTP 4"))) {
      throw err;
    }
    primaryError = err;
  }

  if (fallbackUrl && fallbackUrl !== primaryUrl) {
    window.AndroidBridge?.onAudioStatus?.(
      JSON.stringify({ status: "loading", progressLabel: "切换通道…" })
    );
    const fbResp = await fetch(fallbackUrl, { cache: "no-store" });
    if (!fbResp.ok) {
      const detail = await fbResp.text().catch(() => "");
      throw new Error(detail ? `音频 ${detail}` : `音频 HTTP ${fbResp.status}`);
    }
    const buf = await fbResp.arrayBuffer();
    if (cache && buf.byteLength > 0) {
      void cache
        .put(primaryUrl, new Response(buf, { headers: { "Content-Type": "audio/mpeg" } }))
        .catch(() => {});
    }
    return buf;
  }

  const msg = primaryError instanceof Error ? primaryError.message : String(primaryError ?? "未知错误");
  throw new Error(`音频加载失败 (${msg})`);
}

async function loadMusicBuffer(musicUrl: string, fallbackMusicUrl: string | null | undefined, gen: number) {
  currentMusicUrl = musicUrl;
  currentFallbackMusicUrl = fallbackMusicUrl ?? null;
  if (cachedMusicUrl === musicUrl && (cachedMusicBuffer || cachedUseNative)) {
    useNativeAudio = cachedUseNative;
    if (cachedMusicBuffer) {
      attachMusicBuffer(cachedMusicBuffer);
    } else {
      musicBuffer = null;
      strip.setAudioEnvelope(null, 100, null);
    }
    window.AndroidBridge?.onAudioStatus?.(
      JSON.stringify({
        status: "ready",
        durationMs: cachedMusicBuffer ? Math.round(cachedMusicBuffer.duration * 1000) : 0,
      })
    );
    if (isPlaying) {
      startAudioPlaybackFrom(currentBeats);
    }
    return;
  }

  window.AndroidBridge?.onAudioStatus?.(JSON.stringify({ status: "loading", progressLabel: "缓冲中…" }));
  const ctx = ensureAudioContext();
  try {
    const arr = await fetchMusicBufferWithProgress(musicUrl, fallbackMusicUrl, gen);
    if (gen !== loadGeneration) return;
    window.AndroidBridge?.onAudioStatus?.(JSON.stringify({ status: "decoding", progressLabel: "解码中…" }));
    const decoded = await decodeAudioWithTimeout(ctx, arr, 8000);
    if (gen !== loadGeneration) return;
    cachedMusicUrl = musicUrl;
    cachedMusicBuffer = decoded;
    cachedUseNative = false;
    useNativeAudio = false;
    attachMusicBuffer(decoded);
    window.AndroidBridge?.onAudioStatus?.(
      JSON.stringify({ status: "ready", durationMs: Math.round(decoded.duration * 1000) })
    );
    if (isPlaying) {
      startAudioPlaybackFrom(currentBeats);
    }
  } catch (audioErr) {
    if (gen !== loadGeneration) return;
    if (audioErr instanceof Error && audioErr.message === "cancelled") return;
    if (window.AndroidBridge?.prepareNativeAudio?.(musicUrl)) {
      cachedMusicUrl = musicUrl;
      cachedMusicBuffer = null;
      cachedUseNative = true;
      useNativeAudio = true;
      musicBuffer = null;
      window.AndroidBridge?.onAudioStatus?.(JSON.stringify({ status: "ready", mode: "native" }));
      if (isPlaying) {
        startAudioPlaybackFrom(currentBeats);
      }
      return;
    }
    const msg = audioErr instanceof Error ? audioErr.message : String(audioErr);
    window.AndroidBridge?.onAudioStatus?.(JSON.stringify({ status: "error", message: msg }));
  }
}

async function loadChartAndAudio(
  chartUrl: string,
  musicUrl: string,
  difficultyZeroBased: number,
  fallbackChartUrl?: string,
  fallbackMusicUrl?: string
) {
  const gen = ++loadGeneration;
  currentMusicUrl = musicUrl || null;
  currentFallbackMusicUrl = fallbackMusicUrl ?? null;
  pausePlayback(false);
  chart = null;
  timeline = null;
  analysis = null;
  audioEvents = [];
  musicBuffer = null;
  strip.setAudioEnvelope(null, 100, null);
  strip.setTimeMapper(null);
  strip.setRhythmRuns([]);
  strip.setRhythmSingles([]);
  strip.setRhythmGaps([]);
  useNativeAudio = false;
  currentBeats = 0;

  loadingMask.classList.remove("hidden");
  loadingText.textContent = "正在加载谱面…";
  renderCurrentFrame();

  try {
    const simaiText = await fetchTextWithCacheAndFallback(chartUrl, fallbackChartUrl);
    if (gen !== loadGeneration) return;

    const available = getAvailableDifficulties(simaiText);
    const requestedDiff = (difficultyZeroBased + 2) as ChartDifficulty;
    const availList = (Object.keys(available).map(Number) as ChartDifficulty[]).sort((a, b) => b - a);
    const diffToUse = available[requestedDiff] ? requestedDiff : availList[0];
    if (!diffToUse) {
      throw new Error("该曲目暂无可预览的 Simai 谱面数据");
    }

    const parsed = parseSimaiChart(simaiText, diffToUse);
    if (gen !== loadGeneration) return;

    const tl = TimingTimeline.fromChart(parsed);
    chart = parsed;
    timeline = tl;
    audioEvents = prepareAudioEvents(parsed.notes);
    analysis = analyzeChart(parsed, tl, simaiText, diffToUse);
    strip.setChart(parsed, tl);
    strip.setTimeMapper(musicSecondsFromBeats);
    strip.setRhythmRuns(analysis.rhythmRuns);
    strip.setRhythmSingles(analysis.rhythmSingles);
    strip.setRhythmGaps(analysis.rhythmGaps);

    // Position right before the first note so notes are immediately visible on circle & strip
    const firstNote = parsed.notes
      .slice()
      .sort((a, b) => a.timing - b.timing)
      .find((n) => n.timing >= 4);
    currentBeats = firstNote ? Math.max(0, firstNote.timing - 1.5) : 0;

    loadingMask.classList.add("hidden");
    resizeCanvases();
    requestAnimationFrame(() => resizeCanvases());
    setTimeout(() => resizeCanvases(), 60);
    emitPlaybackState(true);
    window.AndroidBridge?.onChartAnalysis?.(JSON.stringify(analysis));

    if (musicUrl) {
      await loadMusicBuffer(musicUrl, fallbackMusicUrl, gen);
    }
  } catch (err) {
    if (gen !== loadGeneration) return;
    const msg = err instanceof Error ? err.message : String(err);
    loadingText.textContent = msg;
    window.AndroidBridge?.onAudioStatus?.(JSON.stringify({ status: "idle" }));
    window.AndroidBridge?.onError?.(msg);
  }
}

window.ChartPlayer = {
  load: (chartUrl, musicUrl, difficulty) => {
    void loadChartAndAudio(chartUrl, musicUrl, difficulty);
  },
  loadWithFallback: (chartUrl, musicUrl, difficulty, fallbackChartUrl, fallbackMusicUrl) => {
    void loadChartAndAudio(chartUrl, musicUrl, difficulty, fallbackChartUrl, fallbackMusicUrl);
  },
  loadChart: (chartUrl, difficulty) => {
    void loadChartAndAudio(chartUrl, "", difficulty);
  },
  loadAudio: (musicUrl) => {
    void loadMusicBuffer(musicUrl, currentFallbackMusicUrl, loadGeneration);
  },
  reloadAudio: (musicUrl) => {
    if (cachedMusicUrl === musicUrl) {
      cachedMusicUrl = null;
      cachedMusicBuffer = null;
      cachedUseNative = false;
    }
    void openMediaCache()
      .then((c) => c?.delete(musicUrl))
      .catch(() => {})
      .finally(() => {
        void loadMusicBuffer(musicUrl, currentFallbackMusicUrl, loadGeneration);
      });
  },
  retryAudio: () => {
    if (currentMusicUrl && chart) {
      void loadMusicBuffer(currentMusicUrl, currentFallbackMusicUrl, loadGeneration);
    }
  },
  play: () => startPlayback(),
  pause: () => pausePlayback(true),
  togglePlay: () => {
    if (isPlaying) pausePlayback(true);
    else startPlayback();
  },
  seekBeat: (beat) => seekToBeat(beat),
  seekProgress: (progress) => {
    if (!chart || !timeline) return;
    const maxMs = timeline.msFromBeat(chart.measures * 4);
    const clamped = Math.max(0, Math.min(1, progress));
    seekToBeat(timeline.beatFromMs(maxMs * clamped));
  },
  stepMeasure: (delta) => {
    if (!chart) return;
    const currM = Math.floor(currentBeats / 4);
    const targetM = Math.max(0, Math.min(chart.measures - 1, currM + delta));
    seekToBeat(targetM * 4);
  },
  stepNote: (delta) => {
    if (!chart) return;
    const nextBeat = strip.stepNoteGroupBeat(currentBeats, delta);
    if (nextBeat !== null) {
      seekToBeat(nextBeat);
    }
  },
  setPlaybackSpeed: (speed) => {
    const clamped = Math.max(0.25, Math.min(2.0, speed));
    if (Math.abs(clamped - playbackSpeed) < 0.001) return;
    playbackSpeed = clamped;
    renderer.setPlaybackSpeed(playbackSpeed);
    if (useNativeAudio) {
      window.AndroidBridge?.nativeAudioSetSpeed?.(playbackSpeed);
    } else if (isPlaying) {
      startAudioPlaybackFrom(currentBeats);
    }
    emitPlaybackState(true);
  },
  setPreservePitch: (enabled) => {
    preservePitch = Boolean(enabled);
    if (!useNativeAudio && isPlaying) {
      startAudioPlaybackFrom(currentBeats);
    }
  },
  setListeningFocus: (mode) => {
    focusMode = mode === "vocal" || mode === "drum" ? mode : "normal";
    applyFocusNodes();
  },
  setHiSpeed: (hs) => {
    hiSpeed = Math.max(3.0, Math.min(9.5, hs));
    renderer.setHiSpeed(hiSpeed);
    renderCurrentFrame(true);
    emitPlaybackState(true);
  },
  setMirrorMode: (mode) => {
    renderer.setMirrorMode(mode);
    renderCurrentFrame(true);
  },
  setVolumes: (musicVol, answerVol, judgeVol) => {
    musicVolume = Math.max(0, Math.min(1, musicVol));
    answerVolume = Math.max(0, Math.min(1, answerVol));
    judgeVolume = Math.max(0, Math.min(1, judgeVol));
    if (musicGain) musicGain.gain.value = musicVolume;
    if (useNativeAudio) {
      window.AndroidBridge?.nativeAudioSetVolume?.(musicVolume);
    }
    audioManager?.setVolume(answerVolume);
    audioManager?.setJudgeVolume(judgeVolume);
  },
  setLoopRange: (startBeat, endBeat) => {
    loopStartBeat = startBeat;
    loopEndBeat = endBeat;
    strip.setLoopRange(startBeat, endBeat);
    renderCurrentFrame(true);
  },
};

// Support query params for standalone testing
const params = new URLSearchParams(window.location.search);
const qChart = params.get("chartUrl");
const qMusic = params.get("musicUrl");
const qDiff = Number(params.get("difficulty") ?? "3");
if (qChart && qMusic) {
  void loadChartAndAudio(qChart, qMusic, qDiff);
}
