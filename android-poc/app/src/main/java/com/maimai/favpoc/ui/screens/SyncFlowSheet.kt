package com.maimai.favpoc.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maimai.favpoc.AppViewModel
import com.maimai.favpoc.data.MaiAssets
import com.maimai.favpoc.data.RemoteFavoriteChoice
import com.maimai.favpoc.data.RemoteItem
import com.maimai.favpoc.data.RemoteMatch
import com.maimai.favpoc.data.SlotRow
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.data.SyncSession
import com.maimai.favpoc.data.SyncTarget
import com.maimai.favpoc.data.findSongForRemote
import com.maimai.favpoc.data.genreHint
import com.maimai.favpoc.data.nowIso
import com.maimai.favpoc.data.preferredLevelIndex
import com.maimai.favpoc.data.toJson
import com.maimai.favpoc.platform.PlatformActions
import com.maimai.favpoc.platform.Preflight
import com.maimai.favpoc.ui.components.ChartSpecRow
import com.maimai.favpoc.ui.components.Jacket
import com.maimai.favpoc.ui.components.LocalActivity
import com.maimai.favpoc.ui.components.LocalSnackbarHostState
import com.maimai.favpoc.ui.components.LocalStartSyncVpn
import com.maimai.favpoc.ui.components.MaiCard
import com.maimai.favpoc.ui.components.MaiDangerButton
import com.maimai.favpoc.ui.components.MaiGhostButton
import com.maimai.favpoc.ui.components.MaiPrimaryButton
import com.maimai.favpoc.ui.components.MaiSheet
import com.maimai.favpoc.ui.theme.AmberBg
import com.maimai.favpoc.ui.theme.AmberText
import com.maimai.favpoc.ui.theme.Danger
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Line
import com.maimai.favpoc.ui.theme.Muted
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.SubText
import com.maimai.favpoc.ui.theme.Surface2
import com.maimai.favpoc.ui.theme.Teal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SyncStage { PREP, CONFIRM, RUNNING, RESULT }

private val STEP_ORDER = listOf(
    "waiting_wechat",
    "reading",
    "checking",
    "writing",
    "verifying",
    "success",
)

private fun stepIndex(status: String): Int =
    STEP_ORDER.indexOf(status).let { if (it < 0) 0 else it }

