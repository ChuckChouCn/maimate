package com.maimai.favpoc.data

import org.json.JSONArray
import org.json.JSONObject

enum class ChartType { SD, DX }

data class ChartMeta(
    val level: String,
    val ds: Double,
    val charter: String,
    val notes: List<Int>,
    val fitDs: Double? = null,
    /** 该谱面（标准/DX）首次收录的版本；空串表示沿用整曲版本。 */
    val version: String = "",
    /** 该谱面是否属于当前版本新曲；null 表示沿用整曲标记。 */
    val isNew: Boolean? = null,
)

data class Song(
    val id: Int,
    val title: String,
    val artist: String,
    val genre: String,
    val bpm: Int,
    val version: String,
    val isNew: Boolean,
    val charts: Map<ChartType, List<ChartMeta>>,
    val aliases: List<String>,
    val searchText: String,
) {
    fun chartsOf(type: ChartType): List<ChartMeta> = charts[type].orEmpty()

    fun chart(type: ChartType, index: Int): ChartMeta? = charts[type]?.getOrNull(index)

    /** 标准/DX 谱面可能在不同版本收录，按谱面类型取版本。 */
    fun chartVersion(type: ChartType): String =
        chartsOf(type).firstOrNull()?.version?.takeIf { it.isNotBlank() } ?: version

    /** 标准/DX 谱面分别判断是否新曲（任一谱面计入 B15 即视为新曲）。 */
    fun isNewFor(type: ChartType): Boolean {
        val charts = chartsOf(type)
        if (charts.isEmpty()) return false
        return charts.any { it.isNew ?: isNew }
    }

    fun chartVersions(): List<String> = ChartType.entries
        .filter { chartsOf(it).isNotEmpty() }
        .map { chartVersion(it) }
        .filter { it.isNotBlank() }
        .distinct()

    fun maxDs(): Double = charts.values.flatten().maxOfOrNull { it.ds } ?: 0.0
}

data class ChartOption(
    val type: ChartType,
    val levelIndex: Int,
    val level: String,
    val ds: Double,
    val charter: String,
    val fitDs: Double? = null,
    val version: String = "",
    val isNew: Boolean = false,
)

data class SlotRow(
    val id: String,
    val songId: Int,
    val chartType: ChartType,
    val levelIndex: Int,
    val targetAchievement: Double,
    val sortOrder: Int,
    val source: String,
    val createdAt: String,
)

data class PlaylistRow(
    val id: String,
    val name: String,
    val color: String,
    val sortOrder: Int,
    val createdAt: String,
    val updatedAt: String,
)

data class PlaylistItemRow(
    val id: String,
    val playlistId: String,
    val songId: Int,
    val chartType: ChartType,
    val levelIndex: Int,
    val targetAchievement: Double,
    val sortOrder: Int,
    val createdAt: String,
)

data class ScoreRow(
    val key: String,
    val songId: Int,
    val chartType: ChartType,
    val levelIndex: Int,
    val achievements: Double,
    val dxRating: Int,
    val dxScore: Int,
    val rate: String,
    val fc: String?,
    val fs: String?,
    val isB15: Boolean = false,
    val isB35: Boolean = false,
    val playCount: Int = 0,
)

data class ProberRow(
    val id: String = "current",
    val provider: String = "lxns",
    val playerName: String,
    val nickname: String,
    val rating: Int,
    val b35Floor: Int,
    val b15Floor: Int,
    val b35Sum: Int,
    val b15Sum: Int,
    val updatedAt: String,
    val iconId: Int? = null,
    val plateId: Int? = null,
    val frameId: Int? = null,
    val courseRank: Int? = null,
    val classRank: Int? = null,
    val trophyName: String? = null,
    val trophyColor: String? = null,
    val star: Int? = null,
)

data class RemoteItem(
    val orderId: Int?,
    val title: String,
    val artist: String,
    val chartType: ChartType,
)

/** 公众号收藏导入到本地歌单后的结果；added 为真正写入歌单的曲目数。 */
data class RemoteImportResult(
    val added: Int,
    val missing: Int,
    val playlistName: String?,
)

/** 一条待导入的公众号收藏，levelIndex 由用户在导入列表里确认或修改。 */
data class RemoteFavoriteChoice(
    val item: RemoteItem,
    val levelIndex: Int,
)

