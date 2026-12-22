package com.maimai.favpoc.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.maimai.favpoc.data.B50ImageGenerator
import com.maimai.favpoc.data.ChartType
import com.maimai.favpoc.data.MaiAssets
import com.maimai.favpoc.data.ProberRow
import com.maimai.favpoc.data.ScoreRow
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.data.apRatingBonus
import com.maimai.favpoc.data.computeB50
import com.maimai.favpoc.data.displayRating
import com.maimai.favpoc.data.difficultyColor
import com.maimai.favpoc.data.difficultyShortName
import com.maimai.favpoc.data.difficultyTextColor
import com.maimai.favpoc.data.formatFcLabel
import com.maimai.favpoc.data.formatFsLabel
import com.maimai.favpoc.data.formatRating
import com.maimai.favpoc.platform.PlatformActions
import com.maimai.favpoc.ui.components.ChartTypeBadge
import com.maimai.favpoc.ui.components.EmptyState
import com.maimai.favpoc.ui.components.Jacket
import com.maimai.favpoc.ui.components.MaiCard
import com.maimai.favpoc.ui.components.MaiChip
import com.maimai.favpoc.ui.components.MaiIconButton
import com.maimai.favpoc.ui.components.PlayerAvatar
import com.maimai.favpoc.ui.components.SectionTitle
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

private enum class B50Tab(val key: String, val label: String) {
    ALL("all", "全部"),
    B35("b35", "B35 旧曲"),
    B15("b15", "B15 新曲"),
}

private data class SavedPosterState(
    val bitmap: Bitmap,
    val uri: Uri,
    val path: String,
)

