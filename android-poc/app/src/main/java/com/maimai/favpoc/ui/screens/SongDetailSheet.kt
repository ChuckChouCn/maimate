package com.maimai.favpoc.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maimai.favpoc.data.ChartType
import com.maimai.favpoc.data.MaiRepository
import com.maimai.favpoc.data.PlaylistRow
import com.maimai.favpoc.data.ScoreRow
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.data.displayRating
import com.maimai.favpoc.data.chartTypeLabel
import com.maimai.favpoc.data.difficultyName
import com.maimai.favpoc.data.scoreKey
import com.maimai.favpoc.ui.components.Jacket
import com.maimai.favpoc.ui.components.MaiCard
import com.maimai.favpoc.ui.components.MaiGhostButton
import com.maimai.favpoc.ui.components.MaiIconButton
import com.maimai.favpoc.ui.components.MaiPrimaryButton
import com.maimai.favpoc.ui.components.MaiPromptDialog
import com.maimai.favpoc.ui.components.MaiSheet
import com.maimai.favpoc.ui.components.NavActionText
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Line
import com.maimai.favpoc.ui.theme.Muted
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.SubText
import com.maimai.favpoc.ui.theme.Surface2
import com.maimai.favpoc.ui.theme.Teal
import com.maimai.favpoc.ui.theme.toComposeColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

data class SongDetailRequest(
    val song: Song,
    val playlistItemId: String? = null,
    val playlistName: String? = null,
    val slotId: String? = null,
    val initialChart: SelectedChart? = null,
    val initialTarget: Double? = null,
    val chartType: ChartType? = null,
)