data class SyncTarget(
    val songId: Int,
    val title: String,
    val artist: String,
    val genreHint: String,
    val chartType: ChartType,
)

data class SyncSession(
    val id: String,
    val mode: String,
    val status: String,
    val message: String,
    val startedAt: Long,
    val updatedAt: Long,
    val remoteBefore: List<RemoteItem> = emptyList(),
    val remoteAfter: List<RemoteItem> = emptyList(),
    val targets: List<SyncTarget> = emptyList(),
    val unmatched: List<SyncTarget> = emptyList(),
    val error: String? = null,
    val verifiedCount: Int = 0,
) {
    fun isTerminal(): Boolean = status in TERMINAL

    companion object {
        val TERMINAL = setOf("success", "unmatched", "failed", "cancelled")
    }
}

data class SnapshotRow(
    val id: String,
    val direction: String,
    val status: String,
    val summary: String,
    val createdAt: String,
    val remoteBefore: List<RemoteItem>,
    val remoteAfter: List<RemoteItem>,
    val targets: List<SyncTarget>,
    val sessionId: String?,
)

data class PushMetrics(
    val ds: Double,
    val level: String,
    val currentAchievement: Double?,
    val currentRating: Int,
    val targetRating: Int,
    val b50Floor: Int,
    val gainVsCurrent: Int,
    val gainVsFloor: Int,
    val achievementGap: Double?,
    val achieved: Boolean,
    val fc: String?,
    val fs: String?,
)

// ---------------------------------------------------------------------------
// JSON mapping
// ---------------------------------------------------------------------------

fun JSONArray.toStringList(): List<String> = buildList {
    for (i in 0 until length()) add(optString(i))
}

fun JSONArray.toIntList(): List<Int> = buildList {
    for (i in 0 until length()) add(optInt(i))
}

fun ChartMeta.toJson(): JSONObject = JSONObject()
    .put("level", level)
    .put("ds", ds)
    .put("charter", charter)
    .put("notes", JSONArray(notes))
    .apply {
        if (fitDs != null && fitDs > 0) put("fitDs", fitDs)
        if (version.isNotBlank()) put("version", version)
        if (isNew != null) put("isNew", isNew)
    }

fun chartMetaFromJson(json: JSONObject): ChartMeta {
    val rawFit = if (json.has("fitDs") && !json.isNull("fitDs")) json.optDouble("fitDs", 0.0) else 0.0
    return ChartMeta(
        level = json.optString("level"),
        ds = json.optDouble("ds", 0.0),
        charter = json.optString("charter"),
        notes = json.optJSONArray("notes")?.toIntList() ?: emptyList(),
        fitDs = rawFit.takeIf { !it.isNaN() && it > 0.0 },
        version = json.optString("version"),
        isNew = if (json.has("isNew") && !json.isNull("isNew")) json.optBoolean("isNew") else null,
    )
}

fun Song.toJson(): JSONObject = JSONObject()
    .put("id", id)
    .put("title", title)
    .put("artist", artist)
    .put("genre", genre)
    .put("bpm", bpm)
    .put("version", version)
    .put("isNew", isNew)
    .put(
        "charts",
        JSONObject()
            .put("sd", JSONArray(chartsOf(ChartType.SD).map { it.toJson() }))
            .put("dx", JSONArray(chartsOf(ChartType.DX).map { it.toJson() })),
    )
    .put("aliases", JSONArray(aliases))
    .put("searchText", searchText)

fun songFromJson(json: JSONObject): Song {
    val version = normalizeVersion(json.optString("version"))
    val charts = json.optJSONObject("charts")
    fun parseCharts(key: String): List<ChartMeta> {
        val array = charts?.optJSONArray(key) ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            array.optJSONObject(i)?.let(::chartMetaFromJson)
        }
    }
    return Song(
        id = json.optInt("id"),
        title = json.optString("title"),
        artist = json.optString("artist"),
        genre = json.optString("genre"),
        bpm = json.optInt("bpm"),
        version = version,
        isNew = json.optBoolean("isNew"),
        charts = mapOf(
            ChartType.SD to parseCharts("sd"),
            ChartType.DX to parseCharts("dx"),
        ),
        aliases = json.optJSONArray("aliases")?.toStringList() ?: emptyList(),
        searchText = json.optString("searchText").ifBlank { buildSearchText(json.optString("title"), json.optString("artist"), json.optInt("id"), json.optString("genre"), version, json.optJSONArray("aliases")?.toStringList() ?: emptyList()) },
    )
}

