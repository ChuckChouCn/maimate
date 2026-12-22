package com.maimai.favpoc.data

import kotlin.math.floor
import kotlin.math.min

private val SCORE_COEFFICIENTS: List<Triple<Double, Double, String>> = listOf(
    Triple(0.0, 0.0, "d"),
    Triple(10.0, 1.6, "d"),
    Triple(20.0, 3.2, "d"),
    Triple(30.0, 4.8, "d"),
    Triple(40.0, 6.4, "d"),
    Triple(50.0, 8.0, "c"),
    Triple(60.0, 9.6, "b"),
    Triple(70.0, 11.2, "bb"),
    Triple(75.0, 12.0, "bbb"),
    Triple(79.9999, 12.8, "bbb"),
    Triple(80.0, 13.6, "a"),
    Triple(90.0, 15.2, "aa"),
    Triple(94.0, 16.8, "aaa"),
    Triple(96.9999, 17.6, "aaa"),
    Triple(97.0, 20.0, "s"),
    Triple(98.0, 20.3, "sp"),
    Triple(98.9999, 20.6, "sp"),
    Triple(99.0, 20.8, "ss"),
    Triple(99.5, 21.1, "ssp"),
    Triple(99.9999, 21.4, "ssp"),
    Triple(100.0, 21.6, "sss"),
    Triple(100.4999, 22.2, "sss"),
    Triple(100.5, 22.4, "sssp"),
)

data class Coefficient(val coef: Double, val rank: String)

fun getCoefficient(achievements: Double): Coefficient {
    for (i in SCORE_COEFFICIENTS.indices) {
        if (i == SCORE_COEFFICIENTS.lastIndex || achievements < SCORE_COEFFICIENTS[i + 1].first) {
            val row = SCORE_COEFFICIENTS[i]
            return Coefficient(row.second, row.third)
        }
    }
    return Coefficient(0.0, "d")
}

/**
 * 判断 FC 标记是否为 AP/AP+。
 * 落雪/官方接口可能返回 ap / app / ap+ 等写法，统一归一化后判断。
 */
fun isApCombo(fc: String?): Boolean = when (fc?.trim()?.lowercase()) {
    "ap", "app", "ap+" -> true
    else -> false
}

/**
 * 舞萌DX 2027 起 AP/AP+ 单曲 Rating 额外 +1（FC/FC+ 无加成）。
 * 加成在基础 Rating 向下取整之后结算，且仅对进入 B50 的谱面生效。
 */
fun apRatingBonus(fc: String?): Int = if (isApCombo(fc)) 1 else 0

/** 在基础 Rating 上结算 AP/AP+ 单曲加成；基础分为 0 时不加成。 */
fun ratingWithApBonus(baseRating: Int, fc: String?): Int =
    if (baseRating > 0) baseRating + apRatingBonus(fc) else 0

/**
 * 计算单曲 Rating（向下去整）。
 * 传入 [fc] 时按 AP/AP+ 规则额外 +1；不传或非 AP/AP+ 时返回基础 Rating。
 * B50 选曲、地板与准入门槛比较必须使用基础 Rating（不传 fc）。
 */
fun calcChartRating(ds: Double, achievements: Double, fc: String? = null): Int {
    if (ds <= 0 || achievements <= 0) return 0
    val coef = getCoefficient(achievements).coef
    val base = floor(coef * ds * min(100.5, achievements) / 100.0).toInt()
    return ratingWithApBonus(base, fc)
}

/** 该成绩在单曲 Rating 展示/计入 B50 总分时应显示的数值（含 AP/AP+ 加成）。 */
fun ScoreRow.displayRating(): Int = ratingWithApBonus(dxRating, fc)

fun scoreKey(songId: Int, chartType: ChartType, levelIndex: Int): String =
    "$songId:${chartType.name}:$levelIndex"

data class EffectiveFloors(
    val b35Floor: Int,
    val b15Floor: Int,
    val b35Count: Int,
    val b15Count: Int,
)

/**
 * 根据本地真实成绩精确计算 B35/B15 的有效准入门槛。
 * 若 B35 不足 35 首或 B15 不足 15 首，空槽位的门槛应为 0（打任意新歌都会直接加上全部单曲 Rating），
 * 而不是用最后一首歌的分数当作地板。
 */
