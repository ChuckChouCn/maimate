package com.maimai.favpoc.ui.screens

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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maimai.favpoc.data.ProberRow
import com.maimai.favpoc.data.ScoreRow
import com.maimai.favpoc.data.Song
import com.maimai.favpoc.data.apRatingBonus
import com.maimai.favpoc.data.calcChartRating
import com.maimai.favpoc.data.computeEffectiveFloors
import com.maimai.favpoc.data.getCoefficient
import com.maimai.favpoc.ui.components.MaiCard
import com.maimai.favpoc.ui.components.MaiChip
import com.maimai.favpoc.ui.components.MaiIconButton
import com.maimai.favpoc.ui.components.MaiTextField
import com.maimai.favpoc.ui.theme.InkText
import com.maimai.favpoc.ui.theme.Line
import com.maimai.favpoc.ui.theme.Muted
import com.maimai.favpoc.ui.theme.Orange
import com.maimai.favpoc.ui.theme.Pink
import com.maimai.favpoc.ui.theme.SubText
import com.maimai.favpoc.ui.theme.Surface2
import com.maimai.favpoc.ui.theme.SurfaceWhite
import com.maimai.favpoc.ui.theme.Teal
import java.util.Locale
import kotlin.math.roundToInt

private data class BracketRow(
    val label: String,
    val rankCode: String,
    val achievements: Double,
    val note: String = "",
)

private val CALC_BRACKETS = listOf(
    BracketRow("100.5000%", "sssp", 100.5, "SSS+"),
    BracketRow("100.4999%", "sss", 100.4999, "SSS 封顶"),
    BracketRow("100.0000%", "sss", 100.0, "SSS"),
    BracketRow("99.9999%", "ssp", 99.9999, "SS+ 封顶"),
    BracketRow("99.5000%", "ssp", 99.5, "SS+"),
    BracketRow("99.0000%", "ss", 99.0, "SS"),
    BracketRow("98.0000%", "sp", 98.0, "S+"),
    BracketRow("97.0000%", "s", 97.0, "S"),
    BracketRow("94.0000%", "aaa", 94.0, "AAA"),
)

private fun rankDisplayName(rank: String): String = when (rank.lowercase(Locale.US)) {
    "sssp" -> "SSS+"
    "sss" -> "SSS"
    "ssp" -> "SS+"
    "ss" -> "SS"
    "sp" -> "S+"
    "s" -> "S"
    "aaa" -> "AAA"
    "aa" -> "AA"
    "a" -> "A"
    "bbb" -> "BBB"
    "bb" -> "BB"
    "b" -> "B"
    "c" -> "C"
    else -> "D"
}

private fun rankBadgeColor(rank: String): Color = when (rank.lowercase(Locale.US)) {
    "sssp", "sss" -> Orange
    "ssp", "ss" -> Pink
    "sp", "s" -> Teal
    else -> Muted
}

