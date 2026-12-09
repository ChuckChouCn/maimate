package com.maimai.favpoc.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.maimai.favpoc.AppViewModel
import com.maimai.favpoc.data.MaiAssets
import com.maimai.favpoc.data.PlaylistRow
import com.maimai.favpoc.data.ProberRow
import com.maimai.favpoc.data.ScoreRow
import com.maimai.favpoc.data.SlotRow
import com.maimai.favpoc.data.SnapshotRow
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.platform.PlatformActions
import com.maimai.favpoc.ui.components.LocalActivity
import com.maimai.favpoc.ui.components.LocalSnackbarHostState
import com.maimai.favpoc.ui.components.MaiChip
import com.maimai.favpoc.ui.components.MaiConfirmDialog
import com.maimai.favpoc.ui.components.MaiGhostButton
import com.maimai.favpoc.ui.components.MaiPrimaryButton
import com.maimai.favpoc.ui.components.MaiSheet
import com.maimai.favpoc.ui.components.MaiTextField
import com.maimai.favpoc.ui.components.PlayerAvatar
import com.maimai.favpoc.ui.components.StatTile
import com.maimai.favpoc.ui.components.formatDate
import com.maimai.favpoc.ui.theme.Danger
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Line
import com.maimai.favpoc.ui.theme.Muted
import com.maimai.favpoc.ui.theme.Orange
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.Sky
import com.maimai.favpoc.ui.theme.SubText
import com.maimai.favpoc.ui.theme.Surface2
import com.maimai.favpoc.ui.theme.SurfaceWhite
import com.maimai.favpoc.ui.theme.Teal
import com.maimai.favpoc.ui.theme.Violet
import com.maimai.favpoc.update.UpdateUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDate

enum class ProfileSheet {
    QR_SYNC,
    LXNS,
    SYNC_PREP,
    BACKUP,
    ABOUT,
}

