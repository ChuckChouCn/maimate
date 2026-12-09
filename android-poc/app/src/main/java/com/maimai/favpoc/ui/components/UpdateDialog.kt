package com.maimai.favpoc.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maimai.favpoc.data.MaiRepository
import com.maimai.favpoc.data.SETTING_IGNORED_UPDATE_VERSION
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Line
import com.maimai.favpoc.ui.theme.Muted
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.Sky
import com.maimai.favpoc.ui.theme.SubText
import com.maimai.favpoc.ui.theme.Surface2
import com.maimai.favpoc.update.PUBLIC_RELEASE_PAGE_URL
import com.maimai.favpoc.update.UpdateController
import com.maimai.favpoc.update.UpdateDownloadSource
import com.maimai.favpoc.update.UpdateUiState
import com.maimai.favpoc.update.formatFileSize
import kotlinx.coroutines.launch

@Composable
fun AppUpdateHost(
    updater: UpdateController,
    repo: MaiRepository,
) {
    val uiState by updater.uiState.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbarHostState.current
    val scope = rememberCoroutineScope()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        updater.retryPermissionAndInstall()
    }

    LaunchedEffect(uiState) {
        val state = uiState
        if (state is UpdateUiState.UpToDate) {
            updater.dismissDialog()
            // 在独立协程里展示 Snackbar，避免 dismissDialog() 改变 uiState 后取消 LaunchedEffect。
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar("当前已是最新版本 v${state.currentVersion}")
            }
        }
    }

    when (val state = uiState) {
        UpdateUiState.Idle,
        is UpdateUiState.UpToDate,
        -> Unit

        UpdateUiState.Checking -> {
            AlertDialog(
                onDismissRequest = { updater.cancelCheck() },
                containerColor = Color.White,
                shape = RoundedCornerShape(24.dp),
                tonalElevation = 0.dp,
                title = {
                    Text(
                        "正在检查更新",
                        style = MaterialTheme.typography.titleLarge,
                        color = InkText,
                    )
                },
                text = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            color = Pink,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(14.dp))
                        Text(
                            "正在获取最新版本信息…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SubText,
                        )
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { updater.cancelCheck() }) {
                        Text("取消", color = Muted, fontWeight = FontWeight.Bold)
                    }
                },
            )
        }

        is UpdateUiState.Available -> {
            val release = state.release
            val sizeText = formatFileSize(release.sizeBytes)
            val sources = release.availableSources()
            AlertDialog(
                onDismissRequest = { updater.dismissDialog() },
                containerColor = Color.White,
                shape = RoundedCornerShape(24.dp),
                tonalElevation = 0.dp,
                title = {
                    Column {
                        Text(
                            "发现新版本 v${release.versionName}",
                            style = MaterialTheme.typography.titleLarge,
                            color = InkText,
                        )
                        if (sizeText.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "安装包大小 $sizeText",
                                color = Muted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                },
                text = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            val notes = release.changelog.ifBlank { "包含体验优化与问题修复，建议更新到最新版本。" }
                            Text(
                                notes,
                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                                color = SubText,
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "选择下载方式",
                            color = Muted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            sources.forEach { source ->
                                DownloadSourceOption(
                                    source = source,
                                    onClick = { updater.startDownload(release, source) },
                                )
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    repo.setSetting(SETTING_IGNORED_UPDATE_VERSION, release.versionName)
                                }
                                updater.dismissDialog()
                            },
                        ) {
                            Text("忽略此版", color = Muted, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = { updater.dismissDialog() }) {
                            Text("稍后", color = Muted, fontWeight = FontWeight.Bold)
                        }
                    }
                },
            )
        }

        is UpdateUiState.Downloading -> {
            val release = state.release
            val fraction = state.fraction
            val downloadedText = formatFileSize(state.downloadedBytes)
            val totalText = formatFileSize(state.totalBytes)
            val progressText = buildString {
                if (fraction != null) {
                    append("${(fraction * 100).toInt()}%")
                } else {
                    append("下载中…")
                }
                if (downloadedText.isNotBlank()) {
                    append(" · ")
                    append(downloadedText)
                    if (totalText.isNotBlank()) {
                        append(" / ")
                        append(totalText)
                    }
                }
            }
            AlertDialog(
                onDismissRequest = {},
                containerColor = Color.White,
                shape = RoundedCornerShape(24.dp),
                tonalElevation = 0.dp,
                title = {
                    Column {
                        Text(
                            "正在下载 v${release.versionName}",
                            style = MaterialTheme.typography.titleLarge,
                            color = InkText,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            state.source.title,
                            color = Muted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                },
                text = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (fraction != null) {
                            LinearProgressIndicator(
                                progress = { fraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = Pink,
                                trackColor = Surface2,
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = Pink,
                                trackColor = Surface2,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            progressText,
                            color = SubText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { updater.cancelDownload() }) {
                        Text("取消下载", color = Muted, fontWeight = FontWeight.Bold)
                    }
                },
            )
        }

        is UpdateUiState.ReadyToInstall -> {
            val release = state.release
            AlertDialog(
                onDismissRequest = { updater.dismissDialog() },
                containerColor = Color.White,
                shape = RoundedCornerShape(24.dp),
                tonalElevation = 0.dp,
                title = {
                    Text(
                        "v${release.versionName} 已就绪",
                        style = MaterialTheme.typography.titleLarge,
                        color = InkText,
                    )
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Surface2)
                            .padding(12.dp),
                    ) {
                        Text(
                            if (state.needsInstallPermission) {
                                "安装包已下载完成。请先在系统设置中开启「允许来自此来源的应用」，授权后将自动打开安装界面。"
                            } else {
                                "安装包已下载完成，点击「立即安装」即可覆盖更新，你的歌单与成绩数据会完整保留。"
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                            color = SubText,
                        )
                    }
                },
                confirmButton = {
                    if (state.needsInstallPermission) {
                        TextButton(
                            onClick = {
                                permissionLauncher.launch(updater.installPermissionIntent())
                            },
                        ) {
                            Text("去开启安装权限", color = Pink, fontWeight = FontWeight.Black)
                        }
                    } else {
                        TextButton(onClick = { updater.launchInstall(state.apkFile) }) {
                            Text("立即安装", color = Pink, fontWeight = FontWeight.Black)
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { updater.dismissDialog() }) {
                        Text("关闭", color = Muted, fontWeight = FontWeight.Bold)
                    }
                },
            )
        }

        is UpdateUiState.Error -> {
            val release = state.release
            val source = state.source
            val altSource = release?.alternateSource(source)
            AlertDialog(
                onDismissRequest = { updater.dismissDialog() },
                containerColor = Color.White,
                shape = RoundedCornerShape(24.dp),
                tonalElevation = 0.dp,
                title = {
                    Text(
                        if (release != null) "下载更新失败" else "检查更新失败",
                        style = MaterialTheme.typography.titleLarge,
                        color = InkText,
                    )
                },
                text = {
                    Text(
                        state.message,
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                        color = SubText,
                    )
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (release != null && altSource != null) {
                            TextButton(
                                onClick = { updater.startDownload(release, altSource) },
                            ) {
                                Text(
                                    if (altSource == UpdateDownloadSource.CLOUDFLARE_R2) "改用国内网络下载" else "改用 GitHub 下载",
                                    color = Sky,
                                    fontWeight = FontWeight.Black,
                                )
                            }
                        }
                        TextButton(
                            onClick = {
                                if (release != null && source != null) {
                                    updater.startDownload(release, source)
                                } else {
                                    updater.checkForUpdate(manual = true)
                                }
                            },
                        ) {
                            Text("重试", color = Pink, fontWeight = FontWeight.Black)
                        }
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = {
                                val browserUrl = if (release != null && source != null) {
                                    release.urlFor(source).ifBlank { PUBLIC_RELEASE_PAGE_URL }
                                } else {
                                    PUBLIC_RELEASE_PAGE_URL
                                }
                                updater.openReleasePageInBrowser(browserUrl)
                            },
                        ) {
                            Text("浏览器打开", color = Muted, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = { updater.dismissDialog() }) {
                            Text("关闭", color = Muted, fontWeight = FontWeight.Bold)
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun DownloadSourceOption(
    source: UpdateDownloadSource,
    onClick: () -> Unit,
) {
    val isR2 = source == UpdateDownloadSource.CLOUDFLARE_R2
    val accent = if (isR2) Pink else InkText
    val bg = if (isR2) Pink.copy(alpha = 0.08f) else Surface2
    val border = if (isR2) Pink.copy(alpha = 0.28f) else Line.copy(alpha = 0.12f)
    val icon = if (isR2) Icons.Rounded.CloudDownload else Icons.Rounded.Download

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(BorderStroke(1.dp, border), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                source.title,
                color = accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                source.subtitle,
                color = Muted,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
