package com.maimai.favpoc

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Bundle
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.NestedScrollView
import com.maimai.favpoc.data.ChartAnalysisData
import com.maimai.favpoc.data.ChartPreviewAssets
import com.maimai.favpoc.data.ChartType
import com.maimai.favpoc.data.PeakSectionData
import com.maimai.favpoc.data.PlaybackStateData
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.data.chartOptions
import com.maimai.favpoc.data.chartTypeLabel
import com.maimai.favpoc.data.difficultyColor
import com.maimai.favpoc.data.difficultyShortName
import com.maimai.favpoc.data.difficultyTextColor
import com.maimai.favpoc.data.formatFitDs
import com.maimai.favpoc.data.parseChartAnalysisJson
import com.maimai.favpoc.data.parsePlaybackStateJson
import com.maimai.favpoc.data.songFromJson
import com.maimai.favpoc.data.toJson
import com.maimai.favpoc.ui.components.ChartDsBadge
import com.maimai.favpoc.ui.components.ChartTypeBadge
import com.maimai.favpoc.ui.theme.MaiMateTheme
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.Sky
import com.maimai.favpoc.ui.theme.Teal
import com.maimai.favpoc.ui.theme.toComposeColor
import org.json.JSONObject
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val LightBg = Color(0xFFF4F6FB)
private val LightCard = Color(0xFFFFFFFF)
private val LightSurface = Color(0xFFEDF1F7)
private val LightMuted = Color(0xFF64748B)
private val LightText = Color(0xFF0F172A)
private val LightSkyText = Color(0xFF0284C7)

private data class TimelineProgress(
    val currentMs: Double = 0.0,
    val totalDurationMs: Double = 0.0,
)

private enum class PreviewTab(val label: String) {
    ANALYSIS("节奏分析"),
    LISTEN("精听"),
    SETTINGS("播放设置"),
}

private enum class ListeningFocusOption(val key: String, val label: String) {
    NORMAL("normal", "原声"),
    VOCAL("vocal", "突出人声/旋律"),
    DRUM("drum", "突出鼓点"),
}

private enum class MirrorOption(val key: String, val label: String) {
    NONE("none", "无镜像"),
    HORIZONTAL("horizontal", "左右镜像"),
    VERTICAL("vertical", "上下镜像"),
    ROTATE180("rotate180", "旋转 180°"),
}

class ChartPreviewActivity : ComponentActivity() {
    private var webView: WebView? = null
    private var previewScrollView: NestedScrollView? = null
    private lateinit var song: Song

    private var activeType by mutableStateOf(ChartType.DX)
    private var activeLevelIndex by mutableStateOf(3)
    private var pageReady by mutableStateOf(false)
    private var analysis by mutableStateOf<ChartAnalysisData?>(null)
    private var playback by mutableStateOf(PlaybackStateData())
    /** 时间轴进度单独成 State，只让时间轴本身按 10Hz 重组，不带着整个面板刷新。 */
    private val timelineProgress = mutableStateOf(TimelineProgress())
    private var audioStatus by mutableStateOf("loading")
    private var audioErrorMsg by mutableStateOf<String?>(null)
    private var errorMsg by mutableStateOf<String?>(null)
    private var downloadGeneration = 0
    @Volatile
    private var activeDownloadMusicId: Int? = null

    private val nativeLock = Any()
    private var nativePlayer: MediaPlayer? = null
    private var nativeSpeed = 1.0f
    /** seekTo 是异步的；等 seek 完成后再 start，避免从旧位置先播一下。 */
    private var nativeSeekPlayPending = false
    private var nativePendingSpeed = 1.0f
    private var nativePendingVolume = 1.0f

    private var activeTab by mutableStateOf(PreviewTab.ANALYSIS)