@Composable
fun ProfileDrawerContent(
    viewModel: AppViewModel,
    songs: List<Song>,
    slots: List<SlotRow>,
    playlists: List<PlaylistRow>,
    prober: ProberRow?,
    latestSnapshot: SnapshotRow?,
    onClose: () -> Unit,
    onOpenSheet: (ProfileSheet) -> Unit,
    onRequestClearAll: () -> Unit,
) {
    val repo = viewModel.repo
    val context = LocalContext.current
    val snackbar = LocalSnackbarHostState.current
    val scope = rememberCoroutineScope()
    val settings by repo.settings.collectAsStateWithLifecycle()
    val snapshotCount by repo.snapshotCount.collectAsStateWithLifecycle()
    val appInfo = remember { PlatformActions.appInfo(context) }
    val availableUpdate by viewModel.updater.availableRelease.collectAsStateWithLifecycle()
    val updateUiState by viewModel.updater.uiState.collectAsStateWithLifecycle()
    val checkingUpdate = updateUiState is UpdateUiState.Checking

    var catalogLoading by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf(PlatformActions.emptyPreflight()) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        scope.launch {
            status = withContext(Dispatchers.IO) { PlatformActions.preflight(context) }
        }
    }
    LaunchedEffect(Unit) {
        status = withContext(Dispatchers.IO) { PlatformActions.preflight(context) }
    }

    val playerName = prober?.nickname?.ifBlank { prober.playerName }.orEmpty()
    val tokenConfigured = !settings["lxnsToken"].isNullOrBlank()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Surface2)
            .navigationBarsPadding(),
    ) {
        // Full-bleed banner + floating profile card ----------------------
        Box(modifier = Modifier.fillMaxWidth()) {
            val bannerSrc = MaiAssets.lxnsPlate(prober?.plateId) ?: MaiAssets.namePlate(prober?.rating)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                Pink.copy(alpha = 0.24f),
                                Violet.copy(alpha = 0.20f),
                                Sky.copy(alpha = 0.24f),
                            ),
                        ),
                    ),
            ) {
                AsyncImage(
                    model = bannerSrc,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    alpha = 0.46f,
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.26f),
                                0.40f to Color.Transparent,
                                0.74f to Surface2.copy(alpha = 0.72f),
                                1f to Surface2,
                            ),
                        ),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "mai搭子",
                            color = Color.White,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.6.sp,
                        )
                        Text(
                            "舞萌 DX 搭子",
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.88f))
                            .clickable(onClick = onClose),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "关闭侧边栏",
                            tint = InkText,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 168.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(SurfaceWhite)
                    .padding(horizontal = 18.dp, vertical = 18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PlayerAvatar(
                        iconId = prober?.iconId,
                        name = playerName,
                        size = 70.dp,
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                playerName.ifBlank { "mai搭子" },
                                color = InkText,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = (-0.2).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (prober != null) {
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(
                                            if (prober.provider == "official") Pink.copy(alpha = 0.12f)
                                            else Violet.copy(alpha = 0.12f),
                                        )
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                ) {
                                    Text(
                                        if (prober.provider == "official") "官方" else "落雪",
                                        color = if (prober.provider == "official") Pink else Violet,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        if (prober != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "DX Rating",
                                    color = Muted,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.4.sp,
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "${prober.rating}",
                                    color = InkText,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Black,
                                )
                            }
                        } else {
                            Text(
                                "尚未绑定 · 在首页扫码同步成绩",
                                color = Muted,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Surface2)
                        .padding(vertical = 12.dp),
                ) {
                    DrawerMiniStat("曲库", "${songs.size}", Modifier.weight(1f))
                    DrawerMiniStat("歌单", "${playlists.size}", Modifier.weight(1f))
                    DrawerMiniStat("收藏夹", "${slots.size}/30", Modifier.weight(1f))
                }
            }
        }

        // Menu ------------------------------------------------------------
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 18.dp, bottom = 8.dp),
        ) {
            DrawerSectionLabel("云端与同步")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(SurfaceWhite),
            ) {
                DrawerMenuRow(
                    icon = Icons.Rounded.Cloud,
                    iconColor = Violet,
                    title = "绑定落雪",
                    subtitle = if (tokenConfigured) "已绑定 · 成绩与名片可云端备份" else "绑定个人密钥，成绩与名片可云端备份",
                    onClick = {
                        onClose()
                        onOpenSheet(ProfileSheet.LXNS)
                    },
                )
                DrawerDivider()
                DrawerMenuRow(
                    icon = Icons.Rounded.Refresh,
                    iconColor = Teal,
                    title = "更新曲库",
                    subtitle = settings["catalogUpdatedAt"]?.let { "上次 ${formatDate(it)}" } ?: "当前使用内置曲库",
                    trailing = if (catalogLoading) {
                        {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = Pink,
                                strokeWidth = 2.dp,
                            )
                        }
                    } else null,
                    onClick = {
                        if (!catalogLoading) {
                            scope.launch {
                                catalogLoading = true
                                val result = repo.refreshCatalog()
                                catalogLoading = false
                                result.fold(
                                    onSuccess = { count -> snackbar.showSnackbar("曲库已更新：$count 首") },
                                    onFailure = { err -> snackbar.showSnackbar(err.message ?: "刷新曲库失败") },
                                )
                            }
                        }
                    },
                )
                DrawerDivider()
                DrawerMenuRow(
                    icon = Icons.Rounded.Security,
                    iconColor = Sky,
                    title = "权限准备",
                    subtitle = if (status.caInstalled && status.notificationsGranted) {
                        "证书与权限已就绪"
                    } else {
                        "微信写入所需的证书与通知权限"
                    },
                    onClick = {
                        onClose()
                        onOpenSheet(ProfileSheet.SYNC_PREP)
                    },
                )
            }

            Spacer(Modifier.height(6.dp))
            DrawerSectionLabel("数据管理")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(SurfaceWhite),
            ) {
                DrawerMenuRow(
                    icon = Icons.Rounded.Save,
                    iconColor = Orange,
                    title = "备份与恢复",
                    subtitle = "导出 / 导入 JSON · 快照 $snapshotCount 条",
                    onClick = {
                        onClose()
                        onOpenSheet(ProfileSheet.BACKUP)
                    },
                )
                DrawerDivider()
                DrawerMenuRow(
                    icon = Icons.Rounded.FileUpload,
                    iconColor = Teal,
                    title = "导出日志",
                    subtitle = "打包诊断日志到下载目录",
                    onClick = {
                        scope.launch {
                            val msg = withContext(Dispatchers.IO) { PlatformActions.exportLogs(context) }
                            onClose()
                            snackbar.showSnackbar(msg)
                        }
                    },
                )
                DrawerDivider()
                DrawerMenuRow(
                    icon = Icons.Rounded.Delete,
                    iconColor = Danger,
                    title = "清除数据",
                    titleColor = Danger,
                    subtitle = "删除本机成绩、歌单、收藏夹与设置",
                    onClick = {
                        onClose()
                        onRequestClearAll()
                    },
                )
            }

            Spacer(Modifier.height(6.dp))
            DrawerSectionLabel("设置")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(SurfaceWhite),
            ) {
                DrawerMenuRow(
                    icon = Icons.Rounded.SystemUpdate,
                    iconColor = if (availableUpdate != null) Pink else Sky,
                    title = "检查更新",
                    subtitle = when {
                        checkingUpdate -> "正在检查新版本…"
                        availableUpdate != null -> "发现新版本 v${availableUpdate!!.versionName}，点击更新"
                        else -> "当前版本 v${appInfo.versionName}"
                    },
                    trailing = when {
                        checkingUpdate -> {
                            {
                                CircularProgressIndicator(
                                    color = Pink,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        availableUpdate != null -> {
                            {
                                Text(
                                    "有新版",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Pink)
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                        else -> null
                    },
                    onClick = {
                        onClose()
                        viewModel.updater.checkForUpdate(manual = true)
                    },
                )
                DrawerDivider()
                DrawerMenuRow(
                    icon = Icons.Rounded.AutoAwesome,
                    iconColor = Pink,
                    title = "关于 mai搭子",
                    subtitle = "版本 ${appInfo.versionName}",
                    onClick = {
                        onClose()
                        onOpenSheet(ProfileSheet.ABOUT)
                    },
                )
            }

            if (latestSnapshot != null) {
                Text(
                    "上次同步 ${formatDate(latestSnapshot.createdAt)}",
                    color = Muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 8.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

@Composable
fun ProfileSheetsHost(
    activeSheet: ProfileSheet?,
    clearAllOpen: Boolean,
    viewModel: AppViewModel,
    songs: List<Song>,
    slots: List<SlotRow>,
    playlists: List<PlaylistRow>,
    prober: ProberRow?,
    latestSnapshot: SnapshotRow?,
    onDismissSheet: () -> Unit,
    onDismissClearAll: () -> Unit,
) {
    val repo = viewModel.repo
    val activity = LocalActivity.current
    val context = LocalContext.current
    val snackbar = LocalSnackbarHostState.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    val settings by repo.settings.collectAsStateWithLifecycle()
    val snapshotCount by repo.snapshotCount.collectAsStateWithLifecycle()
    val appInfo = remember { PlatformActions.appInfo(context) }
    val availableUpdate by viewModel.updater.availableRelease.collectAsStateWithLifecycle()
    val updateUiState by viewModel.updater.uiState.collectAsStateWithLifecycle()
    val checkingUpdate = updateUiState is UpdateUiState.Checking
    val tokenConfigured = !settings["lxnsToken"].isNullOrBlank()

    var token by rememberSaveable { mutableStateOf("") }
    // 二维码是短期登录凭据，只用 remember（不写入 saved state / 磁盘）。
    var qrInput by remember { mutableStateOf("") }
    var fetching by remember { mutableStateOf(false) }
    var uploading by remember { mutableStateOf(false) }
    var officialLoading by remember { mutableStateOf(false) }
    var qrDecoding by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf(PlatformActions.emptyPreflight()) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        scope.launch {
            status = withContext(Dispatchers.IO) { PlatformActions.preflight(context) }
        }
    }

    LaunchedEffect(settings["lxnsToken"]) {
        val saved = settings["lxnsToken"].orEmpty()
        if (token.isBlank() && saved.isNotBlank()) token = saved
    }
    LaunchedEffect(Unit) {
        status = withContext(Dispatchers.IO) { PlatformActions.preflight(context) }
        listOf("divingfishUsername", "divingfishImportToken").forEach { key ->
            if (settings.containsKey(key)) repo.removeSetting(key)
        }
    }

    fun show(message: String) {
        scope.launch { snackbar.showSnackbar(message) }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            importing = true
            try {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }
                        ?: ""
                }
                val result = repo.restoreBackup(JSONObject(text))
                if (result.isSuccess) {
                    show("已恢复备份")
                    onDismissSheet()
                } else {
                    PlatformActions.toast(context, result.exceptionOrNull()?.message ?: "导入失败")
                }
            } catch (e: Exception) {
                PlatformActions.toast(context, e.message ?: "导入失败")
            } finally {
                importing = false
            }
        }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        scope.launch {
            status = withContext(Dispatchers.IO) { PlatformActions.preflight(context) }
        }
    }

    fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun fetchScores() {
        val cleaned = token.trim().ifBlank { settings["lxnsToken"].orEmpty() }.trim()
        if (cleaned.isBlank()) {
            show("请填写落雪个人 API 密钥")
            return
        }
        scope.launch {
            fetching = true
            repo.setSetting("lxnsToken", cleaned)
            val result = repo.fetchLxnsScores(cleaned)
            fetching = false
            result.fold(
                onSuccess = { count ->
                    show("已从落雪云端恢复 $count 条成绩（名片与头像仍以官方扫码为准）")
                    onDismissSheet()
                },
                onFailure = { error -> show(error.message ?: "从云端恢复失败") },
            )
        }
    }

    fun uploadLocal() {
        val cleaned = token.trim().ifBlank { settings["lxnsToken"].orEmpty() }.trim()
        if (cleaned.isBlank()) {
            show("请先填写落雪个人 API 密钥")
            return
        }
        scope.launch {
            uploading = true
            repo.setSetting("lxnsToken", cleaned)
            val result = repo.uploadLocalScoresToLxns(cleaned)
            uploading = false
            result.fold(
                onSuccess = { result ->
                    val text = buildString {
                        append("已上传到落雪云端：")
                        append(if (result.changed > 0) "${result.changed} 条成绩有变化" else "成绩没有新变化")
                        when {
                            result.profileError != null -> append(" · 名片同步失败：${result.profileError}")
                            result.profileSynced -> append(" · 头像 / 姓名框 / 背景已同步")
                        }
                    }
                    show(text)
                },
                onFailure = { error -> show(error.message ?: "上传落雪失败") },
            )
        }
    }

    fun syncOfficial(raw: String) {
        val cleaned = raw.trim()
        if (cleaned.isBlank()) {
            show("请先粘贴二维码链接，或从相册选择二维码截图")
            return
        }
        val lxns = token.trim().ifBlank { settings["lxnsToken"].orEmpty() }.trim()
        scope.launch {
            officialLoading = true
            val result = repo.importOfficialQr(cleaned, lxns.ifBlank { null })
            officialLoading = false
            result.fold(
                onSuccess = { summary ->
                    if (lxns.isNotBlank()) repo.setSetting("lxnsToken", lxns)
                    qrInput = ""
                    val base = "官方成绩已更新：${summary.scoreCount} 条 · DX Rating ${summary.rating}"
                    val suffix = when {
                        !summary.lxnsTokenPresent -> ""
                        summary.lxnsError != null -> " · 落雪上传失败：${summary.lxnsError}"
                        else -> buildString {
                            append(" · 已上传落雪云端（${summary.lxnsChanged} 条变化")
                            if (summary.lxnsProfileSynced) append("，头像、姓名框与背景已同步")
                            append("）")
                        }
                    }
                    show(base + suffix)
                    onDismissSheet()
                },
                onFailure = { error -> show(error.message ?: "官方成绩更新失败") },
            )
        }
    }

    val qrImageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            qrDecoding = true
            try {
                val decoded = withContext(Dispatchers.IO) { decodeQrFromUri(context, uri) }
                if (decoded.isNullOrBlank()) {
                    show("没有从这张图片里识别到二维码，请换一张清晰的截图")
                } else {
                    qrInput = decoded
                    syncOfficial(decoded)
                }
            } catch (e: Exception) {
                show(e.message ?: "二维码识别失败")
            } finally {
                qrDecoding = false
            }
        }
    }

    // 1. Official QR sync sheet -------------------------------------------
    MaiSheet(
        onDismiss = onDismissSheet,
        title = "官方成绩 · 扫码更新",
        open = activeSheet == ProfileSheet.QR_SYNC,
    ) {
        Text(
            "微信 → 舞萌公众号 → 我的记录 → 玩家二维码。截图后用「相册识别」，或长按复制链接粘贴。二维码约 10 分钟有效，只在本机兑换、不保存。",
            color = Muted,
            fontSize = 11.sp,
            lineHeight = 16.sp,
        )
        Spacer(Modifier.height(10.dp))
        MaiTextField(
            value = qrInput,
            onValueChange = { qrInput = it },
            placeholder = "SGWCMAID… 或 wq.wahlap.net 链接",
            imeAction = ImeAction.Done,
            onImeAction = { syncOfficial(qrInput) },
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            MaiPrimaryButton(
                text = "更新成绩",
                icon = Icons.Rounded.Refresh,
                modifier = Modifier.weight(1f),
                loading = officialLoading,
                onClick = { syncOfficial(qrInput) },
            )
            MaiGhostButton(
                text = if (qrDecoding) "识别中…" else "相册识别",
                icon = Icons.Rounded.PhotoLibrary,
                modifier = Modifier.weight(1f),
                enabled = !qrDecoding && !officialLoading,
                onClick = { qrImageLauncher.launch("image/*") },
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MaiGhostButton(
                text = "打开微信",
                icon = Icons.Rounded.OpenInNew,
                modifier = Modifier.weight(1f),
                onClick = { if (!PlatformActions.openWeChat(context)) show("未检测到微信") },
            )
            MaiChip(
                text = "粘贴",
                onClick = {
                    val text = clipboard.getText()?.text?.trim().orEmpty()
                    if (text.isBlank()) show("剪贴板里没有内容") else qrInput = text
                },
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "读取官方全量成绩（含 FC / FS 与 DX 分）。已绑定落雪时，同一份成绩与头像 / 姓名框 / 背景会自动上传云端备份。若账号正在机台游玩，请先结束游戏。",
            color = Muted,
            fontSize = 10.sp,
            lineHeight = 15.sp,
        )
    }

    // 2. Lxns cloud storage sheet -----------------------------------------
    MaiSheet(
        onDismiss = onDismissSheet,
        title = "绑定落雪",
        open = activeSheet == ProfileSheet.LXNS,
    ) {
        Text(
            "落雪用来把数据备份到云端，不是成绩来源。成绩、头像、姓名框与背景以微信公众号官方扫码为准；绑定个人密钥后，扫码同步会自动把成绩与头像 / 姓名框 / 背景上传到落雪。昵称、RATING、段位、阶级、称号与星级由落雪自行同步维护，个人密钥无法直接写入。",
            color = SubText,
            fontSize = 11.sp,
            lineHeight = 17.sp,
        )
        if (prober != null) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Surface2)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "当前成绩：${prober.nickname.ifBlank { prober.playerName }} · ${prober.rating}",
                    color = SubText,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (tokenConfigured) {
                    Text(
                        "已绑定",
                        color = Violet,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        MaiTextField(
            value = token,
            onValueChange = { token = it },
            placeholder = "落雪个人 API 密钥",
            imeAction = ImeAction.Done,
            onImeAction = { uploadLocal() },
        )
        Spacer(Modifier.height(10.dp))
        MaiPrimaryButton(
            text = if (uploading) "正在上传云端…" else "上传本机数据到落雪云端",
            icon = Icons.Rounded.FileUpload,
            modifier = Modifier.fillMaxWidth(),
            loading = uploading,
            onClick = { uploadLocal() },
        )
        Spacer(Modifier.height(8.dp))
        MaiGhostButton(
            text = if (fetching) "正在从云端恢复…" else "从落雪云端恢复成绩",
            icon = Icons.Rounded.Refresh,
            modifier = Modifier.fillMaxWidth(),
            enabled = !uploading && !fetching,
            onClick = { fetchScores() },
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "密钥只保存在本机。在「落雪 → 账号详情 → 个人 API」生成。恢复仅在换机或本地数据丢失时使用，不会覆盖名片与头像。",
            color = Muted,
            fontSize = 10.sp,
            lineHeight = 15.sp,
        )
    }

    // 3. Sync prep sheet --------------------------------------------------
    MaiSheet(
        onDismiss = onDismissSheet,
        title = "权限准备 · 微信写入",
        open = activeSheet == ProfileSheet.SYNC_PREP,
    ) {
        Text(
            "把收藏夹写回微信公众号「我的收藏」前，需要安装一次 CA 证书，并允许通知与后台运行。",
            color = Muted,
            fontSize = 11.sp,
            lineHeight = 16.sp,
        )
        Spacer(Modifier.height(10.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Surface2)
                .padding(vertical = 4.dp),
        ) {
            SetupRow(
                ok = status.caInstalled,
                icon = Icons.Rounded.Security,
                label = "CA 证书",
                desc = if (status.caInstalled) "已安装到用户证书库" else "首次同步前安装一次",
                action = if (status.caInstalled) "重新安装" else "安装",
                onAction = {
                    scope.launch {
                        val message = withContext(Dispatchers.IO) { PlatformActions.installCa(activity) }
                        show(message)
                    }
                },
            )
            SetupRow(
                ok = status.wechatInstalled,
                icon = Icons.Rounded.Smartphone,
                label = "微信",
                desc = if (status.wechatInstalled) "已安装" else "未检测到",
            )
            SetupRow(
                ok = status.notificationsGranted,
                icon = Icons.Rounded.Notifications,
                label = "通知权限",
                desc = "同步进度显示在通知栏",
                action = if (status.notificationsGranted) null else "申请",
                onAction = { requestNotifications() },
            )
            SetupRow(
                ok = status.batteryOptimized,
                icon = Icons.Rounded.BatterySaver,
                label = "电池优化",
                desc = "避免同步时被系统冻结",
                action = if (status.batteryOptimized) null else "去设置",
                onAction = { PlatformActions.requestBatteryOptimization(activity) },
            )
        }
        Spacer(Modifier.height(10.dp))
        MaiGhostButton(
            text = "打开微信应用详情（安装证书后强行停止一次）",
            icon = Icons.Rounded.OpenInNew,
            onClick = { PlatformActions.openWeChatAppInfo(context) },
        )
    }

    // 4. Backup sheet -----------------------------------------------------
    MaiSheet(
        onDismiss = onDismissSheet,
        title = "备份与恢复",
        open = activeSheet == ProfileSheet.BACKUP,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Surface2)
                .padding(12.dp),
        ) {
            Text(
                "备份包含歌单、收藏夹、成绩、同步快照和设置；默认不包含落雪个人 API 密钥。卸载 App 前请先导出。",
                color = SubText,
                fontSize = 11.sp,
                lineHeight = 17.sp,
            )
        }
        Spacer(Modifier.height(12.dp))
        MaiPrimaryButton(
            text = "导出备份到下载目录",
            icon = Icons.Rounded.FileDownload,
            modifier = Modifier.fillMaxWidth(),
            loading = exporting,
            onClick = {
                scope.launch {
                    exporting = true
                    try {
                        val payload = repo.buildBackup(false)
                        val fileName = "maidazi-backup-${LocalDate.now()}.json"
                        val path = withContext(Dispatchers.IO) {
                            PlatformActions.saveTextToDownloads(
                                context,
                                fileName,
                                "application/json",
                                payload.toString(2),
                            )
                        }
                        show("备份已保存：$path")
                        onDismissSheet()
                    } catch (e: Exception) {
                        PlatformActions.toast(context, e.message ?: "导出失败")
                    } finally {
                        exporting = false
                    }
                }
            },
        )
        Spacer(Modifier.height(10.dp))
        MaiGhostButton(
            text = "从文件导入备份",
            icon = Icons.Rounded.FileUpload,
            modifier = Modifier.fillMaxWidth(),
            enabled = !importing,
            onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "导入会覆盖当前歌单、收藏夹、成绩和快照，请先导出当前备份。",
            color = Muted,
            fontSize = 10.sp,
            lineHeight = 15.sp,
            modifier = Modifier.fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }

    // 5. About sheet ------------------------------------------------------
    MaiSheet(
        onDismiss = onDismissSheet,
        title = "关于 mai搭子",
        open = activeSheet == ProfileSheet.ABOUT,
    ) {
        Text(
            "版本 ${appInfo.versionName} · mai搭子（maimate），本地优先的舞萌 DX 管理工具。成绩、名片与头像来自微信公众号官方二维码同步；曲库来自落雪查分器（Lxns），成绩可选上传落雪云端备份。名牌、RATING 底板等街机素材版权归 SEGA / 华立科技所有，仅随本应用本机使用。本应用是非官方粉丝作品，与 SEGA / 华立无关。",
            color = SubText,
            fontSize = 11.sp,
            lineHeight = 18.sp,
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("曲库", "${songs.size}")
            StatTile("歌单", "${playlists.size}")
            StatTile("收藏夹", "${slots.size}/30")
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "同步快照 $snapshotCount 条 · 数据只存本机" +
                if (latestSnapshot != null) " · 上次 ${formatDate(latestSnapshot.createdAt)}" else "",
            color = Muted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        MaiGhostButton(
            text = when {
                checkingUpdate -> "正在检查更新…"
                availableUpdate != null -> "发现新版本 v${availableUpdate!!.versionName}，点击更新"
                else -> "检查更新"
            },
            icon = Icons.Rounded.SystemUpdate,
            modifier = Modifier.fillMaxWidth(),
            enabled = !checkingUpdate,
            onClick = {
                onDismissSheet()
                viewModel.updater.checkForUpdate(manual = true)
            },
        )
    }

    MaiConfirmDialog(
        open = clearAllOpen,
        title = "清除个人数据？",
        message = "会删除全部歌单、收藏夹、成绩、同步快照和设置。内置曲库不受影响，操作不可撤销。",
        confirmText = "清除",
        danger = true,
        onDismiss = onDismissClearAll,
        onConfirm = {
            onDismissClearAll()
            scope.launch {
                repo.clearPersonalData()
                token = ""
                show("已清除个人数据")
            }
        },
    )
}

private fun decodeQrFromUri(context: Context, uri: Uri): String? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, bounds)
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    while (bounds.outWidth / sample > 1800 || bounds.outHeight / sample > 1800) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, options)
    } ?: return null

    return try {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val source = RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
        val binary = BinaryBitmap(HybridBinarizer(source))
        MultiFormatReader()
            .decode(binary, mapOf(DecodeHintType.TRY_HARDER to true))
            .text
    } catch (_: Exception) {
        null
    } finally {
        bitmap.recycle()
    }
}

