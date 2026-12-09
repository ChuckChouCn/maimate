package com.maimai.favpoc.data

import android.content.Context
import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import com.maimai.favpoc.LogBus
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicLongArray
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

data class ChartCountsData(
    val tap: Int,
    val hold: Int,
    val slide: Int,
    val touch: Int,
    val touchHold: Int,
    val simultaneous: Int,
    val exTotal: Int,
    val breakTotal: Int,
    val breakUnprotected: Int,
)

data class SubdivisionStatData(
    val label: String,
    val count: Int,
    val ratio: Double,
)

data class MeasureDensityData(
    val measure: Int,
    val startBeat: Double,
    val endBeat: Double,
    val startMs: Double,
    val endMs: Double,
    val count: Int,
    val nps: Double,
    val breakCount: Int,
    val unprotectedBreakCount: Int,
    val dominantSubdiv: String,
)

data class PeakSectionData(
    val startMeasure: Int,
    val endMeasure: Int,
    val startBeat: Double,
    val endBeat: Double,
    val peakNps: Double,
    val avgNps: Double,
    val noteCount: Int,
    val breakCount: Int,
)

data class BpmChangeData(
    val measure: Int,
    val beat: Double,
    val bpm: Double,
)

data class ChartAnalysisData(
    val title: String,
    val artist: String,
    val designer: String,
    val bpm: Double,
    val measures: Int,
    val totalDurationMs: Double,
    val totalCombo: Int,
    val counts: ChartCountsData,
    val bpmChanges: List<BpmChangeData>,
    val subdivisions: List<SubdivisionStatData>,
    val measureDensities: List<MeasureDensityData>,
    val peakSections: List<PeakSectionData>,
    val patterns: List<String>,
    val rawInote: String,
)

data class PlaybackStateData(
    val isPlaying: Boolean = false,
    val currentBeats: Double = 0.0,
    val currentMs: Double = 0.0,
    val measure: Int = 0,
    val totalBeats: Double = 0.0,
    val totalDurationMs: Double = 0.0,
    val playbackSpeed: Double = 1.0,
    val hiSpeed: Double = 6.5,
)

fun parseChartAnalysisJson(raw: String): ChartAnalysisData? = runCatching {
    val obj = JSONObject(raw)
    val c = obj.getJSONObject("counts")
    val counts = ChartCountsData(
        tap = c.optInt("tap"),
        hold = c.optInt("hold"),
        slide = c.optInt("slide"),
        touch = c.optInt("touch"),
        touchHold = c.optInt("touchHold"),
        simultaneous = c.optInt("simultaneous"),
        exTotal = c.optInt("exTotal"),
        breakTotal = c.optInt("breakTotal"),
        breakUnprotected = c.optInt("breakUnprotected"),
    )

    val bpmArr = obj.optJSONArray("bpmChanges")
    val bpmChanges = buildList {
        if (bpmArr != null) {
            for (i in 0 until bpmArr.length()) {
                val b = bpmArr.optJSONObject(i) ?: continue
                add(BpmChangeData(b.optInt("measure"), b.optDouble("beat"), b.optDouble("bpm")))
            }
        }
    }

    val subArr = obj.optJSONArray("subdivisions")
    val subdivisions = buildList {
        if (subArr != null) {
            for (i in 0 until subArr.length()) {
                val s = subArr.optJSONObject(i) ?: continue
                add(SubdivisionStatData(s.optString("label"), s.optInt("count"), s.optDouble("ratio")))
            }
        }
    }

    val measArr = obj.optJSONArray("measureDensities")
    val measureDensities = buildList {
        if (measArr != null) {
            for (i in 0 until measArr.length()) {
                val m = measArr.optJSONObject(i) ?: continue
                add(
                    MeasureDensityData(
                        measure = m.optInt("measure"),
                        startBeat = m.optDouble("startBeat"),
                        endBeat = m.optDouble("endBeat"),
                        startMs = m.optDouble("startMs"),
                        endMs = m.optDouble("endMs"),
                        count = m.optInt("count"),
                        nps = m.optDouble("nps"),
                        breakCount = m.optInt("breakCount"),
                        unprotectedBreakCount = m.optInt("unprotectedBreakCount"),
                        dominantSubdiv = m.optString("dominantSubdiv"),
                    ),
                )
            }
        }
    }

    val peakArr = obj.optJSONArray("peakSections")
    val peakSections = buildList {
        if (peakArr != null) {
            for (i in 0 until peakArr.length()) {
                val p = peakArr.optJSONObject(i) ?: continue
                add(
                    PeakSectionData(
                        startMeasure = p.optInt("startMeasure"),
                        endMeasure = p.optInt("endMeasure"),
                        startBeat = p.optDouble("startBeat"),
                        endBeat = p.optDouble("endBeat"),
                        peakNps = p.optDouble("peakNps"),
                        avgNps = p.optDouble("avgNps"),
                        noteCount = p.optInt("noteCount"),
                        breakCount = p.optInt("breakCount"),
                    ),
                )
            }
        }
    }

    val patArr = obj.optJSONArray("patterns")
    val patterns = buildList {
        if (patArr != null) {
            for (i in 0 until patArr.length()) {
                val text = patArr.optString(i)
                if (text.isNotBlank()) add(text)
            }
        }
    }

    ChartAnalysisData(
        title = obj.optString("title"),
        artist = obj.optString("artist"),
        designer = obj.optString("designer"),
        bpm = obj.optDouble("bpm"),
        measures = obj.optInt("measures"),
        totalDurationMs = obj.optDouble("totalDurationMs"),
        totalCombo = obj.optInt("totalCombo"),
        counts = counts,
        bpmChanges = bpmChanges,
        subdivisions = subdivisions,
        measureDensities = measureDensities,
        peakSections = peakSections,
        patterns = patterns,
        rawInote = obj.optString("rawInote"),
    )
}.getOrNull()

fun parsePlaybackStateJson(raw: String): PlaybackStateData? = runCatching {
    val obj = JSONObject(raw)
    PlaybackStateData(
        isPlaying = obj.optBoolean("isPlaying"),
        currentBeats = obj.optDouble("currentBeats", 0.0),
        currentMs = obj.optDouble("currentMs", 0.0),
        measure = obj.optInt("measure", 0),
        totalBeats = obj.optDouble("totalBeats", 0.0),
        totalDurationMs = obj.optDouble("totalDurationMs", 0.0),
        playbackSpeed = obj.optDouble("playbackSpeed", 1.0),
        hiSpeed = obj.optDouble("hiSpeed", 6.5),
    )
}.getOrNull()