fun computeEffectiveFloors(
    scores: List<ScoreRow>,
    songsById: Map<Int, Song>,
    prober: ProberRow?,
): EffectiveFloors {
    if (scores.isEmpty()) {
        return EffectiveFloors(
            b35Floor = prober?.b35Floor ?: 0,
            b15Floor = prober?.b15Floor ?: 0,
            b35Count = if ((prober?.b35Floor ?: 0) > 0) 35 else 0,
            b15Count = if ((prober?.b15Floor ?: 0) > 0) 15 else 0,
        )
    }
    val b35 = scores
        .filter { !isChartNew(songsById[it.songId], it.chartType, it.levelIndex) && it.dxRating > 0 }
        .sortedByDescending { it.dxRating }
        .take(35)
    val b15 = scores
        .filter { isChartNew(songsById[it.songId], it.chartType, it.levelIndex) && it.dxRating > 0 }
        .sortedByDescending { it.dxRating }
        .take(15)

    return EffectiveFloors(
        b35Floor = if (b35.size >= 35) b35[34].dxRating else 0,
        b15Floor = if (b15.size >= 15) b15[14].dxRating else 0,
        b35Count = b35.size,
        b15Count = b15.size,
    )
}

fun computePushMetrics(
    song: Song?,
    chartType: ChartType,
    levelIndex: Int,
    targetAchievement: Double,
    score: ScoreRow?,
    prober: ProberRow?,
    floors: EffectiveFloors? = null,
): PushMetrics {
    val chart = song?.chart(chartType, levelIndex)
    val ds = chart?.ds ?: 0.0
    val isNew = isChartNew(song, chartType, levelIndex)
    val floor = when {
        floors != null -> if (isNew) floors.b15Floor else floors.b35Floor
        else -> if (isNew) prober?.b15Floor ?: 0 else prober?.b35Floor ?: 0
    }
    val currentAchievement = score?.achievements
    val currentRating = score?.dxRating?.takeIf { it > 0 }
        ?: if (chart != null) calcChartRating(ds, currentAchievement ?: 0.0) else 0
    val targetRating = if (chart != null) calcChartRating(ds, targetAchievement) else 0
    val baseline = maxOf(currentRating, floor)

    return PushMetrics(
        ds = ds,
        level = chart?.level.orEmpty(),
        currentAchievement = currentAchievement,
        currentRating = currentRating,
        targetRating = targetRating,
        b50Floor = floor,
        gainVsCurrent = maxOf(0, targetRating - currentRating),
        gainVsFloor = maxOf(0, targetRating - baseline),
        achievementGap = currentAchievement?.let { (targetAchievement - it) },
        achieved = currentAchievement != null && currentAchievement >= targetAchievement,
        fc = score?.fc,
        fs = score?.fs,
    )
}

data class PlaylistRatingEstimate(
    val totalGain: Int,
    val b35Gain: Int,
    val b15Gain: Int,
    val beforeTotal: Int,
    val afterTotal: Int,
    val afterB35Floor: Int,
    val afterB15Floor: Int,
)

/**
 * 预先构建的当前 B35/B15 评分基线，用于高效估算多个歌单的全部达成总加分。
 */
