package com.maimai.favpoc.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maimai.favpoc.data.ChartOption
import com.maimai.favpoc.data.ChartType
import com.maimai.favpoc.data.ScoreRow
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.data.chartOptions
import com.maimai.favpoc.data.scoreKey
import com.maimai.favpoc.ui.components.ChartSpecRow
import com.maimai.favpoc.ui.components.EmptyState
import com.maimai.favpoc.ui.components.Jacket
import com.maimai.favpoc.ui.components.MaiCard
import com.maimai.favpoc.ui.components.MaiChip
import com.maimai.favpoc.ui.components.MaiIconButton
import com.maimai.favpoc.ui.components.MaiPrimaryButton
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Line
import com.maimai.favpoc.ui.theme.Muted
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.SubText
import com.maimai.favpoc.ui.theme.Surface2
import com.maimai.favpoc.ui.theme.Teal
import java.util.Locale

private enum class RandomLevelFilter(val label: String) {
    ALL("全部难度"),
    LV_11_12P("11~12+"),
    LV_13("13"),
    LV_13P("13+"),
    LV_14("14"),
    LV_14P("14+"),
}

private enum class RandomTypeFilter(val label: String) {
    ALL("全部类型"),
    SD("标准"),
    DX("DX"),
}

private enum class RandomPlayFilter(val label: String) {
    ALL("不限成绩"),
    NOT_SSSP("未 SSS+"),
    UNPLAYED("未游玩"),
}

private data class RandomChartCandidate(
    val song: Song,
    val option: ChartOption,
    val score: ScoreRow?,
)

