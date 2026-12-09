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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import com.maimai.favpoc.data.computeEffectiveFloors
import com.maimai.favpoc.data.formatRating
import com.maimai.favpoc.ui.components.MaiCard
import com.maimai.favpoc.ui.components.ToolboxAppIcon
import com.maimai.favpoc.ui.components.ToolboxIconKind
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Line
import com.maimai.favpoc.ui.theme.Muted
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.SubText

private enum class ToolboxPage {
    ALIAS_LOOKUP,
    TARGET_RATING,
    IMAGINARY_B50,
    RATING_CALC,
    RANDOM_SONG,
}

private data class DesktopAppItem(
    val label: String,
    val icon: ToolboxIconKind,
    val badgeCount: Int = 0,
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
    onOpenB50: () -> Unit = {},
    onOpenSkillAnalysis: () -> Unit = {},
    onOpenQrSync: () -> Unit = {},
    onOpenSync: () -> Unit = {},
    onOpenLxns: () -> Unit = {},
    onOpenBackup: () -> Unit = {},
    onOpenSyncPrep: () -> Unit = {},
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
        null -> ToolboxHub(
            repo = repo,
            songs = songs,
            scores = scores,
            prober = prober,
            onSelect = { activeToolName = it.name },
            onOpenB50 = onOpenB50,
            onOpenSkillAnalysis = onOpenSkillAnalysis,
            onOpenQrSync = onOpenQrSync,
            onOpenSync = onOpenSync,
            onOpenLxns = onOpenLxns,
            onOpenBackup = onOpenBackup,
            onOpenSyncPrep = onOpenSyncPrep,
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
    onOpenB50: () -> Unit,
    onOpenSkillAnalysis: () -> Unit,
    onOpenQrSync: () -> Unit,
    onOpenSync: () -> Unit,
    onOpenLxns: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenSyncPrep: () -> Unit,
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
    val floors = remember(scores, songMap, prober) {
        computeEffectiveFloors(scores, songMap, prober)
    }
    val savedPlansCount = remember(settings[SETTING_IMAGINARY_PLANS]) {
        ImaginaryB50Engine.parsePlans(settings[SETTING_IMAGINARY_PLANS]).size
    }

    val desktopApps = remember(savedPlansCount) {
        listOf(
            DesktopAppItem(
                label = "别名查曲",
                icon = ToolboxIconKind.ALIAS_LOOKUP,
                onClick = { onSelect(ToolboxPage.ALIAS_LOOKUP) },
            ),
            DesktopAppItem(
                label = "推荐乐曲",
                icon = ToolboxIconKind.TARGET_RATING,
                onClick = { onSelect(ToolboxPage.TARGET_RATING) },
            ),
            DesktopAppItem(
                label = "假想 B50",
                icon = ToolboxIconKind.IMAGINARY_B50,
                badgeCount = savedPlansCount,
                onClick = { onSelect(ToolboxPage.IMAGINARY_B50) },
            ),
            DesktopAppItem(
                label = "单曲算分",
                icon = ToolboxIconKind.RATING_CALC,
                onClick = { onSelect(ToolboxPage.RATING_CALC) },
            ),
            DesktopAppItem(
                label = "随机抽曲",
                icon = ToolboxIconKind.RANDOM_SONG,
                onClick = { onSelect(ToolboxPage.RANDOM_SONG) },
            ),
            DesktopAppItem(
                label = "底力分析",
                icon = ToolboxIconKind.SKILL_ANALYSIS,
                onClick = onOpenSkillAnalysis,
            ),
            DesktopAppItem(
                label = "我的 B50",
                icon = ToolboxIconKind.MY_B50,
                onClick = onOpenB50,
            ),
            DesktopAppItem(
                label = "扫码传分",
                icon = ToolboxIconKind.QR_SYNC,
                onClick = onOpenQrSync,
            ),
        )
    }

    val dockApps = remember {
        listOf(
            DesktopAppItem(
                label = "机台同步",
                icon = ToolboxIconKind.CABINET_SYNC,
                onClick = onOpenSync,
            ),
            DesktopAppItem(
                label = "落雪云端",
                icon = ToolboxIconKind.LXNS_CLOUD,
                onClick = onOpenLxns,
            ),
            DesktopAppItem(
                label = "本地备份",
                icon = ToolboxIconKind.LOCAL_BACKUP,
                onClick = onOpenBackup,
            ),
            DesktopAppItem(
                label = "权限准备",
                icon = ToolboxIconKind.SYNC_PREP,
                onClick = onOpenSyncPrep,
            ),
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val minContentHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minContentHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 10.dp, bottom = 14.dp),
        ) {
            // Minimal desktop header -------------------------------------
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
                        "${desktopApps.size + dockApps.size} 项小工具",
                        color = SubText,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // 2-column compact desktop widgets ---------------------------
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DesktopMiniWidget(
                    title = "RATING",
                    value = if (currentRating > 0) formatRating(currentRating) else "未同步",
                    caption = if (currentRating > 0) {
                        "地板 ${floors.b35Floor} / ${floors.b15Floor}"
                    } else {
                        "点此绑定或扫码"
                    },
                    accent = InkText,
                    onClick = if (currentRating > 0) onOpenB50 else onOpenQrSync,
                    modifier = Modifier.weight(1f),
                )
                DesktopMiniWidget(
                    title = "别名词库",
                    value = formatRating(aliasStats.totalAliases),
                    caption = "覆盖 ${aliasStats.songsWithAliases} 首 · 假想 $savedPlansCount 份",
                    accent = InkText,
                    onClick = { onSelect(ToolboxPage.ALIAS_LOOKUP) },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(22.dp))

            // 4-column desktop app icon grid -----------------------------
            val rows = desktopApps.chunked(4)
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                rows.forEach { rowItems ->
                    DesktopIconRow(
                        items = rowItems,
                        iconSize = 58.dp,
                    )
                }
            }

            Spacer(Modifier.weight(1f))
            Spacer(Modifier.height(24.dp))

            // Frosted bottom desktop dock --------------------------------
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.White.copy(alpha = 0.88f))
                    .border(
                        BorderStroke(0.8.dp, Line.copy(alpha = 0.07f)),
                        RoundedCornerShape(24.dp),
                    )
                    .padding(horizontal = 8.dp, vertical = 14.dp),
            ) {
                DesktopIconRow(
                    items = dockApps,
                    iconSize = 52.dp,
                )
            }
        }
    }
}

@Composable
private fun DesktopMiniWidget(
    title: String,
    value: String,
    caption: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MaiCard(
        modifier = modifier,
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(
            title,
            color = Muted,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.8.sp,
            maxLines = 1,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            value,
            color = accent,
            fontSize = 21.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            caption,
            color = SubText,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DesktopIconRow(
    items: List<DesktopAppItem>,
    iconSize: Dp,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (i in 0 until 4) {
            val item = items.getOrNull(i)
            if (item != null) {
                DesktopAppTile(
                    item = item,
                    iconSize = iconSize,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun DesktopAppTile(
    item: DesktopAppItem,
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
            contentAlignment = Alignment.TopEnd,
        ) {
            ToolboxAppIcon(
                kind = item.icon,
                size = iconSize,
            )
            if (item.badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .offset(x = 4.dp, y = (-4).dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Pink)
                        .border(1.5.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (item.badgeCount > 9) "9+" else item.badgeCount.toString(),
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        lineHeight = 9.sp,
                    )
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            item.label,
            color = InkText,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}