object ChartPreviewAssets {
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    private const val CDN_HOST = "assets2.lxns.net"
    private const val CDN_BASE = "https://$CDN_HOST/maimai"

    // AstroDX community archive: static MP3 mirrors keyed by version/chart. The baked seed map
    // makes today's catalog work offline; specs.json is fetched lazily only for songs the seed
    // does not know yet, so app updates never require regenerating the map by hand.
    private const val ADX_SPECS_URL = "https://adxdls.saop.cc/charts/specs.json"
    private const val ADX_SEED_ASSET = "seed/adx_audio.json"
    private const val ADX_SPECS_TTL_MS = 3L * 24 * 60 * 60 * 1000
    private const val ADX_MAX_SOURCE_TRIES = 2
    private const val ADX_SOURCE_STALL_MS = 15_000L
    // On networks where every mirror is blocked, don't pay the probe delay on every song.
    private const val ADX_PROBE_BACKOFF_MS = 5 * 60_000L

    private val DEFAULT_ADX_MIRRORS = listOf(
        "https://astrodx-charts.saop.cc",
        "https://astrodx-charts-b2.saop.cc",
        "https://astrodx-charts-alice.saop.cc",
        "https://astrodx-charts-wmc.saop.cc",
        "https://astrodx-charts-g510.saop.cc",
    )

    private val dohClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .build()

    private val dnsCache = ConcurrentHashMap<String, Pair<Long, List<InetAddress>>>()
    private val dnsLocks = ConcurrentHashMap<String, Any>()
    @Volatile
    private var sysDnsFailedUntilMs = 0L

    // Cache-first IPv4 DNS that races AliDNS/DNSPod DoH against system DNS so broken/stalled
    // mobile or Wi-Fi resolvers never block downloads before falling back to DoH.
    private val resilientDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val now0 = System.currentTimeMillis()
            dnsCache[hostname]?.let { (ts, addrs) ->
                if (now0 - ts < 3 * 60_000L && addrs.isNotEmpty()) return addrs
            }

