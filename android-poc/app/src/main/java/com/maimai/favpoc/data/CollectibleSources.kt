package com.maimai.favpoc.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale

/**
 * 收藏品当前（国服）是否可获取。
 *
 * 数据由 scripts/build-collectible-sources.mjs 在版本更新时人工运行生成，
 * 来源为萌娘百科国服区域表与 gamerch 日服区域/伙伴资料。
 */
enum class CollectibleAvailability(val key: String, val label: String, val shortLabel: String) {
    AVAILABLE("available", "当前可获取", "可获取"),
    LIMITED("limited", "限时可获取", "限时"),
    ENDED("ended", "已结束", "已结束"),
    NEVER_IN_CN("never_in_cn", "国服未实装", "未实装"),
    UNKNOWN("unknown", "待确认", "待确认");

    companion object {
        fun fromKey(key: String): CollectibleAvailability =
            entries.firstOrNull { it.key == key } ?: UNKNOWN
    }
}

enum class CollectibleAvailabilityFilter(val label: String) {
    ALL("全部"),
    OBTAINABLE("可获取"),
    ENDED("已结束"),
    NEVER_IN_CN("未实装"),
    UNKNOWN("待确认");

    fun accepts(status: CollectibleAvailability): Boolean = when (this) {
        ALL -> true
        OBTAINABLE -> status == CollectibleAvailability.AVAILABLE ||
            status == CollectibleAvailability.LIMITED
        ENDED -> status == CollectibleAvailability.ENDED
        NEVER_IN_CN -> status == CollectibleAvailability.NEVER_IN_CN
        UNKNOWN -> status == CollectibleAvailability.UNKNOWN
    }
}

enum class CollectibleEntityType(val key: String, val label: String) {
    AREA("area", "区域"),
    PARTNER("partner", "伙伴");

    companion object {
        fun fromKey(key: String): CollectibleEntityType? =
            entries.firstOrNull { it.key == key }
    }
}

data class CollectibleSourceRef(
    val type: CollectibleEntityType,
    val id: String,
)

data class SourceArea(
    val id: String,
    val name: String,
    val jpName: String,
    val cnName: String,
    val status: CollectibleAvailability,
    val openStart: String = "",
    val openEnd: String = "",
    val group: String = "",
    val partners: List<String> = emptyList(),
    val note: String = "",
    val sourceUrl: String = "",
    val iconCount: Int = 0,
    val plateCount: Int = 0,
    val frameCount: Int = 0,
) {
    val displayName: String
        get() = cnName.ifBlank { name.ifBlank { jpName } }

    val secondaryName: String
        get() = jpName.takeIf { it.isNotBlank() && it != displayName }.orEmpty()

    fun count(kind: CollectibleKind): Int = when (kind) {
        CollectibleKind.ICON -> iconCount
        CollectibleKind.PLATE -> plateCount
        CollectibleKind.FRAME -> frameCount
    }
}

data class SourcePartner(
    val id: String,
    val name: String,
    val status: CollectibleAvailability,
    val areaIds: List<String> = emptyList(),
    val note: String = "",
)

data class CollectibleSource(
    val status: CollectibleAvailability,
    val refs: List<CollectibleSourceRef> = emptyList(),
    val endDate: String = "",
)