    private var speed by mutableFloatStateOf(1.0f)
    private var preservePitch by mutableStateOf(true)
    private var listeningFocus by mutableStateOf(ListeningFocusOption.NORMAL)
    private var answerMuted by mutableStateOf(false)
    private var hiSpeed by mutableFloatStateOf(6.5f)
    private var mirror by mutableStateOf(MirrorOption.NONE)
    private var musicVol by mutableFloatStateOf(0.85f)
    private var answerVol by mutableFloatStateOf(0.65f)
    private var judgeVol by mutableFloatStateOf(0.35f)
    private var loopStartBeat by mutableStateOf<Double?>(null)
    private var loopEndBeat by mutableStateOf<Double?>(null)

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )

        val songJsonStr = intent.getStringExtra(EXTRA_SONG_JSON)
        val parsedSong = songJsonStr?.let { runCatching { songFromJson(JSONObject(it)) }.getOrNull() }
        if (parsedSong == null) {
            finish()
            return
        }
        song = parsedSong
        activeType = if (intent.getStringExtra(EXTRA_CHART_TYPE) == "DX") ChartType.DX else ChartType.SD
        activeLevelIndex = intent.getIntExtra(EXTRA_LEVEL_INDEX, 3)

        // Prefetch .txt chart and start audio caching via raced DoH + parallel Range while WebView boots
        ChartPreviewAssets.prefetchChart(this, ChartPreviewAssets.chartIdFor(song.id, activeType))
        val initialMusicId = ChartPreviewAssets.musicIdFor(song.id)
        if (!ChartPreviewAssets.hasCachedMusic(this, initialMusicId)) {
            startMusicDownload(initialMusicId)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(AndroidColor.parseColor("#F4F6FB"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        // Top Header + Difficulty Bar (native ComposeView, pinned at top)
        val headerView = ComposeView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            setContent {
                MaiMateTheme {
                    PreviewHeaderSection(
                        song = song,
                        activeType = activeType,
                        activeLevelIndex = activeLevelIndex,
                        audioStatus = audioStatus,
                        onBack = { finish() },
                        onRetryAudio = ::retryAudioLoad,
                        onSelectChart = { type, lvl ->
                            activeType = type
                            activeLevelIndex = lvl
                            if (pageReady) loadChartInPlayer(type, lvl)
                        },
                    )
                }
            }
        }
        root.addView(headerView)

        // Direct native WebView container inside a scrollable content area so Rhythm Analysis &
        // Settings scroll comfortably across the whole viewport instead of a tiny bottom slit.
        val dm = resources.displayMetrics
        val density = dm.density
        val maxStageSide = min(
            dm.widthPixels - (32 * density).roundToInt(),
            (dm.heightPixels * 0.36f).roundToInt(),
        )
        // Unified rhythm strip (chart track + rhythm lane) needs room below the circular chart.
        val stripReservePx = (160 * density).roundToInt()
        val playerHeightPx = maxStageSide + stripReservePx

        val webContainer = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                playerHeightPx,
            )
            setBackgroundColor(AndroidColor.parseColor("#F4F6FB"))
        }

        val loader = ChartPreviewAssets.createAssetLoader(this)
        val wv = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
            setBackgroundColor(AndroidColor.parseColor("#F4F6FB"))
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                useWideViewPort = false
                loadWithOverviewMode = false
                cacheMode = WebSettings.LOAD_DEFAULT
            }
            addJavascriptInterface(
                object {
                    @JavascriptInterface
                    fun onChartAnalysis(json: String) {
                        parseChartAnalysisJson(json)?.let { parsed ->
                            runOnUiThread {
                                analysis = parsed
                            }
                        }
                    }

                    @JavascriptInterface
                    fun onPlaybackState(json: String) {
                        parsePlaybackStateJson(json)?.let { parsed ->
                            runOnUiThread {
                                val prev = playback
                                val structuralChanged =
                                    prev.isPlaying != parsed.isPlaying ||
                                        prev.measure != parsed.measure ||
                                        prev.totalBeats != parsed.totalBeats ||
                                        prev.totalDurationMs != parsed.totalDurationMs ||
                                        prev.playbackSpeed != parsed.playbackSpeed ||
                                        prev.hiSpeed != parsed.hiSpeed
                                if (structuralChanged) {
                                    playback = parsed
                                }
                                timelineProgress.value = TimelineProgress(
                                    currentMs = parsed.currentMs,
                                    totalDurationMs = parsed.totalDurationMs,
                                )
                            }
                        }
                    }

                    @JavascriptInterface
                    fun onAudioStatus(json: String) {
                        val parsed = runCatching { JSONObject(json) }.getOrNull()
                        val status = parsed?.optString("status").orEmpty().ifBlank { "error" }
                        val msg = parsed?.optString("message")?.takeIf { it.isNotBlank() }
                        runOnUiThread {
                            audioStatus = status
                            audioErrorMsg = if (status == "error") msg else null
                        }
                    }

                    @JavascriptInterface
                    fun onError(msg: String) {
                        runOnUiThread { errorMsg = msg }
                    }

                    @JavascriptInterface
                    fun prepareNativeAudio(@Suppress("UNUSED_PARAMETER") musicUrl: String): Boolean {
                        val file = ChartPreviewAssets.localMusicFile(
                            applicationContext,
                            ChartPreviewAssets.musicIdFor(song.id),
                        )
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
                                    setVolume(musicVol, musicVol)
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
                                nativeSpeed = speed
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
                                    // 已经停在目标位置，直接开始，避免 seek 回调带来的额外延迟。
                                    nativeSeekPlayPending = false
                                    mp.playbackParams = mp.playbackParams.setSpeed(speed)
                                    mp.start()
                                } else {
                                    // 先暂停，等 seekTo 完成后再由 OnSeekCompleteListener 启动。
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
                },
                "AndroidBridge",
            )
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
                    if (consoleMessage.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                        runOnUiThread {
                            if (errorMsg == null) errorMsg = consoleMessage.message()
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

                override fun onPageFinished(view: WebView, url: String?) {
                    pageReady = true
                    loadChartInPlayer(activeType, activeLevelIndex)
                }
            }
            loadUrl(ChartPreviewAssets.playerPageUrl())
        }
        webView = wv
        webContainer.addView(wv)

        // Bottom Controls + Rhythm Analysis ComposeView (wrapped at full natural height inside scrollView)
        val bottomView = ComposeView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            setContent {
                MaiMateTheme {
                    PreviewBottomSection(
                        analysis = analysis,
                        playback = playback,
                        timelineProgress = timelineProgress,
                        errorMsg = errorMsg,
                        audioErrorMsg = if (audioStatus == "error") audioErrorMsg else null,
                        activeTab = activeTab,
                        onTabChange = { activeTab = it },
                        onRetryLoad = { loadChartInPlayer(activeType, activeLevelIndex) },
                        onRetryAudio = ::retryAudioLoad,
                        speed = speed,
                        onSpeedChange = { s ->
                            speed = s
                            evalJs("window.ChartPlayer?.setPlaybackSpeed($s)")
                        },
                        preservePitch = preservePitch,
                        onPreservePitchChange = { enabled ->
                            preservePitch = enabled
                            evalJs("window.ChartPlayer?.setPreservePitch($enabled)")
                        },
                        listeningFocus = listeningFocus,
                        onListeningFocusChange = { focus ->
                            listeningFocus = focus
                            evalJs("window.ChartPlayer?.setListeningFocus(${JSONObject.quote(focus.key)})")
                        },
                        answerMuted = answerMuted,
                        onToggleAnswerMute = {
                            answerMuted = !answerMuted
                            val effAnswer = if (answerMuted) 0f else answerVol
                            evalJs("window.ChartPlayer?.setVolumes($musicVol, $effAnswer, $judgeVol)")
                        },
                        onApplyListeningMix = {
                            musicVol = 1.0f
                            answerVol = 0.90f
                            judgeVol = 0.0f
                            answerMuted = false
                            evalJs("window.ChartPlayer?.setVolumes(1.0, 0.9, 0.0)")
                        },
                        hiSpeed = hiSpeed,
                        onHiSpeedChange = { hs ->
                            hiSpeed = hs
                            evalJs("window.ChartPlayer?.setHiSpeed($hs)")
                        },
                        mirror = mirror,
                        onMirrorChange = { m ->
                            mirror = m
                            evalJs("window.ChartPlayer?.setMirrorMode(${JSONObject.quote(m.key)})")
                        },
                        musicVol = musicVol,
                        answerVol = answerVol,
                        judgeVol = judgeVol,
                        onVolumesChange = { mVol, aVol, jVol ->
                            musicVol = mVol
                            answerVol = aVol
                            judgeVol = jVol
                            if (aVol > 0.01f) answerMuted = false
                            val effAnswer = if (answerMuted) 0f else aVol
                            evalJs("window.ChartPlayer?.setVolumes($mVol, $effAnswer, $jVol)")
                        },
                        loopStartBeat = loopStartBeat,
                        loopEndBeat = loopEndBeat,
                        onSetLoop = ::applyLoop,
                        onPracticePeak = ::practicePeakSection,
                        onJumpAndScrollTop = { beat ->
                            evalJs("window.ChartPlayer?.seekBeat($beat)")
                            previewScrollView?.smoothScrollTo(0, 0)
                        },
                        onStepMeasure = { d -> evalJs("window.ChartPlayer?.stepMeasure($d)") },
                        onStepNote = { d -> evalJs("window.ChartPlayer?.stepNote($d)") },
                        onTogglePlay = { evalJs("window.ChartPlayer?.togglePlay()") },
                        onPauseForScrub = { evalJs("window.ChartPlayer?.pause()") },
                        onSeekProgress = { progress ->
                            evalJs("window.ChartPlayer?.seekProgress($progress)")
                        },
                        onResumeAfterScrub = { evalJs("window.ChartPlayer?.play()") },
                    )
                }
            }
        }

        val scrollContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(AndroidColor.parseColor("#F4F6FB"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
            addView(webContainer)
            addView(bottomView)
        }

        val sv = PreviewScrollView(this, webContainer, stripReservePx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f,
            )
            isFillViewport = true
            overScrollMode = android.view.View.OVER_SCROLL_IF_CONTENT_SCROLLS
            addView(scrollContent)
        }
        previewScrollView = sv
        root.addView(sv)

        setContentView(root)
    }

    override fun onPause() {
        super.onPause()
        evalJs("window.ChartPlayer?.pause()")
        synchronized(nativeLock) {
            runCatching { if (nativePlayer?.isPlaying == true) nativePlayer?.pause() }
        }
    }

    override fun onDestroy() {
        synchronized(nativeLock) {
            releaseNativePlayerLocked()
        }
        webView?.apply {
            stopLoading()
            loadUrl("about:blank")
            destroy()
        }
        webView = null
        super.onDestroy()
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

    private fun evalJs(script: String) {
        val wv = webView ?: return
        wv.post { wv.evaluateJavascript(script, null) }
    }

    private fun startMusicDownload(musicId: Int) {
        val gen = ++downloadGeneration
        activeDownloadMusicId = musicId
        val cachedMusicUrl = ChartPreviewAssets.cachedMusicUrl(musicId)
        audioStatus = "loading"
        audioErrorMsg = null
        thread(isDaemon = true, name = "preview-music-$musicId-$gen") {
            val (code, err) = ChartPreviewAssets.ensureMusicCached(applicationContext, musicId)
            if (gen != downloadGeneration) return@thread
            activeDownloadMusicId = null
            runOnUiThread {
                if (gen != downloadGeneration) return@runOnUiThread
                if (code == 200) {
                    if (pageReady) {
                        audioStatus = "decoding"
                        audioErrorMsg = null
                        evalJs("window.ChartPlayer?.reloadAudio(${JSONObject.quote(cachedMusicUrl)})")
                    }
                } else {
                    audioStatus = "error"
                    audioErrorMsg = audioErrorText(code, err)
                }
            }
        }
    }

    private fun audioErrorText(code: Int, err: String?): String {
        val raw = err?.trim().orEmpty()
        LogBus.log("音频加载失败: HTTP $code ${if (raw.isNotEmpty()) raw else ""}".trim())
        return when {
            raw.contains("Timeout", ignoreCase = true) || raw.contains("超时") ->
                "网络超时，已自动重试仍未完成，请检查网络后重试"
            raw.contains("连接过慢") -> "网络连接过慢，请切换网络后重试"
            raw.contains("UnknownHost", ignoreCase = true) -> "无法解析素材服务器，请检查网络"
            raw.contains("incomplete", ignoreCase = true) -> "下载中断，进度已保留，点击重试可续传"
            code == 404 -> "该曲目暂无音频资源"
            raw.isNotEmpty() -> raw
            else -> "HTTP $code"
        }
    }

    private fun retryAudioLoad() {
        val musicId = ChartPreviewAssets.musicIdFor(song.id)
        if (ChartPreviewAssets.hasCachedMusic(applicationContext, musicId)) {
            audioStatus = "decoding"
            audioErrorMsg = null
            evalJs("window.ChartPlayer?.reloadAudio(${JSONObject.quote(ChartPreviewAssets.cachedMusicUrl(musicId))})")
        } else {
            startMusicDownload(musicId)
        }
    }

    private fun loadChartInPlayer(type: ChartType, levelIdx: Int) {
        analysis = null
        errorMsg = null
        timelineProgress.value = TimelineProgress()
        synchronized(nativeLock) {
            releaseNativePlayerLocked()
        }
        loopStartBeat = null
        loopEndBeat = null

        val chartId = ChartPreviewAssets.chartIdFor(song.id, type)
        val musicId = ChartPreviewAssets.musicIdFor(song.id)
        ChartPreviewAssets.prefetchChart(this, chartId)

        val cachedChartUrl = ChartPreviewAssets.cachedChartUrl(chartId)
        val cachedMusicUrl = ChartPreviewAssets.cachedMusicUrl(musicId)
        val cachedMusicReady = ChartPreviewAssets.hasCachedMusic(applicationContext, musicId)
        val effAnswer = if (answerMuted) 0f else answerVol

        if (cachedMusicReady) {
            downloadGeneration++
            activeDownloadMusicId = null
            audioStatus = "decoding"
            audioErrorMsg = null
        }

        val loadExpr = if (cachedMusicReady) {
            "window.ChartPlayer?.load(${JSONObject.quote(cachedChartUrl)}, ${JSONObject.quote(cachedMusicUrl)}, $levelIdx);"
        } else {
            "window.ChartPlayer?.loadChart(${JSONObject.quote(cachedChartUrl)}, $levelIdx);"
        }

        evalJs(
            loadExpr +
                "window.ChartPlayer?.setPlaybackSpeed($speed);" +
                "window.ChartPlayer?.setPreservePitch($preservePitch);" +
                "window.ChartPlayer?.setListeningFocus(${JSONObject.quote(listeningFocus.key)});" +
                "window.ChartPlayer?.setHiSpeed($hiSpeed);" +
                "window.ChartPlayer?.setMirrorMode(${JSONObject.quote(mirror.key)});" +
                "window.ChartPlayer?.setVolumes($musicVol, $effAnswer, $judgeVol);" +
                "window.ChartPlayer?.setLoopRange(null, null);",
        )

        if (!cachedMusicReady && activeDownloadMusicId != musicId) {
            startMusicDownload(musicId)
        }
    }

    private fun applyLoop(startBeat: Double?, endBeat: Double?) {
        loopStartBeat = startBeat
        loopEndBeat = endBeat
        val s = startBeat?.toString() ?: "null"
        val e = endBeat?.toString() ?: "null"
        evalJs("window.ChartPlayer?.setLoopRange($s, $e)")
    }

    private fun practicePeakSection(peak: PeakSectionData) {
        applyLoop(peak.startBeat, peak.endBeat)
        evalJs("window.ChartPlayer?.seekBeat(${peak.startBeat}); window.ChartPlayer?.play();")
        previewScrollView?.smoothScrollTo(0, 0)
    }

    companion object {
        private const val EXTRA_SONG_JSON = "extra_song_json"
        private const val EXTRA_CHART_TYPE = "extra_chart_type"
        private const val EXTRA_LEVEL_INDEX = "extra_level_index"

        fun launch(context: Context, song: Song, chartType: ChartType, levelIndex: Int) {
            val intent = Intent(context, ChartPreviewActivity::class.java).apply {
                putExtra(EXTRA_SONG_JSON, song.toJson().toString())
                putExtra(EXTRA_CHART_TYPE, chartType.name)
                putExtra(EXTRA_LEVEL_INDEX, levelIndex)
            }
            context.startActivity(intent)
        }
    }
}

