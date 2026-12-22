package com.maimai.favpoc.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil

// ---------------------------------------------------------------------------
// 1. 歌曲别名查询
// ---------------------------------------------------------------------------

enum class AliasFilter(val label: String) {
    ALL("全部"),
    WITH_ALIASES("有别名"),
    WITHOUT_ALIASES("暂无别名"),
}

enum class AliasMatchKind(val label: String?) {
    ALIAS_EXACT("别名精确命中"),
    ALIAS_PREFIX("别名命中"),
    ALIAS_CONTAINS("别名命中"),
    TITLE_OR_ID("曲名/ID 命中"),
    OTHER("曲师/信息命中"),
}

data class AliasSearchResult(
    val song: Song,
    val matchedAliases: List<String>,
    val matchKind: AliasMatchKind,
)

data class AliasStats(
    val songsWithAliases: Int,
    val totalSongs: Int,
    val totalAliases: Int,
)

object AliasSearchEngine {
    fun stats(songs: List<Song>): AliasStats {
        var withAliases = 0
        var totalAliases = 0
        for (song in songs) {
            if (song.aliases.isNotEmpty()) {
                withAliases++
                totalAliases += song.aliases.size
            }
        }
        return AliasStats(
            songsWithAliases = withAliases,
            totalSongs = songs.size,
            totalAliases = totalAliases,
        )
    }

    fun search(
        songs: List<Song>,
        query: String,
        filter: AliasFilter = AliasFilter.ALL,
    ): List<AliasSearchResult> {
        val base = when (filter) {
            AliasFilter.ALL -> songs
            AliasFilter.WITH_ALIASES -> songs.filter { it.aliases.isNotEmpty() }
            AliasFilter.WITHOUT_ALIASES -> songs.filter { it.aliases.isEmpty() }
        }
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            return base
                .sortedWith(
                    compareByDescending<Song> { it.aliases.size }
                        .thenByDescending { it.maxDs() }
                        .thenBy { it.id },
                )
                .map { AliasSearchResult(it, emptyList(), AliasMatchKind.OTHER) }
        }

        val matches = ArrayList<AliasSearchResult>()
        for (song in base) {
            val matchedAliases = song.aliases.filter { it.lowercase().contains(q) }
            val kind = when {
                song.aliases.any { it.lowercase() == q } -> AliasMatchKind.ALIAS_EXACT
                song.aliases.any { it.lowercase().startsWith(q) } -> AliasMatchKind.ALIAS_PREFIX
                matchedAliases.isNotEmpty() -> AliasMatchKind.ALIAS_CONTAINS
                song.id.toString() == q || song.title.lowercase().contains(q) -> AliasMatchKind.TITLE_OR_ID
                song.artist.lowercase().contains(q) || song.searchText.contains(q) -> AliasMatchKind.OTHER
                else -> null
            } ?: continue
            matches.add(
                AliasSearchResult(
                    song = song,
                    matchedAliases = matchedAliases,
                    matchKind = kind,
                ),
            )
        }

        return matches.sortedWith(
            compareBy<AliasSearchResult> { it.matchKind.ordinal }
                .thenByDescending { it.matchedAliases.size }
                .thenByDescending { it.song.aliases.size }
                .thenByDescending { it.song.maxDs() }
                .thenBy { it.song.id },
        )
    }
}

// ---------------------------------------------------------------------------
// 2. 目标 Rating 推荐引擎
// ---------------------------------------------------------------------------

enum class RecommendPool(val label: String) {
    ALL("全部"),
    B35("B35 旧曲"),
    B15("B15 新曲"),
}

enum class TargetTierOption(val label: String, val shortLabel: String, val achievement: Double?) {
    AUTO("智能推荐", "智能", null),
    SSSP("100.5% SSS+", "SSS+", 100.5),
    SSS("100.0% SSS", "SSS", 100.0),
    SSP("99.5% SS+", "SS+", 99.5),
    SS("99.0% SS", "SS", 99.0),
    SP("98.0% S+", "S+", 98.0),
    S("97.0% S", "S", 97.0),
}