            synchronized(dnsLocks.computeIfAbsent(hostname) { Any() }) {
                val now = System.currentTimeMillis()
                dnsCache[hostname]?.let { (ts, addrs) ->
                    if (now - ts < 3 * 60_000L && addrs.isNotEmpty()) return addrs
                }

                if (now < sysDnsFailedUntilMs) {
                    val dohOnly = resolveViaDoh(hostname)
                    if (dohOnly.isNotEmpty()) {
                        dnsCache[hostname] = now to dohOnly
                        return dohOnly
                    }
                }

                val sysLatch = CountDownLatch(1)
                val dohLatch = CountDownLatch(1)
                val sysIpv4 = AtomicReference<List<InetAddress>>(emptyList())
                val dohResult = AtomicReference<List<InetAddress>>(emptyList())
                val sysFallback = AtomicReference<List<InetAddress>>(emptyList())

                thread(isDaemon = true, name = "dns-sys-$hostname") {
                    try {
                        val sysAddrs = runCatching { Dns.SYSTEM.lookup(hostname) }.getOrNull().orEmpty()
                        val v4 = sysAddrs.filterIsInstance<Inet4Address>()
                        if (v4.isNotEmpty()) {
                            sysIpv4.set(v4)
                        } else {
                            sysDnsFailedUntilMs = System.currentTimeMillis() + 5 * 60_000L
                            if (sysAddrs.isNotEmpty()) sysFallback.set(sysAddrs)
                        }
                    } finally {
                        sysLatch.countDown()
                    }
                }
                thread(isDaemon = true, name = "dns-doh-$hostname") {
                    try {
                        val dohAddrs = resolveViaDoh(hostname)
                        if (dohAddrs.isNotEmpty()) dohResult.set(dohAddrs)
                    } finally {
                        dohLatch.countDown()
                    }
                }

                // Carrier resolvers usually return the nearest CDN edge (EDNS subnet), so prefer
                // their IPv4 answer; DoH is the fallback when the resolver is broken or slow.
                runCatching { sysLatch.await(2_000, TimeUnit.MILLISECONDS) }
                sysIpv4.get().takeIf { it.isNotEmpty() }?.let { resolved ->
                    dnsCache[hostname] = System.currentTimeMillis() to resolved
                    return resolved
                }
                runCatching { dohLatch.await(900, TimeUnit.MILLISECONDS) }
                dohResult.get().takeIf { it.isNotEmpty() }?.let { resolved ->
                    dnsCache[hostname] = System.currentTimeMillis() to resolved
                    return resolved
                }
                runCatching { sysLatch.await(700, TimeUnit.MILLISECONDS) }
                sysIpv4.get().takeIf { it.isNotEmpty() }?.let { resolved ->
                    dnsCache[hostname] = System.currentTimeMillis() to resolved
                    return resolved
                }
                runCatching { dohLatch.await(2_500, TimeUnit.MILLISECONDS) }
                dohResult.get().takeIf { it.isNotEmpty() }?.let { resolved ->
                    dnsCache[hostname] = System.currentTimeMillis() to resolved
                    return resolved
                }

                val dohRetry = resolveViaDoh(hostname)
                if (dohRetry.isNotEmpty()) {
                    dnsCache[hostname] = System.currentTimeMillis() to dohRetry
                    return dohRetry
                }
                sysFallback.get().takeIf { it.isNotEmpty() }?.let { return it }
                dnsCache[hostname]?.second?.takeIf { it.isNotEmpty() }?.let { return it }
                throw UnknownHostException("Unable to resolve host \"$hostname\"")
            }
        }

        private fun resolveViaDoh(hostname: String): List<InetAddress> {
            val endpoints = listOf(
                "https://223.5.5.5/resolve?name=$hostname&type=A",
                "https://1.12.12.12/resolve?name=$hostname&type=A",
            )
            for (url in endpoints) {
                val list = runCatching {
                    val req = Request.Builder().url(url).get().build()
                    dohClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use emptyList()
                        val body = resp.body?.string().orEmpty()
                        val arr = JSONObject(body).optJSONArray("Answer") ?: return@use emptyList()
                        buildList {
                            for (i in 0 until arr.length()) {
                                val item = arr.optJSONObject(i) ?: continue
                                if (item.optInt("type") == 1) {
                                    val ip = item.optString("data").trim()
                                    if (ip.isNotEmpty()) {
                                        runCatching { InetAddress.getByName(ip) }.getOrNull()?.let(::add)
                                    }
                                }
                            }
                        }
                    }
                }.getOrNull().orEmpty()
                if (list.isNotEmpty()) return list
            }
            return emptyList()
        }
    }

    private val client = OkHttpClient.Builder()
        .dns(resilientDns)
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .build()

    // The CDN throttles a single full-file GET hard (measured ~0.1-0.7 MB/s), while Range
    // requests stay fast (>2 MB/s). Audio chunks therefore ride HTTP/2 multiplexing on one
    // connection; a per-chunk fallback reuses an HTTP/1.1 client when a carrier stalls H2.
    private val rangeClient = client.newBuilder()
        .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val http1Client = client.newBuilder()
        .protocols(listOf(Protocol.HTTP_1_1))
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    // Late-retry client: never reuse a pooled connection, so a stuck edge gets a fresh socket.
    private val freshClient = client.newBuilder()
        .protocols(listOf(Protocol.HTTP_1_1))
        .connectionPool(okhttp3.ConnectionPool(0, 1, TimeUnit.MILLISECONDS))
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    // Tiny Range probes used to rank mirror sources; keep them short so a dead host never wins.
    // callTimeout bounds DNS + connect + read together, unlike per-phase timeouts.
    private val probeClient = client.newBuilder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.SECONDS)
        .build()

    private data class AdxCatalog(val paths: Map<String, String>, val mirrors: List<String>)

    @Volatile
    private var adxCatalog: AdxCatalog? = null
    @Volatile
    private var adxSpecsCache: JSONObject? = null
    @Volatile
    private var preferredAdxHost: String? = null
    @Volatile
    private var adxProbeSkipUntilMs = 0L
    private val adxCatalogLock = Any()
    private val adxSpecsLock = Any()

    private val pathLocks = ConcurrentHashMap<String, Any>()

    private fun lockFor(cleanPath: String): Any =
        pathLocks.computeIfAbsent(cleanPath) { Any() }

    fun chartIdFor(songId: Int, chartType: ChartType): Int =
        if (chartType == ChartType.DX && songId < 10000) 10000 + songId else songId

    fun musicIdFor(songId: Int): Int = songId % 10000

    fun localMusicFile(context: Context, musicId: Int): File =
        File(File(context.applicationContext.cacheDir, "chart_cache"), "music/$musicId.mp3")

    fun hasCachedMusic(context: Context, musicId: Int): Boolean {
        val f = localMusicFile(context, musicId)
        return f.isFile && f.length() > 0L
    }

    fun directChartUrl(chartId: Int): String =
        "$CDN_BASE/chart/$chartId.txt"

    fun directMusicUrl(musicId: Int): String =
        "$CDN_BASE/music/$musicId.mp3"

    fun playerPageUrl(): String =
        "https://appassets.androidplatform.net/assets/chart-player/index.html"

    fun cachedChartUrl(chartId: Int): String =
        "https://appassets.androidplatform.net/cache/chart/$chartId.txt"

    fun cachedMusicUrl(musicId: Int): String =
        "https://appassets.androidplatform.net/cache/music/$musicId.mp3"

    /** Starts caching chart & MP3 in parallel before WebView finishes loading index.html. */
    fun prefetchChart(context: Context, chartId: Int) {
        val appContext = context.applicationContext
        thread(isDaemon = true, name = "prefetch-chart-$chartId") {
            ensureCached(appContext, "chart/$chartId.txt")
        }
    }

    /** Ensures MP3 is cached on disk, supporting Range resume, stall detection, and live progress. */
    fun ensureMusicCached(
        context: Context,
        musicId: Int,
        onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)? = null,
    ): Pair<Int, String?> =
        ensureCached(context.applicationContext, "music/$musicId.mp3", onProgress)

    fun createAssetLoader(context: Context): WebViewAssetLoader {
        val appContext = context.applicationContext
        return WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(appContext))
            .addPathHandler("/cache/", CachePathHandler(appContext))
            .build()
    }

    private const val MUSIC_CHUNK_TARGET_BYTES = 512L * 1024L
    private const val MUSIC_MAX_CHUNKS = 8
    private const val MUSIC_MIN_PARALLEL_BYTES = 128L * 1024L
    // Abort only when the whole transfer makes zero progress for this long; slow-but-alive
    // mobile links keep retrying instead of surfacing a timeout.
    private const val MUSIC_STALL_TIMEOUT_MS = 45_000L

    private fun ensureCached(
        context: Context,
        clean: String,
        onProgress: ((Long, Long) -> Unit)? = null,
    ): Pair<Int, String?> {
        val remoteUrl = "$CDN_BASE/$clean"
        val cacheRoot = File(context.cacheDir, "chart_cache")
        val localFile = File(cacheRoot, clean)

        synchronized(lockFor(clean)) {
            if (localFile.isFile && localFile.length() > 0L) {
                val len = localFile.length()
                onProgress?.invoke(len, len)
                return 200 to null
            }
            if (clean.startsWith("music/")) {
                val musicId = clean.removePrefix("music/").substringBefore('.').toIntOrNull()
                if (musicId != null) {
                    return downloadMusicWithFallback(context, musicId, remoteUrl, localFile, clean, onProgress)
                }
            }
            return downloadWithRetry(client, http1Client, remoteUrl, localFile, clean, onProgress)
        }
    }

    private data class RangeProbe(
        val code: Int,
        val totalBytes: Long,
        val supportsRange: Boolean,
        val elapsedMs: Long,
    )

    private fun probeRangeSupport(url: String): RangeProbe {
        var last = RangeProbe(502, -1L, false, 0L)
        for (attempt in 0 until 3) {
            val http = if (attempt == 2) http1Client else rangeClient
            if (attempt > 0) http.connectionPool.evictAll()
            val started = System.currentTimeMillis()
            val res = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", UA)
                    .header("Referer", "https://maimai.lxns.net/")
                    .header("Range", "bytes=0-1")
                    .header("Accept-Encoding", "identity")
                    .get()
                    .build()
                http.newCall(req).execute().use { resp ->
                    if (resp.code == 206) {
                        val total = parseContentRangeTotal(resp.header("Content-Range")) ?: -1L
                        RangeProbe(200, total, total > 0L, 0L)
                    } else if (resp.isSuccessful) {
                        val len = resp.body?.contentLength() ?: -1L
                        val accept = resp.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
                        RangeProbe(200, len, accept && len > 0L, 0L)
                    } else {
                        RangeProbe(resp.code, -1L, false, 0L)
                    }
                }
            }.getOrNull() ?: RangeProbe(502, -1L, false, 0L)
            last = res.copy(elapsedMs = System.currentTimeMillis() - started)
            if (last.code == 200) return last
            if (last.code in 400..499) return last
        }
        return last
    }

    private data class MusicParallelOutcome(
        val result: Pair<Int, String?>?,
        val hardFailure: Boolean = false,
        val totalBytes: Long = 0L,
        val chunkCount: Int = 0,
    )

    /**
     * Downloads a track from the fastest reachable source.
     *
     * AstroDX mirrors are tried first because they are plain static files; the lxns CDN stays as
     * the guaranteed fallback (it only chokes on full-file throughput, which the chunked path
     * already handles). Each source keeps its own partial files, so switching sources never
     * splices bytes from two different encodes.
     */
    private fun downloadMusicWithFallback(
        context: Context,
        musicId: Int,
        lxnsUrl: String,
        target: File,
        label: String,
        onProgress: ((Long, Long) -> Unit)?,
    ): Pair<Int, String?> {
        val astroUrls = adxPathFor(context, musicId)?.let { path ->
            adxMirrors(context).map { mirror -> "${mirror.trimEnd('/')}/$path/track.mp3" }
        }.orEmpty()

        var lastAstroError: Pair<Int, String?>? = null
        val ranked = if (System.currentTimeMillis() < adxProbeSkipUntilMs) {
            emptyList()
        } else {
            rankAstroSources(astroUrls)
        }
        for (url in ranked.take(ADX_MAX_SOURCE_TRIES)) {
            preparePartialsForSource(target, url)
            val outcome = downloadMusicParallel(
                url, target, label, onProgress, stallTimeoutMs = ADX_SOURCE_STALL_MS,
            )
            val res = outcome.result ?: continue
            if (res.first == 200) {
                preferredAdxHost = hostOf(url)
                adxProbeSkipUntilMs = 0L
                clearSourceTag(target)
                LogBus.log("音频源: ${hostOf(url) ?: url}")
                return res
            }
            lastAstroError = res
        }
        if (lastAstroError != null) {
            LogBus.log(
                "AstroDX 音频不可用 (${lastAstroError.second ?: "HTTP ${lastAstroError.first}"})，回退落雪源",
            )
        }

        preparePartialsForSource(target, lxnsUrl)
        val outcome = downloadMusicParallel(lxnsUrl, target, label, onProgress)
        outcome.result?.let { parallelRes ->
            if (parallelRes.first == 200 || outcome.hardFailure) {
                if (parallelRes.first == 200) clearSourceTag(target)
                return parallelRes
            }
            LogBus.log(
                "音频分片下载失败 (${parallelRes.second ?: "HTTP ${parallelRes.first}"})，" +
                    "改用单路断点续传",
            )
            seedPartFromChunkPrefix(target, outcome.totalBytes, outcome.chunkCount)
            // A stale/mislocated edge may be the reason every chunk stalled; re-resolve.
            dnsCache.remove(CDN_HOST)
        }
        val res = downloadWithRetry(client, http1Client, lxnsUrl, target, label, onProgress)
        if (res.first == 200) {
            cleanupChunkFiles(target)
            clearSourceTag(target)
        }
        return res
    }

    private data class SourceProbe(
        val url: String,
        val ok: Boolean,
        val elapsedMs: Long,
    )

    /** Returns live mirrors ordered fastest-first, with the previously successful host cached. */
    private fun rankAstroSources(urls: List<String>): List<String> {
        if (urls.isEmpty()) return emptyList()

        val preferred = preferredAdxHost?.let { host -> urls.firstOrNull { hostOf(it) == host } }
        if (preferred != null) {
            val probe = quickProbe(preferred, budgetMs = 2_200L)
            if (probe.ok) return listOf(preferred) + urls.filter { it != preferred }
            preferredAdxHost = null
            LogBus.log("AstroDX 镜像 ${hostOf(preferred)} 探测失败，重新选择")
        }

        val results = java.util.Collections.synchronizedList(mutableListOf<SourceProbe>())
        val latch = CountDownLatch(urls.size)
        for (url in urls) {
            thread(isDaemon = true, name = "adx-probe") {
                try {
                    results.add(quickProbe(url, budgetMs = 4_000L))
                } finally {
                    latch.countDown()
                }
            }
        }
        runCatching { latch.await(4_500, TimeUnit.MILLISECONDS) }
        val alive = synchronized(results) {
            results.filter { it.ok }.sortedBy { it.elapsedMs }.map { it.url }
        }
        if (alive.isEmpty()) {
            adxProbeSkipUntilMs = System.currentTimeMillis() + ADX_PROBE_BACKOFF_MS
            LogBus.log("AstroDX 镜像全部不可达 (${urls.size} 个直连失败)，5 分钟内直连落雪源")
        }
        return alive
    }

    private fun quickProbe(url: String, budgetMs: Long): SourceProbe {
        val started = System.currentTimeMillis()
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", UA)
                .header("Referer", "https://maimai.lxns.net/")
                .header("Range", "bytes=0-1")
                .header("Accept-Encoding", "identity")
                .get()
                .build()
            val call = probeClient.newCall(req)
            call.timeout().timeout(budgetMs, TimeUnit.MILLISECONDS)
            call.execute().use { resp ->
                SourceProbe(
                    url = url,
                    ok = resp.code == 206 || resp.isSuccessful,
                    elapsedMs = System.currentTimeMillis() - started,
                )
            }
        } catch (_: Exception) {
            SourceProbe(url, false, System.currentTimeMillis() - started)
        }
    }

    private fun hostOf(url: String): String? =
        url.substringAfter("://", "").substringBefore('/').takeIf { it.isNotEmpty() }

    /** Partial files belong to one source: different sources serve different encodes. */
    private fun preparePartialsForSource(target: File, sourceUrl: String) {
        val tagFile = File(target.parentFile, "${target.name}.src")
        val previous = runCatching { if (tagFile.isFile) tagFile.readText() else "" }
            .getOrDefault("")
        if (previous != sourceUrl) {
            clearPartialFiles(target)
            runCatching {
                target.parentFile?.mkdirs()
                tagFile.writeText(sourceUrl)
            }
        }
    }

    private fun clearPartialFiles(target: File) {
        val dir = target.parentFile ?: return
        dir.listFiles { f -> f.name.startsWith("${target.name}.p") }?.forEach { it.delete() }
    }

    private fun clearSourceTag(target: File) {
        File(target.parentFile, "${target.name}.src").delete()
    }

    private fun adxPathFor(context: Context, musicId: Int): String? {
        loadAdxCatalog(context).paths[musicId.toString()]?.let { return it }
        return lookupAdxPathInSpecs(context, musicId)
    }

    private fun adxMirrors(context: Context): List<String> =
        loadAdxCatalog(context).mirrors.ifEmpty { DEFAULT_ADX_MIRRORS }

    private fun sourceAssets(context: Context) = context.applicationContext.assets

    private fun loadAdxCatalog(context: Context): AdxCatalog {
        adxCatalog?.let { return it }
        synchronized(adxCatalogLock) {
            adxCatalog?.let { return it }
            val loaded = runCatching {
                val raw = sourceAssets(context).open(ADX_SEED_ASSET)
                    .bufferedReader()
                    .use { it.readText() }
                val obj = JSONObject(raw)
                val pathsJson = obj.optJSONObject("music") ?: JSONObject()
                val paths = HashMap<String, String>(pathsJson.length())
                val keys = pathsJson.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = pathsJson.optString(key)
                    if (value.isNotBlank()) paths[key] = value
                }
                val mirrorsJson = obj.optJSONArray("mirrors")
                val mirrors = buildList {
                    if (mirrorsJson != null) {
                        for (i in 0 until mirrorsJson.length()) {
                            mirrorsJson.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                }
                AdxCatalog(paths, mirrors)
            }.getOrElse {
                LogBus.log("AstroDX 映射读取失败: ${it.javaClass.simpleName}")
                AdxCatalog(emptyMap(), DEFAULT_ADX_MIRRORS)
            }
            adxCatalog = loaded
            return loaded
        }
    }

    /** Fallback for songs added after the baked seed was generated. */
    private fun lookupAdxPathInSpecs(context: Context, musicId: Int): String? {
        val specs = loadAdxSpecs(context) ?: return null
        val chartIds = if (musicId < 10000) {
            // Regular DX numbering, then SD, then the 100000-offset regional numbering.
            intArrayOf(10000 + musicId, musicId, 100000 + musicId)
        } else {
            intArrayOf(musicId)
        }
        for (chartId in chartIds) {
            val key = findSpecKey(specs, chartId) ?: continue
            val files = specs.optJSONObject(key)?.optJSONArray("files") ?: continue
            for (i in 0 until files.length()) {
                val file = files.optJSONObject(i) ?: continue
                if (file.optString("name") != "track.mp3") continue
                parseAdxTrackPath(file.optString("url"))?.let { return it }
            }
        }
        return null
    }

    private fun findSpecKey(specs: JSONObject, chartId: Int): String? {
        val exact = chartId.toString()
        if (specs.has(exact)) return exact
        val prefix = "$exact-"
        val keys = specs.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (key.startsWith(prefix)) return key
        }
        return null
    }

    private fun parseAdxTrackPath(url: String): String? {
        val marker = ".saop.cc/"
        val idx = url.indexOf(marker)
        if (idx < 0) return null
        val path = url.substring(idx + marker.length).removeSuffix("track.mp3").trimEnd('/')
        val parts = path.split('/')
        if (parts.size != 2) return null
        if (parts[0].toIntOrNull() == null || parts[1].toIntOrNull() == null) return null
        return "${parts[0]}/${parts[1]}"
    }

    private fun loadAdxSpecs(context: Context): JSONObject? {
        adxSpecsCache?.let { return it }
        val cacheFile = File(File(context.filesDir, "adx"), "specs.json")
        synchronized(adxSpecsLock) {
            adxSpecsCache?.let { return it }
            val fresh = cacheFile.isFile &&
                System.currentTimeMillis() - cacheFile.lastModified() < ADX_SPECS_TTL_MS
            if (fresh) {
                runCatching { JSONObject(cacheFile.readText()) }.getOrNull()?.let {
                    adxSpecsCache = it
                    return it
                }
            }
            fetchAdxSpecs(cacheFile)?.let {
                adxSpecsCache = it
                return it
            }
            // A stale copy still beats the lxns fallback when the catalog host is unreachable;
            // don't memoize it so a later song can retry the fetch.
            if (cacheFile.isFile) {
                runCatching { JSONObject(cacheFile.readText()) }.getOrNull()?.let { return it }
            }
            return null
        }
    }

    private fun fetchAdxSpecs(cacheFile: File): JSONObject? {
        val started = System.currentTimeMillis()
        val req = Request.Builder()
            .url(ADX_SPECS_URL)
            .header("User-Agent", UA)
            .header("Accept-Encoding", "gzip")
            .get()
            .build()
        val call = client.newCall(req)
        call.timeout().timeout(12_000L, TimeUnit.MILLISECONDS)
        val parsed = runCatching {
            call.execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                val obj = JSONObject(body)
                if (obj.length() == 0) return@use null
                runCatching {
                    cacheFile.parentFile?.mkdirs()
                    val tmp = File(cacheFile.parentFile, "${cacheFile.name}.tmp")
                    tmp.writeText(body)
                    if (cacheFile.exists()) cacheFile.delete()
                    if (!tmp.renameTo(cacheFile)) {
                        tmp.copyTo(cacheFile, overwrite = true)
                        tmp.delete()
                    }
                }
                obj
            }
        }.getOrNull()
        LogBus.log(
            if (parsed != null) {
                "AstroDX 目录已更新: ${parsed.length()} 条 " +
                    "(${System.currentTimeMillis() - started}ms)"
            } else {
                "AstroDX 目录获取失败，使用落雪源"
            },
        )
        return parsed
    }

    private fun downloadMusicParallel(
        url: String,
        target: File,
        label: String,
        onProgress: ((Long, Long) -> Unit)?,
        stallTimeoutMs: Long = MUSIC_STALL_TIMEOUT_MS,
    ): MusicParallelOutcome {
        val probe = probeRangeSupport(url)
        LogBus.log(
            "音频探测 $label: HTTP ${probe.code}, " +
                "大小=${if (probe.totalBytes > 0L) "${probe.totalBytes / 1024}KB" else "未知"}, " +
                "Range=${probe.supportsRange}, ${probe.elapsedMs}ms",
        )
        if (probe.code in 400..499) {
            return MusicParallelOutcome(probe.code to "HTTP ${probe.code}", hardFailure = true)
        }
        val totalBytes = probe.totalBytes
        if (!probe.supportsRange || totalBytes < MUSIC_MIN_PARALLEL_BYTES) {
            return MusicParallelOutcome(null)
        }

        target.parentFile?.mkdirs()
        val chunkCount = ((totalBytes + MUSIC_CHUNK_TARGET_BYTES - 1) / MUSIC_CHUNK_TARGET_BYTES)
            .toInt()
            .coerceIn(2, MUSIC_MAX_CHUNKS)
        val chunkSize = totalBytes / chunkCount
        val chunkFiles = (0 until chunkCount).map { idx ->
            File(target.parentFile, "${target.name}.p$idx")
        }

        // Discard resumable pieces that can no longer belong to the current remote file.
        for (idx in 0 until chunkCount) {
            val start = idx * chunkSize
            val end = if (idx == chunkCount - 1) totalBytes - 1 else (start + chunkSize - 1)
            val expectedLen = end - start + 1
            val f = chunkFiles[idx]
            if (f.isFile && f.length() > expectedLen) f.delete()
        }

        val chunkProgress = AtomicLongArray(chunkCount)
        for (idx in 0 until chunkCount) {
            val len = if (chunkFiles[idx].isFile) chunkFiles[idx].length() else 0L
            chunkProgress.set(idx, len)
        }
        val lastEmitMs = AtomicLong(0L)
        val lastActivityMs = AtomicLong(System.currentTimeMillis())
        val lastActivityBytes = AtomicLong(0L)
        fun totalProgress(): Long {
            var sum = 0L
            for (i in 0 until chunkCount) sum += chunkProgress.get(i)
            return sum
        }
        fun noteActivity() {
            val sum = totalProgress()
            if (sum > lastActivityBytes.get()) {
                lastActivityBytes.set(sum)
                lastActivityMs.set(System.currentTimeMillis())
            }
        }
        val emit = { force: Boolean ->
            val now = System.currentTimeMillis()
            val prev = lastEmitMs.get()
            if (force || (now - prev >= 150L && lastEmitMs.compareAndSet(prev, now))) {
                onProgress?.invoke(totalProgress().coerceAtMost(totalBytes), totalBytes)
            }
        }
        lastActivityBytes.set(totalProgress())
        if (onProgress != null) emit(true)
        val shouldContinue = {
            noteActivity()
            System.currentTimeMillis() - lastActivityMs.get() < stallTimeoutMs
        }

        val startedMs = System.currentTimeMillis()
        val latch = CountDownLatch(chunkCount)
        val failed = AtomicBoolean(false)
        val firstError = AtomicReference<Pair<Int, String?>?>(null)

        for (idx in 0 until chunkCount) {
            val chunkStart = idx * chunkSize
            val chunkEnd = if (idx == chunkCount - 1) totalBytes - 1 else (chunkStart + chunkSize - 1)
            val chunkFile = chunkFiles[idx]
            thread(isDaemon = true, name = "music-dl-p$idx") {
                try {
                    val res = downloadChunkResilient(
                        url = url,
                        chunkStart = chunkStart,
                        chunkEnd = chunkEnd,
                        chunkFile = chunkFile,
                        shouldContinue = shouldContinue,
                        onChunkProgress = { written ->
                            chunkProgress.set(idx, written)
                            noteActivity()
                        },
                        onEmit = { emit(false) },
                    )
                    if (res.first != 200) {
                        failed.set(true)
                        firstError.compareAndSet(null, res)
                    }
                } finally {
                    latch.countDown()
                }
            }
        }

        try {
            latch.await()
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            return MusicParallelOutcome(502 to "interrupted", totalBytes = totalBytes, chunkCount = chunkCount)
        }

        if (failed.get()) {
            val err = firstError.get() ?: (502 to "chunk failed")
            LogBus.log("音频分片拉取失败 $label (HTTP ${err.first}): ${err.second ?: "unknown"}")
            return MusicParallelOutcome(err, totalBytes = totalBytes, chunkCount = chunkCount)
        }

        return try {
            val merged = File.createTempFile("${target.name}.", ".tmp", target.parentFile)
            FileOutputStream(merged).use { out ->
                val buf = ByteArray(32 * 1024)
                for (f in chunkFiles) {
                    FileInputStream(f).use { input ->
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                        }
                    }
                }
                out.flush()
            }
            if (merged.length() != totalBytes) {
                merged.delete()
                return MusicParallelOutcome(
                    502 to "incomplete merged (${merged.length()}/$totalBytes)",
                    totalBytes = totalBytes,
                    chunkCount = chunkCount,
                )
            }
            if (target.exists()) target.delete()
            if (!merged.renameTo(target)) {
                merged.copyTo(target, overwrite = true)
                merged.delete()
            }
            chunkFiles.forEach { it.delete() }
            emit(true)
            val elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(1L)
            val kbps = totalBytes / 1024L * 1000L / elapsedMs
            LogBus.log("音频下载完成 $label: ${totalBytes / 1024}KB, ${chunkCount} 分片, ${elapsedMs / 1000.0}s (${kbps}KB/s)")
            MusicParallelOutcome(200 to null, totalBytes = totalBytes, chunkCount = chunkCount)
        } catch (e: Exception) {
            MusicParallelOutcome(
                502 to "${e.javaClass.simpleName}: ${e.message}",
                totalBytes = totalBytes,
                chunkCount = chunkCount,
            )
        }
    }

    private fun downloadChunkResilient(
        url: String,
        chunkStart: Long,
        chunkEnd: Long,
        chunkFile: File,
        shouldContinue: () -> Boolean,
        onChunkProgress: (Long) -> Unit,
        onEmit: () -> Unit,
    ): Pair<Int, String?> {
        val expectedLen = chunkEnd - chunkStart + 1
        var attempt = 0
        var last: Pair<Int, String?> = 502 to "not started"
        while (true) {
            val rawLen = if (chunkFile.isFile) chunkFile.length() else 0L
            if (rawLen > expectedLen) chunkFile.delete()
            val existing = if (rawLen > expectedLen) 0L else rawLen
            onChunkProgress(existing)
            if (existing == expectedLen) return 200 to null
            if (!shouldContinue()) return last

            if (attempt > 0) {
                val backoffMs = minOf(250L * attempt, 2_000L)
                try {
                    Thread.sleep(backoffMs)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return 502 to "interrupted"
                }
            }
            // Keep early attempts multiplexed on HTTP/2; later ones vary the transport and
            // finally force a brand-new socket so one stuck edge cannot fail the transfer.
            val http = when {
                attempt == 2 -> http1Client
                attempt >= 5 && attempt % 2 == 0 -> freshClient
                else -> rangeClient
            }

            val res = downloadChunkOnce(http, url, chunkStart, chunkEnd, chunkFile) { written ->
                onChunkProgress(written)
                onEmit()
            }
            if (res.first == 200) {
                onChunkProgress(expectedLen)
                onEmit()
                return res
            }
            last = res
            if (res.first == 416) {
                chunkFile.delete()
                onChunkProgress(0L)
            } else if (res.first in 400..499 && res.first != 408 && res.first != 429) {
                return res
            }
            if (attempt == 0 || attempt == 3 || attempt == 8) {
                LogBus.log(
                    "音频分片 ${chunkFile.name} 第 ${attempt + 1} 次失败: " +
                        "${res.second ?: "HTTP ${res.first}"}，继续重试",
                )
            }
            attempt++
        }
    }

    private fun downloadChunkOnce(
        http: OkHttpClient,
        url: String,
        chunkStart: Long,
        chunkEnd: Long,
        chunkFile: File,
        onProgress: (Long) -> Unit,
    ): Pair<Int, String?> {
        val expectedLen = chunkEnd - chunkStart + 1
        val existingRaw = if (chunkFile.isFile) chunkFile.length() else 0L
        if (existingRaw > expectedLen) chunkFile.delete()
        val existing = if (existingRaw > expectedLen) 0L else existingRaw
        if (existing == expectedLen) return 200 to null
        val reqStart = chunkStart + existing
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Referer", "https://maimai.lxns.net/")
            .header("Range", "bytes=$reqStart-$chunkEnd")
            .header("Accept-Encoding", "identity")
            .get()
            .build()
        return try {
            http.newCall(req).execute().use { resp ->
                when {
                    resp.code == 206 -> {
                        val rangeStart = resp.header("Content-Range")
                            ?.substringAfter("bytes", " ")
                            ?.trim()
                            ?.substringBefore('-')
                            ?.toLongOrNull()
                        if (rangeStart != null && rangeStart != reqStart) {
                            502 to "range mismatch ($rangeStart/$reqStart)"
                        } else {
                            readChunkBody(resp, chunkFile, existing, expectedLen, onProgress)
                        }
                    }
                    resp.code == 200 && chunkStart == 0L -> {
                        // Server ignored Range: the body starts at byte 0, so keep only this chunk.
                        readChunkBody(resp, chunkFile, 0L, expectedLen, onProgress)
                    }
                    resp.code == 200 -> 502 to "HTTP 200 without range"
                    else -> resp.code to "HTTP ${resp.code}"
                }
            }
        } catch (e: Exception) {
            502 to "${e.javaClass.simpleName}: ${e.message}"
        }
    }

    private fun readChunkBody(
        resp: okhttp3.Response,
        chunkFile: File,
        appendOffset: Long,
        expectedLen: Long,
        onProgress: (Long) -> Unit,
    ): Pair<Int, String?> {
        val body = resp.body ?: return 502 to "empty body"
        chunkFile.parentFile?.mkdirs()
        var written = appendOffset.coerceAtMost(expectedLen)
        FileOutputStream(chunkFile, appendOffset > 0L).use { out ->
            val buf = ByteArray(32 * 1024)
            val stream = body.byteStream()
            var windowStartMs = System.currentTimeMillis()
            var windowBytes = 0L
            while (written < expectedLen) {
                val toRead = minOf(buf.size.toLong(), expectedLen - written).toInt()
                val n = stream.read(buf, 0, toRead)
                if (n < 0) break
                if (n == 0) continue
                out.write(buf, 0, n)
                written += n
                windowBytes += n
                onProgress(written)

                val now = System.currentTimeMillis()
                if (now - windowStartMs >= 10_000L) {
                    if (windowBytes < 8 * 1024L) {
                        out.flush()
                        return 502 to "连接过慢(${windowBytes / 1024}KB/10s)"
                    }
                    windowStartMs = now
                    windowBytes = 0L
                }
            }
            out.flush()
        }
        onProgress(written)
        return if (written == expectedLen) 200 to null
        else 502 to "chunk incomplete ($written/$expectedLen)"
    }

    /** Keeps the contiguous prefix of already-downloaded chunks so the single-stream path can resume. */
    private fun seedPartFromChunkPrefix(target: File, totalBytes: Long, chunkCount: Int) {
        if (totalBytes <= 0L || chunkCount <= 0) return
        val dir = target.parentFile ?: return
        val chunkSize = totalBytes / chunkCount
        val perChunk = LongArray(chunkCount)
        var prefix = 0L
        for (idx in 0 until chunkCount) {
            val start = idx * chunkSize
            val end = if (idx == chunkCount - 1) totalBytes - 1 else (start + chunkSize - 1)
            val expectedLen = end - start + 1
            val f = File(dir, "${target.name}.p$idx")
            val len = if (f.isFile) f.length().coerceAtMost(expectedLen) else 0L
            perChunk[idx] = len
            prefix += len
            if (len < expectedLen) break
        }
        if (prefix <= 0L) return
        val part = File(dir, "${target.name}.part")
        if (part.isFile && part.length() >= prefix) return

        var remaining = prefix
        FileOutputStream(part, false).use { out ->
            val buf = ByteArray(32 * 1024)
            for (idx in 0 until chunkCount) {
                if (remaining <= 0L) break
                val f = File(dir, "${target.name}.p$idx")
                if (!f.isFile) break
                FileInputStream(f).use { input ->
                    var left = minOf(remaining, perChunk[idx])
                    while (left > 0L) {
                        val n = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                        if (n < 0) break
                        out.write(buf, 0, n)
                        left -= n
                        remaining -= n
                    }
                }
            }
            out.flush()
        }
        LogBus.log("音频断点续传: 已保留 ${prefix / 1024}KB 分片进度")
    }

    private fun cleanupChunkFiles(target: File) {
        val dir = target.parentFile ?: return
        for (idx in 0 until MUSIC_MAX_CHUNKS) {
            File(dir, "${target.name}.p$idx").delete()
        }
    }

    private fun downloadWithRetry(
        h2Client: OkHttpClient,
        h1Client: OkHttpClient,
        url: String,
        target: File,
        label: String,
        onProgress: ((Long, Long) -> Unit)?,
    ): Pair<Int, String?> {
        target.parentFile?.mkdirs()
        val partFile = File(target.parentFile, "${target.name}.part")
        var lastCode = 502
        var lastError: String? = null
        val maxAttempts = 4
        for (attempt in 0 until maxAttempts) {
            if (attempt > 0) {
                h2Client.connectionPool.evictAll()
                h1Client.connectionPool.evictAll()
                try {
                    Thread.sleep(if (attempt == 1) 250L else 600L)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return 502 to "interrupted"
                }
            }
            // Alternate HTTP/1.1 on even/later retries in case HTTP/2 stream stalls on carrier/CDN.
            val activeClient = if (attempt % 2 == 1 || attempt >= 2) h1Client else h2Client
            val (code, err) = downloadResumable(activeClient, url, partFile, target, onProgress)
            if (code == 200) return 200 to null
            lastCode = code
            lastError = err
            if (code == 416) {
                partFile.delete()
            } else if (code in 400..499) {
                partFile.delete()
                break
            }
        }
        LogBus.log("谱面资源拉取失败 $label (HTTP $lastCode): ${lastError ?: "unknown"}")
        return lastCode to lastError
    }

    private fun downloadResumable(
        http: OkHttpClient,
        url: String,
        partFile: File,
        target: File,
        onProgress: ((Long, Long) -> Unit)?,
    ): Pair<Int, String?> {
        return try {
            val existingBytes = if (partFile.isFile) partFile.length() else 0L
            val reqBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", UA)
                .header("Referer", "https://maimai.lxns.net/")
                .get()
            if (existingBytes > 0L) {
                reqBuilder.header("Range", "bytes=$existingBytes-")
            }
            http.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 416) {
                    partFile.delete()
                    return 416 to "HTTP 416"
                }
                if (!resp.isSuccessful) return resp.code to "HTTP ${resp.code}"
                val body = resp.body ?: return 502 to "empty body"

                val isResume = resp.code == 206 && existingBytes > 0L
                val startOffset = if (isResume) existingBytes else 0L
                val bodyLen = body.contentLength()
                val totalExpected = when {
                    isResume -> parseContentRangeTotal(resp.header("Content-Range"))
                        ?: if (bodyLen > 0L) startOffset + bodyLen else -1L
                    else -> bodyLen
                }

                var written = startOffset
                onProgress?.invoke(written, totalExpected)

                FileOutputStream(partFile, isResume).use { out ->
                    val buf = ByteArray(16 * 1024)
                    val stream = body.byteStream()
                    var windowStartMs = System.currentTimeMillis()
                    var windowBytes = 0L
                    var lastEmitMs = 0L

                    while (true) {
                        val n = stream.read(buf)
                        if (n < 0) break
                        if (n == 0) continue
                        out.write(buf, 0, n)
                        written += n
                        windowBytes += n

                        val now = System.currentTimeMillis()
                        if (now - lastEmitMs >= 150L) {
                            lastEmitMs = now
                            onProgress?.invoke(written, totalExpected)
                        }
                        if (now - windowStartMs >= 10_000L) {
                            if (windowBytes < 16 * 1024L) {
                                // Less than 1.6 KB/s over 10s -> abort stalled socket and resume on retry.
                                return 502 to "连接过慢(${windowBytes / 1024}KB/10s)"
                            }
                            windowStartMs = now
                            windowBytes = 0L
                        }
                    }
                    out.flush()
                }
                onProgress?.invoke(written, totalExpected)

                if (written == 0L || (totalExpected > 0L && written < totalExpected)) {
                    return 502 to "incomplete body ($written/$totalExpected)"
                }
                if (target.exists()) target.delete()
                if (!partFile.renameTo(target)) {
                    partFile.copyTo(target, overwrite = true)
                    partFile.delete()
                }
                200 to null
            }
        } catch (e: Exception) {
            502 to "${e.javaClass.simpleName}: ${e.message}"
        }
    }

    private fun parseContentRangeTotal(header: String?): Long? {
        val slash = header?.lastIndexOf('/') ?: return null
        if (slash < 0 || slash == header.lastIndex) return null
        return header.substring(slash + 1).trim().toLongOrNull()
    }

    private class CachePathHandler(private val appContext: Context) : WebViewAssetLoader.PathHandler {
        private val cacheRoot = File(appContext.cacheDir, "chart_cache")

        override fun handle(path: String): WebResourceResponse? {
            val clean = path.trimStart('/')
            val mimeType = when {
                clean.startsWith("chart/") && clean.endsWith(".txt") -> "text/plain"
                clean.startsWith("music/") && clean.endsWith(".mp3") -> "audio/mpeg"
                else -> return null
            }

            val (code, err) = ensureCached(appContext, clean)
            if (code != 200) {
                val safeCode = if (code > 0) code else 502
                val msg = "HTTP $safeCode${err?.let { ": $it" } ?: ""}"
                return WebResourceResponse(
                    "text/plain",
                    "utf-8",
                    safeCode,
                    "Fetch Error",
                    mapOf(
                        "Access-Control-Allow-Origin" to "*",
                        "Cache-Control" to "no-store",
                    ),
                    ByteArrayInputStream(msg.toByteArray()),
                )
            }

            val localFile = File(cacheRoot, clean)
            return runCatching {
                WebResourceResponse(
                    mimeType,
                    if (mimeType == "text/plain") "utf-8" else null,
                    200,
                    "OK",
                    mapOf(
                        "Access-Control-Allow-Origin" to "*",
                        "Cache-Control" to "public, max-age=604800",
                    ),
                    FileInputStream(localFile),
                )
            }.getOrNull()
        }
    }
}