fun buildSearchText(
    title: String,
    artist: String,
    id: Int,
    genre: String,
    version: String,
    aliases: List<String>,
): String = (listOf(title, artist, id.toString(), genre, version) + aliases)
    .joinToString(" ")
    .lowercase()

fun SlotRow.toJson(): JSONObject = JSONObject()
    .put("id", id)
    .put("songId", songId)
    .put("chartType", chartType.name)
    .put("levelIndex", levelIndex)
    .put("targetAchievement", targetAchievement)
    .put("sortOrder", sortOrder)
    .put("source", source)
    .put("createdAt", createdAt)

fun slotFromJson(json: JSONObject): SlotRow = SlotRow(
    id = json.optString("id"),
    songId = json.optInt("songId"),
    chartType = if (json.optString("chartType") == "DX") ChartType.DX else ChartType.SD,
    levelIndex = json.optInt("levelIndex", 3),
    targetAchievement = json.optDouble("targetAchievement", 100.5),
    sortOrder = json.optInt("sortOrder"),
    source = json.optString("source", "manual"),
    createdAt = json.optString("createdAt"),
)

fun PlaylistRow.toJson(): JSONObject = JSONObject()
    .put("id", id)
    .put("name", name)
    .put("color", color)
    .put("sortOrder", sortOrder)
    .put("createdAt", createdAt)
    .put("updatedAt", updatedAt)

fun playlistFromJson(json: JSONObject): PlaylistRow = PlaylistRow(
    id = json.optString("id"),
    name = json.optString("name"),
    color = json.optString("color", "#FF4D93"),
    sortOrder = json.optInt("sortOrder"),
    createdAt = json.optString("createdAt"),
    updatedAt = json.optString("updatedAt"),
)

fun PlaylistItemRow.toJson(): JSONObject = JSONObject()
    .put("id", id)
    .put("playlistId", playlistId)
    .put("songId", songId)
    .put("chartType", chartType.name)
    .put("levelIndex", levelIndex)
    .put("targetAchievement", targetAchievement)
    .put("sortOrder", sortOrder)
    .put("createdAt", createdAt)

fun playlistItemFromJson(json: JSONObject): PlaylistItemRow = PlaylistItemRow(
    id = json.optString("id"),
    playlistId = json.optString("playlistId"),
    songId = json.optInt("songId"),
    chartType = if (json.optString("chartType") == "DX") ChartType.DX else ChartType.SD,
    levelIndex = json.optInt("levelIndex", 3),
    targetAchievement = json.optDouble("targetAchievement", 100.5),
    sortOrder = json.optInt("sortOrder"),
    createdAt = json.optString("createdAt"),
)

fun ScoreRow.toJson(): JSONObject = JSONObject()
    .put("key", key)
    .put("songId", songId)
    .put("chartType", chartType.name)
    .put("levelIndex", levelIndex)
    .put("achievements", achievements)
    .put("dxRating", dxRating)
    .put("dxScore", dxScore)
    .put("rate", rate)
    .put("fc", fc ?: JSONObject.NULL)
    .put("fs", fs ?: JSONObject.NULL)
    .put("isB15", isB15)
    .put("isB35", isB35)
    .put("playCount", playCount)

fun scoreFromJson(json: JSONObject): ScoreRow = ScoreRow(
    key = json.optString("key"),
    songId = json.optInt("songId"),
    chartType = if (json.optString("chartType") == "DX") ChartType.DX else ChartType.SD,
    levelIndex = json.optInt("levelIndex"),
    achievements = json.optDouble("achievements"),
    dxRating = json.optInt("dxRating"),
    dxScore = json.optInt("dxScore"),
    rate = json.optString("rate"),
    fc = json.optString("fc").takeIf { it.isNotBlank() && it != "null" },
    fs = json.optString("fs").takeIf { it.isNotBlank() && it != "null" },
    isB15 = json.optBoolean("isB15"),
    isB35 = json.optBoolean("isB35"),
    playCount = json.optInt("playCount", 0),
)

