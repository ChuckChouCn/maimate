package com.maimai.favpoc.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.HomeRepairService
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maimai.favpoc.AppViewModel
import com.maimai.favpoc.ChartPreviewActivity
import com.maimai.favpoc.data.InitState
import com.maimai.favpoc.data.SETTING_FAVORITE_PLAYLIST
import com.maimai.favpoc.data.SETTING_IGNORED_UPDATE_VERSION
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.ui.components.AppUpdateHost
import com.maimai.favpoc.ui.components.LocalSnackbarHostState
import com.maimai.favpoc.ui.screens.B50Screen
import com.maimai.favpoc.ui.screens.HomeScreen
import com.maimai.favpoc.ui.screens.LibraryScreen
import com.maimai.favpoc.ui.screens.PlaylistsScreen
import com.maimai.favpoc.ui.screens.ProfileDrawerContent
import com.maimai.favpoc.ui.screens.ProfileSheet
import com.maimai.favpoc.ui.screens.ProfileSheetsHost
import com.maimai.favpoc.ui.screens.SelectedChart
import com.maimai.favpoc.ui.screens.SettingsScreen
import com.maimai.favpoc.ui.screens.SkillAnalysisScreen
import com.maimai.favpoc.ui.screens.SongDetailRequest
import com.maimai.favpoc.ui.screens.SongDetailSheet
import com.maimai.favpoc.ui.screens.SyncFlowSheet
import com.maimai.favpoc.ui.screens.WorkboxScreen
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Line
import com.maimai.favpoc.ui.theme.Muted
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.SubText
import com.maimai.favpoc.ui.theme.Surface2
import com.maimai.favpoc.ui.theme.SurfaceWhite
import kotlinx.coroutines.launch

enum class TabKey(val label: String, val icon: ImageVector) {
    HOME("首页", Icons.Rounded.Home),
    LIBRARY("曲库", Icons.Rounded.Search),
    PLAYLISTS("歌单", Icons.AutoMirrored.Rounded.QueueMusic),
    WORKBOX("工具箱", Icons.Rounded.HomeRepairService),
}

@Composable
fun MaiMateApp(viewModel: AppViewModel) {
    val repo = viewModel.repo
    val init by repo.initState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    CompositionLocalProvider(LocalSnackbarHostState provides snackbarHostState) {
        if (!init.ready) {
            LoadingScreen(init = init, onRetry = { repo.init() })
        } else {
            MainShell(viewModel)
        }
    }
}

@Composable
private fun LoadingScreen(init: InitState, onRetry: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceWhite)
            .statusBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BrandMark()
            Spacer(Modifier.height(18.dp))
            Text(
                "mai搭子",
                fontSize = 24.sp,
                fontWeight = FontWeight.Black,
                color = InkText,
                letterSpacing = (-0.3).sp,
            )
            Spacer(Modifier.height(2.dp))
            Text("maimate", fontSize = 11.sp, color = Muted, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(26.dp))
            if (init.error != null) {
                Text(
                    init.error,
                    color = com.maimai.favpoc.ui.theme.Danger,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 36.dp),
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    "点击重试",
                    color = Pink,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onRetry)
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                )
            } else {
                CircularProgressIndicator(
                    color = Pink,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.height(12.dp))
                Text(init.message, color = Muted, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun BrandMark() {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        repeat(3) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(3) { col ->
                    val index = row * 3 + col
                    val color = when {
                        index == 0 || index == 5 -> Pink
                        index == 2 || index == 7 -> com.maimai.favpoc.ui.theme.Violet.copy(alpha = 0.85f)
                        else -> Surface2
                    }
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(RoundedCornerShape(3.5.dp))
                            .background(color),
                    )
                }
            }
        }
    }
}

