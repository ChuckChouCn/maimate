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
 * 判断指定曲目的某个谱面（标准/DX）是否属于 B15 新曲池。
 * 舞萌DX 2027 起官方规则改为「最新两个版本」计入 B15（例如 2026 + 2027），
 * 曲库的 isNew 标记按该规则生成；标准谱和 DX 谱可能在不同版本追加（补谱），
 * 因此优先按谱面自身的版本标记判断，旧数据没有谱面级标记时回退到整曲标记。
 */
fun isChartNew(song: Song?, chartType: ChartType, levelIndex: Int? = null): Boolean {
    if (song == null) return false
    val chart = (levelIndex?.let { song.chart(chartType, it) } ?: song.chartsOf(chartType).firstOrNull())
        ?: return false
    chart.isNew?.let { return it }
    if (!song.isNew) return false
    if (chartType == ChartType.DX) return true
    return song.chartsOf(ChartType.DX).isEmpty() || isDxEraVersion(song.version)
}

/** 指定谱面类型下是否存在计入 B15 新曲池的谱面。 */
fun hasNewChart(song: Song, chartType: ChartType): Boolean =
    song.chartsOf(chartType).indices.any { isChartNew(song, chartType, it) }

/** 指定谱面类型下是否存在仍计入 B35 旧曲池的谱面。 */
fun hasOldChart(song: Song, chartType: ChartType): Boolean =
    song.chartsOf(chartType).indices.any { !isChartNew(song, chartType, it) }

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
                    version = chart.version.ifBlank { song.version },
                    isNew = chart.isNew ?: song.isNew,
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

/**
 * 落雪曲库的 version 是细分版本号（如 25005、25506），而 versions 列表只给出
 * 基础版本（10000、11000、…、26000）。这里把细分版本号归入所属基础版本，
 * 并统一成国服版本名称，避免筛选面板出现上百个数字版本、每个版本只对应几首歌。
 */
private val VERSION_BASE_NAMES = listOf(
    10000 to "maimai",
    11000 to "maimai PLUS",
    12000 to "GreeN",
    13000 to "GreeN PLUS",
    14000 to "ORANGE",
    15000 to "ORANGE PLUS",
    16000 to "PiNK",
    17000 to "PiNK PLUS",
    18000 to "MURASAKi",
    18500 to "MURASAKi PLUS",
    19000 to "MiLK",
    19500 to "MiLK PLUS",
    19900 to "FiNALE",
    20000 to "舞萌DX",
    21000 to "舞萌DX 2021",
    22000 to "舞萌DX 2022",
    23000 to "舞萌DX 2023",
    24000 to "舞萌DX 2024",
    25000 to "舞萌DX 2025",
    25500 to "舞萌DX 2026",
    26000 to "舞萌DX 2027",
)

/** 旧版内置曲库（DivingFish）使用日服版本名，统一换算成国服叫法。 */
private val LEGACY_VERSION_TITLES = mapOf(
    "maimai GreeN" to "GreeN",
    "maimai GreeN PLUS" to "GreeN PLUS",
    "maimai ORANGE" to "ORANGE",
    "maimai ORANGE PLUS" to "ORANGE PLUS",
    "maimai PiNK" to "PiNK",
    "maimai PiNK PLUS" to "PiNK PLUS",
    "maimai MURASAKi" to "MURASAKi",
    "maimai MURASAKi PLUS" to "MURASAKi PLUS",
    "maimai MiLK" to "MiLK",
    "maimai MiLK PLUS" to "MiLK PLUS",
    "maimai FiNALE" to "FiNALE",
    "maimai でらっくす" to "舞萌DX",
    "maimai でらっくす PLUS" to "舞萌DX",
    "maimai でらっくす Splash" to "舞萌DX 2021",
    "maimai でらっくす Splash PLUS" to "舞萌DX 2021",
    "maimai でらっくす UNiVERSE" to "舞萌DX 2022",
    "maimai でらっくす UNiVERSE PLUS" to "舞萌DX 2022",
    "maimai でらっくす FESTiVAL" to "舞萌DX 2023",
    "maimai でらっくす FESTiVAL PLUS" to "舞萌DX 2023",
    "maimai でらっくす BUDDiES" to "舞萌DX 2024",
    "maimai でらっくす BUDDiES PLUS" to "舞萌DX 2024",
    "maimai でらっくす PRiSM" to "舞萌DX 2025",
    "maimai でらっくす PRiSM PLUS" to "舞萌DX 2026",
    "maimai でらっくす CiRCLE" to "舞萌DX 2027",
    // 落雪接口的旧版标题（部分没有 maimai 前缀）。
    "GreeN" to "GreeN",
    "GreeN PLUS" to "GreeN PLUS",
    "ORANGE" to "ORANGE",
    "ORANGE PLUS" to "ORANGE PLUS",
    "PiNK" to "PiNK",
    "PiNK PLUS" to "PiNK PLUS",
    "MURASAKi" to "MURASAKi",
    "MURASAKi PLUS" to "MURASAKi PLUS",
    "MiLK" to "MiLK",
    "MiLK PLUS" to "MiLK PLUS",
    "FiNALE" to "FiNALE",
    "舞萌DX" to "舞萌DX",
    "舞萌DX 2021" to "舞萌DX 2021",
    "舞萌DX 2022" to "舞萌DX 2022",
    "舞萌DX 2023" to "舞萌DX 2023",
    "舞萌DX 2024" to "舞萌DX 2024",
    "舞萌DX 2025" to "舞萌DX 2025",
    "舞萌DX 2026" to "舞萌DX 2026",
    "舞萌DX 2027" to "舞萌DX 2027",
)

