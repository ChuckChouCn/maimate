package com.maimai.favpoc.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maimai.favpoc.data.ChartOption
import com.maimai.favpoc.data.hasNewChart
import com.maimai.favpoc.data.ChartType
import com.maimai.favpoc.data.ProberRow
import com.maimai.favpoc.data.ScoreRow
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.data.chartOptions
import com.maimai.favpoc.data.matchesCharter
import com.maimai.favpoc.data.matchesMetaQuery
import com.maimai.favpoc.data.scoreKey
import com.maimai.favpoc.data.shortVersionLabel
import com.maimai.favpoc.ui.components.EmptyState
import com.maimai.favpoc.ui.components.Jacket
import com.maimai.favpoc.ui.components.MaiChip
import com.maimai.favpoc.ui.components.MaiGhostButton
import com.maimai.favpoc.ui.components.MaiIconButton
import com.maimai.favpoc.ui.components.MaiPrimaryButton
import com.maimai.favpoc.ui.components.MaiSearchBar
import com.maimai.favpoc.ui.components.MaiSheet
import com.maimai.favpoc.ui.components.SongChartSummaryRow
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Line
import com.maimai.favpoc.ui.theme.Muted
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.SubText
import com.maimai.favpoc.ui.theme.Surface2
import com.maimai.favpoc.ui.theme.SurfaceWhite
import java.util.Locale
import kotlin.math.round

private enum class TypeFilter(val label: String) {
    ALL("全部"), SD("标准"), DX("DX")
}

private enum class LibrarySort(val label: String, val defaultDesc: Boolean) {
    DS("定数", true),
    FIT_DS("拟合定数", true),
    TITLE("曲名", false),
    ID("ID", false),
    BPM("BPM", true),
}

private data class DsPreset(val label: String, val min: Double?, val max: Double?)

private val DS_PRESETS = listOf(
    DsPreset("不限", null, null),
    DsPreset("11", 11.0, 11.5),
    DsPreset("11+", 11.6, 11.9),
    DsPreset("12", 12.0, 12.5),
    DsPreset("12+", 12.6, 12.9),
    DsPreset("13", 13.0, 13.5),
    DsPreset("13+", 13.6, 13.9),
    DsPreset("14", 14.0, 14.5),
    DsPreset("14+", 14.6, 14.9),
    DsPreset("15", 15.0, 15.0),
)

private val VERSION_ORDER = listOf(
    "舞萌DX 2027",
    "舞萌DX 2026",
    "舞萌DX 2025",
    "舞萌DX 2024",
    "舞萌DX 2023",
    "舞萌DX 2022",
    "舞萌DX 2021",
    "舞萌DX",
    "FiNALE",
    "MiLK PLUS",
    "MiLK",
    "MURASAKi PLUS",
    "MURASAKi",
    "PiNK PLUS",
    "PiNK",
    "ORANGE PLUS",
    "ORANGE",
    "GreeN PLUS",
    "GreeN",
    "maimai PLUS",
    "maimai",
)

private val GENRE_ORDER = listOf(
    "舞萌",
    "流行&动漫",
    "东方Project",
    "niconico & VOCALOID",
    "音击&中二节奏",
    "其他游戏",
)

private fun roundDs(value: Double): Double = (round(value * 10.0) / 10.0).coerceIn(1.0, 15.0)

private fun formatDsBound(value: Double): String = String.format(Locale.US, "%.1f", value)

