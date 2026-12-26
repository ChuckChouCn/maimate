package com.maimai.favpoc.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.maimai.favpoc.data.B50ImageGenerator
import com.maimai.favpoc.data.ChartType
import com.maimai.favpoc.data.ImaginaryB50Engine
import com.maimai.favpoc.data.ImaginaryEntry
import com.maimai.favpoc.data.ImaginaryPlan
import com.maimai.favpoc.data.MaiAssets
import com.maimai.favpoc.data.MaiRepository
import com.maimai.favpoc.data.ProberRow
import com.maimai.favpoc.data.SETTING_IMAGINARY_PLANS
import com.maimai.favpoc.data.ScoreRow
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.data.calcChartRating
import com.maimai.favpoc.data.chartOptions
import com.maimai.favpoc.data.computeB50
import com.maimai.favpoc.data.displayRating
import com.maimai.favpoc.data.formatFcLabel
import com.maimai.favpoc.data.formatRating
import com.maimai.favpoc.data.hasNewChart
import com.maimai.favpoc.data.hasOldChart
import com.maimai.favpoc.data.matchesCharter
import com.maimai.favpoc.data.matchesMetaQuery
import com.maimai.favpoc.data.getCoefficient
import com.maimai.favpoc.data.isChartNew
import com.maimai.favpoc.data.newId
import com.maimai.favpoc.data.nowIso
import com.maimai.favpoc.data.ratingTitle
import com.maimai.favpoc.platform.PlatformActions
import com.maimai.favpoc.ui.components.ChartSpecRow
import com.maimai.favpoc.ui.components.EmptyState
import com.maimai.favpoc.ui.components.Jacket
import com.maimai.favpoc.ui.components.MaiCard
import com.maimai.favpoc.ui.components.MaiChip
import com.maimai.favpoc.ui.components.MaiConfirmDialog
import com.maimai.favpoc.ui.components.MaiDangerButton
import com.maimai.favpoc.ui.components.MaiGhostButton
import com.maimai.favpoc.ui.components.MaiIconButton
import com.maimai.favpoc.ui.components.MaiPrimaryButton
import com.maimai.favpoc.ui.components.MaiPromptDialog
import com.maimai.favpoc.ui.components.MaiSearchBar
import com.maimai.favpoc.ui.components.MaiSheet
import com.maimai.favpoc.ui.components.SectionTitle
import com.maimai.favpoc.ui.components.SongChartSummaryRow
import com.maimai.favpoc.ui.components.formatDateTime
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
import com.maimai.favpoc.ui.theme.Violet
import com.maimai.favpoc.ui.theme.toComposeColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ImaginaryTab(val label: String) {
    ALL("全部"),
    B35("B35 老版本"),
    B15("B15 新版本"),
}

private enum class PickerPoolFilter(val label: String) {
    ALL("全部"),
    OLD("老版本 B35"),
    NEW("新版本 B15"),
}

private data class ImaginaryPosterState(
    val bitmap: Bitmap,
    val uri: Uri,
    val path: String,
    val title: String,
)

