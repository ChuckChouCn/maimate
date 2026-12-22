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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.maimai.favpoc.data.CollectibleAvailability
import com.maimai.favpoc.data.CollectibleAvailabilityFilter
import com.maimai.favpoc.data.CollectibleCatalog
import com.maimai.favpoc.data.CollectibleEntityType
import com.maimai.favpoc.data.CollectibleItem
import com.maimai.favpoc.data.CollectibleKind
import com.maimai.favpoc.data.CollectibleSort
import com.maimai.favpoc.data.CollectibleSource
import com.maimai.favpoc.data.CollectibleSourceBook
import com.maimai.favpoc.data.CollectibleSourceRef
import com.maimai.favpoc.data.CollectibleSourceStore
import com.maimai.favpoc.data.CollectibleStore
import com.maimai.favpoc.data.MaiAssets
import com.maimai.favpoc.data.ProberRow
import com.maimai.favpoc.data.SourceArea
import com.maimai.favpoc.data.SourcePartner
import com.maimai.favpoc.ui.components.EmptyState
import com.maimai.favpoc.ui.components.MaiCard
import com.maimai.favpoc.ui.components.MaiChip
import com.maimai.favpoc.ui.components.MaiGhostButton
import com.maimai.favpoc.ui.components.MaiIconButton
import com.maimai.favpoc.ui.components.MaiSearchBar
import com.maimai.favpoc.ui.components.MaiSheet
import com.maimai.favpoc.ui.components.formatDate
import com.maimai.favpoc.ui.theme.AmberBg
import com.maimai.favpoc.ui.theme.AmberText
import com.maimai.favpoc.ui.theme.Danger
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Lime
import com.maimai.favpoc.ui.theme.Line
import com.maimai.favpoc.ui.theme.Muted
import com.maimai.favpoc.ui.theme.Orange
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.PinkDeep
import com.maimai.favpoc.ui.theme.SubText
import com.maimai.favpoc.ui.theme.Surface2
import com.maimai.favpoc.ui.theme.SurfaceWhite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CollectibleGalleryTool(
    prober: ProberRow?,
    onBack: () -> Unit,
) {
    val appContext = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()

    var catalog by remember { mutableStateOf<CollectibleCatalog?>(null) }
    var sourceBook by remember { mutableStateOf<CollectibleSourceBook?>(null) }
    var kindName by rememberSaveable { mutableStateOf(CollectibleKind.ICON.name) }
    var query by rememberSaveable { mutableStateOf("") }
    var genre by rememberSaveable { mutableStateOf("") }
    var sortName by rememberSaveable { mutableStateOf(CollectibleSort.ID.name) }
    var availabilityFilterName by rememberSaveable {
        mutableStateOf(CollectibleAvailabilityFilter.ALL.name)
    }
    var selectedId by rememberSaveable { mutableStateOf<Int?>(null) }
    var entityRef by remember { mutableStateOf<CollectibleSourceRef?>(null) }
    var genreSheetOpen by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            CollectibleStore.load(appContext) to CollectibleSourceStore.load(appContext)
        }
        catalog = loaded.first
        sourceBook = loaded.second
    }

    fun refreshCatalog() {
        if (refreshing) return
        refreshing = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val updated = CollectibleStore.refresh()
                    CollectibleStore.save(appContext, updated)
                    updated
                }
            }
            refreshing = false
            result.onSuccess { updated ->
                catalog = updated
                Toast.makeText(
                    appContext,
                    "收藏品已更新：${updated.totalCount} 个",
                    Toast.LENGTH_SHORT,
                ).show()
            }.onFailure { err ->
                Toast.makeText(
                    appContext,
                    err.message ?: "收藏品更新失败",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    val kind = CollectibleKind.entries.firstOrNull { it.name == kindName } ?: CollectibleKind.ICON
    val sort = CollectibleSort.entries.firstOrNull { it.name == sortName } ?: CollectibleSort.ID
    val availabilityFilter = CollectibleAvailabilityFilter.entries
        .firstOrNull { it.name == availabilityFilterName } ?: CollectibleAvailabilityFilter.ALL
    val currentCatalog = catalog
    val currentSources = sourceBook
    val baseResults = remember(currentCatalog, kind, query, genre, sort) {
        currentCatalog?.search(kind, query, genre, sort).orEmpty()
    }
    val results = remember(baseResults, currentSources, kind, availabilityFilter) {
        val book = currentSources
        if (book == null) {
            if (availabilityFilter == CollectibleAvailabilityFilter.ALL) baseResults else emptyList()
        } else {
            book.filter(baseResults, kind, availabilityFilter)
        }
    }
    val genres = remember(currentCatalog, kind) {
        currentCatalog?.genres(kind).orEmpty()
    }
    val selectedItem = remember(currentCatalog, kind, selectedId) {
        selectedId?.let { id -> currentCatalog?.items(kind)?.firstOrNull { it.id == id } }
    }
    val selectedSource = remember(selectedItem, currentSources, kind) {
        selectedItem?.let { currentSources?.sourceFor(kind, it.id) }
    }
    val ownedId = when (kind) {
        CollectibleKind.ICON -> prober?.iconId
        CollectibleKind.PLATE -> prober?.plateId
        CollectibleKind.FRAME -> prober?.frameId
    }
    val gridState = rememberLazyGridState()

    LaunchedEffect(kind, query, genre, sort, availabilityFilter, currentCatalog) {
        if (gridState.firstVisibleItemIndex > 0) gridState.scrollToItem(0)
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
                    "收藏品大全",
                    color = InkText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    if (currentCatalog != null) {
                        "头像 ${currentCatalog.icons.size} · 姓名框 ${currentCatalog.plates.size} · 背景 ${currentCatalog.frames.size}"
                    } else {
                        "正在读取收藏品…"
                    },
                    color = Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (refreshing) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(SurfaceWhite),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = Pink,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                    )
                }
            } else {
                MaiIconButton(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = "更新收藏品",
                    onClick = ::refreshCatalog,
                )
            }
        }

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            MaiSearchBar(
                value = query,
                onValueChange = { query = it },
                placeholder = "搜名称、描述、系列或 ID",
            )
            Spacer(Modifier.height(9.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CollectibleKind.entries.forEach { entry ->
                    MaiChip(
                        text = "${entry.label} ${currentCatalog?.items(entry)?.size ?: 0}",
                        active = kind == entry,
                        onClick = {
                            if (kind != entry) {
                                kindName = entry.name
                                genre = ""
                                selectedId = null
                                entityRef = null
                            }
                        },
                    )
                }
            }
            Spacer(Modifier.height(9.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CollectibleAvailabilityFilter.entries.forEach { entry ->
                    MaiChip(
                        text = entry.label,
                        active = availabilityFilter == entry,
                        onClick = { availabilityFilterName = entry.name },
                    )
                }
            }
            Spacer(Modifier.height(9.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                GenreFilterButton(
                    text = if (genre.isBlank()) "系列：全部" else "系列：$genre",
                    active = genre.isNotBlank(),
                    onClick = { genreSheetOpen = true },
                )
                Spacer(Modifier.weight(1f))
                CollectibleSort.entries.forEach { entry ->
                    MaiChip(
                        text = entry.label,
                        active = sort == entry,
                        onClick = { sortName = entry.name },
                    )
                }
            }
            Spacer(Modifier.height(9.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (query.isNotBlank() || genre.isNotBlank() ||
                        availabilityFilter != CollectibleAvailabilityFilter.ALL
                    ) {
                        "找到 ${results.size} 个"
                    } else {
                        "共 ${currentCatalog?.items(kind)?.size ?: 0} 个"
                    },
                    color = SubText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.weight(1f))
                val updated = currentCatalog?.updatedAt
                if (!updated.isNullOrBlank()) {
                    Text(
                        "更新于 ${formatDate(updated)}",
                        color = Muted,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        when {
            currentCatalog == null -> Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    title = "正在读取收藏品",
                    desc = "正在加载内置收藏品图鉴，请稍候。",
                    icon = Icons.Rounded.CollectionsBookmark,
                )
            }

            currentCatalog.isEmpty -> Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    title = "暂无收藏品数据",
                    desc = "内置图鉴为空，可尝试联网从落雪更新。",
                    icon = Icons.Rounded.CollectionsBookmark,
                    action = {
                        MaiGhostButton(
                            text = "从落雪更新",
                            icon = Icons.Rounded.Refresh,
                            onClick = ::refreshCatalog,
                            modifier = Modifier.width(170.dp),
                        )
                    },
                )
            }

            results.isEmpty() -> Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    title = "没有找到收藏品",
                    desc = "换个更短的关键词，或清空系列筛选试试。",
                    icon = Icons.Rounded.CollectionsBookmark,
                    action = {
                        MaiGhostButton(
                            text = "清空筛选",
                            onClick = {
                                query = ""
                                genre = ""
                                availabilityFilterName = CollectibleAvailabilityFilter.ALL.name
                            },
                            modifier = Modifier.width(170.dp),
                        )
                    },
                )
            }

            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(if (kind == CollectibleKind.ICON) 3 else 1),
                state = gridState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(results, key = { "${kind.name}-${it.id}" }) { item ->
                    CollectibleCard(
                        item = item,
                        kind = kind,
                        isOwned = ownedId != null && ownedId == item.id,
                        status = currentSources?.sourceFor(kind, item.id)?.status,
                        onClick = {
                            entityRef = null
                            selectedId = item.id
                        },
                    )
                }
            }
        }
    }

    if (genreSheetOpen && currentCatalog != null) {
        GenrePickerSheet(
            kind = kind,
            total = currentCatalog.items(kind).size,
            genres = genres,
            selected = genre,
            onSelect = {
                genre = it
                genreSheetOpen = false
            },
            onDismiss = { genreSheetOpen = false },
        )
    }

    val activeEntityRef = entityRef
    if (selectedItem != null && activeEntityRef == null) {
        CollectibleDetailSheet(
            item = selectedItem,
            kind = kind,
            isOwned = ownedId != null && ownedId == selectedItem.id,
            source = selectedSource,
            sources = currentSources,
            onEntityClick = { entityRef = it },
            onDismiss = {
                entityRef = null
                selectedId = null
            },
        )
    }

    if (activeEntityRef != null && currentSources != null) {
        EntityDetailSheet(
            ref = activeEntityRef,
            book = currentSources,
            onRefClick = { entityRef = it },
            onDismiss = { entityRef = null },
        )
    }
}

