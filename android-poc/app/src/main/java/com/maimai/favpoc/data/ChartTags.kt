package com.maimai.favpoc.data

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.Normalizer
import java.util.concurrent.TimeUnit

data class TagGroup(
    val id: Int,
    val name: String,
    val color: String,
)

data class ChartTag(
    val id: Int,
    val groupId: Int,
    val name: String,
    val description: String,
) {
    val cleanDescription: String
        get() = description
            .replace(Regex("~~.*?~~"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
}

data class ChartTagRefreshResult(
    val updated: Boolean,
    val chartCount: Int,
    val tagCount: Int,
    val updatedAt: String,
)

data class ChartTagCatalog(
    val updatedAt: String,
    val etag: String?,
    val groups: List<TagGroup>,
    val tags: List<ChartTag>,
    val charts: Map<String, List<Int>>,
) {
    val tagById: Map<Int, ChartTag> = tags.associateBy { it.id }
    val groupById: Map<Int, TagGroup> = groups.associateBy { it.id }

    fun tagsFor(chartKey: String): List<Int> = charts[chartKey].orEmpty()

    fun toJson(): JSONObject {
        val groupsArray = JSONArray()
        groups.forEach { g ->
            groupsArray.put(
                JSONObject()
                    .put("id", g.id)
                    .put("name", g.name)
                    .put("color", g.color),
            )
        }
        val tagsArray = JSONArray()
        tags.forEach { t ->
            tagsArray.put(
                JSONObject()
                    .put("id", t.id)
                    .put("groupId", t.groupId)
                    .put("name", t.name)
                    .put("description", t.description),
            )
        }
        val chartsObj = JSONObject()
        charts.forEach { (key, tagIds) ->
            chartsObj.put(key, JSONArray(tagIds))
        }
        return JSONObject()
            .put("format", "maimate-chart-tags")
            .put("version", 1)
            .put("source", "dxrating-miruku-v1")
            .put("updatedAt", updatedAt)
            .put("etag", etag ?: JSONObject.NULL)
            .put("groups", groupsArray)
            .put("tags", tagsArray)
            .put("charts", chartsObj)
    }

    companion object {
        val EMPTY = ChartTagCatalog(
            updatedAt = "",
            etag = null,
            groups = emptyList(),
            tags = emptyList(),
            charts = emptyMap(),
        )

        fun fromJson(json: JSONObject): ChartTagCatalog {
            val groupsJson = json.optJSONArray("groups")
            val groups = buildList {
                if (groupsJson != null) {
                    for (i in 0 until groupsJson.length()) {
                        val obj = groupsJson.optJSONObject(i) ?: continue
                        add(
                            TagGroup(
                                id = obj.optInt("id"),
                                name = obj.optString("name"),
                                color = obj.optString("color", "#7dd3fc"),
                            ),
                        )
                    }
                }
            }
            val tagsJson = json.optJSONArray("tags")
            val tags = buildList {
                if (tagsJson != null) {
                    for (i in 0 until tagsJson.length()) {
                        val obj = tagsJson.optJSONObject(i) ?: continue
                        add(
                            ChartTag(
                                id = obj.optInt("id"),
                                groupId = obj.optInt("groupId"),
                                name = obj.optString("name"),
                                description = obj.optString("description"),
                            ),
                        )
                    }
                }
            }
            val chartsObj = json.optJSONObject("charts")
            val charts = HashMap<String, List<Int>>(chartsObj?.length() ?: 0)
            if (chartsObj != null) {
                for (key in chartsObj.keys()) {
                    val arr = chartsObj.optJSONArray(key) ?: continue
                    val ids = ArrayList<Int>(arr.length())
                    for (i in 0 until arr.length()) {
                        ids.add(arr.optInt(i))
                    }
                    if (ids.isNotEmpty()) {
                        charts[key] = ids
                    }
                }
            }
            return ChartTagCatalog(
                updatedAt = json.optString("updatedAt"),
                etag = json.optStringOrNull("etag"),
                groups = groups,
                tags = tags,
                charts = charts,
            )
        }
    }
}

object DxRatingTagClient {
    private const val UA = "maidazi/0.3 (personal local maimai helper)"
    private const val URL = "https://miruku.dxrating.net/api/v1/dxdata"

    private val DIFF_MAP = mapOf(
        "basic" to 0,
        "advanced" to 1,
        "expert" to 2,
        "master" to 3,
        "remaster" to 4,
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private fun normText(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return Normalizer.normalize(raw, Normalizer.Form.NFKC)
            .lowercase()
            .replace(Regex("\\s+"), "")
    }

    /**
     * Fetches DXRating community chart tags.
     * Returns null on HTTP 304 (Not Modified) when [currentEtag] matches.
     */
    fun fetch(songs: List<Song>, currentEtag: String?): ChartTagCatalog? {
        val builder = Request.Builder()
            .url(URL)
            .header("User-Agent", UA)
        if (!currentEtag.isNullOrBlank()) {
            builder.header("If-None-Match", currentEtag)
        }

        val body: String
        val responseEtag: String?
        client.newCall(builder.get().build()).execute().use { response ->
            if (response.code == 304) return null
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("社区标注拉取失败：HTTP ${response.code}")
            }
            body = text
            responseEtag = response.header("ETag") ?: currentEtag
        }

        val data = JSONObject(body)
        val localById = songs.associateBy { it.id }
        val localByTitle = songs.groupBy { normText(it.title) }

        data class SheetMeta(val title: String, val artist: String, val internalId: Int?)

        val sheetById = HashMap<String, SheetMeta>()
        val songsArr = data.optJSONArray("songs") ?: JSONArray()
        for (i in 0 until songsArr.length()) {
            val s = songsArr.optJSONObject(i) ?: continue
            val title = s.optString("title")
            val artist = s.optString("artist")
            val sheets = s.optJSONArray("sheets") ?: continue
            for (j in 0 until sheets.length()) {
                val sh = sheets.optJSONObject(j) ?: continue
                val sid = sh.optString("id")
                if (sid.isNotBlank()) {
                    sheetById[sid] = SheetMeta(
                        title = title,
                        artist = artist,
                        internalId = sh.optIntOrNull("internalId"),
                    )
                }
            }
        }

        val groupsArr = data.optJSONArray("tagGroups") ?: JSONArray()
        val groups = buildList {
            for (i in 0 until groupsArr.length()) {
                val g = groupsArr.optJSONObject(i) ?: continue
                val loc = g.optJSONObject("localized_name")
                val name = loc?.optString("zh-Hans").orEmpty()
                    .ifBlank { loc?.optString("en").orEmpty() }
                    .ifBlank { g.optInt("id").toString() }
                add(
                    TagGroup(
                        id = g.optInt("id"),
                        name = name,
                        color = g.optString("color", "#7dd3fc"),
                    ),
                )
            }
        }

        val tagsArr = data.optJSONArray("tags") ?: JSONArray()
        val tags = buildList {
            for (i in 0 until tagsArr.length()) {
                val t = tagsArr.optJSONObject(i) ?: continue
                val locName = t.optJSONObject("localized_name")
                val locDesc = t.optJSONObject("localized_description")
                val name = locName?.optString("zh-Hans").orEmpty()
                    .ifBlank { locName?.optString("en").orEmpty() }
                    .ifBlank { t.optInt("id").toString() }
                val desc = locDesc?.optString("zh-Hans").orEmpty()
                    .ifBlank { locDesc?.optString("en").orEmpty() }
                    .trim()
                add(
                    ChartTag(
                        id = t.optInt("id"),
                        groupId = t.optInt("group_id"),
                        name = name,
                        description = desc,
                    ),
                )
            }
        }

        val chartSets = HashMap<String, LinkedHashSet<Int>>()
        val tagSongsArr = data.optJSONArray("tagSongs") ?: JSONArray()
        for (i in 0 until tagSongsArr.length()) {
            val ts = tagSongsArr.optJSONObject(i) ?: continue
            val sheetType = ts.optString("sheet_type")
            if (sheetType != "dx" && sheetType != "std") continue
            val levelIndex = DIFF_MAP[ts.optString("sheet_difficulty")] ?: continue
            val meta = sheetById[ts.optString("sheet_id")] ?: continue

            var baseId = meta.internalId?.let { it % 10000 }
            if (baseId == null || !localById.containsKey(baseId)) {
                val candidates = localByTitle[normText(meta.title)]
                baseId = when {
                    candidates == null || candidates.isEmpty() -> baseId
                    candidates.size == 1 -> candidates[0].id
                    else -> {
                        val artistNorm = normText(meta.artist)
                        (candidates.firstOrNull { normText(it.artist) == artistNorm } ?: candidates[0]).id
                    }
                }
            }
            if (baseId == null) continue

            val ct = if (sheetType == "dx") ChartType.DX else ChartType.SD
            val key = scoreKey(baseId, ct, levelIndex)
            chartSets.getOrPut(key) { LinkedHashSet() }.add(ts.optInt("tag_id"))
        }

        val charts = HashMap<String, List<Int>>(chartSets.size)
        chartSets.forEach { (k, v) -> charts[k] = v.sorted() }

        return ChartTagCatalog(
            updatedAt = data.optString("updatedAt").ifBlank { nowIso() },
            etag = responseEtag,
            groups = groups,
            tags = tags,
            charts = charts,
        )
    }
}

object ChartTagStore {
    private const val CACHE_FILE = "chart_tags_cache.json"
    private const val SEED_ASSET = "seed/chart_tags.json"

    fun load(context: Context): ChartTagCatalog {
        val cacheFile = File(context.filesDir, CACHE_FILE)
        if (cacheFile.isFile) {
            runCatching {
                val text = cacheFile.readText(Charsets.UTF_8)
                val parsed = ChartTagCatalog.fromJson(JSONObject(text))
                if (parsed.tags.isNotEmpty() && parsed.charts.isNotEmpty()) {
                    return parsed
                }
            }
        }
        return runCatching {
            val text = context.assets.open(SEED_ASSET)
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            ChartTagCatalog.fromJson(JSONObject(text))
        }.getOrElse {
            ChartTagCatalog.EMPTY
        }
    }

    fun save(context: Context, catalog: ChartTagCatalog) {
        val target = File(context.filesDir, CACHE_FILE)
        val tmp = File(context.filesDir, "$CACHE_FILE.tmp")
        tmp.writeText(catalog.toJson().toString(), Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }
}