fun ProberRow.toJson(): JSONObject = JSONObject()
    .put("id", id)
    .put("provider", provider)
    .put("playerName", playerName)
    .put("nickname", nickname)
    .put("rating", rating)
    .put("b35Floor", b35Floor)
    .put("b15Floor", b15Floor)
    .put("b35Sum", b35Sum)
    .put("b15Sum", b15Sum)
    .put("updatedAt", updatedAt)
    .put("iconId", iconId ?: JSONObject.NULL)
    .put("plateId", plateId ?: JSONObject.NULL)
    .put("frameId", frameId ?: JSONObject.NULL)
    .put("courseRank", courseRank ?: JSONObject.NULL)
    .put("classRank", classRank ?: JSONObject.NULL)
    .put("trophyName", trophyName ?: JSONObject.NULL)
    .put("trophyColor", trophyColor ?: JSONObject.NULL)
    .put("star", star ?: JSONObject.NULL)

fun proberFromJson(json: JSONObject): ProberRow = ProberRow(
    id = json.optString("id", "current"),
    provider = json.optString("provider", "lxns"),
    playerName = json.optString("playerName"),
    nickname = json.optString("nickname"),
    rating = json.optInt("rating"),
    b35Floor = json.optInt("b35Floor"),
    b15Floor = json.optInt("b15Floor"),
    b35Sum = json.optInt("b35Sum"),
    b15Sum = json.optInt("b15Sum"),
    updatedAt = json.optString("updatedAt"),
    iconId = json.optIntOrNull("iconId"),
    plateId = json.optIntOrNull("plateId"),
    frameId = json.optIntOrNull("frameId"),
    courseRank = json.optIntOrNull("courseRank"),
    classRank = json.optIntOrNull("classRank"),
    trophyName = json.optStringOrNull("trophyName"),
    trophyColor = json.optStringOrNull("trophyColor"),
    star = json.optIntOrNull("star"),
)

fun RemoteItem.toJson(): JSONObject = JSONObject()
    .put("orderId", orderId ?: JSONObject.NULL)
    .put("title", title)
    .put("artist", artist)
    .put("chartType", chartType.name)

fun remoteItemFromJson(json: JSONObject): RemoteItem = RemoteItem(
    orderId = json.optIntOrNull("orderId"),
    title = json.optString("title"),
    artist = json.optString("artist"),
    chartType = if (json.optString("chartType") == "DX") ChartType.DX else ChartType.SD,
)

fun SyncTarget.toJson(): JSONObject = JSONObject()
    .put("songId", songId)
    .put("title", title)
    .put("artist", artist)
    .put("genreHint", genreHint)
    .put("chartType", chartType.name)

fun syncTargetFromJson(json: JSONObject): SyncTarget = SyncTarget(
    songId = json.optInt("songId"),
    title = json.optString("title"),
    artist = json.optString("artist"),
    genreHint = json.optString("genreHint"),
    chartType = if (json.optString("chartType") == "DX") ChartType.DX else ChartType.SD,
)

fun remoteListFromJson(array: JSONArray?): List<RemoteItem> {
    if (array == null) return emptyList()
    return (0 until array.length()).mapNotNull { i ->
        array.optJSONObject(i)?.let(::remoteItemFromJson)
    }
}

fun targetListFromJson(array: JSONArray?): List<SyncTarget> {
    if (array == null) return emptyList()
    return (0 until array.length()).mapNotNull { i ->
        array.optJSONObject(i)?.let(::syncTargetFromJson)
    }
}

fun syncSessionFromJson(json: JSONObject): SyncSession = SyncSession(
    id = json.optString("id"),
    mode = json.optString("mode"),
    status = json.optString("status"),
    message = json.optString("message"),
    startedAt = json.optLong("startedAt"),
    updatedAt = json.optLong("updatedAt"),
    remoteBefore = remoteListFromJson(json.optJSONArray("remoteBefore")),
    remoteAfter = remoteListFromJson(json.optJSONArray("remoteAfter")),
    targets = targetListFromJson(json.optJSONArray("targets")),
    unmatched = targetListFromJson(json.optJSONArray("unmatched")),
    error = json.optStringOrNull("error"),
    verifiedCount = json.optInt("verifiedCount"),
)

fun SnapshotRow.toJson(): JSONObject = JSONObject()
    .put("id", id)
    .put("direction", direction)
    .put("status", status)
    .put("summary", summary)
    .put("createdAt", createdAt)
    .put("remoteBefore", JSONArray(remoteBefore.map { it.toJson() }))
    .put("remoteAfter", JSONArray(remoteAfter.map { it.toJson() }))
    .put("targets", JSONArray(targets.map { it.toJson() }))
    .put("sessionId", sessionId ?: JSONObject.NULL)

