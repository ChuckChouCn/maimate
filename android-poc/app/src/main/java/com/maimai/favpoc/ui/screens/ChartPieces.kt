package com.maimai.favpoc.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.maimai.favpoc.data.ChartOption
import com.maimai.favpoc.data.ChartType
import com.maimai.favpoc.data.MaiAssets
import com.maimai.favpoc.data.ScoreRow
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.data.displayRating
import com.maimai.favpoc.data.chartOptions
import com.maimai.favpoc.data.difficultyColor
import com.maimai.favpoc.data.difficultyShortName
import com.maimai.favpoc.data.difficultyTextColor
import com.maimai.favpoc.data.formatFitDs
import com.maimai.favpoc.data.scoreKey
import com.maimai.favpoc.data.shortVersionLabel
import com.maimai.favpoc.data.storedChartPreference
import com.maimai.favpoc.data.storedTargetPreference
import com.maimai.favpoc.ui.components.ChartTypeBadge
import com.maimai.favpoc.ui.components.MaiChip
import com.maimai.favpoc.ui.components.MaiSheet
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Line
import com.maimai.favpoc.ui.theme.Muted
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.SubText
import com.maimai.favpoc.ui.theme.Surface2
import com.maimai.favpoc.ui.theme.toComposeColor
import java.util.Locale

data class SelectedChart(val type: ChartType, val levelIndex: Int)

/** 读取某首歌最近一次手动选择的谱面；不再使用全局难度，避免改一首歌影响其他歌。 */
fun chartPreference(settings: Map<String, String>, songId: Int): SelectedChart? =
    storedChartPreference(settings, songId)?.let { SelectedChart(it.first, it.second) }

fun targetPreference(settings: Map<String, String>, songId: Int): Double =
    storedTargetPreference(settings, songId) ?: 100.5

@Stable
class ChartSelectionState(
    song: Song?,
    initial: SelectedChart? = null,
    initialTarget: Double = 100.5,
    typeFilter: ChartType? = null,
) {
    val options: List<ChartOption> = if (song == null) {
        emptyList()
    } else {
        chartOptions(song).filter { typeFilter == null || it.type == typeFilter }
    }
    var selected by mutableStateOf<SelectedChart?>(null)
        private set
    var target by mutableStateOf(initialTarget)

    init {
        val def = initial?.let { value ->
            options.firstOrNull { it.type == value.type && it.levelIndex == value.levelIndex }
        } ?: options.firstOrNull { it.levelIndex == 3 }
            ?: options.lastOrNull()
        if (def != null) selected = SelectedChart(def.type, def.levelIndex)
    }

    val option: ChartOption?
        get() = selected?.let { value ->
            options.firstOrNull { it.type == value.type && it.levelIndex == value.levelIndex }
        }

    fun select(option: ChartOption) {
        selected = SelectedChart(option.type, option.levelIndex)
    }

    fun select(chart: SelectedChart) {
        selected = chart
    }
}

@Composable
fun rememberChartSelection(
    song: Song?,
    initial: SelectedChart? = null,
    initialTarget: Double = 100.5,
    typeFilter: ChartType? = null,
): ChartSelectionState = remember(song?.id, typeFilter) {
    ChartSelectionState(
        song = song,
        initial = initial,
        initialTarget = initialTarget,
        typeFilter = typeFilter,
    )
}

