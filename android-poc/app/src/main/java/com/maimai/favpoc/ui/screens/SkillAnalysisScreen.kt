package com.maimai.favpoc.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maimai.favpoc.data.AnalysisScope
import com.maimai.favpoc.data.ChartPerformanceItem
import com.maimai.favpoc.data.ChartTagCatalog
import com.maimai.favpoc.data.ChartTagRefreshResult
import com.maimai.favpoc.data.ChartType
import com.maimai.favpoc.data.ConfidenceLevel
import com.maimai.favpoc.data.ProberRow
import com.maimai.favpoc.data.ScoreRow
import com.maimai.favpoc.data.SkillAnalysisReport
import com.maimai.favpoc.data.SkillAnalyzer
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.data.TagSkillStat
import com.maimai.favpoc.data.difficultyColor
import com.maimai.favpoc.data.difficultyShortName
import com.maimai.favpoc.data.difficultyTextColor
import com.maimai.favpoc.ui.components.ChartTypeBadge
import com.maimai.favpoc.ui.components.EmptyState
import com.maimai.favpoc.ui.components.Jacket
import com.maimai.favpoc.ui.components.MaiCard
import com.maimai.favpoc.ui.components.MaiChip
import com.maimai.favpoc.ui.components.MaiIconButton
import com.maimai.favpoc.ui.components.MaiSheet
import com.maimai.favpoc.ui.components.SectionTitle
import com.maimai.favpoc.ui.theme.AmberBg
import com.maimai.favpoc.ui.theme.AmberText
import com.maimai.favpoc.ui.theme.Danger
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
import com.maimai.favpoc.ui.theme.toComposeColor
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private enum class TagGroupFilter(val label: String) {
    PATTERNS("配置"),
    EVALUATION("谱面类型"),
    DIFFICULTY("水与诈称"),
    ALL("全部"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SkillAnalysisScreen(
    songs: List<Song>,
    scores: List<ScoreRow>,
    prober: ProberRow?,
    chartTags: ChartTagCatalog,
    onRefreshTags: suspend () -> Result<ChartTagRefreshResult>,
    onOpenSong: (Song, ChartType, Int) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val songMap = remember(songs) { songs.associateBy { it.id } }

    var activeScope by rememberSaveable {
        mutableStateOf(if (scores.size > 60) AnalysisScope.COMBINED else AnalysisScope.B50_ONLY)
    }
    var groupFilter by rememberSaveable { mutableStateOf(TagGroupFilter.PATTERNS) }
    var selectedTagId by rememberSaveable { mutableStateOf<Int?>(null) }
    var infoDialogOpen by rememberSaveable { mutableStateOf(false) }
    var refreshingTags by remember { mutableStateOf(false) }

    val report = remember(songs, scores, prober, chartTags, activeScope) {
        SkillAnalyzer.analyze(
            songs = songs,
            scores = scores,
            prober = prober,
            catalog = chartTags,
            scope = activeScope,
        )
    }

    val selectedTagStat = remember(report, selectedTagId) {
        selectedTagId?.let { id -> report.allTagStats.firstOrNull { it.tag.id == id } }
    }

    BackHandler {
        when {
            selectedTagStat != null -> selectedTagId = null
            infoDialogOpen -> infoDialogOpen = false
            else -> onClose()
        }
    }

    val playerName = prober?.nickname?.ifBlank { prober.playerName }?.ifBlank { "未绑定玩家" } ?: "未绑定玩家"

    val filteredStats = remember(report, groupFilter) {
        val base = when (groupFilter) {
            TagGroupFilter.PATTERNS -> report.allTagStats.filter { it.tag.groupId == SkillAnalyzer.GROUP_PATTERNS }
            TagGroupFilter.EVALUATION -> report.allTagStats.filter { it.tag.groupId == SkillAnalyzer.GROUP_EVALUATION }
            TagGroupFilter.DIFFICULTY -> report.allTagStats.filter { it.tag.groupId == SkillAnalyzer.GROUP_DIFFICULTY }
            TagGroupFilter.ALL -> report.allTagStats
        }
        base.sortedWith(
            compareByDescending<TagSkillStat> { it.confidence != ConfidenceLevel.NONE }
                .thenByDescending { it.abilityIndex }
                .thenByDescending { it.playedInBandCount },
        )
    }

    fun triggerRefreshTags() {
        if (refreshingTags) return
        refreshingTags = true
        scope.launch {
            val result = onRefreshTags()
            refreshingTags = false
            result.fold(
                onSuccess = { res ->
                    val msg = if (res.updated) {
                        "已更新社区标注：${res.chartCount} 张谱面"
                    } else {
                        "社区标注已是最新（${res.chartCount} 张谱面）"
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                },
                onFailure = { err ->
                    Toast.makeText(context, err.message ?: "更新社区标注失败", Toast.LENGTH_LONG).show()
                },
            )
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Surface2,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top bar -----------------------------------------------------
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MaiIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    onClick = onClose,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "底力分析",
                        color = InkText,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                    )
                    Text(
                        "$playerName · B50 已标注 ${report.taggedB50Count}/${report.b50TotalCount}",
                        color = Muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                MaiIconButton(
                    icon = Icons.Rounded.Info,
                    contentDescription = "算法说明",
                    tint = SubText,
                    onClick = { infoDialogOpen = true },
                )
                Spacer(Modifier.width(8.dp))
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (refreshingTags) Pink.copy(alpha = 0.55f) else Pink)
                        .clickable(enabled = !refreshingTags) { triggerRefreshTags() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (refreshingTags) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(13.dp),
                        )
                    } else {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "更新社区标注",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (refreshingTags) "更新中" else "更新标注",
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }

            // Scope switcher ----------------------------------------------
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MaiChip(
                        text = "结合全量成绩",
                        active = activeScope == AnalysisScope.COMBINED,
                        onClick = { activeScope = AnalysisScope.COMBINED },
                    )
                    MaiChip(
                        text = "仅看 B50",
                        active = activeScope == AnalysisScope.B50_ONLY,
                        onClick = { activeScope = AnalysisScope.B50_ONLY },
                    )
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    if (activeScope == AnalysisScope.COMBINED) {
                        "同段位（${formatDs(report.bandMinDs)}–${formatDs(report.bandMaxDs)}）相对达成率偏差 + B50 转化率，可区分低分与未打"
                    } else {
                        "仅对比 B50 配置占比与同定数段（${formatDs(report.bandMinDs)}–${formatDs(report.bandMaxDs)}）社区基准占比"
                    },
                    color = Muted,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 14.sp,
                )
            }

            if (scores.isEmpty() || report.b50TotalCount == 0) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(
                        title = "暂无成绩可分析",
                        desc = "请先在首页扫码同步成绩与 B50，即可生成你的配置擅长与短板分析。",
                        icon = Icons.Rounded.AutoAwesome,
                    )
                }
            } else if (chartTags.tags.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(
                        title = "暂无谱面标注数据",
                        desc = "点击右上角「更新标注」从 DXRating 拉取社区谱面配置标注。",
                        icon = Icons.Rounded.Insights,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Archetype & overview card ---------------------------
                    item(key = "overview") {
                        OverviewCard(
                            report = report,
                            onSelectTag = { selectedTagId = it.tag.id },
                        )
                    }

                    // 5-axis style radar card -----------------------------
                    if (report.radarStats.size >= 3) {
                        item(key = "radar") {
                            RadarSectionCard(
                                radarStats = report.radarStats,
                                onSelectTag = { selectedTagId = it.tag.id },
                            )
                        }
                    }

                    // Strengths & Weaknesses ------------------------------
                    item(key = "strengths_weaknesses") {
                        StrengthWeaknessSection(
                            report = report,
                            onSelectTag = { selectedTagId = it.tag.id },
                        )
                    }

                    // Full breakdown header & group chips -----------------
                    item(key = "breakdown_header") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionTitle(
                                text = "全配置能力明细 (${filteredStats.size})",
                                action = {
                                    Text(
                                        "50 = 同段平均水平",
                                        color = Muted,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                },
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                TagGroupFilter.entries.forEach { filter ->
                                    MaiChip(
                                        text = filter.label,
                                        active = groupFilter == filter,
                                        onClick = { groupFilter = filter },
                                    )
                                }
                            }
                        }
                    }

                    items(
                        items = filteredStats,
                        key = { "tag_${it.tag.id}" },
                    ) { stat ->
                        TagDivergingRowCard(
                            stat = stat,
                            scope = report.scope,
                            onClick = { selectedTagId = stat.tag.id },
                        )
                    }

                    item(key = "attribution") {
                        Text(
                            "标注数据来自 DXRating 社区（miruku.dxrating.net）· 共 ${chartTags.charts.size} 张谱面",
                            color = Muted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
                        )
                    }
                }
            }
        }
    }

    if (selectedTagStat != null) {
        TagDetailSheet(
            stat = selectedTagStat,
            scope = report.scope,
            songMap = songMap,
            onDismiss = { selectedTagId = null },
            onOpenChart = { song, chartType, levelIndex ->
                selectedTagId = null
                onOpenSong(song, chartType, levelIndex)
            },
        )
    }

    if (infoDialogOpen) {
        AlertDialog(
            onDismissRequest = { infoDialogOpen = false },
            containerColor = SurfaceWhite,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    "底力分析说明",
                    color = InkText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "• 能力指数以 50 为你在当前主力定数段的平均水准，高于 55 偏擅长，低于 45 偏短板。",
                        color = SubText,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                    Text(
                        "• 「结合全量成绩」会根据每张谱面的拟合定数/官方定数计算预期达成率，再用实际达成率偏差与 B50 转化率综合打分，因此没打过的配置不会误判为短板。",
                        color = SubText,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                    Text(
                        "• 「仅看 B50」会对比 B50 中各配置的实际占比与同定数段社区曲库的基准占比，做贝叶斯平滑防止小样本夸大。",
                        color = SubText,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                    Text(
                        "• 谱面配置标注来源于 DXRating 开源社区数据，主要覆盖 Lv.12+ 谱面。",
                        color = Muted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { infoDialogOpen = false }) {
                    Text("知道了", color = Pink, fontWeight = FontWeight.Black)
                }
            },
        )
    }
}