data class CollectibleSourceBook(
    val updatedAt: String = "",
    val cnVersion: String = "",
    val areas: Map<String, SourceArea> = emptyMap(),
    val partners: Map<String, SourcePartner> = emptyMap(),
    val items: Map<String, CollectibleSource> = emptyMap(),
) {
    val isEmpty: Boolean
        get() = items.isEmpty() && areas.isEmpty() && partners.isEmpty()

    fun sourceFor(kind: CollectibleKind, id: Int): CollectibleSource? =
        items["${kind.apiPath}:$id"]

    fun area(id: String): SourceArea? = areas[id]

    fun partner(id: String): SourcePartner? = partners[id]

    /** 区域详情里的伙伴奖励名称可能全/半角不同，查找对应实体。 */
    fun partnerByName(rawName: String): SourcePartner? {
        val target = normalizeEntityName(rawName)
        if (target.isEmpty()) return null
        return partners.values.firstOrNull {
            normalizeEntityName(it.name) == target || normalizeEntityName(it.id) == target
        }
    }

    fun matches(kind: CollectibleKind, id: Int, filter: CollectibleAvailabilityFilter): Boolean {
        if (filter == CollectibleAvailabilityFilter.ALL) return true
        val status = sourceFor(kind, id)?.status ?: CollectibleAvailability.UNKNOWN
        return filter.accepts(status)
    }

    fun filter(
        items: List<CollectibleItem>,
        kind: CollectibleKind,
        filter: CollectibleAvailabilityFilter,
    ): List<CollectibleItem> {
        if (filter == CollectibleAvailabilityFilter.ALL) return items
        return items.filter { matches(kind, it.id, filter) }
    }

    companion object {
        val EMPTY = CollectibleSourceBook()

        fun fromJson(raw: String): CollectibleSourceBook = fromJson(JSONObject(raw))

        fun fromJson(json: JSONObject): CollectibleSourceBook {
            fun parseAreas(): Map<String, SourceArea> {
                val array = json.optJSONArray("areas") ?: return emptyMap()
                val out = LinkedHashMap<String, SourceArea>()
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    if (id.isBlank()) continue
                    val counts = obj.optJSONObject("itemCounts")
                    val partners = ArrayList<String>()
                    obj.optJSONArray("partners")?.let { list ->
                        for (j in 0 until list.length()) {
                            val name = list.optString(j).trim()
                            if (name.isNotBlank()) partners.add(name)
                        }
                    }
                    out[id] = SourceArea(
                        id = id,
                        name = obj.optString("name").trim().ifBlank { id },
                        jpName = obj.optString("jpName").trim(),
                        cnName = obj.optString("cnName").trim(),
                        status = CollectibleAvailability.fromKey(obj.optString("status")),
                        openStart = obj.optString("openStart").trim(),
                        openEnd = obj.optString("openEnd").trim(),
                        group = obj.optString("group").trim(),
                        partners = partners,
                        note = obj.optString("note").trim(),
                        sourceUrl = obj.optString("sourceUrl").trim(),
                        iconCount = counts?.optInt("icon", 0) ?: 0,
                        plateCount = counts?.optInt("plate", 0) ?: 0,
                        frameCount = counts?.optInt("frame", 0) ?: 0,
                    )
                }
                return out
            }

            fun parsePartners(): Map<String, SourcePartner> {
                val array = json.optJSONArray("partners") ?: return emptyMap()
                val out = LinkedHashMap<String, SourcePartner>()
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    if (id.isBlank()) continue
                    val areaIds = ArrayList<String>()
                    obj.optJSONArray("areaIds")?.let { list ->
                        for (j in 0 until list.length()) {
                            val areaId = list.optString(j).trim()
                            if (areaId.isNotBlank()) areaIds.add(areaId)
                        }
                    }
                    out[id] = SourcePartner(
                        id = id,
                        name = obj.optString("name").trim().ifBlank { id },
                        status = CollectibleAvailability.fromKey(obj.optString("status")),
                        areaIds = areaIds,
                        note = obj.optString("note").trim(),
                    )
                }
                return out
            }

            fun parseItems(): Map<String, CollectibleSource> {
                val obj = json.optJSONObject("items") ?: return emptyMap()
                val out = LinkedHashMap<String, CollectibleSource>()
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val row = obj.optJSONObject(key) ?: continue
                    val refs = ArrayList<CollectibleSourceRef>()
                    row.optJSONArray("refs")?.let { array ->
                        for (i in 0 until array.length()) {
                            val ref = array.optJSONObject(i) ?: continue
                            val type = CollectibleEntityType.fromKey(ref.optString("type")) ?: continue
                            val id = ref.optString("id").trim()
                            if (id.isNotBlank()) refs.add(CollectibleSourceRef(type, id))
                        }
                    }
                    out[key] = CollectibleSource(
                        status = CollectibleAvailability.fromKey(row.optString("status")),
                        refs = refs,
                        endDate = row.optString("endDate").trim(),
                    )
                }
                return out
            }

            return CollectibleSourceBook(
                updatedAt = json.optString("updatedAt").trim(),
                cnVersion = json.optString("cnVersion").trim(),
                areas = parseAreas(),
                partners = parsePartners(),
                items = parseItems(),
            )
        }
    }
}

private fun normalizeEntityName(raw: String): String =
    Normalizer.normalize(raw, Normalizer.Form.NFKC)
        .replace(Regex("[―‐‑‒–—]"), "ー")
        .replace('\u3000', ' ')
        .replace(Regex("\\s+"), " ")
        .trim()
        .lowercase(Locale.ROOT)

object CollectibleSourceStore {
    private const val SEED_ASSET = "seed/collectible_sources.json"

    fun load(context: Context): CollectibleSourceBook = runCatching {
        val text = context.applicationContext.assets.open(SEED_ASSET)
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        CollectibleSourceBook.fromJson(text)
    }.getOrDefault(CollectibleSourceBook.EMPTY)
}