@Composable
private fun GenreFilterButton(
    text: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .widthIn(max = 190.dp)
            .clip(CircleShape)
            .background(if (active) Pink else Color.White)
            .border(
                BorderStroke(0.8.dp, if (active) Pink else Line.copy(alpha = 0.08f)),
                CircleShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            color = if (active) Color.White else SubText,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(2.dp))
        Icon(
            Icons.Rounded.ArrowDropDown,
            contentDescription = null,
            tint = if (active) Color.White else Muted,
            modifier = Modifier.size(15.dp),
        )
    }
}

@Composable
private fun CollectibleCard(
    item: CollectibleItem,
    kind: CollectibleKind,
    isOwned: Boolean,
    status: CollectibleAvailability?,
    onClick: () -> Unit,
) {
    when (kind) {
        CollectibleKind.ICON -> IconCard(item, isOwned, status, onClick)
        CollectibleKind.PLATE, CollectibleKind.FRAME -> WideCard(item, kind, isOwned, status, onClick)
    }
}

@Composable
private fun IconCard(
    item: CollectibleItem,
    isOwned: Boolean,
    status: CollectibleAvailability?,
    onClick: () -> Unit,
) {
    MaiCard(
        onClick = onClick,
        contentPadding = PaddingValues(7.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(13.dp))
                .background(Surface2),
        ) {
            CollectibleImage(
                url = MaiAssets.lxnsCollectible(CollectibleKind.ICON, item.id),
                modifier = Modifier.fillMaxSize(),
            )
            if (status == CollectibleAvailability.AVAILABLE ||
                status == CollectibleAvailability.LIMITED ||
                status == CollectibleAvailability.NEVER_IN_CN
            ) {
                AvailabilityBadge(
                    status = status,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp),
                )
            }
            if (isOwned) {
                OwnedBadge(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            item.name,
            color = InkText,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 14.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            "#${item.id}",
            color = Muted,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun WideCard(
    item: CollectibleItem,
    kind: CollectibleKind,
    isOwned: Boolean,
    status: CollectibleAvailability?,
    onClick: () -> Unit,
) {
    val ratio = when (kind) {
        CollectibleKind.PLATE -> 720f / 116f
        CollectibleKind.FRAME -> 1080f / 452f
        CollectibleKind.ICON -> 1f
    }
    MaiCard(
        onClick = onClick,
        contentPadding = PaddingValues(10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(ratio)
                .clip(RoundedCornerShape(12.dp))
                .background(Surface2),
        ) {
            CollectibleImage(
                url = MaiAssets.lxnsCollectible(kind, item.id),
                modifier = Modifier.fillMaxSize(),
            )
            if (status == CollectibleAvailability.AVAILABLE ||
                status == CollectibleAvailability.LIMITED ||
                status == CollectibleAvailability.NEVER_IN_CN
            ) {
                AvailabilityBadge(
                    status = status,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                )
            }
            if (isOwned) {
                OwnedBadge(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                item.name,
                color = InkText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Black,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "#${item.id}",
                color = Muted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            buildString {
                append(item.genreLabel)
                if (item.releaseDate.isNotBlank()) append(" · ${item.releaseDate}")
            },
            color = SubText,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun OwnedBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Pink)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            "使用中",
            color = Color.White,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Black,
        )
    }
}

@Composable
private fun AvailabilityBadge(
    status: CollectibleAvailability,
    modifier: Modifier = Modifier,
) {
    val colors = availabilityColors(status)
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(colors.second)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            status.shortLabel,
            color = colors.first,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Black,
        )
    }
}

/** Returns background to foreground colors for an availability status. */
private fun availabilityColors(status: CollectibleAvailability): Pair<Color, Color> = when (status) {
    CollectibleAvailability.AVAILABLE -> Color(0xFFDCFCE7) to Color(0xFF15803D)
    CollectibleAvailability.LIMITED -> Color(0xFFFFEDD5) to Color(0xFFC2410C)
    CollectibleAvailability.ENDED -> Color(0xFFE2E8F0) to Color(0xFF475569)
    CollectibleAvailability.NEVER_IN_CN -> Color(0xFFFEE2E2) to Color(0xFFB91C1C)
    CollectibleAvailability.UNKNOWN -> Color(0xFFF1F5F9) to Color(0xFF64748B)
}

@Composable
private fun CollectibleImage(
    url: String,
    modifier: Modifier = Modifier,
) {
    var failed by remember(url) { mutableStateOf(false) }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (failed) {
            Text(
                "暂无图片",
                color = Muted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
            )
        } else {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
                onError = { failed = true },
            )
        }
    }
}

