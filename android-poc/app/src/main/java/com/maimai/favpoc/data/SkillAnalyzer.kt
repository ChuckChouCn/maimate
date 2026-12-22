package com.maimai.favpoc.data

import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.math.tanh

enum class AnalysisScope {
    COMBINED,
    B50_ONLY,
}

enum class ConfidenceLevel {
    HIGH,
    MEDIUM,
    LOW,
    NONE,
}

data class ChartPerformanceItem(
    val songId: Int,
    val chartType: ChartType,
    val levelIndex: Int,
    val ds: Double,
    val fitDs: Double?,
    val achievements: Double,
    val dxRating: Int,
    val inB50: Boolean,
    val b50Label: String?,
    val achDelta: Double?,
)

data class TagSkillStat(
    val tag: ChartTag,
    val group: TagGroup?,
    val abilityIndex: Int,
    val rawScore: Double,
    val confidence: ConfidenceLevel,
    val b50Count: Int,
    val b50Share: Double,
    val baselineShare: Double,
    val expectedB50Count: Double,
    val playedInBandCount: Int,
    val b50HitRate: Double?,
    val avgAchievement: Double?,
    val avgAchDelta: Double?,
    val avgRating: Double?,
    val highlightCharts: List<ChartPerformanceItem>,
    val struggleCharts: List<ChartPerformanceItem>,
)

data class SkillAnalysisReport(
    val scope: AnalysisScope,
    val b50Summary: B50Summary,
    val b50TotalCount: Int,
    val taggedB50Count: Int,
    val playedInBandCount: Int,
    val taggedPlayedInBandCount: Int,
    val bandMinDs: Double,
    val bandMaxDs: Double,
    val archetypeTitle: String,
    val archetypeSubtitle: String,
    val radarStats: List<TagSkillStat>,
    val strengthTags: List<TagSkillStat>,
    val weaknessTags: List<TagSkillStat>,
    val difficultyStats: List<TagSkillStat>,
    val allTagStats: List<TagSkillStat>,
    val lowCoverageWarning: Boolean,
    val limitedHistoryHint: Boolean,
)

/**
 * Pure Kotlin player skill analyzer based on DXRating community chart tags
 * and local B50 / full score history.
 */
object SkillAnalyzer {
    const val GROUP_PATTERNS = 1
    const val GROUP_DIFFICULTY = 2
    const val GROUP_EVALUATION = 3

    private val RADAR_TAG_IDS = listOf(15, 14, 16, 21, 22)

    private const val KERNEL_BANDWIDTH = 0.45
    private const val MIN_BASELINE_CHARTS = 80
    private const val ENRICHMENT_PRIOR_M = 6.0
    private const val HIT_RATE_PRIOR_M = 4.0

    private data class PlayedChartEntry(
        val key: String,
        val score: ScoreRow,
        val officialDs: Double,
        val effDs: Double,
        val fitDs: Double?,
        val inB50: Boolean,
        val b50Label: String?,
        val tagIds: List<Int>,
    )