@Composable
fun B50Screen(
    songs: List<Song>,
    scores: List<ScoreRow>,
    prober: ProberRow?,
    initialFilter: String = "all",
    onOpenSong: (Song, ChartType, Int) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val songMap = remember(songs) { songs.associateBy { it.id } }
    val summary = remember(scores, songMap, prober) { computeB50(scores, songMap, prober) }

    var activeTab by remember(initialFilter) {
        mutableStateOf(B50Tab.entries.firstOrNull { it.key == initialFilter } ?: B50Tab.ALL)
    }
    var generating by remember { mutableStateOf(false) }
    var savedPoster by remember { mutableStateOf<SavedPosterState?>(null) }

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

    BackHandler {
        if (savedPoster != null) dismissPoster() else onClose()
    }

    val playerName = prober?.nickname?.ifBlank { prober.playerName }?.ifBlank { "未绑定玩家" } ?: "未绑定玩家"
    val allEntries = remember(summary) { summary.b35 + summary.b15 }
    val sssPlusCount = remember(allEntries) { allEntries.count { it.achievements >= 100.5 } }
    val apCount = remember(allEntries) {
        allEntries.count {
            val fc = it.fc?.lowercase()
            fc == "ap" || fc == "app"
        }
    }

    fun exportPoster() {
        if (generating) return
        if (allEntries.isEmpty()) {
            Toast.makeText(context, "暂无 B50 成绩可保存", Toast.LENGTH_SHORT).show()
            return
        }
        generating = true
        scope.launch {
            try {
                val bmp = B50ImageGenerator.generate(
                    context = context,
                    prober = prober,
                    summary = summary,
                    songsById = songMap,
                )
                val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val fileName = "b50_$ts.png"
                val (uri, savedPath) = withContext(Dispatchers.IO) {
                    PlatformActions.saveBitmapToPictures(context, fileName, bmp)
                }
                savedPoster?.bitmap?.recycle()
                savedPoster = SavedPosterState(bitmap = bmp, uri = uri, path = savedPath)
            } catch (e: Exception) {
                Toast.makeText(context, "生成 B50 图片失败: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                generating = false
            }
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
        // Top bar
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
                    "B50 歌曲详情",
                    color = InkText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    "$playerName · Rating ${formatRating(summary.totalRating)}",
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
                    .background(if (generating) Pink.copy(alpha = 0.6f) else Pink)
                    .clickable(enabled = !generating) { exportPoster() }
                    .padding(horizontal = 13.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (generating) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp),
                    )
                } else {
                    Icon(
                        Icons.Rounded.Download,
                        contentDescription = "保存 B50 图片",
                        tint = Color.White,
                        modifier = Modifier.size(15.dp),
                    )
                }
                Spacer(Modifier.width(5.dp))
                Text(
                    if (generating) "生成中…" else "存图",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }

        // Filter chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MaiChip(
                text = "全部 (${summary.b35.size + summary.b15.size})",
                active = activeTab == B50Tab.ALL,
                onClick = { activeTab = B50Tab.ALL },
            )
            MaiChip(
                text = "B35 (${summary.b35.size})",
                active = activeTab == B50Tab.B35,
                onClick = { activeTab = B50Tab.B35 },
            )
            MaiChip(
                text = "B15 (${summary.b15.size})",
                active = activeTab == B50Tab.B15,
                onClick = { activeTab = B50Tab.B15 },
            )
        }

        if (allEntries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    title = "暂无 B50 成绩",
                    desc = "请先在首页扫码同步成绩，即可查看当前 B35/B15 并生成高清长图。",
                    icon = Icons.Rounded.AutoAwesome,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "summary") {
                    MaiCard(contentPadding = PaddingValues(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PlayerAvatar(
                                iconId = prober?.iconId,
                                name = playerName,
                                size = 44.dp,
                                corner = 13.dp,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "DX Rating ${formatRating(summary.totalRating)}",
                                    color = InkText,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Black,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "SSS+ ${sssPlusCount} 首  ·  AP ${apCount} 首",
                                    color = Muted,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            B50StatPill(
                                label = "B35 旧曲",
                                main = formatRating(summary.b35Sum),
                                sub = "均 ${String.format(Locale.US, "%.1f", summary.b35Avg)} · 地板 ${summary.b35Floor}",
                                accent = Pink,
                                modifier = Modifier.weight(1f),
                            )
                            B50StatPill(
                                label = "B15 新曲",
                                main = formatRating(summary.b15Sum),
                                sub = "均 ${String.format(Locale.US, "%.1f", summary.b15Avg)} · 地板 ${summary.b15Floor}",
                                accent = Teal,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                if (activeTab == B50Tab.ALL || activeTab == B50Tab.B35) {
                    item(key = "header_b35") {
                        Spacer(Modifier.height(4.dp))
                        SectionTitle(
                            text = "BEST 35 · 旧曲 (${summary.b35.size}/35)",
                            action = {
                                Text(
                                    "合计 ${summary.b35Sum}",
                                    color = Pink,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            },
                        )
                    }
                    itemsIndexed(
                        items = summary.b35,
                        key = { _, row -> "b35_${row.key}" },
                    ) { index, row ->
                        val song = songMap[row.songId]
                        B50ScoreCard(
                            rankNum = index + 1,
                            score = row,
                            song = song,
                            onClick = { song?.let { onOpenSong(it, row.chartType, row.levelIndex) } },
                        )
                    }
                }

                if (activeTab == B50Tab.ALL || activeTab == B50Tab.B15) {
                    item(key = "header_b15") {
                        Spacer(Modifier.height(6.dp))
                        SectionTitle(
                            text = "BEST 15 · 新曲 (${summary.b15.size}/15)",
                            action = {
                                Text(
                                    "合计 ${summary.b15Sum}",
                                    color = Teal,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            },
                        )
                    }
                    itemsIndexed(
                        items = summary.b15,
                        key = { _, row -> "b15_${row.key}" },
                    ) { index, row ->
                        val song = songMap[row.songId]
                        B50ScoreCard(
                            rankNum = index + 1,
                            score = row,
                            song = song,
                            onClick = { song?.let { onOpenSong(it, row.chartType, row.levelIndex) } },
                        )
                    }
                }

                item(key = "bottom_pad") {
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        }
    }

    savedPoster?.let { poster ->
        AlertDialog(
            onDismissRequest = ::dismissPoster,
            containerColor = SurfaceWhite,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    "B50 长图已保存至相册",
                    color = InkText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        poster.path,
                        color = Muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Image(
                        bitmap = poster.bitmap.asImageBitmap(),
                        contentDescription = "B50 长图预览",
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
                TextButton(
                    onClick = {
                        PlatformActions.shareImage(context, poster.uri)
                    },
                ) {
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
private fun B50StatPill(
    label: String,
    main: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Surface2)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(label, color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(2.dp))
        Text(main, color = InkText, fontSize = 19.sp, fontWeight = FontWeight.Black)
        Text(sub, color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun B50ScoreCard(
    rankNum: Int,
    score: ScoreRow,
    song: Song?,
    onClick: () -> Unit,
) {
    val chart = song?.chart(score.chartType, score.levelIndex)
    val diffBg = difficultyColor(score.levelIndex).toComposeColor()
    val diffFg = difficultyTextColor(score.levelIndex).toComposeColor()
    val rankChipBg = when (rankNum) {
        1 -> Color(0xFFF59E0B)
        2 -> Color(0xFF64748B)
        3 -> Color(0xFFB45309)
        else -> Color(0xFF0F172A).copy(alpha = 0.78f)
    }
    val fcLabel = formatFcLabel(score.fc)
    val fsLabel = formatFsLabel(score.fs)
    val rankAsset = MaiAssets.rankIcon(score.rate)

    MaiCard(
        onClick = if (song != null) onClick else null,
        borderColor = diffBg.copy(alpha = 0.35f),
        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.size(54.dp)) {
                Jacket(
                    song = song,
                    songId = score.songId,
                    modifier = Modifier.fillMaxSize(),
                    corner = 11.dp,
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(3.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(rankChipBg)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    Text(
                        "#$rankNum",
                        color = Color.White,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Black,
                        lineHeight = 10.sp,
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(3.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(diffBg)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    Text(
                        chart?.ds?.takeIf { it > 0.0 }?.let { String.format(Locale.US, "%.1f", it) }
                            ?: difficultyShortName(score.levelIndex),
                        color = diffFg,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Black,
                        lineHeight = 10.sp,
                    )
                }
            }

            Spacer(Modifier.width(11.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    song?.title ?: "#${score.songId}",
                    color = InkText,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    ChartTypeBadge(type = score.chartType, compact = true)
                    Text(
                        difficultyShortName(score.levelIndex),
                        color = SubText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (score.dxScore > 0) {
                        Text(
                            "DX ${score.dxScore}",
                            color = Muted,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    if (score.playCount > 0) {
                        Text(
                            "PC:${score.playCount}",
                            color = Muted,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (rankAsset != null) {
                        AsyncImage(
                            model = rankAsset,
                            contentDescription = score.rate,
                            modifier = Modifier.height(15.dp),
                            contentScale = ContentScale.Fit,
                        )
                    }
                    Text(
                        String.format(Locale.US, "%.4f%%", score.achievements),
                        color = InkText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    if (fcLabel != null) {
                        MiniStatusTag(
                            text = fcLabel,
                            bg = if (fcLabel.startsWith("AP")) Orange else Color(0xFF16A34A),
                        )
                    }
                    if (fsLabel != null) {
                        MiniStatusTag(
                            text = fsLabel,
                            bg = if (fsLabel.startsWith("FDX")) Violet else Sky,
                        )
                    }
                }
            }

            Spacer(Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    score.displayRating().toString(),
                    color = Pink,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    if (apRatingBonus(score.fc) > 0) "Rating · AP +1" else "Rating",
                    color = Muted,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun MiniStatusTag(text: String, bg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .padding(horizontal = 4.5.dp, vertical = 1.dp),
    ) {
        Text(
            text,
            color = Color.White,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Black,
            lineHeight = 10.sp,
        )
    }
}
