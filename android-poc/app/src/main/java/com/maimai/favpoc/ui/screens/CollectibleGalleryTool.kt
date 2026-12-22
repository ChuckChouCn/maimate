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
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.ContentCopy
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.maimai.favpoc.data.CollectibleCatalog
import com.maimai.favpoc.data.CollectibleItem
import com.maimai.favpoc.data.CollectibleKind
import com.maimai.favpoc.data.CollectibleSort
import com.maimai.favpoc.data.CollectibleStore
import com.maimai.favpoc.data.MaiAssets
import com.maimai.favpoc.data.ProberRow
import com.maimai.favpoc.ui.components.EmptyState
import com.maimai.favpoc.ui.components.MaiCard
import com.maimai.favpoc.ui.components.MaiChip
import com.maimai.favpoc.ui.components.MaiGhostButton
import com.maimai.favpoc.ui.components.MaiIconButton
import com.maimai.favpoc.ui.components.MaiSearchBar
import com.maimai.favpoc.ui.components.MaiSheet
import com.maimai.favpoc.ui.components.formatDate
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Line
import com.maimai.favpoc.ui.theme.Muted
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
    var kindName by rememberSaveable { mutableStateOf(CollectibleKind.ICON.name) }
    var query by rememberSaveable { mutableStateOf("") }
    var genre by rememberSaveable { mutableStateOf("") }
    var sortName by rememberSaveable { mutableStateOf(CollectibleSort.ID.name) }
    var selectedId by rememberSaveable { mutableStateOf<Int?>(null) }
    var genreSheetOpen by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        catalog = withContext(Dispatchers.IO) { CollectibleStore.load(appContext) }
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
    val currentCatalog = catalog
    val results = remember(currentCatalog, kind, query, genre, sort) {
        currentCatalog?.search(kind, query, genre, sort).orEmpty()
    }
    val genres = remember(currentCatalog, kind) {
        currentCatalog?.genres(kind).orEmpty()
    }
    val selectedItem = remember(currentCatalog, kind, selectedId) {
        selectedId?.let { id -> currentCatalog?.items(kind)?.firstOrNull { it.id == id } }
    }
    val ownedId = when (kind) {
        CollectibleKind.ICON -> prober?.iconId
        CollectibleKind.PLATE -> prober?.plateId
        CollectibleKind.FRAME -> prober?.frameId
    }
    val gridState = rememberLazyGridState()

    LaunchedEffect(kind, query, genre, sort, currentCatalog) {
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
                            }
                        },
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
                    if (query.isNotBlank() || genre.isNotBlank()) {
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
                        onClick = { selectedId = item.id },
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

    if (selectedItem != null) {
        CollectibleDetailSheet(
            item = selectedItem,
            kind = kind,
            isOwned = ownedId != null && ownedId == selectedItem.id,
            onDismiss = { selectedId = null },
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
    onClick: () -> Unit,
) {
    when (kind) {
        CollectibleKind.ICON -> IconCard(item, isOwned, onClick)
        CollectibleKind.PLATE, CollectibleKind.FRAME -> WideCard(item, kind, isOwned, onClick)
    }
}

@Composable
private fun IconCard(
    item: CollectibleItem,
    isOwned: Boolean,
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
