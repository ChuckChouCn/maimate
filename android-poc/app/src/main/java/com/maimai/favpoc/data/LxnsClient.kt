package com.maimai.favpoc.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class LxnsScoresResult(
    val scores: List<ScoreRow>,
)

data class LxnsScoreUpload(
    val changed: Int,
    val skipped: Int,
)

/**
 * 落雪查分器（Lxns）单账号数据源。
 * 个人 API 密钥只用于读取/回传成绩；玩家名片、头像等资料以官方二维码同步为准。
 * 曲库与别名走公共接口。
 */
object LxnsClient {
    private const val UA = "maidazi/0.3 (personal local maimai helper)"
    private const val BASE = "https://maimai.lxns.net/api/v0"

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private fun get(path: String, token: String? = null): JSONObject {
        val builder = Request.Builder().url(BASE + path).header("User-Agent", UA)
        if (token != null) builder.header("X-User-Token", token)
        client.newCall(builder.get().build()).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = try {
                    JSONObject(body).optString("message")
                } catch (_: Exception) {
                    ""
                }
                throw IllegalStateException(message.ifBlank { "HTTP ${response.code}" })
            }
            return JSONObject(body)
        }
    }

    private fun <T> unwrap(json: JSONObject, fallback: String, convert: (JSONObject) -> T): T {
        val success = json.optBoolean("success")
        if (!success || !json.has("data")) {
            throw IllegalStateException(json.optString("message").ifBlank { fallback })
        }
        when (val data = json.opt("data")) {
            is JSONObject -> return convert(data)
            is JSONArray -> {
                val array = JSONArray()
                for (i in 0 until data.length()) array.put(data.get(i))
                return convert(JSONObject().put("array", array))
            }
            else -> throw IllegalStateException(fallback)
        }
    }

    private fun dataArray(json: JSONObject, fallback: String): JSONArray {
        val success = json.optBoolean("success")
        val data = json.optJSONArray("data")
        if (!success || data == null) {
            throw IllegalStateException(json.optString("message").ifBlank { fallback })
        }
        return data
    }

    /**
     * 只读取完整成绩。玩家名片、头像等资料不从落雪同步，
     * 避免覆盖官方二维码导入的名片数据。
     */
    fun fetchScores(token: String, songs: List<Song>): LxnsScoresResult {
        val cleaned = token.trim()
        if (cleaned.isEmpty()) throw IllegalArgumentException("请填写落雪个人 API 密钥")

        val scoreArray = dataArray(get("/user/maimai/player/scores", cleaned), "落雪成绩获取失败")

        val songById = songs.associateBy { it.id }
        val byKey = LinkedHashMap<String, ScoreRow>()

        for (i in 0 until scoreArray.length()) {
            val raw = scoreArray.optJSONObject(i) ?: continue
            val rawType = raw.optString("type")
            if (rawType == "utage" || raw.optInt("id") >= 100000) continue
            val baseId = raw.optInt("id") % 10000
            val chartType = if (rawType == "dx") ChartType.DX else ChartType.SD
            val levelIndex = raw.optInt("level_index")
            val key = scoreKey(baseId, chartType, levelIndex)
            // 已下架或本地曲库暂未收录的谱面不再计入本地成绩。
            val song = songById[baseId] ?: continue
            val chart = song.chart(chartType, levelIndex) ?: continue
            val achievements = raw.optDouble("achievements", 0.0)
            // dxRating 一律保存未含 AP/AP+ 加成的基础值，避免接口口径变化时重复加成。
            val dxRating = calcChartRating(chart.ds, achievements)
                .takeIf { it > 0 } ?: raw.optInt("dx_rating").coerceAtLeast(0)

            byKey[key] = ScoreRow(
                key = key,
                songId = baseId,
                chartType = chartType,
                levelIndex = levelIndex,
                achievements = achievements,
                dxRating = dxRating,
                dxScore = raw.optInt("dx_score"),
                rate = raw.optString("rate").ifBlank { getCoefficient(achievements).rank },
                fc = raw.optStringOrNull("fc"),
                fs = raw.optStringOrNull("fs"),
                playCount = raw.optInt("play_count", 0),
            )
        }

        val rows = byKey.values.toList()
        val b35 = rows.filter { !isChartNew(songById[it.songId], it.chartType, it.levelIndex) }
            .sortedByDescending { it.dxRating }
            .take(35)
            .map { it.copy(isB35 = true) }
        val b15 = rows.filter { isChartNew(songById[it.songId], it.chartType, it.levelIndex) }
            .sortedByDescending { it.dxRating }
            .take(15)
            .map { it.copy(isB15 = true) }

        val promoted = LinkedHashMap<String, ScoreRow>()
        rows.forEach { promoted[it.key] = it }
        b35.forEach { promoted[it.key] = it }
        b15.forEach { promoted[it.key] = it }

        return LxnsScoresResult(scores = promoted.values.toList())
    }

    /**
     * 把官方全量成绩回传到落雪个人账号。
     * 曲库中已下架（或本地没有对应谱面）的成绩会被跳过，避免落雪以
     * `invalid score ... song not found` 拒绝整批上传；返回落雪实际变化条数与跳过条数。
     */
    fun uploadScores(token: String, scores: List<ScoreRow>, songs: List<Song>): LxnsScoreUpload {
        val cleaned = token.trim()
        if (cleaned.isEmpty()) throw IllegalArgumentException("请填写落雪个人 API 密钥")

        val songById = songs.associateBy { it.id }
        val playable = scores.filter { it.achievements > 0.0 && it.songId < 100000 }
        val uploadable = playable.filter { score ->
            val song = songById[score.songId]
            song != null && song.chart(score.chartType, score.levelIndex) != null
        }
        var skipped = playable.size - uploadable.size
        if (uploadable.isEmpty()) return LxnsScoreUpload(changed = 0, skipped = skipped)

        var changed = 0
        uploadable.chunked(200).forEach { chunk ->
            val pending = chunk.toMutableList()
            while (pending.isNotEmpty()) {
                try {
                    changed += postScoreChunk(cleaned, pending)
                } catch (e: IllegalStateException) {
                    // 本地曲库还没刷新到落雪最新版本时，服务端仍可能指出某条旧谱面不存在；
                    // 移除该条后重试，而不是让整批回传失败。
                    val badKey = parseInvalidScoreKey(e.message.orEmpty())
                    val before = pending.size
                    if (badKey == null || !pending.removeAll { it.lxnsErrorKey() == badKey }) throw e
                    skipped += before - pending.size
                    continue
                }
                break
            }
        }
        return LxnsScoreUpload(changed = changed, skipped = skipped)
    }

    private fun postScoreChunk(token: String, scores: List<ScoreRow>): Int {
        val array = JSONArray()
        scores.forEach { array.put(it.toLxnsJson()) }
        val payload = JSONObject().put("scores", array).toString()
        val request = Request.Builder()
            .url("$BASE/user/maimai/player/scores")
            .header("User-Agent", UA)
            .header("X-User-Token", token)
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()
        return client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            val json = try {
                JSONObject(text)
            } catch (_: Exception) {
                JSONObject()
            }
            if (!response.isSuccessful || !json.optBoolean("success")) {
                throw IllegalStateException(
                    json.optString("message").ifBlank { "落雪成绩上传失败：HTTP ${response.code}" },
                )
            }
            json.optJSONArray("data")?.length() ?: 0
        }
    }

    private val INVALID_SCORE_REGEX =
        Regex("""invalid score \(id:\s*(\d+),\s*type:\s*([A-Za-z0-9_]+),\s*level_index:\s*(\d+)\)""")

    private fun parseInvalidScoreKey(message: String): String? {
        val match = INVALID_SCORE_REGEX.find(message) ?: return null
        val songId = (match.groupValues[1].toIntOrNull() ?: return null) % 10000
        val type = if (match.groupValues[2].lowercase() == "dx") "dx" else "standard"
        return "$songId:$type:${match.groupValues[3]}"
    }

    private fun ScoreRow.lxnsErrorKey(): String =
        "$songId:${if (chartType == ChartType.DX) "dx" else "standard"}:$levelIndex"

    private fun ScoreRow.toLxnsJson(): JSONObject = JSONObject()
        .put("id", songId)
        .put("type", if (chartType == ChartType.DX) "dx" else "standard")
        .put("level_index", levelIndex)
        .put("achievements", achievements)
        .put("fc", fc ?: JSONObject.NULL)
        .put("fs", fs ?: JSONObject.NULL)
        .put("dx_score", dxScore)

    /**
     * 把官方名片里的收藏品同步到落雪。
     *
     * 落雪个人 API 只开放收藏品（icon / name_plate / frame）写入；昵称、RATING、
     * 段位、阶级、称号、星级由落雪自己的同步维护，无法通过个人密钥直接改写。
     * 返回是否真的提交了更新。
     */
    fun uploadProfileCollections(
        token: String,
        iconId: Int?,
        plateId: Int?,
        frameId: Int?,
    ): Boolean {
        val cleaned = token.trim()
        if (cleaned.isEmpty()) throw IllegalArgumentException("请填写落雪个人 API 密钥")

        val payload = JSONObject()
        if (iconId != null && iconId > 0) {
            payload.put("icon", JSONObject().put("id", iconId))
        }
        if (plateId != null && plateId > 0) {
            payload.put("name_plate", JSONObject().put("id", plateId))
        }
        if (frameId != null && frameId > 0) {
            payload.put("frame", JSONObject().put("id", frameId))
        }
        if (payload.length() == 0) return false

        val request = Request.Builder()
            .url("$BASE/user/maimai/player")
            .header("User-Agent", UA)
            .header("X-User-Token", cleaned)
            .put(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            val json = try {
                JSONObject(text)
            } catch (_: Exception) {
                JSONObject()
            }
            if (!response.isSuccessful || (json.has("success") && !json.optBoolean("success"))) {
                throw IllegalStateException(
                    json.optString("message").ifBlank { "落雪名片上传失败：HTTP ${response.code}" },
                )
            }
        }
        return true
    }

    private fun difficultyToChart(
        item: JSONObject,
        fitDs: Double?,
        version: String = "",
        isNew: Boolean? = null,
    ): ChartMeta {
        val notes = item.optJSONObject("notes")
        return ChartMeta(
            level = item.optString("level"),
            ds = item.optDouble("level_value"),
            charter = item.optString("note_designer").trim().ifBlank { "-" },
            notes = notes?.let {
                listOf(
                    it.optInt("tap"),
                    it.optInt("hold"),
                    it.optInt("slide"),
                    it.optInt("touch"),
                    it.optInt("break"),
                )
            } ?: emptyList(),
            fitDs = fitDs,
            version = version,
            isNew = isNew,
        )
    }

    private fun fetchDivingFishStats(): JSONObject? = try {
        val request = Request.Builder()
            .url("https://www.diving-fish.com/api/maimaidxprober/chart_stats")
            .header("User-Agent", UA)
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string().orEmpty()
            JSONObject(body).optJSONObject("charts")
        }
    } catch (_: Exception) {
        null
    }

    /** 从落雪公共接口刷新曲库 / 别名，并尝试补充 DivingFish 拟合定数。 */
    fun refreshCatalog(existing: List<Song>): List<Song> {
        val songListJson = get("/maimai/song/list?notes=true")
        val aliasJson = try {
            get("/maimai/alias/list")
        } catch (_: Exception) {
            null
        }
        val fitStats = fetchDivingFishStats()

        val aliasMap = HashMap<Int, List<String>>()
        val aliasArray = aliasJson?.optJSONArray("aliases")
        if (aliasArray != null) {
            for (i in 0 until aliasArray.length()) {
                val row = aliasArray.optJSONObject(i) ?: continue
                val songId = row.optInt("song_id") % 10000
                val list = row.optJSONArray("aliases")?.toStringList() ?: emptyList()
                aliasMap[songId] = list
            }
        }

        val existingById = existing.associateBy { it.id }
        val versionEntries = ArrayList<Pair<Int, String>>()
        var latestVersion = 0
        val versions = songListJson.optJSONArray("versions")
        if (versions != null) {
            for (i in 0 until versions.length()) {
                val version = versions.optJSONObject(i) ?: continue
                val number = version.optInt("version")
                versionEntries.add(number to version.optString("title"))
                if (number > latestVersion) latestVersion = number
            }
        }
        versionEntries.sortBy { it.first }
        // 舞萌DX 2027 起 B15 新曲池包含最新两个版本（如 2026 + 2027），
        // 因此新曲下限取倒数第二个版本号，而不是仅最新版本号。
        val newPoolFloorVersion = versionEntries.getOrNull(versionEntries.size - 2)?.first
            ?.takeIf { it > 0 } ?: latestVersion

        // 曲目的 version 是细分版本号（如 25005），versions 列表只给出基础版本
        // （25000 等），按“不超过该版本号的最新基础版本”归组，避免出现数字版本。
        fun versionTitleFor(number: Int): String =
            versionEntries.lastOrNull { it.first <= number }?.second ?: number.toString()

        val output = ArrayList<Song>()
        val songsJson = songListJson.optJSONArray("songs") ?: JSONArray()
        for (i in 0 until songsJson.length()) {
            val row = songsJson.optJSONObject(i) ?: continue
            val numId = row.optInt("id")
            if (numId >= 100000) continue
            val baseId = numId % 10000
            val old = existingById[baseId]
            val difficulties = row.optJSONObject("difficulties")

            val sdFitArr = fitStats?.optJSONArray(baseId.toString())
            val dxKey = if (baseId >= 10000) baseId.toString() else (10000 + baseId).toString()
            val dxFitArr = fitStats?.optJSONArray(dxKey) ?: fitStats?.optJSONArray(baseId.toString())

            val versionNumber = row.optInt("version")
            val songVersion = normalizeVersion(versionTitleFor(versionNumber))

            fun parse(key: String, type: ChartType, fitArr: JSONArray?): List<ChartMeta> {
                val array = difficulties?.optJSONArray(key) ?: return emptyList()
                return (0 until array.length()).mapNotNull { index ->
                    val obj = array.optJSONObject(index) ?: return@mapNotNull null
                    val rawFit = fitArr?.optJSONObject(index)?.optDouble("fit_diff", 0.0) ?: 0.0
                    val fitDs = rawFit.takeIf { !it.isNaN() && it > 0.0 }
                        ?: old?.chart(type, index)?.fitDs
                    // 标准谱和 DX 谱可能在不同版本追加，使用谱面自己的版本与新旧标记。
                    val chartVersionNumber = obj.optInt("version").takeIf { it > 0 } ?: versionNumber
                    val chartVersion = normalizeVersion(versionTitleFor(chartVersionNumber))
                    val chartIsNew = if (newPoolFloorVersion > 0) {
                        chartVersionNumber >= newPoolFloorVersion
                    } else {
                        old?.chart(type, index)?.isNew
                    }
                    difficultyToChart(obj, fitDs, chartVersion, chartIsNew)
                }
            }

            val isNew = if (newPoolFloorVersion > 0) {
                versionNumber >= newPoolFloorVersion
            } else {
                old?.isNew == true
            }
            val aliases = aliasMap[baseId] ?: old?.aliases ?: emptyList()
            val title = row.optString("title")
            val artist = row.optString("artist")
            val genre = normalizeGenre(row.optString("genre"))
            val version = songVersion
            val bpm = row.optInt("bpm")
            val sdCharts = parse("standard", ChartType.SD, sdFitArr)
            val dxCharts = parse("dx", ChartType.DX, dxFitArr)

            output.add(
                Song(
                    id = baseId,
                    title = title,
                    artist = artist,
                    genre = genre,
                    bpm = bpm,
                    version = version,
                    isNew = isNew || (sdCharts + dxCharts).any { it.isNew == true },
                    charts = mapOf(
                        ChartType.SD to sdCharts,
                        ChartType.DX to dxCharts,
                    ),
                    aliases = aliases,
                    searchText = buildSearchText(title, artist, baseId, genre, version, aliases),
                ),
            )
        }
        return output.sortedBy { it.id }
    }
}

fun nowIso(): String = java.time.Instant.now().toString()
