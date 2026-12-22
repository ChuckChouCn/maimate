package com.maimai.favpoc.data

/**
 * Authentic maimai DX arcade artwork bundled with the app under assets/mai.
 * Artwork copyright SEGA / Wahlap — personal, offline fan use only.
 */
object MaiAssets {
    private const val BASE = "file:///android_asset/mai"
    const val BG = "$BASE/bg/magical.webp"
    const val SIDEBAR_HERO = "$BASE/bg/sidebar_hero.webp"

    private val RATING_PLATES = listOf(
        16000 to "rainbow_extreme_1",
        15000 to "rainbow_1",
        14500 to "platinum_1",
        14000 to "gold_1",
        13000 to "silver",
        12000 to "bronze",
        10000 to "purple",
        7000 to "red",
        4000 to "yellow",
        2000 to "green",
        1000 to "blue",
        0 to "white",
    )

    fun ratingPlate(rating: Int?): String {
        val value = rating ?: 0
        val file = RATING_PLATES.firstOrNull { value >= it.first }?.second ?: "white"
        return "$BASE/rating/$file.png"
    }

    private val NAME_PLATES = listOf(
        16000 to "rainbow-max",
        15000 to "rainbow",
        14500 to "champion",
        14000 to "gold",
        13000 to "azure",
        12000 to "orange",
        10000 to "violet",
        7000 to "festival",
        4000 to "sakura",
        2000 to "peach",
        0 to "white",
    )

    fun namePlate(rating: Int?): String {
        val value = rating ?: 0
        val file = NAME_PLATES.firstOrNull { value >= it.first }?.second ?: "white"
        return "$BASE/plate/$file.webp"
    }

    private const val LXNS_ASSETS = "https://assets2.lxns.net/maimai"

    fun lxnsIcon(iconId: Int?): String? = iconId?.let { "$LXNS_ASSETS/icon/$it.png" }

    fun lxnsPlate(plateId: Int?): String? = plateId?.let { "$LXNS_ASSETS/plate/$it.png" }

    fun lxnsFrame(frameId: Int?): String? = frameId?.let { "$LXNS_ASSETS/frame/$it.png" }

    fun lxnsCollectible(kind: CollectibleKind, id: Int): String = when (kind) {
        CollectibleKind.ICON -> "$LXNS_ASSETS/icon/$id.png"
        CollectibleKind.PLATE -> "$LXNS_ASSETS/plate/$id.png"
        CollectibleKind.FRAME -> "$LXNS_ASSETS/frame/$id.png"
    }

    private const val COLLECTION_PROXY = "https://chiffonmai.cloud/api/collection-assets"
    private const val AWMC_COLLECTION_DOWNLOAD = "https://api.wmc.pub/api/collection/download"

    /**
     * 旅行伙伴立绘。落雪公开 CDN 不提供 chara/partner 路径，这里走社区收藏品缓存代理，
     * 失败时由调用方回退到 AWMC 的 /api/collection/download/chara-{id}。
     */
    fun travelBuddy(id: Int?): String? =
        id?.takeIf { it > 0 }?.let { "$COLLECTION_PROXY/chara/$it.png" }

    fun travelBuddyFallback(id: Int): String = "$AWMC_COLLECTION_DOWNLOAD/chara-$id"

    fun courseBadge(rank: Int?): String? {
        val value = rank ?: return null
        val id = value.coerceIn(0, 23)
        return "$BASE/course_rank/$id.png"
    }

    fun classBadge(rank: Int?): String? {
        val value = rank ?: return null
        val id = value.coerceIn(0, 25)
        return "$BASE/class_rank/$id.png"
    }

    private val RANKS = setOf(
        "d", "c", "b", "bb", "bbb", "a", "aa", "aaa",
        "s", "sp", "ss", "ssp", "sss", "sssp",
    )

    fun rankIcon(rate: String?): String? {
        if (rate.isNullOrBlank()) return null
        val key = rate.trim().lowercase().replace("+", "p")
        return if (key in RANKS) "$BASE/rank/$key.png" else null
    }

    fun starStrip(stars: Int): String {
        val clamped = stars.coerceIn(1, 5)
        return "$BASE/star/$clamped.png"
    }

    fun typeMark(type: ChartType): String =
        "$BASE/type/${if (type == ChartType.DX) "dx" else "std"}.png"
}
