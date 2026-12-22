package com.maimai.favpoc.data

import android.content.Context
import org.json.JSONArray
import java.util.Locale

data class TravelBuddy(
    val id: Int,
    val name: String,
)

/**
 * 机台上屏旅行伙伴槽位。
 *
 * 等级达到 9 / 49 / 99 / 299 / 999 / 9999 点亮五颗星并升级边框（01~07），
 * 觉醒值 > 0 时直接按最高阶（07 + MAX 星）绘制。
 */
data class TravelBuddySlot(
    val characterId: Int? = null,
    val level: Int = 99,
    val reborn: Int = 0,
) {
    val clampedLevel: Int get() = level.coerceIn(0, 9999)
    val clampedReborn: Int get() = reborn.coerceIn(0, 99)
    val effectivePower: Int
        get() = if (clampedReborn > 0) 9999 + clampedLevel else clampedLevel

    val materialSuffix: String
        get() = when {
            effectivePower >= 9999 -> "07"
            effectivePower >= 999 -> "06"
            effectivePower >= 299 -> "05"
            effectivePower >= 99 -> "04"
            effectivePower >= 49 -> "03"
            effectivePower >= 9 -> "02"
            else -> "01"
        }
}

object TravelBuddyCatalog {
    private const val ASSET = "mai/card_studio/travel_buddies.json"

    @Volatile
    private var cached: List<TravelBuddy>? = null

    fun load(context: Context): List<TravelBuddy> {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val list = runCatching {
                val text = context.applicationContext.assets.open(ASSET)
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
                val array = JSONArray(text)
                ArrayList<TravelBuddy>(array.length()).apply {
                    for (i in 0 until array.length()) {
                        val item = array.optJSONObject(i) ?: continue
                        val id = item.optInt("id", 0)
                        val name = item.optString("name").trim()
                        if (id > 0 && name.isNotEmpty()) add(TravelBuddy(id, name))
                    }
                }
            }.getOrDefault(emptyList())
            cached = list
            return list
        }
    }

    fun search(items: List<TravelBuddy>, query: String): List<TravelBuddy> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return items
        return items.filter { buddy ->
            buddy.name.lowercase(Locale.ROOT).contains(q) || buddy.id.toString().contains(q)
        }
    }
}
