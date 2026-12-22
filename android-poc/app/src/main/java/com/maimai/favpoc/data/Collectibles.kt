package com.maimai.favpoc.data

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit

/** 收藏品类型：对应落雪 / 官方名片的 icon / name_plate / frame。 */
enum class CollectibleKind(
    val label: String,
    val apiPath: String,
    val jsonKey: String,
) {
    ICON("头像", "icon", "icons"),
    PLATE("姓名框", "plate", "plates"),
    FRAME("背景", "frame", "frames"),
}

enum class CollectibleSort(val label: String) {
    ID("编号"),
    NEWEST("最新"),
}

data class CollectibleItem(
    val id: Int,
    val name: String,
    val description: String,
    val genre: String,
    val releaseDate: String,
) {
    val genreLabel: String
        get() = genre.ifBlank { "未分类" }

    val searchText: String by lazy {
        normalizeCollectibleSearch("$id $name $description ${genreLabel}")
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("description", description)
        .put("genre", genre)
        .put("releaseDate", releaseDate)

    companion object {
        fun fromJson(json: JSONObject): CollectibleItem? {
            val id = json.optInt("id")
            if (id <= 0) return null
            val releaseDate = json.optString("releaseDate")
                .ifBlank { json.optString("release_date") }
                .trim()
            return CollectibleItem(
                id = id,
                name = json.optString("name").trim().ifBlank { "未命名" },
                description = json.optString("description").trim(),
                genre = json.optString("genre").trim(),
                releaseDate = releaseDate,
            )
        }
    }
}

private fun normalizeCollectibleSearch(raw: String): String =
    Normalizer.normalize(raw, Normalizer.Form.NFKC).lowercase(Locale.ROOT)

data class CollectibleCatalog(
    val updatedAt: String = "",
    val icons: List<CollectibleItem> = emptyList(),
    val plates: List<CollectibleItem> = emptyList(),
    val frames: List<CollectibleItem> = emptyList(),
) {
    val totalCount: Int
        get() = icons.size + plates.size + frames.size

    val isEmpty: Boolean
        get() = totalCount == 0

    fun items(kind: CollectibleKind): List<CollectibleItem> = when (kind) {
        CollectibleKind.ICON -> icons
        CollectibleKind.PLATE -> plates
        CollectibleKind.FRAME -> frames
    }

    /** 某类收藏品的系列分布，按数量从多到少。 */
    fun genres(kind: CollectibleKind): List<Pair<String, Int>> =
        items(kind)
            .groupingBy { it.genreLabel }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key to it.value }

    fun search(
        kind: CollectibleKind,
        query: String = "",
        genre: String = "",
        sort: CollectibleSort = CollectibleSort.ID,
    ): List<CollectibleItem> {
        val normQuery = normalizeCollectibleSearch(query.trim())
        val genreFilter = genre.trim()
        val comparator = when (sort) {
            CollectibleSort.ID -> compareBy<CollectibleItem> { it.id }
            CollectibleSort.NEWEST -> compareByDescending<CollectibleItem> { it.releaseDate }
                .thenByDescending { it.id }
        }
        return items(kind)
            .asSequence()
            .filter { genreFilter.isEmpty() || it.genreLabel == genreFilter }
            .filter { normQuery.isEmpty() || it.searchText.contains(normQuery) }
            .sortedWith(comparator)
            .toList()
    }

    fun toJson(): JSONObject {
        fun listJson(items: List<CollectibleItem>): JSONArray = JSONArray().apply {
            items.forEach { put(it.toJson()) }
        }
        return JSONObject()
            .put("format", "maimate-collectibles")
            .put("version", 1)
            .put("source", "lxns")
            .put("updatedAt", updatedAt)
            .put("icons", listJson(icons))
            .put("plates", listJson(plates))
            .put("frames", listJson(frames))
    }

    companion object {
        val EMPTY = CollectibleCatalog()

        fun fromJson(raw: String): CollectibleCatalog = fromJson(JSONObject(raw))

        fun fromJson(json: JSONObject): CollectibleCatalog {
            fun parseList(key: String): List<CollectibleItem> {
                val array = json.optJSONArray(key) ?: return emptyList()
                val out = ArrayList<CollectibleItem>(array.length())
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    CollectibleItem.fromJson(obj)?.let(out::add)
                }
                return out
            }
            val updatedAt = json.optString("updatedAt").ifBlank { json.optString("generatedAt") }
            return CollectibleCatalog(
                updatedAt = updatedAt,
                icons = parseList("icons"),
                plates = parseList("plates"),
                frames = parseList("frames"),
            )
        }
    }
}

object CollectibleStore {
    private const val CACHE_FILE = "collectibles_cache.json"
    private const val SEED_ASSET = "seed/collectibles.json"
    private const val UA = "maidazi/0.3 (personal local maimai helper)"
    private const val API_BASE = "https://maimai.lxns.net/api/v0/maimai"

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val EMPTY = CollectibleCatalog.EMPTY

    /** 优先读取上次刷新缓存，其次读取内置种子。 */
    fun load(context: Context): CollectibleCatalog {
        val appContext = context.applicationContext
        val cacheFile = File(appContext.filesDir, CACHE_FILE)
        if (cacheFile.isFile) {
            runCatching {
                val parsed = CollectibleCatalog.fromJson(cacheFile.readText(Charsets.UTF_8))
                if (!parsed.isEmpty) return parsed
            }
        }
        return runCatching {
            val text = appContext.assets.open(SEED_ASSET)
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            CollectibleCatalog.fromJson(text)
        }.getOrNull()?.takeUnless { it.isEmpty } ?: EMPTY
    }

    fun save(context: Context, catalog: CollectibleCatalog) {
        val dir = context.applicationContext.filesDir
        val target = File(dir, CACHE_FILE)
        val tmp = File(dir, "$CACHE_FILE.tmp")
        tmp.writeText(catalog.toJson().toString(), Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    /** 从落雪公共接口拉取全部收藏品（头像 / 姓名框 / 背景）。 */
    fun refresh(): CollectibleCatalog {
        val icons = fetchList("icon", "icons")
        val plates = fetchList("plate", "plates")
        val frames = fetchList("frame", "frames")
        if (icons.isEmpty() && plates.isEmpty() && frames.isEmpty()) {
            throw IllegalStateException("落雪收藏品数据为空")
        }
        return CollectibleCatalog(
            updatedAt = nowIso(),
            icons = icons,
            plates = plates,
            frames = frames,
        )
    }

    private fun fetchList(path: String, key: String): List<CollectibleItem> {
        val request = Request.Builder()
            .url("$API_BASE/$path/list")
            .header("User-Agent", UA)
            .header("Accept", "application/json")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("落雪收藏品获取失败：HTTP ${response.code}")
            }
            val json = try {
                JSONObject(body)
            } catch (_: Exception) {
                throw IllegalStateException("落雪收藏品返回格式异常")
            }
            val array = json.optJSONArray(key) ?: return emptyList()
            val out = ArrayList<CollectibleItem>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                CollectibleItem.fromJson(obj)?.let(out::add)
            }
            return out.sortedBy { it.id }
        }
    }
}
