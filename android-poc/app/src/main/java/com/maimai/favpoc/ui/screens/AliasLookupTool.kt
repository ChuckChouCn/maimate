package com.maimai.favpoc.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maimai.favpoc.data.AliasFilter
import com.maimai.favpoc.data.AliasMatchKind
import com.maimai.favpoc.data.AliasSearchEngine
import com.maimai.favpoc.data.AliasSearchResult
import com.maimai.favpoc.data.MaiRepository
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.ui.components.EmptyState
import com.maimai.favpoc.ui.components.Jacket
import com.maimai.favpoc.ui.components.MaiCard
import com.maimai.favpoc.ui.components.MaiChip
import com.maimai.favpoc.ui.components.MaiGhostButton
import com.maimai.favpoc.ui.components.MaiIconButton
import com.maimai.favpoc.ui.components.MaiSearchBar
import com.maimai.favpoc.ui.components.SongChartSummaryRow
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Line
import com.maimai.favpoc.ui.theme.Muted
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.SubText
import com.maimai.favpoc.ui.theme.Surface2
import com.maimai.favpoc.ui.theme.Teal
import com.maimai.favpoc.ui.theme.Violet
import kotlinx.coroutines.launch

@Composable
fun AliasLookupTool(
    repo: MaiRepository,
    songs: List<Song>,
    onOpenSong: (Song) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var query by rememberSaveable { mutableStateOf("") }
    var filterName by rememberSaveable { mutableStateOf(AliasFilter.ALL.name) }
    var refreshing by remember { mutableStateOf(false) }

    val filter = AliasFilter.valueOf(filterName)
    val stats = remember(songs) { AliasSearchEngine.stats(songs) }
    val results = remember(songs, query, filter) {
        AliasSearchEngine.search(songs, query, filter)
    }

    fun copyAlias(alias: String) {
        clipboard.setText(AnnotatedString(alias))
        Toast.makeText(context, "已复制别名「$alias」", Toast.LENGTH_SHORT).show()
    }

    fun pickRandomAliasSong() {
        val pool = songs.filter { it.aliases.isNotEmpty() }
        val picked = pool.randomOrNull() ?: return
        query = picked.aliases.firstOrNull() ?: picked.title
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
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (refreshing) Pink.copy(alpha = 0.55f) else Pink)
                    .clickable(enabled = !refreshing) { refreshCatalog() }
                    .padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (refreshing) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(13.dp),
                    )
                } else {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = "更新别名库",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    if (refreshing) "更新中" else "更新别名",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }

        // Search & filter bar ---------------------------------------------
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            MaiSearchBar(
                value = query,
                onValueChange = { query = it },
                placeholder = "输别名反查原曲，或输歌名 / ID 查全部别名",
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AliasFilter.entries.forEach { item ->
                    MaiChip(
                        text = item.label,
                        active = filter == item,
                        onClick = { filterName = item.name },
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Violet.copy(alpha = 0.12f))
                        .clickable { pickRandomAliasSong() }
                        .padding(horizontal = 11.dp, vertical = 6.5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.Shuffle,
                        contentDescription = null,
                        tint = Violet,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "试试手气",
                        color = Violet,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (query.isBlank()) {
                        "共 ${results.size} 首（按别名数量排序，点击别名可复制）"
                    } else {
                        "找到 ${results.size} 首匹配曲目（点击别名可复制）"
                    },
                    color = Muted,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                if (query.isNotBlank()) {
                    Text(
                        "清空",
                        color = Pink,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { query = "" }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        // Results list ----------------------------------------------------
        if (results.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    title = "没有找到匹配的歌曲或别名",
                    desc = "试试更短的关键词，或点击右上角「更新别名」从落雪同步最新别名库。",
                    icon = Icons.Rounded.Search,
                    action = if (query.isNotBlank() || filter != AliasFilter.ALL) {
                        {
                            MaiGhostButton(
                                text = "清空搜索与筛选",
                                onClick = {
                                    query = ""
                                    filterName = AliasFilter.ALL.name
                                },
                            )
                        }
                    } else {
                        null
                    },
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(results, key = { it.song.id }) { entry ->
                    AliasSongCard(
                        entry = entry,
                        hasQuery = query.isNotBlank(),
                        onOpenSong = { onOpenSong(entry.song) },
                        onCopyAlias = ::copyAlias,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AliasSongCard(
    entry: AliasSearchResult,
    hasQuery: Boolean,
    onOpenSong: () -> Unit,
    onCopyAlias: (String) -> Unit,
) {
    val song = entry.song
    val matchedSet = remember(entry.matchedAliases) { entry.matchedAliases.toSet() }
    var expanded by remember(song.id) { mutableStateOf(false) }

    val displayAliases = if (expanded || song.aliases.size <= 10) {
        song.aliases
    } else {
        val prioritized = entry.matchedAliases + song.aliases.filterNot { it in matchedSet }
        prioritized.take(10)
    }

    MaiCard(
        onClick = onOpenSong,
        contentPadding = PaddingValues(13.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Jacket(song = song, modifier = Modifier.size(52.dp), corner = 12.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        song.title,
                        color = InkText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    val kindLabel = entry.matchKind.label
                    if (hasQuery && kindLabel != null) {
                        Spacer(Modifier.width(6.dp))
                        val isAliasHit = entry.matchKind in setOf(
                            AliasMatchKind.ALIAS_EXACT,
                            AliasMatchKind.ALIAS_PREFIX,
                            AliasMatchKind.ALIAS_CONTAINS,
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (isAliasHit) Pink.copy(alpha = 0.12f) else Teal.copy(alpha = 0.12f),
                                )
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            Text(
                                kindLabel,
                                color = if (isAliasHit) Pink else Teal,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "${song.artist.ifBlank { "未知曲师" }} · ID ${song.id}",
                    color = Muted,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(5.dp))
                SongChartSummaryRow(song = song, compact = true, showFitDs = false)
            }
        }

        Spacer(Modifier.height(10.dp))
        if (song.aliases.isEmpty()) {
            Text(
                "暂无社区别名",
                color = Muted,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                displayAliases.forEach { alias ->
                    val hit = alias in matchedSet
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (hit) Pink.copy(alpha = 0.13f) else Surface2)
                            .border(
                                BorderStroke(
                                    0.8.dp,
                                    if (hit) Pink.copy(alpha = 0.45f) else Line.copy(alpha = 0.07f),
                                ),
                                RoundedCornerShape(9.dp),
                            )
                            .clickable { onCopyAlias(alias) }
                            .padding(horizontal = 8.dp, vertical = 4.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            alias,
                            color = if (hit) Pink else InkText,
                            fontSize = 11.sp,
                            fontWeight = if (hit) FontWeight.ExtraBold else FontWeight.SemiBold,
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Rounded.ContentCopy,
                            contentDescription = "复制",
                            tint = if (hit) Pink.copy(alpha = 0.75f) else Muted,
                            modifier = Modifier.size(10.dp),
                        )
                    }
                }
                if (song.aliases.size > 10) {
                    Text(
                        if (expanded) "收起" else "+${song.aliases.size - 10} 更多",
                        color = SubText,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(Color.White)
                            .border(0.8.dp, Line.copy(alpha = 0.12f), RoundedCornerShape(9.dp))
                            .clickable { expanded = !expanded }
                            .padding(horizontal = 8.dp, vertical = 4.5.dp),
                    )
                }
            }
        }
    }
}