data class RecommendedChart(
    val song: Song,
    val chartType: ChartType,
    val levelIndex: Int,
    val level: String,
    val ds: Double,
    val fitDs: Double?,
    val isNew: Boolean,
    val currentAchievement: Double?,
    val currentRating: Int,
    val targetAchievement: Double,
    val targetRankLabel: String,
    val targetRating: Int,
    val gain: Int,
    val softness: Double?,
    val tags: List<ChartTag>,
    val isCloseToTarget: Boolean,
    val isWaterTagged: Boolean,
    val reason: String,
    internal val priorityScore: Double,
)

data class TargetSimulation(
    val songsNeededToReachTarget: Int?,
    val projectedAfterTop10: Int,
    val projectedAfterTop30: Int,
    val topCountUsed: Int,
)

data class RatingRecommendationResult(
    val hasPlayerBaseline: Boolean,
    val usingManualCurrent: Boolean,
    val currentTotal: Int,
    val targetTotal: Int,
    val gap: Int,
    val b35CurrentSum: Int,
    val b15CurrentSum: Int,
    val b35Floor: Int,
    val b15Floor: Int,
    val b35Count: Int,
    val b15Count: Int,
    val targetPerSlot: Int,
    val comfortDs: Double,
    val recommendations: List<RecommendedChart>,
    val simulation: TargetSimulation,
)

object RatingRecommender {
    private val ACHIEVEMENT_TIERS: List<Pair<Double, String>> = listOf(
        97.0 to "S",
        98.0 to "S+",
        99.0 to "SS",
        99.5 to "SS+",
        100.0 to "SSS",
        100.5 to "SSS+",
    )

    private const val TAG_WATER = 11
    private const val TAG_HARD = 13