@Composable
private fun GenrePickerSheet(
    kind: CollectibleKind,
    total: Int,
    genres: List<Pair<String, Int>>,
    selected: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    MaiSheet(
        onDismiss = onDismiss,
        title = "${kind.label}系列",
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item(key = "__all__") {
                GenreRow(
                    label = "全部系列",
                    count = total,
                    selected = selected.isBlank(),
                    onClick = { onSelect("") },
                )
            }
            items(genres, key = { it.first }) { (label, count) ->
                GenreRow(
                    label = label,
                    count = count,
                    selected = selected == label,
                    onClick = { onSelect(label) },
                )
            }
            item(key = "__space__") {
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun GenreRow(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Pink.copy(alpha = 0.10f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = if (selected) PinkDeep else InkText,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Black else FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            "$count",
            color = Muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun CollectibleDetailSheet(
    item: CollectibleItem,
    kind: CollectibleKind,
    isOwned: Boolean,
    source: CollectibleSource?,
    sources: CollectibleSourceBook?,
    onEntityClick: (CollectibleSourceRef) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val imageModifier = when (kind) {
        CollectibleKind.ICON -> Modifier
            .size(132.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Surface2)
        CollectibleKind.PLATE -> Modifier
            .fillMaxWidth()
            .aspectRatio(720f / 116f)
            .clip(RoundedCornerShape(14.dp))
            .background(Surface2)
        CollectibleKind.FRAME -> Modifier
            .fillMaxWidth()
            .aspectRatio(1080f / 452f)
            .clip(RoundedCornerShape(16.dp))
            .background(Surface2)
    }
    MaiSheet(
        onDismiss = onDismiss,
        title = kind.label,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 8.dp),
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Box(modifier = imageModifier) {
                    CollectibleImage(
                        url = MaiAssets.lxnsCollectible(kind, item.id),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                item.name,
                color = InkText,
                fontSize = 18.sp,
                fontWeight = FontWeight.Black,
                lineHeight = 24.sp,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isOwned) DetailTag("当前使用", highlight = true)
                DetailTag("#${item.id}")
                DetailTag(item.genreLabel)
                if (item.releaseDate.isNotBlank()) DetailTag("实装 ${item.releaseDate}")
            }
            Spacer(Modifier.height(12.dp))
            AvailabilityStatusCard(
                status = source?.status ?: CollectibleAvailability.UNKNOWN,
                endDate = source?.endDate.orEmpty(),
            )
            if (item.description.isNotBlank()) {
                Spacer(Modifier.height(16.dp))
                Text(
                    "获取方式",
                    color = SubText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    item.description,
                    color = SubText,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 19.sp,
                )
            }
            if (source != null && source.refs.isNotEmpty() && sources != null) {
                Spacer(Modifier.height(14.dp))
                Text(
                    "相关区域 / 伙伴（点击查看详情）",
                    color = SubText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp,
                )
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    source.refs.forEach { ref ->
                        SourceRefRow(
                            ref = ref,
                            book = sources,
                            onClick = { onEntityClick(ref) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            MaiGhostButton(
                text = "复制名称",
                icon = Icons.Rounded.ContentCopy,
                onClick = {
                    clipboard.setText(AnnotatedString(item.name))
                    Toast.makeText(context, "已复制「${item.name}」", Toast.LENGTH_SHORT).show()
                },
            )
        }
    }
}

@Composable
private fun DetailTag(
    text: String,
    highlight: Boolean = false,
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (highlight) Pink.copy(alpha = 0.12f) else Surface2)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text,
            color = if (highlight) PinkDeep else SubText,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}


@Composable
private fun AvailabilityStatusCard(
    status: CollectibleAvailability,
    endDate: String = "",
    detail: String = "",
    modifier: Modifier = Modifier,
) {
    val (foreground, background) = availabilityColors(status)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(background)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(foreground),
            )
            Spacer(Modifier.width(7.dp))
            Text(
                status.label,
                color = foreground,
                fontSize = 13.sp,
                fontWeight = FontWeight.Black,
            )
            if (status == CollectibleAvailability.LIMITED && endDate.isNotBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    "至 $endDate",
                    color = foreground,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        val hint = detail.ifBlank { availabilityDetail(status, endDate) }
        if (hint.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                hint,
                color = foreground.copy(alpha = 0.9f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 16.sp,
            )
        }
    }
}

private fun availabilityDetail(status: CollectibleAvailability, endDate: String): String = when (status) {
    CollectibleAvailability.AVAILABLE -> "来源区域当前在国服开放中"
    CollectibleAvailability.LIMITED -> if (endDate.isNotBlank()) "限时开放至 $endDate" else "限时开放，请留意截止时间"
    CollectibleAvailability.ENDED -> "来源区域已结束，当前不在国服开放列表"
    CollectibleAvailability.NEVER_IN_CN -> "来源区域从未在国服实装"
    CollectibleAvailability.UNKNOWN -> "暂时无法确认当前是否可获取"
}

@Composable
private fun SourceRefRow(
    ref: CollectibleSourceRef,
    book: CollectibleSourceBook,
    onClick: () -> Unit,
) {
    when (ref.type) {
        CollectibleEntityType.AREA -> {
            val area = book.area(ref.id)
            if (area == null) {
                EntityLinkRow(
                    icon = Icons.Rounded.Place,
                    typeLabel = "区域",
                    name = ref.id,
                    subtitle = "暂无区域资料",
                    status = CollectibleAvailability.UNKNOWN,
                    onClick = null,
                )
            } else {
                EntityLinkRow(
                    icon = Icons.Rounded.Place,
                    typeLabel = "区域",
                    name = area.displayName,
                    subtitle = areaSubtitle(area),
                    status = area.status,
                    onClick = onClick,
                )
            }
        }

        CollectibleEntityType.PARTNER -> {
            val partner = book.partner(ref.id) ?: book.partnerByName(ref.id)
            if (partner == null) {
                EntityLinkRow(
                    icon = Icons.Rounded.Person,
                    typeLabel = "伙伴",
                    name = ref.id,
                    subtitle = "暂无伙伴资料",
                    status = CollectibleAvailability.UNKNOWN,
                    onClick = null,
                )
            } else {
                EntityLinkRow(
                    icon = Icons.Rounded.Person,
                    typeLabel = "伙伴",
                    name = partner.name,
                    subtitle = partnerSubtitle(partner, book),
                    status = partner.status,
                    onClick = onClick,
                )
            }
        }
    }
}

@Composable
private fun EntityLinkRow(
    icon: ImageVector,
    typeLabel: String,
    name: String,
    subtitle: String,
    status: CollectibleAvailability,
    onClick: (() -> Unit)?,
) {
    val (foreground, background) = availabilityColors(status)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Surface2)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(Pink.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = PinkDeep,
                modifier = Modifier.size(17.dp),
            )
        }
        Spacer(Modifier.width(9.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "$typeLabel · $name",
                color = InkText,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    color = Muted,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(background)
                .padding(horizontal = 7.dp, vertical = 3.dp),
        ) {
            Text(
                status.shortLabel,
                color = foreground,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Black,
            )
        }
        if (onClick != null) {
            Spacer(Modifier.width(2.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = Muted,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

private fun periodText(area: SourceArea): String = when {
    area.openStart.isNotBlank() && area.openEnd.isNotBlank() -> "${area.openStart} ~ ${area.openEnd}"
    area.openStart.isNotBlank() -> "${area.openStart} 起"
    else -> ""
}

private fun areaSubtitle(area: SourceArea): String {
    val parts = ArrayList<String>()
    if (area.secondaryName.isNotBlank()) parts.add("日服：${area.secondaryName}")
    if (area.status == CollectibleAvailability.LIMITED && area.openEnd.isNotBlank()) {
        parts.add("至 ${area.openEnd}")
    } else if (parts.isEmpty() && area.group.isNotBlank()) {
        parts.add(area.group)
    }
    return parts.joinToString(" · ")
}

private fun partnerSubtitle(partner: SourcePartner, book: CollectibleSourceBook): String {
    val names = partner.areaIds.mapNotNull { book.area(it)?.displayName }
    return when {
        names.isEmpty() -> partner.note.ifBlank { "暂无来源区域信息" }
        names.size <= 2 -> "来源：${names.joinToString("、")}"
        else -> "来源：${names.take(2).joinToString("、")} 等 ${names.size} 个区域"
    }
}

private fun areaStatusDetail(area: SourceArea): String {
    val period = periodText(area)
    return when (area.status) {
        CollectibleAvailability.AVAILABLE ->
            listOf("国服当前开放", period).filter { it.isNotBlank() }.joinToString(" · ")
        CollectibleAvailability.LIMITED ->
            listOf("国服限时开放", period).filter { it.isNotBlank() }.joinToString(" · ")
        CollectibleAvailability.ENDED ->
            "国服当前不在开放列表（曾经实装或对应日服区域已结束）"
        CollectibleAvailability.NEVER_IN_CN -> "国服从未实装该区域"
        CollectibleAvailability.UNKNOWN ->
            area.note.ifBlank { "暂时无法确认国服当前是否开放" }
    }
}

private fun partnerStatusDetail(partner: SourcePartner): String = when (partner.status) {
    CollectibleAvailability.AVAILABLE -> "当前可通过关联区域获取该伙伴"
    CollectibleAvailability.LIMITED -> "当前可获取，但关联区域为限时开放"
    CollectibleAvailability.ENDED -> "关联区域已结束，当前不在国服开放列表"
    CollectibleAvailability.NEVER_IN_CN -> "关联区域从未在国服实装"
    CollectibleAvailability.UNKNOWN ->
        partner.note.ifBlank { "暂时无法确认当前是否可获取" }
}

@Composable
private fun EntityDetailSheet(
    ref: CollectibleSourceRef,
    book: CollectibleSourceBook,
    onRefClick: (CollectibleSourceRef) -> Unit,
    onDismiss: () -> Unit,
) {
    val title = when (ref.type) {
        CollectibleEntityType.AREA -> "区域详情"
        CollectibleEntityType.PARTNER -> "伙伴详情"
    }
    MaiSheet(onDismiss = onDismiss, title = title) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 8.dp),
        ) {
            when (ref.type) {
                CollectibleEntityType.AREA -> {
                    val area = book.area(ref.id)
                    if (area == null) {
                        Text("未找到该区域的资料", color = Muted, fontSize = 12.5.sp)
                    } else {
                        AreaDetailContent(area, book, onRefClick)
                    }
                }

                CollectibleEntityType.PARTNER -> {
                    val partner = book.partner(ref.id) ?: book.partnerByName(ref.id)
                    if (partner == null) {
                        Text("未找到该伙伴的资料", color = Muted, fontSize = 12.5.sp)
                    } else {
                        PartnerDetailContent(partner, book, onRefClick)
                    }
                }
            }
        }
    }
}

@Composable
private fun AreaDetailContent(
    area: SourceArea,
    book: CollectibleSourceBook,
    onRefClick: (CollectibleSourceRef) -> Unit,
) {
    Text(
        area.displayName,
        color = InkText,
        fontSize = 18.sp,
        fontWeight = FontWeight.Black,
        lineHeight = 24.sp,
    )
    if (area.secondaryName.isNotBlank()) {
        Spacer(Modifier.height(3.dp))
        Text(
            "日服名称 · ${area.secondaryName}",
            color = Muted,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
    Spacer(Modifier.height(10.dp))
    AvailabilityStatusCard(
        status = area.status,
        endDate = area.openEnd,
        detail = areaStatusDetail(area),
    )
    val tags = ArrayList<String>()
    if (periodText(area).isNotBlank()) tags.add("开放 ${periodText(area)}")
    if (area.group.isNotBlank()) tags.add(area.group)
    if (tags.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            tags.forEach { DetailTag(it) }
        }
    }
    val showAreaNote = area.note.isNotBlank() && when (area.status) {
        CollectibleAvailability.UNKNOWN -> area.note != areaStatusDetail(area)
        CollectibleAvailability.NEVER_IN_CN -> true
        else -> false
    }
    if (showAreaNote) {
        Spacer(Modifier.height(10.dp))
        Text(
            area.note,
            color = SubText,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 17.sp,
        )
    }
    if (area.partners.isNotEmpty()) {
        Spacer(Modifier.height(16.dp))
        Text(
            "产出伙伴（${area.partners.size}）",
            color = SubText,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.6.sp,
        )
        Spacer(Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            area.partners.forEach { partnerName ->
                val partner = book.partnerByName(partnerName)
                EntityLinkRow(
                    icon = Icons.Rounded.Person,
                    typeLabel = "伙伴",
                    name = partner?.name ?: partnerName,
                    subtitle = partner?.let { partnerSubtitle(it, book) } ?: "暂无伙伴资料",
                    status = partner?.status ?: CollectibleAvailability.UNKNOWN,
                    onClick = partner?.let {
                        { onRefClick(CollectibleSourceRef(CollectibleEntityType.PARTNER, it.id)) }
                    },
                )
            }
        }
    }
}

@Composable
private fun PartnerDetailContent(
    partner: SourcePartner,
    book: CollectibleSourceBook,
    onRefClick: (CollectibleSourceRef) -> Unit,
) {
    Text(
        partner.name,
        color = InkText,
        fontSize = 18.sp,
        fontWeight = FontWeight.Black,
        lineHeight = 24.sp,
    )
    Spacer(Modifier.height(10.dp))
    AvailabilityStatusCard(
        status = partner.status,
        detail = partnerStatusDetail(partner),
    )
    if (partner.note.isNotBlank() && partner.note != partnerStatusDetail(partner)) {
        Spacer(Modifier.height(10.dp))
        Text(
            partner.note,
            color = SubText,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 17.sp,
        )
    }
    if (partner.areaIds.isNotEmpty()) {
        Spacer(Modifier.height(16.dp))
        Text(
            "关联区域（${partner.areaIds.size}）",
            color = SubText,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.6.sp,
        )
        Spacer(Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            partner.areaIds.forEach { areaId ->
                val area = book.area(areaId)
                if (area != null) {
                    EntityLinkRow(
                        icon = Icons.Rounded.Place,
                        typeLabel = "区域",
                        name = area.displayName,
                        subtitle = areaSubtitle(area),
                        status = area.status,
                        onClick = {
                            onRefClick(CollectibleSourceRef(CollectibleEntityType.AREA, area.id))
                        },
                    )
                } else {
                    EntityLinkRow(
                        icon = Icons.Rounded.Place,
                        typeLabel = "区域",
                        name = areaId,
                        subtitle = "暂无区域资料",
                        status = CollectibleAvailability.UNKNOWN,
                        onClick = null,
                    )
                }
            }
        }
    } else {
        Spacer(Modifier.height(14.dp))
        Text(
            "暂无关联区域信息",
            color = Muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}
