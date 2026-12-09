package com.maimai.favpoc.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.maimai.favpoc.LogBus
import com.maimai.favpoc.platform.PlatformActions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

const val UPDATE_MANIFEST_URL = "https://maimate.chuckchou.me/latest.json"
const val GITHUB_LATEST_RELEASE_API = "https://api.github.com/repos/ChuckChouCn/maimate/releases/latest"
const val PUBLIC_RELEASE_PAGE_URL = "https://github.com/ChuckChouCn/maimate/releases/latest"
private const val R2_BASE_URL = "https://maimate.chuckchou.me"
private const val UPDATER_USER_AGENT = "maimate-android/1.0"

enum class UpdateDownloadSource(
    val title: String,
    val subtitle: String,
) {
    GITHUB_RELEASE(
        title = "GitHub 直接下载",
        subtitle = "直连 GitHub 官方发布源，适合已开启代理或海外网络",
    ),
    CLOUDFLARE_R2(
        title = "国内网络下载",
        subtitle = "国内加速节点直连，无需代理即可稳定下载",
    ),
}

data class RemoteRelease(
    val versionCode: Long,
    val versionName: String,
    val publishedAt: String,
    val r2ApkUrl: String,
    val githubApkUrl: String,
    val sha256: String,
    val sizeBytes: Long,
    val changelog: String,
) {
    fun urlFor(source: UpdateDownloadSource): String = when (source) {
        UpdateDownloadSource.GITHUB_RELEASE -> githubApkUrl
        UpdateDownloadSource.CLOUDFLARE_R2 -> r2ApkUrl
    }

    fun availableSources(): List<UpdateDownloadSource> = buildList {
        if (githubApkUrl.isNotBlank()) add(UpdateDownloadSource.GITHUB_RELEASE)
        if (r2ApkUrl.isNotBlank()) add(UpdateDownloadSource.CLOUDFLARE_R2)
    }

    fun alternateSource(current: UpdateDownloadSource?): UpdateDownloadSource? = when (current) {
        UpdateDownloadSource.GITHUB_RELEASE ->
            UpdateDownloadSource.CLOUDFLARE_R2.takeIf { r2ApkUrl.isNotBlank() }
        UpdateDownloadSource.CLOUDFLARE_R2 ->
            UpdateDownloadSource.GITHUB_RELEASE.takeIf { githubApkUrl.isNotBlank() }
        null -> null
    }
}

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class UpToDate(val currentVersion: String) : UpdateUiState
    data class Available(
        val release: RemoteRelease,
        val isManual: Boolean,
    ) : UpdateUiState
    data class Downloading(
        val release: RemoteRelease,
        val source: UpdateDownloadSource,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : UpdateUiState {
        val fraction: Float?
            get() = if (totalBytes > 0L) {
                (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                null
            }
    }
    data class ReadyToInstall(
        val release: RemoteRelease,
        val apkFile: File,
        val needsInstallPermission: Boolean = false,
    ) : UpdateUiState
    data class Error(
        val release: RemoteRelease?,
        val source: UpdateDownloadSource?,
        val message: String,
    ) : UpdateUiState
}

enum class InstallLaunchResult {
    LAUNCHED,
    NEED_PERMISSION,
    FAILED,
}

internal fun parseRemoteRelease(rawJson: String): RemoteRelease? {
    val obj = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
    val versionName = obj.optString("versionName").trim().removePrefix("v")
    val r2Url = obj.optString("apkUrl").trim()
    val githubUrl = obj.optString("fallbackApkUrl").trim()
        .ifBlank { obj.optString("githubApkUrl").trim() }
    if (versionName.isBlank() || (r2Url.isBlank() && githubUrl.isBlank())) return null
    return RemoteRelease(
        versionCode = obj.optLong("versionCode", 0L),
        versionName = versionName,
        publishedAt = obj.optString("publishedAt").trim(),
        r2ApkUrl = r2Url,
        githubApkUrl = githubUrl,
        sha256 = obj.optString("sha256").trim().lowercase(Locale.US),
        sizeBytes = obj.optLong("sizeBytes", 0L),
        changelog = obj.optString("changelog").trim(),
    )
}

internal fun parseGitHubRelease(rawJson: String): RemoteRelease? {
    val obj = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
    val tagName = obj.optString("tag_name").trim().removePrefix("v")
    if (tagName.isBlank()) return null
    val assets = obj.optJSONArray("assets") ?: return null
    var apkName = ""
    var githubUrl = ""
    var sizeBytes = 0L
    for (i in 0 until assets.length()) {
        val item = assets.optJSONObject(i) ?: continue
        val name = item.optString("name").trim()
        val url = item.optString("browser_download_url").trim()
        if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) {
            apkName = name
            githubUrl = url
            sizeBytes = item.optLong("size", 0L)
            break
        }
    }
    if (githubUrl.isBlank()) return null
    val body = obj.optString("body").trim()
    val versionCode = Regex("""versionCode\s*[:：]\s*`?(\d+)`?""")
        .find(body)
        ?.groupValues
        ?.getOrNull(1)
        ?.toLongOrNull()
        ?: 0L
    val r2Url = if (apkName.isNotBlank()) "$R2_BASE_URL/$apkName" else ""
    return RemoteRelease(
        versionCode = versionCode,
        versionName = tagName,
        publishedAt = obj.optString("published_at").trim(),
        r2ApkUrl = r2Url,
        githubApkUrl = githubUrl,
        sha256 = "",
        sizeBytes = sizeBytes,
        changelog = body,
    )
}

