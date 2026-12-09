package com.maimai.favpoc.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maimai.favpoc.data.ChartTagCatalog
import com.maimai.favpoc.data.ChartType
import com.maimai.favpoc.data.MaiRepository
import com.maimai.favpoc.data.PlaylistRow
import com.maimai.favpoc.data.ProberRow
import com.maimai.favpoc.data.RatingRecommender
import com.maimai.favpoc.data.RecommendPool
import com.maimai.favpoc.data.RecommendedChart
import com.maimai.favpoc.data.ScoreRow
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.data.TargetTierOption
import com.maimai.favpoc.data.computeB50
import com.maimai.favpoc.data.formatRating
import com.maimai.favpoc.ui.components.ChartSpecRow
import com.maimai.favpoc.ui.components.EmptyState
import com.maimai.favpoc.ui.components.Jacket
import com.maimai.favpoc.ui.components.MaiCard
import com.maimai.favpoc.ui.components.MaiChip
import com.maimai.favpoc.ui.components.MaiGhostButton
import com.maimai.favpoc.ui.components.MaiIconButton
import com.maimai.favpoc.ui.components.MaiPromptDialog
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Line
import com.maimai.favpoc.ui.theme.Muted
import com.maimai.favpoc.ui.theme.Orange
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.Sky
import com.maimai.favpoc.ui.theme.SubText
import com.maimai.favpoc.ui.theme.Surface2
import com.maimai.favpoc.ui.theme.SurfaceWhite
import com.maimai.favpoc.ui.theme.Teal
import com.maimai.favpoc.ui.theme.Violet
import kotlinx.coroutines.launch
import java.util.Locale

private val RATING_MILESTONES = listOf(10000, 12000, 13000, 14000, 14500, 15000, 15500, 16000)

private fun defaultTargetFor(currentRating: Int): Int {
    if (currentRating <= 0) return 15000
    val nextMilestone = RATING_MILESTONES.firstOrNull { it > currentRating }
    return nextMilestone ?: (currentRating + 100)
}