@Composable
fun ChartSelector(
    song: Song,
    scores: List<ScoreRow>,
    selection: ChartSelectionState,
    modifier: Modifier = Modifier,
    onOptionClick: ((ChartOption) -> Unit)? = null,
) {
    val scoreMap = remember(scores) { scores.associateBy { it.key } }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        selection.options.forEach { option ->
            val selected = selection.selected
            val active = selected?.type == option.type && selected.levelIndex == option.levelIndex
            val score = scoreMap[scoreKey(song.id, option.type, option.levelIndex)]
            val borderColor = when {
                active -> Pink.copy(alpha = 0.55f)
                else -> Line.copy(alpha = 0.08f)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (active) Pink.copy(alpha = 0.09f) else Surface2)
                    .border(
                        width = if (active) 1.5.dp else 0.8.dp,
                        color = borderColor,
                        shape = RoundedCornerShape(14.dp),
                    )
                    .clickable {
                        selection.select(option)
                        onOptionClick?.invoke(option)
                    }
                    .padding(horizontal = 10.dp, vertical = 7.5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 58.dp, height = 28.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(difficultyColor(option.levelIndex).toComposeColor())
                        .then(
                            if (option.levelIndex == 4) {
                                Modifier.border(0.6.dp, Line.copy(alpha = 0.2f), RoundedCornerShape(9.dp))
                            } else {
                                Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        difficultyShortName(option.levelIndex),
                        color = difficultyTextColor(option.levelIndex).toComposeColor(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ChartTypeBadge(type = option.type, compact = true)
                        if (option.isNew) {
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "新曲",
                                color = Pink,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "定数 ${String.format(Locale.US, "%.1f", option.ds)}",
                            color = InkText,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        if (option.fitDs != null && option.fitDs > 0.0) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "拟合 ${formatFitDs(option.fitDs)}",
                                color = SubText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            buildString {
                                if (option.version.isNotBlank()) {
                                    append(shortVersionLabel(option.version))
                                    append(" · ")
                                }
                                append(option.charter.ifBlank { "谱师未知" })
                            },
                            color = Muted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (score != null) {
                            Spacer(Modifier.width(5.dp))
                            val rank = MaiAssets.rankIcon(score.rate)
                            if (rank != null) {
                                AsyncImage(
                                    model = rank,
                                    contentDescription = score.rate,
                                    modifier = Modifier.height(15.dp),
                                    contentScale = ContentScale.Fit,
                                )
                                Spacer(Modifier.width(3.dp))
                            }
                            Text(
                                String.format(Locale.US, "%.4f%%", score.achievements),
                                color = SubText,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                score.displayRating().toString(),
                                color = Pink,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                            )
                        } else {
                            Spacer(Modifier.width(4.dp))
                            Text("暂无成绩", color = Muted, fontSize = 9.5.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
        if (selection.options.isEmpty()) {
            Text(
                "这首歌暂无可用谱面",
                color = Muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 10.dp),
            )
        }
    }
}

@Composable
fun ChartPickerSheet(
    song: Song?,
    currentType: ChartType,
    currentLevelIndex: Int,
    scores: List<ScoreRow>,
    onPick: (ChartOption) -> Unit,
    onDismiss: () -> Unit,
    title: String = "更换谱面",
    hint: String = "点选难度后立即保存",
    typeFilter: ChartType? = null,
) {
    if (song == null) return
    MaiSheet(onDismiss = onDismiss, title = title) {
        Text(
            song.title,
            color = InkText,
            fontSize = 15.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            hint,
            color = Muted,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(10.dp))
        val selection = remember(song.id, currentType, currentLevelIndex, typeFilter) {
            ChartSelectionState(
                song = song,
                initial = SelectedChart(currentType, currentLevelIndex),
                typeFilter = typeFilter,
            )
        }
        ChartSelector(
            song = song,
            scores = scores,
            selection = selection,
            modifier = Modifier
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
            onOptionClick = onPick,
        )
    }
}

@Composable
fun TargetPicker(
    target: Double,
    modifier: Modifier = Modifier,
    onChange: (Double) -> Unit,
) {
    val presets = listOf(100.5, 100.0, 99.5, 98.0)
    var text by remember { mutableStateOf(formatTarget(target)) }
    LaunchedEffect(target) {
        if (text.toDoubleOrNull() != target) text = formatTarget(target)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        presets.forEach { preset ->
            MaiChip(
                text = if (preset == 100.5) "100.5% SSS+" else "${formatTarget(preset)}%",
                active = kotlin.math.abs(target - preset) < 0.0001,
                onClick = { onChange(preset) },
            )
        }
        Box(
            modifier = Modifier
                .width(84.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White)
                .border(0.8.dp, Line.copy(alpha = 0.16f), RoundedCornerShape(50))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicTextField(
                value = text,
                onValueChange = { value ->
                    text = value
                    val parsed = value.toDoubleOrNull()
                    if (parsed != null && parsed >= 0.0 && parsed <= 100.5) onChange(parsed)
                },
                singleLine = true,
                textStyle = TextStyle(
                    color = InkText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

fun formatTarget(value: Double): String =
    if (value % 1.0 == 0.0) {
        String.format(Locale.US, "%.0f", value)
    } else {
        String.format(Locale.US, "%.1f", value)
    }