    fun analyze(
        songs: List<Song>,
        scores: List<ScoreRow>,
        prober: ProberRow?,
        catalog: ChartTagCatalog,
        scope: AnalysisScope,
    ): SkillAnalysisReport {
        val songMap = songs.associateBy { it.id }
        val b50Summary = computeB50(scores, songMap, prober)
        val b50Entries = ArrayList<Pair<ScoreRow, String>>(b50Summary.b35.size + b50Summary.b15.size)
        b50Summary.b35.forEachIndexed { idx, row -> b50Entries.add(row to "B35 #${idx + 1}") }
        b50Summary.b15.forEachIndexed { idx, row -> b50Entries.add(row to "B15 #${idx + 1}") }

        val b50LabelByKey = HashMap<String, String>(b50Entries.size)
        b50Entries.forEach { (row, label) -> b50LabelByKey[row.key] = label }

        val b50DsList = b50Entries.mapNotNull { (row, _) ->
            songMap[row.songId]?.chart(row.chartType, row.levelIndex)?.ds?.takeIf { it > 0.0 }
        }.sorted()

        var bandMin = if (b50DsList.isNotEmpty()) {
            (percentile(b50DsList, 0.10) - 0.3).coerceAtLeast(1.0)
        } else {
            12.0
        }
        var bandMax = if (b50DsList.isNotEmpty()) {
            (percentile(b50DsList, 0.90) + 0.3).coerceAtMost(15.5)
        } else {
            14.0
        }
        if (bandMax < bandMin) {
            bandMax = bandMin
        }

        // Catalog baseline within operating difficulty band
        val catalogCharts = buildCatalogChartEntries(songMap, catalog)
        var baselineCharts = catalogCharts.filter { it.ds in bandMin..bandMax }
        while (baselineCharts.size < MIN_BASELINE_CHARTS && (bandMin > 1.0 || bandMax < 15.5)) {
            bandMin = (bandMin - 0.5).coerceAtLeast(1.0)
            bandMax = (bandMax + 0.5).coerceAtMost(15.5)
            baselineCharts = catalogCharts.filter { it.ds in bandMin..bandMax }
        }
        if (baselineCharts.isEmpty()) {
            baselineCharts = catalogCharts
        }

        val totalBaselineTagged = baselineCharts.size
        val baselineTagCounts = HashMap<Int, Int>()
        baselineCharts.forEach { entry ->
            entry.tagIds.forEach { tagId ->
                baselineTagCounts[tagId] = (baselineTagCounts[tagId] ?: 0) + 1
            }
        }

        // B50 tagged items & within-bucket rating z-scores
        val b50TaggedItems = b50Entries.mapNotNull { (row, label) ->
            val tags = catalog.tagsFor(row.key)
            if (tags.isEmpty()) null else Triple(row, label, tags)
        }
        val taggedB50Count = b50TaggedItems.size

        val b35MeanStd = meanAndStd(b50Summary.b35.map { it.dxRating.toDouble() }, minStd = 8.0)
        val b15MeanStd = meanAndStd(b50Summary.b15.map { it.dxRating.toDouble() }, minStd = 8.0)
        val b50QualityByKey = HashMap<String, Double>(b50Entries.size)
        b50Summary.b35.forEach { row ->
            val q = ((row.dxRating - b35MeanStd.first) / b35MeanStd.second).coerceIn(-2.0, 2.0)
            b50QualityByKey[row.key] = q
        }
        b50Summary.b15.forEach { row ->
            val q = ((row.dxRating - b15MeanStd.first) / b15MeanStd.second).coerceIn(-2.0, 2.0)
            b50QualityByKey[row.key] = q
        }

        // Played band scores (for COMBINED mode)
        val playedMin = (bandMin - 0.5).coerceAtLeast(1.0)
        val playedMax = (bandMax + 0.5).coerceAtMost(15.5)
        val playedBandEntries = if (scope == AnalysisScope.COMBINED) {
            scores.mapNotNull { row ->
                val chart = songMap[row.songId]?.chart(row.chartType, row.levelIndex)
                val officialDs = chart?.ds ?: 0.0
                val inB50 = b50LabelByKey.containsKey(row.key)
                if (!inB50 && (officialDs !in playedMin..playedMax || row.achievements < 70.0)) {
                    return@mapNotNull null
                }
                if (officialDs <= 0.0) return@mapNotNull null
                val effDs = chart?.fitDs?.takeIf { it > 0.0 } ?: officialDs
                PlayedChartEntry(
                    key = row.key,
                    score = row,
                    officialDs = officialDs,
                    effDs = effDs,
                    fitDs = chart?.fitDs,
                    inB50 = inB50,
                    b50Label = b50LabelByKey[row.key],
                    tagIds = catalog.tagsFor(row.key),
                )
            }
        } else {
            emptyList()
        }

        val taggedPlayedEntries = playedBandEntries.filter { it.tagIds.isNotEmpty() }
        val taggedPlayedInBandCount = taggedPlayedEntries.size

        // Compute difficulty-adjusted residuals in COMBINED mode
        val effResiduals = if (scope == AnalysisScope.COMBINED) {
            computeKernelResiduals(playedBandEntries) { it.effDs }
        } else {
            emptyMap()
        }
        val officialResiduals = if (scope == AnalysisScope.COMBINED) {
            computeKernelResiduals(playedBandEntries) { it.officialDs }
        } else {
            emptyMap()
        }
        val effResidualStd = residualStd(effResiduals.values)
        val officialResidualStd = residualStd(officialResiduals.values)

        val baseHitRate = if (taggedPlayedInBandCount > 0) {
            taggedB50Count.toDouble() / taggedPlayedInBandCount.toDouble()
        } else {
            0.0
        }

        // Evaluate every tag in catalog
        val allTagStats = catalog.tags.map { tag ->
            val group = catalog.groupById[tag.groupId]
            val baselineCount = baselineTagCounts[tag.id] ?: 0
            val baselineShare = if (totalBaselineTagged > 0) {
                baselineCount.toDouble() / totalBaselineTagged.toDouble()
            } else {
                0.0
            }
            val expectedB50Count = taggedB50Count * baselineShare

            val b50Hits = b50TaggedItems.filter { tag.id in it.third }
            val b50Count = b50Hits.size
            val b50Share = if (taggedB50Count > 0) {
                b50Count.toDouble() / taggedB50Count.toDouble()
            } else {
                0.0
            }

            val enrichmentScore = if (taggedB50Count > 0 && baselineShare > 0.0) {
                val pShrunk = (b50Count + ENRICHMENT_PRIOR_M * baselineShare) /
                    (taggedB50Count + ENRICHMENT_PRIOR_M)
                val denom = sqrt(
                    baselineShare * (1.0 - baselineShare) / (taggedB50Count + ENRICHMENT_PRIOR_M) + 0.0025,
                )
                (pShrunk - baselineShare) / denom
            } else {
                0.0
            }

            val qualityScore = if (b50Hits.isNotEmpty()) {
                val sumQ = b50Hits.sumOf { b50QualityByKey[it.first.key] ?: 0.0 }
                sumQ / (b50Count + 3.0)
            } else {
                0.0
            }

            val avgRating = if (b50Hits.isNotEmpty()) {
                b50Hits.sumOf { it.first.displayRating() }.toDouble() / b50Hits.size
            } else {
                null
            }

            if (scope == AnalysisScope.B50_ONLY) {
                val rawScore = if (taggedB50Count > 0) {
                    0.70 * enrichmentScore + 0.30 * qualityScore
                } else {
                    0.0
                }
                val abilityIndex = if (taggedB50Count > 0) {
                    (50.0 + 45.0 * tanh(rawScore / 2.2)).roundToInt().coerceIn(5, 98)
                } else {
                    50
                }
                val confidence = when {
                    taggedB50Count == 0 -> ConfidenceLevel.NONE
                    b50Count >= 4 || expectedB50Count >= 4.0 -> ConfidenceLevel.HIGH
                    b50Count >= 2 || expectedB50Count >= 2.0 -> ConfidenceLevel.MEDIUM
                    b50Count == 1 || expectedB50Count >= 1.0 -> ConfidenceLevel.LOW
                    else -> ConfidenceLevel.NONE
                }
                val highlights = b50Hits
                    .sortedWith(
                        compareByDescending<Triple<ScoreRow, String, List<Int>>> { it.first.dxRating }
                            .thenByDescending { it.first.achievements },
                    )
                    .take(12)
                    .map { (row, label, _) ->
                        val chart = songMap[row.songId]?.chart(row.chartType, row.levelIndex)
                        ChartPerformanceItem(
                            songId = row.songId,
                            chartType = row.chartType,
                            levelIndex = row.levelIndex,
                            ds = chart?.ds ?: 0.0,
                            fitDs = chart?.fitDs,
                            achievements = row.achievements,
                            dxRating = row.displayRating(),
                            inB50 = true,
                            b50Label = label,
                            achDelta = null,
                        )
                    }
                val avgAch = if (b50Hits.isNotEmpty()) {
                    b50Hits.sumOf { it.first.achievements } / b50Hits.size
                } else {
                    null
                }
                TagSkillStat(
                    tag = tag,
                    group = group,
                    abilityIndex = abilityIndex,
                    rawScore = rawScore,
                    confidence = confidence,
                    b50Count = b50Count,
                    b50Share = b50Share,
                    baselineShare = baselineShare,
                    expectedB50Count = expectedB50Count,
                    playedInBandCount = b50Count,
                    b50HitRate = null,
                    avgAchievement = avgAch,
                    avgAchDelta = null,
                    avgRating = avgRating,
                    highlightCharts = highlights,
                    struggleCharts = emptyList(),
                )
            } else {
                // COMBINED mode
                val playedWithTag = playedBandEntries.filter { tag.id in it.tagIds }
                val playedCount = playedWithTag.size
                val residualMap = if (tag.groupId == GROUP_DIFFICULTY) officialResiduals else effResiduals
                val resStd = if (tag.groupId == GROUP_DIFFICULTY) officialResidualStd else effResidualStd

                if (playedCount == 0) {
                    TagSkillStat(
                        tag = tag,
                        group = group,
                        abilityIndex = 50,
                        rawScore = 0.0,
                        confidence = ConfidenceLevel.NONE,
                        b50Count = 0,
                        b50Share = 0.0,
                        baselineShare = baselineShare,
                        expectedB50Count = expectedB50Count,
                        playedInBandCount = 0,
                        b50HitRate = null,
                        avgAchievement = null,
                        avgAchDelta = null,
                        avgRating = null,
                        highlightCharts = emptyList(),
                        struggleCharts = emptyList(),
                    )
                } else {
                    val sumPerfZ = playedWithTag.sumOf { entry ->
                        val delta = residualMap[entry.key] ?: 0.0
                        (delta / resStd).coerceIn(-2.5, 2.5)
                    }
                    val perfScore = sumPerfZ / (playedCount + 3.0)

                    val hitShrunk = (b50Count + HIT_RATE_PRIOR_M * baseHitRate) /
                        (playedCount + HIT_RATE_PRIOR_M)
                    val hitDenom = sqrt(
                        baseHitRate * (1.0 - baseHitRate) / (playedCount + HIT_RATE_PRIOR_M) + 0.01,
                    )
                    val hitZ = (hitShrunk - baseHitRate) / hitDenom

                    val rawScore = 0.55 * perfScore + 0.25 * hitZ + 0.20 * enrichmentScore
                    val abilityIndex = (50.0 + 45.0 * tanh(rawScore / 1.8)).roundToInt().coerceIn(5, 98)
                    val confidence = when {
                        playedCount >= 5 -> ConfidenceLevel.HIGH
                        playedCount >= 2 -> ConfidenceLevel.MEDIUM
                        else -> ConfidenceLevel.LOW
                    }

                    val items = playedWithTag.map { entry ->
                        ChartPerformanceItem(
                            songId = entry.score.songId,
                            chartType = entry.score.chartType,
                            levelIndex = entry.score.levelIndex,
                            ds = entry.officialDs,
                            fitDs = entry.fitDs,
                            achievements = entry.score.achievements,
                            dxRating = entry.score.displayRating(),
                            inB50 = entry.inB50,
                            b50Label = entry.b50Label,
                            achDelta = residualMap[entry.key],
                        )
                    }

                    val highlights = items
                        .filter { it.inB50 || (it.achDelta ?: 0.0) >= 0.0 }
                        .sortedWith(
                            compareByDescending<ChartPerformanceItem> { it.inB50 }
                                .thenByDescending { it.dxRating }
                                .thenByDescending { it.achDelta ?: 0.0 },
                        )
                        .take(12)

                    val struggles = items
                        .filter { !it.inB50 && (it.achDelta ?: 0.0) < -0.25 }
                        .sortedBy { it.achDelta ?: 0.0 }
                        .take(12)

                    val avgAch = playedWithTag.sumOf { it.score.achievements } / playedCount
                    val avgDelta = playedWithTag.sumOf { residualMap[it.key] ?: 0.0 } / playedCount
                    val hitRate = b50Count.toDouble() / playedCount.toDouble()

                    TagSkillStat(
                        tag = tag,
                        group = group,
                        abilityIndex = abilityIndex,
                        rawScore = rawScore,
                        confidence = confidence,
                        b50Count = b50Count,
                        b50Share = b50Share,
                        baselineShare = baselineShare,
                        expectedB50Count = expectedB50Count,
                        playedInBandCount = playedCount,
                        b50HitRate = hitRate,
                        avgAchievement = avgAch,
                        avgAchDelta = avgDelta,
                        avgRating = avgRating,
                        highlightCharts = highlights,
                        struggleCharts = struggles,
                    )
                }
            }
        }

        val statById = allTagStats.associateBy { it.tag.id }
        val radarStats = RADAR_TAG_IDS.mapNotNull { statById[it] }

        val patternStats = allTagStats.filter { it.tag.groupId == GROUP_PATTERNS }
        val strengthTags = patternStats
            .filter { stat ->
                stat.abilityIndex >= 56 && when (scope) {
                    AnalysisScope.B50_ONLY -> stat.b50Count >= 2 || (taggedB50Count < 10 && stat.b50Count >= 1)
                    AnalysisScope.COMBINED -> stat.playedInBandCount >= 2
                }
            }
            .sortedWith(
                compareByDescending<TagSkillStat> { it.abilityIndex }
                    .thenByDescending { it.rawScore },
            )
            .take(4)

        val weaknessTags = patternStats
            .filter { stat ->
                stat.abilityIndex <= 44 && when (scope) {
                    AnalysisScope.B50_ONLY -> stat.expectedB50Count >= 2.0
                    AnalysisScope.COMBINED -> stat.playedInBandCount >= 2
                }
            }
            .sortedWith(
                compareBy<TagSkillStat> { it.abilityIndex }
                    .thenBy { it.rawScore },
            )
            .take(4)

        val difficultyStats = allTagStats.filter { it.tag.groupId == GROUP_DIFFICULTY }

        val lowCoverageWarning = b50Entries.isNotEmpty() && taggedB50Count < 10
        val limitedHistoryHint = scope == AnalysisScope.COMBINED && scores.size <= b50Entries.size + 10

        val (archetypeTitle, archetypeSubtitle) = deriveArchetype(
            b50Count = b50Entries.size,
            taggedB50Count = taggedB50Count,
            radarStats = radarStats,
            strengthTags = strengthTags,
            weaknessTags = weaknessTags,
        )

        return SkillAnalysisReport(
            scope = scope,
            b50Summary = b50Summary,
            b50TotalCount = b50Entries.size,
            taggedB50Count = taggedB50Count,
            playedInBandCount = playedBandEntries.size,
            taggedPlayedInBandCount = taggedPlayedInBandCount,
            bandMinDs = bandMin,
            bandMaxDs = bandMax,
            archetypeTitle = archetypeTitle,
            archetypeSubtitle = archetypeSubtitle,
            radarStats = radarStats,
            strengthTags = strengthTags,
            weaknessTags = weaknessTags,
            difficultyStats = difficultyStats,
            allTagStats = allTagStats,
            lowCoverageWarning = lowCoverageWarning,
            limitedHistoryHint = limitedHistoryHint,
        )
    }