class PlaylistRatingBaseline internal constructor(
    private val songsById: Map<Int, Song>,
    private val b35Base: Map<String, Int>,
    private val b15Base: Map<String, Int>,
    private val b35Bonus: Map<String, Int>,
    private val b15Bonus: Map<String, Int>,
    private val beforeB35Sum: Int,
    private val beforeB15Sum: Int,
    private val beforeB35Floor: Int,
    private val beforeB15Floor: Int,
) {
    /**
     * 模拟将歌单中所有曲目都打到目标达成率后，整个 B35 + B15 的真实总 Rating 增量。
     * 会自动处理已有成绩提升不额外占槽、顶出地板导致后续门槛抬升、以及 B35(35)/B15(15) 槽位上限。
     */
    fun estimate(items: List<PlaylistItemRow>): PlaylistRatingEstimate {
        if (items.isEmpty()) {
            val beforeTotal = beforeB35Sum + beforeB15Sum
            return PlaylistRatingEstimate(
                totalGain = 0,
                b35Gain = 0,
                b15Gain = 0,
                beforeTotal = beforeTotal,
                afterTotal = beforeTotal,
                afterB35Floor = beforeB35Floor,
                afterB15Floor = beforeB15Floor,
            )
        }

        val b35Working = HashMap(b35Base)
        val b15Working = HashMap(b15Base)

        for (item in items) {
            val song = songsById[item.songId] ?: continue
            val chart = song.chart(item.chartType, item.levelIndex) ?: continue
            val targetRating = calcChartRating(chart.ds, item.targetAchievement)
            if (targetRating <= 0) continue

            val key = scoreKey(item.songId, item.chartType, item.levelIndex)
            val working = if (isChartNew(song, item.chartType, item.levelIndex)) b15Working else b35Working
            val prev = working[key] ?: 0
            if (targetRating > prev) {
                working[key] = targetRating
            }
        }

        // 选曲/槽位按基础 Rating 排序，计入总分时再加上已选谱面的 AP/AP+ 单曲加成。
        val afterB35 = b35Working.entries.sortedByDescending { it.value }.take(35)
        val afterB15 = b15Working.entries.sortedByDescending { it.value }.take(15)
        val afterB35Sum = afterB35.sumOf { it.value + (b35Bonus[it.key] ?: 0) }
        val afterB15Sum = afterB15.sumOf { it.value + (b15Bonus[it.key] ?: 0) }
        val b35Gain = maxOf(0, afterB35Sum - beforeB35Sum)
        val b15Gain = maxOf(0, afterB15Sum - beforeB15Sum)

        return PlaylistRatingEstimate(
            totalGain = b35Gain + b15Gain,
            b35Gain = b35Gain,
            b15Gain = b15Gain,
            beforeTotal = beforeB35Sum + beforeB15Sum,
            afterTotal = afterB35Sum + afterB15Sum,
            afterB35Floor = if (afterB35.size >= 35) afterB35[34].value else 0,
            afterB15Floor = if (afterB15.size >= 15) afterB15[14].value else 0,
        )
    }
}

fun buildPlaylistRatingBaseline(
    songsById: Map<Int, Song>,
    scores: List<ScoreRow>,
    prober: ProberRow? = null,
): PlaylistRatingBaseline {
    val b35Base = HashMap<String, Int>()
    val b15Base = HashMap<String, Int>()
    val b35Bonus = HashMap<String, Int>()
    val b15Bonus = HashMap<String, Int>()

    if (scores.isEmpty()) {
        if (prober != null) {
            if (prober.b35Floor > 0) {
                repeat(35) { idx -> b35Base["__floor_b35_$idx"] = prober.b35Floor }
            }
            if (prober.b15Floor > 0) {
                repeat(15) { idx -> b15Base["__floor_b15_$idx"] = prober.b15Floor }
            }
        }
    } else {
        for (score in scores) {
            val song = songsById[score.songId]
            val rating = score.dxRating.takeIf { it > 0 }
                ?: song?.chart(score.chartType, score.levelIndex)?.let { calcChartRating(it.ds, score.achievements) }
                ?: 0
            if (rating <= 0) continue

            val key = scoreKey(score.songId, score.chartType, score.levelIndex)
            val isNew = if (song != null) isChartNew(song, score.chartType, score.levelIndex) else score.isB15
            val targetBase = if (isNew) b15Base else b35Base
            val targetBonus = if (isNew) b15Bonus else b35Bonus
            val prev = targetBase[key] ?: 0
            if (rating > prev) {
                targetBase[key] = rating
                val bonus = apRatingBonus(score.fc)
                if (bonus > 0) targetBonus[key] = bonus else targetBonus.remove(key)
            }
        }
    }

    val beforeB35 = b35Base.entries.sortedByDescending { it.value }.take(35)
    val beforeB15 = b15Base.entries.sortedByDescending { it.value }.take(15)

    return PlaylistRatingBaseline(
        songsById = songsById,
        b35Base = b35Base,
        b15Base = b15Base,
        b35Bonus = b35Bonus,
        b15Bonus = b15Bonus,
        beforeB35Sum = beforeB35.sumOf { it.value + (b35Bonus[it.key] ?: 0) },
        beforeB15Sum = beforeB15.sumOf { it.value + (b15Bonus[it.key] ?: 0) },
        beforeB35Floor = if (beforeB35.size >= 35) beforeB35[34].value else 0,
        beforeB15Floor = if (beforeB15.size >= 15) beforeB15[14].value else 0,
    )
}

fun estimatePlaylistRatingGain(
    items: List<PlaylistItemRow>,
    songsById: Map<Int, Song>,
    scores: List<ScoreRow>,
    prober: ProberRow? = null,
): PlaylistRatingEstimate = buildPlaylistRatingBaseline(songsById, scores, prober).estimate(items)