/** 落雪曲库接口返回的是日服分类名，统一换算成 App 内使用的国服叫法。 */
private val GENRE_ALIASES = mapOf(
    "maimai" to "舞萌",
    "POPSアニメ" to "流行&动漫",
    "niconicoボーカロイド" to "niconico & VOCALOID",
    "niconico＆VOCALOID™" to "niconico & VOCALOID",
    "東方Project" to "东方Project",
    "ゲームバラエティ" to "其他游戏",
    "オンゲキCHUNITHM" to "音击&中二节奏",
    "音击/中二节奏" to "音击&中二节奏",
)

fun normalizeGenre(raw: String): String {
    val value = raw.trim()
    return GENRE_ALIASES[value] ?: value
}

fun normalizeVersion(raw: String): String {
    val value = raw.trim()
    if (value.isEmpty()) return value
    value.toIntOrNull()?.let { number ->
        val index = VERSION_BASE_NAMES.indexOfLast { it.first <= number }
        if (index < 0) return value
        val (base, name) = VERSION_BASE_NAMES[index]
        // 只把落在已知版本区间内的细分版本号归组；未来新版本的基础号会原样保留，
        // 等曲库刷新拿到正式版本名后再显示，避免错误并入上一个版本。
        val upperExclusive = VERSION_BASE_NAMES.getOrNull(index + 1)?.first ?: (base + 100)
        return if (number in base until upperExclusive) name else value
    }
    return LEGACY_VERSION_TITLES[value] ?: value
}

/** 国服 DX 时代版本（舞萌DX 及之后的年度版本）。 */
fun isDxEraVersion(version: String): Boolean =
    version == "舞萌DX" || version.startsWith("舞萌DX ") || version.contains("でらっくす")

/** 筛选面板使用的紧凑版本名。 */
fun shortVersionLabel(version: String): String = when (version) {
    "maimai" -> "maimai"
    "maimai PLUS" -> "maimai+"
    "maimai でらっくす", "maimai でらっくす PLUS" -> "舞萌DX"
    else -> version
        .removePrefix("maimai でらっくす ")
        .removePrefix("maimai ")
        .replace(" PLUS", "+")
}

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

/** 判断谱师名是否匹配小写关键词（跳过空值与占位符 "-"）。 */
fun matchesCharter(charter: String, queryLower: String): Boolean =
    queryLower.isNotEmpty() &&
        charter.isNotBlank() &&
        charter != "-" &&
        charter.lowercase().contains(queryLower)

/** 判断曲目元数据（歌名、歌手、ID、分类、版本、别名）是否匹配小写关键词。 */
fun Song.matchesMetaQuery(queryLower: String): Boolean =
    queryLower.isEmpty() ||
        searchText.contains(queryLower) ||
        title.lowercase().contains(queryLower) ||
        id.toString() == queryLower

fun searchSongs(songs: List<Song>, query: String): List<Song> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return songs
    return songs.filter { song ->
        song.matchesMetaQuery(q) ||
            song.charts.values.any { list -> list.any { matchesCharter(it.charter, q) } }
    }
}

fun List<Song>.sortedByKey(key: String): List<Song> = when (key) {
    "title" -> sortedWith(compareBy({ it.title.lowercase() }, { it.id }))
    "id" -> sortedBy { it.id }
    else -> sortedWith(compareByDescending<Song> { it.maxDs() }.thenBy { it.id })
}

fun clampDs(value: Double): Double = max(0.0, value)