@Composable
private fun MainShell(viewModel: AppViewModel) {
    val repo = viewModel.repo
    val songs by repo.songs.collectAsStateWithLifecycle()
    val slots by repo.slots.collectAsStateWithLifecycle()
    val playlists by repo.playlists.collectAsStateWithLifecycle()
    val playlistItems by repo.playlistItems.collectAsStateWithLifecycle()
    val scores by repo.scores.collectAsStateWithLifecycle()
    val prober by repo.prober.collectAsStateWithLifecycle()
    val latestSnapshot by repo.latestSnapshot.collectAsStateWithLifecycle()
    val settings by repo.settings.collectAsStateWithLifecycle()
    val chartTags by repo.chartTags.collectAsStateWithLifecycle()
    val favoritePlaylist = playlists.firstOrNull {
        it.id == settings[SETTING_FAVORITE_PLAYLIST]
    }

    var tab by rememberSaveable { mutableStateOf(TabKey.HOME) }
    var playlistFocusId by rememberSaveable { mutableStateOf<String?>(null) }
    var playlistNavRequest by rememberSaveable { mutableStateOf(0) }
    var detailRequest by remember { mutableStateOf<SongDetailRequest?>(null) }
    var syncOpen by rememberSaveable { mutableStateOf(false) }
    var syncMode by rememberSaveable { mutableStateOf("push") }
    var activeProfileSheet by rememberSaveable { mutableStateOf<ProfileSheet?>(null) }
    var clearAllOpen by rememberSaveable { mutableStateOf(false) }
    var b50Open by rememberSaveable { mutableStateOf(false) }
    var b50Filter by rememberSaveable { mutableStateOf("all") }
    var skillAnalysisOpen by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }

    val stateHolder = rememberSaveableStateHolder()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbarHost = LocalSnackbarHostState.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        viewModel.updater.checkOnStartup(settings[SETTING_IGNORED_UPDATE_VERSION])
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }
    BackHandler(enabled = !drawerState.isOpen && tab != TabKey.HOME) {
        tab = TabKey.HOME
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            // Full-width drawer: ModalDrawerSheet caps its width at 360dp, so the
            // drawer body is hosted directly to let the profile header breathe.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(SurfaceWhite),
            ) {
                ProfileDrawerContent(
                    viewModel = viewModel,
                    prober = prober,
                    onClose = { scope.launch { drawerState.close() } },
                    onOpenSheet = { activeProfileSheet = it },
                    onOpenB50 = { filter ->
                        b50Filter = filter
                        b50Open = true
                    },
                    onOpenSkillAnalysis = { skillAnalysisOpen = true },
                    onOpenSync = {
                        syncMode = "push"
                        syncOpen = true
                    },
                    onOpenSettings = { settingsOpen = true },
                )
            }
        },
    ) {
        Scaffold(
            containerColor = Surface2,
            contentWindowInsets = WindowInsets(0),
            bottomBar = {
                BottomNav(
                    selected = tab,
                    onSelect = { tab = it },
                )
            },
            snackbarHost = {
                SnackbarHost(hostState = LocalSnackbarHostState.current) { data ->
                    Snackbar(
                        containerColor = Line,
                        contentColor = Color.White,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.padding(horizontal = 26.dp, vertical = 6.dp),
                    ) {
                        Text(
                            data.visuals.message,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .statusBarsPadding(),
            ) {
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        (fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 60 }) togetherWith
                            (fadeOut(tween(120)) + slideOutVertically(tween(160)) { -it / 80 })
                    },
                    label = "tab",
                ) { current ->
                    stateHolder.SaveableStateProvider(current.name) {
                        when (current) {
                            TabKey.HOME -> HomeScreen(
                                songs = songs,
                                slots = slots,
                                scores = scores,
                                prober = prober,
                                playlists = playlists,
                                playlistItems = playlistItems,
                                favoritePlaylist = favoritePlaylist,
                                latestSnapshot = latestSnapshot,
                                onOpenSong = { song, slot, item ->
                                    val fav = favoritePlaylist
                                    val linkedItem = item ?: if (fav != null && slot != null) {
                                        playlistItems.firstOrNull {
                                            it.playlistId == fav.id &&
                                                it.songId == slot.songId &&
                                                it.chartType == slot.chartType &&
                                                it.levelIndex == slot.levelIndex
                                        } ?: playlistItems.firstOrNull {
                                            it.playlistId == fav.id && it.songId == slot.songId
                                        }
                                    } else {
                                        null
                                    }
                                    val itemPlaylistName = linkedItem?.let { li ->
                                        playlists.firstOrNull { it.id == li.playlistId }?.name
                                    }
                                    detailRequest = when {
                                        linkedItem != null -> SongDetailRequest(
                                            song = song,
                                            playlistItemId = linkedItem.id,
                                            playlistName = itemPlaylistName ?: fav?.name,
                                            initialChart = SelectedChart(linkedItem.chartType, linkedItem.levelIndex),
                                            initialTarget = linkedItem.targetAchievement,
                                        )
                                        slot != null -> SongDetailRequest(
                                            song = song,
                                            slotId = slot.id,
                                            initialChart = SelectedChart(slot.chartType, slot.levelIndex),
                                            initialTarget = slot.targetAchievement,
                                        )
                                        else -> SongDetailRequest(song = song)
                                    }
                                },
                                onGoTab = { target ->
                                    if (target == TabKey.PLAYLISTS) {
                                        playlistFocusId = null
                                        playlistNavRequest++
                                    }
                                    tab = target
                                },
                                onOpenPlaylist = { id ->
                                    playlistFocusId = id
                                    playlistNavRequest++
                                    tab = TabKey.PLAYLISTS
                                },
                                onMountPlaylist = { playlist ->
                                    scope.launch {
                                        val count = repo.replaceSlotsFromPlaylist(playlist.id)
                                        snackbarHost.showSnackbar("已将「${playlist.name}」设为收藏夹（$count 首）")
                                    }
                                },
                                onOpenSync = {
                                    syncMode = "push"
                                    syncOpen = true
                                },
                                onPullFromRemote = {
                                    syncMode = "pull"
                                    syncOpen = true
                                },
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onOpenQrSync = { activeProfileSheet = ProfileSheet.QR_SYNC },
                                onOpenB50 = { filter ->
                                    b50Filter = filter
                                    b50Open = true
                                },
                                chartTags = chartTags,
                                onOpenSkillAnalysis = { skillAnalysisOpen = true },
                            )
                            TabKey.LIBRARY -> LibraryScreen(
                                songs = songs,
                                scores = scores,
                                prober = prober,
                                onOpenSong = { song -> detailRequest = SongDetailRequest(song = song) },
                            )
                            TabKey.PLAYLISTS -> PlaylistsScreen(
                                repo = repo,
                                songs = songs,
                                slots = slots,
                                scores = scores,
                                prober = prober,
                                playlists = playlists,
                                playlistItems = playlistItems,
                                favoritePlaylistId = favoritePlaylist?.id,
                                focusPlaylistId = playlistFocusId,
                                navRequest = playlistNavRequest,
                                onOpenSong = { song, item, playlistName ->
                                    detailRequest = SongDetailRequest(
                                        song = song,
                                        playlistItemId = item.id,
                                        playlistName = playlistName,
                                        initialChart = SelectedChart(item.chartType, item.levelIndex),
                                        initialTarget = item.targetAchievement,
                                    )
                                },
                            )
                            TabKey.WORKBOX -> WorkboxScreen(
                                repo = repo,
                                songs = songs,
                                scores = scores,
                                prober = prober,
                                playlists = playlists,
                                chartTags = chartTags,
                                onOpenSong = { song ->
                                    detailRequest = SongDetailRequest(song = song)
                                },
                                onOpenSongChart = { song, chartType, levelIndex, targetAchievement ->
                                    detailRequest = SongDetailRequest(
                                        song = song,
                                        initialChart = SelectedChart(chartType, levelIndex),
                                        initialTarget = targetAchievement,
                                    )
                                },
                                onOpenPlaylist = { id ->
                                    playlistFocusId = id
                                    playlistNavRequest++
                                    tab = TabKey.PLAYLISTS
                                },
                                onOpenB50 = {
                                    b50Filter = "all"
                                    b50Open = true
                                },
                                onOpenSkillAnalysis = { skillAnalysisOpen = true },
                                onOpenQrSync = { activeProfileSheet = ProfileSheet.QR_SYNC },
                                onOpenSync = {
                                    syncMode = "push"
                                    syncOpen = true
                                },
                                onOpenLxns = { activeProfileSheet = ProfileSheet.LXNS },
                                onOpenBackup = { activeProfileSheet = ProfileSheet.BACKUP },
                                onOpenSyncPrep = { activeProfileSheet = ProfileSheet.SYNC_PREP },
                            )
                        }
                    }
                }
            }
        }
    }

    if (settingsOpen) {
        SettingsScreen(
            viewModel = viewModel,
            songs = songs,
            latestSnapshot = latestSnapshot,
            onOpenSheet = { activeProfileSheet = it },
            onRequestClearAll = { clearAllOpen = true },
            onClose = { settingsOpen = false },
        )
    }

    ProfileSheetsHost(
        activeSheet = activeProfileSheet,
        clearAllOpen = clearAllOpen,
        viewModel = viewModel,
        songs = songs,
        slots = slots,
        playlists = playlists,
        prober = prober,
        latestSnapshot = latestSnapshot,
        onDismissSheet = { activeProfileSheet = null },
        onDismissClearAll = { clearAllOpen = false },
    )

    if (b50Open) {
        B50Screen(
            songs = songs,
            scores = scores,
            prober = prober,
            initialFilter = b50Filter,
            onOpenSong = { song, chartType, levelIndex ->
                detailRequest = SongDetailRequest(
                    song = song,
                    initialChart = SelectedChart(chartType, levelIndex),
                )
            },
            onClose = { b50Open = false },
        )
    }

    if (skillAnalysisOpen) {
        SkillAnalysisScreen(
            songs = songs,
            scores = scores,
            prober = prober,
            chartTags = chartTags,
            onRefreshTags = { repo.refreshChartTags() },
            onOpenSong = { song, chartType, levelIndex ->
                detailRequest = SongDetailRequest(
                    song = song,
                    initialChart = SelectedChart(chartType, levelIndex),
                )
            },
            onClose = { skillAnalysisOpen = false },
        )
    }

    val appContext = LocalContext.current

    detailRequest?.let { req ->
        SongDetailSheet(
            repo = repo,
            request = req,
            playlists = playlists,
            scores = scores,
            onOpenPreview = { s, t, l -> ChartPreviewActivity.launch(appContext, s, t, l) },
            onDismiss = { detailRequest = null },
        )
    }

    if (syncOpen) {
        SyncFlowSheet(
            viewModel = viewModel,
            initialMode = syncMode,
            slots = slots,
            songs = songs,
            onDismiss = { syncOpen = false },
            onGoSlots = {
                syncOpen = false
                playlistFocusId = favoritePlaylist?.id
                playlistNavRequest++
                tab = TabKey.PLAYLISTS
            },
        )
    }

    AppUpdateHost(
        updater = viewModel.updater,
        repo = repo,
    )
}

@Composable
private fun BottomNav(
    selected: TabKey,
    onSelect: (TabKey) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White)
            .drawBehind {
                drawLine(
                    color = Line.copy(alpha = 0.08f),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 0.8.dp.toPx(),
                )
            }
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TabKey.entries.forEach { item ->
                val active = item == selected
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelect(item) }
                        .padding(vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(width = 44.dp, height = 27.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    if (active) Pink else Surface2.copy(alpha = 0.6f),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                item.icon,
                                contentDescription = item.label,
                                tint = if (active) Color.White else SubText,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        item.label,
                        color = if (active) Pink else Muted,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }
    }
}
