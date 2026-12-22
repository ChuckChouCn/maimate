package com.maimai.favpoc.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 键盘类配置识别命中的一个推荐段落。
 *
 * 数据由 [KeyboardConfigAnalyzer] 对曲库谱面批量扫描后离线预计算，
 * 打包在 assets/seed/keyboard_config_hits.json 中。字段与 [KeyboardConfigSegment] 对齐，
 * 并附带歌曲 / 谱面定位信息，便于配置大全直接推荐可打开的谱面段落。
 */
data class KeyboardConfigSongHit(
    val songId: Int,
    val chartType: ChartType,
    val levelIndex: Int,
    val startBeat: Double,
    val endBeat: Double,
    val startMeasure: Int,
    val endMeasure: Int,
    val inputCount: Int,
    val detail: String,
    val durationMs: Double = 0.0,
)

data class KeyboardConfigHitGroup(
    val total: Int,
    val hits: List<KeyboardConfigSongHit>,
)

data class KeyboardConfigHitIndex(
    val chartsScanned: Int,
    val groups: Map<String, KeyboardConfigHitGroup>,
) {
    fun group(configId: String): KeyboardConfigHitGroup? = groups[configId]
}

object KeyboardConfigHitStore {
    private const val ASSET_PATH = "seed/keyboard_config_hits.json"

    @Volatile
    private var cached: KeyboardConfigHitIndex? = null

    private val EMPTY = KeyboardConfigHitIndex(
        chartsScanned = 0,
        groups = emptyMap(),
    )

    fun load(context: Context): KeyboardConfigHitIndex {
        cached?.let { return it }
        return synchronized(this) {
            cached ?: runCatching {
                val raw = context.applicationContext.assets
                    .open(ASSET_PATH)
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
                parse(raw)
            }.getOrNull()?.also { cached = it } ?: EMPTY
        }
    }

    fun parse(raw: String): KeyboardConfigHitIndex {
        val root = JSONObject(raw)
        val patterns = root.optJSONObject("patterns") ?: JSONObject()
        val groups = buildMap {
            patterns.keys().forEach { configId ->
                val obj = patterns.optJSONObject(configId) ?: return@forEach
                val hits = buildList {
                    val arr = obj.optJSONArray("hits") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val chartType = when (item.optString("chartType")) {
                            "DX" -> ChartType.DX
                            "SD" -> ChartType.SD
                            else -> continue
                        }
                        add(
                            KeyboardConfigSongHit(
                                songId = item.optInt("songId"),
                                chartType = chartType,
                                levelIndex = item.optInt("levelIndex"),
                                startBeat = item.optDouble("startBeat", 0.0),
                                endBeat = item.optDouble("endBeat", 0.0),
                                startMeasure = item.optInt("startMeasure"),
                                endMeasure = item.optInt("endMeasure"),
                                inputCount = item.optInt("inputCount"),
                                detail = item.optString("detail"),
                                durationMs = item.optDouble("durationMs", 0.0),
                            ),
                        )
                    }
                }
                put(
                    configId,
                    KeyboardConfigHitGroup(
                        total = obj.optInt("total", hits.size),
                        hits = hits,
                    ),
                )
            }
        }
        return KeyboardConfigHitIndex(
            chartsScanned = root.optInt("chartsScanned", 0),
            groups = groups,
        )
    }
}