@Composable
private fun OverviewCard(
    report: SkillAnalysisReport,
    onSelectTag: (TagSkillStat) -> Unit,
) {
    MaiCard(contentPadding = PaddingValues(15.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Pink.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Insights,
                    contentDescription = null,
                    tint = Pink,
                    modifier = Modifier.size(21.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    report.archetypeTitle,
                    color = InkText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Black,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    report.archetypeSubtitle,
                    color = SubText,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 16.sp,
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OverviewMiniPill(
                label = "主力定数段",
                value = "${formatDs(report.bandMinDs)}–${formatDs(report.bandMaxDs)}",
                modifier = Modifier.weight(1f),
            )
            OverviewMiniPill(
                label = "B50 已标注",
                value = "${report.taggedB50Count}/${report.b50TotalCount}",
                modifier = Modifier.weight(1f),
            )
            OverviewMiniPill(
                label = if (report.scope == AnalysisScope.COMBINED) "同段已打" else "模式",
                value = if (report.scope == AnalysisScope.COMBINED) {
                    "${report.taggedPlayedInBandCount} 首"
                } else {
                    "仅 B50"
                },
                modifier = Modifier.weight(1f),
            )
        }

        if (report.difficultyStats.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                report.difficultyStats.forEach { stat ->
                    val accent = if (stat.tag.id == 11) Sky else Orange
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Surface2)
                            .clickable { onSelectTag(stat) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stat.tag.name,
                                color = InkText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Text(
                                "B50 ${stat.b50Count}首" + if (report.scope == AnalysisScope.COMBINED) {
                                    " · 已打 ${stat.playedInBandCount}"
                                } else {
                                    ""
                                },
                                color = Muted,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        Text(
                            if (stat.confidence == ConfidenceLevel.NONE) "—" else stat.abilityIndex.toString(),
                            color = accent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                        )
                    }
                }
            }
        }

        if (report.lowCoverageWarning || report.limitedHistoryHint) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(AmberBg)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = AmberText,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    when {
                        report.lowCoverageWarning ->
                            "当前 B50 中已标注谱面仅 ${report.taggedB50Count} 首（社区标注集中在 Lv.12+），结论仅供参考。"
                        else ->
                            "当前本地仅存约 B50 规模成绩；去首页扫码导入全量历史成绩后，可进一步区分低分配置与未打配置。"
                    },
                    color = AmberText,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 15.sp,
                )
            }
        }
    }
}