    fun recommend(
        targetTotalRating: Int,
        songs: List<Song>,
        scores: List<ScoreRow>,
        prober: ProberRow?,
        manualCurrentRating: Int? = null,
        chartTags: ChartTagCatalog = ChartTagCatalog.EMPTY,
        poolFilter: RecommendPool = RecommendPool.ALL,
        targetTier: TargetTierOption = TargetTierOption.AUTO,
        minDs: Double? = null,
        maxDs: Double? = null,
        onlyUnplayed: Boolean = false,
        preferEasyFit: Boolean = true,
        limit: Int = 60,
    ): RatingRecommendationResult {
        val safeTargetTotal = targetTotalRating.coerceAtLeast(1)
        val songMap = songs.associateBy { it.id }
        val scoreMap = scores.associateBy { it.key }
        val hasRealBaseline = prober != null || scores.isNotEmpty()
        val realB50 = computeB50(scores, songMap, prober)
        val realFloors = computeEffectiveFloors(scores, songMap, prober)

        val useManualCurrent = manualCurrentRating != null &&
            (!hasRealBaseline || manualCurrentRating != realB50.totalRating)

        val hasBaseline = hasRealBaseline || manualCurrentRating != null
        val currentTotal = when {
            useManualCurrent -> manualCurrentRating!!
            hasRealBaseline -> realB50.totalRating
            else -> 0
        }
        val syntheticFloor = if (useManualCurrent) (currentTotal / 50).coerceAtLeast(0) else 0
        val b35Floor = if (useManualCurrent) syntheticFloor else realFloors.b35Floor
        val b15Floor = if (useManualCurrent) syntheticFloor else realFloors.b15Floor
        val b35Count = if (useManualCurrent) 35 else realFloors.b35Count
        val b15Count = if (useManualCurrent) 15 else realFloors.b15Count

        val gap = (safeTargetTotal - currentTotal).coerceAtLeast(0)
        val targetPerSlot = ceil(safeTargetTotal / 50.0).toInt().coerceAtLeast(1)

        val b50DsValues = if (!useManualCurrent && hasRealBaseline) {
            (realB50.b35 + realB50.b15).mapNotNull { row ->
                songMap[row.songId]?.chart(row.chartType, row.levelIndex)?.ds?.takeIf { it > 0.0 }
            }.sorted()
        } else {
            emptyList()
        }
        val b50Comfort = if (b50DsValues.isNotEmpty()) {
            b50DsValues[((b50DsValues.size - 1) * 0.75).toInt()]
        } else if (useManualCurrent) {
            (syntheticFloor / 21.8).coerceIn(1.0, 15.0)
        } else {
            0.0
        }
        val targetComfort = (targetPerSlot / 21.8).coerceIn(1.0, 15.0)
        val comfortDs = if (b50Comfort > 0.0) {
            maxOf(b50Comfort, targetComfort).coerceIn(1.0, 15.0)
        } else {
            targetComfort
        }

        val b35Avg = if (!useManualCurrent && b35Count > 0) realB50.b35Sum.toDouble() / b35Count else syntheticFloor.toDouble()
        val b15Avg = if (!useManualCurrent && b15Count > 0) realB50.b15Sum.toDouble() / b15Count else syntheticFloor.toDouble()
        val favorB15 = hasBaseline && !useManualCurrent && (b15Count < 15 || b15Avg + 2.0 < b35Avg)
        val favorB35 = hasBaseline && !useManualCurrent && (b35Count < 35 || b35Avg + 2.0 < b15Avg)

        fun collectCandidates(allowFallback: Boolean): List<RecommendedChart> {
            val bestPerSongType = ArrayList<RecommendedChart>()
            for (song in songs) {
                for (chartType in ChartType.entries) {
                    val charts = song.chartsOf(chartType)
                    if (charts.isEmpty()) continue

                    var bestForChartType: RecommendedChart? = null
                    charts.forEachIndexed { levelIndex, chart ->
                        val isNew = isChartNew(song, chartType, levelIndex)
                        if (poolFilter == RecommendPool.B35 && isNew) return@forEachIndexed
                        if (poolFilter == RecommendPool.B15 && !isNew) return@forEachIndexed
                        val poolFloor = if (isNew) b15Floor else b35Floor
                        if (chart.ds <= 0.0) return@forEachIndexed
                        if (minDs != null && chart.ds < minDs - 0.001) return@forEachIndexed
                        if (maxDs != null && chart.ds > maxDs + 0.001) return@forEachIndexed

                        val key = scoreKey(song.id, chartType, levelIndex)
                        val existing = if (useManualCurrent) null else scoreMap[key]
                        if (onlyUnplayed && scoreMap[key] != null) return@forEachIndexed
                        if (existing != null && existing.achievements >= 100.5) return@forEachIndexed

                        val currentAch = existing?.achievements
                        val currentRating = existing?.dxRating?.takeIf { it > 0 }
                            ?: currentAch?.let { calcChartRating(chart.ds, it) }
                            ?: 0
                        val baseline = if (hasBaseline) maxOf(currentRating, poolFloor) else 0

                        val chosenTier = when {
                            targetTier != TargetTierOption.AUTO -> {
                                val fixedAch = targetTier.achievement!!
                                if (currentAch != null && currentAch >= fixedAch - 0.0001) {
                                    null
                                } else {
                                    fixedAch to targetTier.shortLabel
                                }
                            }
                            else -> {
                                val available = ACHIEVEMENT_TIERS.filter {
                                    currentAch == null || it.first > currentAch + 0.0001
                                }
                                val desired = if (hasBaseline) {
                                    val targetGainStep = if (gap > 0) minOf(25, maxOf(6, gap / 6)) else 1
                                    maxOf(baseline + targetGainStep, targetPerSlot)
                                } else {
                                    targetPerSlot
                                }
                                val qualifying = available.filter {
                                    calcChartRating(chart.ds, it.first) >= desired
                                }
                                val directHit = if (hasBaseline && qualifying.isNotEmpty()) {
                                    if (chart.ds <= comfortDs + 0.2) {
                                        qualifying.last()
                                    } else {
                                        qualifying.first()
                                    }
                                } else {
                                    qualifying.firstOrNull()
                                }
                                if (directHit != null) {
                                    directHit
                                } else {
                                    val topTier = available.lastOrNull()
                                    if (topTier != null) {
                                        val topRating = calcChartRating(chart.ds, topTier.first)
                                        val topGain = topRating - baseline
                                        val nearTarget = if (hasBaseline) {
                                            topGain >= 3 && topRating >= targetPerSlot - 12
                                        } else {
                                            topRating >= targetPerSlot - 8
                                        }
                                        if (nearTarget || (allowFallback && topGain > 0)) topTier else null
                                    } else {
                                        null
                                    }
                                }
                            }
                        } ?: return@forEachIndexed

                        val targetAch = chosenTier.first
                        val targetLabel = chosenTier.second
                        val targetRating = calcChartRating(chart.ds, targetAch)
                        val gain = if (hasBaseline) targetRating - baseline else targetRating

                        if (hasBaseline && gain <= 0) return@forEachIndexed
                        if (!allowFallback) {
                            if (hasBaseline && poolFloor == 0 && targetRating < (targetPerSlot - 25).coerceAtLeast(1)) {
                                return@forEachIndexed
                            }
                            if (!hasBaseline && targetTier != TargetTierOption.AUTO && targetRating < targetPerSlot - 10) {
                                return@forEachIndexed
                            }
                            if (!hasBaseline && targetRating > targetPerSlot + 40 && targetTier == TargetTierOption.AUTO) {
                                return@forEachIndexed
                            }
                        }

                        val softness = chart.fitDs?.takeIf { it > 0.0 }?.let { chart.ds - it }
                        val tags = chartTags.tagsFor(key).mapNotNull { chartTags.tagById[it] }
                        val isWaterTagged = tags.any { it.id == TAG_WATER }
                        val isHardTagged = tags.any { it.id == TAG_HARD }
                        val achGap = currentAch?.let { targetAch - it }
                        val isClose = achGap != null && achGap in 0.0001..1.2

                        var score = if (hasBaseline) {
                            gain.coerceAtMost(45) * 2.2
                        } else {
                            (25.0 - abs(targetRating - targetPerSlot).toDouble()).coerceAtLeast(0.0)
                        }

                        val dsExcess = chart.ds - comfortDs
                        if (dsExcess > 0.0) {
                            score -= dsExcess * dsExcess * 18.0
                        } else if (dsExcess in -0.8..0.0) {
                            score += 8.0
                        }

                        if (targetAch < 99.0) {
                            score -= if (targetAch < 98.0) 22.0 else 12.0
                        }

                        if (softness != null) {
                            score += softness.coerceIn(-0.6, 0.8) * (if (preferEasyFit) 45.0 else 28.0)
                        }
                        if (isWaterTagged) {
                            score += if (preferEasyFit) 24.0 else 15.0
                        }
                        if (isHardTagged) {
                            score -= 14.0
                        }
                        if (isClose && achGap != null) {
                            score += 18.0 + (1.2 - achGap) * 10.0
                        }
                        if (targetRating >= targetPerSlot) {
                            score += 12.0
                        }
                        if (poolFilter == RecommendPool.ALL) {
                            if (isNew && favorB15) score += 6.0
                            if (!isNew && favorB35) score += 6.0
                        }

                        val reason = buildReason(
                            hasBaseline = hasBaseline,
                            isNew = isNew,
                            poolFloor = poolFloor,
                            currentRating = currentRating,
                            achGap = achGap,
                            targetLabel = targetLabel,
                            softness = softness,
                            isWaterTagged = isWaterTagged,
                            targetRating = targetRating,
                            gain = gain,
                        )

                        val candidate = RecommendedChart(
                            song = song,
                            chartType = chartType,
                            levelIndex = levelIndex,
                            level = chart.level,
                            ds = chart.ds,
                            fitDs = chart.fitDs,
                            isNew = isNew,
                            currentAchievement = currentAch,
                            currentRating = currentRating,
                            targetAchievement = targetAch,
                            targetRankLabel = targetLabel,
                            targetRating = targetRating,
                            gain = gain,
                            softness = softness,
                            tags = tags.filter { it.id != TAG_WATER && it.id != TAG_HARD }.take(2),
                            isCloseToTarget = isClose,
                            isWaterTagged = isWaterTagged,
                            reason = reason,
                            priorityScore = score,
                        )

                        if (bestForChartType == null || candidate.priorityScore > bestForChartType!!.priorityScore) {
                            bestForChartType = candidate
                        }
                    }

                    if (bestForChartType != null) {
                        bestPerSongType.add(bestForChartType!!)
                    }
                }
            }
            return bestPerSongType
        }

        val primary = collectCandidates(allowFallback = false)
        val pool = primary.ifEmpty { collectCandidates(allowFallback = true) }
        val sorted = pool
            .sortedWith(
                compareByDescending<RecommendedChart> { it.priorityScore }
                    .thenByDescending { it.gain }
                    .thenBy { it.ds },
            )
            .take(limit)

        val simulation = simulateTargetReach(
            recommendations = sorted,
            currentTotal = currentTotal,
            targetTotal = safeTargetTotal,
            songMap = songMap,
            scores = scores,
            prober = prober,
            useManualCurrent = useManualCurrent,
            manualFloor = syntheticFloor,
        )

        return RatingRecommendationResult(
            hasPlayerBaseline = hasBaseline,
            usingManualCurrent = useManualCurrent,
            currentTotal = currentTotal,
            targetTotal = safeTargetTotal,
            gap = gap,
            b35CurrentSum = if (useManualCurrent) syntheticFloor * 35 else realB50.b35Sum,
            b15CurrentSum = if (useManualCurrent) syntheticFloor * 15 else realB50.b15Sum,
            b35Floor = b35Floor,
            b15Floor = b15Floor,
            b35Count = b35Count,
            b15Count = b15Count,
            targetPerSlot = targetPerSlot,
            comfortDs = comfortDs,
            recommendations = sorted,
            simulation = simulation,
        )
    }

