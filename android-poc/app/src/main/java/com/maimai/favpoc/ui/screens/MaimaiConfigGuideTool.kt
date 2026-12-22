package com.maimai.favpoc.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maimai.favpoc.data.ChartMeta
import com.maimai.favpoc.data.ChartType
import com.maimai.favpoc.data.KeyboardConfigHitIndex
import com.maimai.favpoc.data.KeyboardConfigHitStore
import com.maimai.favpoc.data.KeyboardConfigSongHit
import com.maimai.favpoc.data.MaimaiConfigCatalog
import com.maimai.favpoc.data.MaimaiConfigCategory
import com.maimai.favpoc.data.MaimaiConfigDetectability
import com.maimai.favpoc.data.MaimaiConfigEntry
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.data.chartTypeLabel
import com.maimai.favpoc.data.difficultyShortName
import com.maimai.favpoc.ui.components.EmbeddedChartPreview
import com.maimai.favpoc.ui.components.EmbeddedChartPreviewController
import com.maimai.favpoc.ui.components.EmbeddedPreviewTarget
import com.maimai.favpoc.ui.components.EmptyState
import com.maimai.favpoc.ui.components.MaiCard
import com.maimai.favpoc.ui.components.MaiChip
import com.maimai.favpoc.ui.components.MaiIconButton
import com.maimai.favpoc.ui.components.MaiSearchBar
import com.maimai.favpoc.ui.components.MaiSheet
import com.maimai.favpoc.ui.components.MaiSoftCard
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Line
import com.maimai.favpoc.ui.theme.Muted
import com.maimai.favpoc.ui.theme.Orange
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.SubText
import com.maimai.favpoc.ui.theme.Surface2
import com.maimai.favpoc.ui.theme.Teal
import com.maimai.favpoc.ui.theme.Violet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val LIST_INITIAL_LIMIT = 15
private const val ALL_DIFFICULTIES = -1

private enum class HitPickerMode { NONE, SONG, SEGMENT }

private data class ConfigHitCandidate(
    val hit: KeyboardConfigSongHit,
    val song: Song,
    val chart: ChartMeta,
) {
    val key: String
        get() = "${hit.songId}:${hit.chartType.name}:${hit.levelIndex}:${hit.startBeat}:${hit.endBeat}"
}

@Composable
fun MaimaiConfigGuideTool(
    songs: List<Song>,
    onPreviewActiveChange: (Boolean) -> Unit = {},
    onBack: () -> Unit,
) {
    val appContext = LocalContext.current.applicationContext
    var query by rememberSaveable { mutableStateOf("") }
    var categoryName by rememberSaveable { mutableStateOf("ALL") }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var hitIndex by remember { mutableStateOf<KeyboardConfigHitIndex?>(null) }

    LaunchedEffect(Unit) {
        hitIndex = withContext(Dispatchers.IO) {
            KeyboardConfigHitStore.load(appContext)
        }
    }
    val songsById = remember(songs) { songs.associateBy { it.id } }

    val selectedCategory = MaimaiConfigCategory.entries.firstOrNull { it.name == categoryName }
    val results = remember(query, categoryName) {
        MaimaiConfigCatalog.search(query, selectedCategory)
    }
    val selectedEntry = selectedId?.let { id ->
        MaimaiConfigCatalog.entries.firstOrNull { it.id == id }
    }

    if (selectedEntry != null && selectedEntry.category == MaimaiConfigCategory.KEYBOARD) {
        DisposableEffect(Unit) {
            onPreviewActiveChange(true)
            onDispose { onPreviewActiveChange(false) }
        }
        ConfigPreviewPage(
            entry = selectedEntry,
            hitIndex = hitIndex,
            songsById = songsById,
            onBack = { selectedId = null },
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Surface2),
    ) {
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
                    "舞萌配置大全",
                    color = InkText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    "${MaimaiConfigCatalog.entries.size} 个词条 · 键盘 / 星星 / 复合命名段",
                    color = Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            MaiSearchBar(
                value = query,
                onValueChange = { query = it },
                placeholder = "搜配置或别名，如 穿心、错位拍、如龙",
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MaiChip(
                    text = "全部 ${MaimaiConfigCatalog.entries.size}",
                    active = categoryName == "ALL",
                    onClick = { categoryName = "ALL" },
                )
                MaimaiConfigCategory.entries.forEach { category ->
                    MaiChip(
                        text = "${category.label} ${MaimaiConfigCatalog.categoryCounts[category] ?: 0}",
                        active = categoryName == category.name,
                        onClick = { categoryName = category.name },
                    )
                }
            }
            Spacer(Modifier.height(9.dp))
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "社区叫法优先，配置之间可以叠加；标为“待校准 / 模板匹配”的词条先收录，不急着下结论。",
                color = Muted,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 15.sp,
                modifier = Modifier.padding(horizontal = 2.dp),
            )

            if (results.isEmpty()) {
                EmptyState(
                    title = "没有找到配置",
                    desc = "试试别称或更短的关键词，例如：滑穿心、双压、海底谭。",
                )
            } else {
                results.forEach { entry ->
                    ConfigEntryCard(
                        entry = entry,
                        onClick = { selectedId = entry.id },
                    )
                }
            }
        }
    }

    if (selectedEntry != null) {
        ConfigDetailSheet(
            entry = selectedEntry,
            onDismiss = { selectedId = null },
        )
    }
}