private enum class DetailPage { MAIN, PLAYLIST }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongDetailSheet(
    repo: MaiRepository,
    request: SongDetailRequest,
    playlists: List<PlaylistRow>,
    scores: List<ScoreRow>,
    onOpenPreview: (Song, ChartType, Int) -> Unit = { _, _, _ -> },
    onDismiss: () -> Unit,
) {
    val song = request.song
    val settings by repo.settings.collectAsStateWithLifecycle()
    val preferred = request.initialChart ?: chartPreference(settings, song.id)
    // 详情页只展示一种谱面：优先跟随进入详情时的筛选/谱面上下文，
    // 其次沿用这首歌上次手动选择的类型，最后默认 DX（没有 DX 谱时用标准谱）。
    val typeFilter = request.initialChart?.type
        ?.takeIf { song.chartsOf(it).isNotEmpty() }
        ?: request.chartType?.takeIf { song.chartsOf(it).isNotEmpty() }
        ?: preferred?.type?.takeIf { song.chartsOf(it).isNotEmpty() }
        ?: if (song.chartsOf(ChartType.DX).isNotEmpty()) ChartType.DX else ChartType.SD
    val selection = rememberChartSelection(
        song = song,
        initial = preferred,
        initialTarget = request.initialTarget ?: targetPreference(settings, song.id),
        typeFilter = typeFilter,
    )
    val scoreMap = remember(scores) { scores.associateBy { it.key } }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    var page by remember { mutableStateOf(DetailPage.MAIN) }
    var newPlaylistOpen by remember { mutableStateOf(false) }
    var savedChart by remember(song.id) { mutableStateOf(selection.selected) }
    var savedTarget by remember(song.id) { mutableStateOf(selection.target) }
    var justSaved by remember(song.id) { mutableStateOf(false) }

    val selected = selection.selected
    val currentScore = selected?.let { scoreMap[scoreKey(song.id, it.type, it.levelIndex)] }
    val isEditingExisting = request.playlistItemId != null || request.slotId != null

    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    suspend fun persistSelection(chart: SelectedChart, target: Double) {
        repo.setChartPreference(song.id, chart.type, chart.levelIndex, target)
        val itemId = request.playlistItemId
        val slotId = request.slotId
        if (itemId != null) {
            val result = repo.updatePlaylistItem(itemId, chart.type, chart.levelIndex, target)
            if (result.ok) {
                savedChart = chart
                savedTarget = target
                justSaved = true
            } else {
                savedChart?.let { selection.select(it) }
                toast(result.error ?: "保存失败")
            }
        } else if (slotId != null) {
            repo.updateSlot(slotId, chart.type, chart.levelIndex, target)
            savedChart = chart
            savedTarget = target
            justSaved = true
        } else {
            savedChart = chart
            savedTarget = target
            justSaved = true
        }
    }

    LaunchedEffect(selection.target) {
        if (kotlin.math.abs(selection.target - savedTarget) < 0.0001) return@LaunchedEffect
        delay(200)
        val chart = selection.selected ?: return@LaunchedEffect
        persistSelection(chart, selection.target)
    }

    fun closeWithFlush() {
        val chart = selection.selected
        if (chart != null && (chart != savedChart || kotlin.math.abs(selection.target - savedTarget) >= 0.0001)) {
            scope.launch { persistSelection(chart, selection.target) }
        }
        onDismiss()
    }

    BackHandler {
        if (page == DetailPage.PLAYLIST) page = DetailPage.MAIN else closeWithFlush()
    }

    fun addPlaylist(playlist: PlaylistRow) {
        val chart = selection.selected ?: return
        scope.launch {
            repo.setChartPreference(song.id, chart.type, chart.levelIndex, selection.target)
            val result = repo.addPlaylistItem(
                playlistId = playlist.id,
                songId = song.id,
                chartType = chart.type,
                levelIndex = chart.levelIndex,
                targetAchievement = selection.target,
            )
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            toast(if (result.ok) "已加入「${playlist.name}」" else result.error ?: "加入失败")
            if (result.ok) page = DetailPage.MAIN
        }
    }

    MaiSheet(onDismiss = ::closeWithFlush, fullHeight = true) {
        if (page == DetailPage.MAIN) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "曲目详情",
                    color = SubText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.weight(1f),
                )
                if (isEditingExisting) {
                    Text(
                        text = if (justSaved) "已自动保存" else (request.playlistName?.let { "编辑「$it」" } ?: "编辑收藏"),
                        color = if (justSaved) Teal else Muted,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                }
                MaiIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "关闭",
                    modifier = Modifier.size(34.dp),
                    onClick = ::closeWithFlush,
                )
            }
            LazyColumn(modifier = Modifier.weight(1f)) {
                item {
                    Row(verticalAlignment = Alignment.Top) {
                        Jacket(
                            song = song,
                            modifier = Modifier.size(84.dp),
                            corner = 16.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                song.title,
                                color = InkText,
                                fontSize = 17.5.sp,
                                fontWeight = FontWeight.Black,
                                lineHeight = 22.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.combinedClickable(
                                    onClick = {},
                                    onLongClick = {
                                        clipboard.setText(AnnotatedString(song.title))
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        toast("已复制歌名")
                                    },
                                ),
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                song.artist,
                                color = SubText,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "${song.genre.ifBlank { "未分类" }} · BPM ${if (song.bpm > 0) song.bpm else "—"}",
                                color = Muted,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            if (song.aliases.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "别名：" + song.aliases.joinToString(" / "),
                                    color = Muted,
                                    fontSize = 10.sp,
                                    lineHeight = 14.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "选择谱面",
                            color = SubText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.weight(1f),
                        )
                        if (currentScore != null) {
                            Icon(
                                Icons.Rounded.Star,
                                contentDescription = null,
                                tint = Teal,
                                modifier = Modifier.size(12.dp),
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                "${currentScore.displayRating()} rating",
                                color = Teal,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        if (selected != null) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Pink.copy(alpha = 0.12f))
                                    .clickable {
                                        onOpenPreview(song, selected.type, selected.levelIndex)
                                    }
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Rounded.PlayArrow,
                                    contentDescription = "预览谱面",
                                    tint = Pink,
                                    modifier = Modifier.size(13.dp),
                                )
                                Spacer(Modifier.width(2.dp))
                                Text(
                                    "预览谱面",
                                    color = Pink,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    ChartSelector(
                        song = song,
                        scores = scores,
                        selection = selection,
                        onOptionClick = { option ->
                            val chart = SelectedChart(option.type, option.levelIndex)
                            scope.launch { persistSelection(chart, selection.target) }
                        },
                    )
                    Spacer(Modifier.height(12.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Surface2)
                            .padding(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "目标成绩",
                                color = SubText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                if (isEditingExisting) "选择后自动保存" else "用于计算推分收益",
                                color = Muted,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        TargetPicker(target = selection.target, onChange = { selection.target = it })
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isEditingExisting) {
                    MaiGhostButton(
                        text = "加入其他歌单",
                        icon = Icons.Rounded.Add,
                        modifier = Modifier.weight(1f),
                        enabled = selected != null,
                        onClick = { page = DetailPage.PLAYLIST },
                    )
                    MaiPrimaryButton(
                        text = "完成",
                        modifier = Modifier.weight(1f),
                        onClick = ::closeWithFlush,
                    )
                } else {
                    MaiPrimaryButton(
                        text = "加入歌单",
                        icon = Icons.Rounded.Add,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = selected != null,
                        onClick = { page = DetailPage.PLAYLIST },
                    )
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(Surface2)
                        .clickable { page = DetailPage.MAIN },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = SubText,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("选择歌单", color = InkText, fontSize = 18.sp, fontWeight = FontWeight.Black)
                    Text(
                        selected?.let {
                            "${chartTypeLabel(it.type)} ${difficultyName(it.levelIndex)} · 目标 ${formatTarget(selection.target)}%"
                        } ?: "",
                        color = Muted,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                MaiIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "关闭",
                    modifier = Modifier.size(34.dp),
                    onClick = ::closeWithFlush,
                )
            }
            Spacer(Modifier.height(12.dp))
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (playlists.isEmpty()) {
                    item {
                        Text(
                            "还没有歌单，先新建一个吧",
                            color = Muted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    }
                }
                items(playlists, key = { it.id }) { playlist ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Surface2)
                            .clickable { addPlaylist(playlist) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(playlist.color.toComposeColor()),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            playlist.name,
                            color = InkText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = null,
                            tint = SubText,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
                item {
                    MaiGhostButton(
                        text = "新建歌单",
                        icon = Icons.Rounded.Add,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { newPlaylistOpen = true },
                    )
                }
            }
        }
    }

    MaiPromptDialog(
        open = newPlaylistOpen,
        title = "新建歌单",
        placeholder = "例如：13 级推分 / 最爱 / 活动曲",
        confirmText = "创建并加入",
        onDismiss = { newPlaylistOpen = false },
        onConfirm = { name ->
            newPlaylistOpen = false
            scope.launch {
                val colors = listOf("#FF4D93", "#9B6BFF", "#0D9488", "#FFC53D", "#38BDF8")
                val id = repo.createPlaylist(name, colors[playlists.size % colors.size])
                val chart = selection.selected
                if (chart != null) {
                    repo.setChartPreference(song.id, chart.type, chart.levelIndex, selection.target)
                    val result = repo.addPlaylistItem(
                        playlistId = id,
                        songId = song.id,
                        chartType = chart.type,
                        levelIndex = chart.levelIndex,
                        targetAchievement = selection.target,
                    )
                    toast(if (result.ok) "已创建并加入「$name」" else result.error ?: "加入失败")
                    if (result.ok) page = DetailPage.MAIN
                }
            }
        },
    )
}