@Composable
fun RatingCalcTool(
    songs: List<Song>,
    scores: List<ScoreRow>,
    prober: ProberRow?,
    onBack: () -> Unit,
) {
    var dsInput by rememberSaveable { mutableStateOf("13.8") }
    var achInput by rememberSaveable { mutableStateOf("100.5000") }
    var fcInput by rememberSaveable { mutableStateOf("") }

    val ds = (dsInput.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 15.5)
    val ach = (achInput.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 101.0)
    val fcValue = fcInput.ifBlank { null }
    val coef = remember(ach) { getCoefficient(ach) }
    val baseRating = remember(ds, ach) { calcChartRating(ds, ach) }
    val rating = remember(ds, ach, fcValue) { calcChartRating(ds, ach, fcValue) }

    val songMap = remember(songs) { songs.associateBy { it.id } }
    val floors = remember(scores, songMap, prober) {
        computeEffectiveFloors(scores, songMap, prober)
    }

    fun stepDs(delta: Double) {
        val next = (((dsInput.toDoubleOrNull() ?: 13.5) + delta) * 10.0).roundToInt() / 10.0
        dsInput = String.format(Locale.US, "%.1f", next.coerceIn(1.0, 15.0))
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
                    "单曲算分",
                    color = InkText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    "定数 × 达成率速算单曲 Rating",
                    color = Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Live result card --------------------------------------------
            MaiCard(contentPadding = PaddingValues(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "单曲 RATING",
                            color = Muted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp,
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                rating.toString(),
                                color = InkText,
                                fontSize = 36.sp,
                                fontWeight = FontWeight.Black,
                                lineHeight = 38.sp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Box(
                                modifier = Modifier
                                    .padding(bottom = 5.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(rankBadgeColor(coef.rank).copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    "${rankDisplayName(coef.rank)} · ×${String.format(Locale.US, "%.1f", coef.coef)}",
                                    color = rankBadgeColor(coef.rank),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }
                    }
                }

                if (apRatingBonus(fcValue) > 0) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "含 AP/AP+ 单曲 Rating +1",
                        color = Orange,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }

                if (floors.b35Floor > 0 || floors.b15Floor > 0) {
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.8.dp)
                            .background(Line.copy(alpha = 0.08f)),
                    )
                    Spacer(Modifier.height(10.dp))
                    val bonus = apRatingBonus(fcValue)
                    val b35Gain = if (baseRating > floors.b35Floor) {
                        (baseRating + bonus - floors.b35Floor).coerceAtLeast(0)
                    } else {
                        0
                    }
                    val b15Gain = if (baseRating > floors.b15Floor) {
                        (baseRating + bonus - floors.b15Floor).coerceAtLeast(0)
                    } else {
                        0
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FloorGainBadge(
                            label = "老歌 B35 地板 ${floors.b35Floor}",
                            gain = b35Gain,
                            modifier = Modifier.weight(1f),
                        )
                        FloorGainBadge(
                            label = "新歌 B15 地板 ${floors.b15Floor}",
                            gain = b15Gain,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Input controls ----------------------------------------------
            MaiCard(contentPadding = PaddingValues(16.dp)) {
                Text(
                    "谱面定数",
                    color = SubText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StepperButton(
                        icon = Icons.Rounded.Remove,
                        contentDescription = "减 0.1",
                        onClick = { stepDs(-0.1) },
                    )
                    MaiTextField(
                        value = dsInput,
                        onValueChange = { dsInput = it },
                        placeholder = "例如 13.8",
                        keyboardType = KeyboardType.Decimal,
                        modifier = Modifier.weight(1f),
                    )
                    StepperButton(
                        icon = Icons.Rounded.Add,
                        contentDescription = "加 0.1",
                        onClick = { stepDs(0.1) },
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf("13.0", "13.5", "13.8", "14.0", "14.3", "14.6", "14.9").forEach { preset ->
                        MaiChip(
                            text = preset,
                            active = dsInput == preset,
                            onClick = { dsInput = preset },
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text(
                    "达成率 (%)",
                    color = SubText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(8.dp))
                MaiTextField(
                    value = achInput,
                    onValueChange = { achInput = it },
                    placeholder = "例如 100.5000",
                    keyboardType = KeyboardType.Decimal,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        "100.5000" to "SSS+",
                        "100.0000" to "SSS",
                        "99.5000" to "SS+",
                        "99.0000" to "SS",
                        "98.0000" to "S+",
                        "97.0000" to "S",
                    ).forEach { (value, label) ->
                        MaiChip(
                            text = "$label ${value.trimEnd('0').trimEnd('.')}%",
                            active = achInput == value,
                            onClick = { achInput = value },
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    "FC 标志（AP/AP+ 单曲 Rating +1）",
                    color = SubText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        "" to "无",
                        "fc" to "FC",
                        "fcp" to "FC+",
                        "ap" to "AP",
                        "app" to "AP+",
                    ).forEach { (value, label) ->
                        MaiChip(
                            text = label,
                            active = fcInput == value,
                            onClick = { fcInput = value },
                        )
                    }
                }
            }

            // Bracket reference table -------------------------------------
            MaiCard(contentPadding = PaddingValues(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "当前定数各档位对照",
                        color = InkText,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "定数 ${String.format(Locale.US, "%.1f", ds)}",
                        color = Muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(10.dp))

                CALC_BRACKETS.forEachIndexed { idx, row ->
                    val rowRating = calcChartRating(ds, row.achievements)
                    val rowCoef = getCoefficient(row.achievements).coef
                    val isCurrent = rowRating == baseRating && coef.rank == row.rankCode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isCurrent) Pink.copy(alpha = 0.08f) else Color.Transparent)
                            .clickable {
                                achInput = String.format(Locale.US, "%.4f", row.achievements)
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            row.note,
                            color = rankBadgeColor(row.rankCode),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.width(66.dp),
                        )
                        Text(
                            row.label,
                            color = SubText,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "×${String.format(Locale.US, "%.1f", rowCoef)}",
                            color = Muted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.width(46.dp),
                        )
                        Text(
                            rowRating.toString(),
                            color = if (isCurrent) Pink else InkText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                        )
                    }
                    if (idx != CALC_BRACKETS.lastIndex) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.6.dp)
                                .background(Line.copy(alpha = 0.05f)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StepperButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Surface2)
            .border(BorderStroke(0.8.dp, Line.copy(alpha = 0.08f)), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = InkText,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun FloorGainBadge(
    label: String,
    gain: Int,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Surface2)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            label,
            color = Muted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            if (gain > 0) "+$gain 分" else "未超地板",
            color = if (gain > 0) Teal else SubText,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Black,
        )
    }
}