@Composable
private fun ConfigPreviewPage(
    entry: MaimaiConfigEntry,
    hitIndex: KeyboardConfigHitIndex?,
    songsById: Map<Int, Song>,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val accent = categoryColor(entry.category)
    val index = hitIndex
    val hitGroup = index?.group(entry.id)
    val allHits = remember(hitGroup, songsById) {
        hitGroup?.hits.orEmpty().mapNotNull { hit ->
            val song = songsById[hit.songId] ?: return@mapNotNull null
            val chart = song.chart(hit.chartType, hit.levelIndex) ?: return@mapNotNull null
            ConfigHitCandidate(hit = hit, song = song, chart = chart)
        }
    }
    val availableLevels = remember(allHits) {
        allHits.map { it.hit.levelIndex }.distinct().sorted()
    }
    var difficultyFilter by rememberSaveable(entry.id) { mutableStateOf(ALL_DIFFICULTIES) }
    val activeFilter = if (difficultyFilter == ALL_DIFFICULTIES || difficultyFilter in availableLevels) {
        difficultyFilter
    } else {
        ALL_DIFFICULTIES
    }
    val filteredHits = remember(allHits, activeFilter) {
        if (activeFilter == ALL_DIFFICULTIES) {
            allHits
        } else {
            allHits.filter { it.hit.levelIndex == activeFilter }
        }
    }

    var selectedKey by rememberSaveable(entry.id) { mutableStateOf<String?>(null) }
    var requestId by rememberSaveable(entry.id) { mutableIntStateOf(0) }
    var requestAutoplay by rememberSaveable(entry.id) { mutableStateOf(false) }
    var pickerMode by remember { mutableStateOf(HitPickerMode.NONE) }
    var showAllList by rememberSaveable(entry.id) { mutableStateOf(false) }
    var showConfigInfo by rememberSaveable(entry.id) { mutableStateOf(false) }

    val currentHit = remember(filteredHits, selectedKey) {
        filteredHits.firstOrNull { it.key == selectedKey } ?: filteredHits.firstOrNull()
    }
    val currentIndex = filteredHits.indexOfFirst { currentHit != null && it.key == currentHit.key }
    val previewController = remember { EmbeddedChartPreviewController() }
    val pageScrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val configuration = LocalConfiguration.current
    val previewHeight = remember(configuration.screenWidthDp, configuration.screenHeightDp) {
        val maxStageSide = minOf(
            configuration.screenWidthDp.dp - 32.dp,
            configuration.screenHeightDp.dp * 0.36f,
        )
        maxStageSide + 160.dp
    }

    fun selectCandidate(candidate: ConfigHitCandidate, autoplay: Boolean) {
        selectedKey = candidate.key
        requestAutoplay = autoplay
        requestId += 1
    }

    fun step(delta: Int) {
        if (filteredHits.isEmpty()) return
        val idx = if (currentIndex >= 0) currentIndex else 0
        val next = filteredHits[(idx + delta + filteredHits.size) % filteredHits.size]
        selectCandidate(next, autoplay = true)
    }

    fun applyDifficultyFilter(level: Int) {
        if (difficultyFilter == level) return
        difficultyFilter = level
        showAllList = false
        val newFiltered = if (level == ALL_DIFFICULTIES) {
            allHits
        } else {
            allHits.filter { it.hit.levelIndex == level }
        }
        val keep = currentHit?.let { cur -> newFiltered.firstOrNull { it.key == cur.key } }
        val target = keep ?: newFiltered.firstOrNull()
        if (target != null && target.key != currentHit?.key) {
            selectedKey = target.key
            requestAutoplay = false
            requestId += 1
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Surface2),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MaiIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "返回配置大全",
                onClick = onBack,
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        entry.name,
                        color = InkText,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    StatusPill(entry.detectability)
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "${entry.category.label} · ${entry.family} · 已识别 ${hitGroup?.total ?: allHits.size} 段",
                    color = accent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        when {
            index == null -> EmptyState(
                title = "正在读取识别结果",
                desc = "正在加载内置配置识别索引，请稍候。",
                modifier = Modifier.weight(1f),
            )
            allHits.isEmpty() -> EmptyState(
                title = "暂无推荐段落",
                desc = "内置识别索引里暂时没有匹配到可用段落。",
                modifier = Modifier.weight(1f),
            )
            else -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(pageScrollState),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(previewHeight)
                            .background(Color(0xFFF4F6FB)),
                    ) {
                    currentHit?.let { cur ->
                        EmbeddedChartPreview(
                            target = EmbeddedPreviewTarget(
                                song = cur.song,
                                chartType = cur.hit.chartType,
                                levelIndex = cur.hit.levelIndex,
                            ),
                            startBeat = cur.hit.startBeat,
                            endBeat = cur.hit.endBeat,
                            requestId = requestId,
                            autoplay = requestAutoplay,
                            controller = previewController,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    if (!previewController.pageReady) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFFF4F6FB)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "正在加载谱面预览…",
                                color = Muted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(top = 10.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                    currentHit?.let { cur ->
                        CurrentPreviewControlsCard(
                            candidate = cur,
                            index = if (currentIndex >= 0) currentIndex else 0,
                            total = filteredHits.size,
                            controller = previewController,
                            accent = accent,
                            onPrev = { step(-1) },
                            onNext = { step(1) },
                            onReplay = {
                                requestAutoplay = true
                                requestId += 1
                            },
                            onRetryAudio = { previewController.retryAudio() },
                            onSelectSong = { pickerMode = HitPickerMode.SONG },
                            onSelectSegment = { pickerMode = HitPickerMode.SEGMENT },
                        )
                    }

                    if (availableLevels.isNotEmpty()) {
                        Column {
                            Text(
                                "筛选难度",
                                color = Muted,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                MaiChip(
                                    text = "全部 ${allHits.size}",
                                    active = activeFilter == ALL_DIFFICULTIES,
                                    onClick = { applyDifficultyFilter(ALL_DIFFICULTIES) },
                                )
                                availableLevels.forEach { level ->
                                    val count = allHits.count { it.hit.levelIndex == level }
                                    MaiChip(
                                        text = "${difficultyShortName(level)} $count",
                                        active = activeFilter == level,
                                        onClick = { applyDifficultyFilter(level) },
                                    )
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "推荐段落 · ${filteredHits.size} 段",
                            color = InkText,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "点击即切换并播放",
                            color = Muted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }

                    val visibleHits = if (showAllList) filteredHits else filteredHits.take(LIST_INITIAL_LIMIT)
                    visibleHits.forEach { candidate ->
                        PreviewHitRow(
                            candidate = candidate,
                            selected = candidate.key == currentHit?.key,
                            accent = accent,
                            onClick = {
                                selectCandidate(candidate, autoplay = true)
                                scope.launch { pageScrollState.animateScrollTo(0) }
                            },
                        )
                    }
                    if (filteredHits.size > LIST_INITIAL_LIMIT) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(accent.copy(alpha = 0.08f))
                                .border(0.8.dp, accent.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                                .clickable { showAllList = !showAllList }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (showAllList) {
                                    "收起，只看前 $LIST_INITIAL_LIMIT 段"
                                } else {
                                    "展开全部 ${filteredHits.size} 段"
                                },
                                color = accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                            )
                        }
                    }
                    Text(
                        "内置索引：已扫描 ${index.chartsScanned} 张谱面文件，共命中 ${hitGroup?.total ?: allHits.size} 段（已过滤过短片段）；这里展示按长度与配置特征排序的推荐段。",
                        color = Muted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 15.sp,
                    )

                    MaiCard(contentPadding = PaddingValues(12.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showConfigInfo = !showConfigInfo },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "配置说明",
                                    color = InkText,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Black,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    entry.summary,
                                    color = SubText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    lineHeight = 16.sp,
                                    maxLines = if (showConfigInfo) Int.MAX_VALUE else 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (showConfigInfo) "收起" else "展开",
                                color = accent,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                        if (showConfigInfo) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "识别要点",
                                color = InkText,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Black,
                            )
                            Spacer(Modifier.height(4.dp))
                            entry.points.forEach { point ->
                                BulletRow(text = point, accent = accent)
                            }
                            if (entry.aliases.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "玩家也叫：${entry.aliases.joinToString(" / ")}",
                                    color = Muted,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    lineHeight = 16.sp,
                                )
                            }
                            if (entry.notes.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                entry.notes.forEach { note ->
                                    BulletRow(text = note, accent = Muted)
                                }
                            }
                        }
                    }
                }
                }
            }
        }
    }

    when (pickerMode) {
        HitPickerMode.SONG -> SongPickerSheet(
            hits = filteredHits,
            currentSongId = currentHit?.song?.id,
            onSelect = { candidate ->
                selectCandidate(candidate, autoplay = true)
                pickerMode = HitPickerMode.NONE
            },
            onDismiss = { pickerMode = HitPickerMode.NONE },
        )
        HitPickerMode.SEGMENT -> SegmentPickerSheet(
            song = currentHit?.song,
            hits = filteredHits.filter { it.song.id == currentHit?.song?.id },
            currentKey = currentHit?.key,
            onSelect = { candidate ->
                selectCandidate(candidate, autoplay = true)
                pickerMode = HitPickerMode.NONE
            },
            onDismiss = { pickerMode = HitPickerMode.NONE },
        )
        HitPickerMode.NONE -> Unit
    }
}

