package com.maimai.favpoc.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maimai.favpoc.data.AnalysisScope
import com.maimai.favpoc.data.ChartTagCatalog
import com.maimai.favpoc.data.PlaylistItemRow
import com.maimai.favpoc.data.PlaylistRow
import com.maimai.favpoc.data.ProberRow
import com.maimai.favpoc.data.PushMetrics
import com.maimai.favpoc.data.ScoreRow
import com.maimai.favpoc.data.SkillAnalyzer
import com.maimai.favpoc.data.SlotRow
import com.maimai.favpoc.data.SnapshotRow
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.data.computeB50
import com.maimai.favpoc.data.computeEffectiveFloors
import com.maimai.favpoc.data.computePushMetrics
import com.maimai.favpoc.data.ratingWithApBonus
import com.maimai.favpoc.data.difficultyColor
import com.maimai.favpoc.data.difficultyTextColor
import com.maimai.favpoc.data.formatRating
import com.maimai.favpoc.data.isChartNew
import com.maimai.favpoc.data.scoreKey
import com.maimai.favpoc.ui.TabKey
import com.maimai.favpoc.ui.components.ChartSpecRow
import com.maimai.favpoc.ui.components.Jacket
import com.maimai.favpoc.ui.components.MaiCard
import com.maimai.favpoc.ui.components.MaiGhostButton
import com.maimai.favpoc.ui.components.MaiIconButton
import com.maimai.favpoc.ui.components.MaiPrimaryButton
import com.maimai.favpoc.ui.components.NavActionText
import com.maimai.favpoc.ui.components.PlayerAvatar
import com.maimai.favpoc.ui.components.PlayerCard
import com.maimai.favpoc.ui.components.SectionTitle
import com.maimai.favpoc.ui.components.formatDateTime
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Line
import com.maimai.favpoc.ui.theme.Muted
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.SubText
import com.maimai.favpoc.ui.theme.Teal
import com.maimai.favpoc.ui.theme.toComposeColor
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    songs: List<Song>,
    slots: List<SlotRow>,
    scores: List<ScoreRow>,
    prober: ProberRow?,
    playlists: List<PlaylistRow>,
    playlistItems: List<PlaylistItemRow>,
    favoritePlaylist: PlaylistRow?,
    latestSnapshot: SnapshotRow?,
    onOpenSong: (Song, SlotRow?, PlaylistItemRow?) -> Unit,
    onGoTab: (TabKey) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onMountPlaylist: (PlaylistRow) -> Unit,
    onOpenSync: () -> Unit,
    onPullFromRemote: () -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenQrSync: () -> Unit,
    onOpenB50: (String) -> Unit = {},
    chartTags: ChartTagCatalog = ChartTagCatalog.EMPTY,
    onOpenSkillAnalysis: () -> Unit = {},
) {
    val haptics = LocalHapticFeedback.current
    val songMap = remember(songs) { songs.associateBy { it.id } }
    val scoreMap = remember(scores) { scores.associateBy { it.key } }
    val floors = remember(scores, songMap, prober) {
        computeEffectiveFloors(scores, songMap, prober)
    }
    val b50Summary = remember(scores, songMap, prober) {
        computeB50(scores, songMap, prober)
    }

    val skillTeaser = remember(songs, scores, prober, chartTags) {
        if (prober == null || scores.isEmpty() || chartTags.tags.isEmpty()) {
            null
        } else {
            val scope = if (scores.size > 60) AnalysisScope.COMBINED else AnalysisScope.B50_ONLY
            val r = SkillAnalyzer.analyze(songs, scores, prober, chartTags, scope)
            val strengths = r.strengthTags.take(2).joinToString("·") { it.tag.name }
            val weakness = r.weaknessTags.firstOrNull()?.tag?.name
            when {
                strengths.isNotEmpty() && weakness != null -> "擅长 $strengths · 短板 $weakness"
                strengths.isNotEmpty() -> "擅长 $strengths"
                weakness != null -> "短板偏 $weakness"
                r.taggedB50Count > 0 -> "${r.archetypeTitle} · 已标注 ${r.taggedB50Count}/${r.b50TotalCount}"
                else -> "基于社区配置分析擅长与短板"
            }
        }
    }

    val gains = remember(slots, songMap, scoreMap, prober, floors) {
        slots.map { slot ->
            val song = songMap[slot.songId]
            val metrics = computePushMetrics(
                song = song,
                chartType = slot.chartType,
                levelIndex = slot.levelIndex,
                targetAchievement = slot.targetAchievement,
                score = scoreMap[scoreKey(slot.songId, slot.chartType, slot.levelIndex)],
                prober = prober,
                floors = floors,
            )
            GainRow(slot, song, metrics)
        }.sortedWith(
            if (prober != null) {
                compareByDescending<GainRow> { it.metrics.gainVsFloor }.thenByDescending { it.metrics.ds }
            } else {
                compareByDescending<GainRow> { it.metrics.ds }
            },
        ).take(3)
    }

    val playerName = prober?.nickname?.ifBlank { prober.playerName }.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Top bar: small circular avatar (only entry to sidebar) + player name + quick actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlayerAvatar(
                iconId = prober?.iconId,
                name = playerName,
                size = 38.dp,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onOpenDrawer),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    playerName.ifBlank { "未绑定" },
                    color = InkText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MaiIconButton(
                    icon = Icons.Rounded.QrCode2,
                    contentDescription = "扫码更新成绩",
                    tint = Pink,
                    onClick = onOpenQrSync,
                )
            }
        }

        PlayerCard(
            prober = prober,
            scores = scores,
        )

        // B35 / B15 combined stats card -----------------------------------
        if (prober != null) {
            MaiCard(
                onClick = { onOpenB50("all") },
                contentPadding = PaddingValues(vertical = 12.dp, horizontal = 16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "B50 构成",
                        color = Muted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "查看详情 / 存图",
                        color = Pink,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = "查看 B50",
                        tint = Pink,
                        modifier = Modifier.size(15.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenB50("b35") }
                            .padding(vertical = 2.dp),
                    ) {
                        Text(
                            "B35 合计",
                            color = Muted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            formatRating(b50Summary.b35Sum),
                            color = InkText,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black,
                        )
                        Text(
                            "地板 ${b50Summary.b35Floor}",
                            color = Muted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 14.dp)
                            .size(width = 0.8.dp, height = 46.dp)
                            .background(Line.copy(alpha = 0.08f)),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenB50("b15") }
                            .padding(vertical = 2.dp),
                    ) {
                        Text(
                            "B15 合计",
                            color = Muted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            formatRating(b50Summary.b15Sum),
                            color = InkText,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black,
                        )
                        Text(
                            "地板 ${b50Summary.b15Floor}",
                            color = Muted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.8.dp)
                        .background(Line.copy(alpha = 0.08f)),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenSkillAnalysis)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(Pink.copy(alpha = 0.13f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Insights,
                            contentDescription = null,
                            tint = Pink,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Spacer(Modifier.width(9.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "底力分析",
                            color = InkText,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            skillTeaser ?: "基于社区配置分析擅长与短板",
                            color = SubText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "查看分析",
                        color = Pink,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = "打开底力分析",
                        tint = Pink,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }

        // slots / playlist switcher -----------------------------------------
        Column {
            SectionTitle(
                text = "收藏夹 ${slots.size}/30",
                icon = Icons.Rounded.Album,
                action = if (slots.isNotEmpty()) {
                    { NavActionText("导入") { onPullFromRemote() } }
                } else {
                    null
                },
            )
            Spacer(Modifier.height(8.dp))
            if (playlists.isEmpty() && slots.isEmpty()) {
                MaiCard(contentPadding = PaddingValues(16.dp)) {
                    Text(
                        "还没有收藏曲目",
                        color = InkText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "可从公众号导入「机台收藏」，或新建歌单并设置为收藏夹。",
                        color = Muted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MaiPrimaryButton(
                            text = "导入公众号收藏",
                            icon = Icons.Rounded.Download,
                            modifier = Modifier.weight(1f),
                            onClick = onPullFromRemote,
                        )
                        MaiGhostButton(
                            text = "去新建歌单",
                            icon = Icons.Rounded.QueueMusic,
                            modifier = Modifier.weight(1f),
                            onClick = { onGoTab(TabKey.PLAYLISTS) },
                        )
                    }
                }
            } else if (playlists.isEmpty()) {
                MaiCard(contentPadding = PaddingValues(12.dp)) {
                    SlotCoverGrid(
                        items = slots.take(12).map { slot ->
                            val song = songMap[slot.songId]
                            CoverGridCell(
                                song = song,
                                songId = slot.songId,
                                levelIndex = slot.levelIndex,
                                level = song?.chart(slot.chartType, slot.levelIndex)?.level,
                                onClick = { song?.let { onOpenSong(it, slot, null) } },
                            )
                        },
                        overflowCount = (slots.size - 12).coerceAtLeast(0),
                    )
                }
            } else {
                val itemsByPlaylist = remember(playlistItems) {
                    playlistItems
                        .groupBy { it.playlistId }
                        .mapValues { (_, list) -> list.sortedBy { it.sortOrder } }
                }
                val initialIndex = remember(playlists, favoritePlaylist?.id) {
                    playlists.indexOfFirst { it.id == favoritePlaylist?.id }.coerceAtLeast(0)
                }
                val pagerState = rememberPagerState(
                    initialPage = initialIndex,
                    pageCount = { playlists.size },
                )
                LaunchedEffect(favoritePlaylist?.id, playlists.size) {
                    val idx = playlists.indexOfFirst { it.id == favoritePlaylist?.id }
                    if (idx >= 0 && !pagerState.isScrollInProgress && pagerState.currentPage != idx) {
                        pagerState.animateScrollToPage(idx)
                    }
                }

                HorizontalPager(
                    state = pagerState,
                    pageSpacing = 10.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) { page ->
                    val pl = playlists[page]
                    val isMounted = pl.id == favoritePlaylist?.id
                    val accent = pl.color.toComposeColor(Pink)
                    val plItems = itemsByPlaylist[pl.id].orEmpty()
                    MaiCard(
                        borderColor = if (isMounted) Pink.copy(alpha = 0.32f) else Line.copy(alpha = 0.08f),
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(accent),
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                pl.name,
                                color = InkText,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isMounted) Pink.copy(alpha = 0.12f) else Line.copy(alpha = 0.06f))
                                    .padding(horizontal = 8.dp, vertical = 2.5.dp),
                            ) {
                                Text(
                                    if (isMounted) "当前收藏夹 · ${plItems.size}/30" else "${plItems.size}/30 首",
                                    color = if (isMounted) Pink else Muted,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }
                        Spacer(Modifier.height(9.dp))
                        if (plItems.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Line.copy(alpha = 0.04f))
                                    .clickable { onOpenPlaylist(pl.id) }
                                    .padding(vertical = 18.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "「${pl.name}」暂无曲目，点此去添加",
                                    color = Muted,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        } else {
                            SlotCoverGrid(
                                items = plItems.take(12).map { item ->
                                    val song = songMap[item.songId]
                                    val linkedSlot = if (isMounted) {
                                        slots.firstOrNull { it.songId == item.songId }
                                    } else {
                                        null
                                    }
                                    CoverGridCell(
                                        song = song,
                                        songId = item.songId,
                                        levelIndex = item.levelIndex,
                                        level = song?.chart(item.chartType, item.levelIndex)?.level,
                                        onClick = { song?.let { onOpenSong(it, linkedSlot, item) } },
                                    )
                                },
                                overflowCount = (plItems.size - 12).coerceAtLeast(0),
                            )
                        }
                    }
                }

                if (playlists.size > 1) {
                    Spacer(Modifier.height(7.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        repeat(playlists.size) { i ->
                            val selected = i == pagerState.currentPage
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 3.dp)
                                    .size(width = if (selected) 16.dp else 5.dp, height = 5.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) Pink else Line.copy(alpha = 0.18f)),
                            )
                        }
                    }
                }

                val selectedPlaylist = playlists.getOrNull(pagerState.currentPage)
                if (selectedPlaylist != null) {
                    val selectedItems = itemsByPlaylist[selectedPlaylist.id].orEmpty()
                    val isCurrentFavorite = selectedPlaylist.id == favoritePlaylist?.id
                    Spacer(Modifier.height(10.dp))
                    if (isCurrentFavorite) {
                        val syncEnabled = slots.isNotEmpty()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(if (syncEnabled) Teal else Teal.copy(alpha = 0.35f))
                                .clickable(enabled = syncEnabled, onClick = onOpenSync)
                                .padding(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (syncEnabled) "同步至机台收藏夹" else "收藏夹为空",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        val canSet = selectedItems.isNotEmpty()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(if (canSet) Pink else Pink.copy(alpha = 0.35f))
                                .clickable(enabled = canSet) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onMountPlaylist(selectedPlaylist)
                                }
                                .padding(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (canSet) "设置为收藏夹" else "歌单为空",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // best gains --------------------------------------------------------
        if (gains.isNotEmpty()) {
            Column {
                SectionTitle(text = "下一首最赚", icon = Icons.Rounded.Bolt)
                Spacer(Modifier.height(6.dp))
                MaiCard {
                    gains.forEachIndexed { index, row ->
                        GainItem(
                            row = row,
                            prober = prober,
                            onClick = { row.song?.let { onOpenSong(it, row.slot, null) } },
                        )
                        if (index != gains.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 68.dp, end = 12.dp)
                                    .height(0.6.dp)
                                    .background(Line.copy(alpha = 0.07f)),
                            )
                        }
                    }
                }
            }
        }

        // sync status -------------------------------------------------------
        Column {
            SectionTitle(
                text = "同步状态",
                action = { NavActionText("${playlists.size} 个歌单") { onGoTab(TabKey.PLAYLISTS) } },
            )
            Spacer(Modifier.height(6.dp))
            MaiCard(onClick = onOpenSync, contentPadding = PaddingValues(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Teal.copy(alpha = 0.13f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Teal, modifier = Modifier.size(19.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            latestSnapshot?.summary ?: "还没有同步记录",
                            color = InkText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            latestSnapshot?.let { formatDateTime(it.createdAt) }
                                ?: "把收藏夹写回微信公众号「我的收藏」",
                            color = Muted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = Muted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

private data class CoverGridCell(
    val song: Song?,
    val songId: Int,
    val levelIndex: Int,
    val level: String?,
    val onClick: () -> Unit,
)

@Composable
private fun SlotCoverGrid(
    items: List<CoverGridCell>,
    overflowCount: Int,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.chunked(6).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { cell ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clickable(onClick = cell.onClick),
                    ) {
                        Jacket(
                            song = cell.song,
                            songId = cell.songId,
                            modifier = Modifier.fillMaxSize(),
                            corner = 8.dp,
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(2.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(difficultyColor(cell.levelIndex).toComposeColor())
                                .padding(horizontal = 3.dp, vertical = 1.dp),
                        ) {
                            Text(
                                cell.level ?: "",
                                color = difficultyTextColor(cell.levelIndex).toComposeColor(),
                                fontSize = 7.5.sp,
                                fontWeight = FontWeight.Black,
                                lineHeight = 9.sp,
                            )
                        }
                    }
                }
                repeat(6 - row.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
    if (overflowCount > 0) {
        Spacer(Modifier.height(8.dp))
        Text(
            "还有 $overflowCount 首",
            color = Muted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
    }
}

private data class GainRow(
    val slot: SlotRow,
    val song: Song?,
    val metrics: PushMetrics,
)

@Composable
private fun GainItem(row: GainRow, prober: ProberRow?, onClick: () -> Unit) {
    val chart = row.song?.chart(row.slot.chartType, row.slot.levelIndex)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Jacket(
            song = row.song,
            songId = row.slot.songId,
            modifier = Modifier.size(44.dp),
            corner = 11.dp,
        )
        Spacer(Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                row.song?.title ?: "#${row.slot.songId}",
                color = InkText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            ChartSpecRow(
                type = row.slot.chartType,
                levelIndex = row.slot.levelIndex,
                ds = row.metrics.ds,
                fitDs = chart?.fitDs,
                compact = true,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "目标 ${formatTarget(row.slot.targetAchievement)}%",
                color = Muted,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            val poolLabel = if (isChartNew(row.song, row.slot.chartType, row.slot.levelIndex)) "B15" else "B35"
            val vsLabel = when {
                prober == null -> "绑定后计算"
                row.metrics.currentRating > row.metrics.b50Floor -> "vs 当前 ${ratingWithApBonus(row.metrics.currentRating, row.metrics.fc)}"
                row.metrics.b50Floor > 0 -> "vs ${poolLabel}地板 ${row.metrics.b50Floor}"
                else -> "补${poolLabel}空位"
            }
            Text(
                if (prober != null) "+${row.metrics.gainVsFloor}" else "—",
                color = Teal,
                fontSize = 14.sp,
                fontWeight = FontWeight.Black,
            )
            Text(
                vsLabel,
                color = Muted,
                fontSize = 9.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