/**
 * Scroll container that yields touch interception when the user grabs the WebView's bottom
 * rhythm strip so horizontal scrubbing is never hijacked by vertical page scrolling.
 */
private class PreviewScrollView(
    context: Context,
    private val webContainer: ViewGroup,
    private val stripReservePx: Int,
) : NestedScrollView(context) {
    private var touchInStrip = false

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val stripBottom = webContainer.bottom - scrollY
                val stripTop = stripBottom - stripReservePx
                touchInStrip = ev.y in stripTop.toFloat()..stripBottom.toFloat()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val wasStrip = touchInStrip
                touchInStrip = false
                if (wasStrip) return false
            }
        }
        if (touchInStrip) return false
        return super.onInterceptTouchEvent(ev)
    }
}

@Composable
private fun PreviewHeaderSection(
    song: Song,
    activeType: ChartType,
    activeLevelIndex: Int,
    audioStatus: String,
    onBack: () -> Unit,
    onRetryAudio: () -> Unit,
    onSelectChart: (ChartType, Int) -> Unit,
) {
    val options = remember(song.id) { chartOptions(song) }
    val activeChart = remember(song, activeType, activeLevelIndex) {
        song.chart(activeType, activeLevelIndex)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(LightBg),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(LightSurface)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "关闭",
                    tint = LightText,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    song.title,
                    color = LightText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChartTypeBadge(type = activeType, compact = true)
                    Spacer(Modifier.width(5.dp))
                    ChartDsBadge(
                        levelIndex = activeLevelIndex,
                        ds = activeChart?.ds,
                        compact = true,
                    )
                    val fit = activeChart?.fitDs
                    if (fit != null && fit > 0.0) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "拟合 ${formatFitDs(fit)}",
                            color = LightMuted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    if (audioStatus == "error") {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "音频失败·重试",
                            color = Color(0xFFB91C1C),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFFFEE2E2))
                                .clickable(onClick = onRetryAudio)
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            options.forEach { opt ->
                val selected = opt.type == activeType && opt.levelIndex == activeLevelIndex
                val diffColor = difficultyColor(opt.levelIndex).toComposeColor()
                val diffText = difficultyTextColor(opt.levelIndex).toComposeColor()
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) diffColor else LightSurface)
                        .border(
                            width = if (selected) 1.2.dp else 0.7.dp,
                            color = if (selected) Color.White.copy(alpha = 0.7f) else Color(0xFF0F172A).copy(alpha = 0.1f),
                            shape = CircleShape,
                        )
                        .clickable { onSelectChart(opt.type, opt.levelIndex) }
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${chartTypeLabel(opt.type)} ${difficultyShortName(opt.levelIndex)} ${String.format(Locale.US, "%.1f", opt.ds)}",
                        color = if (selected) diffText else LightMuted,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Black else FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewBottomSection(
    analysis: ChartAnalysisData?,
    playback: PlaybackStateData,
    timelineProgress: State<TimelineProgress>,
    errorMsg: String?,
    audioErrorMsg: String?,
    activeTab: PreviewTab,
    onTabChange: (PreviewTab) -> Unit,
    onRetryLoad: () -> Unit,
    onRetryAudio: () -> Unit,
    speed: Float,
    onSpeedChange: (Float) -> Unit,
    preservePitch: Boolean,
    onPreservePitchChange: (Boolean) -> Unit,
    listeningFocus: ListeningFocusOption,
    onListeningFocusChange: (ListeningFocusOption) -> Unit,
    answerMuted: Boolean,
    onToggleAnswerMute: () -> Unit,
    onApplyListeningMix: () -> Unit,
    hiSpeed: Float,
    onHiSpeedChange: (Float) -> Unit,
    mirror: MirrorOption,
    onMirrorChange: (MirrorOption) -> Unit,
    musicVol: Float,
    answerVol: Float,
    judgeVol: Float,
    onVolumesChange: (Float, Float, Float) -> Unit,
    loopStartBeat: Double?,
    loopEndBeat: Double?,
    onSetLoop: (Double?, Double?) -> Unit,
    onPracticePeak: (PeakSectionData) -> Unit,
    onJumpAndScrollTop: (Double) -> Unit,
    onStepMeasure: (Int) -> Unit,
    onStepNote: (Int) -> Unit,
    onTogglePlay: () -> Unit,
    onPauseForScrub: () -> Unit,
    onSeekProgress: (Double) -> Unit,
    onResumeAfterScrub: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(LightBg),
    ) {
        PlaybackTimeline(
            progressState = timelineProgress,
            isPlaying = playback.isPlaying,
            onPauseForScrub = onPauseForScrub,
            onSeekProgress = onSeekProgress,
            onResumeAfterScrub = onResumeAfterScrub,
        )
        TransportBar(
            playback = playback,
            speed = speed,
            hasLoop = loopStartBeat != null && loopEndBeat != null,
            onStepMeasure = onStepMeasure,
            onTogglePlay = onTogglePlay,
            onCycleSpeed = {
                val steps = listOf(1.0f, 0.75f, 0.5f, 1.25f)
                val idx = steps.indexOfFirst { kotlin.math.abs(it - speed) < 0.05f }
                onSpeedChange(steps[(idx + 1) % steps.size])
            },
            onToggleLoopQuick = {
                if (loopStartBeat != null && loopEndBeat != null) {
                    onSetLoop(null, null)
                } else {
                    val m = max(1, playback.measure)
                    onSetLoop(m * 4.0, (m + 4) * 4.0)
                }
            },
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PreviewTab.entries.forEach { tab ->
                val active = tab == activeTab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) Pink else LightSurface)
                        .clickable { onTabChange(tab) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        tab.label,
                        color = if (active) Color.White else LightMuted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (audioErrorMsg != null && errorMsg == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFFEE2E2))
                        .border(0.7.dp, Color(0xFFFCA5A5).copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "音频加载失败：$audioErrorMsg",
                        color = Color(0xFFB91C1C),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Pink)
                            .clickable(onClick = onRetryAudio)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text("重试音频", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (errorMsg != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(LightCard)
                        .border(0.7.dp, Color(0xFFFCA5A5).copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        errorMsg,
                        color = Color(0xFFB91C1C),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Pink)
                            .clickable(onClick = onRetryLoad)
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    ) {
                        Text(
                            "重新加载",
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            } else if (activeTab == PreviewTab.ANALYSIS) {
                AnalysisPanel(
                    analysis = analysis,
                    onPracticePeak = onPracticePeak,
                    onJumpBeat = onJumpAndScrollTop,
                )
            } else if (activeTab == PreviewTab.LISTEN) {
                ListeningPanel(
                    speed = speed,
                    onSpeedChange = onSpeedChange,
                    preservePitch = preservePitch,
                    onPreservePitchChange = onPreservePitchChange,
                    listeningFocus = listeningFocus,
                    onListeningFocusChange = onListeningFocusChange,
                    musicVol = musicVol,
                    answerVol = answerVol,
                    answerMuted = answerMuted,
                    onToggleAnswerMute = onToggleAnswerMute,
                    onApplyListeningMix = onApplyListeningMix,
                    onMusicVolChange = { onVolumesChange(it, answerVol, judgeVol) },
                    onAnswerVolChange = { onVolumesChange(musicVol, it, judgeVol) },
                    currentMeasure = playback.measure,
                    loopStartBeat = loopStartBeat,
                    loopEndBeat = loopEndBeat,
                    onSetLoop = onSetLoop,
                    onStepNote = onStepNote,
                )
            } else {
                SettingsPanel(
                    speed = speed,
                    onSpeedChange = onSpeedChange,
                    hiSpeed = hiSpeed,
                    onHiSpeedChange = onHiSpeedChange,
                    mirror = mirror,
                    onMirrorChange = onMirrorChange,
                    musicVol = musicVol,
                    answerVol = answerVol,
                    judgeVol = judgeVol,
                    onVolumesChange = onVolumesChange,
                    currentMeasure = playback.measure,
                    loopStartBeat = loopStartBeat,
                    loopEndBeat = loopEndBeat,
                    onSetLoopA = {
                        val b = max(1, playback.measure) * 4.0
                        val end = loopEndBeat?.takeIf { it > b } ?: (b + 16.0)
                        onSetLoop(b, end)
                    },
                    onSetLoopB = {
                        val b = max(2, playback.measure + 1) * 4.0
                        val start = loopStartBeat?.takeIf { it < b } ?: max(4.0, b - 16.0)
                        onSetLoop(start, b)
                    },
                    onClearLoop = { onSetLoop(null, null) },
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

private fun formatPlaybackMs(ms: Double): String {
    val totalSeconds = (max(0.0, ms) / 1000.0).roundToInt()
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}

@Composable
private fun PlaybackTimeline(
    progressState: State<TimelineProgress>,
    isPlaying: Boolean,
    onPauseForScrub: () -> Unit,
    onSeekProgress: (Double) -> Unit,
    onResumeAfterScrub: () -> Unit,
) {
    val progress = progressState.value
    val totalMs = progress.totalDurationMs
    val liveFraction = if (totalMs > 0.0) {
        (progress.currentMs / totalMs).coerceIn(0.0, 1.0).toFloat()
    } else {
        0f
    }
    var scrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var resumeAfterScrub by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            formatPlaybackMs(if (scrubbing) scrubFraction * totalMs else progress.currentMs),
            color = LightMuted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(40.dp),
        )
        Slider(
            value = if (scrubbing) scrubFraction else liveFraction,
            onValueChange = { newFraction ->
                if (!scrubbing) {
                    scrubbing = true
                    scrubFraction = newFraction
                    resumeAfterScrub = isPlaying
                    if (isPlaying) onPauseForScrub()
                } else {
                    scrubFraction = newFraction
                }
                onSeekProgress(newFraction.toDouble())
            },
            onValueChangeFinished = {
                val shouldResume = resumeAfterScrub
                scrubbing = false
                resumeAfterScrub = false
                if (shouldResume) onResumeAfterScrub()
            },
            valueRange = 0f..1f,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = Pink,
                activeTrackColor = Pink,
                inactiveTrackColor = LightSurface,
            ),
        )
        Text(
            formatPlaybackMs(totalMs),
            color = LightMuted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            modifier = Modifier.width(40.dp),
        )
    }
}

@Composable
private fun TransportBar(
    playback: PlaybackStateData,
    speed: Float,
    hasLoop: Boolean,
    onStepMeasure: (Int) -> Unit,
    onTogglePlay: () -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleLoopQuick: () -> Unit,
) {
    val totalMeasures = max(1, (playback.totalBeats / 4.0).roundToInt() - 1)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(LightSurface)
                .clickable(onClick = onCycleSpeed)
                .padding(horizontal = 9.dp, vertical = 6.dp),
        ) {
            Text(
                "${String.format(Locale.US, "%.2g", speed)}x",
                color = LightSkyText,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        Spacer(Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (hasLoop) Pink.copy(alpha = 0.22f) else LightSurface)
                .border(
                    0.8.dp,
                    if (hasLoop) Pink else Color.Transparent,
                    CircleShape,
                )
                .clickable(onClick = onToggleLoopQuick)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Repeat,
                    contentDescription = "AB 循环",
                    tint = if (hasLoop) Pink else LightMuted,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    "AB",
                    color = if (hasLoop) Pink else LightMuted,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(LightSurface)
                .clickable { onStepMeasure(-1) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.FastRewind, contentDescription = "上一小节", tint = LightText, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(Pink)
                .clickable(onClick = onTogglePlay),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (playback.isPlaying) "暂停" else "播放",
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(LightSurface)
                .clickable { onStepMeasure(1) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.FastForward, contentDescription = "下一小节", tint = LightText, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.weight(1f))
        Text(
            "${playback.measure}/$totalMeasures",
            color = LightMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnalysisPanel(
    analysis: ChartAnalysisData?,
    onPracticePeak: (PeakSectionData) -> Unit,
    onJumpBeat: (Double) -> Unit,
) {
    if (analysis == null) {
        Text("正在分析谱面节奏…", color = LightMuted, fontSize = 12.sp, modifier = Modifier.padding(8.dp))
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (analysis.patterns.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                analysis.patterns.forEach { tag ->
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Pink.copy(alpha = 0.16f))
                            .border(0.7.dp, Pink.copy(alpha = 0.45f), CircleShape)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                    ) {
                        Text(tag, color = Color(0xFFB01E57), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (analysis.peakSections.isNotEmpty()) {
            SectionCard(title = "高密爆发段 Top ${analysis.peakSections.size}") {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    analysis.peakSections.forEachIndexed { idx, p ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(LightSurface)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "#${idx + 1} · 第 ${p.startMeasure}~${p.endMeasure} 小节",
                                    color = LightText,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                                Text(
                                    "均值 ${p.avgNps} / 峰值 ${p.peakNps} NPS · ${p.noteCount} 物量" +
                                        if (p.breakCount > 0) " · ${p.breakCount} Break" else "",
                                    color = LightMuted,
                                    fontSize = 10.sp,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Teal.copy(alpha = 0.2f))
                                    .clickable { onPracticePeak(p) }
                                    .padding(horizontal = 9.dp, vertical = 5.dp),
                            ) {
                                Text("练这段", color = Teal, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }
        }

        if (analysis.subdivisions.isNotEmpty()) {
            SectionCard(title = "音符分音构成") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    analysis.subdivisions.forEach { s ->
                        val pct = (s.ratio * 100.0).roundToInt()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                s.label,
                                color = LightText,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.width(82.dp),
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(7.dp)
                                    .clip(CircleShape)
                                    .background(LightSurface),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(s.ratio.toFloat().coerceIn(0.03f, 1f))
                                        .height(7.dp)
                                        .clip(CircleShape)
                                        .background(if (s.label.contains("16") || s.label.contains("24") || s.label.contains("32")) Pink else Sky),
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "$pct%",
                                color = LightMuted,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(34.dp),
                            )
                        }
                    }
                }
            }
        }

        SectionCard(title = "物量与绝赞容错") {
            val c = analysis.counts
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StatChip("总连击", analysis.totalCombo)
                StatChip("Tap", c.tap)
                StatChip("Hold", c.hold)
                StatChip("Slide", c.slide)
                StatChip("Touch", c.touch + c.touchHold)
                StatChip("多押组", c.simultaneous)
                StatChip("EX", c.exTotal)
                StatChip("Break", c.breakTotal, highlight = Color(0xFFFB923C))
                StatChip("无保护 Break", c.breakUnprotected, highlight = Color(0xFFFBBF24))
            }
            if (c.breakTotal > 0) {
                Spacer(Modifier.height(8.dp))
                val perBreakExtra = 1.0 / c.breakTotal
                Text(
                    "共 ${c.breakTotal} 个绝赞（其中 ${c.breakUnprotected} 个无 EX 保护），单个绝赞额外分权重约 ${String.format(Locale.US, "%.3f%%", perBreakExtra)}。",
                    color = LightMuted,
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                )
            }
        }

        if (analysis.bpmChanges.isNotEmpty()) {
            SectionCard(title = "变速节点（点击跳转）") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    analysis.bpmChanges.forEach { ev ->
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(LightSurface)
                                .clickable { onJumpBeat(ev.beat) }
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                        ) {
                            Text(
                                "M${ev.measure} · BPM ${ev.bpm}",
                                color = LightText,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun StatChip(label: String, value: Int, highlight: Color = LightText) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(LightSurface)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$label ", color = LightMuted, fontSize = 10.sp)
        Text("$value", color = highlight, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListeningPanel(
    speed: Float,
    onSpeedChange: (Float) -> Unit,
    preservePitch: Boolean,
    onPreservePitchChange: (Boolean) -> Unit,
    listeningFocus: ListeningFocusOption,
    onListeningFocusChange: (ListeningFocusOption) -> Unit,
    musicVol: Float,
    answerVol: Float,
    answerMuted: Boolean,
    onToggleAnswerMute: () -> Unit,
    onApplyListeningMix: () -> Unit,
    onMusicVolChange: (Float) -> Unit,
    onAnswerVolChange: (Float) -> Unit,
    currentMeasure: Int,
    loopStartBeat: Double?,
    loopEndBeat: Double?,
    onSetLoop: (Double?, Double?) -> Unit,
    onStepNote: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionCard(title = "声音提纯（帮耳朵过滤杂音）") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                ListeningFocusOption.entries.forEach { opt ->
                    val active = opt == listeningFocus
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) Pink else LightSurface)
                            .clickable { onListeningFocusChange(opt) }
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                    ) {
                        Text(
                            opt.label,
                            color = if (active) Color.White else LightMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            Spacer(Modifier.height(7.dp))
            Text(
                when (listeningFocus) {
                    ListeningFocusOption.NORMAL -> "原声全频段：适合 1.0x 原速验收上机听感。"
                    ListeningFocusOption.VOCAL -> "突出立体声中间的人声咬字与主旋律，压低两侧伴奏混响与低频轰鸣。"
                    ListeningFocusOption.DRUM -> "只保留底鼓/低频节奏骨架，适合纯电音或抓不到鼓点的复杂段。"
                },
                color = LightMuted,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
            )
        }

        SectionCard(title = "保调慢放 & 原速验收") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    if (preservePitch) "保调模式：慢放保持人声原调" else "直出模式：不保调（鼓点起音更脆）",
                    color = LightMuted,
                    fontSize = 10.5.sp,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (preservePitch) Teal.copy(alpha = 0.24f) else LightSurface)
                        .border(
                            0.8.dp,
                            if (preservePitch) Teal else Color(0xFF0F172A).copy(alpha = 0.12f),
                            CircleShape,
                        )
                        .clickable { onPreservePitchChange(!preservePitch) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        if (preservePitch) "保调已开" else "原味直出",
                        color = if (preservePitch) Teal else LightMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
            Spacer(Modifier.height(9.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                listOf(0.5f, 0.6f, 0.75f, 0.85f, 1.0f).forEach { s ->
                    val isOneX = kotlin.math.abs(s - 1.0f) < 0.02f
                    val active = kotlin.math.abs(speed - s) < 0.02f
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                when {
                                    active && isOneX -> Teal
                                    active -> Pink
                                    else -> LightSurface
                                },
                            )
                            .clickable { onSpeedChange(s) }
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                    ) {
                        Text(
                            if (isOneX) "1.0x 原速验收" else "${String.format(Locale.US, "%.2g", s)}x",
                            color = if (active) Color.White else if (isOneX) Teal else LightMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        SectionCard(title = "正解音对照（分清采了哪几声）") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (answerMuted) LightSurface else Pink.copy(alpha = 0.22f))
                        .border(
                            0.8.dp,
                            if (answerMuted) Color(0xFF0F172A).copy(alpha = 0.1f) else Pink,
                            RoundedCornerShape(10.dp),
                        )
                        .clickable(onClick = onToggleAnswerMute)
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (answerMuted) "正解音已静音（盲听）" else "开着正解音对拍",
                        color = if (answerMuted) LightMuted else Color(0xFFB01E57),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(LightSurface)
                        .clickable(onClick = onApplyListeningMix)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("一键精听配比", color = LightSkyText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(6.dp))
            SliderRow(
                label = "原曲音量",
                valueText = "${(musicVol * 100).roundToInt()}%",
                value = musicVol,
                range = 0f..1f,
                onValueChange = onMusicVolChange,
            )
            SliderRow(
                label = "正解音",
                valueText = if (answerMuted) "静音" else "${(answerVol * 100).roundToInt()}%",
                value = if (answerMuted) 0f else answerVol,
                range = 0f..1f,
                onValueChange = onAnswerVolChange,
            )
        }

        SectionCard(title = "小段复读 & 逐音跳转（当前第 $currentMeasure 小节）") {
            val aMeasure = loopStartBeat?.let { (it / 4.0).roundToInt() }
            val bMeasure = loopEndBeat?.let { (it / 4.0).roundToInt() }
            Text(
                if (aMeasure != null && bMeasure != null) "当前复读：第 $aMeasure ~ $bMeasure 小节" else "提示：先点快速循环，慢听几遍再回 1.0x 原速验收",
                color = LightMuted,
                fontSize = 10.5.sp,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionBtn("循环 2 小节", modifier = Modifier.weight(1f)) {
                    val m = max(1, currentMeasure)
                    onSetLoop(m * 4.0, (m + 2) * 4.0)
                }
                ActionBtn("循环 4 小节", modifier = Modifier.weight(1f)) {
                    val m = max(1, currentMeasure)
                    onSetLoop(m * 4.0, (m + 4) * 4.0)
                }
                ActionBtn("清除", modifier = Modifier.weight(0.7f)) {
                    onSetLoop(null, null)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionBtn("‹ 上一个音符", modifier = Modifier.weight(1f)) { onStepNote(-1) }
                ActionBtn("下一个音符 ›", modifier = Modifier.weight(1f)) { onStepNote(1) }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsPanel(
    speed: Float,
    onSpeedChange: (Float) -> Unit,
    hiSpeed: Float,
    onHiSpeedChange: (Float) -> Unit,
    mirror: MirrorOption,
    onMirrorChange: (MirrorOption) -> Unit,
    musicVol: Float,
    answerVol: Float,
    judgeVol: Float,
    onVolumesChange: (Float, Float, Float) -> Unit,
    currentMeasure: Int,
    loopStartBeat: Double?,
    loopEndBeat: Double?,
    onSetLoopA: () -> Unit,
    onSetLoopB: () -> Unit,
    onClearLoop: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionCard(title = "播放倍速") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                listOf(0.5f, 0.6f, 0.75f, 0.85f, 1.0f, 1.25f, 1.5f).forEach { s ->
                    val active = kotlin.math.abs(speed - s) < 0.02f
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) Pink else LightSurface)
                            .clickable { onSpeedChange(s) }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            "${String.format(Locale.US, "%.2g", s)}x",
                            color = if (active) Color.White else LightMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        SectionCard(title = "AB 区间循环（当前第 $currentMeasure 小节）") {
            val aMeasure = loopStartBeat?.let { (it / 4.0).roundToInt() }
            val bMeasure = loopEndBeat?.let { (it / 4.0).roundToInt() }
            Text(
                if (aMeasure != null && bMeasure != null) "当前循环：第 $aMeasure ~ $bMeasure 小节" else "未设置 AB 循环",
                color = LightMuted,
                fontSize = 11.sp,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionBtn("设 A 点", modifier = Modifier.weight(1f), onClick = onSetLoopA)
                ActionBtn("设 B 点", modifier = Modifier.weight(1f), onClick = onSetLoopB)
                ActionBtn("清除", modifier = Modifier.weight(1f), onClick = onClearLoop)
            }
        }

        SectionCard(title = "镜像模式") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                MirrorOption.entries.forEach { m ->
                    val active = m == mirror
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) Pink else LightSurface)
                            .clickable { onMirrorChange(m) }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            m.label,
                            color = if (active) Color.White else LightMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        SectionCard(title = "流速与音量") {
            SliderRow(
                label = "音符流速",
                valueText = String.format(Locale.US, "%.1f", hiSpeed),
                value = hiSpeed,
                range = 3.0f..9.0f,
                onValueChange = onHiSpeedChange,
            )
            SliderRow(
                label = "音乐音量",
                valueText = "${(musicVol * 100).roundToInt()}%",
                value = musicVol,
                range = 0f..1f,
                onValueChange = { onVolumesChange(it, answerVol, judgeVol) },
            )
            SliderRow(
                label = "正解音",
                valueText = "${(answerVol * 100).roundToInt()}%",
                value = answerVol,
                range = 0f..1f,
                onValueChange = { onVolumesChange(musicVol, it, judgeVol) },
            )
            SliderRow(
                label = "判定音效",
                valueText = "${(judgeVol * 100).roundToInt()}%",
                value = judgeVol,
                range = 0f..1f,
                onValueChange = { onVolumesChange(musicVol, answerVol, it) },
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(LightCard)
            .border(0.7.dp, Color(0xFF0F172A).copy(alpha = 0.06f), RoundedCornerShape(14.dp))
            .padding(12.dp),
    ) {
        Text(title, color = LightText, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun ActionBtn(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(LightSurface)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = LightText, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = LightMuted, fontSize = 11.sp, modifier = Modifier.width(56.dp))
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = Pink,
                activeTrackColor = Pink,
                inactiveTrackColor = LightSurface,
            ),
        )
        Text(valueText, color = LightText, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(38.dp))
    }
}