internal fun compareSemver(a: String, b: String): Int {
    val pa = a.trim().removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
    val pb = b.trim().removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
    val len = maxOf(pa.size, pb.size)
    for (i in 0 until len) {
        val va = pa.getOrElse(i) { 0 }
        val vb = pb.getOrElse(i) { 0 }
        if (va != vb) return va.compareTo(vb)
    }
    return 0
}

internal fun isNewerRelease(
    remoteCode: Long,
    remoteName: String,
    localCode: Long,
    localName: String,
): Boolean {
    if (remoteCode > localCode) return true
    if (remoteCode > 0L && remoteCode < localCode) return false
    return compareSemver(remoteName, localName) > 0
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    }
}

class UpdateController(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val client: OkHttpClient by lazy {
        val ipv4FirstDns = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> =
                Dns.SYSTEM.lookup(hostname).sortedBy { addr ->
                    if (addr is Inet4Address) 0 else 1
                }
        }
        OkHttpClient.Builder()
            .dns(ipv4FirstDns)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val metadataClient: OkHttpClient by lazy {
        client.newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private val _uiState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private val _availableRelease = MutableStateFlow<RemoteRelease?>(null)
    val availableRelease: StateFlow<RemoteRelease?> = _availableRelease.asStateFlow()

    private val _checkedUpToDate = MutableStateFlow(false)
    val checkedUpToDate: StateFlow<Boolean> = _checkedUpToDate.asStateFlow()

    private var startupChecked = false
    private var checkJob: Job? = null
    private var downloadJob: Job? = null

    fun checkOnStartup(ignoredVersion: String?) {
        if (startupChecked) return
        startupChecked = true
        checkForUpdate(manual = false, ignoredVersion = ignoredVersion)
    }

    /**
     * 若已有待更新版本则直接弹出更新弹窗；否则发起一次手动检查。
     */
    fun openOrCheckForUpdate() {
        val current = _uiState.value
        if (current is UpdateUiState.Checking || current is UpdateUiState.Downloading) return
        val cached = _availableRelease.value
        if (cached != null) {
            _uiState.value = UpdateUiState.Available(release = cached, isManual = true)
            return
        }
        checkForUpdate(manual = true)
    }

    fun checkForUpdate(manual: Boolean, ignoredVersion: String? = null) {
        val current = _uiState.value
        if (current is UpdateUiState.Checking || current is UpdateUiState.Downloading) return
        if (!manual && checkJob?.isActive == true) return
        if (manual) {
            checkJob?.cancel()
            _uiState.value = UpdateUiState.Checking
        }

        val job = scope.launch {
            try {
                val info = PlatformActions.appInfo(appContext)
                val result = withContext(Dispatchers.IO) { fetchLatestRelease() }
                ensureActive()
                result.onSuccess { release ->
                    val newer = isNewerRelease(
                        remoteCode = release.versionCode,
                        remoteName = release.versionName,
                        localCode = info.versionCode,
                        localName = info.versionName,
                    )
                    if (newer) {
                        _availableRelease.value = release
                        _checkedUpToDate.value = false
                        val isIgnored = !manual && ignoredVersion == release.versionName
                        if (!isIgnored) {
                            _uiState.value = UpdateUiState.Available(release = release, isManual = manual)
                        }
                    } else {
                        _availableRelease.value = null
                        _checkedUpToDate.value = true
                        if (manual) {
                            _uiState.value = UpdateUiState.UpToDate(info.versionName)
                        }
                    }
                }.onFailure { err ->
                    if (!isActive) return@onFailure
                    LogBus.log("[update] 检查更新失败: ${err.message}")
                    if (manual) {
                        _uiState.value = UpdateUiState.Error(
                            release = null,
                            source = null,
                            message = err.message ?: "检查更新失败，请稍后重试",
                        )
                    }
                }
            } catch (e: CancellationException) {
                if (manual && _uiState.value is UpdateUiState.Checking) {
                    _uiState.value = UpdateUiState.Idle
                }
                throw e
            }
        }
        checkJob = job
    }

    fun cancelCheck() {
        checkJob?.cancel()
        checkJob = null
        if (_uiState.value is UpdateUiState.Checking) {
            _uiState.value = UpdateUiState.Idle
        }
    }

    fun startDownload(release: RemoteRelease, source: UpdateDownloadSource) {
        val url = release.urlFor(source)
        if (url.isBlank()) {
            _uiState.value = UpdateUiState.Error(
                release = release,
                source = source,
                message = "${source.title} 不可用，请尝试另一种下载方式",
            )
            return
        }
        downloadJob?.cancel()
        downloadJob = scope.launch {
            _uiState.value = UpdateUiState.Downloading(
                release = release,
                source = source,
                downloadedBytes = 0L,
                totalBytes = release.sizeBytes,
            )
            try {
                val apkFile = withContext(Dispatchers.IO) {
                    downloadApk(release, url) { downloaded, total ->
                        _uiState.value = UpdateUiState.Downloading(
                            release = release,
                            source = source,
                            downloadedBytes = downloaded,
                            totalBytes = if (total > 0L) total else release.sizeBytes,
                        )
                    }
                }
                val canInstall = appContext.packageManager.canRequestPackageInstalls()
                _uiState.value = UpdateUiState.ReadyToInstall(
                    release = release,
                    apkFile = apkFile,
                    needsInstallPermission = !canInstall,
                )
                if (canInstall) {
                    launchInstall(apkFile)
                }
            } catch (_: CancellationException) {
                _uiState.value = UpdateUiState.Idle
            } catch (e: Exception) {
                LogBus.log("[update] (${source.name}) 下载更新失败: ${e.message}")
                _uiState.value = UpdateUiState.Error(
                    release = release,
                    source = source,
                    message = e.message ?: "下载安装包失败",
                )
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _uiState.value = UpdateUiState.Idle
    }

    fun dismissDialog() {
        if (_uiState.value is UpdateUiState.Downloading) return
        _uiState.value = UpdateUiState.Idle
    }

    fun retryPermissionAndInstall() {
        val state = _uiState.value as? UpdateUiState.ReadyToInstall ?: return
        val canInstall = appContext.packageManager.canRequestPackageInstalls()
        _uiState.value = state.copy(needsInstallPermission = !canInstall)
        if (canInstall) {
            launchInstall(state.apkFile)
        }
    }

    fun launchInstall(apkFile: File): InstallLaunchResult {
        if (!apkFile.isFile) {
            _uiState.value = UpdateUiState.Error(
                release = _availableRelease.value,
                source = null,
                message = "安装包文件不存在，请重新下载",
            )
            return InstallLaunchResult.FAILED
        }
        if (!appContext.packageManager.canRequestPackageInstalls()) {
            val current = _uiState.value
            if (current is UpdateUiState.ReadyToInstall) {
                _uiState.value = current.copy(needsInstallPermission = true)
            }
            return InstallLaunchResult.NEED_PERMISSION
        }
        return try {
            val uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                apkFile,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            appContext.startActivity(intent)
            InstallLaunchResult.LAUNCHED
        } catch (e: Exception) {
            LogBus.log("[update] 拉起安装失败: ${e.message}")
            _uiState.value = UpdateUiState.Error(
                release = (_uiState.value as? UpdateUiState.ReadyToInstall)?.release ?: _availableRelease.value,
                source = null,
                message = "无法拉起系统安装器：${e.message}",
            )
            InstallLaunchResult.FAILED
        }
    }

    fun installPermissionIntent(): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${appContext.packageName}"),
        )

    fun openReleasePageInBrowser(url: String = PUBLIC_RELEASE_PAGE_URL) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        }
    }

    private fun fetchLatestRelease(): Result<RemoteRelease> = runCatching {
        val r2Attempt = runCatching {
            val url = "$UPDATE_MANIFEST_URL?t=${System.currentTimeMillis()}"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", UPDATER_USER_AGENT)
                .header("Cache-Control", "no-cache")
                .header("Accept", "application/json")
                .build()
            metadataClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("R2 清单 HTTP ${resp.code}")
                val body = resp.body?.string().orEmpty()
                parseRemoteRelease(body) ?: error("R2 版本清单解析失败")
            }
        }
        if (r2Attempt.isSuccess) return@runCatching r2Attempt.getOrThrow()

        LogBus.log("[update] R2 检查失败，尝试 GitHub API: ${r2Attempt.exceptionOrNull()?.message}")
        val ghReq = Request.Builder()
            .url(GITHUB_LATEST_RELEASE_API)
            .header("User-Agent", UPDATER_USER_AGENT)
            .header("Accept", "application/vnd.github+json")
            .build()
        metadataClient.newCall(ghReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                error("检查更新失败：R2(${r2Attempt.exceptionOrNull()?.message}) / GitHub(HTTP ${resp.code})")
            }
            val body = resp.body?.string().orEmpty()
            parseGitHubRelease(body) ?: error("GitHub Release 解析失败")
        }
    }

    private suspend fun downloadApk(
        release: RemoteRelease,
        url: String,
        onProgress: suspend (Long, Long) -> Unit,
    ): File {
        val dir = File(appContext.cacheDir, "updates").apply { mkdirs() }
        // 清理旧版本安装包缓存，只保留即将写入的当前包。
        dir.listFiles()?.forEach { old ->
            if (old.isFile) runCatching { old.delete() }
        }
        val targetFile = File(dir, "maimate-${release.versionName}.apk")
        val partFile = File(dir, "maimate-${release.versionName}.apk.part")

        try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", UPDATER_USER_AGENT)
                .header("Cache-Control", "no-cache")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("下载失败：HTTP ${resp.code}")
                }
                val body = resp.body ?: error("安装包响应为空")
                val total = body.contentLength()
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                var lastReportAt = 0L
                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buf)
                            if (read < 0) break
                            output.write(buf, 0, read)
                            digest.update(buf, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastReportAt >= 120L) {
                                lastReportAt = now
                                withContext(Dispatchers.Main.immediate) {
                                    onProgress(downloaded, total)
                                }
                            }
                        }
                        output.flush()
                    }
                }
                withContext(Dispatchers.Main.immediate) {
                    onProgress(downloaded, total)
                }
                if (release.sha256.isNotBlank()) {
                    val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
                    if (!actualHash.equals(release.sha256, ignoreCase = true)) {
                        partFile.delete()
                        error("安装包校验失败（SHA-256 不匹配），请重试")
                    }
                }
                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }
                return targetFile
            }
        } catch (e: CancellationException) {
            partFile.delete()
            throw e
        } catch (e: Exception) {
            partFile.delete()
            throw e
        }
    }

    fun close() {
        checkJob?.cancel()
        downloadJob?.cancel()
        scope.cancel()
    }
}