fun snapshotFromJson(json: JSONObject): SnapshotRow = SnapshotRow(
    id = json.optString("id"),
    direction = json.optString("direction", "push"),
    status = json.optString("status", "committed"),
    summary = json.optString("summary"),
    createdAt = json.optString("createdAt"),
    remoteBefore = remoteListFromJson(json.optJSONArray("remoteBefore")),
    remoteAfter = remoteListFromJson(json.optJSONArray("remoteAfter")),
    targets = targetListFromJson(json.optJSONArray("targets")),
    sessionId = json.optStringOrNull("sessionId"),
)

fun JSONObject.optIntOrNull(key: String): Int? {
    if (!has(key) || isNull(key)) return null
    return optInt(key)
}

fun JSONObject.optStringOrNull(key: String): String? {
    if (!has(key) || isNull(key)) return null
    return optString(key)
}

data class FriendRow(
    val friendCode: Long,
    val alias: String = "",
    val name: String,
    val rating: Int,
    val iconId: Int? = null,
    val plateId: Int? = null,
    val frameId: Int? = null,
    val courseRank: Int? = null,
    val classRank: Int? = null,
    val trophyName: String? = null,
    val trophyColor: String? = null,
    val star: Int? = null,
    val uploadTime: String? = null,
    val updatedAt: String = "",
) {
    fun displayName(): String = alias.ifBlank { name }.ifBlank { friendCode.toString() }

    fun toProberRow(b35Floor: Int = 0, b15Floor: Int = 0, b35Sum: Int = 0, b15Sum: Int = 0): ProberRow =
        ProberRow(
            id = "friend_$friendCode",
            provider = "lxns",
            playerName = name,
            nickname = alias.ifBlank { name },
            rating = rating,
            b35Floor = b35Floor,
            b15Floor = b15Floor,
            b35Sum = b35Sum,
            b15Sum = b15Sum,
            updatedAt = uploadTime ?: updatedAt,
            iconId = iconId,
            plateId = plateId,
            frameId = frameId,
            courseRank = courseRank,
            classRank = classRank,
            trophyName = trophyName,
            trophyColor = trophyColor,
            star = star,
        )
}

data class FriendBestsResult(
    val standardTotal: Int,
    val dxTotal: Int,
    val scores: List<ScoreRow>,
)

data class FriendHistoryItem(
    val songId: Int,
    val songName: String,
    val chartType: ChartType,
    val levelIndex: Int,
    val achievements: Double,
    val dxScore: Int,
    val rate: String,
    val fc: String?,
    val fs: String?,
    val uploadTime: String?,
    val playTime: String?,
)

fun FriendRow.toJson(): JSONObject = JSONObject()
    .put("friendCode", friendCode)
    .put("alias", alias)
    .put("name", name)
    .put("rating", rating)
    .put("iconId", iconId ?: JSONObject.NULL)
    .put("plateId", plateId ?: JSONObject.NULL)
    .put("frameId", frameId ?: JSONObject.NULL)
    .put("courseRank", courseRank ?: JSONObject.NULL)
    .put("classRank", classRank ?: JSONObject.NULL)
    .put("trophyName", trophyName ?: JSONObject.NULL)
    .put("trophyColor", trophyColor ?: JSONObject.NULL)
    .put("star", star ?: JSONObject.NULL)
    .put("uploadTime", uploadTime ?: JSONObject.NULL)
    .put("updatedAt", updatedAt)

fun friendFromJson(json: JSONObject): FriendRow = FriendRow(
    friendCode = json.optLong("friendCode"),
    alias = json.optString("alias"),
    name = json.optString("name"),
    rating = json.optInt("rating"),
    iconId = json.optIntOrNull("iconId"),
    plateId = json.optIntOrNull("plateId"),
    frameId = json.optIntOrNull("frameId"),
    courseRank = json.optIntOrNull("courseRank"),
    classRank = json.optIntOrNull("classRank"),
    trophyName = json.optStringOrNull("trophyName"),
    trophyColor = json.optStringOrNull("trophyColor"),
    star = json.optIntOrNull("star"),
    uploadTime = json.optStringOrNull("uploadTime"),
    updatedAt = json.optString("updatedAt"),
)
