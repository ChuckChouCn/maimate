package com.maimai.favpoc.data

import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max

val DIFFICULTY_NAMES = listOf("BASIC", "ADVANCED", "EXPERT", "MASTER", "Re:MASTER")
val DIFFICULTY_SHORT_NAMES = listOf("BASIC", "ADV", "EXPERT", "MASTER", "Re:MAS")
val DIFFICULTY_COLORS = listOf("#3DDC84", "#FFC53D", "#FF5C5C", "#B26BFF", "#F2F4F8")
val DIFFICULTY_TEXT = listOf("#06210F", "#241A00", "#2A0505", "#FFFFFF", "#101014")

// 每首歌最近一次手动选择的谱面，按歌曲 ID 存成 JSON。
const val SETTING_CHART_PREFS = "chartPreferences"

/** 读取某首歌最近一次手动选择的谱面。 */
fun storedChartPreference(settings: Map<String, String>, songId: Int): Pair<ChartType, Int>? {
    val raw = settings[SETTING_CHART_PREFS] ?: return null
    val stored = runCatching { JSONObject(raw).optString(songId.toString()) }.getOrNull()
    if (stored.isNullOrBlank()) return null
    val parts = stored.split(':')
    if (parts.size < 2) return null
    val type = ChartType.entries.firstOrNull { it.name == parts[0] } ?: return null
    val levelIndex = parts[1].toIntOrNull() ?: return null
    return type to levelIndex
}

/** 读取某首歌最近一次保存的目标达成率。 */
fun storedTargetPreference(settings: Map<String, String>, songId: Int): Double? {
    val raw = settings[SETTING_CHART_PREFS] ?: return null
    val stored = runCatching { JSONObject(raw).optString(songId.toString()) }.getOrNull()
    if (stored.isNullOrBlank()) return null
    val parts = stored.split(':')
    return parts.getOrNull(2)?.toDoubleOrNull()?.takeIf { it in 0.0..100.5 }
}

/**
 * 公众号收藏只带曲名和 SD/DX，不带难度。导入时优先沿用这首歌在 App 内
 * 手动选过的谱面，其次使用该曲该类型下 rating 最高（实际在打）的谱面，
 * 最后才回退到 MASTER。这样封面上的难度不会一律变成紫色。
 */
fun preferredLevelIndex(
    song: Song,
    type: ChartType,
    settings: Map<String, String>,
    scores: List<ScoreRow>,
): Int {
    val charts = song.chartsOf(type)
    if (charts.isEmpty()) return 3
    val stored = storedChartPreference(settings, song.id)
    if (stored != null && stored.first == type && stored.second in charts.indices) {
        return stored.second
    }
    val best = scores.asSequence()
        .filter { it.songId == song.id && it.chartType == type && it.levelIndex in charts.indices }
        .maxWithOrNull(compareBy<ScoreRow> { it.dxRating }.thenBy { it.levelIndex })
    if (best != null) return best.levelIndex
    return if (charts.size > 3) 3 else charts.lastIndex
}

// 当前装载到收藏夹槽位的歌单。
const val SETTING_FAVORITE_PLAYLIST = "favoritePlaylistId"

// 用户选择忽略的更新版本号（versionName）。
const val SETTING_IGNORED_UPDATE_VERSION = "ignoredUpdateVersion"

fun difficultyName(index: Int): String = DIFFICULTY_NAMES.getOrElse(index) { "D$index" }

fun difficultyShortName(index: Int): String = DIFFICULTY_SHORT_NAMES.getOrElse(index) { "D$index" }

fun chartTypeLabel(type: ChartType): String = if (type == ChartType.DX) "DX" else "标准"

fun formatFitDs(fitDs: Double): String = String.format(java.util.Locale.US, "%.2f", fitDs)

/**
 * 判断指定曲目的某个谱面（标准/DX）是否属于当前版本新曲（计入 B15）。
 * 部分老歌（maimai ~ FiNALE）在当前版本追加了 DX 谱面导致整曲 isNew=true，
 * 其标准谱面仍属于旧歌（B35），只有 DX 谱面才计入 B15。
 */
fun isChartNew(song: Song?, chartType: ChartType): Boolean {
    if (song == null || !song.isNew) return false
    if (chartType == ChartType.DX) return true
    return song.chartsOf(ChartType.DX).isEmpty() || song.version.contains("でらっくす")
}

fun difficultyColor(index: Int): String = DIFFICULTY_COLORS.getOrElse(index) { "#6B7488" }

fun difficultyTextColor(index: Int): String = DIFFICULTY_TEXT.getOrElse(index) { "#FFFFFF" }

fun chartOptions(song: Song): List<ChartOption> {
    val out = ArrayList<ChartOption>()
    for (type in ChartType.entries) {
        song.chartsOf(type).forEachIndexed { index, chart ->
            out.add(
                ChartOption(
                    type = type,
                    levelIndex = index,
                    level = chart.level,
                    ds = chart.ds,
                    charter = chart.charter,
                    fitDs = chart.fitDs,
                ),
            )
        }
    }
    return out.sortedWith(compareBy<ChartOption> { it.type }.thenBy { it.levelIndex })
}

fun defaultChart(song: Song): ChartOption? {
    val options = chartOptions(song)
    return options.firstOrNull { it.levelIndex == 3 } ?: options.firstOrNull()
}