@Composable
private fun DrawerMiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            color = InkText,
            fontSize = 20.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-0.3).sp,
        )
        Spacer(Modifier.height(2.dp))
        Text(label, color = Muted, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun DrawerSectionLabel(text: String) {
    Text(
        text,
        color = Muted,
        fontSize = 11.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.5.sp,
        modifier = Modifier.padding(start = 6.dp, top = 3.dp, bottom = 1.dp),
    )
}

@Composable
private fun DrawerDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 72.dp, end = 18.dp)
            .height(0.6.dp)
            .background(Line.copy(alpha = 0.07f)),
    )
}

@Composable
private fun DrawerMenuRow(
    icon: ImageVector,
    iconColor: Color,
    title: String,
    subtitle: String,
    titleColor: Color = InkText,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(iconColor.copy(alpha = 0.13f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = titleColor, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(1.dp))
            Text(
                subtitle,
                color = Muted,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) {
            trailing()
        } else {
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = Muted.copy(alpha = 0.55f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SetupRow(
    ok: Boolean,
    icon: ImageVector,
    label: String,
    desc: String,
    action: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(if (ok) Teal.copy(alpha = 0.13f) else SurfaceWhite),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (ok) Icons.Rounded.CheckCircle else icon,
                contentDescription = null,
                tint = if (ok) Teal else Muted,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, color = InkText, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            Text(desc, color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Medium)
        }
        if (action != null && onAction != null) {
            MaiChip(text = action, onClick = onAction)
        }
    }
}