data class RatingTitle(val name: String, val color: String)

fun ratingTitle(rating: Int): RatingTitle = when {
    rating >= 16000 -> RatingTitle("極級", "#FFD700")
    rating >= 15000 -> RatingTitle("極", "#FFC53D")
    rating >= 14500 -> RatingTitle("超絶技巧", "#FF7BAC")
    rating >= 13000 -> RatingTitle("凄腕", "#FF5B9E")
    rating >= 12000 -> RatingTitle("変わった人", "#B26CFF")
    rating >= 10000 -> RatingTitle("達人", "#FFD43B")
    rating >= 7000 -> RatingTitle("上級者", "#4ADE80")
    rating >= 4000 -> RatingTitle("一人前", "#38BDF8")
    rating >= 2000 -> RatingTitle("修行中", "#A7B0C0")
    rating >= 1000 -> RatingTitle("見習い", "#A7B0C0")
    else -> RatingTitle("初級者", "#A7B0C0")
}

fun computePlayerStars(scores: List<ScoreRow>): Int {
    val total = scores.filter { it.isB35 || it.isB15 }.sumOf { it.dxScore }
    return total / 1000
}

data class B50Summary(
    val b35: List<ScoreRow>,
    val b15: List<ScoreRow>,
    val b35Sum: Int,
    val b15Sum: Int,
    val totalRating: Int,
    val b35Floor: Int,
    val b15Floor: Int,
    val b35Avg: Double,
    val b15Avg: Double,
)

fun computeB50(
    scores: List<ScoreRow>,
    songsById: Map<Int, Song>,
    prober: ProberRow? = null,
): B50Summary {
    val order = compareByDescending<ScoreRow> { it.dxRating }.thenByDescending { it.achievements }
    // 以当前曲库的新曲规则实时分类，避免旧成绩里按历史规则写入的 isB15/isB35 标记过期。
    // 曲库没有收录的谱面（如好友数据里本地缺失的新曲）才回退到接口标记。
    fun belongsToB15(score: ScoreRow): Boolean {
        val song = songsById[score.songId]
        return if (song != null) {
            isChartNew(song, score.chartType, score.levelIndex)
        } else {
            score.isB15
        }
    }

    val b35 = scores.filter { it.dxRating > 0 && !belongsToB15(it) }.sortedWith(order).take(35)
    val b15 = scores.filter { it.dxRating > 0 && belongsToB15(it) }.sortedWith(order).take(15)

    // 选曲与地板按基础 dxRating；AP/AP+ 的 +1 仅结算在已入选谱面的单曲总分中。
    val b35LocalSum = b35.sumOf { it.displayRating() }
    val b15LocalSum = b15.sumOf { it.displayRating() }
    val b35Sum = b35LocalSum.takeIf { it > 0 } ?: (prober?.b35Sum ?: 0)
    val b15Sum = b15LocalSum.takeIf { it > 0 } ?: (prober?.b15Sum ?: 0)
    val computedTotal = b35LocalSum + b15LocalSum
    val totalRating = if (computedTotal > 0) computedTotal else (prober?.rating ?: 0)

    return B50Summary(
        b35 = b35,
        b15 = b15,
        b35Sum = b35Sum,
        b15Sum = b15Sum,
        totalRating = totalRating,
        b35Floor = b35.lastOrNull()?.dxRating ?: (prober?.b35Floor ?: 0),
        b15Floor = b15.lastOrNull()?.dxRating ?: (prober?.b15Floor ?: 0),
        b35Avg = if (b35.isNotEmpty()) b35LocalSum.toDouble() / b35.size else 0.0,
        b15Avg = if (b15.isNotEmpty()) b15LocalSum.toDouble() / b15.size else 0.0,
    )
}

fun formatFcLabel(fc: String?): String? = when (fc?.trim()?.lowercase()) {
    "app", "ap+" -> "AP+"
    "ap" -> "AP"
    "fcp", "fc+" -> "FC+"
    "fc" -> "FC"
    else -> null
}

fun formatFsLabel(fs: String?): String? = when (fs?.lowercase()) {
    "fdxp", "fsdp" -> "FDX+"
    "fdx", "fsd" -> "FDX"
    "fsp" -> "FS+"
    "fs" -> "FS"
    "sync" -> "SYNC"
    else -> null
}
