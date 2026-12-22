package com.maimai.favpoc.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.maimai.favpoc.data.MaiRepository
import com.maimai.favpoc.data.PlaylistItemRow
import com.maimai.favpoc.data.PlaylistRow
import com.maimai.favpoc.data.ProberRow
import com.maimai.favpoc.data.ScoreRow
import com.maimai.favpoc.data.SlotRow
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.data.buildPlaylistRatingBaseline
import com.maimai.favpoc.data.computeEffectiveFloors
import com.maimai.favpoc.data.computePushMetrics
import com.maimai.favpoc.data.scoreKey
import com.maimai.favpoc.ui.components.ChartSpecRow
import com.maimai.favpoc.ui.components.EmptyState
import com.maimai.favpoc.ui.components.Jacket
import com.maimai.favpoc.ui.components.LocalSnackbarHostState
import com.maimai.favpoc.ui.components.MaiCard
import com.maimai.favpoc.ui.components.MaiChip
import com.maimai.favpoc.ui.components.MaiConfirmDialog
import com.maimai.favpoc.ui.components.MaiIconButton
import com.maimai.favpoc.ui.components.MaiPrimaryButton
import com.maimai.favpoc.ui.components.MaiPromptDialog
import com.maimai.favpoc.ui.theme.Danger
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Line
import com.maimai.favpoc.ui.theme.Muted
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.SubText
import com.maimai.favpoc.ui.theme.SurfaceWhite
import com.maimai.favpoc.ui.theme.Teal
import com.maimai.favpoc.ui.theme.toComposeColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private enum class PlaylistSort { MANUAL, DS, GAIN }

@Composable
fun PlaylistsScreen(
    repo: MaiRepository,
    songs: List<Song>,
    slots: List<SlotRow>,
    scores: List<ScoreRow>,
    prober: ProberRow?,
    playlists: List<PlaylistRow>,
    playlistItems: List<PlaylistItemRow>,
    favoritePlaylistId: String?,
    focusPlaylistId: String?,
    navRequest: Int,
    onOpenSong: (Song, PlaylistItemRow, String) -> Unit,
) {
    var activeId by rememberSaveable { mutableStateOf<String?>(null) }
    var handledNavRequest by rememberSaveable { mutableStateOf(0) }
    val active = playlists.firstOrNull { it.id == activeId }

    LaunchedEffect(navRequest) {
        if (navRequest > handledNavRequest) {
            activeId = focusPlaylistId
            handledNavRequest = navRequest
        }
    }

    if (active != null) {
        PlaylistDetailScreen(
            repo = repo,
            playlist = active,
            songs = songs,
            slots = slots,
            scores = scores,
            prober = prober,
            allItems = playlistItems,
            isFavorite = favoritePlaylistId == active.id,
            onBack = { activeId = null },
            onDeleted = { activeId = null },
            onOpenSong = onOpenSong,
        )
    } else {
        PlaylistOverview(
            repo = repo,
            songs = songs,
            scores = scores,
            prober = prober,
            playlists = playlists,
            playlistItems = playlistItems,
            favoritePlaylistId = favoritePlaylistId,
            onOpen = { activeId = it },
        )
    }
}

