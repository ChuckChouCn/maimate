package com.maimai.favpoc.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maimai.favpoc.data.ChartType
import com.maimai.favpoc.data.MaiRepository
import com.maimai.favpoc.data.ScoreRow
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.data.matchesCharter
import com.maimai.favpoc.data.matchesMetaQuery
import com.maimai.favpoc.ui.components.Jacket
import com.maimai.favpoc.ui.components.MaiGhostButton
import com.maimai.favpoc.ui.components.MaiIconButton
import com.maimai.favpoc.ui.components.MaiPrimaryButton
import com.maimai.favpoc.ui.components.MaiSearchBar
import com.maimai.favpoc.ui.components.MaiSheet
import com.maimai.favpoc.ui.components.SongChartSummaryRow
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Muted
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.SubText
import com.maimai.favpoc.ui.theme.Surface2
import com.maimai.favpoc.ui.theme.Teal
import kotlinx.coroutines.launch

private data class PickerEntry(val song: Song, val chartType: ChartType)

sealed interface PickerMode {
    data object Slot : PickerMode
    data class Playlist(val playlistId: String, val playlistName: String) : PickerMode
}

@Composable
fun SongPickerSheet(
    repo: MaiRepository,
    songs: List<Song>,
    scores: List<ScoreRow>,
    slotCount: Int,
    mode: PickerMode,
    playlistCount: Int = 0,
    existingSongIds: Set<Int> = emptySet(),
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedEntry by remember { mutableStateOf<PickerEntry?>(null) }
    val selectedSong = selectedEntry?.song
    val settings by repo.settings.collectAsStateWithLifecycle()
    val preferred = selectedSong?.let { chartPreference(settings, it.id) }
    val preferredTarget = selectedSong?.let { targetPreference(settings, it.id) } ?: 100.5
    val selection = rememberChartSelection(
        song = selectedSong,
        initial = preferred,
        initialTarget = preferredTarget,
        typeFilter = selectedEntry?.chartType,
    )
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    val full = when (mode) {
        PickerMode.Slot -> slotCount >= MaiRepository.SLOT_LIMIT
        is PickerMode.Playlist -> playlistCount >= MaiRepository.PLAYLIST_LIMIT
    }
    val results = remember(songs, query) {
        val q = query.trim().lowercase()
        val out = ArrayList<PickerEntry>()
        for (song in songs) {
            val metaMatch = song.matchesMetaQuery(q)
            for (type in ChartType.entries) {
                val charts = song.chartsOf(type)
                if (charts.isEmpty()) continue
                if (!metaMatch && charts.none { matchesCharter(it.charter, q) }) continue
                out.add(PickerEntry(song, type))
                if (out.size >= 80) return@remember out
            }
        }
        out
    }

    BackHandler {
        if (selectedEntry != null) selectedEntry = null else onDismiss()
    }

    fun showToast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun confirmAdd() {
        if (full) {
            showToast(
                when (mode) {
                    PickerMode.Slot -> "收藏夹已满，请先移除一首再添加"
                    is PickerMode.Playlist -> "歌单最多 30 首，请新建歌单"
                },
            )
            return
        }
        val song = selectedSong ?: return
        val chart = selection.selected ?: return
        scope.launch {
            repo.setChartPreference(song.id, chart.type, chart.levelIndex, selection.target)
            val result = when (mode) {
                PickerMode.Slot -> repo.addSlot(
                    songId = song.id,
                    chartType = chart.type,
                    levelIndex = chart.levelIndex,
                    targetAchievement = selection.target,
                )
                is PickerMode.Playlist -> repo.addPlaylistItem(
                    playlistId = mode.playlistId,
                    songId = song.id,
                    chartType = chart.type,
                    levelIndex = chart.levelIndex,
                    targetAchievement = selection.target,
                )
            }
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            if (result.ok) {
                showToast(
                    when (mode) {
                        PickerMode.Slot -> "已加入收藏夹"
                        is PickerMode.Playlist -> "已加入「${mode.playlistName}」"
                    },
                )
                onDismiss()
            } else {
                showToast(result.error ?: "加入失败")
            }
        }
    }

    MaiSheet(onDismiss = onDismiss, fullHeight = true) {
        if (selectedSong == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        when (mode) {
                            PickerMode.Slot -> "添加曲目"
                            is PickerMode.Playlist -> "添加到「${mode.playlistName}」"
                        },
                        color = InkText,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black,
                    )
                    Text(
                        when (mode) {
                            PickerMode.Slot -> "收藏夹 $slotCount/30"
                            is PickerMode.Playlist -> "歌单 $playlistCount/30"
                        },
                        color = Muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                MaiIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "关闭",
                    modifier = Modifier.size(36.dp),
                    onClick = onDismiss,
                )
            }
            Spacer(Modifier.height(10.dp))
            MaiSearchBar(
                value = query,
                onValueChange = { query = it },
                placeholder = "搜索歌名，别名，谱师",
                containerColor = Surface2,
            )
            if (full) {
                Spacer(Modifier.height(8.dp))
                Text(
                    when (mode) {
                        PickerMode.Slot -> "收藏夹已满，请先移除一首再添加"
                        is PickerMode.Playlist -> "歌单最多 30 首，请新建歌单"
                    },
                    color = com.maimai.favpoc.ui.theme.Danger,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
            Spacer(Modifier.height(8.dp))
            if (results.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 36.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("没有找到匹配的曲目", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            } else {
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(results, key = { "${it.song.id}_${it.chartType.name}" }) { entry ->
                        val song = entry.song
                        val alreadyIn = song.id in existingSongIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(15.dp))
                                .clickable { selectedEntry = entry }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Jacket(song = song, modifier = Modifier.size(50.dp), corner = 11.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        song.title,
                                        color = InkText,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (alreadyIn) {
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            "已在歌单",
                                            color = Teal,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    song.artist.ifBlank { "未知歌手" },
                                    color = Muted,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(4.dp))
                                SongChartSummaryRow(
                                    song = song,
                                    compact = true,
                                    typeFilter = entry.chartType,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            val song = selectedSong!!
            Row(verticalAlignment = Alignment.CenterVertically) {
                MaiIconButton(
                    icon = Icons.Rounded.ArrowBack,
                    contentDescription = "返回",
                    modifier = Modifier.size(36.dp),
                    onClick = { selectedEntry = null },
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        song.title,
                        color = InkText,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        song.artist.ifBlank { "未知歌手" },
                        color = Muted,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Jacket(song = song, modifier = Modifier.size(44.dp), corner = 11.dp)
            }
            Spacer(Modifier.height(12.dp))
            LazyColumn(modifier = Modifier.weight(1f)) {
                item {
                    ChartSelector(
                        song = song,
                        scores = scores,
                        selection = selection,
                        onOptionClick = { option ->
                            scope.launch { repo.setChartPreference(song.id, option.type, option.levelIndex) }
                        },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Surface2)
                    .padding(12.dp),
            ) {
                Text(
                    "目标成绩",
                    color = SubText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(6.dp))
                TargetPicker(target = selection.target, onChange = { selection.target = it })
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MaiGhostButton(
                    text = "取消",
                    modifier = Modifier.weight(1f),
                    onClick = { selectedEntry = null },
                )
                MaiPrimaryButton(
                    text = "确认添加",
                    modifier = Modifier.weight(1f),
                    enabled = selection.selected != null && !full,
                    onClick = { confirmAdd() },
                )
            }
        }
    }
}