@Composable
fun ImaginaryB50Tool(
    repo: MaiRepository,
    songs: List<Song>,
    scores: List<ScoreRow>,
    prober: ProberRow?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by repo.settings.collectAsStateWithLifecycle()
    val songMap = remember(songs) { songs.associateBy { it.id } }

    val savedPlans = remember(settings[SETTING_IMAGINARY_PLANS]) {
        ImaginaryB50Engine.parsePlans(settings[SETTING_IMAGINARY_PLANS])
    }

    var editingPlan by remember { mutableStateOf<ImaginaryPlan?>(null) }
    var editingIsNew by remember { mutableStateOf(false) }
    var generating by remember { mutableStateOf(false) }
    var savedPoster by remember { mutableStateOf<ImaginaryPosterState?>(null) }

    fun dismissPoster() {
        val old = savedPoster
        savedPoster = null
        old?.bitmap?.recycle()
    }

    DisposableEffect(Unit) {
        onDispose {
            savedPoster?.bitmap?.recycle()
            savedPoster = null
        }
    }

    fun exportPoster(plan: ImaginaryPlan) {
        if (generating) return
        val computed = ImaginaryB50Engine.compute(plan.entries, songMap)
        if (computed.summary.b35.isEmpty() && computed.summary.b15.isEmpty()) {
            Toast.makeText(context, "请先往假想记录里添加至少一首歌", Toast.LENGTH_SHORT).show()
            return
        }
        generating = true
        scope.launch {
            try {
                val bmp = B50ImageGenerator.generate(
                    context = context,
                    prober = prober,
                    summary = computed.summary,
                    songsById = songMap,
                    headerTag = "假想时刻 · ${plan.name}",
                )
                val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val fileName = "imaginary_b50_$ts.png"
                val (uri, path) = withContext(Dispatchers.IO) {
                    PlatformActions.saveBitmapToPictures(context, fileName, bmp)
                }
                savedPoster?.bitmap?.recycle()
                savedPoster = ImaginaryPosterState(
                    bitmap = bmp,
                    uri = uri,
                    path = path,
                    title = plan.name,
                )
            } catch (e: Exception) {
                Toast.makeText(context, "生成假想 B50 图片失败: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                generating = false
            }
        }
    }

    val currentPlan = editingPlan
    if (currentPlan != null) {
        ImaginaryPlanEditor(
            repo = repo,
            initialPlan = currentPlan,
            isNewDraft = editingIsNew,
            songs = songs,
            songMap = songMap,
            scores = scores,
            prober = prober,
            generatingPoster = generating,
            onSaved = { saved ->
                editingPlan = saved
                editingIsNew = false
            },
            onExportPoster = { plan -> exportPoster(plan) },
            onBack = {
                editingPlan = null
                editingIsNew = false
            },
        )
    } else {
        ImaginaryPlansOverview(
            repo = repo,
            plans = savedPlans,
            songs = songs,
            songMap = songMap,
            scores = scores,
            generatingPoster = generating,
            onCreateBlank = { name ->
                val draft = ImaginaryPlan(
                    id = newId("imag"),
                    name = name,
                    entries = emptyList(),
                    updatedAt = nowIso(),
                )
                editingPlan = draft
                editingIsNew = true
            },
            onCreateFromB50 = { name ->
                val imported = ImaginaryB50Engine.importFromCurrentB50(scores, songMap, prober)
                val plan = ImaginaryPlan(
                    id = newId("imag"),
                    name = name,
                    entries = imported,
                    updatedAt = nowIso(),
                )
                scope.launch {
                    repo.saveImaginaryPlan(plan)
                    editingPlan = plan
                    editingIsNew = false
                }
            },
            onOpenPlan = { plan ->
                editingPlan = plan
                editingIsNew = false
            },
            onExportPoster = { plan -> exportPoster(plan) },
            onBack = onBack,
        )
    }

    savedPoster?.let { poster ->
        AlertDialog(
            onDismissRequest = ::dismissPoster,
            containerColor = SurfaceWhite,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    "假想 B50 长图已保存",
                    color = InkText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "${poster.title} · ${poster.path}",
                        color = Muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Image(
                        bitmap = poster.bitmap.asImageBitmap(),
                        contentDescription = "假想 B50 长图预览",
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(0.8.dp, Line.copy(alpha = 0.1f), RoundedCornerShape(14.dp)),
                        contentScale = ContentScale.Fit,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { PlatformActions.shareImage(context, poster.uri) }) {
                    Icon(
                        Icons.Rounded.Share,
                        contentDescription = null,
                        tint = Pink,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("分享图片", color = Pink, fontWeight = FontWeight.Black)
                }
            },
            dismissButton = {
                TextButton(onClick = ::dismissPoster) {
                    Text("完成", color = SubText, fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

@Composable
private fun ImaginaryPlansOverview(
    repo: MaiRepository,
    plans: List<ImaginaryPlan>,
    songs: List<Song>,
    songMap: Map<Int, Song>,
    scores: List<ScoreRow>,
    generatingPoster: Boolean,
    onCreateBlank: (String) -> Unit,
    onCreateFromB50: (String) -> Unit,
    onOpenPlan: (ImaginaryPlan) -> Unit,
    onExportPoster: (ImaginaryPlan) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var createMode by remember { mutableStateOf<String?>(null) } // "blank" or "b50"
    var menuPlanId by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<ImaginaryPlan?>(null) }
    var deleteTarget by remember { mutableStateOf<ImaginaryPlan?>(null) }

    val hasRealB50 = scores.isNotEmpty()
    val defaultPlanName = remember(plans.size) { "假想时刻 #${plans.size + 1}" }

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
                    "假想 Rating",
                    color = InkText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    "自由搭配 35 首老版本 + 15 首新版本，绘制目标 B50",
                    color = Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            item(key = "intro") {
                MaiCard(contentPadding = PaddingValues(15.dp)) {
                    Text(
                        "开启假想时刻",
                        color = InkText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "随心选择曲目并填上目标达成率，凑齐你的理想 B35 + B15，一键生成假想 B50 长图并保存每次记录。",
                        color = Muted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 16.5.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        MaiPrimaryButton(
                            text = "空白新建",
                            icon = Icons.Rounded.Add,
                            modifier = Modifier.weight(1f),
                            onClick = { createMode = "blank" },
                        )
                        if (hasRealB50) {
                            MaiGhostButton(
                                text = "基于当前 B50",
                                icon = Icons.Rounded.Download,
                                modifier = Modifier.weight(1f),
                                onClick = { createMode = "b50" },
                            )
                        }
                    }
                }
            }

            if (plans.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        title = "还没有保存的假想记录",
                        desc = "点上方「空白新建」或「基于当前 B50」创建你的第一份假想 B50 蓝图。",
                        icon = Icons.Rounded.AutoAwesome,
                    )
                }
            } else {
                item(key = "header") {
                    SectionTitle(text = "已保存的假想记录 (${plans.size})")
                }

                items(plans, key = { it.id }) { plan ->
                    val computed = remember(plan.entries, songs) {
                        ImaginaryB50Engine.compute(plan.entries, songMap)
                    }
                    val titleBadge = ratingTitle(computed.summary.totalRating)
                    val previewEntries = remember(computed) {
                        (computed.summary.b35.take(4) + computed.summary.b15.take(2)).take(6)
                    }

                    MaiCard(
                        onClick = { onOpenPlan(plan) },
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        plan.name,
                                        color = InkText,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Black,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    Spacer(Modifier.width(7.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(titleBadge.color.toComposeColor().copy(alpha = 0.16f))
                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            titleBadge.name,
                                            color = titleBadge.color.toComposeColor(),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Black,
                                        )
                                    }
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    "保存于 ${formatDateTime(plan.updatedAt)}",
                                    color = Muted,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            Text(
                                formatRating(computed.summary.totalRating),
                                color = Pink,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Black,
                            )
                            Box {
                                MaiIconButton(
                                    icon = Icons.Rounded.MoreVert,
                                    contentDescription = "更多操作",
                                    modifier = Modifier
                                        .padding(start = 6.dp)
                                        .size(32.dp),
                                    onClick = { menuPlanId = plan.id },
                                )
                                DropdownMenu(
                                    expanded = menuPlanId == plan.id,
                                    onDismissRequest = { menuPlanId = null },
                                    modifier = Modifier.background(SurfaceWhite),
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("重命名", fontWeight = FontWeight.SemiBold) },
                                        leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = SubText) },
                                        onClick = {
                                            menuPlanId = null
                                            renameTarget = plan
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("复制一份", fontWeight = FontWeight.SemiBold) },
                                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, tint = SubText) },
                                        onClick = {
                                            menuPlanId = null
                                            scope.launch {
                                                repo.saveImaginaryPlan(
                                                    plan.copy(
                                                        id = newId("imag"),
                                                        name = "${plan.name} 副本",
                                                        updatedAt = nowIso(),
                                                    ),
                                                )
                                                Toast.makeText(context, "已复制假想记录", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("删除", color = Danger, fontWeight = FontWeight.Bold) },
                                        leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = Danger) },
                                        onClick = {
                                            menuPlanId = null
                                            deleteTarget = plan
                                        },
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Surface2)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    "老版本 ${computed.summary.b35.size}/35 · ${computed.summary.b35Sum}",
                                    color = InkText,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Surface2)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    "新版本 ${computed.summary.b15.size}/15 · ${computed.summary.b15Sum}",
                                    color = InkText,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        if (previewEntries.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                previewEntries.forEach { row ->
                                    Jacket(
                                        song = songMap[row.songId],
                                        songId = row.songId,
                                        modifier = Modifier.size(34.dp),
                                        corner = 8.dp,
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Teal.copy(alpha = 0.12f))
                                        .clickable(enabled = !generatingPoster) { onExportPoster(plan) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Rounded.Image,
                                        contentDescription = "生成 B50 图",
                                        tint = Teal,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        if (generatingPoster) "生成中" else "B50 图",
                                        color = Teal,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    MaiPromptDialog(
        open = createMode != null,
        title = if (createMode == "b50") "基于当前 B50 新建假想" else "新建假想记录",
        placeholder = "例如：冲刺 15000 / 明年目标",
        initial = defaultPlanName,
        confirmText = "进入假想时刻",
        onDismiss = { createMode = null },
        onConfirm = { name ->
            val mode = createMode
            createMode = null
            if (mode == "b50") onCreateFromB50(name) else onCreateBlank(name)
        },
    )

    renameTarget?.let { target ->
        MaiPromptDialog(
            open = true,
            title = "重命名假想记录",
            placeholder = "输入新名称",
            initial = target.name,
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                renameTarget = null
                scope.launch {
                    repo.saveImaginaryPlan(target.copy(name = name, updatedAt = nowIso()))
                }
            },
        )
    }

    deleteTarget?.let { target ->
        MaiConfirmDialog(
            open = true,
            title = "删除假想记录",
            message = "确定要删除「${target.name}」吗？此操作无法撤销。",
            confirmText = "删除",
            danger = true,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                deleteTarget = null
                scope.launch { repo.deleteImaginaryPlan(target.id) }
            },
        )
    }
}

@Composable
private fun ImaginaryPlanEditor(
    repo: MaiRepository,
    initialPlan: ImaginaryPlan,
    isNewDraft: Boolean,
    songs: List<Song>,
    songMap: Map<Int, Song>,
    scores: List<ScoreRow>,
    prober: ProberRow?,
    generatingPoster: Boolean,
    onSaved: (ImaginaryPlan) -> Unit,
    onExportPoster: (ImaginaryPlan) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var planName by remember(initialPlan.id) { mutableStateOf(initialPlan.name) }
    var entries by remember(initialPlan.id) { mutableStateOf(initialPlan.entries) }
    var dirty by remember(initialPlan.id) { mutableStateOf(isNewDraft) }
    var activeTabName by rememberSaveable { mutableStateOf(ImaginaryTab.ALL.name) }
    var pickerOpen by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<ImaginaryEntry?>(null) }
    var renameOpen by remember { mutableStateOf(false) }
    var saveAsOpen by remember { mutableStateOf(false) }
    var leaveConfirmOpen by remember { mutableStateOf(false) }

    val activeTab = ImaginaryTab.valueOf(activeTabName)
    val computed = remember(entries, songMap) { ImaginaryB50Engine.compute(entries, songMap) }
    val realTotal = remember(scores, songMap, prober) {
        if (prober != null || scores.isNotEmpty()) computeB50(scores, songMap, prober).totalRating else 0
    }

    val entryByKey = remember(entries) { entries.associateBy { it.key() } }
    val b35Count = computed.b35Count
    val b15Count = computed.b15Count

    fun saveCurrent(showToast: Boolean = true, onAfter: ((ImaginaryPlan) -> Unit)? = null) {
        val updated = ImaginaryPlan(
            id = initialPlan.id,
            name = planName.ifBlank { "未命名假想" },
            entries = entries,
            updatedAt = nowIso(),
        )
        scope.launch {
            repo.saveImaginaryPlan(updated)
            dirty = false
            onSaved(updated)
            if (showToast) {
                Toast.makeText(context, "已保存「${updated.name}」", Toast.LENGTH_SHORT).show()
            }
            onAfter?.invoke(updated)
        }
    }

    fun handleBack() {
        when {
            pickerOpen -> pickerOpen = false
            editingEntry != null -> editingEntry = null
            dirty -> leaveConfirmOpen = true
            else -> onBack()
        }
    }

    BackHandler(onBack = ::handleBack)

    fun upsertEntry(newEntry: ImaginaryEntry, replaceLowestIfFull: Boolean = false) {
        val song = songMap[newEntry.songId]
        val isNew = isChartNew(song, newEntry.chartType, newEntry.levelIndex)
        val key = newEntry.key()

        if (entryByKey.containsKey(key)) {
            entries = entries.map { if (it.key() == key) newEntry else it }
            dirty = true
            return
        }

        val currentPoolRows = if (isNew) computed.summary.b15 else computed.summary.b35
        val limit = if (isNew) ImaginaryB50Engine.B15_LIMIT else ImaginaryB50Engine.B35_LIMIT

        if (currentPoolRows.size < limit) {
            entries = entries + newEntry
            dirty = true
        } else if (replaceLowestIfFull) {
            val lowestKey = currentPoolRows.lastOrNull()?.key
            entries = entries.filterNot { it.key() == lowestKey } + newEntry
            dirty = true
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
                onClick = ::handleBack,
            )
            Spacer(Modifier.width(10.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { renameOpen = true }
                    .padding(vertical = 2.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        planName,
                        color = InkText,
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        Icons.Rounded.Edit,
                        contentDescription = "改名",
                        tint = Muted,
                        modifier = Modifier.size(13.dp),
                    )
                }
                Text(
                    "假想时刻 · ${entries.size}/50 首" + if (dirty) " · 未保存" else " · 已保存",
                    color = if (dirty) Orange else Muted,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.width(6.dp))
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (dirty) Pink else SurfaceWhite)
                    .border(
                        0.8.dp,
                        if (dirty) Pink else Line.copy(alpha = 0.12f),
                        CircleShape,
                    )
                    .clickable { saveCurrent(showToast = true) }
                    .padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.Save,
                    contentDescription = "保存记录",
                    tint = if (dirty) Color.White else InkText,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "保存",
                    color = if (dirty) Color.White else InkText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            Spacer(Modifier.width(6.dp))
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (generatingPoster) Teal.copy(alpha = 0.55f) else Teal)
                    .clickable(enabled = !generatingPoster) {
                        val snapshot = ImaginaryPlan(
                            id = initialPlan.id,
                            name = planName.ifBlank { "未命名假想" },
                            entries = entries,
                            updatedAt = nowIso(),
                        )
                        onExportPoster(snapshot)
                    }
                    .padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (generatingPoster) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(13.dp),
                    )
                } else {
                    Icon(
                        Icons.Rounded.Image,
                        contentDescription = "生成 B50 图",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    if (generatingPoster) "生成中" else "出图",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Summary Card ------------------------------------------------
            item(key = "summary") {
                val summary = computed.summary
                val rankTitle = ratingTitle(summary.totalRating)
                MaiCard(contentPadding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "假想总 Rating",
                                    color = Muted,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(rankTitle.color.toComposeColor().copy(alpha = 0.16f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        rankTitle.name,
                                        color = rankTitle.color.toComposeColor(),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Black,
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                formatRating(summary.totalRating),
                                color = Pink,
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = (-0.5).sp,
                            )
                            if (realTotal > 0) {
                                val delta = summary.totalRating - realTotal
                                Text(
                                    when {
                                        delta > 0 -> "比当前真实 ${formatRating(realTotal)} 高 +$delta 分"
                                        delta < 0 -> "比当前真实 ${formatRating(realTotal)} 低 $delta 分"
                                        else -> "与当前真实 ${formatRating(realTotal)} 持平"
                                    },
                                    color = if (delta >= 0) Teal else Muted,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Pink)
                                    .clickable { pickerOpen = true }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    "添加曲目",
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                            if (entries.isNotEmpty()) {
                                Text(
                                    "另存为新记录",
                                    color = Violet,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { saveAsOpen = true }
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ImaginaryPoolPill(
                            title = "B35 老版本 (${b35Count}/35)",
                            sum = summary.b35Sum,
                            sub = "均 ${String.format(Locale.US, "%.1f", summary.b35Avg)} · 地板 ${summary.b35Floor}",
                            accent = Pink,
                            modifier = Modifier.weight(1f),
                        )
                        ImaginaryPoolPill(
                            title = "B15 新版本 (${b15Count}/15)",
                            sum = summary.b15Sum,
                            sub = "均 ${String.format(Locale.US, "%.1f", summary.b15Avg)} · 地板 ${summary.b15Floor}",
                            accent = Sky,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (scores.isNotEmpty() && entries.isEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        MaiGhostButton(
                            text = "一键导入当前真实 B50 作为起点",
                            icon = Icons.Rounded.Download,
                            onClick = {
                                entries = ImaginaryB50Engine.importFromCurrentB50(scores, songMap, prober)
                                dirty = true
                            },
                        )
                    }
                }
            }

            // Pool tabs ---------------------------------------------------
            item(key = "tabs") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    MaiChip(
                        text = "全部 (${b35Count + b15Count}/50)",
                        active = activeTab == ImaginaryTab.ALL,
                        onClick = { activeTabName = ImaginaryTab.ALL.name },
                    )
                    MaiChip(
                        text = "B35 老版本 ($b35Count/35)",
                        active = activeTab == ImaginaryTab.B35,
                        onClick = { activeTabName = ImaginaryTab.B35.name },
                    )
                    MaiChip(
                        text = "B15 新版本 ($b15Count/15)",
                        active = activeTab == ImaginaryTab.B15,
                        onClick = { activeTabName = ImaginaryTab.B15.name },
                    )
                }
            }

            if (entries.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        title = "还没有添加假想曲目",
                        desc = "点击「添加曲目」随便选一首老版本或新版本歌曲，填上假想达成率看看能拿多少 Rating。",
                        icon = Icons.Rounded.AutoAwesome,
                        action = {
                            MaiPrimaryButton(
                                text = "添加第一首歌",
                                icon = Icons.Rounded.Add,
                                onClick = { pickerOpen = true },
                            )
                        },
                    )
                }
            } else {
                val showB35 = activeTab == ImaginaryTab.ALL || activeTab == ImaginaryTab.B35
                val showB15 = activeTab == ImaginaryTab.ALL || activeTab == ImaginaryTab.B15

                if (showB35) {
                    item(key = "header_b35") {
                        SectionTitle(
                            text = "B35 老版本 (${computed.summary.b35.size}/35)",
                            action = {
                                Text(
                                    "合计 ${computed.summary.b35Sum}",
                                    color = Pink,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            },
                        )
                    }
                    if (computed.summary.b35.isEmpty()) {
                        item(key = "empty_b35") {
                            Text(
                                "暂无老版本曲目，点击「添加曲目」补充 35 首老版本歌曲。",
                                color = Muted,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(vertical = 4.dp),
                            )
                        }
                    } else {
                        itemsIndexed(
                            computed.summary.b35,
                            key = { _, row -> "ib35_${row.key}" },
                        ) { idx, row ->
                            val song = songMap[row.songId]
                            ImaginaryScoreRowCard(
                                rank = idx + 1,
                                row = row,
                                song = song,
                                poolLabel = "B35",
                                onClick = {
                                    editingEntry = entryByKey[row.key]
                                },
                            )
                        }
                    }
                }

                if (showB15) {
                    item(key = "header_b15") {
                        SectionTitle(
                            text = "B15 新版本 (${computed.summary.b15.size}/15)",
                            action = {
                                Text(
                                    "合计 ${computed.summary.b15Sum}",
                                    color = Teal,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            },
                        )
                    }
                    if (computed.summary.b15.isEmpty()) {
                        item(key = "empty_b15") {
                            Text(
                                "暂无新版本曲目，点击「添加曲目」补充 15 首新版本歌曲。",
                                color = Muted,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(vertical = 4.dp),
                            )
                        }
                    } else {
                        itemsIndexed(
                            computed.summary.b15,
                            key = { _, row -> "ib15_${row.key}" },
                        ) { idx, row ->
                            val song = songMap[row.songId]
                            ImaginaryScoreRowCard(
                                rank = idx + 1,
                                row = row,
                                song = song,
                                poolLabel = "B15",
                                onClick = {
                                    editingEntry = entryByKey[row.key]
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (pickerOpen) {
        val defaultPool = when (activeTab) {
            ImaginaryTab.B35 -> PickerPoolFilter.OLD
            ImaginaryTab.B15 -> PickerPoolFilter.NEW
            ImaginaryTab.ALL -> PickerPoolFilter.ALL
        }
        ImaginarySongPickerSheet(
            songs = songs,
            songMap = songMap,
            scores = scores,
            existingEntries = entries,
            b35Summary = computed.summary.b35,
            b15Summary = computed.summary.b15,
            initialPoolFilter = defaultPool,
            onAdd = { entry, replaceLowest ->
                upsertEntry(entry, replaceLowestIfFull = replaceLowest)
                pickerOpen = false
            },
            onDismiss = { pickerOpen = false },
        )
    }

    editingEntry?.let { current ->
        val song = songMap[current.songId]
        ImaginaryEntryEditorSheet(
            entry = current,
            song = song,
            scores = scores,
            onSave = { updated ->
                entries = entries.filterNot { it.key() == current.key() || it.key() == updated.key() } + updated
                dirty = true
                editingEntry = null
            },
            onRemove = {
                entries = entries.filterNot { it.key() == current.key() }
                dirty = true
                editingEntry = null
            },
            onDismiss = { editingEntry = null },
        )
    }

    MaiPromptDialog(
        open = renameOpen,
        title = "修改假想名称",
        placeholder = "输入方案名称",
        initial = planName,
        onDismiss = { renameOpen = false },
        onConfirm = { newName ->
            renameOpen = false
            planName = newName
            dirty = true
        },
    )

    MaiPromptDialog(
        open = saveAsOpen,
        title = "另存为新记录",
        placeholder = "输入新记录名称",
        initial = "$planName 2",
        confirmText = "保存新记录",
        onDismiss = { saveAsOpen = false },
        onConfirm = { newName ->
            saveAsOpen = false
            val copyPlan = ImaginaryPlan(
                id = newId("imag"),
                name = newName,
                entries = entries,
                updatedAt = nowIso(),
            )
            scope.launch {
                repo.saveImaginaryPlan(copyPlan)
                planName = newName
                dirty = false
                onSaved(copyPlan)
                Toast.makeText(context, "已另存为「$newName」", Toast.LENGTH_SHORT).show()
            }
        },
    )

    MaiConfirmDialog(
        open = leaveConfirmOpen,
        title = "保存本次假想修改？",
        message = "当前「$planName」有尚未保存的改动，是否保存后再返回记录列表？",
        confirmText = "保存并返回",
        cancelText = "直接放弃",
        onDismiss = {
            leaveConfirmOpen = false
            onBack()
        },
        onConfirm = {
            leaveConfirmOpen = false
            saveCurrent(showToast = true) { onBack() }
        },
    )
}

@Composable
private fun ImaginaryPoolPill(
    title: String,
    sum: Int,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .background(Surface2)
            .padding(horizontal = 11.dp, vertical = 9.dp),
    ) {
        Text(title, color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(2.dp))
        Text(formatRating(sum), color = InkText, fontSize = 18.sp, fontWeight = FontWeight.Black)
        Text(sub, color = Muted, fontSize = 9.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ImaginaryScoreRowCard(
    rank: Int,
    row: ScoreRow,
    song: Song?,
    poolLabel: String,
    onClick: () -> Unit,
) {
    val chart = song?.chart(row.chartType, row.levelIndex)
    MaiCard(
        onClick = onClick,
        contentPadding = PaddingValues(11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "#$rank",
                color = if (poolLabel == "B15") Teal else Pink,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.width(28.dp),
            )
            Jacket(song = song, songId = row.songId, modifier = Modifier.size(46.dp), corner = 10.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    song?.title ?: "#${row.songId}",
                    color = InkText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                ChartSpecRow(
                    type = row.chartType,
                    levelIndex = row.levelIndex,
                    ds = chart?.ds,
                    fitDs = chart?.fitDs,
                    compact = true,
                )
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MaiAssets.rankIcon(row.rate)?.let { icon ->
                        AsyncImage(
                            model = icon,
                            contentDescription = row.rate,
                            modifier = Modifier.height(14.dp),
                            contentScale = ContentScale.Fit,
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        String.format(Locale.US, "%.4f%%", row.achievements),
                        color = SubText,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    formatFcLabel(row.fc)?.let { fc ->
                        Spacer(Modifier.width(5.dp))
                        Text(
                            fc,
                            color = Orange,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Black,
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "${row.displayRating()}",
                    color = InkText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    "点此调整",
                    color = Muted,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

private data class ImaginaryPickerEntry(val song: Song, val chartType: ChartType)

@Composable
private fun ImaginarySongPickerSheet(
    songs: List<Song>,
    songMap: Map<Int, Song>,
    scores: List<ScoreRow>,
    existingEntries: List<ImaginaryEntry>,
    b35Summary: List<ScoreRow>,
    b15Summary: List<ScoreRow>,
    initialPoolFilter: PickerPoolFilter,
    onAdd: (ImaginaryEntry, replaceLowest: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var poolFilter by remember { mutableStateOf(initialPoolFilter) }
    var selectedEntry by remember { mutableStateOf<ImaginaryPickerEntry?>(null) }
    val selectedSong = selectedEntry?.song

    var selectedFc by remember { mutableStateOf<String?>(null) }
    val selection = rememberChartSelection(
        song = selectedSong,
        initialTarget = 100.5,
        typeFilter = selectedEntry?.chartType,
    )
    var achInput by remember(selectedEntry) { mutableStateOf("100.5") }

    val existingKeySet = remember(existingEntries) { existingEntries.map { it.key() }.toSet() }
    val filteredEntries = remember(songs, query, poolFilter) {
        val q = query.trim().lowercase()
        val out = ArrayList<ImaginaryPickerEntry>()
        for (song in songs) {
            val metaMatch = song.matchesMetaQuery(q)
            for (type in ChartType.entries) {
                val charts = song.chartsOf(type)
                if (charts.isEmpty()) continue
                val matchesPool = when (poolFilter) {
                    PickerPoolFilter.ALL -> true
                    PickerPoolFilter.OLD -> hasOldChart(song, type)
                    PickerPoolFilter.NEW -> hasNewChart(song, type)
                }
                if (!matchesPool) continue
                if (!metaMatch && charts.none { matchesCharter(it.charter, q) }) continue
                out.add(ImaginaryPickerEntry(song, type))
                if (out.size >= 80) return@remember out
            }
        }
        out
    }

    MaiSheet(onDismiss = onDismiss, fullHeight = true) {
        if (selectedSong == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("选择假想曲目", color = InkText, fontSize = 19.sp, fontWeight = FontWeight.Black)
                    Text(
                        "B35 ${b35Summary.size}/35 · B15 ${b15Summary.size}/15",
                        color = Muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                MaiIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "关闭",
                    modifier = Modifier.size(34.dp),
                    onClick = onDismiss,
                )
            }
            Spacer(Modifier.height(10.dp))
            MaiSearchBar(
                value = query,
                onValueChange = { query = it },
                placeholder = "搜索歌名，别名，谱师",
                containerColor = Surface2,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                PickerPoolFilter.entries.forEach { pf ->
                    MaiChip(
                        text = pf.label,
                        active = poolFilter == pf,
                        onClick = { poolFilter = pf },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(filteredEntries, key = { "${it.song.id}_${it.chartType.name}" }) { entry ->
                    val song = entry.song
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                selectedEntry = entry
                                achInput = "100.5"
                                selectedFc = null
                            }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Jacket(song = song, modifier = Modifier.size(48.dp), corner = 11.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                song.title,
                                color = InkText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                song.artist.ifBlank { "未知曲师" },
                                color = Muted,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(4.dp))
                            SongChartSummaryRow(
                                song = song,
                                compact = true,
                                typeFilter = entry.chartType,
                            )
                        }
                    }
                }
            }
        } else {
            val song = selectedSong!!
            val chosen = selection.selected
            val chosenOpt = selection.option
            val ach = (achInput.toDoubleOrNull() ?: 100.5).coerceIn(0.0, 101.0)
            val previewRating = chosenOpt?.let { calcChartRating(it.ds, ach, selectedFc) } ?: 0
            val isNew = chosen?.let { isChartNew(song, it.type, it.levelIndex) } ?: false
            val targetPoolRows = if (isNew) b15Summary else b35Summary
            val poolLimit = if (isNew) ImaginaryB50Engine.B15_LIMIT else ImaginaryB50Engine.B35_LIMIT
            val alreadyInPlan = chosen != null && "${song.id}:${chosen.type.name}:${chosen.levelIndex}" in existingKeySet
            val poolFull = !alreadyInPlan && targetPoolRows.size >= poolLimit
            val lowestRow = targetPoolRows.lastOrNull()
            val lowestSongTitle = lowestRow?.let { songMap[it.songId]?.title ?: "#${it.songId}" }

            Row(verticalAlignment = Alignment.CenterVertically) {
                MaiIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    modifier = Modifier.size(34.dp),
                    onClick = { selectedEntry = null },
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        song.title,
                        color = InkText,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${if (isNew) "计入 B15 新版本" else "计入 B35 老版本"} · 单曲 Rating $previewRating",
                        color = if (isNew) Teal else Pink,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Jacket(song = song, modifier = Modifier.size(44.dp), corner = 11.dp)
            }

            Spacer(Modifier.height(10.dp))
            LazyColumn(modifier = Modifier.weight(1f)) {
                item {
                    ChartSelector(
                        song = song,
                        scores = scores,
                        selection = selection,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            AchievementAndFcEditor(
                achInput = achInput,
                onAchChange = { achInput = it },
                fc = selectedFc,
                onFcChange = { selectedFc = it },
                previewRating = previewRating,
            )

            if (poolFull && lowestRow != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "${if (isNew) "B15" else "B35"} 已满 $poolLimit 首，点击加入将替换最低分「$lowestSongTitle (${lowestRow.displayRating()})」",
                    color = Orange,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MaiGhostButton(
                    text = "换首歌",
                    modifier = Modifier.weight(1f),
                    onClick = { selectedEntry = null },
                )
                MaiPrimaryButton(
                    text = when {
                        alreadyInPlan -> "更新该曲成绩"
                        poolFull -> "替换最低分加入"
                        else -> "加入假想 B50"
                    },
                    modifier = Modifier.weight(1f),
                    enabled = chosen != null,
                    onClick = {
                        val c = chosen ?: return@MaiPrimaryButton
                        onAdd(
                            ImaginaryEntry(
                                songId = song.id,
                                chartType = c.type,
                                levelIndex = c.levelIndex,
                                achievements = ach,
                                fc = selectedFc,
                            ),
                            poolFull,
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun ImaginaryEntryEditorSheet(
    entry: ImaginaryEntry,
    song: Song?,
    scores: List<ScoreRow>,
    onSave: (ImaginaryEntry) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val selection = remember(entry) {
        ChartSelectionState(
            song = song,
            initial = SelectedChart(entry.chartType, entry.levelIndex),
            initialTarget = entry.achievements,
        )
    }
    var achInput by remember(entry) {
        mutableStateOf(
            if (entry.achievements % 1.0 == 0.0) {
                String.format(Locale.US, "%.1f", entry.achievements)
            } else {
                String.format(Locale.US, "%.4f", entry.achievements).trimEnd('0').trimEnd('.')
            },
        )
    }
    var fc by remember(entry) { mutableStateOf(entry.fc) }

    val chosen = selection.selected ?: SelectedChart(entry.chartType, entry.levelIndex)
    val chosenOpt = selection.option
    val ach = (achInput.toDoubleOrNull() ?: entry.achievements).coerceIn(0.0, 101.0)
    val previewRating = chosenOpt?.let { calcChartRating(it.ds, ach, fc) } ?: 0

    MaiSheet(onDismiss = onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Jacket(song = song, songId = entry.songId, modifier = Modifier.size(48.dp), corner = 11.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    song?.title ?: "#${entry.songId}",
                    color = InkText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "假想单曲 Rating：$previewRating",
                    color = Pink,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            MaiIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "关闭",
                modifier = Modifier.size(34.dp),
                onClick = onDismiss,
            )
        }

        if (song != null && chartOptions(song).isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            ChartSelector(
                song = song,
                scores = scores,
                selection = selection,
                modifier = Modifier
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState()),
            )
        }

        Spacer(Modifier.height(10.dp))
        AchievementAndFcEditor(
            achInput = achInput,
            onAchChange = { achInput = it },
            fc = fc,
            onFcChange = { fc = it },
            previewRating = previewRating,
        )

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            MaiDangerButton(
                text = "移出",
                icon = Icons.Rounded.Delete,
                modifier = Modifier.weight(0.8f),
                onClick = onRemove,
            )
            MaiPrimaryButton(
                text = "保存修改",
                modifier = Modifier.weight(1.2f),
                onClick = {
                    onSave(
                        entry.copy(
                            chartType = chosen.type,
                            levelIndex = chosen.levelIndex,
                            achievements = ach,
                            fc = fc,
                        ),
                    )
                },
            )
        }
    }
}

@Composable
private fun AchievementAndFcEditor(
    achInput: String,
    onAchChange: (String) -> Unit,
    fc: String?,
    onFcChange: (String?) -> Unit,
    previewRating: Int,
) {
    val parsed = (achInput.toDoubleOrNull() ?: 100.5).coerceIn(0.0, 101.0)
    val rank = getCoefficient(parsed).rank

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Surface2)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "假想达成率 (%)",
                color = SubText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f),
            )
            MaiAssets.rankIcon(rank)?.let { icon ->
                AsyncImage(
                    model = icon,
                    contentDescription = rank,
                    modifier = Modifier.height(16.dp),
                    contentScale = ContentScale.Fit,
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                "$previewRating 分",
                color = Pink,
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White)
                    .border(0.9.dp, Line.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicTextField(
                    value = achInput,
                    onValueChange = onAchChange,
                    singleLine = true,
                    cursorBrush = SolidColor(Pink),
                    textStyle = TextStyle(
                        color = InkText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center,
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("100.5", "100.0", "99.5", "99.0", "98.0", "97.0").forEach { preset ->
                    MaiChip(
                        text = "$preset%",
                        active = achInput == preset,
                        onClick = { onAchChange(preset) },
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("FC 标志", color = Muted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            listOf(null to "无", "fc" to "FC", "fcp" to "FC+", "ap" to "AP", "app" to "AP+").forEach { (value, label) ->
                MaiChip(
                    text = label,
                    active = fc == value,
                    onClick = { onFcChange(value) },
                )
            }
        }
    }
}
