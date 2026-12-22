package com.maimai.favpoc.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maimai.favpoc.data.ChartTagCatalog
import com.maimai.favpoc.data.ChartType
import com.maimai.favpoc.data.MaiRepository
import com.maimai.favpoc.data.PlaylistRow
import com.maimai.favpoc.data.ProberRow
import com.maimai.favpoc.data.ScoreRow
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.ui.components.ToolboxAppIcon
import com.maimai.favpoc.ui.components.ToolboxIconKind
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Line
import com.maimai.favpoc.ui.theme.SubText

private enum class ToolboxPage {
    ALIAS_LOOKUP,
    TARGET_RATING,
    IMAGINARY_B50,
    RATING_CALC,
    RANDOM_SONG,
    FRIENDS,
    CONFIG_GUIDE,
    COLLECTIBLES,
    CARD_STUDIO,
}

private data class ToolboxItem(
    val label: String,
    val icon: ToolboxIconKind,
    val onClick: () -> Unit,
)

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
    onConfigPreviewActiveChange: (Boolean) -> Unit = {},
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
        ToolboxPage.RATING_CALC -> RatingCalcTool(
            songs = songs,
            scores = scores,
            prober = prober,
            onBack = { activeToolName = null },
        )
        ToolboxPage.RANDOM_SONG -> RandomSongTool(
            songs = songs,
            scores = scores,
            onOpenSong = { song, type, level ->
                onOpenSongChart(song, type, level, null)
            },
            onBack = { activeToolName = null },
        )
        ToolboxPage.FRIENDS -> FriendsScreen(
            repo = repo,
            songs = songs,
            onOpenSong = { song, type, level ->
                onOpenSongChart(song, type, level, null)
            },
            onClose = { activeToolName = null },
        )
        ToolboxPage.CONFIG_GUIDE -> MaimaiConfigGuideTool(
            songs = songs,
            onPreviewActiveChange = onConfigPreviewActiveChange,
            onBack = { activeToolName = null },
        )
        ToolboxPage.COLLECTIBLES -> CollectibleGalleryTool(
            prober = prober,
            onBack = { activeToolName = null },
        )
        ToolboxPage.CARD_STUDIO -> CardStudioTool(
            prober = prober,
            onBack = { activeToolName = null },
        )
        null -> ToolboxHub(
            onSelect = { activeToolName = it.name },
        )
    }
}

@Composable
private fun ToolboxHub(
    onSelect: (ToolboxPage) -> Unit,
) {
    val tools = remember {
        listOf(
            ToolboxItem("别名查曲", ToolboxIconKind.ALIAS_LOOKUP) {
                onSelect(ToolboxPage.ALIAS_LOOKUP)
            },
            ToolboxItem("推荐乐曲", ToolboxIconKind.TARGET_RATING) {
                onSelect(ToolboxPage.TARGET_RATING)
            },
            ToolboxItem("假想 B50", ToolboxIconKind.IMAGINARY_B50) {
                onSelect(ToolboxPage.IMAGINARY_B50)
            },
            ToolboxItem("单曲算分", ToolboxIconKind.RATING_CALC) {
                onSelect(ToolboxPage.RATING_CALC)
            },
            ToolboxItem("随机抽曲", ToolboxIconKind.RANDOM_SONG) {
                onSelect(ToolboxPage.RANDOM_SONG)
            },
            ToolboxItem("搭子查分", ToolboxIconKind.FRIENDS) {
                onSelect(ToolboxPage.FRIENDS)
            },
            ToolboxItem("配置大全", ToolboxIconKind.CONFIG_GUIDE) {
                onSelect(ToolboxPage.CONFIG_GUIDE)
            },
            ToolboxItem("收藏品大全", ToolboxIconKind.COLLECTIBLES) {
                onSelect(ToolboxPage.COLLECTIBLES)
            },
            ToolboxItem("名片搭配", ToolboxIconKind.CARD_STUDIO) {
                onSelect(ToolboxPage.CARD_STUDIO)
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 10.dp, bottom = 28.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "工具箱",
                color = InkText,
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.3).sp,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.85f))
                    .border(BorderStroke(0.8.dp, Line.copy(alpha = 0.06f)), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    "${tools.size} 个小工具",
                    color = SubText,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Spacer(Modifier.height(26.dp))
        tools.chunked(3).forEachIndexed { index, rowItems ->
            if (index > 0) Spacer(Modifier.height(24.dp))
            ToolIconRow(rowItems)
        }
    }
}

@Composable
private fun ToolIconRow(items: List<ToolboxItem>) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        items.forEach { item ->
            ToolIconTile(
                item = item,
                iconSize = 62.dp,
                modifier = Modifier.weight(1f),
            )
        }
        // 不足三枚时补空格，保持固定的三列视觉网格。
        repeat((3 - items.size).coerceAtLeast(0)) {
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun ToolIconTile(
    item: ToolboxItem,
    iconSize: Dp,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "iconPress",
    )

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = item.onClick,
            )
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        ) {
            ToolboxAppIcon(
                kind = item.icon,
                size = iconSize,
            )
        }
        Spacer(Modifier.height(9.dp))
        Text(
            item.label,
            color = InkText,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}
