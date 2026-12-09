package com.maimai.favpoc.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.maimai.favpoc.AppViewModel
import com.maimai.favpoc.data.SidebarBackground
import com.maimai.favpoc.data.SnapshotRow
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.platform.PlatformActions
import com.maimai.favpoc.ui.components.LocalSnackbarHostState
import com.maimai.favpoc.ui.components.MaiIconButton
import com.maimai.favpoc.ui.components.formatDate
import com.maimai.favpoc.ui.theme.Danger
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Line
import com.maimai.favpoc.ui.theme.Muted
import com.maimai.favpoc.ui.theme.Orange
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.Sky
import com.maimai.favpoc.ui.theme.Surface2
import com.maimai.favpoc.ui.theme.SurfaceWhite
import com.maimai.favpoc.ui.theme.Teal
import com.maimai.favpoc.update.UpdateUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    viewModel: AppViewModel,
    songs: List<Song>,
    latestSnapshot: SnapshotRow?,
    onOpenSheet: (ProfileSheet) -> Unit,
    onRequestClearAll: () -> Unit,
    onClose: () -> Unit,
) {
    BackHandler { onClose() }

    val repo = viewModel.repo
    val context = LocalContext.current
    val snackbar = LocalSnackbarHostState.current
    val scope = rememberCoroutineScope()
    val settings by repo.settings.collectAsStateWithLifecycle()
    val snapshotCount by repo.snapshotCount.collectAsStateWithLifecycle()
    val appInfo = remember { PlatformActions.appInfo(context) }
    val availableUpdate by viewModel.updater.availableRelease.collectAsStateWithLifecycle()
    val updateUiState by viewModel.updater.uiState.collectAsStateWithLifecycle()
    val checkedUpToDate by viewModel.updater.checkedUpToDate.collectAsStateWithLifecycle()
    val checkingUpdate = updateUiState is UpdateUiState.Checking

    var catalogLoading by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf(PlatformActions.emptyPreflight()) }

    val backgroundRevision by SidebarBackground.revision.collectAsStateWithLifecycle()
    val hasCustomBackground = remember(backgroundRevision) { SidebarBackground.hasCustom(context) }
    val backgroundModel = remember(backgroundRevision) { SidebarBackground.model(context) }
    var backgroundSaving by remember { mutableStateOf(false) }

    val backgroundPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            backgroundSaving = true
            val result = SidebarBackground.saveFromUri(context, uri)
            backgroundSaving = false
            result.fold(
                onSuccess = { snackbar.showSnackbar("侧边栏背景已更新") },
                onFailure = { snackbar.showSnackbar(it.message ?: "背景更新失败") },
            )
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        scope.launch {
            status = withContext(Dispatchers.IO) { PlatformActions.preflight(context) }
        }
    }
    LaunchedEffect(Unit) {
        status = withContext(Dispatchers.IO) { PlatformActions.preflight(context) }
    }

    val permissionsReady = status.caInstalled && status.notificationsGranted

    Box(modifier = Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Surface2,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MaiIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        onClick = onClose,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "设置",
                        color = InkText,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .padding(top = 4.dp, bottom = 24.dp),
                ) {
                    SettingsSectionLabel("外观")
                    SettingsCardGroup {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(SidebarBackground.ASPECT_RATIO),
                        ) {
                            AsyncImage(
                                model = backgroundModel,
                                contentDescription = "侧边栏背景预览",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                            if (backgroundSaving) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.28f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                    )
                                }
                            }
                        }
                        SettingsDivider()
                        SettingsMenuRow(
                            icon = Icons.Rounded.PhotoLibrary,
                            iconTint = Pink,
                            title = "自定义侧边栏背景",
                            subtitle = when {
                                backgroundSaving -> "正在处理照片…"
                                hasCustomBackground -> "已使用自定义照片，点击更换"
                                else -> "当前为默认插画，点击上传（自动居中裁剪）"
                            },
                            trailing = {
                                Icon(
                                    Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = Muted.copy(alpha = 0.45f),
                                    modifier = Modifier.size(17.dp),
                                )
                            },
                            onClick = {
                                if (!backgroundSaving) backgroundPicker.launch("image/*")
                            },
                        )
                        if (hasCustomBackground) {
                            SettingsDivider()
                            SettingsMenuRow(
                                icon = Icons.Outlined.Refresh,
                                iconTint = Muted,
                                title = "恢复默认背景",
                                subtitle = "删除自定义照片，使用内置插画",
                                onClick = {
                                    SidebarBackground.clear(context)
                                    scope.launch { snackbar.showSnackbar("已恢复默认背景") }
                                },
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    SettingsSectionLabel("曲库与环境")
                    SettingsCardGroup {
                        SettingsMenuRow(
                            icon = Icons.Outlined.Refresh,
                            iconTint = Teal,
                            title = "更新曲库",
                            subtitle = settings["catalogUpdatedAt"]?.let { "上次更新 ${formatDate(it)}" }
                                ?: "当前使用内置曲库（${songs.size} 首）",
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
                        SettingsDivider()
                        SettingsMenuRow(
                            icon = Icons.Outlined.VerifiedUser,
                            iconTint = Sky,
                            title = "权限准备",
                            subtitle = if (permissionsReady) {
                                "证书与通知权限已就绪"
                            } else {
                                "微信写入所需的 CA 证书与通知权限"
                            },
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(
                                                if (permissionsReady) Teal.copy(alpha = 0.12f)
                                                else Orange.copy(alpha = 0.14f),
                                            )
                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            if (permissionsReady) "已就绪" else "待配置",
                                            color = if (permissionsReady) Teal else Orange,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = Muted.copy(alpha = 0.45f),
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                            },
                            onClick = { onOpenSheet(ProfileSheet.SYNC_PREP) },
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    SettingsSectionLabel("数据管理")
                    SettingsCardGroup {
                        SettingsMenuRow(
                            icon = Icons.Outlined.Save,
                            iconTint = Orange,
                            title = "备份与恢复",
                            subtitle = "导出 / 导入 JSON · 同步快照 $snapshotCount 条",
                            onClick = { onOpenSheet(ProfileSheet.BACKUP) },
                        )
                        SettingsDivider()
                        SettingsMenuRow(
                            icon = Icons.Outlined.FileUpload,
                            iconTint = Teal,
                            title = "导出诊断日志",
                            subtitle = "打包运行与同步日志到下载目录",
                            onClick = {
                                scope.launch {
                                    val msg = withContext(Dispatchers.IO) { PlatformActions.exportLogs(context) }
                                    snackbar.showSnackbar(msg)
                                }
                            },
                        )
                        SettingsDivider()
                        SettingsMenuRow(
                            icon = Icons.Outlined.DeleteOutline,
                            iconTint = Danger,
                            title = "清除个人数据",
                            titleColor = Danger,
                            subtitle = "删除本机成绩、歌单、收藏夹与设置",
                            onClick = onRequestClearAll,
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    SettingsSectionLabel("关于")
                    SettingsCardGroup {
                        SettingsMenuRow(
                            icon = Icons.Rounded.SystemUpdate,
                            iconTint = if (availableUpdate != null) Pink else Sky,
                            title = "检查更新",
                            subtitle = when {
                                checkingUpdate -> "正在检查新版本…"
                                availableUpdate != null -> "发现新版本 v${availableUpdate!!.versionName}，点击更新"
                                checkedUpToDate -> "当前版本 v${appInfo.versionName} · 已是最新"
                                else -> "当前版本 v${appInfo.versionName}"
                            },
                            trailing = when {
                                checkingUpdate -> {
                                    {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            color = Pink,
                                            strokeWidth = 2.dp,
                                        )
                                    }
                                }
                                availableUpdate != null -> {
                                    {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(Pink)
                                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                            ) {
                                                Text(
                                                    "有新版",
                                                    color = Color.White,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Black,
                                                )
                                            }
                                            Spacer(Modifier.width(4.dp))
                                            Icon(
                                                Icons.Rounded.ChevronRight,
                                                contentDescription = null,
                                                tint = Muted.copy(alpha = 0.45f),
                                                modifier = Modifier.size(17.dp),
                                            )
                                        }
                                    }
                                }
                                else -> null
                            },
                            onClick = { viewModel.updater.openOrCheckForUpdate() },
                        )
                        SettingsDivider()
                        SettingsMenuRow(
                            icon = Icons.Outlined.Info,
                            iconTint = Pink,
                            title = "关于 mai搭子",
                            subtitle = "版本 ${appInfo.versionName} · ${appInfo.device}",
                            onClick = { onOpenSheet(ProfileSheet.ABOUT) },
                        )
                    }

                    Spacer(Modifier.height(18.dp))
                    Text(
                        buildString {
                            append("本地优先存储 · 同步快照 $snapshotCount 条")
                            if (latestSnapshot != null) {
                                append(" · 上次同步 ${formatDate(latestSnapshot.createdAt)}")
                            }
                        },
                        color = Muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding(),
        ) { data ->
            Snackbar(
                containerColor = Line,
                contentColor = Color.White,
                shape = RoundedCornerShape(50),
                modifier = Modifier.padding(horizontal = 26.dp, vertical = 12.dp),
            ) {
                Text(
                    data.visuals.message,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text,
        color = Muted,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.4.sp,
        modifier = Modifier.padding(start = 8.dp, bottom = 6.dp),
    )
}

@Composable
private fun SettingsCardGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(SurfaceWhite),
        content = content,
    )
}

@Composable
private fun SettingsDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 52.dp, end = 16.dp)
            .height(0.6.dp)
            .background(Line.copy(alpha = 0.06f)),
    )
}

@Composable
private fun SettingsMenuRow(
    icon: ImageVector,
    iconTint: Color,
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
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                color = titleColor,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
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
        Spacer(Modifier.width(8.dp))
        if (trailing != null) {
            trailing()
        } else {
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = Muted.copy(alpha = 0.45f),
                modifier = Modifier.size(17.dp),
            )
        }
    }
}