@Composable
private fun OverviewMiniPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Surface2)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(label, color = Muted, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(2.dp))
        Text(
            value,
            color = InkText,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RadarSectionCard(
    radarStats: List<TagSkillStat>,
    onSelectTag: (TagSkillStat) -> Unit,
) {
    MaiCard(contentPadding = PaddingValues(15.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "五维风格雷达",
                color = InkText,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.weight(1f),
            )
            Text(
                "点击标签看明细",
                color = Muted,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(6.dp))
        SkillRadarChart(
            stats = radarStats,
            modifier = Modifier
                .fillMaxWidth()
                .height(236.dp),
        )
        Spacer(Modifier.height(6.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            radarStats.forEach { stat ->
                val scoreColor = abilityColor(stat.abilityIndex, stat.confidence)
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Surface2)
                        .clickable { onSelectTag(stat) }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stat.tag.name,
                        color = InkText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        if (stat.confidence == ConfidenceLevel.NONE) "—" else stat.abilityIndex.toString(),
                        color = scoreColor,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Black,
                    )
                }
            }
        }
    }
}

@Composable
private fun SkillRadarChart(
    stats: List<TagSkillStat>,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val count = stats.size
    Canvas(modifier = modifier) {
        if (count < 3) return@Canvas
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = minOf(size.width, size.height) * 0.34f
        val angleStep = (2.0 * PI) / count
        val startAngle = -PI / 2.0

        val rings = listOf(0.25f, 0.50f, 0.75f, 1.0f)
        rings.forEach { frac ->
            val path = Path()
            for (i in 0 until count) {
                val angle = startAngle + i * angleStep
                val r = radius * frac
                val x = center.x + (r * cos(angle)).toFloat()
                val y = center.y + (r * sin(angle)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            val isBaseline = frac == 0.50f
            drawPath(
                path = path,
                color = if (isBaseline) Pink.copy(alpha = 0.38f) else Line.copy(alpha = 0.12f),
                style = Stroke(width = if (isBaseline) 1.5.dp.toPx() else 0.9.dp.toPx()),
            )
        }

        for (i in 0 until count) {
            val angle = startAngle + i * angleStep
            val end = Offset(
                center.x + (radius * cos(angle)).toFloat(),
                center.y + (radius * sin(angle)).toFloat(),
            )
            drawLine(
                color = Line.copy(alpha = 0.12f),
                start = center,
                end = end,
                strokeWidth = 0.9.dp.toPx(),
            )
        }

        val dataPath = Path()
        val points = ArrayList<Offset>(count)
        for (i in 0 until count) {
            val stat = stats[i]
            val norm = if (stat.confidence == ConfidenceLevel.NONE) {
                0.5f
            } else {
                (stat.abilityIndex / 100f).coerceIn(0.08f, 1.0f)
            }
            val angle = startAngle + i * angleStep
            val r = radius * norm
            val pt = Offset(
                center.x + (r * cos(angle)).toFloat(),
                center.y + (r * sin(angle)).toFloat(),
            )
            points.add(pt)
            if (i == 0) dataPath.moveTo(pt.x, pt.y) else dataPath.lineTo(pt.x, pt.y)
        }
        dataPath.close()

        drawPath(path = dataPath, color = Pink.copy(alpha = 0.22f))
        drawPath(
            path = dataPath,
            color = Pink,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
        )
        points.forEachIndexed { i, pt ->
            val hasData = stats[i].confidence != ConfidenceLevel.NONE
            drawCircle(
                color = if (hasData) Pink else Muted,
                radius = 4.dp.toPx(),
                center = pt,
            )
            drawCircle(
                color = Color.White,
                radius = 1.8.dp.toPx(),
                center = pt,
            )
        }

        val labelRadius = radius + 22.dp.toPx()
        for (i in 0 until count) {
            val stat = stats[i]
            val angle = startAngle + i * angleStep
            val scoreText = if (stat.confidence == ConfidenceLevel.NONE) "—" else stat.abilityIndex.toString()
            val label = "${stat.tag.name} $scoreText"
            val measured = textMeasurer.measure(
                text = label,
                style = TextStyle(
                    color = InkText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                ),
            )
            val lx = center.x + (labelRadius * cos(angle)).toFloat()
            val ly = center.y + (labelRadius * sin(angle)).toFloat()
            val cosA = cos(angle)
            val sinA = sin(angle)
            val xOffset = when {
                cosA > 0.25 -> 0f
                cosA < -0.25 -> -measured.size.width.toFloat()
                else -> -measured.size.width / 2f
            }
            val yOffset = when {
                sinA > 0.25 -> -measured.size.height * 0.25f
                sinA < -0.25 -> -measured.size.height * 0.8f
                else -> -measured.size.height / 2f
            }
            val clampedX = (lx + xOffset).coerceIn(2f, size.width - measured.size.width - 2f)
            val clampedY = (ly + yOffset).coerceIn(2f, size.height - measured.size.height - 2f)
            drawText(measured, topLeft = Offset(clampedX, clampedY))
        }
    }
}

@Composable
private fun StrengthWeaknessSection(
    report: SkillAnalysisReport,
    onSelectTag: (TagSkillStat) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HighlightGroupCard(
            title = "擅长配置",
            icon = Icons.AutoMirrored.Rounded.TrendingUp,
            accent = Teal,
            emptyText = "暂无显著突出的配置（当前分布较均衡或样本较少）",
            stats = report.strengthTags,
            scope = report.scope,
            onSelectTag = onSelectTag,
        )
        HighlightGroupCard(
            title = "短板配置",
            icon = Icons.AutoMirrored.Rounded.TrendingDown,
            accent = Orange,
            emptyText = if (report.scope == AnalysisScope.COMBINED) {
                "当前已打同段配置中暂未发现明显短板"
            } else {
                "B50 中暂未发现明显短板（高基准配置均有一定覆盖）"
            },
            stats = report.weaknessTags,
            scope = report.scope,
            onSelectTag = onSelectTag,
        )
    }
}

@Composable
private fun HighlightGroupCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    emptyText: String,
    stats: List<TagSkillStat>,
    scope: AnalysisScope,
    onSelectTag: (TagSkillStat) -> Unit,
) {
    MaiCard(
        borderColor = accent.copy(alpha = 0.25f),
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(
                title,
                color = InkText,
                fontSize = 14.sp,
                fontWeight = FontWeight.Black,
            )
        }
        Spacer(Modifier.height(10.dp))
        if (stats.isEmpty()) {
            Text(
                emptyText,
                color = Muted,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                stats.forEach { stat ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Surface2)
                            .clickable { onSelectTag(stat) }
                            .padding(horizontal = 11.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stat.tag.name,
                                color = InkText,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                formatTagReason(stat, scope),
                                color = SubText,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(accent.copy(alpha = 0.14f))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(
                                stat.abilityIndex.toString(),
                                color = accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black,
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = Muted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TagDivergingRowCard(
    stat: TagSkillStat,
    scope: AnalysisScope,
    onClick: () -> Unit,
) {
    val hasData = stat.confidence != ConfidenceLevel.NONE
    val accent = abilityColor(stat.abilityIndex, stat.confidence)
    val delta = stat.abilityIndex - 50

    MaiCard(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 11.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.width(86.dp)) {
                Text(
                    stat.tag.name,
                    color = InkText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    when {
                        !hasData -> "无样本"
                        scope == AnalysisScope.COMBINED -> "B50 ${stat.b50Count} · 已打 ${stat.playedInBandCount}"
                        else -> "B50 ${stat.b50Count} 首"
                    },
                    color = Muted,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            Spacer(Modifier.width(8.dp))

            // Centered-at-50 diverging bar
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(14.dp),
            ) {
                val trackHeight = 7.dp.toPx()
                val top = (size.height - trackHeight) / 2f
                val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                drawRoundRect(
                    color = Surface2,
                    topLeft = Offset(0f, top),
                    size = Size(size.width, trackHeight),
                    cornerRadius = corner,
                )
                val midX = size.width / 2f
                if (hasData) {
                    val norm = ((stat.abilityIndex - 50) / 50f).coerceIn(-1f, 1f)
                    if (norm >= 0f) {
                        val barW = (midX * norm).coerceAtLeast(if (norm > 0f) 3.dp.toPx() else 0f)
                        drawRoundRect(
                            color = accent,
                            topLeft = Offset(midX, top),
                            size = Size(barW, trackHeight),
                            cornerRadius = corner,
                        )
                    } else {
                        val barW = (midX * -norm).coerceAtLeast(3.dp.toPx())
                        drawRoundRect(
                            color = accent,
                            topLeft = Offset(midX - barW, top),
                            size = Size(barW, trackHeight),
                            cornerRadius = corner,
                        )
                    }
                }
                drawLine(
                    color = Line.copy(alpha = 0.28f),
                    start = Offset(midX, 1.dp.toPx()),
                    end = Offset(midX, size.height - 1.dp.toPx()),
                    strokeWidth = 1.2.dp.toPx(),
                )
            }

            Spacer(Modifier.width(10.dp))

            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.width(42.dp),
            ) {
                Text(
                    if (hasData) stat.abilityIndex.toString() else "—",
                    color = accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                )
                if (hasData) {
                    Text(
                        if (delta >= 0) "+$delta" else "$delta",
                        color = Muted,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun TagDetailSheet(
    stat: TagSkillStat,
    scope: AnalysisScope,
    songMap: Map<Int, Song>,
    onDismiss: () -> Unit,
    onOpenChart: (Song, ChartType, Int) -> Unit,
) {
    val accent = abilityColor(stat.abilityIndex, stat.confidence)
    MaiSheet(
        onDismiss = onDismiss,
        title = stat.tag.name,
        fullHeight = false,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                stat.group?.let { grp ->
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(grp.color.toComposeColor(Pink).copy(alpha = 0.18f))
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                    ) {
                        Text(
                            grp.name,
                            color = InkText,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
                Text(
                    "能力指数 ${if (stat.confidence == ConfidenceLevel.NONE) "—" else stat.abilityIndex}",
                    color = accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Black,
                )
            }

            if (stat.tag.cleanDescription.isNotBlank()) {
                Text(
                    stat.tag.cleanDescription,
                    color = SubText,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OverviewMiniPill(
                    label = "B50 占比 / 基准",
                    value = "${pct(stat.b50Share)} / ${pct(stat.baselineShare)}",
                    modifier = Modifier.weight(1f),
                )
                OverviewMiniPill(
                    label = if (scope == AnalysisScope.COMBINED) "同段均偏 / 已打" else "B50 命中",
                    value = if (scope == AnalysisScope.COMBINED) {
                        val d = stat.avgAchDelta?.let { String.format(Locale.US, "%+.2f%%", it) } ?: "—"
                        "$d · ${stat.playedInBandCount}首"
                    } else {
                        "${stat.b50Count} 首"
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (stat.highlightCharts.isNotEmpty()) {
                    item(key = "hl_hdr") {
                        Text(
                            "代表 / B50 命中曲目 (${stat.highlightCharts.size})",
                            color = Teal,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    items(
                        items = stat.highlightCharts,
                        key = { "hl_${it.songId}_${it.chartType}_${it.levelIndex}" },
                    ) { item ->
                        ChartPerfRow(
                            item = item,
                            song = songMap[item.songId],
                            onClick = {
                                songMap[item.songId]?.let { onOpenChart(it, item.chartType, item.levelIndex) }
                            },
                        )
                    }
                }

                if (stat.struggleCharts.isNotEmpty()) {
                    item(key = "st_hdr") {
                        Text(
                            "同段位待提升曲目 (${stat.struggleCharts.size})",
                            color = Orange,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    items(
                        items = stat.struggleCharts,
                        key = { "st_${it.songId}_${it.chartType}_${it.levelIndex}" },
                    ) { item ->
                        ChartPerfRow(
                            item = item,
                            song = songMap[item.songId],
                            onClick = {
                                songMap[item.songId]?.let { onOpenChart(it, item.chartType, item.levelIndex) }
                            },
                        )
                    }
                }

                if (stat.highlightCharts.isEmpty() && stat.struggleCharts.isEmpty()) {
                    item(key = "empty_charts") {
                        Text(
                            "暂无该配置的个人游玩记录。",
                            color = Muted,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartPerfRow(
    item: ChartPerformanceItem,
    song: Song?,
    onClick: () -> Unit,
) {
    val diffBg = difficultyColor(item.levelIndex).toComposeColor()
    val diffFg = difficultyTextColor(item.levelIndex).toComposeColor()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Surface2)
            .clickable(enabled = song != null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Jacket(
            song = song,
            songId = item.songId,
            modifier = Modifier.size(44.dp),
            corner = 9.dp,
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                song?.title ?: "#${item.songId}",
                color = InkText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                ChartTypeBadge(type = item.chartType, compact = true)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(diffBg)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    Text(
                        "${difficultyShortName(item.levelIndex)} ${formatDs(item.ds)}",
                        color = diffFg,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Black,
                    )
                }
                item.b50Label?.let { label ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Pink.copy(alpha = 0.14f))
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    ) {
                        Text(
                            label,
                            color = Pink,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Black,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                String.format(Locale.US, "%.4f%%", item.achievements),
                color = InkText,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            item.achDelta?.let { delta ->
                Text(
                    String.format(Locale.US, "%+.2f%% vs 预期", delta),
                    color = if (delta >= 0.0) Teal else Danger,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            } ?: Text(
                "Rating ${item.dxRating}",
                color = Muted,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

private fun formatTagReason(stat: TagSkillStat, scope: AnalysisScope): String {
    if (scope == AnalysisScope.COMBINED) {
        val delta = stat.avgAchDelta?.let { String.format(Locale.US, "%+.2f%%", it) } ?: "—"
        return "同段偏差 $delta · 已打 ${stat.playedInBandCount}首 · B50 ${stat.b50Count}首"
    }
    return "B50 占比 ${pct(stat.b50Share)} vs 基准 ${pct(stat.baselineShare)} · 命中 ${stat.b50Count}首"
}

private fun abilityColor(index: Int, confidence: ConfidenceLevel): Color = when {
    confidence == ConfidenceLevel.NONE -> Muted
    index >= 62 -> Teal
    index >= 55 -> Pink
    index <= 38 -> Danger
    index <= 45 -> Orange
    else -> SubText
}

private fun formatDs(ds: Double): String = String.format(Locale.US, "%.1f", ds)

private fun pct(share: Double): String = String.format(Locale.US, "%.0f%%", share * 100.0)