@Composable
private fun PlaylistOverview(
    repo: MaiRepository,
    songs: List<Song>,
    scores: List<ScoreRow>,
    prober: ProberRow?,
    playlists: List<PlaylistRow>,
    playlistItems: List<PlaylistItemRow>,
    favoritePlaylistId: String?,
    onOpen: (String) -> Unit,
) {
    val snackbar = LocalSnackbarHostState.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var newOpen by rememberSaveable { mutableStateOf(false) }
    var menuPlaylistId by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<PlaylistRow?>(null) }
    var deleteTarget by remember { mutableStateOf<PlaylistRow?>(null) }
    val songMap = remember(songs) { songs.associateBy { it.id } }
    val ratingBaseline = remember(scores, songMap, prober) {
        if (prober == null) null else buildPlaylistRatingBaseline(songMap, scores, prober)
    }
    val itemsByPlaylist = remember(playlistItems) {
        playlistItems
            .groupBy { it.playlistId }
            .mapValues { (_, list) -> list.sortedBy { it.sortOrder } }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "我的歌单",
                    color = InkText,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.3).sp,
                )
                Text(
                    "${playlists.size} 个歌单 · 共 ${playlistItems.size} 首收藏曲目",
                    color = Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Pink)
                    .clickable { newOpen = true }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("新建", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        Spacer(Modifier.height(14.dp))

        if (playlists.isEmpty()) {
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                EmptyState(
                    title = "还没有歌单",
                    desc = "把想打的歌按主题分组，比如「13+ 推分」「活动曲」「最喜欢」。",
                    icon = Icons.Rounded.QueueMusic,
                    action = {
                        MaiPrimaryButton(
                            text = "新建歌单",
                            icon = Icons.Rounded.Add,
                            onClick = { newOpen = true },
                        )
                    },
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(11.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                items(playlists, key = { it.id }) { playlist ->
                    val accent = playlist.color.toComposeColor(Pink)
                    val plItems = itemsByPlaylist[playlist.id].orEmpty()
                    val isFav = playlist.id == favoritePlaylistId
                    val gain = remember(plItems, ratingBaseline) {
                        ratingBaseline?.estimate(plItems)?.totalGain ?: 0
                    }

                    Box(modifier = Modifier.fillMaxWidth()) {
                        MaiCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = if (isFav) Pink.copy(alpha = 0.35f) else Line.copy(alpha = 0.06f),
                            onClick = { onOpen(playlist.id) },
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                menuPlaylistId = playlist.id
                            },
                            contentPadding = PaddingValues(11.dp),
                        ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (plItems.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(84.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(accent.copy(alpha = 0.1f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.QueueMusic,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    for (rowIdx in 0..1) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            for (colIdx in 0..1) {
                                                val item = plItems.getOrNull(rowIdx * 2 + colIdx)
                                                if (item != null) {
                                                    Jacket(
                                                        song = songMap[item.songId],
                                                        songId = item.songId,
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(40.dp),
                                                        corner = 8.dp,
                                                    )
                                                } else {
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(40.dp)
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(accent.copy(alpha = 0.08f)),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if (isFav) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .clip(CircleShape)
                                        .background(Pink)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        "收藏夹",
                                        color = Color.White,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Black,
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(9.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(accent),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                playlist.name,
                                color = InkText,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${plItems.size} 首",
                                color = Muted,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            if (prober != null && gain > 0) {
                                Text(
                                    " · +$gain",
                                    color = Teal,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = Muted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                        DropdownMenu(
                            expanded = menuPlaylistId == playlist.id,
                            onDismissRequest = { menuPlaylistId = null },
                            modifier = Modifier.background(SurfaceWhite),
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (isFav) "当前已是收藏夹" else "设置为收藏夹",
                                        color = if (isFav) Muted else Pink,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Album,
                                        contentDescription = null,
                                        tint = if (isFav) Muted else Pink,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                enabled = !isFav,
                                onClick = {
                                    menuPlaylistId = null
                                    if (plItems.isEmpty()) {
                                        scope.launch {
                                            snackbar.showSnackbar("「${playlist.name}」还是空的，先添加曲目吧")
                                        }
                                    } else {
                                        scope.launch {
                                            val count = repo.replaceSlotsFromPlaylist(playlist.id)
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            snackbar.showSnackbar("已将「${playlist.name}」设置为收藏夹（$count 首）")
                                        }
                                    }
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "重命名歌单",
                                        color = InkText,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = null,
                                        tint = SubText,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                onClick = {
                                    menuPlaylistId = null
                                    renameTarget = playlist
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "删除歌单",
                                        color = Danger,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = null,
                                        tint = Danger,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                onClick = {
                                    menuPlaylistId = null
                                    deleteTarget = playlist
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    MaiPromptDialog(
        open = newOpen,
        title = "新建歌单",
        placeholder = "歌单名称",
        confirmText = "创建",
        onDismiss = { newOpen = false },
        onConfirm = { name ->
            newOpen = false
            scope.launch {
                val colors = listOf("#FF4D93", "#9B6BFF", "#0D9488", "#FFC53D", "#38BDF8")
                val id = repo.createPlaylist(name, colors[playlists.size % colors.size])
                snackbar.showSnackbar("已创建「$name」")
                onOpen(id)
            }
        },
    )

    val renaming = renameTarget
    MaiPromptDialog(
        open = renaming != null,
        title = "重命名歌单",
        placeholder = "歌单名称",
        initial = renaming?.name.orEmpty(),
        confirmText = "保存",
        onDismiss = { renameTarget = null },
        onConfirm = { name ->
            val target = renameTarget ?: return@MaiPromptDialog
            renameTarget = null
            scope.launch {
                repo.renamePlaylist(target.id, name)
                snackbar.showSnackbar("已重命名")
            }
        },
    )

    val deleting = deleteTarget
    MaiConfirmDialog(
        open = deleting != null,
        title = "删除歌单？",
        message = "「${deleting?.name.orEmpty()}」里的曲目会一并删除，收藏夹不受影响。",
        confirmText = "删除",
        danger = true,
        onDismiss = { deleteTarget = null },
        onConfirm = {
            val target = deleteTarget ?: return@MaiConfirmDialog
            deleteTarget = null
            scope.launch {
                repo.deletePlaylist(target.id)
                snackbar.showSnackbar("已删除歌单")
            }
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistDetailScreen(
    repo: MaiRepository,
    playlist: PlaylistRow,
    songs: List<Song>,
    slots: List<SlotRow>,
    scores: List<ScoreRow>,
    prober: ProberRow?,
    allItems: List<PlaylistItemRow>,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onDeleted: () -> Unit,
    onOpenSong: (Song, PlaylistItemRow, String) -> Unit,
) {
    val songMap = remember(songs) { songs.associateBy { it.id } }
    val scoreMap = remember(scores) { scores.associateBy { it.key } }
    val floors = remember(scores, songMap, prober) {
        computeEffectiveFloors(scores, songMap, prober)
    }
    val ratingBaseline = remember(scores, songMap, prober) {
        if (prober == null) null else buildPlaylistRatingBaseline(songMap, scores, prober)
    }
    val snackbar = LocalSnackbarHostState.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    var renameOpen by rememberSaveable { mutableStateOf(false) }
    var deleteOpen by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var sortMode by rememberSaveable(playlist.id) { mutableStateOf(PlaylistSort.MANUAL) }
    var sortDesc by rememberSaveable(playlist.id) { mutableStateOf(true) }

    val items = remember(allItems, playlist.id) {
        allItems.filter { it.playlistId == playlist.id }.sortedBy { it.sortOrder }
    }
    val metricsMap = remember(items, songMap, scoreMap, prober, floors) {
        items.associate { item ->
            item.id to computePushMetrics(
                song = songMap[item.songId],
                chartType = item.chartType,
                levelIndex = item.levelIndex,
                targetAchievement = item.targetAchievement,
                score = scoreMap[scoreKey(item.songId, item.chartType, item.levelIndex)],
                prober = prober,
                floors = floors,
            )
        }
    }
    val sortedItems = remember(items, metricsMap, sortMode, sortDesc) {
        when (sortMode) {
            PlaylistSort.MANUAL -> items
            PlaylistSort.DS -> {
                val base = compareBy<PlaylistItemRow> { metricsMap[it.id]?.ds ?: 0.0 }
                items.sortedWith(
                    if (sortDesc) base.reversed().thenBy { it.sortOrder }
                    else base.thenBy { it.sortOrder },
                )
            }
            PlaylistSort.GAIN -> {
                val base = compareBy<PlaylistItemRow> { metricsMap[it.id]?.gainVsFloor ?: 0 }
                    .thenBy { metricsMap[it.id]?.ds ?: 0.0 }
                items.sortedWith(
                    if (sortDesc) base.reversed().thenBy { it.sortOrder }
                    else base.thenBy { it.sortOrder },
                )
            }
        }
    }
    val totalGain = remember(items, ratingBaseline) {
        ratingBaseline?.estimate(items)?.totalGain ?: 0
    }

    var dragList by remember { mutableStateOf<List<PlaylistItemRow>?>(null) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var draggingOffsetY by remember { mutableFloatStateOf(0f) }
    val listState = rememberLazyListState()
    val renderItems = dragList ?: sortedItems
    val renderItemsState = rememberUpdatedState(renderItems)
    val sortModeState = rememberUpdatedState(sortMode)

    LaunchedEffect(draggingId) {
        val activeDragId = draggingId ?: return@LaunchedEffect
        while (draggingId == activeDragId) {
            delay(16)
            val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == activeDragId }
                ?: continue
            val viewportStart = listState.layoutInfo.viewportStartOffset
            val viewportEnd = listState.layoutInfo.viewportEndOffset
            val top = info.offset + draggingOffsetY
            val bottom = top + info.size
            val delta = when {
                top < viewportStart + 72f -> -14f
                bottom > viewportEnd - 72f -> 14f
                else -> 0f
            }
            if (delta != 0f) {
                val consumed = listState.scrollBy(delta)
                if (consumed != 0f) draggingOffsetY += consumed
            }
        }
    }

    BackHandler { onBack() }

    fun show(message: String) {
        scope.launch { snackbar.showSnackbar(message) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 8.dp),
        ) {
            // Top App Bar ---------------------------------------------------
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MaiIconButton(
                    icon = Icons.Rounded.ArrowBack,
                    contentDescription = "返回",
                    onClick = onBack,
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            playlist.name,
                            color = InkText,
                            fontSize = 18.5.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isFavorite) {
                            Spacer(Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Pink.copy(alpha = 0.12f))
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    "收藏夹",
                                    color = Pink,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                Box {
                    MaiIconButton(
                        icon = Icons.Rounded.MoreVert,
                        contentDescription = "更多操作",
                        modifier = Modifier.size(36.dp),
                        onClick = { menuOpen = true },
                    )
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        modifier = Modifier.background(SurfaceWhite),
                    ) {
                        DropdownMenuItem(
                            text = { Text("重命名歌单", color = InkText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, tint = SubText, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                menuOpen = false
                                renameOpen = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("删除歌单", color = Danger, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
                            leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = Danger, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                menuOpen = false
                                deleteOpen = true
                            },
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Compact Summary + Sort Card -----------------------------------
            MaiCard(
                modifier = Modifier.padding(horizontal = 16.dp),
                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${items.size} / ${MaiRepository.PLAYLIST_LIMIT} 首",
                        color = InkText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (prober != null) "预计 +$totalGain rating" else "绑定查分器计算吃分",
                        color = if (prober != null) Teal else Muted,
                        fontSize = 11.5.sp,
                        fontWeight = if (prober != null) FontWeight.ExtraBold else FontWeight.Medium,
                    )
                }
                if (items.isNotEmpty()) {
                    Spacer(Modifier.height(9.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MaiChip(
                            text = "手动排序",
                            active = sortMode == PlaylistSort.MANUAL,
                            onClick = { sortMode = PlaylistSort.MANUAL },
                        )
                        MaiChip(
                            text = if (sortMode == PlaylistSort.DS) "按定数 ${if (sortDesc) "↓" else "↑"}" else "按定数",
                            active = sortMode == PlaylistSort.DS,
                            onClick = {
                                if (sortMode == PlaylistSort.DS) {
                                    sortDesc = !sortDesc
                                } else {
                                    sortMode = PlaylistSort.DS
                                    sortDesc = true
                                }
                            },
                        )
                        MaiChip(
                            text = if (sortMode == PlaylistSort.GAIN) "按预估吃分 ${if (sortDesc) "↓" else "↑"}" else "按预估吃分",
                            active = sortMode == PlaylistSort.GAIN,
                            onClick = {
                                if (sortMode == PlaylistSort.GAIN) {
                                    sortDesc = !sortDesc
                                } else {
                                    sortMode = PlaylistSort.GAIN
                                    sortDesc = true
                                }
                            },
                        )
                        if (sortMode == PlaylistSort.MANUAL && items.size > 1) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Icons.Rounded.DragIndicator,
                                contentDescription = null,
                                tint = Muted.copy(alpha = 0.7f),
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                "长按拖动",
                                color = Muted,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            if (items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(
                        title = "歌单还是空的",
                        desc = "从曲库或搜索里添加想打的歌，点击曲目可随时修改难度与目标。",
                        icon = Icons.Rounded.QueueMusic,
                        action = {
                            MaiPrimaryButton(
                                text = "添加曲目",
                                icon = Icons.Rounded.Add,
                                onClick = { pickerOpen = true },
                            )
                        },
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.8.dp)
                        .background(Line.copy(alpha = 0.08f)),
                )
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(SurfaceWhite),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 88.dp),
                ) {
                    items(renderItems, key = { it.id }) { item ->
                        val song = songMap[item.songId]
                        val chart = song?.chart(item.chartType, item.levelIndex)
                        val metrics = metricsMap[item.id] ?: computePushMetrics(
                            song = song,
                            chartType = item.chartType,
                            levelIndex = item.levelIndex,
                            targetAchievement = item.targetAchievement,
                            score = scoreMap[scoreKey(item.songId, item.chartType, item.levelIndex)],
                            prober = prober,
                            floors = floors,
                        )
                        val inSlots = slots.any { it.songId == item.songId }
                        val isDragging = draggingId == item.id

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (isDragging) Modifier else Modifier.animateItemPlacement())
                                .zIndex(if (isDragging) 1f else 0f)
                                .graphicsLayer {
                                    if (isDragging) {
                                        translationY = draggingOffsetY
                                        scaleX = 1.015f
                                        scaleY = 1.015f
                                    }
                                }
                                .background(if (isDragging) Color(0xFFFFF5F9) else SurfaceWhite)
                                .pointerInput(item.id) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            if (sortModeState.value != PlaylistSort.MANUAL) {
                                                sortMode = PlaylistSort.MANUAL
                                            }
                                            dragList = renderItemsState.value
                                            draggingId = item.id
                                            draggingOffsetY = 0f
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            draggingOffsetY += dragAmount.y
                                            val currentList = dragList ?: return@detectDragGesturesAfterLongPress
                                            val currentIndex = currentList.indexOfFirst { it.id == item.id }
                                            if (currentIndex < 0) return@detectDragGesturesAfterLongPress
                                            val visible = listState.layoutInfo.visibleItemsInfo
                                            val currentInfo = visible.firstOrNull { it.key == item.id }
                                                ?: return@detectDragGesturesAfterLongPress
                                            val draggedCenter = currentInfo.offset + draggingOffsetY + currentInfo.size / 2f

                                            val prevItem = currentList.getOrNull(currentIndex - 1)
                                            val prevInfo = prevItem?.let { p -> visible.firstOrNull { it.key == p.id } }
                                            if (prevInfo != null && draggedCenter < prevInfo.offset + prevInfo.size / 2f) {
                                                val updated = currentList.toMutableList()
                                                updated[currentIndex] = updated[currentIndex - 1]
                                                updated[currentIndex - 1] = item
                                                dragList = updated
                                                draggingOffsetY += (currentInfo.offset - prevInfo.offset)
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                return@detectDragGesturesAfterLongPress
                                            }

                                            val nextItem = currentList.getOrNull(currentIndex + 1)
                                            val nextInfo = nextItem?.let { n -> visible.firstOrNull { it.key == n.id } }
                                            if (nextInfo != null && draggedCenter > nextInfo.offset + nextInfo.size / 2f) {
                                                val updated = currentList.toMutableList()
                                                updated[currentIndex] = updated[currentIndex + 1]
                                                updated[currentIndex + 1] = item
                                                dragList = updated
                                                draggingOffsetY -= nextInfo.size
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        },
                                        onDragEnd = {
                                            val finalIds = dragList?.map { it.id }
                                            draggingId = null
                                            draggingOffsetY = 0f
                                            if (finalIds != null) {
                                                scope.launch {
                                                    repo.reorderPlaylistItems(playlist.id, finalIds)
                                                    dragList = null
                                                }
                                            } else {
                                                dragList = null
                                            }
                                        },
                                        onDragCancel = {
                                            draggingId = null
                                            draggingOffsetY = 0f
                                            dragList = null
                                        },
                                    )
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (song != null) onOpenSong(song, item, playlist.name)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Jacket(
                                    song = song,
                                    songId = item.songId,
                                    modifier = Modifier.size(50.dp),
                                    corner = 12.dp,
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        song?.title ?: "#${item.songId}",
                                        color = InkText,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    ChartSpecRow(
                                        type = item.chartType,
                                        levelIndex = item.levelIndex,
                                        ds = chart?.ds,
                                        fitDs = chart?.fitDs,
                                        compact = true,
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        buildString {
                                            append("目标 ${formatTarget(item.targetAchievement)}%")
                                            if (metrics.currentAchievement != null) {
                                                append(" · 当前 ${String.format(Locale.US, "%.2f%%", metrics.currentAchievement)}")
                                            } else if (!isFavorite && inSlots) {
                                                append(" · 已在收藏夹")
                                            }
                                        },
                                        color = Muted,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        if (prober != null) "+${metrics.gainVsFloor}" else "—",
                                        color = Teal,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Black,
                                    )
                                    Text(
                                        if (prober != null) "rating" else "未绑定",
                                        color = Muted,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .clickable {
                                            scope.launch {
                                                repo.removePlaylistItem(item.id)
                                                show("已移除")
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "移除",
                                        tint = Muted.copy(alpha = 0.75f),
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                            if (!isDragging) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 74.dp, end = 14.dp)
                                        .height(0.6.dp)
                                        .background(Line.copy(alpha = 0.07f)),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Floating Add Button ----------------------------------------------
        if (items.isNotEmpty()) {
            val canAdd = items.size < MaiRepository.PLAYLIST_LIMIT
            val alpha = if (canAdd) 1f else 0.45f
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 16.dp)
                    .shadow(elevation = 8.dp, shape = CircleShape, clip = false)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFFFF7EB6).copy(alpha = alpha),
                                Color(0xFFFF3D81).copy(alpha = alpha),
                            ),
                        ),
                    )
                    .clickable(enabled = canAdd) { pickerOpen = true }
                    .padding(horizontal = 18.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.Add,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (canAdd) "添加曲目" else "歌单已满",
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Black,
                )
            }
        }
    }

    if (pickerOpen) {
        SongPickerSheet(
            repo = repo,
            songs = songs,
            scores = scores,
            slotCount = slots.size,
            mode = PickerMode.Playlist(playlist.id, playlist.name),
            playlistCount = items.size,
            existingSongIds = items.mapTo(mutableSetOf()) { it.songId },
            onDismiss = { pickerOpen = false },
        )
    }

    MaiPromptDialog(
        open = renameOpen,
        title = "重命名歌单",
        placeholder = "歌单名称",
        initial = playlist.name,
        confirmText = "保存",
        onDismiss = { renameOpen = false },
        onConfirm = { name ->
            renameOpen = false
            scope.launch {
                repo.renamePlaylist(playlist.id, name)
                show("已重命名")
            }
        },
    )

    MaiConfirmDialog(
        open = deleteOpen,
        title = "删除歌单？",
        message = "「${playlist.name}」里的曲目会一并删除，收藏夹不受影响。",
        confirmText = "删除",
        danger = true,
        onDismiss = { deleteOpen = false },
        onConfirm = {
            deleteOpen = false
            scope.launch {
                repo.deletePlaylist(playlist.id)
                show("已删除歌单")
                onDeleted()
            }
        },
    )
}