    private data class CatalogChartEntry(
        val key: String,
        val ds: Double,
        val tagIds: List<Int>,
    )

    private fun buildCatalogChartEntries(
        songMap: Map<Int, Song>,
        catalog: ChartTagCatalog,
    ): List<CatalogChartEntry> {
        val list = ArrayList<CatalogChartEntry>(catalog.charts.size)
        for ((key, tagIds) in catalog.charts) {
            if (tagIds.isEmpty()) continue
            val parts = key.split(':')
            if (parts.size != 3) continue
            val songId = parts[0].toIntOrNull() ?: continue
            val chartType = if (parts[1] == "DX") ChartType.DX else ChartType.SD
            val levelIndex = parts[2].toIntOrNull() ?: continue
            val ds = songMap[songId]?.chart(chartType, levelIndex)?.ds ?: continue
            if (ds > 0.0) {
                list.add(CatalogChartEntry(key = key, ds = ds, tagIds = tagIds))
            }
        }
        return list
    }

    private fun computeKernelResiduals(
        entries: List<PlayedChartEntry>,
        dsSelector: (PlayedChartEntry) -> Double,
    ): Map<String, Double> {
        if (entries.size < 2) return emptyMap()
        val meanAch = entries.sumOf { it.score.achievements } / entries.size
        val result = HashMap<String, Double>(entries.size)
        for (i in entries.indices) {
            val target = entries[i]
            val targetDs = dsSelector(target)
            var weightSum = 0.0
            var weightedAchSum = 0.0
            for (j in entries.indices) {
                if (i == j) continue
                val other = entries[j]
                val diff = (dsSelector(other) - targetDs) / KERNEL_BANDWIDTH
                val w = exp(-0.5 * diff * diff)
                weightSum += w
                weightedAchSum += w * other.score.achievements
            }
            val expectedAch = if (weightSum >= 0.2) weightedAchSum / weightSum else meanAch
            result[target.key] = target.score.achievements - expectedAch
        }
        return result
    }