@Composable
private fun CurrentPreviewControlsCard(
    candidate: ConfigHitCandidate,
    index: Int,
    total: Int,
    controller: EmbeddedChartPreviewController,
    accent: Color,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onReplay: () -> Unit,
    onRetryAudio: () -> Unit,
    onSelectSong: () -> Unit,
    onSelectSegment: () -> Unit,
) {
    val hit = candidate.hit
    val chart = candidate.chart
    MaiCard(contentPadding = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    candidate.song.title,
                    color = InkText,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "${chartTypeLabel(hit.chartType)} ${difficultyShortName(hit.levelIndex)} ${chart.level} · 定数 ${String.format(java.util.Locale.US, "%.1f", chart.ds)} · ${measureRange(hit)}${durationLabel(hit.durationMs).let { if (it.isEmpty()) "" else " · 约 $it" }}",
                    color = accent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "${hit.detail} · 第 ${index + 1}/${total} 段",
                    color = SubText,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PreviewControlButton(
                icon = Icons.Rounded.SkipPrevious,
                label = "上一段",
                onClick = onPrev,
                modifier = Modifier.weight(1f),
            )
            PreviewControlButton(
                icon = if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                label = if (controller.isPlaying) "暂停" else "播放本段",
                onClick = { controller.togglePlay() },
                modifier = Modifier.weight(1.25f),
                primary = true,
                accent = accent,
            )
            PreviewControlButton(
                icon = Icons.Rounded.SkipNext,
                label = "下一段",
                onClick = onNext,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(7.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PreviewControlButton(
                icon = Icons.Rounded.Replay,
                label = "重播本段",
                onClick = onReplay,
                modifier = Modifier.weight(1f),
            )
            PreviewControlButton(
                icon = Icons.Rounded.QueueMusic,
                label = "选歌曲",
                onClick = onSelectSong,
                modifier = Modifier.weight(1f),
            )
            PreviewControlButton(
                icon = Icons.Rounded.FormatListBulleted,
                label = "选段落",
                onClick = onSelectSegment,
                modifier = Modifier.weight(1f),
            )
        }
        if (controller.audioStatus == "error" || controller.errorMessage != null) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    controller.errorMessage ?: "音频加载失败",
                    color = Color(0xFFB91C1C),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 15.sp,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "重试",
                    color = accent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(accent.copy(alpha = 0.1f))
                        .clickable(onClick = onRetryAudio)
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                )
            }
        } else if (controller.audioStatus == "loading" || controller.audioStatus == "decoding") {
            Spacer(Modifier.height(6.dp))
            Text(
                if (controller.audioStatus == "loading") "音频加载中…" else "音频解码中…",
                color = Muted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun PreviewControlButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    accent: Color = Pink,
) {
    val shape = RoundedCornerShape(12.dp)
    val background = if (primary) accent else Surface2
    val foreground = if (primary) Color.White else InkText
    Row(
        modifier = modifier
            .clip(shape)
            .background(background)
            .border(
                0.8.dp,
                if (primary) accent else Line.copy(alpha = 0.1f),
                shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = foreground,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            label,
            color = foreground,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PreviewHitRow(
    candidate: ConfigHitCandidate,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val hit = candidate.hit
    val chart = candidate.chart
    MaiCard(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
        backgroundColor = if (selected) accent.copy(alpha = 0.08f) else Color.White,
        borderColor = if (selected) accent.copy(alpha = 0.45f) else Line.copy(alpha = 0.06f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        candidate.song.title,
                        color = InkText,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (selected) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "预览中",
                            color = accent,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "${chartTypeLabel(hit.chartType)} ${difficultyShortName(hit.levelIndex)} ${chart.level} · ${measureRange(hit)}${durationLabel(hit.durationMs).let { if (it.isEmpty()) "" else " · 约 $it" }} · ${hit.detail}",
                    color = if (selected) accent else SubText,
                    fontSize = 10.5.sp,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = if (selected) accent else Muted.copy(alpha = 0.7f),
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

@Composable
private fun SongPickerSheet(
    hits: List<ConfigHitCandidate>,
    currentSongId: Int?,
    onSelect: (ConfigHitCandidate) -> Unit,
    onDismiss: () -> Unit,
) {
    val songGroups = remember(hits) {
        hits.groupBy { it.song.id }.values.map { group -> group.first() to group }
    }
    MaiSheet(
        onDismiss = onDismiss,
        title = "选择歌曲",
        fullHeight = true,
    ) {
        Text(
            "筛选后共 ${songGroups.size} 首 · 点击跳到该曲第一段",
            color = Muted,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(10.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            songGroups.forEach { (first, group) ->
                val song = first.song
                val selected = song.id == currentSongId
                MaiSoftCard(
                    onClick = { onSelect(first) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                song.title,
                                color = InkText,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            val levels = group
                                .map { difficultyShortName(it.hit.levelIndex) }
                                .distinct()
                                .joinToString("/")
                            Text(
                                "${group.size} 段 · $levels · 首段 ${measureRange(first.hit)}",
                                color = if (selected) Pink else SubText,
                                fontSize = 10.5.sp,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        if (selected) {
                            InfoPill(text = "当前", color = Pink)
                        } else {
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = Muted.copy(alpha = 0.7f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SegmentPickerSheet(
    song: Song?,
    hits: List<ConfigHitCandidate>,
    currentKey: String?,
    onSelect: (ConfigHitCandidate) -> Unit,
    onDismiss: () -> Unit,
) {
    if (song == null) return
    MaiSheet(
        onDismiss = onDismiss,
        title = "选择段落",
        fullHeight = true,
    ) {
        Text(
            song.title,
            color = InkText,
            fontSize = 14.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            "当前难度筛选下 ${hits.size} 段 · 点击切换预览和播放",
            color = Muted,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(10.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            hits.forEach { candidate ->
                val hit = candidate.hit
                val selected = candidate.key == currentKey
                MaiCard(
                    onClick = { onSelect(candidate) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    backgroundColor = if (selected) Pink.copy(alpha = 0.08f) else Color.White,
                    borderColor = if (selected) Pink.copy(alpha = 0.45f) else Line.copy(alpha = 0.06f),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${measureRange(hit)} · ${chartTypeLabel(hit.chartType)} ${difficultyShortName(hit.levelIndex)}",
                                color = if (selected) Pink else InkText,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "${hit.detail} · 第 ${hit.startBeat.toInt()}–${hit.endBeat.toInt()} 拍",
                                color = SubText,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        if (selected) {
                            InfoPill(text = "当前", color = Pink)
                        } else {
                            Icon(
                                Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Muted.copy(alpha = 0.7f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun durationLabel(durationMs: Double): String {
    if (durationMs <= 0.0) return ""
    val sec = durationMs / 1000.0
    return if (sec >= 10.0) {
        "${String.format(java.util.Locale.US, "%.0f", sec)} 秒"
    } else {
        "${String.format(java.util.Locale.US, "%.1f", sec)} 秒"
    }
}

private fun measureRange(hit: KeyboardConfigSongHit): String =
    if (hit.startMeasure == hit.endMeasure) {
        "第 ${hit.startMeasure} 小节"
    } else {
        "第 ${hit.startMeasure}–${hit.endMeasure} 小节"
    }

@Composable
private fun ConfigEntryCard(
    entry: MaimaiConfigEntry,
    onClick: () -> Unit,
) {
    val accent = categoryColor(entry.category)
    MaiCard(
        onClick = onClick,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            ConfigIconBox(
                category = entry.category,
                size = 36.dp,
                iconSize = 19.dp,
            )
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        entry.name,
                        color = InkText,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(6.dp))
                    StatusPill(entry.detectability)
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "${entry.category.label} · ${entry.family}",
                    color = accent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    entry.summary,
                    color = SubText,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (entry.aliases.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "又称：${entry.aliases.joinToString(" / ")}",
                        color = Muted,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(2.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = Muted.copy(alpha = 0.7f),
                modifier = Modifier
                    .padding(top = 7.dp)
                    .size(18.dp),
            )
        }
    }
}

@Composable
private fun ConfigDetailSheet(
    entry: MaimaiConfigEntry,
    onDismiss: () -> Unit,
) {
    val accent = categoryColor(entry.category)
    MaiSheet(
        onDismiss = onDismiss,
        title = "配置详情",
        fullHeight = true,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                ConfigIconBox(
                    category = entry.category,
                    size = 46.dp,
                    iconSize = 24.dp,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        entry.name,
                        color = InkText,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "${entry.category.label} · ${entry.family}",
                        color = accent,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    entry.origin?.let { origin ->
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "命名来源：$origin",
                            color = Muted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InfoPill(
                    text = entry.category.label,
                    color = accent,
                )
                InfoPill(
                    text = entry.detectability.label,
                    color = statusColor(entry.detectability),
                )
                if (entry.aliases.isNotEmpty()) {
                    InfoPill(
                        text = "又称 ${entry.aliases.size} 个",
                        color = Muted,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            DetailSection(title = "是什么", accent = accent) {
                Text(
                    entry.summary,
                    color = SubText,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 19.sp,
                )
            }

            if (entry.aliases.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                DetailSection(title = "玩家也叫", accent = accent) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        entry.aliases.forEach { alias ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Surface2)
                                    .border(0.8.dp, Line.copy(alpha = 0.06f), RoundedCornerShape(50))
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    alias,
                                    color = SubText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            DetailSection(title = "识别要点", accent = accent) {
                entry.points.forEach { point ->
                    BulletRow(text = point, accent = accent)
                }
            }

            if (entry.notes.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                DetailSection(title = "备注 / 易混点", accent = accent) {
                    entry.notes.forEach { note ->
                        BulletRow(text = note, accent = Muted)
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = 0.08f))
                    .border(0.8.dp, accent.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                    .padding(12.dp),
            ) {
                Column {
                    Text(
                        "接入谱面预览时",
                        color = statusColor(entry.detectability),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Black,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${entry.detectability.label}：${entry.detectability.hint}。",
                        color = SubText,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 17.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailSection(
    title: String,
    accent: Color,
    content: @Composable () -> Unit,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(width = 3.dp, height = 13.dp)
                    .clip(RoundedCornerShape(50))
                    .background(accent),
            )
            Spacer(Modifier.width(7.dp))
            Text(
                title,
                color = InkText,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Black,
            )
        }
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun BulletRow(text: String, accent: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .size(5.dp)
                .clip(CircleShape)
                .background(accent),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            color = SubText,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 18.sp,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StatusPill(detectability: MaimaiConfigDetectability) {
    val color = statusColor(detectability)
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(
            detectability.label,
            color = color,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
        )
    }
}

@Composable
private fun InfoPill(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(
            text,
            color = color,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun ConfigIconBox(
    category: MaimaiConfigCategory,
    size: androidx.compose.ui.unit.Dp,
    iconSize: androidx.compose.ui.unit.Dp,
) {
    val accent = categoryColor(category)
    val shape = RoundedCornerShape(size * 0.32f)
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(accent.copy(alpha = 0.12f))
            .border(BorderStroke(0.8.dp, accent.copy(alpha = 0.16f)), shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            categoryIcon(category),
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(iconSize),
        )
    }
}

private fun categoryColor(category: MaimaiConfigCategory): Color = when (category) {
    MaimaiConfigCategory.KEYBOARD -> Teal
    MaimaiConfigCategory.SLIDE -> Violet
    MaimaiConfigCategory.NAMED -> Orange
}

private fun categoryIcon(category: MaimaiConfigCategory): ImageVector = when (category) {
    MaimaiConfigCategory.KEYBOARD -> Icons.Rounded.TouchApp
    MaimaiConfigCategory.SLIDE -> Icons.Rounded.Star
    MaimaiConfigCategory.NAMED -> Icons.Rounded.AutoAwesome
}

private fun statusColor(detectability: MaimaiConfigDetectability): Color = when (detectability) {
    MaimaiConfigDetectability.STRUCTURE -> Teal
    MaimaiConfigDetectability.RULE -> Pink
    MaimaiConfigDetectability.TEMPLATE -> Orange
    MaimaiConfigDetectability.MANUAL -> Muted
}