fun normalizeTitle(raw: String): String = if (raw == "　") raw else raw.trim()

fun coverUrl(songId: Int): String = "https://assets2.lxns.net/maimai/jacket/$songId.png"

private const val HOST_DF = "www.diving-fish.com"
private const val HOST_LXNS = "assets2.lxns.net"

object CoverRouteMemory {
    private val winners = ConcurrentHashMap<Int, String>()
    private val hostNetworkFailures = ConcurrentHashMap<String, AtomicInteger>()

    fun winningUrl(songId: Int): String? = winners[songId]

    fun recordSuccess(songId: Int, url: String) {
        winners[songId] = url
        hostOf(url)?.let { hostNetworkFailures[it]?.set(0) }
    }

    fun recordNetworkFailure(url: String) {
        val host = hostOf(url) ?: return
        hostNetworkFailures.computeIfAbsent(host) { AtomicInteger(0) }.incrementAndGet()
    }

    fun isHostDegraded(host: String): Boolean =
        (hostNetworkFailures[host]?.get() ?: 0) >= 3

    private fun hostOf(url: String): String? = when {
        url.contains(HOST_DF) -> HOST_DF
        url.contains(HOST_LXNS) -> HOST_LXNS
        else -> null
    }
}

fun coverUrls(songId: Int, song: Song? = null): List<String> {
    if (songId <= 0) return emptyList()
    val lxns = coverUrl(songId)
    val urls = ArrayList<String>(4)
    CoverRouteMemory.winningUrl(songId)?.let { urls.add(it) }

    if (song != null) {
        val dfId = if (song.chartsOf(ChartType.SD).isNotEmpty() || songId >= 10000) {
            songId
        } else {
            10000 + songId
        }
        val df = "https://$HOST_DF/covers/${dfId.toString().padStart(5, '0')}.png"
        // Diving-Fish serves ~96% of songs ~4x faster; fall back to lxns for newer titles or if DF is degraded.
        if (CoverRouteMemory.isHostDegraded(HOST_DF) && !CoverRouteMemory.isHostDegraded(HOST_LXNS)) {
            urls.add(lxns)
            urls.add(df)
        } else {
            urls.add(df)
            urls.add(lxns)
        }
    } else {
        urls.add(lxns)
        urls.add("https://$HOST_DF/covers/${songId.toString().padStart(5, '0')}.png")
        if (songId < 10000) {
            urls.add("https://$HOST_DF/covers/${(10000 + songId).toString().padStart(5, '0')}.png")
        }
    }
    return urls.distinct()
}

fun genreHint(genre: String, songId: Int? = null): String {
    if (songId == 383) return "genre2"
    if (songId == 131) return "genre5"
    if (genre.contains("流行") || genre.contains("POPS")) return "genre1"
    if (genre.lowercase().contains("niconico")) return "genre2"
    if (genre.contains("东方") || genre.contains("東方")) return "genre3"
    if (genre.contains("其他") || genre.contains("ゲーム")) return "genre4"
    if (genre.contains("舞萌") || genre == "maimai") return "genre5"
    if (genre.contains("音击") || genre.contains("CHUNITHM")) return "genre6"
    return ""
}

fun remoteMatchKey(title: String, chartType: String): String =
    "${normalizeTitle(title).lowercase()}|$chartType"

data class RemoteMatch(val song: Song?, val ambiguous: Boolean)

fun findSongForRemote(remote: RemoteItem, songs: List<Song>): RemoteMatch {
    val title = normalizeTitle(remote.title).lowercase()
    val candidates = songs.filter { it.title.lowercase() == title }
    if (candidates.isEmpty()) return RemoteMatch(null, false)
    if (candidates.size == 1) return RemoteMatch(candidates[0], false)

    fun hasType(song: Song) = when (remote.chartType) {
        ChartType.DX -> song.chartsOf(ChartType.DX).isNotEmpty()
        ChartType.SD -> song.chartsOf(ChartType.SD).isNotEmpty()
    }

    val typed = candidates.filter(::hasType)
    val pool = typed.ifEmpty { candidates }
    if (remote.artist.isNotBlank()) {
        val artist = remote.artist.lowercase()
        val byArtist = pool.filter {
            it.artist.lowercase().contains(artist) || artist.contains(it.artist.lowercase())
        }
        if (byArtist.size == 1) return RemoteMatch(byArtist[0], false)
    }
    return RemoteMatch(pool.first(), pool.size > 1)
}

fun slotChartText(type: ChartType, index: Int, ds: Double, level: String): String {
    val levelText = if (level.isNotBlank()) level else difficultyName(index)
    return "$type $levelText (${String.format("%.1f", ds)})"
}

fun maxChartDs(song: Song): Double = song.charts.values.flatten().maxOfOrNull { it.ds } ?: 0.0

fun searchSongs(songs: List<Song>, query: String): List<Song> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return songs
    return songs.filter {
        it.searchText.contains(q) || it.title.lowercase().contains(q) || it.id.toString() == q
    }
}

fun List<Song>.sortedByKey(key: String): List<Song> = when (key) {
    "title" -> sortedWith(compareBy({ it.title.lowercase() }, { it.id }))
    "id" -> sortedBy { it.id }
    else -> sortedWith(compareByDescending<Song> { it.maxDs() }.thenBy { it.id })
}

fun clampDs(value: Double): Double = max(0.0, value)