@Composable
fun SyncFlowSheet(
    viewModel: AppViewModel,
    initialMode: String,
    slots: List<SlotRow>,
    songs: List<Song>,
    onDismiss: () -> Unit,
    onGoSlots: () -> Unit,
) {
    val repo = viewModel.repo
    val sync = viewModel.sync
    val activity = LocalActivity.current
    val context = LocalContext.current
    val startVpn = LocalStartSyncVpn.current
    val snackbar = LocalSnackbarHostState.current
    val scope = rememberCoroutineScope()

    val session by sync.session.collectAsStateWithLifecycle()
    val settings by repo.settings.collectAsStateWithLifecycle()
    val scores by repo.scores.collectAsStateWithLifecycle()

    var mode by rememberSaveable { mutableStateOf(initialMode) }
    var stage by rememberSaveable { mutableStateOf(SyncStage.PREP) }
    var starting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var status by remember { mutableStateOf(PlatformActions.emptyPreflight()) }
    var pullSelected by remember { mutableStateOf(setOf<Int>()) }
    var pullReplace by rememberSaveable { mutableStateOf(true) }
    var pullLevels by remember { mutableStateOf<Map<Int, Int>>(emptyMap()) }
    var editPullRow by remember { mutableStateOf<PullRow?>(null) }
    var savedSessionId by remember { mutableStateOf<String?>(null) }

    val songMap = remember(songs) { songs.associateBy { it.id } }
    val targets = remember(slots, songMap) {
        slots.map { slot ->
            val song = songMap[slot.songId]
            SyncTarget(
                songId = slot.songId,
                title = song?.title ?: "#${slot.songId}",
                artist = song?.artist.orEmpty(),
                genreHint = genreHint(song?.genre.orEmpty(), slot.songId),
                chartType = slot.chartType,
            )
        }
    }

    val pullRows = remember(session?.remoteAfter, songs, settings, scores) {
        session?.remoteAfter.orEmpty().mapIndexed { index, item ->
            val match = findSongForRemote(item, songs)
            PullRow(
                index = index,
                item = item,
                match = match,
                levelIndex = match.song?.let {
                    preferredLevelIndex(it, item.chartType, settings, scores)
                } ?: 3,
            )
        }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        scope.launch {
            status = withContext(Dispatchers.IO) { PlatformActions.preflight(context) }
        }
    }

    fun refreshPreflight() {
        scope.launch {
            status = withContext(Dispatchers.IO) { PlatformActions.preflight(context) }
        }
    }

    fun requestNotifications() {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(Unit) {
        // The sheet keeps saveable state between open/close cycles; always enter
        // on the mode the caller asked for and start from a clean prep screen.
        mode = initialMode
        stage = SyncStage.PREP
        pullReplace = true
        error = ""
        pullLevels = emptyMap()
        editPullRow = null
        sync.reset()
        requestNotifications()
        refreshPreflight()
    }

    LaunchedEffect(session?.id) {
        pullLevels = emptyMap()
        editPullRow = null
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        refreshPreflight()
    }

    LaunchedEffect(session?.status, stage) {
        val current = session ?: return@LaunchedEffect
        if (current.isTerminal() && stage == SyncStage.RUNNING) {
            stage = SyncStage.RESULT
        }
    }

    // Persist a snapshot exactly once per successful session, mirroring the web app.
    LaunchedEffect(session?.id, session?.status) {
        val current = session ?: return@LaunchedEffect
        if (current.status != "success" || savedSessionId == current.id) return@LaunchedEffect
        savedSessionId = current.id
        val isPull = current.mode == "pull"
        repo.saveSnapshot(
            com.maimai.favpoc.data.SnapshotRow(
                id = current.id,
                direction = if (isPull) "pull" else "push",
                status = "committed",
                summary = if (isPull) {
                    "抓取公众号收藏 ${current.remoteAfter.size} 首"
                } else {
                    "写回公众号 ${if (current.verifiedCount > 0) current.verifiedCount else current.targets.size} 首并校验通过"
                },
                createdAt = nowIso(),
                remoteBefore = current.remoteBefore,
                remoteAfter = current.remoteAfter,
                targets = current.targets,
                sessionId = current.id,
            ),
        )
        if (isPull) {
            pullSelected = current.remoteAfter.mapIndexedNotNull { index, item ->
                if (findSongForRemote(item, songs).song != null) index else null
            }.toSet()
        }
    }

    fun show(message: String) {
        scope.launch { snackbar.showSnackbar(message) }
    }

    fun beginPush() {
        error = ""
        starting = true
        val result = sync.startPush(
            targets = targets,
            startVpn = startVpn,
        )
        starting = false
        if (!result.ok) {
            error = result.error ?: "启动同步失败"
            stage = SyncStage.RESULT
        } else {
            stage = SyncStage.RUNNING
        }
    }

    fun beginPull() {
        error = ""
        starting = true
        val result = sync.startPull(startVpn)
        starting = false
        if (!result.ok) {
            error = result.error ?: "启动抓取失败"
            stage = SyncStage.RESULT
        } else {
            stage = SyncStage.RUNNING
        }
    }

    fun handleDismiss() {
        if (stage == SyncStage.RUNNING) {
            sync.stop()
        }
        onDismiss()
    }

    fun importPull() {
        val selected = pullRows
            .filter { it.index in pullSelected }
            .map { RemoteFavoriteChoice(it.item, pullLevels[it.index] ?: it.levelIndex) }
        scope.launch {
            val result = repo.importRemoteFavorites(selected, replace = pullReplace)
            val name = result.playlistName
            show(
                when {
                    selected.isNotEmpty() && result.added == 0 ->
                        "没有可导入的曲目，本地歌单未改动"
                    name == null ->
                        "没有可导入的曲目，本地歌单未改动"
                    pullReplace ->
                        "已用 ${result.added} 首覆盖「$name」，并设为收藏夹" +
                            if (result.missing > 0) "，${result.missing} 首未匹配" else ""
                    else ->
                        "已追加 ${result.added} 首到「$name」" +
                            if (result.missing > 0) "，${result.missing} 首未匹配" else ""
                },
            )
            onDismiss()
        }
    }

    MaiSheet(onDismiss = { handleDismiss() }, fullHeight = true) {
        when (stage) {
            SyncStage.PREP -> PrepSection(
                mode = mode,
                onModeChange = { mode = it },
                status = status,
                slotCount = slots.size,
                starting = starting,
                onInstallCa = {
                    scope.launch {
                        val message = withContext(Dispatchers.IO) {
                            PlatformActions.installCa(activity)
                        }
                        PlatformActions.toast(context, message)
                        delay(1200)
                        refreshPreflight()
                    }
                },
                onRequestNotifications = { requestNotifications() },
                onBatteryOptimization = { PlatformActions.requestBatteryOptimization(activity) },
                onOpenWeChatInfo = { PlatformActions.openWeChatAppInfo(context) },
                onNext = {
                    if (mode == "push") stage = SyncStage.CONFIRM else beginPull()
                },
            )

            SyncStage.CONFIRM -> ConfirmSection(
                targets = targets,
                slots = slots,
                songMap = songMap,
                starting = starting,
                error = error,
                onBack = { stage = SyncStage.PREP },
                onStart = { beginPush() },
            )

            SyncStage.RUNNING -> RunningSection(
                session = session,
                mode = mode,
                onOpenWeChat = { PlatformActions.openWeChat(context) },
                onStop = {
                    sync.stop()
                    show("已停止同步")
                    onDismiss()
                },
            )

            SyncStage.RESULT -> {
                ResultSection(
                    session = session,
                    error = error,
                    mode = mode,
                    songMap = songMap,
                    pullRows = pullRows,
                    pullLevels = pullLevels,
                    pullSelected = pullSelected,
                    pullReplace = pullReplace,
                    onPullReplaceChange = { pullReplace = it },
                    onTogglePull = { index, checked ->
                        pullSelected = if (checked) pullSelected + index else pullSelected - index
                    },
                    onEditPullLevel = { index -> editPullRow = pullRows.firstOrNull { it.index == index } },
                    onImportPull = { importPull() },
                    onGoSlots = {
                        onDismiss()
                        onGoSlots()
                    },
                    onRetry = {
                        stage = SyncStage.CONFIRM
                        error = ""
                        sync.reset()
                    },
                    onRetryPull = {
                        error = ""
                        sync.reset()
                        beginPull()
                    },
                    onClose = onDismiss,
                )
                editPullRow?.let { row ->
                    val song = row.match.song
                    if (song != null) {
                        ChartPickerSheet(
                            song = song,
                            currentType = row.item.chartType,
                            currentLevelIndex = pullLevels[row.index] ?: row.levelIndex,
                            scores = scores,
                            title = "选择导入难度",
                            hint = "导入「${song.title}」时将使用这个谱面",
                            typeFilter = row.item.chartType,
                            onPick = { option ->
                                pullLevels = pullLevels + (row.index to option.levelIndex)
                                editPullRow = null
                            },
                            onDismiss = { editPullRow = null },
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Prep
// ---------------------------------------------------------------------------

@Composable
private fun PrepSection(
    mode: String,
    onModeChange: (String) -> Unit,
    status: Preflight,
    slotCount: Int,
    starting: Boolean,
    onInstallCa: () -> Unit,
    onRequestNotifications: () -> Unit,
    onBatteryOptimization: () -> Unit,
    onOpenWeChatInfo: () -> Unit,
    onNext: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text(
            if (mode == "push") "同步到机台" else "导入公众号收藏",
            color = InkText,
            fontSize = 21.sp,
            fontWeight = FontWeight.Black,
        )
        Text(
            "写回微信公众号「我的收藏」，机台即可直接开打",
            color = Muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Surface2)
                .padding(3.dp),
        ) {
            listOf("push" to "写回机台", "pull" to "拉取收藏").forEach { (value, label) ->
                val active = mode == value
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (active) Pink else Color.Transparent)
                        .clickable { onModeChange(value) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        color = if (active) Color.White else Muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        MaiCard {
            SyncCheckRow(
                ok = status.caInstalled,
                label = "CA 证书",
                desc = if (status.caInstalled) "已安装到用户证书库" else "首次需要安装，只需一次",
                action = if (status.caInstalled) null else "去安装",
                onAction = onInstallCa,
            )
            RowDivider()
            SyncCheckRow(
                ok = status.wechatInstalled,
                label = "微信",
                desc = if (status.wechatInstalled) "已安装" else "未检测到微信",
            )
            RowDivider()
            SyncCheckRow(
                ok = status.vpnPrepared,
                label = "VPN 授权",
                desc = if (status.vpnPrepared) "已授权" else "开始同步时会弹出系统授权",
            )
            RowDivider()
            SyncCheckRow(
                ok = status.notificationsGranted,
                label = "通知权限",
                desc = "同步时在通知栏显示进度",
                action = if (status.notificationsGranted) null else "申请",
                onAction = onRequestNotifications,
            )
            RowDivider()
            SyncCheckRow(
                ok = status.batteryOptimized,
                label = "电池优化",
                desc = "关闭后可避免同步被系统冻结",
                action = if (status.batteryOptimized) null else "去设置",
                onAction = onBatteryOptimization,
            )
        }

        if (status.otherVpnActive) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(AmberBg)
                    .padding(11.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = AmberText,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    "检测到其他 VPN 正在运行。Android 同时只允许一个 VPN，点击开始同步连接本应用 VPN 时，系统会自动断开当前代理软件。",
                    color = AmberText,
                    fontSize = 10.5.sp,
                    lineHeight = 16.sp,
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Surface2)
                .padding(12.dp),
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Smartphone,
                        contentDescription = null,
                        tint = SubText,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        "首次使用请强制停止微信一次",
                        color = SubText,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    "微信 XWeb 会缓存证书信任库。安装 CA 后，到微信应用详情页点「强行停止」，再重新打开微信，之后就不用重复了。",
                    color = Muted,
                    fontSize = 10.5.sp,
                    lineHeight = 16.sp,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(Color.White)
                        .border(0.8.dp, Line.copy(alpha = 0.14f), RoundedCornerShape(11.dp))
                        .clickable(onClick = onOpenWeChatInfo)
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = SubText,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        "打开微信应用详情",
                        color = InkText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        if (mode == "push" && slotCount == 0) {
            Spacer(Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Surface2)
                    .padding(12.dp),
            ) {
                Text(
                    "本地收藏夹还没有内容",
                    color = InkText,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    "如果公众号里已经有收藏，先导入一次，会自动生成「机台收藏」歌单并设为收藏夹；也可以从歌单添加曲目后再写回。",
                    color = Muted,
                    fontSize = 10.5.sp,
                    lineHeight = 16.sp,
                )
                Spacer(Modifier.height(8.dp))
                MaiGhostButton(
                    text = "导入公众号收藏",
                    icon = Icons.Rounded.Download,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onModeChange("pull") },
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        MaiPrimaryButton(
            text = if (mode == "push") "下一步：确认 $slotCount 首" else "开始抓取公众号收藏",
            icon = Icons.Rounded.Shield,
            modifier = Modifier.fillMaxWidth(),
            enabled = status.wechatInstalled && (mode == "pull" || slotCount > 0),
            loading = starting,
            onClick = onNext,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "同步期间请留在微信「舞萌丨中二 → 我的记录」页面，完成后回到 App 查看结果。",
            color = Muted,
            fontSize = 9.5.sp,
            lineHeight = 14.sp,
            modifier = Modifier.fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

// ---------------------------------------------------------------------------
// Confirm
// ---------------------------------------------------------------------------

@Composable
private fun ConfirmSection(
    targets: List<SyncTarget>,
    slots: List<SlotRow>,
    songMap: Map<Int, Song>,
    starting: Boolean,
    error: String,
    onBack: () -> Unit,
    onStart: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("确认要写入的曲目", color = InkText, fontSize = 20.sp, fontWeight = FontWeight.Black)
                Text("顺序与收藏夹一致，最多 30 首", color = Muted, fontSize = 10.5.sp)
            }
            Text(
                "${targets.size}/30",
                color = Pink,
                fontSize = 24.sp,
                fontWeight = FontWeight.Black,
            )
        }
        Spacer(Modifier.height(10.dp))
        MaiCard(modifier = Modifier.weight(1f)) {
            LazyColumn {
                items(targets.size) { index ->
                    val target = targets[index]
                    val slot = slots.getOrNull(index)
                    val song = songMap[target.songId]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${index + 1}",
                            color = Muted,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.width(22.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        Jacket(
                            song = song,
                            songId = target.songId,
                            modifier = Modifier.size(36.dp),
                            corner = 9.dp,
                        )
                        Spacer(Modifier.width(9.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                target.title,
                                color = InkText,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                target.artist,
                                color = Muted,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (slot != null) {
                            val chart = song?.chart(slot.chartType, slot.levelIndex)
                            ChartSpecRow(
                                type = slot.chartType,
                                levelIndex = slot.levelIndex,
                                ds = chart?.ds,
                                compact = true,
                            )
                        }
                    }
                    RowDivider()
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Surface2)
                .padding(11.dp),
        ) {
            Text(
                "写回会直接用当前收藏夹覆盖公众号「我的收藏」（${targets.size} 首），不做冲突检查。",
                color = SubText,
                fontSize = 10.5.sp,
                lineHeight = 16.sp,
            )
        }
        if (error.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(error, color = Danger, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            MaiGhostButton(
                text = "返回",
                modifier = Modifier.weight(1f),
                onClick = onBack,
            )
            MaiPrimaryButton(
                text = "开始同步",
                icon = Icons.Rounded.Shield,
                modifier = Modifier.weight(1f),
                enabled = targets.isNotEmpty(),
                loading = starting,
                onClick = onStart,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Running
// ---------------------------------------------------------------------------

@Composable
private fun RunningSection(
    session: SyncSession?,
    mode: String,
    onOpenWeChat: () -> Unit,
    onStop: () -> Unit,
) {
    val current = session?.let { stepIndex(it.status) } ?: 0
    val steps = if (mode == "push") {
        listOf(
            "等待微信" to "打开微信 → 舞萌丨中二 → 我的记录",
            "读取收藏" to "读取当前收藏与可选曲目",
            "匹配曲目" to "在公众号可选列表里找到对应歌曲",
            "写回公众号" to "提交新的 30 首收藏",
            "回查校验" to "确认写入结果",
        )
    } else {
        listOf(
            "等待微信" to "打开微信 → 舞萌丨中二 → 我的记录",
            "读取收藏" to "读取当前收藏",
            "完成" to "准备导入",
        )
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        MaiCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Pink.copy(alpha = 0.09f))
                        .border(1.5.dp, Pink.copy(alpha = 0.25f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = Pink,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(27.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    session?.message ?: "正在启动 VPN…",
                    color = InkText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    if (session?.status == "waiting_wechat") {
                        "请保持 VPN 开启，并打开微信的「我的记录」"
                    } else {
                        "完成后会自动停止 VPN，不会影响微信聊天"
                    },
                    color = Muted,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (session?.status == "waiting_wechat") {
                    Spacer(Modifier.height(12.dp))
                    MaiPrimaryButton(
                        text = "打开微信",
                        icon = Icons.Rounded.Smartphone,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onOpenWeChat,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        MaiCard {
            steps.forEachIndexed { index, pair ->
                val done = index < current || session?.status == "success"
                val active = index == current && !done
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(27.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    done -> Teal.copy(alpha = 0.14f)
                                    active -> Pink.copy(alpha = 0.14f)
                                    else -> Surface2
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            done -> Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Teal,
                                modifier = Modifier.size(14.dp),
                            )
                            active -> CircularProgressIndicator(
                                color = Pink,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(13.dp),
                            )
                            else -> Text(
                                "${index + 1}",
                                color = Muted,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                            )
                        }
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            pair.first,
                            color = if (done || active) InkText else Muted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(pair.second, color = Muted, fontSize = 9.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
                if (index != steps.lastIndex) RowDivider()
            }
        }
        Spacer(Modifier.height(12.dp))
        MaiDangerButton(
            text = "停止同步",
            icon = Icons.Rounded.StopCircle,
            modifier = Modifier.fillMaxWidth(),
            onClick = onStop,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "同步期间请留在微信页面，完成后回到 App 查看结果。若长时间无反应，检查是否打开了「我的记录」。",
            color = Muted,
            fontSize = 9.5.sp,
            lineHeight = 14.sp,
            modifier = Modifier.fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

// ---------------------------------------------------------------------------
// Result
// ---------------------------------------------------------------------------

private data class PullRow(
    val index: Int,
    val item: RemoteItem,
    val match: RemoteMatch,
    val levelIndex: Int,
)

@Composable
private fun ResultSection(
    session: SyncSession?,
    error: String,
    mode: String,
    songMap: Map<Int, Song>,
    pullRows: List<PullRow>,
    pullLevels: Map<Int, Int>,
    pullSelected: Set<Int>,
    pullReplace: Boolean,
    onPullReplaceChange: (Boolean) -> Unit,
    onTogglePull: (Int, Boolean) -> Unit,
    onEditPullLevel: (Int) -> Unit,
    onImportPull: () -> Unit,
    onGoSlots: () -> Unit,
    onRetry: () -> Unit,
    onRetryPull: () -> Unit,
    onClose: () -> Unit,
) {
    if (error.isNotBlank() && session == null) {
        ResultError(
            message = error,
            mode = mode,
            onRetry = if (mode == "pull") onRetryPull else onRetry,
            onClose = onClose,
        )
        return
    }
    if (session == null) {
        ResultError("没有收到同步会话", mode, onRetry = onRetry, onClose = onClose)
        return
    }

    when (session.status) {
        "success" -> {
            if (session.mode == "pull") {
                Column(modifier = Modifier.fillMaxSize()) {
                    Text("已读取公众号收藏", color = Teal, fontSize = 15.sp, fontWeight = FontWeight.Black)
                    Text(
                        "公众号当前有 ${pullRows.size} 首收藏，选择要导入的曲目（写入「机台收藏」，最多 30 首）。难度默认沿用你的选择，点难度可修改。",
                        color = Muted,
                        fontSize = 10.5.sp,
                        lineHeight = 16.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Surface2)
                            .clickable { onPullReplaceChange(!pullReplace) }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = pullReplace,
                            onCheckedChange = onPullReplaceChange,
                            colors = CheckboxDefaults.colors(
                                checkedColor = Pink,
                                uncheckedColor = Line.copy(alpha = 0.5f),
                                checkmarkColor = Color.White,
                            ),
                            modifier = Modifier.size(34.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                if (pullReplace) "覆盖「机台收藏」歌单（推荐）" else "追加到当前收藏夹歌单",
                                color = InkText,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                if (pullReplace) {
                                    "新建或覆盖「机台收藏」，并设为收藏夹"
                                } else {
                                    "保留当前歌单，跳过重复曲目；没有歌单时自动新建「机台收藏」"
                                },
                                color = Muted,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    MaiCard(modifier = Modifier.weight(1f)) {
                        LazyColumn {
                            items(pullRows, key = { it.index }) { row ->
                                val checked = row.index in pullSelected
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = row.match.song != null) {
                                            onTogglePull(row.index, !checked)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        enabled = row.match.song != null,
                                        onCheckedChange = { onTogglePull(row.index, it) },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = Pink,
                                            uncheckedColor = Line.copy(alpha = 0.5f),
                                            checkmarkColor = Color.White,
                                        ),
                                        modifier = Modifier.size(34.dp),
                                    )
                                    Jacket(
                                        song = row.match.song,
                                        songId = row.match.song?.id,
                                        title = row.item.title,
                                        modifier = Modifier.size(36.dp),
                                        corner = 9.dp,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            row.match.song?.title ?: row.item.title,
                                            color = InkText,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            buildString {
                                                append(row.match.song?.artist ?: row.item.artist.ifBlank { "未知歌手" })
                                                if (row.match.song == null) {
                                                    append(" · 未匹配，导入时跳过")
                                                } else if (row.match.ambiguous) {
                                                    append(" · 同名曲，已自动选择")
                                                }
                                            },
                                            color = Muted,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    val levelIndex = pullLevels[row.index] ?: row.levelIndex
                                    val chart = row.match.song?.chart(row.item.chartType, levelIndex)
                                    ChartSpecRow(
                                        type = row.item.chartType,
                                        levelIndex = levelIndex,
                                        ds = chart?.ds,
                                        fitDs = chart?.fitDs,
                                        compact = true,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable(enabled = row.match.song != null) {
                                                onEditPullLevel(row.index)
                                            },
                                    )
                                }
                                RowDivider()
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    MaiPrimaryButton(
                        text = if (pullReplace) {
                            "导入「机台收藏」（${pullSelected.size} 首）"
                        } else {
                            "追加到收藏夹（${pullSelected.size} 首）"
                        },
                        icon = Icons.Rounded.Download,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = pullSelected.isNotEmpty(),
                        onClick = onImportPull,
                    )
                    Spacer(Modifier.height(8.dp))
                    MaiGhostButton(
                        text = "去歌单看看",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onGoSlots,
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onClose)
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("稍后再说", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    MaiCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(22.dp)) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(CircleShape)
                                    .background(Teal.copy(alpha = 0.13f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Teal,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Text("同步成功", color = InkText, fontSize = 18.sp, fontWeight = FontWeight.Black)
                            Text(
                                "已写回 ${if (session.verifiedCount > 0) session.verifiedCount else session.targets.size} 首，并回查校验一致。",
                                color = Muted,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        BeforeAfter("同步前", session.remoteBefore.size, InkText, Modifier.weight(1f))
                        BeforeAfter("同步后", session.remoteAfter.size, Teal, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(12.dp))
                    MaiPrimaryButton(
                        text = "完成",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onClose,
                    )
                }
            }
        }

        "unmatched" -> {
            Column(modifier = Modifier.fillMaxSize()) {
                ResultBanner(
                    title = "有曲目无法匹配",
                    message = "以下曲目在公众号可选列表里没找到，本次没有写入。请先调整收藏夹后重试。",
                )
                Spacer(Modifier.height(10.dp))
                MaiCard(modifier = Modifier.weight(1f)) {
                    LazyColumn {
                        items(session.unmatched) { target ->
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(target.title, color = InkText, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                Text(target.artist, color = Muted, fontSize = 9.5.sp)
                            }
                            RowDivider()
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                MaiPrimaryButton(
                    text = "去调整收藏夹",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onGoSlots,
                )
                Spacer(Modifier.height(8.dp))
                MaiGhostButton(
                    text = "关闭",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onClose,
                )
            }
        }

        else -> {
            ResultError(
                message = if (session.status == "cancelled") {
                    "同步已取消"
                } else {
                    session.error ?: "同步失败（${session.message}）"
                },
                mode = mode,
                onRetry = if (mode == "pull") onRetryPull else onRetry,
                onClose = onClose,
            )
        }
    }
}

@Composable
private fun ResultError(
    message: String,
    mode: String,
    onRetry: () -> Unit,
    onClose: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFFFFEEEE))
                .border(1.2.dp, Danger.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
                .padding(14.dp),
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = Danger,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("出错了", color = Danger, fontSize = 14.sp, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.height(6.dp))
                Text(message, color = Color(0xFF8A2020), fontSize = 10.5.sp, lineHeight = 16.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        MaiPrimaryButton(
            text = "重试",
            icon = Icons.Rounded.Refresh,
            modifier = Modifier.fillMaxWidth(),
            onClick = onRetry,
        )
        Spacer(Modifier.height(8.dp))
        MaiGhostButton(
            text = "关闭",
            modifier = Modifier.fillMaxWidth(),
            onClick = onClose,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (mode == "push") {
                "同步失败不会写入公众号；若微信断网，VPN 已自动停止。"
            } else {
                "抓取失败请确认已打开「我的记录」。"
            },
            color = Muted,
            fontSize = 9.5.sp,
            lineHeight = 14.sp,
            modifier = Modifier.fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun ResultBanner(title: String, message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AmberBg)
            .padding(14.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = AmberText,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(title, color = AmberText, fontSize = 14.sp, fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.height(5.dp))
            Text(message, color = AmberText.copy(alpha = 0.85f), fontSize = 10.5.sp, lineHeight = 16.sp)
        }
    }
}

@Composable
private fun BeforeAfter(label: String, value: Int, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Surface2)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, color = Muted, fontSize = 9.5.sp, fontWeight = FontWeight.Medium)
        Text("$value", color = color, fontSize = 20.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun SyncCheckRow(
    ok: Boolean,
    label: String,
    desc: String,
    action: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(27.dp)
                .clip(CircleShape)
                .background(if (ok) Teal.copy(alpha = 0.13f) else Surface2),
            contentAlignment = Alignment.Center,
        ) {
            if (ok) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = Teal, modifier = Modifier.size(14.dp))
            } else {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Muted.copy(alpha = 0.5f)),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, color = InkText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(desc, color = Muted, fontSize = 9.5.sp, fontWeight = FontWeight.Medium)
        }
        if (action != null && onAction != null) {
            com.maimai.favpoc.ui.components.MaiChip(text = action, onClick = onAction)
        }
    }
}

@Composable
private fun RowDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 46.dp, end = 12.dp)
            .height(1.dp)
            .background(Line.copy(alpha = 0.1f)),
    )
}
