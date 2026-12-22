package com.maimai.favpoc.data

import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * 通过 Cloudflare Worker 中转访问落雪开发者 API，查询好友名片、B50 与游玩记录。
 * 开发者密钥托管在 Worker 环境变量中，不进入客户端安装包。
 */
object FriendClient {
    const val DEFAULT_PROXY_BASE = "https://lxns.chuckchou.me"
    private const val UA = "maimate/0.4 (friend-lookup)"

    // 优先走 IPv4，避免国内双栈移动网络在 Cloudflare IPv6 路由卡死导致 15s 超时。
    private val ipv4FirstDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> =
            Dns.SYSTEM.lookup(hostname).sortedBy { addr ->
                if (addr is Inet4Address) 0 else 1
            }
    }

    private val client = OkHttpClient.Builder()
        .dns(ipv4FirstDns)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private fun normalizeBase(baseUrl: String): String =
        baseUrl.trim().trimEnd('/').ifBlank { DEFAULT_PROXY_BASE }

    private fun getJson(path: String, baseUrl: String = DEFAULT_PROXY_BASE): JSONObject {
        val url = "${normalizeBase(baseUrl)}$path"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .get()
            .build()
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                val json = try {
                    JSONObject(body)
                } catch (_: Exception) {
                    JSONObject()
                }
                if (!response.isSuccessful) {
                    val rawMessage = json.optString("message")
                    throw IllegalStateException(translateError(response.code, rawMessage))
                }
                if (json.has("success") && !json.optBoolean("success")) {
                    throw IllegalStateException(
                        translateError(json.optInt("code", response.code), json.optString("message")),
                    )
                }
                return json
            }
        } catch (e: IllegalStateException) {
            throw e
        } catch (_: SocketTimeoutException) {
            throw IllegalStateException("请求超时，请检查网络连接后重试")
        } catch (_: UnknownHostException) {
            throw IllegalStateException("无法解析服务器域名，请检查网络连接")
        } catch (e: IOException) {
            throw IllegalStateException("网络连接失败，请稍后重试（${e.javaClass.simpleName}）")
        }
    }

    private fun translateError(code: Int, rawMessage: String): String {
        val msg = rawMessage.lowercase()
        return when (code) {
            403 -> when {
                "history" in msg || "recent" in msg -> "对方未在落雪开启「允许第三方获取历史成绩」"
                "scores" in msg || "score" in msg -> "对方未在落雪开启「允许第三方获取成绩」"
                "player" in msg -> "对方未在落雪开启「允许第三方获取玩家信息」"
                else -> "对方未在落雪开启第三方数据读取授权"
            }
            404 -> "未找到该玩家，请确认对方已注册落雪并传过成绩"
            400 -> when {
                "friend" in msg || "qq" in msg -> "好友码或 QQ 号格式有误"
                else -> rawMessage.ifBlank { "请求参数有误（400）" }
            }
            429 -> "查询过于频繁，请稍后再试"
            else -> rawMessage.ifBlank { "请求失败（HTTP $code）" }
        }
    }

    fun fetchPlayerByFriendCode(
        friendCode: Long,
        alias: String = "",
        baseUrl: String = DEFAULT_PROXY_BASE,
    ): FriendRow {
        val json = getJson("/v0/maimai/player/$friendCode", baseUrl)
        val data = json.optJSONObject("data")
            ?: throw IllegalStateException("未获取到玩家名片数据")
        return parsePlayer(data, alias, fallbackCode = friendCode)
    }

    fun fetchPlayerByQq(
        qq: Long,
        alias: String = "",
        baseUrl: String = DEFAULT_PROXY_BASE,
    ): FriendRow {
        val json = getJson("/v0/maimai/player/qq/$qq", baseUrl)
        val data = json.optJSONObject("data")
            ?: throw IllegalStateException("未获取到该 QQ 绑定的玩家名片")
        return parsePlayer(data, alias)
    }

    private fun parsePlayer(
        data: JSONObject,
        alias: String,
        fallbackCode: Long = 0L,
    ): FriendRow {
        val code = data.optLong("friend_code", fallbackCode).takeIf { it > 0L } ?: fallbackCode
        val trophy = data.optJSONObject("trophy")
        val icon = data.optJSONObject("icon")
        val plate = data.optJSONObject("name_plate") ?: data.optJSONObject("plate")
        val frame = data.optJSONObject("frame")
        return FriendRow(
            friendCode = code,
            alias = alias,
            name = data.optString("name"),
            rating = data.optInt("rating"),
            iconId = icon?.optIntOrNull("id"),
            plateId = plate?.optIntOrNull("id"),
            frameId = frame?.optIntOrNull("id"),
            courseRank = data.optIntOrNull("course_rank"),
            classRank = data.optIntOrNull("class_rank"),
            trophyName = trophy?.optStringOrNull("name")?.takeIf { it.isNotBlank() },
            trophyColor = trophy?.optStringOrNull("color")?.takeIf { it.isNotBlank() },
            star = data.optIntOrNull("star"),
            uploadTime = normalizeTimeString(data, "upload_time"),
            updatedAt = nowIso(),
        )
    }

    fun fetchBests(
        friendCode: Long,
        songs: List<Song>,
        baseUrl: String = DEFAULT_PROXY_BASE,
    ): FriendBestsResult {
        val json = getJson("/v0/maimai/player/$friendCode/bests", baseUrl)
        val data = json.optJSONObject("data")
            ?: throw IllegalStateException("未获取到 B50 数据")
        val songById = songs.associateBy { it.id }

        fun parseList(array: JSONArray?, isB35: Boolean, isB15: Boolean): List<ScoreRow> {
            if (array == null) return emptyList()
            val list = ArrayList<ScoreRow>(array.length())
            for (i in 0 until array.length()) {
                val raw = array.optJSONObject(i) ?: continue
                val rawId = raw.optInt("id", raw.optInt("song_id"))
                val rawType = raw.optString("type")
                if (rawType == "utage" || rawId <= 0 || rawId >= 100000) continue
                val baseId = rawId % 10000
                val chartType = if (rawType == "dx") ChartType.DX else ChartType.SD
                val levelIndex = raw.optInt("level_index")
                val achievements = raw.optDouble("achievements", 0.0)
                val chart = songById[baseId]?.chart(chartType, levelIndex)
                val rawRating = raw.optInt("dx_rating", raw.optInt("rating", 0))
                val dxRating = chart?.let { calcChartRating(it.ds, achievements) }
                    ?.takeIf { it > 0 } ?: rawRating.coerceAtLeast(0)
                list.add(
                    ScoreRow(
                        key = scoreKey(baseId, chartType, levelIndex),
                        songId = baseId,
                        chartType = chartType,
                        levelIndex = levelIndex,
                        achievements = achievements,
                        dxRating = dxRating,
                        dxScore = raw.optInt("dx_score"),
                        rate = raw.optString("rate").ifBlank { getCoefficient(achievements).rank },
                        fc = raw.optStringOrNull("fc")?.takeIf { it.isNotBlank() && it != "null" },
                        fs = raw.optStringOrNull("fs")?.takeIf { it.isNotBlank() && it != "null" },
                        isB15 = isB15,
                        isB35 = isB35,
                        playCount = raw.optInt("play_count", 0),
                    ),
                )
            }
            return list
        }

        val b35 = parseList(data.optJSONArray("standard"), isB35 = true, isB15 = false)
        val b15 = parseList(data.optJSONArray("dx"), isB35 = false, isB15 = true)
        val b35Total = if (b35.isNotEmpty()) {
            b35.sumOf { it.displayRating() }
        } else {
            data.optInt("standard_total", 0)
        }
        val b15Total = if (b15.isNotEmpty()) {
            b15.sumOf { it.displayRating() }
        } else {
            data.optInt("dx_total", 0)
        }
        return FriendBestsResult(
            standardTotal = b35Total,
            dxTotal = b15Total,
            scores = b35 + b15,
        )
    }

    fun fetchScoreHistory(
        friendCode: Long,
        baseUrl: String = DEFAULT_PROXY_BASE,
    ): List<FriendHistoryItem> {
        val json = getJson("/v0/maimai/player/$friendCode/recents", baseUrl)
        val array = json.optJSONArray("data") ?: return emptyList()
        val list = ArrayList<FriendHistoryItem>(array.length())
        for (i in 0 until array.length()) {
            val raw = array.optJSONObject(i) ?: continue
            val rawId = raw.optInt("id", raw.optInt("song_id"))
            val rawType = raw.optString("type")
            if (rawType == "utage" || rawId <= 0 || rawId >= 100000) continue
            val baseId = rawId % 10000
            val chartType = if (rawType == "dx") ChartType.DX else ChartType.SD
            val achievements = raw.optDouble("achievements", 0.0)
            list.add(
                FriendHistoryItem(
                    songId = baseId,
                    songName = raw.optString("song_name", raw.optString("title")),
                    chartType = chartType,
                    levelIndex = raw.optInt("level_index"),
                    achievements = achievements,
                    dxScore = raw.optInt("dx_score"),
                    rate = raw.optString("rate").ifBlank { getCoefficient(achievements).rank },
                    fc = raw.optStringOrNull("fc")?.takeIf { it.isNotBlank() && it != "null" },
                    fs = raw.optStringOrNull("fs")?.takeIf { it.isNotBlank() && it != "null" },
                    uploadTime = normalizeTimeString(raw, "upload_time"),
                    playTime = normalizeTimeString(raw, "play_time"),
                ),
            )
        }
        return list
    }

    private fun normalizeTimeString(obj: JSONObject, key: String): String? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val raw = obj.opt(key) ?: return null
        return when (raw) {
            is Number -> {
                val value = raw.toLong()
                if (value <= 0L) null
                else {
                    val millis = if (value < 10_000_000_000L) value * 1000L else value
                    Instant.ofEpochMilli(millis).toString()
                }
            }
            is String -> raw.trim().takeIf { it.isNotBlank() && it != "null" }
            else -> null
        }
    }
}