    private fun buildReason(
        hasBaseline: Boolean,
        isNew: Boolean,
        poolFloor: Int,
        currentRating: Int,
        achGap: Double?,
        targetLabel: String,
        softness: Double?,
        isWaterTagged: Boolean,
        targetRating: Int,
        gain: Int,
    ): String {
        val parts = ArrayList<String>(3)
        if (achGap != null && achGap in 0.0001..1.2) {
            parts.add("差 ${String.format(Locale.US, "%.2f", achGap)}% 到 $targetLabel")
        } else if (hasBaseline && poolFloor == 0) {
            parts.add("补${if (isNew) "B15" else "B35"}空位")
        } else if (hasBaseline && currentRating > poolFloor) {
            parts.add("提分替代原成绩 $currentRating")
        }

        if (isWaterTagged) {
            parts.add("社区标注偏水")
        } else if (softness != null && softness >= 0.12) {
            parts.add("拟合偏水 -${String.format(Locale.US, "%.2f", softness)}")
        }

        if (parts.isEmpty()) {
            if (hasBaseline) {
                parts.add("可达 $targetRating（+$gain）")
            } else {
                parts.add("单曲 $targetRating 分")
            }
        }
        return parts.joinToString(" · ")
    }

    private fun simulateTargetReach(
        recommendations: List<RecommendedChart>,
        currentTotal: Int,
        targetTotal: Int,
        songMap: Map<Int, Song>,
        scores: List<ScoreRow>,
        prober: ProberRow?,
        useManualCurrent: Boolean,
        manualFloor: Int,
    ): TargetSimulation {
        val top = recommendations.take(30)
        if (top.isEmpty()) {
            return TargetSimulation(null, currentTotal, currentTotal, 0)
        }
        val baseline = if (useManualCurrent) {
            val syntheticProber = ProberRow(
                playerName = "",
                nickname = "",
                rating = currentTotal,
                b35Floor = manualFloor,
                b15Floor = manualFloor,
                b35Sum = manualFloor * 35,
                b15Sum = manualFloor * 15,
                updatedAt = "",
            )
            buildPlaylistRatingBaseline(songMap, emptyList(), syntheticProber)
        } else {
            buildPlaylistRatingBaseline(songMap, scores, prober)
        }
        val simItems = ArrayList<PlaylistItemRow>(top.size)
        var songsNeeded: Int? = null
        var after10 = currentTotal
        var after30 = currentTotal

        top.forEachIndexed { idx, rec ->
            simItems.add(
                PlaylistItemRow(
                    id = "sim_$idx",
                    playlistId = "sim",
                    songId = rec.song.id,
                    chartType = rec.chartType,
                    levelIndex = rec.levelIndex,
                    targetAchievement = rec.targetAchievement,
                    sortOrder = idx,
                    createdAt = "",
                ),
            )
            val est = baseline.estimate(simItems)
            val projected = currentTotal + est.totalGain
            if (songsNeeded == null && projected >= targetTotal) {
                songsNeeded = idx + 1
            }
            if (idx == 9 || (idx == top.lastIndex && top.size < 10)) {
                after10 = projected
            }
            after30 = projected
        }
        if (top.size < 10) after10 = after30

        return TargetSimulation(
            songsNeededToReachTarget = songsNeeded,
            projectedAfterTop10 = after10,
            projectedAfterTop30 = after30,
            topCountUsed = top.size,
        )
    }
}