@Composable
fun RandomSongTool(
    songs: List<Song>,
    scores: List<ScoreRow>,
    onOpenSong: (Song, ChartType, Int) -> Unit,
    onBack: () -> Unit,
) {
    var levelFilterName by rememberSaveable { mutableStateOf(RandomLevelFilter.LV_13P.name) }
    var typeFilterName by rememberSaveable { mutableStateOf(RandomTypeFilter.ALL.name) }
    var playFilterName by rememberSaveable { mutableStateOf(RandomPlayFilter.ALL.name) }

    val levelFilter = RandomLevelFilter.valueOf(levelFilterName)
    val typeFilter = RandomTypeFilter.valueOf(typeFilterName)
    val playFilter = RandomPlayFilter.valueOf(playFilterName)

    val scoreMap = remember(scores) { scores.associateBy { it.key } }

    val candidates = remember(songs, scoreMap, levelFilter, typeFilter, playFilter) {
        buildList {
            for (song in songs) {
                for (opt in chartOptions(song)) {
                    if (opt.ds <= 0.0) continue
                    val typeOk = when (typeFilter) {
                        RandomTypeFilter.ALL -> true
                        RandomTypeFilter.SD -> opt.type == ChartType.SD
                        RandomTypeFilter.DX -> opt.type == ChartType.DX
                    }
                    if (!typeOk) continue

                    val ds = opt.ds
                    val levelOk = when (levelFilter) {
                        RandomLevelFilter.ALL -> true
                        RandomLevelFilter.LV_11_12P -> ds in 11.0..<13.0
                        RandomLevelFilter.LV_13 -> ds in 13.0..<13.6
                        RandomLevelFilter.LV_13P -> ds in 13.6..<14.0
                        RandomLevelFilter.LV_14 -> ds in 14.0..<14.6
                        RandomLevelFilter.LV_14P -> ds >= 14.6
                    }
                    if (!levelOk) continue

                    val score = scoreMap[scoreKey(song.id, opt.type, opt.levelIndex)]
                    val playOk = when (playFilter) {
                        RandomPlayFilter.ALL -> true
                        RandomPlayFilter.NOT_SSSP -> score == null || score.achievements < 100.5
                        RandomPlayFilter.UNPLAYED -> score == null
                    }
                    if (!playOk) continue

                    add(RandomChartCandidate(song, opt, score))
                }
            }
        }
    }

    var current by remember { mutableStateOf<RandomChartCandidate?>(null) }
    val history = remember { mutableStateListOf<RandomChartCandidate>() }

    fun rollNext() {
        if (candidates.isEmpty()) {
            current = null
            return
        }
        val pool = if (candidates.size > 1 && current != null) {
            candidates.filterNot {
                it.song.id == current?.song?.id &&
                    it.option.type == current?.option?.type &&
                    it.option.levelIndex == current?.option?.levelIndex
            }.ifEmpty { candidates }
        } else {
            candidates
        }
        val picked = pool.random()
        current?.let { prev ->
            history.removeAll {
                it.song.id == prev.song.id &&
                    it.option.type == prev.option.type &&
                    it.option.levelIndex == prev.option.levelIndex
            }
            history.add(0, prev)
            while (history.size > 5) {
                history.removeAt(history.lastIndex)
            }
        }
        current = picked
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Surface2),
    ) {
        // Top bar ---------------------------------------------------------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MaiIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "返回",
                onClick = onBack,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "随机抽曲",
                    color = InkText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    "当前条件下共 ${candidates.size} 张候选谱面",
                    color = Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Filters card ------------------------------------------------
            MaiCard(contentPadding = PaddingValues(14.dp)) {
                Text(
                    "筛选范围",
                    color = SubText,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    RandomLevelFilter.entries.forEach { item ->
                        MaiChip(
                            text = item.label,
                            active = levelFilter == item,
                            onClick = { levelFilterName = item.name },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    RandomTypeFilter.entries.forEach { item ->
                        MaiChip(
                            text = item.label,
                            active = typeFilter == item,
                            onClick = { typeFilterName = item.name },
                        )
                    }
                    RandomPlayFilter.entries.forEach { item ->
                        MaiChip(
                            text = item.label,
                            active = playFilter == item,
                            onClick = { playFilterName = item.name },
                        )
                    }
                }
            }

            MaiPrimaryButton(
                text = if (current == null) "随机抽一首" else "再抽一首",
                icon = Icons.Rounded.Casino,
                enabled = candidates.isNotEmpty(),
                onClick = ::rollNext,
            )

            // Drawn song card ---------------------------------------------
            val picked = current
            if (candidates.isEmpty()) {
                EmptyState(
                    title = "没有符合条件的谱面",
                    desc = "放宽一下难度或成绩筛选条件再试试",
                )
            } else if (picked != null) {
                MaiCard(
                    onClick = {
                        onOpenSong(picked.song, picked.option.type, picked.option.levelIndex)
                    },
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Jacket(
                            song = picked.song,
                            modifier = Modifier.size(68.dp),
                            corner = 14.dp,
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                picked.song.title,
                                color = InkText,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                picked.song.artist,
                                color = Muted,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(7.dp))
                            ChartSpecRow(
                                type = picked.option.type,
                                levelIndex = picked.option.levelIndex,
                                ds = picked.option.ds,
                                fitDs = picked.option.fitDs,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = "查看曲目",
                            tint = Muted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Surface2)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        val sc = picked.score
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (sc != null) {
                                    "当前成绩 ${String.format(Locale.US, "%.4f%%", sc.achievements)}"
                                } else {
                                    "当前暂无游玩记录"
                                },
                                color = if (sc != null) Teal else SubText,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "点击查看详情",
                                color = Pink,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }
                }
            } else {
                EmptyState(
                    title = "今天打哪首？",
                    desc = "选好筛选范围后，点上方按钮随机抽一张谱面",
                )
            }

            // Recent rolls ------------------------------------------------
            if (history.isNotEmpty()) {
                MaiCard(contentPadding = PaddingValues(14.dp)) {
                    Text(
                        "最近抽选",
                        color = SubText,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Spacer(Modifier.height(8.dp))
                    history.forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onOpenSong(item.song, item.option.type, item.option.levelIndex)
                                }
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Jacket(
                                song = item.song,
                                modifier = Modifier.size(36.dp),
                                corner = 8.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    item.song.title,
                                    color = InkText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                ChartSpecRow(
                                    type = item.option.type,
                                    levelIndex = item.option.levelIndex,
                                    ds = item.option.ds,
                                    compact = true,
                                )
                            }
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = Muted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        if (idx != history.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(0.6.dp)
                                    .background(Line.copy(alpha = 0.05f)),
                            )
                        }
                    }
                }
            }
        }
    }
}
