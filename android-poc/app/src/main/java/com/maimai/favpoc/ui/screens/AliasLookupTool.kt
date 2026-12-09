package com.maimai.favpoc.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maimai.favpoc.data.AliasMatchKind
import com.maimai.favpoc.data.AliasSearchEngine
import com.maimai.favpoc.data.AliasSearchResult
import com.maimai.favpoc.data.MaiRepository
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.ui.components.EmptyState
import com.maimai.favpoc.ui.components.Jacket
import com.maimai.favpoc.ui.components.MaiCard
import com.maimai.favpoc.ui.components.MaiGhostButton
import com.maimai.favpoc.ui.components.MaiIconButton
import com.maimai.favpoc.ui.components.SongChartSummaryRow
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Line
import com.maimai.favpoc.ui.theme.Muted
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.PinkDeep
import com.maimai.favpoc.ui.theme.SubText
import com.maimai.favpoc.ui.theme.Surface2
import com.maimai.favpoc.ui.theme.SurfaceWhite
import com.maimai.favpoc.ui.theme.Teal
import com.maimai.favpoc.ui.theme.Violet
import kotlinx.coroutines.launch

private val ExampleQueries = listOf("茄子", "100日元", "QZKago Requiem")

@Composable
fun AliasLookupTool(
    repo: MaiRepository,
    songs: List<Song>,
    onOpenSong: (Song) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()

    var query by rememberSaveable { mutableStateOf("") }
    var selectedId by rememberSaveable { mutableStateOf<Int?>(null) }
    var refreshing by remember { mutableStateOf(false) }

    val stats = remember(songs) { AliasSearchEngine.stats(songs) }
    val results = remember(songs, query) {
        if (query.isBlank()) emptyList() else AliasSearchEngine.search(songs, query)
    }
    val selectedEntry = remember(results, selectedId) {
        if (results.size == 1) {
            results.first()
        } else {
            selectedId?.let { id -> results.firstOrNull { it.song.id == id } }
        }
    }

    fun updateQuery(value: String) {
        query = value
        selectedId = null
    }

    fun copyAlias(alias: String) {
        clipboard.setText(AnnotatedString(alias))
        Toast.makeText(context, "已复制别名「$alias」", Toast.LENGTH_SHORT).show()
    }

    fun pickRandomAliasSong(excludeId: Int? = null) {
        val pool = songs.filter { it.aliases.isNotEmpty() && it.id != excludeId }
        val picked = pool.randomOrNull() ?: return
        updateQuery(picked.aliases.randomOrNull() ?: picked.title)
        keyboard?.hide()
    }

    fun refreshCatalog() {
        if (refreshing) return
        refreshing = true
        scope.launch {
            val result = repo.refreshCatalog()
            refreshing = false
            result.fold(
                onSuccess = { count ->
                    Toast.makeText(context, "曲库与别名已更新：$count 首", Toast.LENGTH_SHORT).show()
                },
                onFailure = { err ->
                    Toast.makeText(context, err.message ?: "更新失败", Toast.LENGTH_LONG).show()
                },
            )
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
                    "歌曲别名查询",
                    color = InkText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    "已收录 ${stats.songsWithAliases}/${stats.totalSongs} 首 · ${stats.totalAliases} 条别名",
                    color = Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // One field for everything ----------------------------------------
        AliasSearchField(
            value = query,
            onValueChange = ::updateQuery,
            modifier = Modifier.padding(horizontal = 16.dp),
            onSubmit = { keyboard?.hide() },
        )
        Spacer(Modifier.height(12.dp))

        when {
            query.isBlank() -> AliasLanding(
                modifier = Modifier.weight(1f),
                refreshing = refreshing,
                onPickExample = ::updateQuery,
                onRandom = { pickRandomAliasSong() },
                onRefresh = ::refreshCatalog,
            )

            results.isEmpty() -> Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    title = "没有找到匹配的歌曲",
                    desc = "换个更短的关键词试试，别名、歌名、曲师和 ID 都可以。",
                    icon = Icons.Rounded.Search,
                    action = {
                        MaiGhostButton(
                            text = "清空搜索",
                            onClick = { updateQuery("") },
                        )
                    },
                )
            }

            selectedEntry != null -> AliasDetail(
                entry = selectedEntry,
                resultCount = results.size,
                onBackToResults = { selectedId = null },
                onOpenSong = { onOpenSong(selectedEntry.song) },
                onShuffle = { pickRandomAliasSong(selectedEntry.song.id) },
                onCopyAlias = ::copyAlias,
                modifier = Modifier.weight(1f),
            )

            else -> AliasResultList(
                results = results,
                onPick = { selectedId = it.song.id },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Search field
// ---------------------------------------------------------------------------

@Composable
private fun AliasSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    onSubmit: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(shape)
            .background(SurfaceWhite)
            .border(BorderStroke(0.8.dp, Line.copy(alpha = 0.08f)), shape)
            .padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.Search,
            contentDescription = null,
            tint = Pink,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (value.isEmpty()) {
                Text(
                    "输入别名、歌名、曲师或 ID",
                    color = Muted,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                cursorBrush = SolidColor(Pink),
                textStyle = TextStyle(
                    color = InkText,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable { onValueChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "清空",
                    tint = Muted,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Idle landing
// ---------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AliasLanding(
    modifier: Modifier,
    refreshing: Boolean,
    onPickExample: (String) -> Unit,
    onRandom: () -> Unit,
    onRefresh: () -> Unit,
) {
    val heroShape = RoundedCornerShape(22.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(heroShape)
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFFFFF0F7), Color(0xFFF2EDFF)),
                    ),
                )
                .border(BorderStroke(0.8.dp, Pink.copy(alpha = 0.10f)), heroShape)
                .padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(SurfaceWhite),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = null,
                        tint = Pink,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        "一条别名，也能找到原曲",
                        color = InkText,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Black,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "别名、歌名、曲师与 ID 都支持",
                        color = Muted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            Text(
                "试试这些关键词",
                color = SubText,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ExampleQueries.forEach { example ->
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(SurfaceWhite.copy(alpha = 0.86f))
                            .border(BorderStroke(0.8.dp, Pink.copy(alpha = 0.16f)), CircleShape)
                            .clickable { onPickExample(example) }
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                    ) {
                        Text(
                            "「$example」",
                            color = PinkDeep,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Violet.copy(alpha = 0.10f))
                .border(BorderStroke(0.8.dp, Violet.copy(alpha = 0.16f)), RoundedCornerShape(14.dp))
                .clickable { onRandom() },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.Shuffle,
                contentDescription = null,
                tint = Violet,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(7.dp))
            Text(
                "试试手气",
                color = Violet,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }

        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .clip(CircleShape)
                .clickable(enabled = !refreshing) { onRefresh() }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (refreshing) {
                CircularProgressIndicator(
                    color = Muted,
                    strokeWidth = 1.6.dp,
                    modifier = Modifier.size(12.dp),
                )
            } else {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = Muted,
                    modifier = Modifier.size(13.dp),
                )
            }
            Spacer(Modifier.width(5.dp))
            Text(
                if (refreshing) "正在同步别名库…" else "同步最新别名库",
                color = Muted,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        Spacer(Modifier.height(6.dp))
        Text(
            "别名由社区整理，可能包含梗名或谐音。",
            modifier = Modifier.fillMaxWidth(),
            color = Muted.copy(alpha = 0.75f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

// ---------------------------------------------------------------------------
// Multiple results
// ---------------------------------------------------------------------------

@Composable
private fun AliasResultList(
    results: List<AliasSearchResult>,
    onPick: (AliasSearchResult) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            "${results.size} 个匹配 · 选择一首查看别名",
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            color = Muted,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            items(results, key = { it.song.id }) { entry ->
                AliasResultRow(entry = entry, onClick = { onPick(entry) })
            }
        }
    }
}

@Composable
private fun AliasResultRow(
    entry: AliasSearchResult,
    onClick: () -> Unit,
) {
    val song = entry.song
    MaiCard(
        onClick = onClick,
        contentPadding = PaddingValues(11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Jacket(song = song, modifier = Modifier.size(46.dp), corner = 11.dp)
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        song.title,
                        color = InkText,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (entry.matchKind.label != null) {
                        Spacer(Modifier.width(6.dp))
                        MatchKindBadge(entry.matchKind)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "${song.artist.ifBlank { "未知曲师" }} · ID ${song.id}",
                    color = Muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (entry.matchedAliases.isNotEmpty()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "别名：" + entry.matchedAliases.take(2).joinToString(" · ") +
                            if (entry.matchedAliases.size > 2) " 等" else "",
                        color = Pink,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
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

// ---------------------------------------------------------------------------
// Single song detail
// ---------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AliasDetail(
    entry: AliasSearchResult,
    resultCount: Int,
    onBackToResults: () -> Unit,
    onOpenSong: () -> Unit,
    onShuffle: () -> Unit,
    onCopyAlias: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val song = entry.song
    val matchedSet = remember(entry.matchedAliases) { entry.matchedAliases.toSet() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 28.dp),
    ) {
        if (resultCount > 1) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { onBackToResults() }
                    .padding(vertical = 7.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    tint = SubText,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "返回 $resultCount 个匹配结果",
                    color = SubText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            Spacer(Modifier.height(6.dp))
        } else {
            Spacer(Modifier.height(2.dp))
        }

        MaiCard(
            onClick = onOpenSong,
            contentPadding = PaddingValues(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Jacket(song = song, modifier = Modifier.size(78.dp), corner = 16.dp)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        song.title,
                        color = InkText,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        song.artist.ifBlank { "未知曲师" },
                        color = Muted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "ID ${song.id}",
                            color = SubText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        if (entry.matchKind.label != null) {
                            Spacer(Modifier.width(6.dp))
                            MatchKindBadge(entry.matchKind)
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    SongChartSummaryRow(song = song, compact = true, showFitDs = false)
                }
            }

            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Line.copy(alpha = 0.08f)),
            )
            Spacer(Modifier.height(14.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "社区别名",
                    color = SubText,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp,
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Pink.copy(alpha = 0.10f))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        "${song.aliases.size}",
                        color = Pink,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Black,
                    )
                }
                Spacer(Modifier.weight(1f))
                if (song.aliases.isNotEmpty()) {
                    Text(
                        "点击复制",
                        color = Muted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))

            if (song.aliases.isEmpty()) {
                Text(
                    "这首歌还没有收录社区别名。",
                    color = Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    song.aliases.forEach { alias ->
                        AliasChip(
                            alias = alias,
                            highlighted = alias in matchedSet,
                            onClick = { onCopyAlias(alias) },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        MaiGhostButton(
            text = "换一首",
            icon = Icons.Rounded.Shuffle,
            onClick = onShuffle,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "别名由社区整理，可能包含梗名或谐音。",
            modifier = Modifier.fillMaxWidth(),
            color = Muted.copy(alpha = 0.75f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun AliasChip(
    alias: String,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(if (highlighted) Pink.copy(alpha = 0.13f) else Surface2)
            .border(
                BorderStroke(
                    0.8.dp,
                    if (highlighted) Pink.copy(alpha = 0.45f) else Line.copy(alpha = 0.07f),
                ),
                shape,
            )
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            alias,
            color = if (highlighted) Pink else InkText,
            fontSize = 11.5.sp,
            fontWeight = if (highlighted) FontWeight.ExtraBold else FontWeight.SemiBold,
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            Icons.Rounded.ContentCopy,
            contentDescription = "复制",
            tint = if (highlighted) Pink.copy(alpha = 0.72f) else Muted,
            modifier = Modifier.size(10.dp),
        )
    }
}

@Composable
private fun MatchKindBadge(kind: AliasMatchKind) {
    val label = kind.label ?: return
    val isAliasHit = kind == AliasMatchKind.ALIAS_EXACT ||
        kind == AliasMatchKind.ALIAS_PREFIX ||
        kind == AliasMatchKind.ALIAS_CONTAINS
    val tint = if (isAliasHit) Pink else Teal
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.10f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            label,
            color = tint,
            fontSize = 9.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
        )
    }
}
