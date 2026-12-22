package com.maimai.favpoc.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.maimai.favpoc.data.ArcadeCardRenderer
import com.maimai.favpoc.data.ArcadeCardSpec
import com.maimai.favpoc.data.CollectibleCatalog
import com.maimai.favpoc.data.CollectibleItem
import com.maimai.favpoc.data.CollectibleKind
import com.maimai.favpoc.data.CollectibleSort
import com.maimai.favpoc.data.CollectibleStore
import com.maimai.favpoc.data.MaiAssets
import com.maimai.favpoc.data.ProberRow
import com.maimai.favpoc.data.TitleRarity
import com.maimai.favpoc.data.TravelBuddy
import com.maimai.favpoc.data.TravelBuddyCatalog
import com.maimai.favpoc.data.TravelBuddySlot
import com.maimai.favpoc.platform.PlatformActions
import com.maimai.favpoc.ui.components.EmptyState
import com.maimai.favpoc.ui.components.MaiCard
import com.maimai.favpoc.ui.components.MaiChip
import com.maimai.favpoc.ui.components.MaiGhostButton
import com.maimai.favpoc.ui.components.MaiIconButton
import com.maimai.favpoc.ui.components.MaiPrimaryButton
import com.maimai.favpoc.ui.components.MaiSearchBar
import com.maimai.favpoc.ui.components.MaiSheet
import com.maimai.favpoc.ui.components.MaiTextField
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Line
import com.maimai.favpoc.ui.theme.Muted
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.SubText
import com.maimai.favpoc.ui.theme.Surface2
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CardStudioTool(
    prober: ProberRow?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val defaultDraft = remember(prober) { draftFromProber(prober) }

    var nickname by rememberSaveable { mutableStateOf(defaultDraft.nickname) }
    var title by rememberSaveable { mutableStateOf(defaultDraft.title) }
    var titleRarityName by rememberSaveable { mutableStateOf(defaultDraft.rarity.name) }
    var iconId by rememberSaveable { mutableStateOf(defaultDraft.iconId) }
    var plateId by rememberSaveable { mutableStateOf(defaultDraft.plateId) }
    var frameId by rememberSaveable { mutableStateOf(defaultDraft.frameId) }
    var rating by rememberSaveable { mutableStateOf(defaultDraft.rating) }
    var classRank by rememberSaveable { mutableStateOf(defaultDraft.classRank ?: -1) }
    var courseRank by rememberSaveable { mutableStateOf(defaultDraft.courseRank ?: -1) }
    var travelData by rememberSaveable { mutableStateOf(encodeTravelSlots(defaultDraft.travelBuddies)) }
    var showTravelBuddies by rememberSaveable { mutableStateOf(true) }

    var catalog by remember { mutableStateOf<CollectibleCatalog?>(null) }
    var buddyCatalog by remember { mutableStateOf<List<TravelBuddy>>(emptyList()) }
    var pickerKind by remember { mutableStateOf<CollectibleKind?>(null) }
    var titleSheetOpen by remember { mutableStateOf(false) }
    var profileSheetOpen by remember { mutableStateOf(false) }
    var travelEditorIndex by remember { mutableStateOf<Int?>(null) }
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    var rendering by remember { mutableStateOf(true) }
    var exporting by remember { mutableStateOf(false) }
    var exported by remember { mutableStateOf<Pair<Uri, String>?>(null) }

    LaunchedEffect(Unit) {
        catalog = withContext(Dispatchers.IO) { CollectibleStore.load(appContext) }
        buddyCatalog = withContext(Dispatchers.IO) { TravelBuddyCatalog.load(appContext) }
    }

    val rarity = TitleRarity.entries.firstOrNull { it.name == titleRarityName } ?: TitleRarity.NORMAL
    val travelSlots = remember(travelData) { decodeTravelSlots(travelData) }
    val spec = ArcadeCardSpec(
        nickname = nickname,
        title = title,
        titleRarity = rarity,
        iconId = iconId,
        plateId = plateId,
        frameId = frameId,
        rating = rating,
        classRank = classRank.takeIf { it in 0..25 },
        courseRank = courseRank.takeIf { it in 0..23 },
        travelBuddies = if (showTravelBuddies) travelSlots else emptyList(),
    )

    LaunchedEffect(spec) {
        rendering = true
        delay(80)
        val bitmap = runCatching {
            ArcadeCardRenderer.render(appContext, spec)
        }.getOrNull()
        if (bitmap != null) {
            preview = bitmap.asImageBitmap()
        }
        rendering = false
    }

    fun resetToMine() {
        val d = draftFromProber(prober)
        nickname = d.nickname
        title = d.title
        titleRarityName = d.rarity.name
        iconId = d.iconId
        plateId = d.plateId
        frameId = d.frameId
        rating = d.rating
        classRank = d.classRank ?: -1
        courseRank = d.courseRank ?: -1
        travelData = encodeTravelSlots(d.travelBuddies)
    }

    fun randomize() {
        val current = catalog ?: return
        current.icons.randomOrNull()?.let { iconId = it.id }
        current.plates.randomOrNull()?.let { plateId = it.id }
        current.frames.randomOrNull()?.let { frameId = it.id }
        titleRarityName = TitleRarity.entries.random().name
        if (buddyCatalog.isNotEmpty()) {
            val picked = buddyCatalog.shuffled().take(5)
            val levelPool = listOf(9, 49, 99, 299, 999, 9999)
            travelData = encodeTravelSlots(
                List(5) { index ->
                    TravelBuddySlot(
                        characterId = picked.getOrNull(index)?.id,
                        level = levelPool.random(),
                        reborn = 0,
                    )
                },
            )
        }
    }

    fun exportCard() {
        if (exporting) return
        exporting = true
        scope.launch {
            val result = runCatching {
                val bitmap = ArcadeCardRenderer.render(appContext, spec)
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val saved = withContext(Dispatchers.IO) {
                    PlatformActions.saveBitmapToPictures(
                        context,
                        "maimate_card_$timestamp.png",
                        bitmap,
                    )
                }
                bitmap.recycle()
                saved
            }
            exporting = false
            result.onSuccess { exported = it }
                .onFailure { err ->
                    Toast.makeText(
                        context,
                        err.message ?: "导出失败",
                        Toast.LENGTH_LONG,
                    ).show()
                }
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
                    "名片搭配",
                    color = InkText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    "机台上屏同款 · 换装预览",
                    color = Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (exporting) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.White),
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
                    icon = Icons.Rounded.Download,
                    contentDescription = "导出名片",
                    onClick = ::exportCard,
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1080f / 477f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0F172A))
                    .border(1.dp, Line.copy(alpha = 0.08f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                preview?.let { image ->
                    androidx.compose.foundation.Image(
                        bitmap = image,
                        contentDescription = "名片预览",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (rendering) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable { showTravelBuddies = !showTravelBuddies }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        if (showTravelBuddies) "隐藏伙伴" else "显示伙伴",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "预览按机台上屏 1080×477 绘制；头像 / 姓名框 / 背景取自落雪图鉴，称号可自由输入，旅行伙伴走 AWMC 收藏品素材。",
                color = Muted,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 15.sp,
            )
            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SlotTile(
                    title = "背景",
                    subtitle = collectibleLabel(catalog, CollectibleKind.FRAME, frameId),
                    modifier = Modifier.weight(1f),
                    onClick = { pickerKind = CollectibleKind.FRAME },
                ) {
                    AsyncImage(
                        model = frameId?.let { MaiAssets.lxnsFrame(it) },
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                SlotTile(
                    title = "姓名框",
                    subtitle = collectibleLabel(catalog, CollectibleKind.PLATE, plateId),
                    modifier = Modifier.weight(1f),
                    onClick = { pickerKind = CollectibleKind.PLATE },
                ) {
                    AsyncImage(
                        model = plateId?.let { MaiAssets.lxnsPlate(it) },
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SlotTile(
                    title = "头像",
                    subtitle = collectibleLabel(catalog, CollectibleKind.ICON, iconId),
                    modifier = Modifier.weight(1f),
                    onClick = { pickerKind = CollectibleKind.ICON },
                ) {
                    AsyncImage(
                        model = iconId?.let { MaiAssets.lxnsIcon(it) },
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                SlotTile(
                    title = "称号",
                    subtitle = title.ifBlank { "未设置" },
                    modifier = Modifier.weight(1f),
                    onClick = { titleSheetOpen = true },
                ) {
                    AsyncImage(
                        model = "file:///android_asset/mai/b50/shougou/UI_CMN_Shougou_${rarity.assetName}.png",
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "旅行伙伴",
                    color = SubText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "队长 + 4 名伙伴 · 等级 / 觉醒",
                    color = Muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                travelSlots.forEachIndexed { index, slot ->
                    val name = slot.characterId?.let { id ->
                        buddyCatalog.firstOrNull { it.id == id }?.name ?: "#$id"
                    } ?: "未设置"
                    TravelSlotTile(
                        index = index,
                        slot = slot,
                        name = name,
                        onClick = { travelEditorIndex = index },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))

            MaiCard(
                onClick = { profileSheetOpen = true },
                contentPadding = PaddingValues(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "玩家资料",
                            color = SubText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            nickname.ifBlank { "玩家" },
                            color = InkText,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Rating $rating · 段位 ${courseRank.takeIf { it in 0..23 } ?: "未设置"} · 阶级 ${classRank.takeIf { it in 0..25 } ?: "未设置"}",
                            color = SubText,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = Muted,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MaiGhostButton(
                    text = "随机搭配",
                    icon = Icons.Rounded.Casino,
                    modifier = Modifier.weight(1f),
                    onClick = ::randomize,
                )
                MaiGhostButton(
                    text = "恢复我的",
                    icon = Icons.Rounded.Restore,
                    modifier = Modifier.weight(1f),
                    onClick = ::resetToMine,
                )
            }
        }
    }

    pickerKind?.let { kind ->
        val currentCatalog = catalog
        if (currentCatalog == null) {
            MaiSheet(
                onDismiss = { pickerKind = null },
                title = "选择${kind.label}",
            ) {
                EmptyState(
                    title = "正在读取收藏品",
                    desc = "正在加载内置收藏品图鉴，请稍候。",
                    icon = Icons.Rounded.CollectionsBookmark,
                )
            }
        } else {
            val selected = when (kind) {
                CollectibleKind.ICON -> iconId
                CollectibleKind.PLATE -> plateId
                CollectibleKind.FRAME -> frameId
            }
            CollectiblePickerSheet(
                kind = kind,
                catalog = currentCatalog,
                selectedId = selected,
                onSelect = { id ->
                    when (kind) {
                        CollectibleKind.ICON -> iconId = id
                        CollectibleKind.PLATE -> plateId = id
                        CollectibleKind.FRAME -> frameId = id
                    }
                },
                onDismiss = { pickerKind = null },
            )
        }
    }

    if (titleSheetOpen) {
        TitleEditorSheet(
            currentTitle = title,
            currentRarity = rarity,
            onApply = { newTitle, newRarity ->
                title = newTitle
                titleRarityName = newRarity.name
            },
            onDismiss = { titleSheetOpen = false },
        )
    }

    if (profileSheetOpen) {
        ProfileEditorSheet(
            nickname = nickname,
            rating = rating,
            classRank = classRank.takeIf { it in 0..25 },
            courseRank = courseRank.takeIf { it in 0..23 },
            onApply = { newNickname, newRating, newClass, newCourse ->
                nickname = newNickname
                rating = newRating
                classRank = newClass ?: -1
                courseRank = newCourse ?: -1
            },
            onDismiss = { profileSheetOpen = false },
        )
    }

    travelEditorIndex?.let { index ->
        if (buddyCatalog.isEmpty()) {
            MaiSheet(
                onDismiss = { travelEditorIndex = null },
                title = "旅行伙伴",
            ) {
                EmptyState(
                    title = "正在读取旅行伙伴图鉴",
                    desc = "正在加载内置旅行伙伴名称列表，请稍候。",
                    icon = Icons.Rounded.CollectionsBookmark,
                )
            }
        } else {
            TravelSlotEditorSheet(
                index = index,
                slot = travelSlots.getOrNull(index) ?: TravelBuddySlot(),
                buddies = buddyCatalog,
                onApply = { updated ->
                    val next = travelSlots.toMutableList()
                    while (next.size < 5) next.add(TravelBuddySlot())
                    next[index] = updated
                    travelData = encodeTravelSlots(next)
                },
                onDismiss = { travelEditorIndex = null },
            )
        }
    }

    exported?.let { (uri, path) ->
        AlertDialog(
            onDismissRequest = { exported = null },
            title = { Text("名片已导出") },
            text = { Text("已保存到 $path") },
            confirmButton = {
                TextButton(
                    onClick = {
                        PlatformActions.shareImage(
                            context,
                            uri,
                            "我的 mai搭子 名片",
                        )
                        exported = null
                    },
                ) {
                    Text("分享")
                }
            },
            dismissButton = {
                TextButton(onClick = { exported = null }) {
                    Text("完成")
                }
            },
        )
    }
}

private data class CardStudioDraft(
    val nickname: String,
    val title: String,
    val rarity: TitleRarity,
    val iconId: Int?,
    val plateId: Int?,
    val frameId: Int?,
    val rating: Int,
    val classRank: Int?,
    val courseRank: Int?,
    val travelBuddies: List<TravelBuddySlot>,
)

private fun draftFromProber(prober: ProberRow?): CardStudioDraft {
    val name = prober?.nickname?.ifBlank { prober.playerName }?.ifBlank { "Hoshino☆" }
        ?: "Hoshino☆"
    val title = prober?.trophyName?.takeIf { it.isNotBlank() }
        ?: "游戏中心岛今天也很平静呢"
    return CardStudioDraft(
        nickname = name,
        title = title,
        rarity = TitleRarity.fromApi(prober?.trophyColor),
        iconId = prober?.iconId?.takeIf { it > 0 } ?: 350101,
        plateId = prober?.plateId?.takeIf { it > 0 } ?: 350101,
        frameId = prober?.frameId?.takeIf { it > 0 } ?: 350101,
        rating = prober?.rating ?: 12345,
        classRank = prober?.classRank?.takeIf { it in 0..25 } ?: 7,
        courseRank = prober?.courseRank?.takeIf { it in 0..23 } ?: 10,
        travelBuddies = listOf(
            TravelBuddySlot(characterId = 101, level = 9999),
            TravelBuddySlot(characterId = 104, level = 9999),
            TravelBuddySlot(characterId = 301, level = 1000),
            TravelBuddySlot(characterId = 303, level = 999),
            TravelBuddySlot(characterId = 304, level = 99),
        ),
    )
}

private fun encodeTravelSlots(slots: List<TravelBuddySlot>): String =
    slots.joinToString("|") { slot ->
        "${slot.characterId ?: 0}:${slot.level}:${slot.reborn}"
    }

private fun decodeTravelSlots(raw: String): List<TravelBuddySlot> {
    val parts = raw.split("|")
    return List(5) { index ->
        val bits = parts.getOrNull(index)?.split(":") ?: emptyList()
        TravelBuddySlot(
            characterId = bits.getOrNull(0)?.toIntOrNull()?.takeIf { it > 0 },
            level = bits.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 9999) ?: 99,
            reborn = bits.getOrNull(2)?.toIntOrNull()?.coerceIn(0, 99) ?: 0,
        )
    }
}

private fun collectibleLabel(
    catalog: CollectibleCatalog?,
    kind: CollectibleKind,
    id: Int?,
): String {
    if (id == null) return "未设置"
    val name = catalog?.items(kind)?.firstOrNull { it.id == id }?.name
    return name ?: "#$id"
}

@Composable
private fun SlotTile(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    thumbnail: @Composable () -> Unit,
) {
    MaiCard(
        modifier = modifier,
        onClick = onClick,
        contentPadding = PaddingValues(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Surface2),
                contentAlignment = Alignment.Center,
            ) {
                thumbnail()
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    color = SubText,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    color = InkText,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Black,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun TravelBuddyAvatar(
    id: Int?,
    name: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Surface2),
        contentAlignment = Alignment.Center,
    ) {
        if (id != null && id > 0) {
            AsyncImage(
                model = MaiAssets.travelBuddy(id),
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                "?",
                color = Muted,
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
            )
        }
    }
}

@Composable
private fun TravelSlotTile(
    index: Int,
    slot: TravelBuddySlot,
    name: String,
    onClick: () -> Unit,
) {
    MaiCard(
        modifier = Modifier.width(112.dp),
        onClick = onClick,
        contentPadding = PaddingValues(8.dp),
    ) {
        TravelBuddyAvatar(
            id = slot.characterId,
            name = name,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        )
        Spacer(Modifier.height(5.dp))
        Text(
            if (index == 0) "队长" else "伙伴 $index",
            color = SubText,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
        )
        Text(
            name,
            color = InkText,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            if (slot.reborn > 0) "Lv.${slot.level} · 觉醒${slot.reborn}" else "Lv.${slot.level}",
            color = Muted,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun TravelSlotEditorSheet(
    index: Int,
    slot: TravelBuddySlot,
    buddies: List<TravelBuddy>,
    onApply: (TravelBuddySlot) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedId by remember(index) { mutableStateOf(slot.characterId) }
    var levelText by remember(index) { mutableStateOf(slot.level.toString()) }
    var rebornText by remember(index) { mutableStateOf(slot.reborn.toString()) }
    var picking by remember(index) { mutableStateOf(false) }
    var query by remember(index) { mutableStateOf("") }

    val label = if (index == 0) "队长" else "伙伴 $index"
    val selectedName = selectedId?.let { id ->
        buddies.firstOrNull { it.id == id }?.name ?: "#$id"
    }

    MaiSheet(
        onDismiss = onDismiss,
        title = "$label · 旅行伙伴",
    ) {
        if (picking) {
            val results = remember(buddies, query) {
                TravelBuddyCatalog.search(buddies, query)
            }
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = {
                            picking = false
                            query = ""
                        },
                    ) {
                        Text("返回设置")
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        "共 ${results.size} 个",
                        color = SubText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                MaiSearchBar(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "搜伙伴名称或 ID",
                )
                Spacer(Modifier.height(8.dp))
                if (results.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyState(
                            title = "没有找到旅行伙伴",
                            desc = "换个关键词，或直接输入伙伴 ID 搜索。",
                            icon = Icons.Rounded.CollectionsBookmark,
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(400.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 8.dp),
                    ) {
                        items(results, key = { it.id }) { buddy ->
                            TravelBuddyPickerTile(
                                buddy = buddy,
                                selected = buddy.id == selectedId,
                                onClick = {
                                    selectedId = buddy.id
                                    picking = false
                                    query = ""
                                },
                            )
                        }
                    }
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TravelBuddyAvatar(
                        id = selectedId,
                        name = selectedName ?: "",
                        modifier = Modifier.size(88.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            selectedName ?: "未选择旅行伙伴",
                            color = InkText,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            lineHeight = 21.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            selectedId?.let { "ID #$it" } ?: "点击下方按钮选择",
                            color = Muted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MaiGhostButton(
                        text = "更换伙伴",
                        icon = Icons.Rounded.CollectionsBookmark,
                        modifier = Modifier.weight(1f),
                        onClick = { picking = true },
                    )
                    if (selectedId != null) {
                        MaiGhostButton(
                            text = "清空",
                            modifier = Modifier.weight(1f),
                            onClick = { selectedId = null },
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    "等级与觉醒",
                    color = SubText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        MaiTextField(
                            value = levelText,
                            onValueChange = { levelText = it.filter(Char::isDigit).take(4) },
                            placeholder = "等级 0-9999",
                            keyboardType = KeyboardType.Number,
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        MaiTextField(
                            value = rebornText,
                            onValueChange = { rebornText = it.filter(Char::isDigit).take(2) },
                            placeholder = "觉醒 0-99",
                            keyboardType = KeyboardType.Number,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "等级达到 9 / 49 / 99 / 299 / 999 / 9999 会点亮星级并升级边框；觉醒 > 0 时直接使用最高阶边框与 MAX 星级。",
                    color = Muted,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 15.sp,
                )
                Spacer(Modifier.height(16.dp))
                MaiPrimaryButton(
                    text = "应用旅行伙伴",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        onApply(
                            TravelBuddySlot(
                                characterId = selectedId,
                                level = (levelText.toIntOrNull() ?: 99).coerceIn(0, 9999),
                                reborn = (rebornText.toIntOrNull() ?: 0).coerceIn(0, 99),
                            ),
                        )
                        onDismiss()
                    },
                )
            }
        }
    }
}

@Composable
private fun TravelBuddyPickerTile(
    buddy: TravelBuddy,
    selected: Boolean,
    onClick: () -> Unit,
) {
    MaiCard(
        onClick = onClick,
        contentPadding = PaddingValues(6.dp),
        borderColor = if (selected) Pink else Line.copy(alpha = 0.06f),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(Surface2),
        ) {
            AsyncImage(
                model = MaiAssets.travelBuddy(buddy.id),
                contentDescription = buddy.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .clip(CircleShape)
                        .background(Pink)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        "当前",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            buddy.name,
            color = InkText,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 13.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(1.dp))
        Text(
            "#${buddy.id}",
            color = Muted,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun CollectiblePickerSheet(
    kind: CollectibleKind,
    catalog: CollectibleCatalog,
    selectedId: Int?,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember(kind) { mutableStateOf("") }
    var genre by remember(kind) { mutableStateOf("") }
    val results = remember(catalog, kind, query, genre) {
        catalog.search(kind, query, genre, CollectibleSort.ID)
    }
    val genres = remember(catalog, kind) { catalog.genres(kind) }

    MaiSheet(
        onDismiss = onDismiss,
        title = "选择${kind.label}",
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            MaiSearchBar(
                value = query,
                onValueChange = { query = it },
                placeholder = "搜名称、描述、系列或 ID",
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MaiChip(
                    text = "全部",
                    active = genre.isBlank(),
                    onClick = { genre = "" },
                )
                genres.forEach { (label, count) ->
                    MaiChip(
                        text = "$label $count",
                        active = genre == label,
                        onClick = { genre = label },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "共 ${results.size} 个",
                color = SubText,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Spacer(Modifier.height(6.dp))
            if (results.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(
                        title = "没有找到${kind.label}",
                        desc = "换个更短的关键词，或清空系列筛选试试。",
                        icon = Icons.Rounded.CollectionsBookmark,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(if (kind == CollectibleKind.ICON) 3 else 1),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                ) {
                    items(results, key = { it.id }) { item ->
                        PickerTile(
                            item = item,
                            kind = kind,
                            selected = item.id == selectedId,
                            onClick = {
                                onSelect(item.id)
                                onDismiss()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerTile(
    item: CollectibleItem,
    kind: CollectibleKind,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val ratio = when (kind) {
        CollectibleKind.ICON -> 1f
        CollectibleKind.PLATE -> 720f / 116f
        CollectibleKind.FRAME -> 1080f / 452f
    }
    MaiCard(
        onClick = onClick,
        contentPadding = PaddingValues(6.dp),
        borderColor = if (selected) Pink else Line.copy(alpha = 0.06f),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(ratio)
                .clip(RoundedCornerShape(10.dp))
                .background(Surface2),
        ) {
            AsyncImage(
                model = MaiAssets.lxnsCollectible(kind, item.id),
                contentDescription = item.name,
                contentScale = if (kind == CollectibleKind.ICON) ContentScale.Crop else ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .clip(CircleShape)
                        .background(Pink)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        "当前",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            item.name,
            color = InkText,
            fontSize = if (kind == CollectibleKind.ICON) 10.5.sp else 12.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 14.sp,
            maxLines = if (kind == CollectibleKind.ICON) 2 else 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(1.dp))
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
private fun TitleEditorSheet(
    currentTitle: String,
    currentRarity: TitleRarity,
    onApply: (String, TitleRarity) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(currentTitle) }
    var rarity by remember { mutableStateOf(currentRarity) }

    MaiSheet(
        onDismiss = onDismiss,
        title = "编辑称号",
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            MaiTextField(
                value = text,
                onValueChange = { if (it.length <= 60) text = it },
                placeholder = "称号文字",
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "稀有度",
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
                TitleRarity.entries.forEach { entry ->
                    MaiChip(
                        text = entry.label,
                        active = rarity == entry,
                        onClick = { rarity = entry },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Surface2),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = "file:///android_asset/mai/b50/shougou/UI_CMN_Shougou_${rarity.assetName}.png",
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .width(248.dp)
                        .height(32.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            MaiPrimaryButton(
                text = "应用称号",
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onApply(text.trim(), rarity)
                    onDismiss()
                },
            )
        }
    }
}

@Composable
private fun ProfileEditorSheet(
    nickname: String,
    rating: Int,
    classRank: Int?,
    courseRank: Int?,
    onApply: (String, Int, Int?, Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    var nicknameDraft by remember { mutableStateOf(nickname) }
    var ratingDraft by remember { mutableStateOf(rating.toString()) }
    var classDraft by remember { mutableStateOf(classRank?.toString().orEmpty()) }
    var courseDraft by remember { mutableStateOf(courseRank?.toString().orEmpty()) }

    MaiSheet(
        onDismiss = onDismiss,
        title = "玩家资料",
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            MaiTextField(
                value = nicknameDraft,
                onValueChange = { if (it.length <= 20) nicknameDraft = it },
                placeholder = "昵称",
            )
            Spacer(Modifier.height(10.dp))
            MaiTextField(
                value = ratingDraft,
                onValueChange = { ratingDraft = it.filter(Char::isDigit).take(5) },
                placeholder = "Rating（0-99999）",
                keyboardType = KeyboardType.Number,
            )
            Spacer(Modifier.height(10.dp))
            MaiTextField(
                value = classDraft,
                onValueChange = { classDraft = it.filter(Char::isDigit).take(2) },
                placeholder = "阶级 0-25（留空不显示）",
                keyboardType = KeyboardType.Number,
            )
            Spacer(Modifier.height(10.dp))
            MaiTextField(
                value = courseDraft,
                onValueChange = { courseDraft = it.filter(Char::isDigit).take(2) },
                placeholder = "段位 0-23（留空不显示）",
                keyboardType = KeyboardType.Number,
            )
            Spacer(Modifier.height(16.dp))
            MaiPrimaryButton(
                text = "应用资料",
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onApply(
                        nicknameDraft.trim().ifBlank { "玩家" },
                        ratingDraft.toIntOrNull()?.coerceIn(0, 99999) ?: 0,
                        classDraft.toIntOrNull()?.takeIf { it in 0..25 },
                        courseDraft.toIntOrNull()?.takeIf { it in 0..23 },
                    )
                    onDismiss()
                },
            )
        }
    }
}
