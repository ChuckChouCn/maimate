package com.maimai.favpoc.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maimai.favpoc.data.AliasSearchEngine
import com.maimai.favpoc.data.ChartTagCatalog
import com.maimai.favpoc.data.ChartType
import com.maimai.favpoc.data.ImaginaryB50Engine
import com.maimai.favpoc.data.MaiRepository
import com.maimai.favpoc.data.PlaylistRow
import com.maimai.favpoc.data.ProberRow
import com.maimai.favpoc.data.SETTING_IMAGINARY_PLANS
import com.maimai.favpoc.data.ScoreRow
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.data.computeB50
import com.maimai.favpoc.data.formatRating
import com.maimai.favpoc.ui.components.MaiCard
import com.maimai.favpoc.ui.components.SectionTitle
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Muted
import com.maimai.favpoc.ui.theme.Orange
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.Sky
import com.maimai.favpoc.ui.theme.Teal
import com.maimai.favpoc.ui.theme.Violet

private enum class ToolboxPage {
    ALIAS_LOOKUP,
    TARGET_RATING,
    IMAGINARY_B50,
}

@Composable
fun WorkboxScreen(
    repo: MaiRepository,
    songs: List<Song>,
    scores: List<ScoreRow>,
    prober: ProberRow?,
    playlists: List<PlaylistRow>,
    chartTags: ChartTagCatalog,
    onOpenSong: (Song) -> Unit,
    onOpenSongChart: (Song, ChartType, Int, Double?) -> Unit,
    onOpenPlaylist: (String) -> Unit,
) {
    var activeToolName by rememberSaveable { mutableStateOf<String?>(null) }
    val activeTool = activeToolName?.let { name ->
        ToolboxPage.entries.firstOrNull { it.name == name }
    }

    BackHandler(enabled = activeTool != null) {
        activeToolName = null
    }

    when (activeTool) {
        ToolboxPage.ALIAS_LOOKUP -> AliasLookupTool(
            repo = repo,
            songs = songs,
            onOpenSong = onOpenSong,
            onBack = { activeToolName = null },
        )
        ToolboxPage.TARGET_RATING -> TargetRatingTool(
            repo = repo,
            songs = songs,
            scores = scores,
            prober = prober,
            playlists = playlists,
            chartTags = chartTags,
            onOpenSong = { song, type, level, target ->
                onOpenSongChart(song, type, level, target)
            },
            onOpenPlaylist = onOpenPlaylist,
            onBack = { activeToolName = null },
        )
        ToolboxPage.IMAGINARY_B50 -> ImaginaryB50Tool(
            repo = repo,
            songs = songs,
            scores = scores,
            prober = prober,
            onBack = { activeToolName = null },
        )
        null -> ToolboxHub(
            repo = repo,
            songs = songs,
            scores = scores,
            prober = prober,
            onSelect = { activeToolName = it.name },
        )
    }
}

@Composable
private fun ToolboxHub(
    repo: MaiRepository,
    songs: List<Song>,
    scores: List<ScoreRow>,
    prober: ProberRow?,
    onSelect: (ToolboxPage) -> Unit,
) {
    val settings by repo.settings.collectAsStateWithLifecycle()
    val aliasStats = remember(songs) { AliasSearchEngine.stats(songs) }
    val songMap = remember(songs) { songs.associateBy { it.id } }
    val currentRating = remember(scores, songMap, prober) {
        if (prober != null || scores.isNotEmpty()) {
            computeB50(scores, songMap, prober).totalRating
        } else {
            0
        }
    }
    val savedPlansCount = remember(settings[SETTING_IMAGINARY_PLANS]) {
        ImaginaryB50Engine.parsePlans(settings[SETTING_IMAGINARY_PLANS]).size
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column {
            Text(
                "工具箱",
                color = InkText,
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.3).sp,
            )
            Text(
                "歌曲别名查询 · 目标推荐乐曲 · 假想 Rating",
                color = Muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        Spacer(Modifier.height(2.dp))
        SectionTitle(text = "扩展工具")

        ToolboxFeatureCard(
            icon = Icons.Rounded.Sell,
            gradient = listOf(Pink, Violet),
            badge = "${aliasStats.totalAliases} 条别名",
            badgeTint = Pink,
            title = "歌曲别名查询",
            subtitle = "输入社区别名反查原曲，或查一首歌的全部别名并一键复制",
            meta = "已覆盖 ${aliasStats.songsWithAliases} / ${aliasStats.totalSongs} 首曲目",
            onClick = { onSelect(ToolboxPage.ALIAS_LOOKUP) },
        )

        ToolboxFeatureCard(
            icon = Icons.AutoMirrored.Rounded.TrendingUp,
            gradient = listOf(Teal, Sky),
            badge = if (currentRating > 0) "当前 ${formatRating(currentRating)}" else "目标推分",
            badgeTint = Teal,
            title = "推荐乐曲",
            subtitle = "输入当前与目标 Rating，推荐可达成目标的曲目与目标达成率",
            meta = "支持 B35/B15 分池筛选、拟合偏水优先与 B50 模拟",
            onClick = { onSelect(ToolboxPage.TARGET_RATING) },
        )

        ToolboxFeatureCard(
            icon = Icons.Rounded.AutoAwesome,
            gradient = listOf(Orange, Pink),
            badge = if (savedPlansCount > 0) "已存 $savedPlansCount 条" else "假想时刻",
            badgeTint = Orange,
            title = "假想 Rating",
            subtitle = "自由选曲填达成率组成 35 老版本 + 15 新版本，生成假想 B50 长图并保存记录",
            meta = "可保存每次假想蓝图，让目标更有画面感",
            onClick = { onSelect(ToolboxPage.IMAGINARY_B50) },
        )
    }
}

@Composable
private fun ToolboxFeatureCard(
    icon: ImageVector,
    gradient: List<Color>,
    badge: String,
    badgeTint: Color,
    title: String,
    subtitle: String,
    meta: String,
    onClick: () -> Unit,
) {
    MaiCard(
        onClick = onClick,
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(Brush.linearGradient(gradient)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(23.dp),
                )
            }
            Spacer(Modifier.width(13.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        color = InkText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(7.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(badgeTint.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 2.5.dp),
                    ) {
                        Text(
                            badge,
                            color = badgeTint,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    subtitle,
                    color = Muted,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 16.sp,
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    meta,
                    color = badgeTint,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = Muted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
