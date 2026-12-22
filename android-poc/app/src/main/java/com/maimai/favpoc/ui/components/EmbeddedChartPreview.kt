package com.maimai.favpoc.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.maimai.favpoc.data.ChartPreviewAssets
import com.maimai.favpoc.data.ChartType
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.data.parsePlaybackStateJson
import org.json.JSONObject
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.roundToInt

data class EmbeddedPreviewTarget(
    val song: Song,
    val chartType: ChartType,
    val levelIndex: Int,
)

/** 共享控制器，让外层 Compose 控件可以驱动内嵌 WebView 播放器。 */
class EmbeddedChartPreviewController {
    internal var session: EmbeddedChartPreviewSession? = null

    var isPlaying by mutableStateOf(false)
        internal set
    var audioStatus by mutableStateOf("loading")
        internal set
    var errorMessage by mutableStateOf<String?>(null)
        internal set
    var playbackBeat by mutableStateOf(0.0)
        internal set
    var pageReady by mutableStateOf(false)
        internal set

    fun play() {
        session?.play()
    }

    fun pause() {
        session?.pause()
    }

    fun togglePlay() {
        session?.togglePlay()
    }

    fun replaySegment() {
        session?.replaySegment()
    }

    fun retryAudio() {
        session?.retryAudio()
    }
}

/**
 * 复用 ChartPreviewActivity 的 WebView 谱面播放器，但直接内嵌在 Compose 页面里。
 * 播放器 JS 仍通过 AndroidBridge 回调状态；音频优先走 WebView 解码，
 * 解码失败时回退到本地 MediaPlayer。
 */