@Composable
fun TargetRatingTool(
    repo: MaiRepository,
    songs: List<Song>,
    scores: List<ScoreRow>,
    prober: ProberRow?,
    playlists: List<PlaylistRow>,
    chartTags: ChartTagCatalog,
    onOpenSong: (Song, ChartType, Int, Double) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val songMap = remember(songs) { songs.associateBy { it.id } }
    val initialCurrent = remember(scores, songMap, prober) {
        if (prober != null || scores.isNotEmpty()) {
            computeB50(scores, songMap, prober).totalRating
        } else {
            0
        }
    }

    var currentInput by rememberSaveable {
        mutableStateOf(if (initialCurrent > 0) initialCurrent.toString() else "")
    }
    var targetInput by rememberSaveable {
        mutableStateOf(defaultTargetFor(initialCurrent).toString())
    }
    var poolName by rememberSaveable { mutableStateOf(RecommendPool.ALL.name) }
    var tierName by rememberSaveable { mutableStateOf(TargetTierOption.AUTO.name) }
    var maxDsCap by rememberSaveable { mutableStateOf<Double?>(null) }
    var onlyUnplayed by rememberSaveable { mutableStateOf(false) }
    var preferEasyFit by rememberSaveable { mutableStateOf(true) }
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    var savePlaylistOpen by rememberSaveable { mutableStateOf(false) }

    val poolFilter = RecommendPool.valueOf(poolName)
    val targetTier = TargetTierOption.valueOf(tierName)
    val parsedManualCurrent = currentInput.trim().toIntOrNull()?.coerceIn(0, 18000)
    val parsedTarget = targetInput.trim().toIntOrNull()?.coerceIn(500, 18000)
        ?: defaultTargetFor(parsedManualCurrent ?: initialCurrent)

    val result = remember(
        parsedTarget,
        parsedManualCurrent,
        songs,
        scores,
        prober,
        chartTags,
        poolFilter,
        targetTier,
        maxDsCap,
        onlyUnplayed,
        preferEasyFit,
    ) {
        RatingRecommender.recommend(
            targetTotalRating = parsedTarget,
            songs = songs,
            scores = scores,
            prober = prober,
            manualCurrentRating = parsedManualCurrent,
            chartTags = chartTags,
            poolFilter = poolFilter,
            targetTier = targetTier,
            maxDs = maxDsCap,
            onlyUnplayed = onlyUnplayed,
            preferEasyFit = preferEasyFit,
        )
    }

    val quickTargets = remember(result.hasPlayerBaseline, result.currentTotal) {
        if (result.hasPlayerBaseline && result.currentTotal > 0) {
            val base = result.currentTotal
            val offsets = listOf(base + 50, base + 100, base + 200)
            val milestones = RATING_MILESTONES.filter { it > base }.take(3)
            (offsets + milestones).distinct().sorted().take(5)
        } else {
            listOf(12000, 13000, 14000, 14500, 15000, 15500, 16000)
        }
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
                    "推荐乐曲",
                    color = InkText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    when {
                        result.usingManualCurrent -> "按你输入的当前 ${formatRating(result.currentTotal)} 推算地板 ≈ ${result.b35Floor}"
                        result.hasPlayerBaseline -> "当前 ${formatRating(result.currentTotal)} · B35 地板 ${result.b35Floor} · B15 地板 ${result.b15Floor}"
                        else -> "输入当前与目标 Rating，推荐可打曲目"
                    },
                    color = Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (result.recommendations.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Teal)
                        .clickable { savePlaylistOpen = true }
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = "生成推分歌单",
                        tint = Color.White,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "存歌单",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Target input + diagnostic card ------------------------------
            item(key = "header_card") {
                MaiCard(contentPadding = PaddingValues(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "当前 Rating",
                                color = SubText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Spacer(Modifier.height(5.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Surface2)
                                    .border(0.9.dp, Line.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 11.dp, vertical = 8.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (currentInput.isEmpty()) {
                                    Text(
                                        "选填，如 14500",
                                        color = Muted,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                                BasicTextField(
                                    value = currentInput,
                                    onValueChange = { raw ->
                                        currentInput = raw.filter { it.isDigit() }.take(5)
                                    },
                                    singleLine = true,
                                    cursorBrush = SolidColor(Pink),
                                    textStyle = TextStyle(
                                        color = InkText,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Black,
                                    ),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "目标 Rating",
                                color = SubText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Spacer(Modifier.height(5.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Surface2)
                                    .border(1.dp, Pink.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 11.dp, vertical = 8.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                BasicTextField(
                                    value = targetInput,
                                    onValueChange = { raw ->
                                        targetInput = raw.filter { it.isDigit() }.take(5)
                                    },
                                    singleLine = true,
                                    cursorBrush = SolidColor(Pink),
                                    textStyle = TextStyle(
                                        color = Pink,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Black,
                                    ),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(7.dp))
                    Text(
                        if (result.hasPlayerBaseline) {
                            if (result.gap > 0) "距离目标还差 +${result.gap} 分 · 目标单曲参考 ${result.targetPerSlot}"
                            else "已超越目标 · 推荐继续提分曲目"
                        } else {
                            "对应 B50 单曲均分约 ${result.targetPerSlot} 分"
                        },
                        color = if (result.gap > 0) Pink else Teal,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        quickTargets.forEach { preset ->
                            MaiChip(
                                text = formatRating(preset),
                                active = parsedTarget == preset,
                                onClick = { targetInput = preset.toString() },
                            )
                        }
                    }

                    if (result.recommendations.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        val sim = result.simulation
                        val bannerBg = if (sim.songsNeededToReachTarget != null) {
                            Teal.copy(alpha = 0.10f)
                        } else {
                            Violet.copy(alpha = 0.10f)
                        }
                        val bannerTint = if (sim.songsNeededToReachTarget != null) Teal else Violet
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(bannerBg)
                                .padding(horizontal = 11.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.TrendingUp,
                                contentDescription = null,
                                tint = bannerTint,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = when {
                                    !result.hasPlayerBaseline ->
                                        "按目标均分 ${result.targetPerSlot} 筛选 · 优先拟合偏水与好推的曲目"
                                    result.gap == 0 ->
                                        "当前已达目标，打完前 10 首推荐曲预计可冲刺至 ${formatRating(sim.projectedAfterTop10)}"
                                    sim.songsNeededToReachTarget != null ->
                                        "真实 B50 模拟：按推荐打完前 ${sim.songsNeededToReachTarget} 首即可达 ${formatRating(result.targetTotal)}"
                                    else ->
                                        "打完前 ${sim.topCountUsed} 首预计可达 ${formatRating(sim.projectedAfterTop30)}（建议放宽条件或分阶段推进）"
                                },
                                color = bannerTint,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                lineHeight = 15.sp,
                            )
                        }
                    }
                }
            }

            // Filter controls ---------------------------------------------
            item(key = "filters") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RecommendPool.entries.forEach { pool ->
                            MaiChip(
                                text = pool.label,
                                active = poolFilter == pool,
                                onClick = { poolName = pool.name },
                            )
                        }
                        MaiChip(
                            text = if (preferEasyFit) "优先偏水 ✓" else "优先偏水",
                            active = preferEasyFit,
                            onClick = { preferEasyFit = !preferEasyFit },
                        )
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (filtersExpanded) Pink.copy(alpha = 0.14f) else SurfaceWhite)
                                .border(
                                    0.8.dp,
                                    if (filtersExpanded) Pink.copy(alpha = 0.4f) else Line.copy(alpha = 0.08f),
                                    CircleShape,
                                )
                                .clickable { filtersExpanded = !filtersExpanded }
                                .padding(horizontal = 11.dp, vertical = 6.5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = if (filtersExpanded) Pink else SubText,
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "更多条件",
                                color = if (filtersExpanded) Pink else SubText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }

                    if (filtersExpanded) {
                        MaiCard(contentPadding = PaddingValues(12.dp)) {
                            Text(
                                "期望达成率",
                                color = SubText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                TargetTierOption.entries.forEach { opt ->
                                    MaiChip(
                                        text = opt.label,
                                        active = targetTier == opt,
                                        onClick = { tierName = opt.name },
                                    )
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            Text(
                                "最高定数上限",
                                color = SubText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Spacer(Modifier.height(6.dp))
                            val dsCaps = listOf<Double?>(null, 13.5, 13.9, 14.3, 14.6, 14.9)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                dsCaps.forEach { cap ->
                                    val label = if (cap == null) "不限" else "≤ ${String.format(Locale.US, "%.1f", cap)}"
                                    MaiChip(
                                        text = label,
                                        active = maxDsCap == cap,
                                        onClick = { maxDsCap = cap },
                                    )
                                }
                            }

                            if (scores.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    MaiChip(
                                        text = "仅看未游玩谱面",
                                        active = onlyUnplayed,
                                        onClick = { onlyUnplayed = !onlyUnplayed },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (result.recommendations.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        title = "当前条件下暂无可推荐谱面",
                        desc = "可能是定数上限过低或达成率目标太严苛，试试放宽「更多条件」或切换目标。",
                        icon = Icons.Rounded.AutoAwesome,
                        action = {
                            MaiGhostButton(
                                text = "重置筛选条件",
                                onClick = {
                                    poolName = RecommendPool.ALL.name
                                    tierName = TargetTierOption.AUTO.name
                                    maxDsCap = null
                                    onlyUnplayed = false
                                },
                            )
                        },
                    )
                }
            } else {
                item(key = "list_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "推荐推分曲目 (${result.recommendations.size})",
                            color = SubText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "点击曲目查看 / 加入歌单",
                            color = Muted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                itemsIndexed(
                    result.recommendations,
                    key = { _, item -> "${item.song.id}:${item.chartType.name}:${item.levelIndex}" },
                ) { index, rec ->
                    RecommendedChartCard(
                        rank = index + 1,
                        rec = rec,
                        hasBaseline = result.hasPlayerBaseline,
                        onClick = {
                            onOpenSong(rec.song, rec.chartType, rec.levelIndex, rec.targetAchievement)
                        },
                    )
                }
            }
        }
    }

    MaiPromptDialog(
        open = savePlaylistOpen,
        title = "生成推分歌单",
        placeholder = "输入歌单名称",
        initial = "冲刺 ${result.targetTotal} 推分",
        confirmText = "创建歌单",
        onDismiss = { savePlaylistOpen = false },
        onConfirm = { name ->
            savePlaylistOpen = false
            scope.launch {
                val colors = listOf("#0D9488", "#FF4D93", "#9B6BFF", "#38BDF8", "#FFC53D")
                val playlistId = repo.createPlaylist(name, colors[playlists.size % colors.size])
                val toAdd = result.recommendations.take(MaiRepository.PLAYLIST_LIMIT)
                var added = 0
                for (rec in toAdd) {
                    val res = repo.addPlaylistItem(
                        playlistId = playlistId,
                        songId = rec.song.id,
                        chartType = rec.chartType,
                        levelIndex = rec.levelIndex,
                        targetAchievement = rec.targetAchievement,
                    )
                    if (res.ok) added++
                }
                Toast.makeText(context, "已创建「$name」（加入 $added 首）", Toast.LENGTH_SHORT).show()
                onOpenPlaylist(playlistId)
            }
        },
    )
}

@Composable
private fun RecommendedChartCard(
    rank: Int,
    rec: RecommendedChart,
    hasBaseline: Boolean,
    onClick: () -> Unit,
) {
    MaiCard(
        onClick = onClick,
        contentPadding = PaddingValues(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "#$rank",
                    color = when (rank) {
                        1 -> Pink
                        2 -> Violet
                        3 -> Teal
                        else -> Muted
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                )
            }
            Spacer(Modifier.width(6.dp))
            Jacket(song = rec.song, modifier = Modifier.size(48.dp), corner = 11.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        rec.song.title,
                        color = InkText,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(6.dp))
                    val poolBg = if (rec.isNew) Sky.copy(alpha = 0.16f) else Orange.copy(alpha = 0.14f)
                    val poolFg = if (rec.isNew) Color(0xFF0369A1) else Color(0xFFC2410C)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(poolBg)
                            .padding(horizontal = 5.dp, vertical = 1.5.dp),
                    ) {
                        Text(
                            if (rec.isNew) "B15" else "B35",
                            color = poolFg,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Black,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                ChartSpecRow(
                    type = rec.chartType,
                    levelIndex = rec.levelIndex,
                    ds = rec.ds,
                    fitDs = rec.fitDs,
                    compact = true,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    buildString {
                        append("目标 ${String.format(Locale.US, "%.1f", rec.targetAchievement)}% (${rec.targetRankLabel})")
                        if (rec.currentAchievement != null) {
                            append(" · 当前 ${String.format(Locale.US, "%.2f", rec.currentAchievement)}%")
                        }
                    },
                    color = SubText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    buildString {
                        append(rec.reason)
                        if (rec.tags.isNotEmpty()) {
                            append(" · ")
                            append(rec.tags.joinToString("/") { it.name })
                        }
                    },
                    color = if (rec.isCloseToTarget || rec.isWaterTagged) Pink else Muted,
                    fontSize = 10.sp,
                    fontWeight = if (rec.isCloseToTarget || rec.isWaterTagged) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    if (hasBaseline) "+${rec.gain}" else "${rec.targetRating}",
                    color = Teal,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    if (hasBaseline) "单曲 ${rec.targetRating}" else rec.targetRankLabel,
                    color = Muted,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