// ---------------------------------------------------------------------------
// 3. 假想 Rating（假想时刻 / 假想 B50）
// ---------------------------------------------------------------------------

const val SETTING_IMAGINARY_PLANS = "imaginaryPlans"

data class ImaginaryEntry(
    val songId: Int,
    val chartType: ChartType,
    val levelIndex: Int,
    val achievements: Double,
    val fc: String? = null,
    val fs: String? = null,
) {
    fun key(): String = scoreKey(songId, chartType, levelIndex)

    fun toJson(): JSONObject = JSONObject()
        .put("songId", songId)
        .put("chartType", chartType.name)
        .put("levelIndex", levelIndex)
        .put("achievements", achievements)
        .put("fc", fc ?: JSONObject.NULL)
        .put("fs", fs ?: JSONObject.NULL)

    companion object {
        fun fromJson(json: JSONObject): ImaginaryEntry = ImaginaryEntry(
            songId = json.optInt("songId"),
            chartType = if (json.optString("chartType") == "DX") ChartType.DX else ChartType.SD,
            levelIndex = json.optInt("levelIndex", 3),
            achievements = json.optDouble("achievements", 100.5).coerceIn(0.0, 101.0),
            fc = json.optStringOrNull("fc")?.takeIf { it.isNotBlank() && it != "null" },
            fs = json.optStringOrNull("fs")?.takeIf { it.isNotBlank() && it != "null" },
        )
    }
}