@Composable
fun LibraryScreen(
    songs: List<Song>,
    scores: List<ScoreRow>,
    prober: ProberRow?,
    onOpenSong: (Song, ChartType?) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var typeFilterName by rememberSaveable { mutableStateOf(TypeFilter.ALL.name) }
    var minDs by rememberSaveable { mutableStateOf<Double?>(null) }
    var maxDs by rememberSaveable { mutableStateOf<Double?>(null) }
    var selectedVersionsRaw by rememberSaveable { mutableStateOf("") }
    var selectedGenresRaw by rememberSaveable { mutableStateOf("") }
    val selectedVersions = remember(selectedVersionsRaw) {
        if (selectedVersionsRaw.isEmpty()) emptyList() else selectedVersionsRaw.split('\u0001')
    }
    val selectedGenres = remember(selectedGenresRaw) {
        if (selectedGenresRaw.isEmpty()) emptyList() else selectedGenresRaw.split('\u0001')
    }
    fun setVersions(list: List<String>) {
        selectedVersionsRaw = list.joinToString("\u0001")
    }
    fun setGenres(list: List<String>) {
        selectedGenresRaw = list.joinToString("\u0001")
    }
    var onlyNew by rememberSaveable { mutableStateOf(false) }
    var onlyUnachieved by rememberSaveable { mutableStateOf(false) }
    var sortName by rememberSaveable { mutableStateOf(LibrarySort.DS.name) }
    var sortDesc by rememberSaveable { mutableStateOf(true) }
    var filterSheetOpen by rememberSaveable { mutableStateOf(false) }
    var sortMenuOpen by remember { mutableStateOf(false) }

    val typeFilter = TypeFilter.valueOf(typeFilterName)
    val sortMode = LibrarySort.valueOf(sortName)
    val scoreMap = remember(scores) { scores.associateBy { it.key } }

    val totalEntryCount = remember(songs) {
        songs.sumOf { song -> ChartType.entries.count { song.chartsOf(it).isNotEmpty() } }
    }

    val availableVersions = remember(songs) {
        val raw = songs.flatMap { it.chartVersions() }.filter { it.isNotBlank() }.distinct()
        val rank = VERSION_ORDER.withIndex().associate { it.value to it.index }
        // 曲库里出现还没写进 VERSION_ORDER 的新版本时，排在最前面（最新）。
        raw.sortedWith(compareBy<String> { rank[it] ?: -1 }.thenBy { it })
    }
    val availableGenres = remember(songs) {
        val raw = songs.map { it.genre }.filter { it.isNotBlank() }.distinct()
        val rank = GENRE_ORDER.withIndex().associate { it.value to it.index }
        raw.sortedWith(compareBy<String> { rank[it] ?: Int.MAX_VALUE }.thenBy { it })
    }

    val activeFilterCount = remember(
        typeFilter,
        minDs,
        maxDs,
        selectedVersions,
        selectedGenres,
        onlyNew,
        onlyUnachieved,
    ) {
        var count = 0
        if (typeFilter != TypeFilter.ALL) count++
        if (minDs != null || maxDs != null) count++
        if (selectedVersions.isNotEmpty()) count++
        if (selectedGenres.isNotEmpty()) count++
        if (onlyNew) count++
        if (onlyUnachieved) count++
        count
    }

    fun resetFilters() {
        typeFilterName = TypeFilter.ALL.name
        minDs = null
        maxDs = null
        setVersions(emptyList())
        setGenres(emptyList())
        onlyNew = false
        onlyUnachieved = false
    }

    fun matchingCharts(song: Song, type: ChartType): List<ChartOption> {
        var result = chartOptions(song).filter { it.type == type }
        if (minDs != null || maxDs != null) {
            val lo = minDs ?: 0.0
            val hi = maxDs ?: 99.0
            result = result.filter { it.ds in (lo - 0.001)..(hi + 0.001) }
        }
        if (selectedVersions.isNotEmpty()) {
            val versionSet = selectedVersions.toSet()
            result = result.filter { it.version in versionSet }
        }
        if (onlyNew) result = result.filter { it.isNew }
        return result
    }

    val filtered = remember(
        songs,
        query,
        typeFilter,
        minDs,
        maxDs,
        selectedVersions,
        selectedGenres,
        onlyNew,
        onlyUnachieved,
        sortMode,
        sortDesc,
        scoreMap,
        prober,
    ) {
        val q = query.trim().lowercase()
        val genreSet = selectedGenres.toSet()
        val types = when (typeFilter) {
            TypeFilter.ALL -> listOf(ChartType.SD, ChartType.DX)
            TypeFilter.SD -> listOf(ChartType.SD)
            TypeFilter.DX -> listOf(ChartType.DX)
        }

        val matched = ArrayList<LibraryEntry>()
        for (song in songs) {
            if (genreSet.isNotEmpty() && song.genre !in genreSet) continue
            val matchesSongMeta = song.matchesMetaQuery(q)

            for (type in types) {
                if (song.chartsOf(type).isEmpty()) continue
                val candidates = matchingCharts(song, type)
                if (candidates.isEmpty()) continue

                val matchesCharter = candidates.any { matchesCharter(it.charter, q) }
                if (!matchesSongMeta && !matchesCharter) continue

                if (onlyUnachieved) {
                    val allDone = candidates.all { option ->
                        val score = scoreMap[scoreKey(song.id, option.type, option.levelIndex)]
                        score != null && score.achievements >= 100.5
                    }
                    if (allDone) continue
                }
                matched.add(LibraryEntry(song, type, candidates))
            }
        }

        fun sortDs(entry: LibraryEntry): Double =
            entry.charts.maxOfOrNull { it.ds } ?: 0.0

        fun sortFitDs(entry: LibraryEntry): Double =
            entry.charts.maxOfOrNull { it.fitDs ?: it.ds } ?: 0.0

        when (sortMode) {
            LibrarySort.DS -> {
                if (sortDesc) {
                    matched.sortedWith(
                        compareByDescending<LibraryEntry> { sortDs(it) }
                            .thenBy { it.song.id }
                            .thenBy { it.chartType },
                    )
                } else {
                    matched.sortedWith(
                        compareBy<LibraryEntry> { sortDs(it) }
                            .thenBy { it.song.id }
                            .thenBy { it.chartType },
                    )
                }
            }
            LibrarySort.FIT_DS -> {
                if (sortDesc) {
                    matched.sortedWith(
                        compareByDescending<LibraryEntry> { sortFitDs(it) }
                            .thenBy { it.song.id }
                            .thenBy { it.chartType },
                    )
                } else {
                    matched.sortedWith(
                        compareBy<LibraryEntry> { sortFitDs(it) }
                            .thenBy { it.song.id }
                            .thenBy { it.chartType },
                    )
                }
            }
            LibrarySort.TITLE -> {
                val cmp = compareBy<LibraryEntry>({ it.song.title.lowercase() }, { it.song.id }, { it.chartType })
                if (sortDesc) matched.sortedWith(cmp.reversed()) else matched.sortedWith(cmp)
            }
            LibrarySort.ID -> {
                if (sortDesc) {
                    matched.sortedWith(compareByDescending<LibraryEntry> { it.song.id }.thenBy { it.chartType })
                } else {
                    matched.sortedWith(compareBy<LibraryEntry> { it.song.id }.thenBy { it.chartType })
                }
            }
            LibrarySort.BPM -> {
                if (sortDesc) {
                    matched.sortedWith(
                        compareByDescending<LibraryEntry> { it.song.bpm }
                            .thenBy { it.song.id }
                            .thenBy { it.chartType },
                    )
                } else {
                    matched.sortedWith(
                        compareBy<LibraryEntry> { it.song.bpm }
                            .thenBy { it.song.id }
                            .thenBy { it.chartType },
                    )
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "曲库",
                    color = InkText,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.3).sp,
                    modifier = Modifier.weight(1f),
                )
                Box {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(SurfaceWhite)
                            .border(0.8.dp, Line.copy(alpha = 0.08f), CircleShape)
                            .clickable { sortMenuOpen = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.SwapVert,
                            contentDescription = "排序方式",
                            tint = Pink,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "${sortMode.label} ${if (sortDesc) "↓" else "↑"}",
                            color = InkText,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Icon(
                            Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = Muted,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuOpen,
                        onDismissRequest = { sortMenuOpen = false },
                        modifier = Modifier.background(SurfaceWhite),
                    ) {
                        LibrarySort.entries.forEach { option ->
                            val active = option == sortMode
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            option.label,
                                            color = if (active) Pink else InkText,
                                            fontSize = 13.sp,
                                            fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (active) {
                                            Spacer(Modifier.width(12.dp))
                                            Text(
                                                if (sortDesc) "降序 ↓" else "升序 ↑",
                                                color = Pink,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    sortMenuOpen = false
                                    if (option == sortMode) {
                                        sortDesc = !sortDesc
                                    } else {
                                        sortName = option.name
                                        sortDesc = option.defaultDesc
                                    }
                                },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            MaiSearchBar(
                value = query,
                onValueChange = { query = it },
                placeholder = "搜索歌名，别名，谱师",
                trailing = {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (activeFilterCount > 0) Pink.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable { filterSheetOpen = true }
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = "打开筛选",
                            tint = if (activeFilterCount > 0) Pink else Muted,
                            modifier = Modifier.size(17.dp),
                        )
                        if (activeFilterCount > 0) {
                            Spacer(Modifier.width(3.dp))
                            Text(
                                "$activeFilterCount",
                                color = Pink,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Black,
                            )
                        }
                    }
                },
            )

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TypeFilter.entries.forEach { value ->
                    MaiChip(
                        text = value.label,
                        active = typeFilter == value,
                        onClick = { typeFilterName = value.name },
                    )
                }
            }

            if (filtered.size != totalEntryCount || activeFilterCount > 0 || query.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "已筛出 ${filtered.size} 首",
                        color = Muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    if (activeFilterCount > 0 || query.isNotBlank()) {
                        Text(
                            "清空筛选",
                            color = Pink,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    query = ""
                                    resetFilters()
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(9.dp))
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                EmptyState(
                    title = "没有匹配的曲目",
                    desc = "换个关键词，或调整难度范围、版本与种类筛选。",
                    icon = Icons.Rounded.Search,
                    action = if (activeFilterCount > 0 || query.isNotBlank()) {
                        {
                            MaiGhostButton(
                                text = "重置筛选条件",
                                onClick = {
                                    query = ""
                                    resetFilters()
                                },
                            )
                        }
                    } else {
                        null
                    },
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.8.dp)
                    .background(Line.copy(alpha = 0.08f)),
            )
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(SurfaceWhite),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                items(filtered, key = { "${it.song.id}_${it.chartType.name}" }) { entry ->
                    LibraryRow(
                        song = entry.song,
                        chartType = entry.chartType,
                        onClick = { onOpenSong(entry.song, entry.chartType) },
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 84.dp, end = 16.dp)
                            .height(0.6.dp)
                            .background(Line.copy(alpha = 0.07f)),
                    )
                }
            }
        }
    }

    if (filterSheetOpen) {
        LibraryFilterSheet(
            typeFilter = typeFilter,
            onTypeChange = { typeFilterName = it.name },
            minDs = minDs,
            maxDs = maxDs,
            onDsRangeChange = { lo, hi ->
                minDs = lo
                maxDs = hi
            },
            availableGenres = availableGenres,
            selectedGenres = selectedGenres,
            onToggleGenre = { genre ->
                setGenres(if (genre in selectedGenres) selectedGenres - genre else selectedGenres + genre)
            },
            onClearGenres = { setGenres(emptyList()) },
            availableVersions = availableVersions,
            selectedVersions = selectedVersions,
            onToggleVersion = { version ->
                setVersions(if (version in selectedVersions) selectedVersions - version else selectedVersions + version)
            },
            onClearVersions = { setVersions(emptyList()) },
            onlyNew = onlyNew,
            onToggleNew = { onlyNew = !onlyNew },
            proberAvailable = prober != null,
            onlyUnachieved = onlyUnachieved,
            onToggleUnachieved = { onlyUnachieved = !onlyUnachieved },
            sortMode = sortMode,
            sortDesc = sortDesc,
            onSortChange = { option ->
                if (option == sortMode) {
                    sortDesc = !sortDesc
                } else {
                    sortName = option.name
                    sortDesc = option.defaultDesc
                }
            },
            onToggleSortDir = { sortDesc = !sortDesc },
            resultCount = filtered.size,
            onReset = ::resetFilters,
            onDismiss = { filterSheetOpen = false },
        )
    }
}

private data class LibraryEntry(
    val song: Song,
    val chartType: ChartType,
    val charts: List<ChartOption>,
)

@Composable
private fun LibraryRow(
    song: Song,
    chartType: ChartType,
    onClick: () -> Unit,
) {
    val version = song.chartVersion(chartType)
    val versionLabel = if (version.isNotBlank()) shortVersionLabel(version) else ""
    val hasNewChartInType = hasNewChart(song, chartType)
    val summaryTypeFilter = chartType
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Jacket(song = song, modifier = Modifier.size(56.dp), corner = 12.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                song.title,
                color = InkText,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                buildString {
                    append(song.artist.ifBlank { "未知歌手" })
                    if (versionLabel.isNotBlank()) append(" · $versionLabel")
                    if (hasNewChartInType) append(" · 新曲")
                },
                color = Muted,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(5.dp))
            SongChartSummaryRow(
                song = song,
                compact = true,
                typeFilter = summaryTypeFilter,
                showFitDs = false,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            String.format(Locale.US, "%d", song.id),
            color = SubText.copy(alpha = 0.8f),
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryFilterSheet(
    typeFilter: TypeFilter,
    onTypeChange: (TypeFilter) -> Unit,
    minDs: Double?,
    maxDs: Double?,
    onDsRangeChange: (Double?, Double?) -> Unit,
    availableGenres: List<String>,
    selectedGenres: List<String>,
    onToggleGenre: (String) -> Unit,
    onClearGenres: () -> Unit,
    availableVersions: List<String>,
    selectedVersions: List<String>,
    onToggleVersion: (String) -> Unit,
    onClearVersions: () -> Unit,
    onlyNew: Boolean,
    onToggleNew: () -> Unit,
    proberAvailable: Boolean,
    onlyUnachieved: Boolean,
    onToggleUnachieved: () -> Unit,
    sortMode: LibrarySort,
    sortDesc: Boolean,
    onSortChange: (LibrarySort) -> Unit,
    onToggleSortDir: () -> Unit,
    resultCount: Int,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    MaiSheet(onDismiss = onDismiss, fullHeight = true) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("筛选与排序", color = InkText, fontSize = 19.sp, fontWeight = FontWeight.Black)
                Text("支持按定数区间、版本、种类与多维排序", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
            MaiIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "关闭",
                modifier = Modifier.size(34.dp),
                onClick = onDismiss,
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Sort ---------------------------------------------------------
            FilterSection(
                title = "排序方式",
                trailing = {
                    MaiChip(
                        text = if (sortDesc) "降序 ↓" else "升序 ↑",
                        active = true,
                        onClick = onToggleSortDir,
                    )
                },
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    LibrarySort.entries.forEach { option ->
                        val active = option == sortMode
                        MaiChip(
                            text = if (active) "${option.label} ${if (sortDesc) "↓" else "↑"}" else option.label,
                            active = active,
                            onClick = { onSortChange(option) },
                        )
                    }
                }
            }

            // Chart type & flags -------------------------------------------
            FilterSection(title = "谱面类型与状态") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    TypeFilter.entries.forEach { value ->
                        MaiChip(
                            text = value.label,
                            active = typeFilter == value,
                            onClick = { onTypeChange(value) },
                        )
                    }
                    MaiChip(
                        text = "仅新曲",
                        active = onlyNew,
                        onClick = onToggleNew,
                    )
                    if (proberAvailable) {
                        MaiChip(
                            text = "未 SSS+",
                            active = onlyUnachieved,
                            onClick = onToggleUnachieved,
                        )
                    }
                }
            }

            // Difficulty / DS range ----------------------------------------
            val rangeSummary = when {
                minDs == null && maxDs == null -> "不限"
                minDs != null && maxDs != null && minDs == maxDs -> formatDsBound(minDs)
                minDs != null && maxDs != null -> "${formatDsBound(minDs)} ~ ${formatDsBound(maxDs)}"
                minDs != null -> "≥ ${formatDsBound(minDs)}"
                else -> "≤ ${formatDsBound(maxDs!!)}"
            }
            FilterSection(
                title = "定数范围",
                trailing = {
                    Text(
                        rangeSummary,
                        color = if (minDs != null || maxDs != null) Pink else Muted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                },
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    DS_PRESETS.forEach { preset ->
                        val active = minDs == preset.min && maxDs == preset.max
                        MaiChip(
                            text = preset.label,
                            active = active,
                            onClick = { onDsRangeChange(preset.min, preset.max) },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DsStepperBox(
                        label = "最低定数",
                        value = minDs,
                        modifier = Modifier.weight(1f),
                        onStep = { delta ->
                            val base = minDs ?: minOf(12.0, maxDs ?: 12.0)
                            val next = roundDs(base + delta)
                            val newMax = if (maxDs != null && next > maxDs) next else maxDs
                            onDsRangeChange(next, newMax)
                        },
                        onClear = { onDsRangeChange(null, maxDs) },
                    )
                    Text("—", color = Muted, fontWeight = FontWeight.Bold)
                    DsStepperBox(
                        label = "最高定数",
                        value = maxDs,
                        modifier = Modifier.weight(1f),
                        onStep = { delta ->
                            val base = maxDs ?: maxOf(14.0, minDs ?: 14.0)
                            val next = roundDs(base + delta)
                            val newMin = if (minDs != null && next < minDs) next else minDs
                            onDsRangeChange(newMin, next)
                        },
                        onClear = { onDsRangeChange(minDs, null) },
                    )
                }
            }

            // Genres -------------------------------------------------------
            if (availableGenres.isNotEmpty()) {
                FilterSection(
                    title = "歌曲种类",
                    trailing = if (selectedGenres.isNotEmpty()) {
                        {
                            Text(
                                "已选 ${selectedGenres.size}",
                                color = Pink,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    } else {
                        null
                    },
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        MaiChip(
                            text = "全部种类",
                            active = selectedGenres.isEmpty(),
                            onClick = onClearGenres,
                        )
                        availableGenres.forEach { genre ->
                            MaiChip(
                                text = genre,
                                active = genre in selectedGenres,
                                onClick = { onToggleGenre(genre) },
                            )
                        }
                    }
                }
            }

            // Versions -----------------------------------------------------
            if (availableVersions.isNotEmpty()) {
                FilterSection(
                    title = "所属版本",
                    trailing = if (selectedVersions.isNotEmpty()) {
                        {
                            Text(
                                "已选 ${selectedVersions.size}",
                                color = Pink,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    } else {
                        null
                    },
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        MaiChip(
                            text = "全部版本",
                            active = selectedVersions.isEmpty(),
                            onClick = onClearVersions,
                        )
                        availableVersions.forEach { version ->
                            MaiChip(
                                text = shortVersionLabel(version),
                                active = version in selectedVersions,
                                onClick = { onToggleVersion(version) },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
        }

        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MaiGhostButton(
                text = "重置",
                modifier = Modifier.weight(1f),
                onClick = onReset,
            )
            MaiPrimaryButton(
                text = "查看 $resultCount 首",
                modifier = Modifier.weight(1.6f),
                onClick = onDismiss,
            )
        }
    }
}

@Composable
private fun FilterSection(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Surface2)
            .padding(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                color = SubText,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f),
            )
            trailing?.invoke()
        }
        Spacer(Modifier.height(9.dp))
        content()
    }
}

@Composable
private fun DsStepperBox(
    label: String,
    value: Double?,
    modifier: Modifier = Modifier,
    onStep: (Double) -> Unit,
    onClear: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
            .border(BorderStroke(0.8.dp, Line.copy(alpha = 0.1f)), RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                color = Muted,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (value != null) {
                Text(
                    "清除",
                    color = Pink,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable(onClick = onClear),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Surface2)
                    .clickable { onStep(if (value == null) 0.0 else -0.1) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = "减 0.1", tint = InkText, modifier = Modifier.size(14.dp))
            }
            Text(
                text = value?.let(::formatDsBound) ?: "不限",
                color = if (value != null) InkText else Muted,
                fontSize = if (value != null) 13.sp else 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Surface2)
                    .clickable { onStep(if (value == null) 0.0 else 0.1) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "加 0.1", tint = InkText, modifier = Modifier.size(14.dp))
            }
        }
    }
}