internal class EmbeddedChartPreviewSession(
    private val context: Context,
    private val controller: EmbeddedChartPreviewController,
) {
    private companion object {
        const val MUSIC_VOL = 0.85f
        const val ANSWER_VOL = 0.65f
        const val JUDGE_VOL = 0.35f
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val loader = ChartPreviewAssets.createAssetLoader(context)
    private var webView: WebView? = null
    private var pageReady = false
    private var released = false

    private var currentTarget: EmbeddedPreviewTarget? = null
    @Volatile
    private var currentMusicId: Int = -1
    private var chartLoaded = false
    private var loadIncludedAudio = false

    private var lastRequestId = Int.MIN_VALUE
    private var lastStartBeat = Double.NaN
    private var lastEndBeat = Double.NaN
    private var lastAutoplay = false

    private var pendingStartBeat: Double? = null
    private var pendingEndBeat: Double? = null
    private var pendingAutoplay = false

    private var downloadGeneration = 0
    private var activeDownloadMusicId: Int? = null

    private val nativeLock = Any()
    private var nativePlayer: MediaPlayer? = null
    private var nativeSpeed = 1.0f
    private var nativeSeekPlayPending = false
    private var nativePendingSpeed = 1.0f
    private var nativePendingVolume = 1.0f

    @SuppressLint("SetJavaScriptEnabled")
    fun createView(hostContext: Context): WebView {
        val wv = WebView(hostContext).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            // Compose AndroidView 托管 WebView 时，硬件层下偶发整块空白，显式声明并稍等 attach 后再 loadUrl。
            setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
            setBackgroundColor(android.graphics.Color.parseColor("#F4F6FB"))
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                useWideViewPort = false
                loadWithOverviewMode = false
                cacheMode = WebSettings.LOAD_DEFAULT
            }
            addJavascriptInterface(Bridge(), "AndroidBridge")
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
                    if (consoleMessage.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                        post {
                            if (!released && controller.errorMessage == null) {
                                controller.errorMessage = consoleMessage.message()
                            }
                        }
                    }
                    return super.onConsoleMessage(consoleMessage)
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest,
                ): WebResourceResponse? = loader.shouldInterceptRequest(request.url)

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    if (!released) {
                        controller.pageReady = false
                    }
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    if (released) return
                    controller.pageReady = true
                    pageReady = true
                    loadCurrentChart()
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?,
                ) {
                    if (released) return
                    if (request?.isForMainFrame == true) {
                        controller.errorMessage = "预览页加载失败：${error?.description ?: "未知错误"}"
                    }
                }
            }
            post {
                if (!released) loadUrl(ChartPreviewAssets.playerPageUrl())
            }
        }
        webView = wv
        return wv
    }

    /** Compose update 时调用（主线程）。 */
    fun update(
        target: EmbeddedPreviewTarget?,
        startBeat: Double,
        endBeat: Double,
        requestId: Int,
        autoplay: Boolean,
    ) {
        val t = target ?: return
        if (released) return
        val targetChanged = currentTarget.let { cur ->
            cur == null ||
                cur.song.id != t.song.id ||
                cur.chartType != t.chartType ||
                cur.levelIndex != t.levelIndex
        }
        if (targetChanged) {
            currentTarget = t
            currentMusicId = ChartPreviewAssets.musicIdFor(t.song.id)
            pendingStartBeat = startBeat
            pendingEndBeat = endBeat
            pendingAutoplay = autoplay
            lastRequestId = requestId
            lastStartBeat = startBeat
            lastEndBeat = endBeat
            lastAutoplay = autoplay
            chartLoaded = false
            controller.isPlaying = false
            controller.audioStatus = "loading"
            controller.errorMessage = null
            controller.playbackBeat = 0.0
            synchronized(nativeLock) { releaseNativePlayerLocked() }
            ChartPreviewAssets.prefetchChart(
                context,
                ChartPreviewAssets.chartIdFor(t.song.id, t.chartType),
            )
            ensureMusic()
            if (pageReady) loadCurrentChart()
        } else if (
            requestId != lastRequestId ||
            startBeat != lastStartBeat ||
            endBeat != lastEndBeat ||
            autoplay != lastAutoplay
        ) {
            lastRequestId = requestId
            lastStartBeat = startBeat
            lastEndBeat = endBeat
            lastAutoplay = autoplay
            pendingStartBeat = startBeat
            pendingEndBeat = endBeat
            pendingAutoplay = autoplay
            if (chartLoaded) {
                applySegmentNow(startBeat, endBeat, autoplay)
            }
        }
    }

    private fun loadCurrentChart() {
        if (!pageReady || released) return
        val target = currentTarget ?: return
        chartLoaded = false
        loadIncludedAudio = false
        controller.errorMessage = null

        val chartId = ChartPreviewAssets.chartIdFor(target.song.id, target.chartType)
        val musicId = ChartPreviewAssets.musicIdFor(target.song.id)
        ChartPreviewAssets.prefetchChart(context, chartId)

        val chartUrl = ChartPreviewAssets.cachedChartUrl(chartId)
        val musicUrl = ChartPreviewAssets.cachedMusicUrl(musicId)
        val musicReady = ChartPreviewAssets.hasCachedMusic(context, musicId)
        loadIncludedAudio = musicReady

        if (musicReady) {
            downloadGeneration++
            activeDownloadMusicId = null
            controller.audioStatus = "decoding"
            controller.errorMessage = null
        }

        val loadExpr = if (musicReady) {
            "window.ChartPlayer?.load(${JSONObject.quote(chartUrl)}, ${JSONObject.quote(musicUrl)}, ${target.levelIndex});"
        } else {
            "window.ChartPlayer?.loadChart(${JSONObject.quote(chartUrl)}, ${target.levelIndex});"
        }
        evalJs(
            loadExpr +
                "window.ChartPlayer?.setPlaybackSpeed(1.0);" +
                "window.ChartPlayer?.setPreservePitch(true);" +
                "window.ChartPlayer?.setListeningFocus(\"normal\");" +
                "window.ChartPlayer?.setHiSpeed(6.5);" +
                "window.ChartPlayer?.setMirrorMode(\"none\");" +
                "window.ChartPlayer?.setVolumes($MUSIC_VOL, $ANSWER_VOL, $JUDGE_VOL);" +
                "window.ChartPlayer?.setLoopRange(null, null);",
        )
        if (!musicReady) ensureMusic()
    }

    private fun ensureMusic(force: Boolean = false) {
        if (released) return
        val target = currentTarget ?: return
        val musicId = ChartPreviewAssets.musicIdFor(target.song.id)
        val cachedUrl = ChartPreviewAssets.cachedMusicUrl(musicId)

        if (ChartPreviewAssets.hasCachedMusic(context, musicId)) {
            downloadGeneration++
            activeDownloadMusicId = null
            controller.audioStatus = "decoding"
            controller.errorMessage = null
            if (chartLoaded) {
                evalJs("window.ChartPlayer?.reloadAudio(${JSONObject.quote(cachedUrl)})")
            }
            return
        }
        if (!force && activeDownloadMusicId == musicId) return

        val gen = ++downloadGeneration
        activeDownloadMusicId = musicId
        controller.audioStatus = "loading"
        controller.errorMessage = null
        thread(isDaemon = true, name = "embedded-preview-music-$musicId-$gen") {
            val (code, err) = ChartPreviewAssets.ensureMusicCached(context, musicId)
            if (released || gen != downloadGeneration) return@thread
            mainHandler.post {
                if (released || gen != downloadGeneration) return@post
                activeDownloadMusicId = null
                if (currentTarget?.song?.id != musicId) return@post
                if (code == 200) {
                    controller.audioStatus = "decoding"
                    controller.errorMessage = null
                    if (chartLoaded) {
                        evalJs("window.ChartPlayer?.reloadAudio(${JSONObject.quote(cachedUrl)})")
                    }
                } else {
                    controller.audioStatus = "error"
                    controller.errorMessage = audioErrorText(code, err)
                }
            }
        }
    }

    private fun audioErrorText(code: Int, err: String?): String {
        val raw = err?.trim().orEmpty()
        return when {
            raw.contains("Timeout", ignoreCase = true) || raw.contains("超时") ->
                "网络超时，请检查网络后重试"
            raw.contains("连接过慢") -> "网络连接过慢，请切换网络后重试"
            raw.contains("UnknownHost", ignoreCase = true) -> "无法解析素材服务器，请检查网络"
            raw.contains("incomplete", ignoreCase = true) -> "下载中断，点击重试可续传"
            code == 404 -> "该曲目暂无音频资源"
            raw.isNotEmpty() -> raw
            else -> "HTTP $code"
        }
    }

    private fun applySegmentNow(startBeat: Double, endBeat: Double, autoplay: Boolean) {
        pendingStartBeat = startBeat
        pendingEndBeat = endBeat
        pendingAutoplay = false
        val wasPlaying = controller.isPlaying
        val playExpr = if (autoplay && !wasPlaying) "window.ChartPlayer?.play();" else ""
        evalJs(
            "window.ChartPlayer?.setLoopRange($startBeat, $endBeat);" +
                "window.ChartPlayer?.seekBeat($startBeat);" +
                playExpr,
        )
        if (autoplay) controller.isPlaying = true
    }

    fun play() {
        if (!chartLoaded) {
            pendingAutoplay = true
            return
        }
        evalJs("window.ChartPlayer?.play()")
    }

    fun pause() {
        pendingAutoplay = false
        evalJs("window.ChartPlayer?.pause()")
    }

    fun togglePlay() {
        if (controller.isPlaying) pause() else play()
    }

    fun replaySegment() {
        if (!chartLoaded) {
            pendingAutoplay = true
            return
        }
        val start = pendingStartBeat ?: return
        val end = pendingEndBeat ?: return
        applySegmentNow(start, end, autoplay = true)
    }

    fun retryAudio() {
        val target = currentTarget ?: return
        val musicId = ChartPreviewAssets.musicIdFor(target.song.id)
        if (ChartPreviewAssets.hasCachedMusic(context, musicId)) {
            controller.audioStatus = "decoding"
            controller.errorMessage = null
            if (chartLoaded) {
                evalJs(
                    "window.ChartPlayer?.reloadAudio(${JSONObject.quote(ChartPreviewAssets.cachedMusicUrl(musicId))})",
                )
            }
        } else {
            ensureMusic(force = true)
        }
    }

    private fun evalJs(script: String) {
        val wv = webView ?: return
        wv.post {
            if (!released && webView === wv) {
                wv.evaluateJavascript(script, null)
            }
        }
    }

    fun release() {
        released = true
        downloadGeneration++
        controller.isPlaying = false
        controller.pageReady = false
        synchronized(nativeLock) { releaseNativePlayerLocked() }
        val wv = webView
        webView = null
        if (wv != null) {
            runCatching {
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.stopLoading()
                wv.loadUrl("about:blank")
                wv.destroy()
            }
        }
    }

    private fun releaseNativePlayerLocked() {
        nativeSeekPlayPending = false
        nativePlayer?.let { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        nativePlayer = null
    }

    inner class Bridge {
        @JavascriptInterface
        fun onChartAnalysis(json: String) {
            mainHandler.post {
                if (released) return@post
                chartLoaded = true
                if (!loadIncludedAudio && currentMusicId >= 0 &&
                    ChartPreviewAssets.hasCachedMusic(context, currentMusicId)
                ) {
                    loadIncludedAudio = true
                    evalJs(
                        "window.ChartPlayer?.reloadAudio(${JSONObject.quote(ChartPreviewAssets.cachedMusicUrl(currentMusicId))})",
                    )
                }
                val start = pendingStartBeat
                val end = pendingEndBeat
                val autoplay = pendingAutoplay
                pendingAutoplay = false
                if (start != null && end != null) {
                    applySegmentNow(start, end, autoplay)
                }
            }
        }

        @JavascriptInterface
        fun onPlaybackState(json: String) {
            val parsed = parsePlaybackStateJson(json) ?: return
            mainHandler.post {
                if (released) return@post
                controller.isPlaying = parsed.isPlaying
                controller.playbackBeat = parsed.currentBeats
            }
        }

        @JavascriptInterface
        fun onAudioStatus(json: String) {
            val parsed = runCatching { JSONObject(json) }.getOrNull()
            val status = parsed?.optString("status").orEmpty().ifBlank { "error" }
            val msg = parsed?.optString("message")?.takeIf { it.isNotBlank() }
            mainHandler.post {
                if (released) return@post
                controller.audioStatus = status
                if (status == "error") {
                    controller.errorMessage = msg ?: "音频加载失败"
                }
            }
        }

        @JavascriptInterface
        fun onError(msg: String) {
            mainHandler.post {
                if (released) return@post
                controller.errorMessage = msg
            }
        }

        @JavascriptInterface
        fun prepareNativeAudio(@Suppress("UNUSED_PARAMETER") musicUrl: String): Boolean {
            val musicId = currentMusicId
            if (musicId < 0) return false
            val file = ChartPreviewAssets.localMusicFile(context, musicId)
            if (!file.isFile || file.length() == 0L) return false
            return synchronized(nativeLock) {
                releaseNativePlayerLocked()
                runCatching {
                    val mp = MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .build(),
                        )
                        setDataSource(file.absolutePath)
                        prepare()
                        setVolume(MUSIC_VOL, MUSIC_VOL)
                        setOnSeekCompleteListener {
                            synchronized(nativeLock) {
                                if (!nativeSeekPlayPending) return@synchronized
                                nativeSeekPlayPending = false
                                runCatching {
                                    playbackParams = playbackParams.setSpeed(nativePendingSpeed)
                                    setVolume(nativePendingVolume, nativePendingVolume)
                                    if (!isPlaying) start()
                                }
                            }
                        }
                    }
                    nativePlayer = mp
                    nativeSpeed = 1.0f
                    nativeSeekPlayPending = false
                    true
                }.getOrElse {
                    releaseNativePlayerLocked()
                    false
                }
            }
        }

        @JavascriptInterface
        fun nativeAudioPlay(targetSec: Double, playbackSpeed: Float, volume: Float) {
            synchronized(nativeLock) {
                val mp = nativePlayer ?: return
                runCatching {
                    val speed = playbackSpeed.coerceIn(0.25f, 2.0f)
                    val vol = volume.coerceIn(0f, 1f)
                    nativeSpeed = speed
                    nativePendingSpeed = speed
                    nativePendingVolume = vol
                    mp.setVolume(vol, vol)
                    val targetMs = (targetSec * 1000.0).roundToInt().coerceIn(0, max(0, mp.duration - 50))
                    if (!mp.isPlaying && kotlin.math.abs(mp.currentPosition - targetMs) <= 120) {
                        nativeSeekPlayPending = false
                        mp.playbackParams = mp.playbackParams.setSpeed(speed)
                        mp.start()
                    } else {
                        if (mp.isPlaying) mp.pause()
                        nativeSeekPlayPending = true
                        mp.seekTo(targetMs)
                    }
                }
            }
        }

        @JavascriptInterface
        fun nativeAudioPause() {
            synchronized(nativeLock) {
                nativeSeekPlayPending = false
                val mp = nativePlayer ?: return
                runCatching { if (mp.isPlaying) mp.pause() }
            }
        }

        @JavascriptInterface
        fun nativeAudioSeek(targetSec: Double) {
            synchronized(nativeLock) {
                nativeSeekPlayPending = false
                val mp = nativePlayer ?: return
                runCatching {
                    val targetMs = (targetSec * 1000.0).roundToInt().coerceIn(0, max(0, mp.duration - 50))
                    mp.seekTo(targetMs)
                }
            }
        }

        @JavascriptInterface
        fun nativeAudioSetSpeed(playbackSpeed: Float) {
            synchronized(nativeLock) {
                val mp = nativePlayer ?: return
                runCatching {
                    nativeSpeed = playbackSpeed.coerceIn(0.25f, 2.0f)
                    nativePendingSpeed = nativeSpeed
                    if (mp.isPlaying) {
                        mp.playbackParams = mp.playbackParams.setSpeed(nativeSpeed)
                    }
                }
            }
        }

        @JavascriptInterface
        fun nativeAudioSetVolume(volume: Float) {
            synchronized(nativeLock) {
                val mp = nativePlayer ?: return
                runCatching {
                    val v = volume.coerceIn(0f, 1f)
                    nativePendingVolume = v
                    mp.setVolume(v, v)
                }
            }
        }

        @JavascriptInterface
        fun getNativeAudioPositionSec(): Double {
            return synchronized(nativeLock) {
                val mp = nativePlayer ?: return@synchronized -1.0
                runCatching {
                    if (mp.isPlaying) mp.currentPosition / 1000.0 else -1.0
                }.getOrDefault(-1.0)
            }
        }
    }
}

@Composable
fun EmbeddedChartPreview(
    target: EmbeddedPreviewTarget?,
    startBeat: Double,
    endBeat: Double,
    requestId: Int,
    autoplay: Boolean,
    controller: EmbeddedChartPreviewController,
    modifier: Modifier = Modifier,
) {
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val lifecycleOwner = LocalLifecycleOwner.current
    val session = remember { EmbeddedChartPreviewSession(appContext, controller) }

    DisposableEffect(session) {
        controller.session = session
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                controller.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (controller.session === session) controller.session = null
            session.release()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx -> session.createView(ctx) },
        update = { _ ->
            session.update(target, startBeat, endBeat, requestId, autoplay)
        },
    )
}