    private fun residualStd(values: Collection<Double>): Double {
        if (values.size < 2) return 0.45
        val mean = values.sum() / values.size
        val variance = values.sumOf { val d = it - mean; d * d } / values.size
        return max(0.45, sqrt(variance))
    }

    private fun meanAndStd(values: List<Double>, minStd: Double): Pair<Double, Double> {
        if (values.isEmpty()) return 0.0 to minStd
        val mean = values.sum() / values.size
        if (values.size < 2) return mean to minStd
        val variance = values.sumOf { val d = it - mean; d * d } / values.size
        return mean to max(minStd, sqrt(variance))
    }

    private fun percentile(sorted: List<Double>, p: Double): Double {
        if (sorted.isEmpty()) return 0.0
        val idx = (p * (sorted.size - 1)).coerceIn(0.0, (sorted.size - 1).toDouble())
        val lo = floor(idx).toInt()
        val hi = (lo + 1).coerceAtMost(sorted.lastIndex)
        val frac = idx - lo
        return sorted[lo] * (1.0 - frac) + sorted[hi] * frac
    }

    private fun deriveArchetype(
        b50Count: Int,
        taggedB50Count: Int,
        radarStats: List<TagSkillStat>,
        strengthTags: List<TagSkillStat>,
        weaknessTags: List<TagSkillStat>,
    ): Pair<String, String> {
        if (b50Count == 0 || taggedB50Count < 4) {
            return "样本积累中" to "当前高定数已标注谱面较少，建议积累更多 12+ 成绩后再观察明显偏向"
        }

        val validRadar = radarStats.filter { it.confidence != ConfidenceLevel.NONE }
        val topRadar = validRadar.maxByOrNull { it.abilityIndex }
        val minRadar = validRadar.minByOrNull { it.abilityIndex }
        val spread = if (topRadar != null && minRadar != null) {
            topRadar.abilityIndex - minRadar.abilityIndex
        } else {
            0
        }

        val topPattern = strengthTags.firstOrNull()
        val title = when {
            topRadar != null && topRadar.abilityIndex >= 58 && spread >= 12 -> when (topRadar.tag.id) {
                15 -> if (topPattern != null) "键盘${topPattern.tag.name}型" else "键盘输出型"
                14 -> if (topPattern != null) "星星${topPattern.tag.name}型" else "星星技巧型"
                16 -> "扎实底力型"
                21 -> "高体力耐力型"
                22 -> "高物量爆发型"
                else -> "专精推进型"
            }
            topPattern != null -> "${topPattern.tag.name}擅长型"
            else -> "均衡发展型"
        }

        val strengthText = if (strengthTags.isNotEmpty()) {
            "擅长 ${strengthTags.take(2).joinToString("、") { it.tag.name }}"
        } else {
            "各配置表现较为均衡"
        }
        val weaknessText = if (weaknessTags.isNotEmpty()) {
            "短板偏 ${weaknessTags.take(2).joinToString("、") { it.tag.name }}"
        } else {
            "暂无明显短板配置"
        }
        return title to "$strengthText · $weaknessText"
    }
}