data class ImaginaryPlan(
    val id: String,
    val name: String,
    val entries: List<ImaginaryEntry>,
    val updatedAt: String,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("entries", JSONArray(entries.map { it.toJson() }))
        .put("updatedAt", updatedAt)

    companion object {
        fun fromJson(json: JSONObject): ImaginaryPlan {
            val arr = json.optJSONArray("entries")
            val entries = if (arr == null) {
                emptyList()
            } else {
                (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let(ImaginaryEntry::fromJson)
                }
            }
            return ImaginaryPlan(
                id = json.optString("id").ifBlank { newId("imag") },
                name = json.optString("name").ifBlank { "未命名假想" },
                entries = entries,
                updatedAt = json.optString("updatedAt").ifBlank { nowIso() },
            )
        }
    }
}

data class ImaginaryB50Computed(
    val summary: B50Summary,
    val b35Count: Int,
    val b15Count: Int,
)

object ImaginaryB50Engine {
    const val B35_LIMIT = 35
    const val B15_LIMIT = 15

    fun parsePlans(raw: String?): List<ImaginaryPlan> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let(ImaginaryPlan::fromJson)
            }.sortedByDescending { it.updatedAt }
        }.getOrElse { emptyList() }
    }

    fun encodePlans(plans: List<ImaginaryPlan>): String =
        JSONArray(plans.map { it.toJson() }).toString()

    fun compute(
        entries: List<ImaginaryEntry>,
        songsById: Map<Int, Song>,
    ): ImaginaryB50Computed {
        val scoreOrder = compareByDescending<ScoreRow> { it.dxRating }
            .thenByDescending { it.achievements }
            .thenBy { it.songId }

        val b35Rows = ArrayList<ScoreRow>()
        val b15Rows = ArrayList<ScoreRow>()
        val seenKeys = HashSet<String>()

        for (entry in entries) {
            val k = entry.key()
            if (!seenKeys.add(k)) continue
            val song = songsById[entry.songId]
            val chart = song?.chart(entry.chartType, entry.levelIndex)
            val ds = chart?.ds ?: 0.0
            val rating = calcChartRating(ds, entry.achievements)
            val maxDx = (chart?.notes?.sum() ?: 0) * 3
            val estDxScore = if (maxDx > 0) (maxDx * (entry.achievements.coerceAtMost(100.5) / 101.0)).toInt() else 0
            val isNew = isChartNew(song, entry.chartType, entry.levelIndex)
            val row = ScoreRow(
                key = k,
                songId = entry.songId,
                chartType = entry.chartType,
                levelIndex = entry.levelIndex,
                achievements = entry.achievements,
                dxRating = rating,
                dxScore = estDxScore,
                rate = getCoefficient(entry.achievements).rank,
                fc = entry.fc,
                fs = entry.fs,
                isB15 = isNew,
                isB35 = !isNew,
            )
            if (isNew) b15Rows.add(row) else b35Rows.add(row)
        }

        val b35Top = b35Rows.sortedWith(scoreOrder).take(B35_LIMIT)
        val b15Top = b15Rows.sortedWith(scoreOrder).take(B15_LIMIT)
        val b35Sum = b35Top.sumOf { it.displayRating() }
        val b15Sum = b15Top.sumOf { it.displayRating() }
        val summary = B50Summary(
            b35 = b35Top,
            b15 = b15Top,
            b35Sum = b35Sum,
            b15Sum = b15Sum,
            totalRating = b35Sum + b15Sum,
            b35Floor = b35Top.lastOrNull()?.dxRating ?: 0,
            b15Floor = b15Top.lastOrNull()?.dxRating ?: 0,
            b35Avg = if (b35Top.isNotEmpty()) b35Sum.toDouble() / b35Top.size else 0.0,
            b15Avg = if (b15Top.isNotEmpty()) b15Sum.toDouble() / b15Top.size else 0.0,
        )
        return ImaginaryB50Computed(
            summary = summary,
            b35Count = b35Rows.size,
            b15Count = b15Rows.size,
        )
    }

    fun importFromCurrentB50(
        scores: List<ScoreRow>,
        songsById: Map<Int, Song>,
        prober: ProberRow? = null,
    ): List<ImaginaryEntry> {
        val b50 = computeB50(scores, songsById, prober)
        return (b50.b35 + b50.b15).map { row ->
            ImaginaryEntry(
                songId = row.songId,
                chartType = row.chartType,
                levelIndex = row.levelIndex,
                achievements = row.achievements,
                fc = row.fc,
                fs = row.fs,
            )
        }
    }
}
